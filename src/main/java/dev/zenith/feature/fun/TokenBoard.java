package dev.zenith.feature.fun;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The pirate token leaderboard: each find is counted on the Zenith Worker (proved with the same Mojang check as capes),
 * and {@code /z leaderboard} lists who has found one and how many times. A find made while the Worker can't be reached
 * is kept and sent later.
 */
public final class TokenBoard {
	/** One player on the board. */
	public record Entry(String name, int count, long last) {
	}

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static boolean sending;
	private static long lastTry;
	private static final dev.zenith.share.Backoff RETRY = new dev.zenith.share.Backoff();

	private TokenBoard() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (Config.get().pendingTokenFinds <= 0 || sending || !RETRY.ready() || mc.getUser() == null || Util.getMillis() - lastTry < 30_000) return;
			lastTry = Util.getMillis();
			sending = true;
			Thread t = new Thread(TokenBoard::send, "Zenith token find");
			t.setDaemon(true);
			t.start();
		});
	}

	/** A token was found: counted on the board (now, or once the Worker can be reached). */
	public static void found() {
		Config.get().pendingTokenFinds++;
		Config.save();
		lastTry = 0;
	}

	private static void send() {
		try {
			Minecraft mc = Minecraft.getInstance();
			var user = mc.getUser();
			HttpResponse<String> n = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/nonce")).timeout(Duration.ofSeconds(10)).header("User-Agent", dev.zenith.cape.Capes.AGENT).GET().build(),
					HttpResponse.BodyHandlers.ofString());
			if (n.statusCode() != 200) return;
			String serverId = JsonParser.parseString(n.body()).getAsJsonObject().get("serverId").getAsString();
			mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), dev.zenith.core.SignInCode.check(serverId));
			JsonObject body = new JsonObject();
			body.addProperty("username", user.getName());
			body.addProperty("serverId", serverId);
			int finds = Math.min(5, Config.get().pendingTokenFinds);
			body.addProperty("finds", finds);
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/tokens")).timeout(Duration.ofSeconds(15)).header("User-Agent", dev.zenith.cape.Capes.AGENT)
					.header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) RETRY.failed();
			else mc.execute(() -> {
				RETRY.worked();
				Config.get().pendingTokenFinds = Math.max(0, Config.get().pendingTokenFinds - finds);
				Config.save();
			});
		} catch (Exception e) {
			Zenith.LOG.debug("Couldn't send a token find", e);
			RETRY.failed();
		} finally {
			sending = false;
		}
	}

	/**
	 * The board, most finds first; {@code done} gets null when the Worker can't be reached. A Worker without the board
	 * yet still says who has unlocked the pirate set, counted once each.
	 */
	public static void load(Consumer<List<Entry>> done) {
		Thread t = new Thread(() -> {
			List<Entry> out = null;
			try {
				HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/tokens")).timeout(Duration.ofSeconds(10)).header("User-Agent", dev.zenith.cape.Capes.AGENT).GET().build(),
						HttpResponse.BodyHandlers.ofString());
				if (r.statusCode() == 200) out = read(JsonParser.parseString(r.body()).getAsJsonObject(), false);
				else {
					HttpResponse<String> c = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/cosmetics")).timeout(Duration.ofSeconds(10)).header("User-Agent", dev.zenith.cape.Capes.AGENT).GET().build(),
							HttpResponse.BodyHandlers.ofString());
					if (c.statusCode() == 200) out = read(JsonParser.parseString(c.body()).getAsJsonObject(), true);
				}
			} catch (Exception e) {
				Zenith.LOG.debug("Couldn't load the token board", e);
			}
			List<Entry> result = out;
			Minecraft.getInstance().execute(() -> done.accept(result));
		}, "Zenith token board");
		t.setDaemon(true);
		t.start();
	}

	private static List<Entry> read(JsonObject o, boolean cosmetics) {
		List<Entry> out = new ArrayList<>();
		for (var e : o.entrySet()) {
			if (!e.getValue().isJsonObject()) continue;
			JsonObject p = e.getValue().getAsJsonObject();
			String name = p.has("name") ? p.get("name").getAsString() : e.getKey();
			if (cosmetics) {
				boolean has = false;
				if (p.has("unlocks")) for (JsonElement u : p.getAsJsonArray("unlocks")) has |= u.getAsString().equals("pirate");
				if (has) out.add(new Entry(name, 1, 0));
			} else out.add(new Entry(name, p.has("count") ? p.get("count").getAsInt() : 0, p.has("last") ? p.get("last").getAsLong() : 0));
		}
		out.sort(Comparator.comparingInt(Entry::count).reversed().thenComparing(Entry::last).thenComparing(x -> x.name().toLowerCase(Locale.ROOT)));
		return out;
	}
}
