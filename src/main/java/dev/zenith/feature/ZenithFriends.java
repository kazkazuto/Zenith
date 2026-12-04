package dev.zenith.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import dev.zenith.ui.Toasts;
import net.minecraft.client.Minecraft;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Zenith friends: other Zenith users you've added, and a private chat with them. It goes through the Zenith server
 * (never the Minecraft server). Your Minecraft login is proven to Mojang the same way as for capes; only a short-lived
 * signed token comes back. Nothing is sent until you turn it on.
 */
public final class ZenithFriends {
	public record Person(String uuid, String name, boolean online) {
	}

	public record Msg(long id, String from, String to, String text, long ts) {
	}

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
	private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Zenith friends");
		t.setDaemon(true);
		return t;
	});

	private static volatile String token = "";
	private static volatile long tokenExpires;
	private static volatile String myUuid = "", myName = "";
	private static volatile List<Person> friends = List.of(), incoming = List.of(), outgoing = List.of();
	private static volatile Map<String, Integer> unread = Map.of();
	private static final Map<String, List<Msg>> CHATS = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> HISTORY_LOADED = new ConcurrentHashMap<>();
	private static volatile long lastId;
	private static volatile String status = "";
	private static volatile boolean connected;
	private static volatile boolean busy;
	private static volatile long lastPoll;
	private static volatile boolean viewing;
	private static volatile boolean primed;
	private static volatile String openChat = "";

	private ZenithFriends() {
	}

	public static void init() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(ZenithFriends::tick);
	}

	// ------------------------------------------------------------------ what the screen reads

	public static boolean enabled() {
		return Config.get().zenithFriends;
	}

	public static void enable() {
		Config.get().zenithFriends = true;
		Config.save();
		lastPoll = 0;
	}

	public static boolean connected() {
		return connected;
	}

	public static String status() {
		return status;
	}

	public static String myName() {
		return myName;
	}

	public static List<Person> friends() {
		return friends;
	}

	public static List<Person> incoming() {
		return incoming;
	}

	public static List<Person> outgoing() {
		return outgoing;
	}

	public static int unread(String uuid) {
		return unread.getOrDefault(uuid, 0);
	}

	public static int unreadTotal() {
		int n = 0;
		for (int v : unread.values()) n += v;
		return n;
	}

	public static List<Msg> chat(String uuid) {
		return CHATS.getOrDefault(uuid, List.of());
	}

	/** Called by the screen each frame: faster polling while it's open, and which chat is showing (for unread counts). */
	public static void viewing(boolean on, String chatUuid) {
		viewing = on;
		openChat = chatUuid == null ? "" : chatUuid;
	}

	public static boolean isFriend(String name) {
		for (Person p : friends) if (p.name().equalsIgnoreCase(name)) return true;
		return false;
	}

	public static boolean pending(String name) {
		for (Person p : outgoing) if (p.name().equalsIgnoreCase(name)) return true;
		return false;
	}

	// ------------------------------------------------------------------ polling

	private static void tick(Minecraft mc) {
		if (!enabled() || mc.player == null || busy) return;
		long every = viewing ? 2500 : 20_000;
		if (System.currentTimeMillis() - lastPoll < every) return;
		lastPoll = System.currentTimeMillis();
		busy = true;
		POOL.execute(() -> {
			try {
				poll();
			} finally {
				busy = false;
			}
		});
	}

	/** Refresh now (the screen's button). */
	public static void refresh() {
		lastPoll = 0;
	}

	private static boolean login() {
		String stage = "asking the Zenith server for a code";
		try {
			Minecraft mc = Minecraft.getInstance();
			var user = mc.getUser();
			HttpResponse<String> n = HTTP.send(get("/nonce"), HttpResponse.BodyHandlers.ofString());
			if (n.statusCode() != 200) return fail(stage, "the server answered " + n.statusCode());
			String serverId = JsonParser.parseString(n.body()).getAsJsonObject().get("serverId").getAsString();
			stage = "proving your account to Mojang's session server";
			mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), serverId);
			stage = "signing in to Zenith friends";
			JsonObject body = new JsonObject();
			body.addProperty("username", user.getName());
			body.addProperty("serverId", serverId);
			HttpResponse<String> r = HTTP.send(post("/social/login", body, null), HttpResponse.BodyHandlers.ofString());
			JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
			if (r.statusCode() != 200) return fail(stage, "the server answered " + r.statusCode() + (o.has("error") ? " (" + o.get("error").getAsString() + ")" : ""));
			token = o.get("token").getAsString();
			tokenExpires = o.get("expires").getAsLong();
			myUuid = o.get("uuid").getAsString();
			myName = o.get("name").getAsString();
			return true;
		} catch (Exception e) {
			Zenith.LOG.warn("Zenith friends sign-in failed while {}", stage, e);
			return fail(stage, e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()));
		}
	}

	private static boolean fail(String stage, String why) {
		connected = false;
		status = "Couldn't connect: it failed while " + stage + " — " + why;
		return false;
	}

	private static HttpRequest get(String path) {
		return HttpRequest.newBuilder(URI.create(Capes.WORKER + path)).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build();
	}

	private static HttpRequest post(String path, JsonObject body, String auth) {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(Capes.WORKER + path)).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith")
				.header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
		if (auth != null) b.header("Authorization", "Bearer " + auth);
		return b.build();
	}

	private static HttpRequest getAuthed(String path) {
		return HttpRequest.newBuilder(URI.create(Capes.WORKER + path)).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith")
				.header("Authorization", "Bearer " + token).GET().build();
	}

	private static boolean ensureSession() {
		if (!token.isEmpty() && System.currentTimeMillis() < tokenExpires - 60_000) return true;
		return login();
	}

	private static void poll() {
		try {
			if (!ensureSession()) return;
			HttpResponse<String> r = HTTP.send(getAuthed("/social/poll?after=" + (primed ? lastId : 0)), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() == 401) {
				token = "";
				if (!ensureSession()) return;
				r = HTTP.send(getAuthed("/social/poll?after=" + (primed ? lastId : 0)), HttpResponse.BodyHandlers.ofString());
			}
			if (r.statusCode() == 503) {
				connected = false;
				status = "Friends aren't set up on the Zenith server yet.";
				return;
			}
			if (r.statusCode() != 200) {
				fail("reading your friends", "the server answered " + r.statusCode());
				return;
			}
			JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
			List<Person> fr = people(o.getAsJsonArray("friends")), in = people(o.getAsJsonArray("incoming")), out = people(o.getAsJsonArray("outgoing"));
			Map<String, Integer> un = new HashMap<>();
			JsonObject u = o.getAsJsonObject("unread");
			for (String k : u.keySet()) un.put(k, u.get(k).getAsInt());
			// New requests since last time: a pop-up (not on the first look, which would announce old ones).
			if (primed) {
				for (Person p : in) if (incoming.stream().noneMatch(x -> x.uuid().equals(p.uuid()))) Toasts.show("§d" + p.name() + " sent you a Zenith friend request", 0xFFE879F9);
				for (Person p : fr) if (friends.stream().noneMatch(x -> x.uuid().equals(p.uuid())) && outgoing.stream().anyMatch(x -> x.uuid().equals(p.uuid())))
					Toasts.show("§d" + p.name() + " accepted your friend request", 0xFFE879F9);
			}
			for (JsonElement el : o.getAsJsonArray("messages")) {
				JsonObject m = el.getAsJsonObject();
				Msg msg = new Msg(m.get("id").getAsLong(), m.get("from").getAsString(), m.get("to").getAsString(), m.get("text").getAsString(), m.get("ts").getAsLong());
				String other = msg.from().equals(myUuid) ? msg.to() : msg.from();
				List<Msg> list = CHATS.computeIfAbsent(other, k -> Collections.synchronizedList(new ArrayList<>()));
				if (list.stream().noneMatch(x -> x.id() == msg.id())) {
					list.add(msg);
					if (primed && !msg.from().equals(myUuid) && !(viewing && other.equals(openChat))) {
						String who = fr.stream().filter(p -> p.uuid().equals(other)).map(Person::name).findFirst().orElse("A friend");
						Toasts.show("§d" + who + "§f: " + (msg.text().length() > 40 ? msg.text().substring(0, 40) + "…" : msg.text()), 0xFFE879F9);
					}
				}
				lastId = Math.max(lastId, msg.id());
			}
			primed = o.getAsJsonArray("messages").size() < 200;
			// Reading the open chat clears its unread count.
			if (viewing && !openChat.isEmpty() && un.getOrDefault(openChat, 0) > 0) {
				markRead(openChat);
				un.remove(openChat);
			}
			friends = fr;
			incoming = in;
			outgoing = out;
			unread = un;
			connected = true;
			status = "";
		} catch (Exception e) {
			Zenith.LOG.debug("Zenith friends poll failed", e);
			fail("reading your friends", e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()));
		}
	}

	private static List<Person> people(JsonArray a) {
		List<Person> l = new ArrayList<>();
		if (a == null) return l;
		for (JsonElement el : a) {
			JsonObject p = el.getAsJsonObject();
			l.add(new Person(p.get("uuid").getAsString(), p.get("name").getAsString(), p.has("online") && p.get("online").getAsBoolean()));
		}
		l.sort((x, y) -> x.online() != y.online() ? (x.online() ? -1 : 1) : x.name().compareToIgnoreCase(y.name()));
		return l;
	}

	// ------------------------------------------------------------------ actions

	private static void action(String path, JsonObject body, java.util.function.Consumer<String> done) {
		POOL.execute(() -> {
			String result;
			try {
				if (!ensureSession()) {
					done.accept(status);
					return;
				}
				HttpResponse<String> r = HTTP.send(post(path, body, token), HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() == 200) result = "ok";
				else {
					result = "failed (" + r.statusCode() + ")";
					try {
						result = JsonParser.parseString(r.body()).getAsJsonObject().get("error").getAsString();
					} catch (Exception ignored) {
					}
				}
			} catch (Exception e) {
				result = "couldn't reach the Zenith server (" + e.getClass().getSimpleName() + ")";
			}
			lastPoll = 0;
			done.accept(result);
		});
	}

	public static void request(String name, java.util.function.Consumer<String> done) {
		JsonObject b = new JsonObject();
		b.addProperty("name", name);
		action("/social/request", b, done);
	}

	public static void respond(String uuid, boolean accept) {
		JsonObject b = new JsonObject();
		b.addProperty("uuid", uuid);
		b.addProperty("accept", accept);
		action("/social/respond", b, s -> {
		});
	}

	public static void remove(String uuid) {
		JsonObject b = new JsonObject();
		b.addProperty("uuid", uuid);
		CHATS.remove(uuid);
		action("/social/remove", b, s -> {
		});
	}

	public static void send(String uuid, String text, java.util.function.Consumer<String> done) {
		JsonObject b = new JsonObject();
		b.addProperty("to", uuid);
		b.addProperty("text", text);
		action("/social/send", b, done);
	}

	public static void markRead(String uuid) {
		JsonObject b = new JsonObject();
		b.addProperty("with", uuid);
		POOL.execute(() -> {
			try {
				if (ensureSession()) HTTP.send(post("/social/read", b, token), HttpResponse.BodyHandlers.ofString());
			} catch (Exception ignored) {
			}
		});
		Map<String, Integer> un = new HashMap<>(unread);
		un.remove(uuid);
		unread = un;
	}

	/** Loads older messages for a chat the first time it's opened (the poll only brings new ones). */
	public static void loadHistory(String uuid) {
		if (HISTORY_LOADED.putIfAbsent(uuid, true) != null) return;
		POOL.execute(() -> {
			try {
				if (!ensureSession()) {
					HISTORY_LOADED.remove(uuid);
					return;
				}
				HttpResponse<String> r = HTTP.send(getAuthed("/social/history?with=" + uuid), HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() != 200) {
					HISTORY_LOADED.remove(uuid);
					return;
				}
				List<Msg> list = CHATS.computeIfAbsent(uuid, k -> Collections.synchronizedList(new ArrayList<>()));
				for (JsonElement el : JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("messages")) {
					JsonObject m = el.getAsJsonObject();
					Msg msg = new Msg(m.get("id").getAsLong(), m.get("from").getAsString(), m.get("to").getAsString(), m.get("text").getAsString(), m.get("ts").getAsLong());
					if (list.stream().noneMatch(x -> x.id() == msg.id())) list.add(msg);
				}
				synchronized (list) {
					list.sort((x, y) -> Long.compare(x.id(), y.id()));
				}
			} catch (Exception e) {
				HISTORY_LOADED.remove(uuid);
			}
		});
	}

	public static String myUuid() {
		return myUuid;
	}
}
