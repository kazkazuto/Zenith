package dev.zenith.share;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import dev.zenith.feature.Status;
import dev.zenith.feature.fx.Effects;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sharing particle cosmetics and statuses between Zenith users, through the Zenith Worker. Yours is sent when it
 * changes (at most every half minute) and every few minutes while worn; everyone else's is fetched every half minute.
 * The Mojang proof is the same as for capes, done once to get a pass that lasts half a day.
 */
public final class Looks {
	/** After a settings change; between updates of live values; and to stay listed while nothing changes. */
	private static final long SOON = 5_000, VALUES = 60_000, KEEP = 20 * 60_000;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final Gson GSON = new Gson();

	/** What someone else shows. */
	private record Look(Map<Effects.Slot, Config.Fx> fx, Status.Shown status) {
	}

	private static volatile Map<String, Look> others = Map.of();
	private static volatile boolean busy;
	private static final Backoff BACKOFF = new Backoff();
	private static long lastSend = -KEEP;
	private static int ticks;
	private static volatile String sent = "", sentSettings = "", token;
	private static volatile long tokenUntil;

	private Looks() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Looks::tick);
	}

	private static String key(UUID id) {
		return id.toString().replace("-", "");
	}

	public static Config.Fx fx(UUID id, Effects.Slot slot) {
		Look l = others.get(key(id));
		return l == null ? null : l.fx.get(slot);
	}

	public static Status.Shown status(UUID id) {
		Look l = others.get(key(id));
		return l == null ? null : l.status;
	}

	private static String mine() {
		JsonObject o = new JsonObject();
		JsonObject fx = new JsonObject();
		for (Effects.Slot slot : Effects.Slot.values()) {
			Config.Fx f = Config.get().fx(slot);
			if (!f.style.isEmpty()) fx.add(slot.name(), GSON.toJsonTree(f));
		}
		if (fx.size() > 0) o.add("fx", fx);
		Status.Shown status = Status.mine();
		if (status != null) o.add("status", GSON.toJsonTree(status));
		return o.toString();
	}

	/** What you've chosen, leaving out the live values that change by themselves. */
	private static String settings() {
		Config c = Config.get();
		return GSON.toJson(new Object[]{c.fxHead, c.fxBack, c.fxAura, c.statusOn ? Status.picked() : null});
	}

	private static void tick(Minecraft mc) {
		// Menus closed: clicking through colors and styles sends the result once, not every step.
		if (dev.zenith.core.DragSimOnly.hidden() || ++ticks % 40 != 0 || !Sync.combined() || busy || mc.level == null || mc.player == null || mc.screen != null || mc.hasSingleplayerServer() || !BACKOFF.ready()) return;
		long since = Util.getMillis() - lastSend;
		if (since < SOON || Config.get().statusOn && Status.mine() == null) return;
		String want = mine(), settings = settings();
		boolean wearing = !want.equals("{}");
		// Never wore anything: nothing to send, not even an empty one.
		if (!wearing && sent.isEmpty()) return;
		boolean due = !settings.equals(sentSettings) || since >= KEEP || since >= VALUES && Sync.near() && !want.equals(sent);
		if (!due) return;
		lastSend = Util.getMillis();
		run(() -> {
			send(want);
			sentSettings = settings;
		});
	}

	private interface Call {
		void run() throws Exception;
	}

	private static void run(Call call) {
		busy = true;
		Thread t = new Thread(() -> {
			try {
				call.run();
				BACKOFF.worked();
			} catch (Exception e) {
				Zenith.LOG.debug("Sharing looks failed", e);
				BACKOFF.failed();
			} finally {
				busy = false;
			}
		}, "Zenith looks");
		t.setDaemon(true);
		t.start();
	}

	private static HttpRequest.Builder request(String path) {
		return HttpRequest.newBuilder(URI.create(Capes.WORKER + path)).timeout(Duration.ofSeconds(12)).header("User-Agent", dev.zenith.cape.Capes.AGENT);
	}

	private static String body(HttpRequest request) throws Exception {
		HttpResponse<String> r = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
		if (r.statusCode() == 401) token = null;
		if (r.statusCode() != 200) throw new java.io.IOException(r.uri().getPath() + " answered " + r.statusCode());
		return r.body();
	}

	private static void send(String want) throws Exception {
		post("/looks",want);
		sent = want.equals("{}") ? "" : want;
	}

	/** Proof of who you are for Zenith's own servers. Signs in when needed, so never call it on the game thread. */
	public static synchronized String session() throws Exception {
		if (token == null || System.currentTimeMillis() > tokenUntil) {
			var user = Minecraft.getInstance().getUser();
			String serverId = JsonParser.parseString(body(request("/nonce").GET().build())).getAsJsonObject().get("serverId").getAsString();
			Minecraft.getInstance().services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), dev.zenith.core.SignInCode.check(serverId));
			JsonObject login = new JsonObject();
			login.addProperty("username", user.getName());
			login.addProperty("serverId", serverId);
			JsonObject got = JsonParser.parseString(body(request("/social/login").header("content-type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(login.toString())).build())).getAsJsonObject();
			token = got.get("token").getAsString();
			tokenUntil = got.get("expires").getAsLong() - 60_000;
		}
		return token;
	}

	/** Drops a session a server turned down. */
	public static void expired() {
		token = null;
	}

	/** Share the verified cosmetic session, including when friends are turned off. */
	static synchronized String post(String path, String payload) throws Exception {
		session();
		return body(request(path).header("content-type", "application/json").header("authorization", "Bearer " + token)
				.POST(HttpRequest.BodyPublishers.ofString(payload)).build());
	}

	/** Everyone's particles and statuses, from the shared fetch. */
	static void apply(JsonObject all) {
		if (all == null) return;
		Map<String, Look> found = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : all.entrySet()) {
			// Someone else's words: anything odd in one person's entry drops that entry only.
			try {
				JsonObject o = e.getValue().getAsJsonObject();
				Map<Effects.Slot, Config.Fx> fx = new HashMap<>();
				if (o.has("fx")) for (Map.Entry<String, JsonElement> f : o.getAsJsonObject("fx").entrySet()) {
					Config.Fx read = GSON.fromJson(f.getValue(), Config.Fx.class);
					read.clean();
					fx.put(Effects.Slot.valueOf(f.getKey()), read);
				}
				Status.Shown status = o.has("status") ? GSON.fromJson(o.get("status"), Status.Shown.class) : null;
				found.put(e.getKey(), new Look(fx, status == null ? null : status.clean()));
			} catch (RuntimeException ignored) {
				// skip it
			}
		}
		others = found;
	}
}
