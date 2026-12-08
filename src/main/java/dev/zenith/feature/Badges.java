package dev.zenith.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import dev.zenith.core.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Zenith badges: a small mark before the names of everyone playing with Zenith, in the tab list, over their heads and
 * on the name tags the server floats over players. Each Zenith user checks in with the Worker now and then
 * ({@code POST /hello}); everyone reads who's been around lately ({@code GET /badges}). The marks are glyphs of a
 * bitmap font (assets/zenith/font/badge.json), so they sit in the text like a letter and keep any name's colors.
 */
public final class Badges {
	/** A badge: its id, the name shown, and its glyph in the badge font. */
	public record Badge(String id, String name, String glyph) {
	}

	/** Every badge, in the order the picker shows them. Pirate is only for those who've found a pirate token. */
	public static final List<Badge> ALL = List.of(
			new Badge("zenith", "Zenith", "\ue000"),
			new Badge("star", "Gold Star", "\ue001"),
			new Badge("crown", "Crown", "\ue002"),
			new Badge("heart", "Heart", "\ue003"),
			new Badge("diamond", "Diamond", "\ue004"),
			new Badge("flame", "Flame", "\ue005"),
			new Badge("moon", "Moon", "\ue006"),
			new Badge("bolt", "Bolt", "\ue007"),
			new Badge("shield", "Shield", "\ue008"),
			new Badge("pirate", "Pirate", "\ue009"));
	public static final Map<String, String> GLYPHS = glyphs();

	private static Map<String, String> glyphs() {
		Map<String, String> m = new java.util.LinkedHashMap<>();
		for (Badge b : ALL) m.put(b.id(), b.glyph());
		return java.util.Collections.unmodifiableMap(m);
	}

	/** Whether you may wear this badge: all of them, except Pirate until you've found a pirate token. */
	public static boolean allowed(String id) {
		return GLYPHS.containsKey(id) && (!id.equals("pirate") || Config.get().unlocks.contains("pirate"));
	}

	/** Picks your badge and tells the Worker soon, so other Zenith users see it within a couple of minutes. */
	public static void pick(String id) {
		if (!allowed(id)) return;
		Config.get().badge = id;
		Config.save();
		lastHello = 0;
	}
	private static final Style FONT = Style.EMPTY.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(Zenith.ID, "badge")));
	private static final Pattern WORD = Pattern.compile("\\w{3,16}");
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final long HELLO_EVERY = 15 * 60_000, POLL_EVERY = 2 * 60_000;

	/** Zenith users lately: account (no dashes) to badge id. */
	private static volatile Map<String, String> users = Map.of();
	private static long lastHello, lastPoll, lastScan;
	private static volatile boolean busy;
	private static final Map<Integer, Component> seen = new HashMap<>();

	private Badges() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.getUser() == null) return;
			long now = Util.getMillis();
			if (!busy && (lastHello == 0 || now - lastHello > HELLO_EVERY) && mc.getConnection() != null) {
				lastHello = now;
				busy = true;
				Thread.ofVirtual().name("Zenith hello").start(Badges::hello);
			} else if (!busy && now - lastPoll > POLL_EVERY) {
				lastPoll = now;
				busy = true;
				Thread.ofVirtual().name("Zenith badges").start(Badges::poll);
			}
			if (now - lastScan > 1000 && mc.level != null) {
				lastScan = now;
				floatingTags(mc);
			}
		});
	}

	private static boolean on() {
		return Config.get().badges;
	}

	/** The badge (glyph id) this account shows, or null. Yours always shows while the setting is on. */
	public static String badgeOf(UUID id) {
		if (!on() || id == null) return null;
		Minecraft mc = Minecraft.getInstance();
		if (mc.getUser() != null && id.equals(mc.getUser().getProfileId())) return mine();
		return users.get(id.toString().replace("-", ""));
	}

	/** The badge you picked (only the Zenith badge for now). */
	public static String mine() {
		String b = Config.get().badge;
		return allowed(b) ? b : "zenith";
	}

	/** The mark itself, as text in the badge font. */
	public static Component mark(String badge) {
		return Component.literal(GLYPHS.getOrDefault(badge, "\ue000")).withStyle(FONT);
	}

	/** A name with its owner's badge in front, or as it was. */
	public static Component badged(UUID id, Component name) {
		if (name == null) return null;
		String b = badgeOf(holder(id, name));
		if (b == null || GLYPHS.values().stream().anyMatch(Text.plain(name)::startsWith)) return name;
		return Component.empty().append(mark(b)).append(" ").append(name);
	}

	/** The tab list name with its badge. */
	public static Component badged(PlayerInfo info, Component name) {
		return badged(info.getProfile().id(), name);
	}

	/** Whose name this is: the account itself if it's a Zenith user, else a Zenith user named in the text. */
	private static UUID holder(UUID id, Component name) {
		Minecraft mc = Minecraft.getInstance();
		if (id != null && (badgeOf(id) != null)) return id;
		if (mc.getConnection() == null) return id;
		Matcher m = WORD.matcher(Text.plain(name));
		while (m.find()) {
			String word = m.group();
			if (mc.getUser() != null && word.equalsIgnoreCase(mc.getUser().getName())) return mc.getUser().getProfileId();
			PlayerInfo info = mc.getConnection().getPlayerInfo(word);
			if (info != null && badgeOf(info.getProfile().id()) != null) return info.getProfile().id();
		}
		return id;
	}

	/**
	 * Badges the name tags the server floats over players (text displays and named armor stands standing on or
	 * riding a Zenith user). A tag is only rewritten when the server changes it.
	 */
	private static void floatingTags(Minecraft mc) {
		if (!on()) return;
		Map<String, Player> here = new HashMap<>();
		for (Player p : mc.level.players()) if (badgeOf(p.getUUID()) != null) here.put(p.getGameProfile().name().toLowerCase(Locale.ROOT), p);
		if (here.isEmpty()) return;
		if (seen.size() > 4096) seen.clear();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof Player) continue;
			Component text = e instanceof Display.TextDisplay td ? td.getEntityData().get(Display.TextDisplay.DATA_TEXT_ID)
					: e.isCustomNameVisible() ? e.getCustomName() : null;
			if (text == null || seen.get(e.getId()) == text) continue;
			seen.put(e.getId(), text);
			Player wearer = wearer(e, Text.plain(text), here);
			if (wearer == null) continue;
			Component badged = badged(wearer.getUUID(), text);
			if (badged == text) continue;
			seen.put(e.getId(), badged);
			if (e instanceof Display.TextDisplay td) td.getEntityData().set(Display.TextDisplay.DATA_TEXT_ID, badged);
			else e.setCustomName(badged);
		}
	}

	private static Player wearer(Entity tag, String plain, Map<String, Player> here) {
		Matcher m = WORD.matcher(plain);
		while (m.find()) {
			Player p = here.get(m.group().toLowerCase(Locale.ROOT));
			if (p == null) continue;
			if (tag.getRootVehicle() == p) return p;
			double dx = tag.getX() - p.getX(), dz = tag.getZ() - p.getZ(), dy = tag.getY() - p.getY();
			if (dx * dx + dz * dz < 1.5 * 1.5 && dy > -0.5 && dy < 4) return p;
		}
		return null;
	}

	/** Tells the Worker you're playing with Zenith (and which badge you show), then reads everyone's. */
	private static void hello() {
		try {
			var user = Minecraft.getInstance().getUser();
			JsonObject body = new JsonObject();
			body.addProperty("uuid", user.getProfileId().toString().replace("-", ""));
			body.addProperty("name", user.getName());
			body.addProperty("badge", mine());
			HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/hello")).timeout(Duration.ofSeconds(10))
					.header("User-Agent", "Zenith").header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.discarding());
		} catch (Exception e) {
			Zenith.LOG.debug("Zenith hello failed", e);
		}
		poll();
	}

	private static void poll() {
		try {
			HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/badges")).timeout(Duration.ofSeconds(10))
					.header("User-Agent", "Zenith").GET().build(), HttpResponse.BodyHandlers.ofString());
			if (r.statusCode() != 200) return;
			Map<String, String> read = new HashMap<>();
			for (Map.Entry<String, JsonElement> e : JsonParser.parseString(r.body()).getAsJsonObject().entrySet()) {
				String b = e.getValue().isJsonPrimitive() ? e.getValue().getAsString() : "zenith";
				read.put(e.getKey().replace("-", "").toLowerCase(Locale.ROOT), GLYPHS.containsKey(b) ? b : "zenith");
			}
			users = read;
		} catch (Exception e) {
			Zenith.LOG.debug("Badges unavailable", e);
		} finally {
			busy = false;
		}
	}

	/** Test hook: marks these accounts as Zenith users. */
	public static void seed(List<UUID> ids) {
		Map<String, String> m = new HashMap<>(users);
		for (UUID id : ids) m.put(id.toString().replace("-", ""), "zenith");
		users = m;
	}
}
