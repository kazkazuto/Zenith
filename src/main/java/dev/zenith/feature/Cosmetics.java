package dev.zenith.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Collectibles: cosmetics you unlock (the pirate token unlocks a gold name, a golden aura, a golden trail and the
 * pirate capes), kept forever, each switched on or off as you like. What you've unlocked and switched on is shared
 * through the Zenith Worker, so other Zenith users see your gold name and sparkles too.
 */
public final class Cosmetics {
	/** Every collectible set, by the unlock that gives it. More can be added here. */
	public record Item(String key, String unlock, String name, String description) {
	}

	public static final List<Item> ITEMS = List.of(
			new Item("goldname", "pirate", "Gold name", "Your name in shining animated gold, in chat, the tab list and over your head, for every Zenith user."),
			new Item("aura", "pirate", "Golden aura", "Gold sparkles drifting around you, which other Zenith users see too."),
			new Item("trail", "pirate", "Golden trail", "A trail of gold dust behind you as you move, which other Zenith users see too."));

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final Random RANDOM = new Random();
	/** Everyone's switched-on cosmetics, by lower-case name and by UUID (no dashes). */
	private static volatile Set<String> goldNames = Set.of();
	private static volatile Map<String, Set<String>> byUuid = Map.of();
	private static long lastPoll = -60_000, lastPublishTry;
	private static String published;
	private static volatile boolean busy;

	private Cosmetics() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Cosmetics::tick);
	}

	public static boolean unlocked(String unlock) {
		return Config.get().unlocks.contains(unlock);
	}

	/** Whether you have this cosmetic switched on (and unlocked). */
	public static boolean on(String key) {
		Config c = Config.get();
		for (Item i : ITEMS) if (i.key.equals(key)) return unlocked(i.unlock) && !c.cosmeticsOff.contains(key);
		return false;
	}

	public static void set(String key, boolean on) {
		Config c = Config.get();
		if (on) c.cosmeticsOff.remove(key);
		else if (!c.cosmeticsOff.contains(key)) c.cosmeticsOff.add(key);
		Config.save();
	}

	/** Unlocks a set for good (found a pirate token). Shared with the Worker as soon as it can be. */
	public static void unlock(String unlock) {
		Config c = Config.get();
		if (!c.unlocks.contains(unlock)) c.unlocks.add(unlock);
		Config.save();
		published = null;
		lastPublishTry = 0;
	}

	/** Lower-case names showing a gold name right now: everyone's from the Worker, and yours straight away. */
	public static Set<String> goldNames() {
		Minecraft mc = Minecraft.getInstance();
		if (on("goldname") && mc.getUser() != null) {
			String me = mc.getUser().getName().toLowerCase(Locale.ROOT);
			if (!goldNames.contains(me)) {
				Set<String> s = new HashSet<>(goldNames);
				s.add(me);
				return s;
			}
		} else if (mc.getUser() != null && goldNames.contains(mc.getUser().getName().toLowerCase(Locale.ROOT))) {
			Set<String> s = new HashSet<>(goldNames);
			s.remove(mc.getUser().getName().toLowerCase(Locale.ROOT));
			return s;
		}
		return goldNames;
	}

	private static Set<String> wornBy(Player p) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && p.getUUID().equals(mc.player.getUUID())) {
			Set<String> mine = new HashSet<>();
			for (Item i : ITEMS) if (on(i.key)) mine.add(i.key);
			return mine;
		}
		return byUuid.getOrDefault(p.getUUID().toString().replace("-", ""), Set.of());
	}

	private static void tick(Minecraft mc) {
		long now = Util.getMillis();
		if (!busy && now - lastPoll > 60_000) {
			lastPoll = now;
			busy = true;
			Thread t = new Thread(Cosmetics::poll, "Zenith cosmetics");
			t.setDaemon(true);
			t.start();
		}
		String want = state();
		if (!want.equals(published) && !busy && now - lastPublishTry > 20_000 && mc.getUser() != null && !Config.get().unlocks.isEmpty()) {
			lastPublishTry = now;
			busy = true;
			Thread t = new Thread(() -> publish(want), "Zenith cosmetics publish");
			t.setDaemon(true);
			t.start();
		}
		if (mc.level == null || mc.player == null || mc.isPaused()) return;
		for (Player p : mc.level.players()) {
			if (p.isInvisible() || p.distanceToSqr(mc.player) > 48 * 48) continue;
			Set<String> on = wornBy(p);
			if (on.isEmpty()) continue;
			boolean me = p == mc.player && mc.options.getCameraType().isFirstPerson();
			if (on.contains("aura") && !me) aura(mc, p, now);
			if (on.contains("trail")) trail(mc, p);
		}
	}

	private static final int[] GOLDS = {0xFFD34D, 0xFFB52E, 0xFFE89A, 0xE8A21A};

	/** Gold sparkles circling the player, rising slowly. */
	private static void aura(Minecraft mc, Player p, long now) {
		for (int k = 0; k < 2; k++) {
			double a = now / 600.0 + k * Math.PI + RANDOM.nextDouble() * 0.6;
			double r = 0.65 + RANDOM.nextDouble() * 0.15;
			double y = p.getY() + 0.1 + RANDOM.nextDouble() * 1.9;
			mc.level.addParticle(new DustParticleOptions(GOLDS[RANDOM.nextInt(GOLDS.length)], 0.7f + RANDOM.nextFloat() * 0.4f),
					p.getX() + Math.cos(a) * r, y, p.getZ() + Math.sin(a) * r, 0, 0.02, 0);
		}
		if (RANDOM.nextInt(6) == 0)
			mc.level.addParticle(ParticleTypes.WAX_ON, p.getX() + RANDOM.nextGaussian() * 0.4, p.getY() + 0.3 + RANDOM.nextDouble() * 1.6, p.getZ() + RANDOM.nextGaussian() * 0.4, 0, 0.3, 0);
	}

	/** Gold dust left behind while moving. */
	private static void trail(Minecraft mc, Player p) {
		Vec3 d = p.position().subtract(p.xo, p.yo, p.zo);
		if (d.lengthSqr() < 0.0009) return;
		for (int k = 0; k < 3; k++) {
			double f = RANDOM.nextDouble();
			mc.level.addParticle(new DustParticleOptions(GOLDS[RANDOM.nextInt(GOLDS.length)], 0.9f + RANDOM.nextFloat() * 0.5f),
					p.xo + d.x * f + RANDOM.nextGaussian() * 0.15, p.yo + 0.1 + RANDOM.nextDouble() * 0.25, p.zo + d.z * f + RANDOM.nextGaussian() * 0.15, 0, 0.01, 0);
		}
		if (RANDOM.nextInt(4) == 0) mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, p.xo, p.yo + 0.2, p.zo, 0, 0.05, 0);
	}

	/** What we tell the Worker: unlocks and switched-on cosmetics. */
	private static String state() {
		Config c = Config.get();
		StringBuilder b = new StringBuilder(String.join(",", c.unlocks)).append('|');
		for (Item i : ITEMS) if (on(i.key)) b.append(i.key).append(',');
		return b.toString();
	}

	private static void poll() {
		try {
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/cosmetics")).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build(),
					HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) return;
			JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
			Set<String> gold = new HashSet<>();
			Map<String, Set<String>> by = new HashMap<>();
			for (Map.Entry<String, JsonElement> e : o.entrySet()) {
				JsonObject p = e.getValue().getAsJsonObject();
				Set<String> on = new HashSet<>();
				if (p.has("on")) for (JsonElement x : p.getAsJsonArray("on")) on.add(x.getAsString());
				by.put(e.getKey(), on);
				if (on.contains("goldname") && p.has("name")) gold.add(p.get("name").getAsString().toLowerCase(Locale.ROOT));
			}
			goldNames = gold;
			byUuid = by;
		} catch (Exception e) {
			Zenith.LOG.debug("Cosmetics unavailable", e);
		} finally {
			busy = false;
		}
	}

	private static void publish(String want) {
		try {
			Minecraft mc = Minecraft.getInstance();
			var user = mc.getUser();
			HttpResponse<String> n = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/nonce")).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build(),
					HttpResponse.BodyHandlers.ofString());
			if (n.statusCode() != 200) return;
			String serverId = JsonParser.parseString(n.body()).getAsJsonObject().get("serverId").getAsString();
			mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), serverId);
			JsonObject body = new JsonObject();
			body.addProperty("username", user.getName());
			body.addProperty("serverId", serverId);
			JsonArray un = new JsonArray();
			for (String u : Config.get().unlocks) un.add(u);
			body.add("unlocks", un);
			JsonArray on = new JsonArray();
			for (Item i : ITEMS) if (on(i.key)) on.add(i.key);
			body.add("on", on);
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/cosmetics")).timeout(Duration.ofSeconds(15)).header("User-Agent", "Zenith")
					.header("content-type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() == 200) {
				published = want;
				lastPoll = 0;
			}
		} catch (Exception e) {
			Zenith.LOG.debug("Cosmetics publish failed", e);
		} finally {
			busy = false;
		}
	}
}
