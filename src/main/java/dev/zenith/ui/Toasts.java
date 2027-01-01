package dev.zenith.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** A short pill at the top of the screen when something is switched on or off. */
public final class Toasts {
	private static final long SHOW_MS = 2650, IN_MS = 230, OUT_MS = 310;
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
		register(new Source("POWDER", "Powder chests", false, "", "PowderChestAlert"));
		register(new Source("STASH", "Full stash", false, "", "StashAlert"));
		register(new Source("PHOENIX", "Phoenix alert", false, "", "PhoenixAlert"));
		register(new Source("GOOPPET", "Goop pet alert", false, "", "GoopPetAlert"));
		register(new Source("UPGRADES", "Community upgrades", false, "", "CommunityUpgrades"));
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
		if (!dev.zenith.Config.get().topPopups || hidden(message)) return;
		text = message;
		dot = color | 0xFF000000;
		shownAt = Util.getMillis();
	}

	public static final Hud.PreparedElement HUD = new Hud.PreparedElement() {
		public String id() { return "topPopups"; }
		public String name() { return "Top pop-ups"; }
		public float defaultX() { return .5f; }
		public float defaultY() { return (10f + (dev.zenith.feature.TopBar.atTop() ? dev.zenith.feature.TopBar.height() : 0)) / Minecraft.getInstance().getWindow().getGuiScaledHeight(); }
		public boolean centered() { return true; }
		public boolean keepInEditor() { return true; }
		public Hud.Layout prepare(boolean sample) {
			if (!sample && (text == null || !dev.zenith.Config.get().topPopups)) return null;
			return layout(sample ? "Top pop-ups" : text, sample ? Theme.GOOD : dot, sample ? 800 : Util.getMillis() - shownAt);
		}
	};

	private static Hud.Layout layout(String message, int dot, long age) {
		if (age > SHOW_MS + OUT_MS) {
			text = null;
			return null;
		}
		float t = age < IN_MS ? Anim.out(age / (float) IN_MS) : age > SHOW_MS ? 1f - (age - SHOW_MS) / (float) OUT_MS : 1f;
		Font font = Minecraft.getInstance().font;
		int room = Math.max(32, (int) (Minecraft.getInstance().getWindow().getGuiScaledWidth() / Hud.scale(HUD)) - 62);
		float scale = Math.clamp((float)room / Math.max(1,font.width(message)), 1f, 1.4f);
		var lines = Draw.wrap(font,message,(int)(room/scale));
		int widest = 0;
		for (String line : lines) widest = Math.max(widest, font.width(line));
		int lineH = Math.round(11*scale);
		int w = Math.max(110, Math.round(widest*scale)+47), h = 17 + lines.size()*lineH;
		return new Hud.Layout(new int[]{w, h}, (g, x, top) -> {
			int y = top - Math.round((1 - t) * 19);
			float before = Draw.alpha;
			Draw.alpha = before*t;
			Draw.round(g,x-2,y+2,w+4,h+2,11,0x50020510);
			int tint = Anim.lerpColor(0xFF171B2B,dot,.17f);
			FriendsScreen.gradient(g,x,y,w,h,9,tint,0xF3121522);
			Draw.roundOutline(g,x,y,w,h,9,Anim.withAlpha(dot,.52f));
			int cx=x+17, cy=y+h/2;
			Draw.circle(g,cx,cy,10,Anim.withAlpha(dot,.18f));
			Draw.circle(g,cx,cy,6,Anim.withAlpha(dot,.26f));
			Draw.circle(g,cx,cy,4,dot);
			Draw.circle(g,cx-1,cy-1,1,0xBCFFFFFF);
			int ty=y+9;
			for (String line : lines) {
				Draw.textScaled(g,font,line,x+33,ty,scale,0xFFF8FAFF);
				ty+=lineH;
			}
			int left = Math.round((w-24)*(1f-Math.min(1f,age/(float)SHOW_MS)));
			if(left>0) Draw.round(g,x+12,y+h-4,left,2,1,dot);
			Draw.alpha = before;
		});
	}
}
