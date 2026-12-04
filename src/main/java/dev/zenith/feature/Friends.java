package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Your friends, read from the server's /f list:
 * <pre>
 * -----------------------------------------------------
 * Friends (51)
 * [DRAGON] ShadowGxG is in the Village
 * [DEV] JavaBasti ♲ is in the Village
 * 32hz_ is currently offline
 * -----------------------------------------------------
 * </pre>
 * The friends menu asks for the list itself and keeps it out of chat; a /f list you type yourself shows in chat as
 * usual (and updates the menu too). Ranks keep the colours the server gives them, a little brighter when they're too
 * dark to read.
 */
public final class Friends {
	/** One friend: name, rank (empty for none) and their colours, online or not, where, and Ironman (♲). */
	public record Friend(String name, String rank, int rankColor, int nameColor, boolean online, String location, boolean ironman) {
	}

	/** Lowest to highest. Ranks not listed are custom names for DRAGON, so they rank just above it. */
	private static final List<String> ORDER = List.of("", "VIP", "VIP+", "MVP", "MVP+", "DRAGON", "*CUSTOM*", "YOUTUBE", "HELPER", "MOD", "DEV", "ADMIN", "MANAGER", "OWNER");

	private static final Pattern HEADER = Pattern.compile("^Friends \\((\\d+)\\)$");
	private static final Pattern ENTRY = Pattern.compile("^(?:\\[([^\\]]{1,20})] )?(\\w{1,16})( ♲)? (?:is in (.+?)|is currently offline)\\.?$");
	private static final Pattern RULE = Pattern.compile("^[-=▬]{10,}$");

	private static List<Friend> friends = List.of();
	private static final List<Friend> pending = new ArrayList<>();
	private static boolean collecting, waiting;
	/** Whether the menu asked for the list: then its lines stay out of chat. */
	private static boolean quiet;
	private static long askedAt = -60_000, loadedAt = -1;
	private static int expected;

	private Friends() {
	}

	public static void init() {
		Chat.listen(line -> read(line.component(), line.text().trim()));
		Chat.hide(line -> quiet && Util.getMillis() - askedAt < 6000 && (collecting || isOurs(line.text().trim())));
	}

	private static boolean isOurs(String t) {
		return RULE.matcher(t).matches() || HEADER.matcher(t).matches() || ENTRY.matcher(t).matches();
	}

	public static List<Friend> all() {
		return friends;
	}

	public static boolean loaded() {
		return loadedAt >= 0;
	}

	public static boolean loading() {
		return waiting && Util.getMillis() - askedAt < 6000;
	}

	public static long loadedAt() {
		return loadedAt;
	}

	/** Asks the server for the list, quietly; at most once every 3 seconds. */
	public static void refresh() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null || Util.getMillis() - askedAt < 3000) return;
		askedAt = Util.getMillis();
		quiet = true;
		waiting = true;
		asking = true;
		try {
			mc.getConnection().sendCommand("f list");
		} finally {
			asking = false;
		}
	}

	private static boolean asking;

	/** True while the menu itself is sending /f list, so the command isn't turned into opening the menu. */
	public static boolean asking() {
		return asking;
	}

	private static void read(Component component, String t) {
		Matcher h = HEADER.matcher(t);
		if (h.matches()) {
			collecting = true;
			pending.clear();
			expected = Integer.parseInt(h.group(1));
			return;
		}
		if (!collecting) return;
		if (RULE.matcher(t).matches()) {
			finish();
			return;
		}
		Matcher m = ENTRY.matcher(t);
		if (!m.matches()) return;
		String rank = m.group(1) == null ? "" : m.group(1);
		String name = m.group(2);
		int[] colours = colours(component, rank, name);
		boolean online = m.group(4) != null;
		pending.add(new Friend(name, rank, colours[0], colours[1], online, online ? m.group(4) : "", m.group(3) != null));
		if (expected > 0 && pending.size() >= expected) finish();
	}

	private static void finish() {
		collecting = false;
		waiting = false; // quiet stays on a few seconds more, so the closing line stays out of chat too
		friends = Collections.unmodifiableList(new ArrayList<>(pending));
		loadedAt = Util.getMillis();
	}

	/** The colours the server gives the rank and the name in this line, made readable. */
	private static int[] colours(Component line, String rank, String name) {
		List<int[]> spans = new ArrayList<>(); // {start, end, rgb}
		StringBuilder all = new StringBuilder();
		line.visit((style, text) -> {
			TextColor c = style.getColor();
			spans.add(new int[]{all.length(), all.length() + text.length(), c == null ? 0xFFFFFF : c.getValue()});
			all.append(text);
			return Optional.empty();
		}, Style.EMPTY);
		String text = all.toString();
		int lead = text.length() - text.stripLeading().length();
		int rankAt = rank.isEmpty() ? -1 : text.indexOf("[" + rank + "]") + 1;
		int nameAt = text.indexOf(name, Math.max(lead, rankAt < 0 ? 0 : rankAt + rank.length()));
		int rankRgb = rankAt > 0 ? colourAt(spans, rankAt) : 0xAAAAAA;
		int nameRgb = nameAt >= 0 ? colourAt(spans, nameAt) : rankRgb;
		return new int[]{readable(rankRgb), readable(nameRgb)};
	}

	private static int colourAt(List<int[]> spans, int index) {
		for (int[] s : spans) if (index >= s[0] && index < s[1]) return s[2];
		return 0xFFFFFF;
	}

	/** Lightens colours too dark to read on a dark menu (a gradient the server couldn't show, like dark blue). */
	public static int readable(int rgb) {
		int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
		double lum = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0;
		if (lum >= 0.38) return 0xFF000000 | rgb;
		float t = (float) Math.min(0.6, (0.38 - lum) * 1.6 + 0.2);
		r += Math.round((255 - r) * t);
		g += Math.round((255 - g) * t);
		b += Math.round((255 - b) * t);
		return 0xFF000000 | r << 16 | g << 8 | b;
	}

	/** Where a rank sits, low to high. */
	public static int rankLevel(String rank) {
		int i = ORDER.indexOf(rank.toUpperCase(Locale.ROOT));
		return i >= 0 ? i : ORDER.indexOf("*CUSTOM*");
	}

	/** Players known to use Zenith: in the custom names list, or seen sending a Zenith boop, hug or high five. */
	public static boolean usesZenith(String name) {
		return CustomNames.lookup(name) != null || Config.get().zenithUsers.contains(name.toLowerCase(Locale.ROOT));
	}

	public static void sawZenithUser(String name) {
		if (Config.get().zenithUsers.add(name.toLowerCase(Locale.ROOT))) Config.save();
	}

	/** A sample list, for the preview before any real friends are loaded. */
	public static List<Friend> sample() {
		return List.of(
				new Friend("Skylark", "DRAGON", 0xFFFF55FF, 0xFFFF55FF, true, "the Village", false),
				new Friend("Nyxie", "MOD", 0xFF55FF55, 0xFF55FF55, true, "the End", false),
				new Friend("Twiggy", "MVP+", 0xFF55FFFF, 0xFF55FFFF, true, "rift-1", true),
				new Friend("Marlow", "HELPER", 0xFF5555FF, 0xFF7B9BFF, true, "the Village", false),
				new Friend("Rookie", "", 0xFFAAAAAA, 0xFFAAAAAA, false, "", false),
				new Friend("Pebble", "VIP", 0xFF55FF55, 0xFF55FF55, false, "", false)
		);
	}
}
