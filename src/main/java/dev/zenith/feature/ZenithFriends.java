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

	/** Sends go on their own thread, so a slow poll never holds a message back. */
	private static final ExecutorService SENDER = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Zenith friends send");
		t.setDaemon(true);
		return t;
	});
	/** Messages shown the moment they're sent get a temporary negative id until the server gives the real one. */
	private static final java.util.concurrent.atomic.AtomicLong LOCAL_ID = new java.util.concurrent.atomic.AtomicLong();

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
	/** When a message was last sent or received. */
	private static volatile long lastNews;
	private static volatile boolean viewing;
	private static volatile boolean primed, announced;
	private static volatile String openChat = "";

	private ZenithFriends() {
	}

	public static void init() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(ZenithFriends::tick);
	}

	// ------------------------------------------------------------------ what the screen reads

	public static boolean enabled() {
		return Config.get().zenithFriends && !dev.zenith.core.Gate.locked();
	}

	public static void enable() {
		Config.get().zenithFriends = true;
		Config.save();
		lastPoll = 0;
	}

	public static java.util.concurrent.CompletableFuture<java.net.http.WebSocket> openEmotes(String room,java.net.http.WebSocket.Listener listener) {
		if(!enabled() || !connected || token.isBlank() || tokenExpires<=System.currentTimeMillis()+5000)
			return java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException("Offline"));
		return HTTP.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(6))
			.header("Authorization","Bearer "+token).header("X-Zenith-Room",room).header("User-Agent",Capes.AGENT)
			.buildAsync(java.net.URI.create(Capes.WORKER.replace("https://","wss://")+"/social/emotes"),listener);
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
		// Quick while a conversation is going, whether or not it's on screen; slower with a friend online but quiet,
		// slower still with nobody online, and rarely when you have nobody to hear from.
		long now = System.currentTimeMillis();
		boolean talking = now - lastNews < 2 * 60_000;
		long every = viewing ? talking ? 1_000 : 2_000
				: friends.isEmpty() && incoming.isEmpty() && outgoing.isEmpty() ? 2 * 60_000
				: talking ? 1_500 : friends.stream().anyMatch(Person::online) ? 4_000 : 15_000;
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
			mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), dev.zenith.core.SignInCode.check(serverId));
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
		return HttpRequest.newBuilder(URI.create(Capes.WORKER + path)).timeout(Duration.ofSeconds(10)).header("User-Agent", dev.zenith.cape.Capes.AGENT).GET().build();
	}

	private static HttpRequest post(String path, JsonObject body, String auth) {
		HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(Capes.WORKER + path)).timeout(Duration.ofSeconds(10)).header("User-Agent", dev.zenith.cape.Capes.AGENT)
				.header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()));
		if (auth != null) b.header("Authorization", "Bearer " + auth);
		return b.build();
	}

	private static HttpRequest getAuthed(String path) {
		return HttpRequest.newBuilder(URI.create(Capes.WORKER + path)).timeout(Duration.ofSeconds(10)).header("User-Agent", dev.zenith.cape.Capes.AGENT)
				.header("Authorization", "Bearer " + token).GET().build();
	}

	private static boolean ensureSession() {
		if (!token.isEmpty() && System.currentTimeMillis() < tokenExpires - 60_000) return true;
		return login();
	}

	private static void poll() {
		try {
			if (!ensureSession()) return;
			HttpResponse<String> r = HTTP.send(getAuthed("/social/poll?after=" + lastId), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() == 401) {
				token = "";
				if (!ensureSession()) return;
				r = HTTP.send(getAuthed("/social/poll?after=" + lastId), HttpResponse.BodyHandlers.ofString());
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
				synchronized (list) {
					if (list.stream().noneMatch(x -> x.id() == msg.id())) {
						// Your own message coming back replaces the copy shown when you sent it.
						int pending = -1;
						if (msg.from().equals(myUuid)) {
							for (int i = 0; i < list.size(); i++) {
								Msg item = list.get(i);
								if (item.id() < 0 && item.text().equals(msg.text())) {
									pending = i;
									break;
								}
							}
						}
						if (pending >= 0) list.set(pending, msg);
						else list.add(msg);
						if (primed && !msg.from().equals(myUuid) && !(viewing && other.equals(openChat))) {
							String who = fr.stream().filter(p -> p.uuid().equals(other)).map(Person::name).findFirst().orElse("A friend");
							dev.zenith.ui.MessageToasts.push(other, who, dev.zenith.feature.ChatPictures.idOf(msg.text()) != null ? "Sent a picture" : msg.text());
						}
					}
				}
				lastId = Math.max(lastId, msg.id());
				if (primed) lastNews = System.currentTimeMillis();
			}
			// What arrived while you were away, said once when the game first hears from the server.
			if (!announced) {
				announced = true;
				int waiting = un.values().stream().mapToInt(Integer::intValue).sum();
				if (waiting > 0) Toasts.show("§d" + waiting + " unread message" + (waiting == 1 ? "" : "s") + " in Zenith friends", 0xFFE879F9);
			}
			// A full page needs another poll from its last ID, including during initial sync.
			if (o.getAsJsonArray("messages").size() < 200) primed = true;
			else lastPoll = 0;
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

	// Serialized on SENDER. Never stall rendering, polling or playback of notifications.
	private static long nextText, nextPicture;

	private static HttpResponse<String> deliver(HttpRequest request, boolean picture) throws Exception {
		for (int attempt = 0; ; attempt++) {
			long delay = (picture ? nextPicture : nextText) - net.minecraft.util.Util.getMillis();
			if (delay > 0) Thread.sleep(delay);
			HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
			boolean cooldown = response.statusCode() == 429 && response.body().contains("slow down a little");
			if (response.statusCode() == 200 || cooldown) {
				long now = net.minecraft.util.Util.getMillis();
				nextText = now + 625;
				if (picture) nextPicture = now + 3050;
			}
			if (!cooldown || attempt >= 2) return response;
		}
	}

	public static void send(String uuid, String text, java.util.function.Consumer<String> done) {
		JsonObject b = new JsonObject();
		b.addProperty("to", uuid);
		b.addProperty("text", text);
		lastNews = System.currentTimeMillis();
		// Shown at once, before the server has heard of it; the real one replaces it (or it goes if the send fails).
		Msg local = new Msg(-LOCAL_ID.incrementAndGet(), myUuid, uuid, text, System.currentTimeMillis());
		List<Msg> list = CHATS.computeIfAbsent(uuid, k -> Collections.synchronizedList(new ArrayList<>()));
		list.add(local);
		SENDER.execute(() -> {
			String result;
			long id = 0, ts = local.ts();
			try {
				if (!ensureSession()) {
					list.remove(local);
					done.accept(status);
					return;
				}
				HttpResponse<String> r = deliver(post("/social/send", b, token), false);
				if (r.statusCode() == 200) {
					result = "ok";
					try {
						JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
						id = o.get("id").getAsLong();
						ts = o.get("ts").getAsLong();
					} catch (Exception ignored) {
					}
				} else {
					result = "failed (" + r.statusCode() + ")";
					try {
						result = JsonParser.parseString(r.body()).getAsJsonObject().get("error").getAsString();
					} catch (Exception ignored) {
					}
				}
			} catch (Exception e) {
				result = "couldn't reach the Zenith server (" + e.getClass().getSimpleName() + ")";
			}
			synchronized (list) {
				int at = list.indexOf(local);
				if (!result.equals("ok")) list.remove(local);
				else if (id > 0) {
					// The poll may have brought the real message already, and removed this copy.
					final long real = id;
					if (list.stream().anyMatch(x -> x.id() == real)) list.remove(local);
					else if (at >= 0) list.set(at, new Msg(real, local.from(), local.to(), local.text(), ts));
				}
			}
			lastPoll = 0;
			done.accept(result);
		});
	}

	/** Sends a picture, already a small enough PNG. */
	public static void sendPicture(String uuid, byte[] png, java.util.function.Consumer<String> done) {
		lastNews = System.currentTimeMillis();
		SENDER.execute(() -> {
			String result;
			try {
				if (!ensureSession()) {
					done.accept(status);
					return;
				}
				HttpRequest request = HttpRequest.newBuilder(URI.create(Capes.WORKER + "/social/picture?to=" + uuid)).timeout(Duration.ofSeconds(30))
						.header("User-Agent", dev.zenith.cape.Capes.AGENT).header("Authorization", "Bearer " + token).header("content-type", "image/png")
						.POST(HttpRequest.BodyPublishers.ofByteArray(png)).build();
				HttpResponse<String> r = deliver(request, true);
				if (r.statusCode() == 200) result = "ok";
				else if (r.statusCode() == 404) result = "server needs an update";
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

	/** A picture's PNG, or null. Asks the server, so not for the game thread. */
	public static byte[] picture(String id) {
		try {
			if (!ensureSession()) return null;
			HttpResponse<byte[]> r = HTTP.send(getAuthed("/social/picture?id=" + id), HttpResponse.BodyHandlers.ofByteArray());
			return r.statusCode() == 200 ? r.body() : null;
		} catch (Exception e) {
			Zenith.LOG.debug("Couldn't fetch a picture", e);
			return null;
		}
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
					synchronized (list) {
						if (list.stream().noneMatch(x -> x.id() == msg.id())) list.add(msg);
					}
				}
				synchronized (list) {
					list.sort(java.util.Comparator.comparingLong(x -> x.id() < 0 ? Long.MAX_VALUE : x.id()));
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
