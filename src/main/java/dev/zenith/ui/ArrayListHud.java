package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.Config.ArrayTheme;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.Staff;
import dev.zenith.feature.AutoClicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The array list: a stack of the features that are on right now, widest first, each sliding in when it switches on
 * and out when it switches off, coloured by a theme that flows through them. You pick which features it shows; one
 * it shows leaves the Status HUD. Movable and resizable in the HUD editor. It sits right-aligned on the right half of
 * the screen and left-aligned on the left.
 */
public final class ArrayListHud implements Hud.Element {
	@Override
	public boolean switchedOn() {
		return Config.get().arrayList;
	}

	/** One feature it can show: its name, whether it's on, and a short detail after the name ("10 CPS"). */
	public record Module(String id, String name, boolean staffOnly, BooleanSupplier on, Supplier<String> suffix) {
	}

	/** Modules an add-on lists here. */
	public static final List<Module> EXTRA = new ArrayList<>();

	private static final int ROW = 11;
	private static final Map<String, Float> SHOWN = new HashMap<>();
	private static long lastFrame;

	public static List<Module> modules() {
		Config c = Config.get();
		List<Module> out = new ArrayList<>();
		out.add(new Module("clickleft", "Left Clicker", false, () -> c.clickerEnabled && (AutoClicker.LEFT.running() || AutoClicker.LEFT.toggledOn()),
				() -> AutoClicker.LEFT.cps() + " CPS"));
		out.add(new Module("clickright", "Right Clicker", false, () -> c.clickerEnabled && (AutoClicker.RIGHT.running() || AutoClicker.RIGHT.toggledOn()),
				() -> AutoClicker.RIGHT.cps() + " CPS"));
		out.add(new Module("offhand", "Off-hand Off", false, () -> c.offhandBlock, () -> ""));
		out.add(new Module("autogg", "Auto GG", false, () -> c.autoGgEnabled, () -> c.autoGgRandom ? "Random" : ""));
		out.add(new Module("autow", "Auto W", false, () -> c.autoWEnabled, () -> c.autoWRandom ? "Random" : ""));
		out.add(new Module("chatcmds", "Chat Commands", false, () -> c.chatCommandsEnabled, () -> ""));
		out.add(new Module("autoboop", "Auto Boop", false, () -> c.autoBoopBack, () -> ""));
		out.add(new Module("highfive", "High Five", false, () -> c.highFive, () -> ""));
		out.add(new Module("firesale", "Auto Fire Sale", false, () -> c.firesaleAuto, () -> ""));
		out.add(new Module("emojis", "Emojis", false, () -> c.emojiEnabled, () -> ""));
		out.add(new Module("names", "Custom Names", false, () -> c.customNamesEnabled, () -> ""));
		out.add(new Module("playersize", "Player Size", false, () -> c.playerSize != Config.PlayerSize.OFF, () -> switch (c.playerSize) {
			case BIG_HEADS -> "Big Heads";
			case TINY -> "Tiny";
			case BOBBLEHEADS -> "Bobbleheads";
			case OFF -> "";
		}));
		out.add(new Module("fullbright", "Fullbright", false, () -> c.fullbright, () -> c.fullbrightLevel + "%"));
		out.add(new Module("dopamine", "Dopamine", false, () -> c.dopamine, () -> c.dopamineAllSounds ? "All" : ""));
		out.add(new Module("meowmere", "Meowmere", false, () -> c.meowmere, () -> c.meowmereStrength + "%"));
		out.add(new Module("meowmode", "Meow Mode", false, () -> c.meowMode, () -> ""));
		out.add(new Module("hidearmor", "Hide Armor", false, () -> c.hideArmor != Config.ArmorHide.OFF, () -> switch (c.hideArmor) {
			case ME -> "Me";
			case OTHERS -> "Others";
			case EVERYONE -> "All";
			case OFF -> "";
		}));
		out.add(new Module("pirate", "Pirate Token", false, () -> c.pirateToken, () -> ""));
		out.add(new Module("jumpscares", "Jumpscares", false, () -> c.jumpscares, () -> "1/" + c.jumpscareOdds));
		out.add(new Module("storage", "Storage View", false, () -> c.storagePreview, () -> ""));
		out.add(new Module("invpreview", "Inventory Preview", false, () -> c.invPreview, () -> ""));
		out.add(new Module("advent", "Advent Tracker", false, () -> c.adventTracker, () -> ""));
		out.add(new Module("rarity", "Rarity Marks", false, () -> c.rarityMarks, () -> ""));
		out.add(new Module("damage", "Damage Numbers", false, () -> c.damageNumbers, () -> ""));
		out.add(new Module("scrolllock", "Scroll Lock", false, () -> c.hotbarScrollLock, () -> ""));
		out.add(new Module("zfriends", "Zenith Friends", false, () -> c.zenithFriends, () -> ""));
		out.add(new Module("media", "Media Player", false, () -> c.mediaPlayer, () -> ""));
		out.add(new Module("dropscenes", "Drop Scenes", false, () -> c.dropScenes, () -> ""));
		out.add(new Module("chatfilter", "Chat Filter", false, () -> c.chatFilterOn && !c.chatFilters.isEmpty(), () -> ""));
		out.add(new Module("gradnames", "Gradient Names", false, () -> c.gradientNames, () -> ""));
		out.add(new Module("rainbowrank", "Rainbow Rank", false, () -> c.rainbowRank, () -> ""));
		out.add(new Module("freelook", "Freelook", false, dev.zenith.feature.Freelook::active, () -> ""));
		out.add(new Module("seethrough", "See Through", false, () -> c.seeThrough, () -> ""));
		out.add(new Module("borderless", "Borderless", false, () -> c.borderless, () -> ""));
		out.add(new Module("nametag", "Own Name Tag", false, () -> c.ownNameTag, () -> ""));
		out.add(new Module("badges", "Badges", false, () -> c.badges, () -> ""));
		out.add(new Module("outlines", "Enchant Outlines", false, () -> c.enchantOutlines, () -> ""));
		out.add(new Module("scythe", "Scythe Effects", false, () -> c.scytheEffects, () -> ""));
		out.add(new Module("withersound", "Wither Sound", false, () -> c.witherSound != 0, () -> ""));
		out.add(new Module("growlsound", "Growl Sound", false, () -> c.growlSound != 0 || c.growlVolume < 100, () -> ""));
		out.add(new Module("portal", "Portal Waypoint", false, () -> c.portalWaypoint, () -> ""));
		out.add(new Module("reconnect", "Auto Reconnect", false, () -> c.autoReconnect, () -> ""));
		out.add(new Module("afk", "AFK Mode", false, dev.zenith.feature.Afk::active, () -> ""));
		out.add(new Module("status", "Status", false, () -> c.statusOn, () -> ""));
		out.add(new Module("discord", "Discord Activity", false, () -> c.discordPresence, () -> ""));
		out.addAll(EXTRA);
		for (Feature f : Features.all()) out.add(new Module("f." + f.id, f.name, false, f::enabled, () -> ""));
		return out;
	}

	private static String trim(float f) {
		return f == Math.round(f) ? String.valueOf(Math.round(f)) : String.format(Locale.ROOT, "%.1f", f);
	}

	/** Whether the array list is showing this feature, so the Status HUD leaves it out. */
	public static boolean shows(String id) {
		Config c = Config.get();
		return c.arrayList && c.arrayModules.contains(id);
	}

	// ------------------------------------------------------------------ colours

	private static final int[] GALAXY = {0xFF6A3DE8, 0xFFB15CFF, 0xFFFF6EC7, 0xFF5B8CFF};
	private static final int[] OCEAN = {0xFF00C2FF, 0xFF00E5C8, 0xFF2F7BFF};
	private static final int[] SUNSET = {0xFFFF7A3D, 0xFFFF4D8D, 0xFFB15CFF, 0xFFFFC44D};
	private static final int[] AURORA = {0xFF4ADE80, 0xFF2DD4BF, 0xFF60A5FA, 0xFFA78BFA};
	private static final int[] SAKURA = {0xFFFFB7D5, 0xFFFF7EB6, 0xFFFFE4F0};
	private static final int[] EMBER = {0xFFFF3D3D, 0xFFFF8A1F, 0xFFFFD45E};

	/** The theme's colour at a place along the list (any number; it wraps), at this moment. */
	public static int color(ArrayTheme theme, float place, int x, int y) {
		if (dev.zenith.feature.RgbEverything.accents()) return dev.zenith.feature.RgbEverything.color(x, y);
		Config c = Config.get();
		float p = place - Util.getMillis() / 1000f * c.arraySpeed * 0.06f;
		return switch (theme) {
			case GALAXY -> along(GALAXY, p);
			case OCEAN -> along(OCEAN, p);
			case SUNSET -> along(SUNSET, p);
			case AURORA -> along(AURORA, p);
			case SAKURA -> along(SAKURA, p);
			case EMBER -> along(EMBER, p);
			case RAINBOW -> Theme.hsv(p, 0.6f, 1f);
			case ACCENT -> Theme.accent(x, y);
			case CUSTOM -> along(new int[]{c.arrayColorA, c.arrayColorB}, p);
		};
	}

	/** A smooth loop through the colours: p 0 to 1 goes once round, back to the first. */
	private static int along(int[] stops, float p) {
		float f = (p - (float) Math.floor(p)) * stops.length;
		int i = (int) f % stops.length;
		float t = f - (int) f;
		t = t * t * (3 - 2 * t);
		return Anim.lerpColor(stops[i], stops[(i + 1) % stops.length], t);
	}

	public static String themeName(ArrayTheme t) {
		return switch (t) {
			case GALAXY -> "Galaxy";
			case OCEAN -> "Ocean";
			case SUNSET -> "Sunset";
			case AURORA -> "Aurora";
			case SAKURA -> "Sakura";
			case EMBER -> "Ember";
			case RAINBOW -> "Rainbow";
			case ACCENT -> "Menu accent";
			case CUSTOM -> "Custom";
		};
	}

	public static String themeDescription(ArrayTheme t) {
		return switch (t) {
			case GALAXY -> "Deep purple, violet, pink and blue, drifting like a nebula.";
			case OCEAN -> "Cyan, teal and deep blue, rolling like water.";
			case SUNSET -> "Orange, rose, purple and gold.";
			case AURORA -> "Green, teal, blue and violet, like the northern lights.";
			case SAKURA -> "Soft cherry blossom pinks.";
			case EMBER -> "Red, orange and gold, like glowing coals.";
			case RAINBOW -> "Every color, flowing through the list.";
			case ACCENT -> "Matches the menu's accent color, its rainbow included.";
			case CUSTOM -> "A gradient between the two colors you pick below.";
		};
	}

	// ------------------------------------------------------------------ the element

	private record Row(String name, String suffix, float shown) {
	}

	@Override
	public String id() {
		return "arraylist";
	}

	@Override
	public String name() {
		return "Array list";
	}

	@Override
	public float defaultX() {
		return 1f;
	}

	@Override
	public float defaultY() {
		return 0f;
	}

	private static String text(String s) {
		return Config.get().arrayLowercase ? s.toLowerCase(Locale.ROOT) : s;
	}

	private static int width(Font font, Row r) {
		Config c = Config.get();
		int w = font.width(text(r.name));
		if (c.arraySuffix && !r.suffix.isEmpty()) w += 4 + font.width(text(r.suffix));
		return w + 6 + (c.arrayBar ? 2 : 0);
	}

	/** The rows to draw, widest first, each with how far it's slid in (0 gone, 1 fully in). */
	private static List<Row> rows(boolean sample) {
		Config c = Config.get();
		List<Row> rows = new ArrayList<>();
		if (sample) {
			rows.add(new Row("Left Clicker", "10 CPS", 1f));
			rows.add(new Row("Chat Commands", "", 1f));
			rows.add(new Row("AFK Mode", "", 1f));
			rows.add(new Row("Auto GG", "", 1f));
			rows.add(new Row("ESP", "All", 1f));
		} else {
			Minecraft mc = Minecraft.getInstance();
			long now = Util.getMillis();
			float dt = Math.min(0.1f, (now - lastFrame) / 1000f);
			lastFrame = now;
			boolean visible = c.arrayList && mc.player != null && !mc.options.hideGui && !(mc.screen instanceof HudEditorScreen);
			for (Module m : modules()) {
				if (m.staffOnly && !Staff.is()) continue;
				boolean on = visible && c.arrayModules.contains(m.id) && m.on.getAsBoolean();
				float s = SHOWN.getOrDefault(m.id, 0f);
				s = on ? Math.min(1f, s + dt * 5f) : Math.max(0f, s - dt * 5f);
				SHOWN.put(m.id, s);
				if (s > 0.001f) rows.add(new Row(m.name, m.suffix.get(), s));
			}
		}
		Font font = Minecraft.getInstance().font;
		rows.sort(Comparator.comparingInt((Row r) -> -width(font, r)).thenComparing(Row::name));
		return rows;
	}

	@Override
	public int[] size(boolean sample) {
		if (!sample && !Config.get().arrayList) return null;
		List<Row> rows = rows(sample);
		if (rows.isEmpty()) return null;
		Font font = Minecraft.getInstance().font;
		int w = 0;
		float h = 0;
		for (Row r : rows) {
			w = Math.max(w, width(font, r));
			h += ROW * Anim.out(r.shown);
		}
		return new int[]{w, Math.max(1, Math.round(h))};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		Config c = Config.get();
		List<Row> rows = rows(sample);
		if (rows.isEmpty()) return;
		Font font = Minecraft.getInstance().font;
		int total = 0;
		for (Row r : rows) total = Math.max(total, width(font, r));
		float[] at = c.hud.get(id());
		boolean right = (at == null || at.length < 2 ? defaultX() : at[0]) >= 0.5f;
		float ry = y;
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			float e = Anim.out(r.shown);
			int w = width(font, r);
			int slide = Math.round((1f - e) * (w + 6));
			int rx = right ? x + total - w + slide : x - slide;
			int top = Math.round(ry);
			float alpha = Math.min(1f, r.shown * 1.6f);
			float place = i * 0.09f;
			int bar = Anim.withAlpha(color(c.arrayTheme, place, rx, top), alpha);
			if (c.arrayBackground) Draw.rect(g, rx, top, w, ROW, Anim.withAlpha(Hud.look().color | 0xFF000000, alpha * Hud.look().opacity / 100f));
			if (c.arrayBar) Draw.rect(g, right ? rx + w - 2 : rx, top, 2, ROW, bar);
			int tx = rx + 3 + (c.arrayBar && !right ? 2 : 0);
			// The name, coloured letter by letter so the theme flows across it as well as down the list.
			String name = text(r.name);
			int cx = tx;
			for (int k = 0; k < name.length(); k++) {
				String ch = name.substring(k, k + 1);
				Draw.text(g, font, ch, cx, top + 2, Anim.withAlpha(color(c.arrayTheme, place + (cx - tx) * 0.004f, cx, top), alpha));
				cx += font.width(ch);
			}
			if (c.arraySuffix && !r.suffix.isEmpty()) Draw.text(g, font, text(r.suffix), cx + 4, top + 2, Anim.withAlpha(0xFFAAB0BE, alpha));
			ry += ROW * e;
		}
	}
}
