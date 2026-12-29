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

	private static final java.util.Set<String> OWNERS = java.util.Set.of(
			"be538b66cb0b4454a242cfd7bde60d4e", "bf6589e4ccba439288328983898f15e7");
	private static final int OWNER_START = 0xe011, FRAMES = 32;
	private static volatile UUID staffAccount;
	private static volatile boolean staffApproved;

	/** Keep saved IDs stable. The last three are earned or granted, never auto-equipped. */
	public static final List<Badge> ALL = List.of(
			new Badge("zenith", "Zenith", "\ue000"),
			new Badge("star", "Nova", "\ue001"),
			new Badge("crown", "Crown", "\ue002"),
			new Badge("heart", "Heart", "\ue003"),
			new Badge("diamond", "Prism", "\ue004"),
			new Badge("flame", "Inferno", "\ue005"),
			new Badge("moon", "Luna", "\ue006"),
			new Badge("bolt", "Surge", "\ue007"),
			new Badge("shield", "Aegis", "\ue008"),
			new Badge("kitsune", "Kitsune", "\ue00a"),
			new Badge("lotus", "Lotus", "\ue00b"),
			new Badge("orbit", "Orbit", "\ue00c"),
			new Badge("duel", "Duel", "\ue00d"),
			new Badge("dragon", "Dragon", "\ue00e"),
			new Badge("phantom", "Phantom", "\ue00f"),
			new Badge("pirate", "Pirate", "\ue009"),
			new Badge("staff", "Staff", "\ue010"),
			new Badge("owner", "Owner", "\ue011"));
	public static final Map<String, String> GLYPHS = glyphs();

	private static Map<String, String> glyphs() {
		Map<String, String> m = new java.util.LinkedHashMap<>();
		for (Badge b : ALL) m.put(b.id(), b.glyph());
		return java.util.Collections.unmodifiableMap(m);
	}

	public static boolean allowed(String id) {
		if (!GLYPHS.containsKey(id)) return false;
		if (id.equals("pirate")) return Config.get().unlocks.contains("pirate");
		if (!id.equals("owner") && !id.equals("staff")) return true;
		var user = Minecraft.getInstance().getUser();
		if (user == null) return false;
		UUID uuid = user.getProfileId();
		String account = uuid.toString().replace("-", "");
		if (id.equals("owner")) return OWNERS.contains(account);
		return ChatBadges.listed(account) && (!uuid.equals(staffAccount) || staffApproved);
	}

	public static List<Badge> choices() {
		return ALL.stream().filter(b -> b.id.equals("pirate") || allowed(b.id)).toList();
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
	/** Checking in: once as you start playing, then rarely. The Worker remembers you for two weeks. */
	private static final long HELLO_EVERY = 6 * 60 * 60_000;

	/** Zenith users lately: account (no dashes) to badge id. */
	private static volatile Map<String, String> users = Map.of();
	private static volatile long lastHello;
	private static long lastScan;
	private static volatile boolean busy;
	private record Tag(UUID wearer, Component original, Component displayed, String glyph) {}
	private static final Map<Integer, Tag> tags = new HashMap<>();

	private Badges() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.getUser() == null) return;
			long now = Util.getMillis();
			if (!busy && (lastHello == 0 || now - lastHello > HELLO_EVERY) && mc.getConnection() != null && !mc.hasSingleplayerServer()) {
				lastHello = now;
				busy = true;
				Thread.ofVirtual().name("Zenith hello").start(Badges::hello);
			}
			if (mc.level == null) {
				tags.clear();
				return;
			}
			refreshTags(mc);
			if (now - lastScan > 1000 && on()) {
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

	/** A saved selection cannot grant access on a different account. */
	public static String mine() {
		String b = Config.get().badge;
		return allowed(b) ? b : "zenith";
	}

	/** The mark itself, as text in the badge font. */
	public static Component mark(String badge) {
		return Component.literal(glyph(badge)).withStyle(FONT);
	}

	private static String glyph(String badge) {
		if ("owner".equals(badge)) return Character.toString(OWNER_START + (int)(Util.getMillis() / 75 % FRAMES));
		return GLYPHS.getOrDefault(badge, "\ue000");
	}

	/** A name with its owner's badge in front, or as it was. */
	public static Component badged(UUID id, Component name) {
		if (name == null) return null;
		String b = badgeOf(holder(id, name));
		if (b == null) return name;
		String text = Text.plain(name);
		if (!text.isEmpty() && text.charAt(0) >= 0xe000 && text.charAt(0) < OWNER_START + FRAMES) return name;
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

	static Component tagText(Entity entity) {
		return entity instanceof Display.TextDisplay td ? td.getEntityData().get(Display.TextDisplay.DATA_TEXT_ID)
				: entity.isCustomNameVisible() ? entity.getCustomName() : null;
	}

	private static void setTag(Entity entity, Component text) {
		if (entity instanceof Display.TextDisplay td) td.getEntityData().set(Display.TextDisplay.DATA_TEXT_ID, text);
		else entity.setCustomName(text);
	}

	/** Refresh only tagged entities. A server replacement always wins over the cached copy. */
	private static void refreshTags(Minecraft mc) {
		var it = tags.entrySet().iterator();
		while (it.hasNext()) {
			var entry = it.next();
			Tag tag = entry.getValue();
			Entity e = mc.level.getEntity(entry.getKey());
			if (e == null || tagText(e) != tag.displayed) {
				it.remove();
				continue;
			}
			String id = badgeOf(tag.wearer);
			if (id == null || mc.level.getPlayerByUUID(tag.wearer) == null) {
				setTag(e, tag.original);
				it.remove();
			} else if (!tag.glyph.equals(glyph(id))) {
				entry.setValue(decorate(e, tag.wearer, tag.original, id));
			}
		}
	}

	private static Tag decorate(Entity entity, UUID wearer, Component original, String id) {
		String glyph = glyph(id);
		Component text = Component.empty().append(Component.literal(glyph).withStyle(FONT)).append(" ").append(original);
		setTag(entity, text);
		return new Tag(wearer, original, text, glyph);
	}

	private static void floatingTags(Minecraft mc) {
		Map<String, Player> here = new HashMap<>();
		for (Player p : mc.level.players()) if (badgeOf(p.getUUID()) != null) here.put(p.getGameProfile().name().toLowerCase(Locale.ROOT), p);
		if (here.isEmpty()) return;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof Player || tags.containsKey(e.getId())) continue;
			Component text = tagText(e);
			if (text == null) continue;
			Player wearer = wearer(e, Text.plain(text), here);
			if (wearer == null) continue;
			String id = badgeOf(wearer.getUUID());
			if (id != null) tags.put(e.getId(), decorate(e, wearer.getUUID(), text, id));
		}
	}

	static Player wearer(Entity tag, String plain, Map<String, Player> here) {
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
			String choice = mine();
			body.addProperty("badge", choice);
			if ("staff".equals(choice) || "owner".equals(choice)) {
				var nonce = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/nonce")).timeout(Duration.ofSeconds(10))
						.header("User-Agent", dev.zenith.cape.Capes.AGENT).GET().build(), HttpResponse.BodyHandlers.ofString());
				String code = dev.zenith.core.SignInCode.check(JsonParser.parseString(nonce.body()).getAsJsonObject().get("serverId").getAsString());
				Minecraft.getInstance().services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), code);
				body.addProperty("serverId", code);
			}
			var response = HTTP.send(HttpRequest.newBuilder(URI.create(Capes.WORKER + "/hello")).timeout(Duration.ofSeconds(10))
					.header("User-Agent", dev.zenith.cape.Capes.AGENT).header("Content-Type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
			if (response.statusCode() != 200) throw new java.io.IOException("Badge check-in: " + response.statusCode());
			var result = JsonParser.parseString(response.body()).getAsJsonObject();
			if (result.has("staffBadge")) {
				staffApproved = result.get("staffBadge").getAsBoolean();
				staffAccount = user.getProfileId();
				if (!choice.equals(mine())) lastHello = 0;
			}
		} catch (Exception e) {
			Zenith.LOG.debug("Zenith hello failed", e);
			if (lastHello != 0) lastHello = Util.getMillis() - HELLO_EVERY + 60_000;
		} finally {
			busy = false;
		}
	}

	/** Who plays with Zenith and the badge each shows, from the shared fetch. */
	public static void apply(JsonObject o) {
		if (o == null) return;
		Map<String, String> read = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : o.entrySet()) {
			String b = e.getValue().isJsonPrimitive() ? e.getValue().getAsString() : "zenith";
			String uuid = e.getKey().replace("-", "").toLowerCase(Locale.ROOT);
			if ("owner".equals(b) && !OWNERS.contains(uuid) || "staff".equals(b) && !ChatBadges.listed(uuid)) b = "zenith";
			read.put(uuid, GLYPHS.containsKey(b) ? b : "zenith");
		}
		users = read;
	}

	public static boolean isUser(UUID id) {
		return users.containsKey(id.toString().replace("-", ""));
	}

	/** Test hook: marks these accounts as Zenith users. */
	public static void seed(List<UUID> ids) {
		Map<String, String> m = new HashMap<>(users);
		for (UUID id : ids) m.put(id.toString().replace("-", ""), "zenith");
		users = m;
	}
}
