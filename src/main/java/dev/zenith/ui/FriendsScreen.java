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
 * grid of cards, or a slim panel that slides in from the side over the game. Themed with animated backgrounds.
 * In preview, made-up friends fill it when your real list isn't loaded.
 */
public final class FriendsScreen extends Screen {
	private record Hit(int x, int y, int w, int h, boolean scrolls, Consumer<Integer> action) {
	}

	private static final Identifier ICON = Identifier.fromNamespaceAndPath(Zenith.ID, "icon.png");

	private final Screen parent;
	private final FriendsStyle style;
	private final boolean preview;
	private final Anim anim = new Anim();
	private final List<Hit> hits = new ArrayList<>();
	private final long openedAt = Util.getMillis();
	private int px, py, pw, ph, viewTop, viewBottom, mouseX, mouseY, contentHeight;
	private float scroll, scrollShown;
	private String search = "";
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
		Friends.refresh();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** The side panel sits over the game as it is, without blurring it. */
	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (style != FriendsStyle.PANEL && !frosted()) super.extractBackground(g, mouseX, mouseY, partialTick);
	}

	@Override
	public void onClose() {
		Config.save();
		minecraft.setScreen(parent);
	}

	// ------------------------------------------------------------------ theme

	/** The menu theme whose scenery a friends-list theme uses. */
	static Config.MenuTheme sceneFor(FriendsTheme t) {
		return switch (t) {
			case MENU -> Theme.current();
			case SAKURA -> Config.MenuTheme.SAKURA;
			case RAINBOW -> Config.MenuTheme.RAINBOW;
			case GALAXY -> Config.MenuTheme.GALAXY;
			case OCEAN -> Config.MenuTheme.OCEAN;
			case AURORA -> Config.MenuTheme.AURORA;
			case EMBER -> Config.MenuTheme.EMBER;
			case SNOWFALL -> Config.MenuTheme.CHRISTMAS;
			case MIDNIGHT -> Config.MenuTheme.MIDNIGHT;
			case CUSTOM -> Config.MenuTheme.CUSTOM;
		};
	}

	private static FriendsTheme theme() {
		return Config.get().friendsTheme;
	}

	/** The custom color, darkened to {@code part} of itself over black. */
	private static int shade(float part) {
		return Anim.lerpColor(0xFF000000, Config.get().friendsColor | 0xFF000000, part) & 0xFFFFFF;
	}

	/** Frosted glass needs a world behind it. */
	static boolean frosted() {
		return Config.get().friendsFrosted && net.minecraft.client.Minecraft.getInstance().level != null;
	}

	/** The game's blur strength from before the glass changed it, or -1. */
	private static int blurWas = -1;

	/** A friends panel's background: solid, or glass with everything drawn before it blurred behind. */
	static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (!frosted()) {
			Draw.round(g, x, y, w, h, 8, panelColor());
			return;
		}
		Config c = Config.get();
		var blur = net.minecraft.client.Minecraft.getInstance().options.menuBackgroundBlurriness();
		if (blurWas < 0) blurWas = blur.get();
		blur.set(c.friendsFrost);
		MenuBlur.request(x, y, w, h, 8, c.friendsFrost, c.menuBlur);
		g.nextStratum();
		g.blurBeforeThisStratum();
		int glass = Math.round(Math.clamp(c.friendsGlass, 10, 90) * 2.55f);
		Draw.round(g, x, y, w, h, 8, glass << 24 | panelColor() & 0xFFFFFF);
	}

	/** Puts the blur strength back when a friends screen goes. */
	static void unfrost() {
		if (blurWas < 0) return;
		net.minecraft.client.Minecraft.getInstance().options.menuBackgroundBlurriness().set(blurWas);
		blurWas = -1;
	}

	@Override
	public void removed() {
		unfrost();
		super.removed();
	}

	static int panelColor() {
		return switch (theme()) {
			case MENU -> Theme.PANEL | 0xF0000000;
			case SAKURA -> 0xF01E1419;
			case RAINBOW -> 0xF0131320;
			case GALAXY -> 0xF00E0B1E;
			case OCEAN -> 0xF00A1822;
			case AURORA -> 0xF00B1517;
			case EMBER -> 0xF01A0F0C;
			case SNOWFALL -> 0xF0121722;
			case MIDNIGHT -> 0xF4050506;
			case CUSTOM -> Config.get().friendsBlack ? 0xF5000000 : 0xF0000000 | shade(0.14f);
		};
	}

	static int cardColor() {
		return switch (theme()) {
			case MENU -> Theme.CARD;
			case SAKURA -> 0xFF2C1D25;
			case RAINBOW -> 0xFF1E1E2E;
			case GALAXY -> 0xFF1C1733;
			case OCEAN -> 0xFF122633;
			case AURORA -> 0xFF14232A;
			case EMBER -> 0xFF2A1812;
			case SNOWFALL -> 0xFF1C2433;
			case MIDNIGHT -> 0xFF111113;
			case CUSTOM -> Config.get().friendsBlack ? 0xFF0F0F10 : 0xFF000000 | shade(0.25f);
		};
	}

	private int hoverColor() {
		return Anim.lerpColor(cardColor(), 0xFFFFFFFF, 0.06f);
	}

	/** The theme's colour at a spot, moving with time. */
	static int accent(int x, int y) {
		float t = Util.getMillis() / 1000f;
		float place = (x + y * 0.5f) / 300f;
		return switch (theme()) {
			case MENU -> Theme.accent(x, y);
			case SAKURA -> Anim.lerpColor(0xFFFF8FB8, 0xFFFFC9DD, 0.5f + 0.5f * (float) Math.sin(t * 1.5 + place * 4));
			case RAINBOW -> Theme.hsv(place - t * 0.15f, 0.6f, 1f);
			case GALAXY -> ArrayListHud.color(Config.ArrayTheme.GALAXY, place, x, y);
			case OCEAN -> ArrayListHud.color(Config.ArrayTheme.OCEAN, place, x, y);
			case AURORA -> ArrayListHud.color(Config.ArrayTheme.AURORA, place, x, y);
			case EMBER -> ArrayListHud.color(Config.ArrayTheme.EMBER, place, x, y);
			case SNOWFALL -> Anim.lerpColor(0xFFA8D8FF, 0xFFFFFFFF, 0.3f + 0.3f * (float) Math.sin(t + place * 3));
			case MIDNIGHT -> 0xFFD8D8E0;
			case CUSTOM -> Config.get().friendsColor | 0xFF000000;
		};
	}

	/** The theme's moving background touches, inside the panel. */
	private void decorate(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Config.MenuTheme scene = sceneFor(theme());
		if (Config.get().themeDecorations) {
			ThemeFx.videoActive = false;
			ThemeFx.backdrop(g, x, y, w, h, scene);
			ThemeFx.foreground(g, x, y, w, h, scene);
			return;
		}
		float t = (Util.getMillis() - openedAt) / 1000f + 30;
		g.enableScissor(x, y, x + w, y + h);
		switch (theme()) {
			case SAKURA -> {
				for (int i = 0; i < 26; i++) {
					float sx = frac(i * 0.6180339f), speed = 14 + (i % 5) * 5;
					float fy = (sx * 400 + t * speed) % (h + 20) - 10;
					float fx = (sx * w + (float) Math.sin(t * 0.9 + i) * 18 + t * 6) % w;
					int c = Anim.withAlpha(i % 3 == 0 ? 0xFFFFC9DD : 0xFFFF8FB8, 0.55f);
					boolean flip = Math.sin(t * 2 + i) > 0;
					Draw.rect(g, x + Math.round(fx), y + Math.round(fy), flip ? 3 : 2, flip ? 2 : 3, c);
				}
			}
			case GALAXY -> {
				for (int i = 0; i < 50; i++) {
					float sx = frac(i * 0.7548777f), sy = frac(i * 0.5698403f);
					float a = 0.25f + 0.75f * (0.5f + 0.5f * (float) Math.sin(t * (1 + i % 4) + i));
					Draw.rect(g, x + Math.round(sx * w), y + Math.round(sy * h), 1, 1, Anim.withAlpha(i % 7 == 0 ? 0xFFB15CFF : 0xFFFFFFFF, a * 0.8f));
				}
			}
			case OCEAN -> {
				for (int i = 0; i < 18; i++) {
					float sx = frac(i * 0.6180339f), speed = 10 + (i % 4) * 6;
					float fy = h - ((sx * 500 + t * speed) % (h + 20));
					int r = 1 + i % 3;
					Draw.circle(g, x + Math.round(sx * w + (float) Math.sin(t + i) * 4), y + Math.round(fy), r, Anim.withAlpha(0xFF7FE3FF, 0.35f));
				}
			}
			case EMBER -> {
				for (int i = 0; i < 24; i++) {
					float sx = frac(i * 0.6180339f), speed = 12 + (i % 5) * 7;
					float life = ((sx * 300 + t * speed) % (h + 10)) / (h + 10);
					float fy = h - life * (h + 10);
					int c = Anim.lerpColor(0xFFFFD45E, 0xFFFF3D3D, life);
					Draw.rect(g, x + Math.round(sx * w + (float) Math.sin(t * 2 + i) * 6), y + Math.round(fy), 1, 2, Anim.withAlpha(c, 0.7f * (1 - life)));
				}
			}
			case SNOWFALL -> {
				for (int i = 0; i < 40; i++) {
					float sx = frac(i * 0.6180339f), speed = 8 + (i % 4) * 4;
					float fy = (sx * 600 + t * speed) % (h + 10) - 5;
					Draw.rect(g, x + Math.round((sx * w + (float) Math.sin(t * 0.7 + i) * 8 + w) % w), y + Math.round(fy), 1 + i % 2, 1 + i % 2, Anim.withAlpha(0xFFFFFFFF, 0.5f));
				}
			}
			case AURORA -> {
				for (int band = 0; band < 3; band++) {
					for (int i = 0; i < w; i += 2) {
						float wave = (float) Math.sin(i / 40f + t * (0.6 + band * 0.2) + band * 2) * 10 + band * 14 + 8;
						int c = ArrayListHud.color(Config.ArrayTheme.AURORA, i / 300f + band * 0.3f, x + i, y);
						Draw.rect(g, x + i, y + Math.round(wave), 2, 10, Anim.withAlpha(c, 0.10f));
					}
				}
			}
			case RAINBOW -> {
				for (int i = 0; i < w; i += 3) Draw.rect(g, x + i, y + h - 2, 3, 2, Anim.withAlpha(accent(x + i, y + h), 0.8f));
			}
			case MENU, MIDNIGHT -> {
			}
		}
		g.disableScissor();
	}

	private static float frac(float v) {
		return v - (float) Math.floor(v);
	}

	// ------------------------------------------------------------------ data

	private List<Friend> source() {
		if (preview && !Friends.loaded()) return Friends.sample();
		return Friends.all();
	}

	private List<Friend> shown() {
		Config c = Config.get();
		String q = search.trim().toLowerCase(Locale.ROOT);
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
		float fade = dim ? 0.55f : 1f;
		int cx = x;
		CustomNames.Custom custom = c.friendsCustomNames ? CustomNames.lookup(f.name()) : null;
		boolean rainbowRank = custom != null && custom.rainbow() && Config.get().rainbowRank;
		int letter = 0;
		if (c.friendsShowRank && !f.rank().isEmpty()) {
			String tag = "[" + f.rank() + "] ";
			if (rainbowRank) {
				for (int k = 0; k < tag.length(); k++) {
					String ch = tag.substring(k, k + 1);
					Draw.text(g, font, ch, cx, y, Anim.withAlpha(CustomNames.rainbow(letter++), fade));
					cx += font.width(ch);
				}
			} else {
				Draw.text(g, font, tag, cx, y, Anim.withAlpha(f.rankColor(), fade));
				cx += font.width(tag);
			}
		}
		// Someone with the gold name and no custom one has no other text.
		String shownName = custom != null && custom.name() != null ? custom.name() : f.name();
		shownName = Draw.fit(font, shownName, Math.max(20, maxW - (cx - x)));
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
		if (c.friendsShowIronman && f.ironman()) {
			Draw.text(g, font, "♲", cx + 3, y, Anim.withAlpha(0xFFB8C2CC, fade));
			cx += 3 + font.width("♲");
		}
		if (c.friendsShowZenith && Friends.usesZenith(f.name())) {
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

	private void chip(GuiGraphicsExtractor g, int x, int y, String label, boolean on, Runnable press) {
		int w = font.width(label) + 14, h = 14;
		boolean over = Draw.inside(mouseX, mouseY, x, y, w, h);
		Draw.round(g, x, y, w, h, 7, on ? accent(x, y) : over ? hoverColor() : cardColor());
		Draw.text(g, font, label, x + 7, y + 3, on ? 0xFF111111 : Theme.TEXT);
		hits.add(new Hit(x, y, w, h, false, b -> {
			press.run();
			Config.save();
		}));
	}

	private int chipWidth(String label) {
		return font.width(label) + 14;
	}

	private void searchBox(GuiGraphicsExtractor g, int x, int y, int w) {
		int h = 14;
		Draw.round(g, x, y, w, h, 7, searchFocused ? hoverColor() : cardColor());
		if (searchFocused) Draw.roundOutline(g, x, y, w, h, 7, accent(x, y));
		if (search.isEmpty() && !searchFocused) Draw.text(g, font, "⌕ Search", x + 6, y + 3, Theme.FAINT);
		else {
			String s = search;
			while (font.width(s) > w - 14 && !s.isEmpty()) s = s.substring(1);
			Draw.text(g, font, s, x + 6, y + 3, Theme.TEXT);
			if (searchFocused && Util.getMillis() / 500 % 2 == 0) Draw.rect(g, x + 7 + font.width(s), y + 3, 1, 8, Theme.TEXT);
		}
		hits.add(new Hit(x, y, w, h, false, b -> searchFocused = true));
	}

	/** The friend's actions, as a row of buttons; returns its height. */
	private int actions(GuiGraphicsExtractor g, Friend f, int x, int y, int w, boolean stacked) {
		String[][] buttons = {{"Message", "msg"}, {"Party invite", "party"}, {"Boop", "boop"}, {confirmRemove != null && confirmRemove.equals(f.name()) ? "Sure? Remove" : "Remove", "remove"}};
		int h = 16, gap = 4;
		int bw = stacked ? w : (w - gap * (buttons.length - 1)) / buttons.length;
		for (int i = 0; i < buttons.length; i++) {
			int bx = stacked ? x : x + i * (bw + gap), by = stacked ? y + i * (h + gap) : y;
			String id = buttons[i][1];
			boolean over = Draw.inside(mouseX, mouseY, bx, by, bw, h);
			boolean main = i == 0, danger = id.equals("remove");
			int bg = main ? accent(bx, by) : over ? hoverColor() : Anim.lerpColor(cardColor(), 0xFFFFFFFF, 0.03f);
			Draw.round(g, bx, by, bw, h, 5, main && over ? Anim.lerpColor(bg, 0xFFFFFFFF, 0.2f) : bg);
			Draw.textCentered(g, font, Draw.fit(font, buttons[i][0], bw - 4), bx + bw / 2, by + 4, main ? 0xFF111111 : danger ? Theme.BAD : Theme.TEXT);
			hits.add(new Hit(bx, by, bw, h, false, b -> act(f, id)));
		}
		return stacked ? buttons.length * (h + gap) - gap : h;
	}

	private void act(Friend f, String what) {
		if (preview && !Friends.loaded()) return;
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

	private void header(GuiGraphicsExtractor g, int x, int y, int w, List<Friend> all) {
		long online = all.stream().filter(Friend::online).count();
		Draw.textScaled(g, font, "Friends", x, y, 1.4f, Theme.TEXT);
		int tx = x + Math.round(font.width("Friends") * 1.4f) + 8;
		Draw.text(g, font, online + " online · " + all.size(), tx, y + 3, accent(tx, y));
		if (preview) Draw.text(g, font, Friends.loaded() ? "Preview" : "Preview · sample friends", tx, y + 13, Theme.FAINT);
		else if (Friends.loading()) Draw.text(g, font, "Loading…", tx, y + 13, Theme.FAINT);
		// Search and refresh, at the right.
		searchBox(g, x + w - 140, y + 1, 120);
		int rx = x + w - 14;
		boolean over = Draw.inside(mouseX, mouseY, rx - 2, y, 16, 14);
		Draw.text(g, font, "⟳", rx, y + 3, over ? accent(rx, y) : Theme.MUTED);
		if (over) tooltip = "Refresh (runs /f list quietly)";
		hits.add(new Hit(rx - 2, y, 16, 14, false, b -> Friends.refresh()));
	}

	private int toolbar(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		int cx = x;
		String sort = switch (c.friendsSort) {
			case RANK -> "By rank";
			case NAME -> "By name";
			case LOCATION -> "By place";
		};
		chip(g, cx, y, sort, false, () -> c.friendsSort = Config.FriendsSort.values()[(c.friendsSort.ordinal() + 1) % 3]);
		cx += chipWidth(sort) + 4;
		chip(g, cx, y, "Hide offline", c.friendsHideOffline, () -> c.friendsHideOffline = !c.friendsHideOffline);
		cx += chipWidth("Hide offline") + 4;
		if (style != FriendsStyle.GRID) {
			chip(g, cx, y, "Groups", c.friendsGroupByRank, () -> c.friendsGroupByRank = !c.friendsGroupByRank);
			cx += chipWidth("Groups") + 4;
		}
		return y + 18;
	}

	// ------------------------------------------------------------------ frame

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		anim.frame();
		hits.clear();
		tooltip = null;
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		Theme.refresh();
		scroll = Math.clamp(scroll, 0, Math.max(0, contentHeight - (viewBottom - viewTop)));
		scrollShown = anim.to("scroll", scroll, 22f);
		List<Friend> list = shown();
		if (selected != null && list.stream().noneMatch(f -> f.name().equals(selected))) selected = null;
		switch (style) {
			case LIST -> listStyle(g, list);
			case GRID -> gridStyle(g, list);
			case PANEL -> panelStyle(g, list);
		}
		if (tooltip != null) Draw.tooltip(g, font, tooltip, mouseX, mouseY, width, height);
	}

	private void frame(GuiGraphicsExtractor g) {
		Draw.rect(g, 0, 0, width, height, 0x66000000);
		panel(g, px, py, pw, ph);
		if (!preview && py >= 18) zenithTab(g);
		decorate(g, px, py, pw, ph);
		Draw.roundOutline(g, px, py, pw, ph, 8, Anim.withAlpha(accent(px, py), 0.45f));
	}

	/** The tabs above the panel: this server friend list, Zenith friends (private chat) and the list's settings. */
	private void zenithTab(GuiGraphicsExtractor g) {
		FriendsSettingsScreen.tabs(g, font, px, py - 17, mouseX, mouseY, 0, (x, y, w, h, a) -> hits.add(new Hit(x, y, w, h, false, k -> a.run())));
	}

	private void emptyNote(GuiGraphicsExtractor g, int cx, int y, List<Friend> list) {
		String note = Friends.loading() ? "Loading your friends…" : !Friends.loaded() && !preview ? "Couldn't load your friends yet: try ⟳"
				: !search.isBlank() ? "Nobody matches \"" + search.trim() + "\"" : "Nobody to show";
		if (list.isEmpty()) Draw.textCentered(g, font, note, cx, y + 20, Theme.MUTED);
	}

	/** A: groups down the left, the picked friend's card on the right. */
	private void listStyle(GuiGraphicsExtractor g, List<Friend> list) {
		pw = Math.min(560, width - 20);
		ph = Math.min(360, height - 20);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		frame(g);
		int x = px + 14, w = pw - 28;
		header(g, x, py + 12, w, source());
		int listW = Math.round(w * 0.6f);
		int y = toolbar(g, x, py + 36, listW);
		viewTop = y + 2;
		viewBottom = py + ph - 10;
		g.enableScissor(x - 2, viewTop, x + listW + 2, viewBottom);
		int ry = viewTop - Math.round(scrollShown), start = ry;
		Config c = Config.get();
		for (var e : groups(list).entrySet()) {
			boolean offline = e.getKey().equals("OFFLINE");
			boolean folded = offline && c.friendsOfflineFolded && search.isBlank();
			boolean overHead = inView(mouseY) && Draw.inside(mouseX, mouseY, x, ry, listW, 14);
			Draw.text(g, font, (offline ? (folded ? "▸ " : "▾ ") : "") + e.getKey() + " · " + e.getValue().size(), x + 2, ry + 3, overHead && offline ? Theme.TEXT : Theme.FAINT);
			if (offline && inView(ry + 7)) hits.add(new Hit(x, ry, listW, 14, true, b -> {
				c.friendsOfflineFolded = !c.friendsOfflineFolded;
				Config.save();
			}));
			ry += 15;
			if (folded) continue;
			for (Friend f : e.getValue()) {
				int h = 20;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, x, ry, listW, h);
				boolean sel = f.name().equals(selected);
				if (sel || over) Draw.round(g, x, ry, listW, h, 5, sel ? Anim.withAlpha(accent(x, ry), 0.22f) : hoverColor());
				Heads.draw(g, f.name(), x + 4, ry + 3, 14, cardColor());
				int nameEnd = name(g, f, x + 24, ry + 6, !f.online(), listW - 100);
				if (c.friendsShowLocation) {
					String at = where(f);
					Draw.textRight(g, font, Draw.fit(font, at, Math.max(30, x + listW - 14 - nameEnd - 8)), x + listW - 14, ry + 6, f.online() ? Theme.MUTED : Theme.FAINT);
				}
				Draw.circle(g, x + listW - 6, ry + 10, 2, f.online() ? Theme.GOOD : 0xFF555A66);
				String n = f.name();
				hits.add(new Hit(x, ry, listW, h, true, b -> select(n)));
				ry += h + 1;
			}
			ry += 4;
		}
		emptyNote(g, x + listW / 2, ry, list);
		contentHeight = ry - start;
		g.disableScissor();

		// The picked friend.
		int dx = x + listW + 10, dw = w - listW - 10, dy = py + 36;
		Draw.round(g, dx, dy, dw, viewBottom - dy, 8, cardColor());
		Friend f = list.stream().filter(k -> k.name().equals(selected)).findFirst().orElse(list.stream().filter(Friend::online).findFirst().orElse(null));
		if (f == null) {
			Draw.textCentered(g, font, "Pick a friend", dx + dw / 2, dy + 40, Theme.FAINT);
			return;
		}
		int size = 40;
		Heads.draw(g, f.name(), dx + (dw - size) / 2, dy + 12, size, hoverColor());
		int nameW = name(g, f, 0, -1000, false, 999) - 0;
		name(g, f, dx + (dw - nameW) / 2, dy + 60, false, dw - 10);
		String status = where(f);
		Draw.textCentered(g, font, status, dx + dw / 2, dy + 73, f.online() ? Theme.GOOD : Theme.FAINT);
		if (Friends.usesZenith(f.name())) Draw.textCentered(g, font, "Uses Zenith", dx + dw / 2, dy + 85, accent(dx, dy));
		actions(g, f, dx + 10, dy + 100, dw - 20, true);
	}

	/** B: a grid of cards; the picked friend's actions along the bottom. */
	private void gridStyle(GuiGraphicsExtractor g, List<Friend> list) {
		pw = Math.min(560, width - 20);
		ph = Math.min(360, height - 20);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		frame(g);
		int x = px + 14, w = pw - 28;
		header(g, x, py + 12, w, source());
		int y = toolbar(g, x, py + 36, w);
		Friend picked = list.stream().filter(k -> k.name().equals(selected)).findFirst().orElse(null);
		viewTop = y + 4;
		viewBottom = py + ph - (picked != null ? 34 : 10);
		int cols = Math.max(3, w / 96), gap = 6, cw = (w - gap * (cols - 1)) / cols, ch = 62;
		g.enableScissor(x - 2, viewTop, x + w + 2, viewBottom);
		int top = viewTop - Math.round(scrollShown);
		Config c = Config.get();
		for (int i = 0; i < list.size(); i++) {
			Friend f = list.get(i);
			int cx = x + (i % cols) * (cw + gap), cy = top + (i / cols) * (ch + gap);
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, cy, cw, ch);
			boolean sel = f.name().equals(selected);
			Draw.round(g, cx, cy, cw, ch, 8, over ? hoverColor() : cardColor());
			if (sel) Draw.roundOutline(g, cx, cy, cw, ch, 8, accent(cx, cy));
			Heads.draw(g, f.name(), cx + (cw - 26) / 2, cy + 7, 26, hoverColor());
			if (!f.online()) Draw.round(g, cx + (cw - 26) / 2, cy + 7, 26, 26, 3, 0x88000000);
			Draw.circle(g, cx + (cw + 26) / 2, cy + 32, 3, f.online() ? Theme.GOOD : 0xFF555A66);
			Friend shownName = new Friend(f.name(), c.friendsShowRank && cw < 110 ? "" : f.rank(), f.rankColor(), f.nameColor(), f.online(), f.location(), f.ironman());
			int nw = name(g, shownName, 0, -1000, false, cw - 8);
			name(g, shownName, cx + Math.max(4, (cw - nw) / 2), cy + 38, !f.online(), cw - 8);
			if (c.friendsShowLocation) Draw.textCentered(g, font, Draw.fit(font, where(f), cw - 8), cx + cw / 2, cy + 49, f.online() ? Theme.MUTED : Theme.FAINT);
			String n = f.name();
			hits.add(new Hit(cx, cy, cw, ch, true, b -> select(n)));
		}
		int rows = (list.size() + cols - 1) / cols;
		contentHeight = rows * (ch + gap);
		emptyNote(g, x + w / 2, viewTop, list);
		g.disableScissor();
		if (picked != null) {
			int by = py + ph - 26;
			int nameEnd = name(g, picked, x, by + 4, false, w / 3);
			actions(g, picked, nameEnd + 10, by, x + w - nameEnd - 10, false);
		}
	}

	/** C: a slim panel sliding in from the side, over the game. */
	private void panelStyle(GuiGraphicsExtractor g, List<Friend> list) {
		Config c = Config.get();
		float in = Anim.out(Anim.clamp01((Util.getMillis() - openedAt) / 220f));
		pw = Math.min(190, width / 2);
		ph = height - 16;
		int slide = Math.round((1 - in) * (pw + 12));
		px = c.friendsPanelRight ? width - pw - 8 + slide : 8 - slide;
		py = 8;
		panel(g, px, py, pw, ph);
		decorate(g, px, py, pw, ph);
		Draw.roundOutline(g, px, py, pw, ph, 8, Anim.withAlpha(accent(px, py), 0.45f));
		int x = px + 8, w = pw - 16;
		long online = source().stream().filter(Friend::online).count();
		Draw.text(g, font, "Friends", x, py + 9, Theme.TEXT);
		Draw.textRight(g, font, online + " online", x + w - 14, py + 9, Theme.GOOD);
		int rx = x + w - 9;
		boolean overR = Draw.inside(mouseX, mouseY, rx - 2, py + 6, 12, 14);
		Draw.text(g, font, "⟳", rx, py + 9, overR ? accent(rx, py) : Theme.MUTED);
		hits.add(new Hit(rx - 2, py + 6, 12, 14, false, b -> Friends.refresh()));
		searchBox(g, x, py + 22, w);
		viewTop = py + 40;
		Friend picked = list.stream().filter(k -> k.name().equals(selected)).findFirst().orElse(null);
		viewBottom = py + ph - (picked != null ? 94 : 6);
		g.enableScissor(px, viewTop, px + pw, viewBottom);
		int ry = viewTop - Math.round(scrollShown), start = ry;
		for (var e : groups(list).entrySet()) {
			boolean offline = e.getKey().equals("OFFLINE");
			boolean folded = offline && c.friendsOfflineFolded && search.isBlank();
			if (offline || c.friendsGroupByRank) {
				Draw.text(g, font, (offline ? (folded ? "▸ " : "▾ ") : "") + e.getKey() + " (" + e.getValue().size() + ")", x + 2, ry + 2, Theme.FAINT);
				if (offline && inView(ry + 6)) hits.add(new Hit(x, ry, w, 12, true, b -> {
					c.friendsOfflineFolded = !c.friendsOfflineFolded;
					Config.save();
				}));
				ry += 13;
			}
			if (folded) continue;
			for (Friend f : e.getValue()) {
				int h = 18;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, x, ry, w, h);
				boolean sel = f.name().equals(selected);
				if (sel || over) Draw.round(g, x, ry, w, h, 5, sel ? Anim.withAlpha(accent(x, ry), 0.22f) : hoverColor());
				Heads.draw(g, f.name(), x + 3, ry + 3, 12, cardColor());
				name(g, f, x + 19, ry + 5, !f.online(), w - 34);
				Draw.circle(g, x + w - 6, ry + 9, 2, f.online() ? Theme.GOOD : 0xFF555A66);
				if (over && c.friendsShowLocation) tooltip = where(f);
				String n = f.name();
				hits.add(new Hit(x, ry, w, h, true, b -> select(n)));
				ry += h + 1;
			}
		}
		emptyNote(g, x + w / 2, ry, list);
		contentHeight = ry - start;
		g.disableScissor();
		if (picked != null) {
			int by = py + ph - 88;
			Draw.rect(g, x, by - 4, w, 1, Anim.withAlpha(0xFFFFFFFF, 0.08f));
			name(g, picked, x, by, false, w);
			Draw.text(g, font, Draw.fit(font, where(picked), w), x, by + 10, picked.online() ? Theme.MUTED : Theme.FAINT);
			int half = (w - 4) / 2;
			int ay = by + 24;
			// Two by two: Message and Party, then Boop and Remove.
			String[][] b = {{"Message", "msg"}, {"Party", "party"}, {"Boop", "boop"}, {picked.name().equals(confirmRemove) ? "Sure?" : "Remove", "remove"}};
			for (int i = 0; i < 4; i++) {
				int bx = x + (i % 2) * (half + 4), byy = ay + (i / 2) * 20;
				boolean over = Draw.inside(mouseX, mouseY, bx, byy, half, 16);
				int bg = i == 0 ? accent(bx, byy) : over ? hoverColor() : cardColor();
				Draw.round(g, bx, byy, half, 16, 5, bg);
				Draw.textCentered(g, font, b[i][0], bx + half / 2, byy + 4, i == 0 ? 0xFF111111 : i == 3 ? Theme.BAD : Theme.TEXT);
				String what = b[i][1];
				hits.add(new Hit(bx, byy, half, 16, false, k -> act(picked, what)));
			}
		}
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
			if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
				search = search.substring(0, search.length() - 1);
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
		if (search.length() < 24) search += typed;
		searchFocused = true;
		scroll = 0;
		return true;
	}
}
