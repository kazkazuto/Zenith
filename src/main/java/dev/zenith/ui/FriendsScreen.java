package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.Config.FriendsStyle;
import dev.zenith.Config.FriendsTheme;
import dev.zenith.Zenith;
import dev.zenith.feature.CustomNames;
import dev.zenith.feature.Friends;
import dev.zenith.feature.Friends.Friend;
import dev.zenith.feature.Heads;
import dev.zenith.feature.Social;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The friends list, in one of three layouts: a list grouped by rank with the picked friend's details beside it, a
 * grid of cards, or a slim panel that slides in from the side over the game. All layouts share the same palette.
 * In preview, made-up friends fill it and actions are disabled.
 */
public final class FriendsScreen extends Screen {
	private record Hit(int x, int y, int w, int h, boolean scrolls, Consumer<Integer> action) {
	}

	private static final Identifier ICON = Identifier.fromNamespaceAndPath(Zenith.ID, "textures/font/badge.png");

	private final Screen parent;
	private FriendsStyle style;
	private final boolean preview;
	private final Anim anim = new Anim();
	private final List<Hit> hits = new ArrayList<>();
	private final long openedAt = Util.getMillis();
	private int px, py, pw, ph, viewTop, viewBottom, mouseX, mouseY, contentHeight;
	private float scroll, scrollShown;
	private final TextField searchF = new TextField(24);
	private boolean searchFocused;
	private String selected;
	private String confirmRemove;
	private String tooltip;

	public FriendsScreen(Screen parent, FriendsStyle style, boolean preview) {
		super(Component.literal("Friends"));
		this.parent = parent;
		this.style = style;
		this.preview = preview;
	}

	public static void open(FriendsStyle style) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		mc.setScreen(new FriendsScreen(null, style, false));
	}

	@Override
	public void added() {
		super.added();
		if (!preview) Friends.refresh();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** The side panel sits over the game as it is, without blurring it. */
	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Only the glass treatment requests a blur. The rest of the screen stays sharp.
	}

	@Override
	public void onClose() {
		Config.save();
		minecraft.setScreen(parent);
	}

	// ------------------------------------------------------------------ theme

	static int tone(FriendsTheme t, boolean end) {
		return switch (t) {
			case MENU -> Theme.isGlass(Theme.current()) ? Theme.glassTone(Theme.current(), end) : Theme.accent(end ? 270 : 0, 0) | 0xFF000000;
			case SAKURA -> end ? 0xFFAE8AFF : 0xFFFF93B8;
			case RAINBOW -> end ? 0xFF67E9F3 : 0xFFFF78C5;
			case GALAXY -> end ? 0xFF5DA7FF : 0xFFAF77FF;
			case OCEAN -> end ? 0xFF446BFF : 0xFF40E5E0;
			case AURORA -> end ? 0xFF5EA6FA : 0xFF44EBA8;
			case EMBER -> end ? 0xFFFF5578 : 0xFFFFBC5E;
			case SNOWFALL -> end ? 0xFFF2EEFF : 0xFF87CAFF;
			case MIDNIGHT -> end ? 0xFF74809E : 0xFFDDDFEE;
			case CUSTOM -> (end ? Config.get().friendsColorEnd : Config.get().friendsColor) | 0xFF000000;
		};
	}

	public static int accent(int x, int y) {
		var t = Config.get().friendsTheme;
		return bright(Anim.lerpColor(tone(t, false), tone(t, true), Math.clamp((y - top) / (float) span, 0f, 1f)));
	}

	/** Light enough to read on the dark panel. */
	static int bright(int color) {
		int light = ((color >> 16 & 255) * 3 + (color >> 8 & 255) * 6 + (color & 255)) / 10;
		return Anim.lerpColor(color, 0xFFFFFFFF, Math.max(0, 165 - light) / (float) (256 - light));
	}

	private static int top, span = 1;

	static int panelColor() {
		return base(false);
	}

	public static int base(boolean end) {
		Config c = Config.get();
		if (c.friendsTheme == FriendsTheme.CUSTOM && c.friendsBlack) return 0xFF000000;
		return base(tone(c.friendsTheme, end), end);
	}

	/** The panel's color for a palette's, at its top or bottom. */
	static int base(int tone, boolean end) {
		return Anim.lerpColor(0xFF080B14, tone, end ? 0.16f : 0.23f);
	}

	public static int cardColor() {
		return Anim.lerpColor(base(true), 0xFF070A13, 0.45f);
	}

	public static void gradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int a, int b) {
		r = Math.min(r, Math.min(w, h) / 2);
		for (int i = 0; i < r; i++) {
			int d = Draw.corner(r, i);
			Draw.rect(g, x + d, y + i, w - 2 * d, 1, Anim.lerpColor(a, b, i / (float) h));
			Draw.rect(g, x + d, y + h - i - 1, w - 2 * d, 1, Anim.lerpColor(b, a, i / (float) h));
		}
		if (h > 2 * r) g.fillGradient(x, y + r, x + w, y + h - r, Anim.lerpColor(a, b, r / (float) h), Anim.lerpColor(b, a, r / (float) h));
	}


	static void avatar(GuiGraphicsExtractor g, String name, boolean online, int x, int y, int size) {
		Draw.round(g, x - 2, y - 2, size + 4, size + 4, 4, 0x32FFFFFF);
		Heads.draw(g, name, x, y, size, cardColor());
		Draw.circle(g, x + size, y + size, 4, cardColor());
		Draw.circle(g, x + size, y + size, 3, online ? 0xFF5BE5AD : 0xFF8991A8);
	}

	/** Frosted glass needs a world behind it. */
	static boolean frosted() {
		return Config.get().friendsFrosted && net.minecraft.client.Minecraft.getInstance().level != null;
	}

	/** The game's blur strength from before the glass changed it, or -1. */
	private static int blurWas = -1;

	/** A friends panel's background: solid, or glass with everything drawn before it blurred behind. */
	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Config c = Config.get();
		panel(g, x, y, w, h, base(false), base(true), frosted(), frosted() ? c.friendsGlass / 100f : 1f);
		Draw.rect(g, x + 10, y + 30, w - 20, 1, 0x21FFFFFF);
	}

	public static void sidePanel(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean glass) {
		panel(g,x,y,w,h,base(false),base(true),glass,glass ? Math.max(.64f,Config.get().friendsGlass / 100f) : 1f,0);
	}

	static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int start, int end, boolean glass, float alpha) {
		panel(g,x,y,w,h,start,end,glass,alpha,Config.get().menuBlur);
	}

	private static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int start, int end, boolean glass, float alpha, int backdrop) {
		top = y;
		span = Math.max(1, h);
		Config c = Config.get();
		if (glass && net.minecraft.client.Minecraft.getInstance().level != null) {
			var blur = net.minecraft.client.Minecraft.getInstance().options.menuBackgroundBlurriness();
			if (blurWas < 0) blurWas = blur.get();
			blur.set(c.friendsFrost);
			MenuBlur.request(x, y, w, h, 10, c.friendsFrost, backdrop);
			g.nextStratum();
			g.blurBeforeThisStratum();
		} else unfrost();
		Draw.round(g, x - 3, y, w + 6, h + 5, 12, 0x24000000);
		gradient(g, x, y, w, h, 10, Anim.withAlpha(start, alpha), Anim.withAlpha(end, alpha));
		Draw.roundOutline(g, x, y, w, h, 10, 0x38FFFFFF);
	}

	/** Puts the blur strength back when a friends screen goes. */
	public static void unfrost() {
		if (blurWas < 0) return;
		net.minecraft.client.Minecraft.getInstance().options.menuBackgroundBlurriness().set(blurWas);
		blurWas = -1;
	}

	@Override
	public void removed() {
		unfrost();
		super.removed();
	}

	// ------------------------------------------------------------------ data

	private List<Friend> source() {
		if (preview) return Friends.sample();
		return Friends.all();
	}

	private List<Friend> shown() {
		Config c = Config.get();
		String q = searchF.text().trim().toLowerCase(Locale.ROOT);
		List<Friend> out = new ArrayList<>();
		for (Friend f : source()) {
			if (c.friendsHideOffline && !f.online()) continue;
			if (!q.isEmpty() && !f.name().toLowerCase(Locale.ROOT).contains(q) && !f.rank().toLowerCase(Locale.ROOT).contains(q)
					&& !f.location().toLowerCase(Locale.ROOT).contains(q)) continue;
			out.add(f);
		}
		Comparator<Friend> byName = Comparator.comparing(f -> f.name().toLowerCase(Locale.ROOT));
		Comparator<Friend> order = switch (c.friendsSort) {
			case RANK -> Comparator.comparingInt((Friend f) -> -Friends.rankLevel(f.rank())).thenComparing(byName);
			case NAME -> byName;
			case LOCATION -> Comparator.comparing((Friend f) -> f.location().toLowerCase(Locale.ROOT)).thenComparing(byName);
		};
		out.sort(Comparator.comparing((Friend f) -> !f.online()).thenComparing(order));
		return out;
	}

	/** Online friends in groups (by rank when that's on), then offline ones in their own group. */
	private Map<String, List<Friend>> groups(List<Friend> list) {
		Config c = Config.get();
		Map<String, List<Friend>> out = new LinkedHashMap<>();
		for (Friend f : list) {
			String key = !f.online() ? "OFFLINE" : c.friendsGroupByRank ? (f.rank().isEmpty() ? "NO RANK" : f.rank().toUpperCase(Locale.ROOT)) : "ONLINE";
			out.computeIfAbsent(key, k -> new ArrayList<>()).add(f);
		}
		return out;
	}

	// ------------------------------------------------------------------ drawing helpers

	/** "[RANK] Name", in their colours (a custom name in its rainbow); returns where it ends. */
	private int name(GuiGraphicsExtractor g, Friend f, int x, int y, boolean dim, int maxW) {
		Config c = Config.get();
		float fade = dim ? 0.73f : 1f;
		CustomNames.Custom custom = c.friendsCustomNames ? CustomNames.lookup(f.name()) : null;
		boolean rainbowRank = custom != null && custom.rainbow() && Config.get().rainbowRank;
		int letter = 0;
		boolean iron = c.friendsShowIronman && f.ironman();
		boolean zen = c.friendsShowZenith && Friends.usesZenith(f.name());
		maxW -= (iron ? 3 + font.width("♲") : 0) + (zen ? 11 : 0);
		String tag = c.friendsShowRank && !f.rank().isEmpty() ? "[" + f.rank() + "] " : "";
		if (font.width(tag) + 36 > maxW) tag = "";
		String shownName = custom != null && custom.name() != null ? custom.name() : f.name();
		shownName = Draw.fit(font, shownName, maxW - font.width(tag));
		if (style == FriendsStyle.GRID) x += Math.max(0, (maxW - font.width(tag) - font.width(shownName)) / 2);
		int cx = x;
		if (!tag.isEmpty()) {
			if (rainbowRank) {
				for (int k = 0; k < tag.length(); k++) {
					String ch = tag.substring(k, k + 1);
					Draw.text(g, font, ch, cx, y, Anim.withAlpha(CustomNames.rainbow(letter++), fade));
					cx += font.width(ch);
				}
			} else {
				Draw.text(g, font, tag, cx, y, Anim.withAlpha(Anim.lerpColor(f.rankColor(), 0xFFFFFFFF, .2f), fade));
				cx += font.width(tag);
			}
		}
		if (custom != null && custom.rainbow()) {
			for (int k = 0; k < shownName.length(); k++) {
				String ch = shownName.substring(k, k + 1);
				Draw.text(g, font, ch, cx, y, Anim.withAlpha(CustomNames.rainbow(letter++), fade));
				cx += font.width(ch);
			}
		} else {
			int col = custom != null ? 0xFF000000 | custom.rgb() : f.nameColor();
			Draw.text(g, font, shownName, cx, y, Anim.withAlpha(col, fade));
			cx += font.width(shownName);
		}
		if (iron) {
			Draw.text(g, font, "♲", cx + 3, y, Anim.withAlpha(0xFFB8C2CC, fade));
			cx += 3 + font.width("♲");
		}
		if (zen) {
			g.blit(RenderPipelines.GUI_TEXTURED, ICON, cx + 3, y, 0, 0, 8, 8, 8, 8);
			if (Draw.inside(mouseX, mouseY, cx + 3, y, 8, 8)) tooltip = "Uses Zenith";
			cx += 11;
		}
		return cx;
	}

	private String where(Friend f) {
		return f.online() ? (f.location().isEmpty() ? "Online" : capital(f.location())) : "Offline";
	}

	private static String capital(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private void actions(GuiGraphicsExtractor g, Friend f, int x, int y, int w, int columns) {
		String[] ids = {"msg", "party", "boop", "remove"};
		String[] labels = {"Message", columns == 1 ? "Party invite" : "Party", "Boop", f.name().equals(confirmRemove) ? "Confirm" : "Remove"};
		int bw = (w + 4) / columns - 4;
		for (int i = 0; i < ids.length; i++) {
			int bx = x + i % columns * (bw + 4), by = y + i / columns * 22;
			boolean over = Draw.inside(mouseX, mouseY, bx, by, bw, 18);
			int bg = i == 0 ? accent(bx, by) : i == 3 ? 0x24FF5577 : 0x19FFFFFF;
			Draw.round(g, bx, by, bw, 18, 5, over ? Anim.lerpColor(bg, 0xFFFFFFFF, .16f) : bg);
			Draw.textCentered(g, font, labels[i], bx + bw / 2, by + 5, i == 0 ? 0xFF0A0D16 : i == 3 ? 0xFFFF9AA9 : Theme.TEXT);
			String id = ids[i];
			hits.add(new Hit(bx, by, bw, 18, false, b -> act(f, id)));
			if (over && preview) tooltip = "Preview only";
		}
	}

	private void act(Friend f, String what) {
		if (preview) return;
		var mc = minecraft;
		switch (what) {
			case "msg" -> mc.setScreen(new ChatScreen("/msg " + f.name() + " ", false));
			case "party" -> {
				if (mc.getConnection() != null) mc.getConnection().sendCommand("p invite " + f.name());
				Toasts.show("§7Party invite sent to §f" + f.name(), true);
			}
			case "boop" -> Social.boop(f.name());
			case "remove" -> {
				if (f.name().equals(confirmRemove)) {
					if (mc.getConnection() != null) mc.getConnection().sendCommand("f remove " + f.name());
					confirmRemove = null;
					Toasts.show("§7Removed §f" + f.name() + "§7 from your friends", false);
				} else confirmRemove = f.name();
			}
			default -> {
			}
		}
	}

	private void controls(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		boolean compact = w < 355;
		if (!compact) {
			Draw.textScaled(g, font, "Friends", x + 1, y + 3, 1.35f, Theme.TEXT);
			Draw.circle(g, x + 66, y + 9, 3, 0xFF5BE5AD);
			String count = source().stream().filter(Friend::online).count() + " online";
			Draw.text(g, font, !preview && Friends.loading() ? "Syncing..." : count, x + 74, y + 5, Theme.MUTED);
		}
		int right = x + w, sx = compact ? x : Math.max(x + 136, right - 306);
		int sw = right - sx - (compact ? 92 : 116);
		Draw.round(g, sx, y, sw, 18, 5, 0x55040813);
		Draw.roundOutline(g, sx, y, sw, 18, 5, searchFocused ? accent(sx, y) : 0x1FFFFFFF);
		if (searchF.isEmpty() && !searchFocused) {
			Draw.roundOutline(g, sx + 6, y + 5, 7, 7, 3, Theme.MUTED);
			Draw.rect(g, sx + 12, y + 11, 2, 2, Theme.MUTED);
			Draw.text(g, font, "Search", sx + 19, y + 5, Theme.MUTED);
		} else searchF.draw(g, font, sx, y + 1, sw, Theme.TEXT, searchFocused);
		hits.add(new Hit(sx, y, sw, 18, false, b -> {
			searchFocused = true;
			searchF.click(font, sx, sw, mouseX, TextField.shiftHeld());
		}));
		int rx = sx + sw + 4;
		tool(g, rx, y, false, "Refresh", () -> { if (!preview) Friends.refresh(); });
		Draw.textCentered(g, font, "⟳", rx + 10, y + 5, Theme.TEXT);
		if (!compact) {
			tool(g, rx + 22, y, c.friendsHideOffline, "Online only", () -> {
				c.friendsHideOffline = !c.friendsHideOffline;
				Config.save();
			});
			Draw.circle(g, rx + 32, y + 9, 4, c.friendsHideOffline ? 0xFF0E1420 : 0xFF5BE5AD);
		}
		for (FriendsStyle type : FriendsStyle.values()) {
			int bx = right - 64 + 22 * type.ordinal();
			boolean on = style == type;
			tool(g, bx, y, on, switch (type) { case LIST -> "List"; case GRID -> "Grid"; case PANEL -> "Side panel"; }, () -> {
				style = type;
				scroll = 0;
				selected = confirmRemove = null;
				if (!preview) {
					c.friendsStyle = type;
					Config.save();
				}
			});
			int ink = on ? 0xFF11131E : Theme.TEXT;
			switch (type) {
				case LIST -> {
					for (int k = 0; k < 3; k++) {
						Draw.rect(g, bx + 5, y + 5 + k * 3, 2, 2, ink);
						Draw.rect(g, bx + 9, y + 5 + k * 3, 6, 2, ink);
					}
				}
				case GRID -> {
					for (int k = 0; k < 4; k++) Draw.round(g, bx + 5 + (k % 2) * 6, y + 4 + k / 2 * 6, 4, 4, 1, ink);
				}
				case PANEL -> {
					Draw.roundOutline(g, bx + 4, y + 4, 12, 10, 2, ink);
					Draw.rect(g, bx + (c.friendsPanelRight ? 11 : 6), y + 6, 3, 6, ink);
				}
			}
		}
	}

	private void tool(GuiGraphicsExtractor g, int x, int y, boolean on, String hint, Runnable run) {
		boolean over = Draw.inside(mouseX, mouseY, x, y, 20, 18);
		Draw.round(g, x, y, 20, 18, 5, on ? accent(x, y) : over ? 0x33FFFFFF : 0x12FFFFFF);
		if (over) tooltip = hint;
		hits.add(new Hit(x, y, 20, 18, false, k -> run.run()));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		anim.frame();
		hits.clear();
		tooltip = null;
		mouseX = mx;
		mouseY = my;
		Theme.refresh();
		boolean side = style == FriendsStyle.PANEL, grid = style == FriendsStyle.GRID;
		pw = Math.min(side ? 224 : 574, width - 16);
		ph = Math.min(side ? 460 : 356, height - 16);
		py = (height - ph) / 2;
		if (side) {
			int shift = Math.round((1 - Anim.out(Math.clamp((Util.getMillis() - openedAt) / 220f, 0f, 1f))) * (pw + 8));
			px = Config.get().friendsPanelRight ? width - pw - 8 + shift : 8 - shift;
		} else {
			px = (width - pw) / 2;
			Draw.rect(g, 0, 0, width, height, 0x58030712);
		}
		panel(g, px, py, pw, ph);
		int x = px + 10, w = pw - 20;
		if (preview) Draw.textCentered(g, font, "Layout preview   ·   Esc to return", px + pw / 2, py + 12, accent(px, py));
		else FriendsSettingsScreen.tabs(g, font, x, py + 6, w, mx, my, 0, parent,
				(a, b, d, h, run) -> hits.add(new Hit(a, b, d, h, false, k -> run.run())));
		controls(g, x, py + 38, w);
		List<Friend> list = shown();
		Friend picked = list.stream().filter(f -> f.name().equals(selected)).findFirst().orElse(null);
		if (picked == null) {
			confirmRemove = null;
			if (style == FriendsStyle.LIST) picked = list.stream().filter(Friend::online).findFirst().orElse(null);
			selected = picked == null ? null : picked.name();
		}
		viewTop = py + 63;
		viewBottom = py + ph - 10;
		int body = w;
		if (style == FriendsStyle.LIST) {
			int dw = Math.min(190, w * 42 / 100);
			body -= dw + 10;
			profile(g, picked, x + w - dw, viewTop, dw, viewBottom - viewTop);
		} else if (picked != null) {
			viewBottom -= side ? 61 : 39;
			Draw.rect(g, x, viewBottom + 3, w, 1, 0x22FFFFFF);
			name(g, picked, x + 2, viewBottom + 8, false, w - 4);
			actions(g, picked, x, viewBottom + 21, w, side ? 2 : 4);
		}
		scroll = Math.clamp(scroll, 0, Math.max(0, contentHeight - (viewBottom - viewTop)));
		scrollShown = anim.to("scroll", scroll, 22f);
		int start = viewTop - Math.round(scrollShown);
		g.enableScissor(x, viewTop, x + body, viewBottom);
		contentHeight = (grid ? cards(g, list, x, start, body) : rows(g, list, x, start, body)) - start;
		if (list.isEmpty()) {
			String note = !preview && Friends.loading() ? "Loading friends..." : !searchF.isEmpty() ? "No matches" : "No friends to show";
			Draw.textCentered(g, font, note, x + body / 2, viewTop + 20, Theme.MUTED);
		}
		g.disableScissor();
		Scrollbar.draw(g, x + body + 3, viewTop, viewBottom - viewTop, contentHeight, scrollShown, v -> {scroll=scrollShown=v; anim.set("scroll",v);});
		if (tooltip != null) MenuTooltip.panel(g, font, tooltip, mx, my, width, height);
	}

	private void profile(GuiGraphicsExtractor g, Friend f, int x, int y, int w, int h) {
		int cx = x + w / 2;
		gradient(g, x, y, w, h, 8, Anim.withAlpha(accent(x, y), .19f), 0x72040710);
		Draw.roundOutline(g, x, y, w, h, 8, 0x22FFFFFF);
		if (f == null) {
			Draw.textCentered(g, font, "Select a friend", cx, y + h / 2 - 4, Theme.MUTED);
			return;
		}
		boolean tall = h >= 203;
		int size = tall ? 44 : 26;
		int ay = y + h - (tall ? 96 : 49);
		int top = y + (ay - y - size - 32) / 2;
		if (tall && h >= 256 && Config.get().friendsShowRank && !f.rank().isEmpty()) {
			String rank = Draw.fit(font, f.rank(), w - 32);
			int bw = font.width(rank) + 16;
			Draw.round(g, cx - bw / 2, y + 11, bw, 16, 7, 0x5C080913);
			Draw.textCentered(g, font, rank, cx, y + 15, Anim.lerpColor(f.rankColor(), 0xFFFFFFFF, .25f));
			top += 10;
		}
		Draw.circle(g, cx, top + size / 2, size * 3 / 4, 0x0FFFFFFF);
		avatar(g, f.name(), f.online(), cx - size / 2, top, size);
		int ty = top + size + 11;
		String label = Draw.fit(font, f.name(), w - 12);
		Draw.textCentered(g, font, label, cx, ty, Theme.TEXT);
		String status = Config.get().friendsShowLocation ? where(f) : f.online() ? "Online" : "Offline";
		Draw.textCentered(g, font, Draw.fit(font, status, w - 10), cx, ty + 13, accent(x, ty));
		actions(g, f, x + 8, ay, w - 16, tall ? 1 : 2);
	}

	private int rows(GuiGraphicsExtractor g, List<Friend> list, int x, int y, int w) {
		Config c = Config.get();
		for (var e : groups(list).entrySet()) {
			boolean offline = e.getKey().equals("OFFLINE");
			boolean folded = offline && c.friendsOfflineFolded && searchF.isEmpty();
			String heading = (offline ? (folded ? "+ " : "− ") : "") + e.getKey() + "  ·  " + e.getValue().size();
			int line = font.width(heading) + 9;
			Draw.text(g, font, heading, x + 2, y + 4, accent(x, y));
			Draw.rect(g, x + line, y + 8, w - line, 1, 0x1AFFFFFF);
			if (offline) hits.add(new Hit(x, y, w, 17, true, b -> {
				c.friendsOfflineFolded = !c.friendsOfflineFolded;
				Config.save();
			}));
			y += 17;
			if (folded) continue;
			for (Friend f : e.getValue()) {
				int h = c.friendsShowLocation ? 30 : 24;
				if (y + h >= viewTop && y < viewBottom) {
					tile(g, x, y, w, h, f);
					avatar(g, f.name(), f.online(), x + 7, y + h / 2 - 8, 16);
					name(g, f, x + 32, y + (c.friendsShowLocation ? 5 : 8), !f.online(), w - 40);
					if (c.friendsShowLocation) Draw.text(g, font, Draw.fit(font, where(f), w - 40), x + 32, y + 17, Theme.MUTED);
				}
				y += h + 3;
			}
		}
		return y;
	}

	private int cards(GuiGraphicsExtractor g, List<Friend> list, int x, int y, int w) {
		int cols = Math.max(2, (w + 6) / 132);
		int cw = (w + 6) / cols - 6;
		int h = Config.get().friendsShowLocation ? 69 : 56;
		for (int i = 0; i < list.size(); i++) {
			int bx = x + i % cols * (cw + 6), by = y + i / cols * (h + 6);
			if (by + h < viewTop || by >= viewBottom) continue;
			Friend f = list.get(i);
			tile(g, bx, by, cw, h, f);
			avatar(g, f.name(), f.online(), bx + cw / 2 - 12, by + 9, 24);
			name(g, f, bx + 8, by + 41, !f.online(), cw - 16);
			if (Config.get().friendsShowLocation) Draw.textCentered(g, font, Draw.fit(font, where(f), cw - 16), bx + cw / 2, by + 53, Theme.MUTED);
		}
		return y + (list.size() + cols - 1) / cols * (h + 6);
	}

	private void tile(GuiGraphicsExtractor g, int x, int y, int w, int h, Friend f) {
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, h);
		boolean on = f.name().equals(selected);
		Draw.round(g, x, y, w, h, 6, on ? Anim.withAlpha(accent(x, y), .18f) : over ? 0x23FFFFFF : 0x46070A14);
		if (on || over) Draw.roundOutline(g, x, y, w, h, 6, on ? accent(x, y) : 0x48FFFFFF);
		if (over && font.width(f.name()) + font.width(f.rank()) + 54 > w) tooltip = f.name();
		hits.add(new Hit(x, y, w, h, true, b -> select(f.name())));
	}

	private void select(String name) {
		selected = name.equals(selected) && style != FriendsStyle.LIST ? null : name;
		confirmRemove = null;
	}

	private boolean inView(double my) {
		return my >= viewTop && my < viewBottom;
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		searchFocused = false;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (h.scrolls && !inView(event.y())) continue;
			if (Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) {
				h.action.accept(event.button());
				return true;
			}
		}
		// A click outside the panel closes it.
		if (!Draw.inside(event.x(), event.y(), px, py, pw, ph)) {
			onClose();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		scroll -= (float) dy * 22;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (searchFocused) {
			if (searchF.key(event)) {
				scroll = 0;
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
				searchFocused = false;
				return true;
			}
			return true;
		}
		var bound = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(style == FriendsStyle.PANEL ? Zenith.FRIENDS_PANEL_KEY : Zenith.FRIENDS_KEY);
		if (bound.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM && bound.getValue() == key) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		String typed = event.codepointAsString();
		if (typed.codePointAt(0) < 32 || typed.indexOf('§') >= 0) return true;
		if (!searchFocused && (typed.isBlank() || dev.zenith.Config.get().searchNeedsClick)) return true;
		searchF.type(typed);
		searchFocused = true;
		scroll = 0;
		return true;
	}
}
