package dev.zenith.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** A short pill at the top of the screen when something is switched on or off. */
public final class Toasts {
	private static final long SHOW_MS = 1600, IN_MS = 180, OUT_MS = 260;
	private static String text;
	private static int dot = Theme.GOOD;
	private static long shownAt;

	private Toasts() {
	}

	/** Who shows pop-ups, for switching each off on its own. Those with a switch among their own settings aren't listed. */
	/** A kind of pop-up you can switch off, told apart by the class that raises it (and a word in it, if given). */
	public static final class Source {
		private static final java.util.List<Source> ALL = new java.util.ArrayList<>();

		private final String name, word;
		public final String label;
		public final boolean staff;
		private final java.util.List<String> classes;

		public Source(String name, String label, boolean staff, String word, String... classes) {
			this.name = name;
			this.label = label;
			this.staff = staff;
			this.word = word;
			this.classes = java.util.List.of(classes);
		}

		public String name() {
			return name;
		}

		public static java.util.List<Source> values() {
			return java.util.List.copyOf(ALL);
		}
	}

	public static void register(Source s) {
		Source.ALL.add(s);
	}

	static {
		register(new Source("CLICKER", "Auto clicker", false, "", "AutoClicker"));
		register(new Source("OFFHAND", "Off-hand", false, "", "OffhandGuard"));
		register(new Source("AFK", "AFK mode", false, "", "Afk"));
		register(new Source("COPY", "Copy chat", false, "", "CopyChat"));
		register(new Source("KEYS", "Dungeon key drops", false, "", "KeyAlerts"));
		register(new Source("FIRESALE", "Fire sales", false, "", "FireSale"));
		register(new Source("WAYPOINTS", "Waypoints", false, "", "Waypoints"));
		register(new Source("WORMHOLE", "Wormhole Core", false, "", "WormholeWaypoint"));
		register(new Source("PHOENIX", "Phoenix alert", false, "", "PhoenixAlert"));
		register(new Source("PROTECTOR", "Protector spawn", false, "", "ProtectorAlert"));
		register(new Source("SOCIAL", "Boops and high fives", false, "", "Social"));
		register(new Source("FRIENDS", "Zenith friends", false, "", "ZenithFriends", "FriendsScreen"));
		register(new Source("STORAGE", "Storage", false, "", "Toast"));
		register(new Source("UPDATES", "Updates", false, "", "Updater"));
	}

	/** Which source a pop-up from this class saying this is, or null for one that has its own switch. */
	static Source source(String className, String message) {
		String simple = className.substring(className.lastIndexOf('.') + 1);
		int inner = simple.indexOf('$');
		if (inner >= 0) simple = simple.substring(0, inner);
		for (Source s : Source.values()) {
			if (s.classes.contains(simple) && message.toLowerCase(java.util.Locale.ROOT).contains(s.word)) return s;
		}
		return null;
	}

	private static boolean hidden(String message) {
		String caller = StackWalker.getInstance().walk(frames -> frames.map(StackWalker.StackFrame::getClassName)
				.filter(n -> !n.equals(Toasts.class.getName())).findFirst().orElse(""));
		Source s = source(caller, message);
		return s != null && dev.zenith.Config.get().hiddenToasts.contains(s.name());
	}

	public static void show(String message, boolean positive) {
		show(message, positive ? Theme.GOOD : Theme.FAINT);
	}

	/** A toast with its dot in {@code color}; the message may hold § colour codes. */
	public static void show(String message, int color) {
		if (hidden(message)) return;
		text = message;
		dot = color | 0xFF000000;
		shownAt = Util.getMillis();
	}

	public static void draw(GuiGraphicsExtractor g) {
		if (text == null) return;
		long age = Util.getMillis() - shownAt;
		if (age > SHOW_MS + OUT_MS) {
			text = null;
			return;
		}
		float t = age < IN_MS ? Anim.out(age / (float) IN_MS) : age > SHOW_MS ? 1f - (age - SHOW_MS) / (float) OUT_MS : 1f;
		Font font = Minecraft.getInstance().font;
		int w = font.width(text) + 22, h = 16;
		int x = (g.guiWidth() - w) / 2, y = Math.round(6 - (1f - t) * 10) + (dev.zenith.feature.TopBar.atTop() ? dev.zenith.feature.TopBar.height() : 0);
		float before = Draw.alpha;
		Draw.alpha = t;
		Draw.round(g, x, y, w, h, 8, 0xE6111319);
		Draw.roundOutline(g, x, y, w, h, 8, 0x40FFFFFF);
		Draw.circle(g, x + 9, y + 8, 3, dot);
		Draw.text(g, font, text, x + 16, y + 4, Theme.TEXT);
		Draw.alpha = before;
	}
}
