package dev.zenith.share;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import dev.zenith.feature.Afk;
import dev.zenith.feature.Badges;
import dev.zenith.feature.Cosmetics;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Everything other Zenith users show (capes, collectibles, badges, particles and statuses) in one request to the
 * Zenith Worker: every half minute with Zenith users around you (and at once when one turns up), every few minutes
 * without, including in an empty lobby for cross-server chat. Singleplayer stays offline. A Worker without /sync yet is asked list by list, far less often.
 */
public final class Sync {
	private static final long NEAR = 30_000, ALONE = 3 * 60_000, AWAY = 10 * 60_000, ARRIVAL = 10_000;
	/** The pace without /sync, where each look is four requests. */
	private static final long LISTS_NEAR = 3 * 60_000, LISTS_ALONE = 10 * 60_000;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final Backoff BACKOFF = new Backoff();

	private static volatile boolean busy;
	/** Whether the Worker answers /sync; false after a 404, until the next launch. */
	private static volatile boolean combined = true;
	private static long last = -AWAY;
	private static boolean near;
	private static int ticks;
	/** Zenith users in your world at the last check, to notice one turning up. */
	private static Set<UUID> around = Set.of();
	private static boolean arrived;

	private Sync() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Sync::tick);
	}

	/** False once the Worker has shown it doesn't have the shared fetch, and so no statuses or particles either. */
	static boolean combined() {
		return combined;
	}

	/** Whether another Zenith user is in your world. */
	static boolean near() {
		return near;
	}

	private static void tick(Minecraft mc) {
		if (dev.zenith.core.DragSimOnly.hidden() || ++ticks % 40 != 0 || mc.level == null || mc.player == null || mc.hasSingleplayerServer()) return;
		Set<UUID> here = new HashSet<>();
		for (Player p : mc.level.players()) {
			if (p == mc.player) continue;
			if (Badges.isUser(p.getUUID())) here.add(p.getUUID());
		}
		near = !here.isEmpty();
		if (!around.containsAll(here)) arrived = true;
		around = here;
		boolean away = Afk.active() || !mc.isWindowActive();
		long every = away ? AWAY : near ? combined ? NEAR : LISTS_NEAR : combined ? ALONE : LISTS_ALONE;
		if (arrived && !away && combined) every = ARRIVAL;
		if (busy || !BACKOFF.ready() || Util.getMillis() - last < every) return;
		last = Util.getMillis();
		arrived = false;
		busy = true;
		Thread t = new Thread(Sync::fetch, "Zenith sync");
		t.setDaemon(true);
		t.start();
	}

	private static HttpResponse<String> get(String path) throws Exception {
		return HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + path)).timeout(Duration.ofSeconds(10))
				.header("User-Agent", dev.zenith.cape.Capes.AGENT).GET().build(), HttpResponse.BodyHandlers.ofString());
	}

	private static JsonObject list(String path) throws Exception {
		HttpResponse<String> r = get(path);
		if (r.statusCode() != 200) throw new java.io.IOException(path + " answered " + r.statusCode());
		return JsonParser.parseString(r.body()).getAsJsonObject();
	}

	private static void fetch() {
		try {
			if (combined) {
				HttpResponse<String> r = get("/sync");
				if (r.statusCode() == 404) combined = false;
				else if (r.statusCode() != 200) throw new java.io.IOException("/sync answered " + r.statusCode());
				else {
					JsonObject all = JsonParser.parseString(r.body()).getAsJsonObject();
					Capes.apply(all.getAsJsonObject("capes"));
					Cosmetics.apply(all.getAsJsonObject("cosmetics"));
					Badges.apply(all.getAsJsonObject("badges"));
					Looks.apply(all.getAsJsonObject("looks"));
					if (all.get("rainbowOff") instanceof com.google.gson.JsonArray hidden)
						Minecraft.getInstance().execute(() -> RainbowNames.apply(hidden));
				}
			}
			if (!combined) {
				Capes.apply(list("/capes"));
				Cosmetics.apply(list("/cosmetics"));
				if (Config.get().badges) Badges.apply(list("/badges"));
			}
			BACKOFF.worked();
		} catch (Exception e) {
			Zenith.LOG.debug("Zenith sync failed", e);
			BACKOFF.failed();
		} finally {
			busy = false;
		}
	}
}
