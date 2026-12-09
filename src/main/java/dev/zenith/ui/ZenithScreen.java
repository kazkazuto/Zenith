package dev.zenith.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.zenith.Changelog;
import dev.zenith.Config;
import dev.zenith.Config.AccentMode;
import dev.zenith.Config.ClickMode;
import dev.zenith.Config.MenuTheme;
import dev.zenith.Config.RainbowStyle;
import dev.zenith.Keys;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.Staff;
import dev.zenith.feature.CustomNames;
import dev.zenith.feature.Emojis;
import dev.zenith.feature.QuickJoin;
import dev.zenith.feature.StaffTools;
import dev.zenith.feature.ChatCommands;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.Freecam;
import dev.zenith.feature.PlayerEsp;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.setting.Setting;
import dev.zenith.setting.TextSetting;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** The settings menu: a sidebar of pages on the left, each page's settings as cards on the right. */
public final class ZenithScreen extends Screen {
	/** The sidebar's sections; each holds a few pages and opens to show them. */
	private enum Group {
		NONE(""), GENERAL("General"), CHAT("Chat"), SOCIAL("Fun"), SKYBLOCK("DragSim"), VISUALS("Visuals"), STAFF("Staff"), CAPES("Cosmetics");

		final String title;

		Group(String title) {
			this.title = title;
		}
	}

	private enum Page {
		FAVORITES("favorites", "Favorites", "Your starred features, all in one place. Star any toggle with its ☆; unfold one with ▸ to change its settings here.", Group.NONE),
		CHAT("chat", "Chat Commands", "Commands anyone can type in chat with a ! in front, answered by you automatically. Hover a command to see what it does.", Group.CHAT),
		AUTOGG("autogg", "Auto GG", "Says GG in all chat when the server announces someone's rare drop. Only the server's own announcement counts, and staff drops are skipped.", Group.CHAT),
		AUTOW("autow", "Auto W", "Says W in all chat when someone activates a live booster. Pick which boosters, and what to say.", Group.CHAT),
		CHATTOOLS("chattools", "Chat Tools", "Emoji autocomplete, custom names for chosen players, and fake messages only you can see.", Group.CHAT),
		SOCIAL("social", "Social", "Your friends list and Zenith friends, boop, hug, poke and slap people, high five other Zenith users, and Meow mode.", Group.SOCIAL),
		ARCADE("arcade", "Arcade", "Garden Defense, Block Clicker with its casino, Snake, 2048: Ores, Flappy Phantom and Wordle.", Group.SOCIAL),
		PETS("pets", "Pets", "A floating pet and a pet on your head, with a live preview. Only you see the floating one.", Group.CAPES),
		JOKES("jokes", "Jokes", "Pirate tokens, jumpscares, and big heads and tiny players.", Group.SOCIAL),
		DROPS("drops", "Drop Alerts", "A sound, a flash and a pop-up for the drops you care about.", Group.SKYBLOCK),
		DUNGEONS("dungeons", "Dungeons", "Trails to the rooms still to do, and alerts for keys.", Group.SKYBLOCK),
		STORAGE("storage", "Storage", "A modern storage view (every page at once, with search) and previews of each page when you hover it, plus an inventory preview on screen. Colors follow a theme you pick, or Clear.", Group.SKYBLOCK),
		ADVENT("advent", "Advent Calendar", "Tracks your advent calendar quests on screen. Open the calendar once to read them; Zenith counts your kills until you open it again.", Group.SKYBLOCK),
		UTILITIES("utilities", "Utilities", "Fire sales, off-hand placement blocking, waypoints, pet keybinds, hiding scythe effects, the DragSim quick join button, how the profile viewer looks and hotbar scroll lock.", Group.GENERAL),
		AFK("afk", "AFK Mode", "Keeps the /afk menu open for its Dragon Loot Credits: reopens it whenever it closes, pauses anything that would get in its way, and reconnects you if you drop.", Group.GENERAL),
		CLICKER("clicker", "Auto Clicker", "Clicks for you at up to 10 CPS, with its own mode and speed for each mouse button.", Group.GENERAL),
		SOUNDS("sounds", "Sounds", "The wither spawn sound, Meow mode, and Dopamine and Meowmere mode, which turn the game's sounds into dings or meows.", Group.GENERAL),
		COMMANDS("commands", "Commands", "Keys that run commands, and short commands that stand for longer ones.", Group.GENERAL),
		VGENERAL("vgeneral", "General", "Hidden armor and your Discord activity.", Group.VISUALS),
		ARRAYLIST("arraylist", "Array List", "A list of what's switched on, sliding in and out, colored by a flowing theme. Pick what it shows; anything it shows leaves the Status HUD.", Group.VISUALS),
		MENUTHEME("menutheme", "Menu Theme", "Themes (seasonal, animated and presets), decorations, colors, the opening animation, search and the menu key.", Group.VISUALS),
		ITEMS("items", "Items & Damage", "Rarity marks on item slots (lines, boxes, fills and glows) and the floating damage numbers: shortened, crits only, hidden, or recolored.", Group.SKYBLOCK),
		APPEARANCE("appearance", "Display", "Freelook, fullbright, the game window and the HUD labels.", Group.VISUALS),
		NAMETAGS("nametags", "Name Tags", "See your own name tag over your head in third person, and badges before the names of everyone playing with Zenith (pick yours here).", Group.VISUALS),
		MEDIA("media", "Media Player", "What's playing on Spotify, YouTube or any other app, on your HUD with its cover, a progress bar and buttons.", Group.VISUALS),
		UPDATES("updates", "Updates", "Update notices and how often to be reminded.", Group.GENERAL),
		CAPES("capes", "Zenith Capes", "Animated capes made for Zenith. Pick a shape and a design and see it on the preview. Other Zenith users see yours.", Group.CAPES),
		SPECIALCAPES("specialcapes", "Special Capes", "Capes from clips and art, each fitting Classic and Long flowing.", Group.CAPES),
		COLLECTIBLES("collectibles", "Collectibles", "Cosmetics you earn and keep forever: a gold name, a golden aura and trail and the pirate capes from finding a pirate token. Switch each on or off.", Group.CAPES),
		STAFF("staff", "Staff", "Tools for DragSim staff: freecam, fly speed, check timers, vanish status and automatic macro checks.", Group.STAFF),
		STAFFTOOLS("stafftools", "Staff Tools", "The punish menu (/punish), the alt check menu, staff chat and chat spy panels, report inbox, watch list, nick reveal, rank colors and the staff status panel.", Group.STAFF),
		ESP("esp", "Player ESP", "Outline players through walls. /esp <name> adds one, /esp all highlights everyone, /esp off clears it.", Group.STAFF),
		FREECAM("freecam", "Freecam", "Fly the camera away from your body. Nothing you click, use or drop reaches the world while it's on.", Group.STAFF),
		WHATSNEW("whatsnew", "What's New", "Everything that's changed, newest first.", Group.NONE);

		final String id, title, description;
		final Group group;

		Page(String id, String title, String description, Group group) {
			this.id = id;
			this.title = title;
			this.description = description;
			this.group = group;
		}
	}

	private record Hit(int x, int y, int w, int h, boolean scrolls, Consumer<Integer> action) {
	}

	private record Slider(String id, int x, int w, int min, int max, IntConsumer set) {
		void at(double mouseX) {
			double t = Math.clamp((mouseX - x) / (double) w, 0, 1);
			set.accept((int) Math.round(min + t * (max - min)));
		}
	}

	/** A text box being typed in: the ESP name box, or a text setting of a ported feature. */
	private interface Field {
		String get();

		void set(String value);

		int max();

		boolean accepts(String typed);

		void enter();
	}

	private record Card(int h, float hover) {
	}

	private static final int SIDEBAR = 160, MIN_CARD = 34, GAP = 6, R = 8;

	/** The page you were last on, kept for the next time the menu opens. */
	private static Page page = Page.CLICKER;
	/** The sidebar section that's open; the one holding the page you're on opens with it. */
	private static Group open = Group.GENERAL;

	private final Anim anim = new Anim();
	private final List<Hit> hits = new ArrayList<>();
	private long openedAt;
	private int px, py, pw, ph, viewTop, viewBottom;
	private int mouseX, mouseY;
	/** Where the page was scrolled to; kept between openings so the menu comes back where you left it. */
	private static float scroll;
	private float scrollShown;
	private boolean barDrag, rightDrag;
	private int barY0, barH0;
	private double barGrab;
	private int contentHeight;
	/** Whether this page had something new when it was opened, so its NEW badges stay up while you look. */
	private boolean pageFresh;
	/** Set just before a row is drawn to give its card a NEW badge. */
	private boolean nextNew;
	private String tooltip;
	/** What's typed in the search box; non-empty shows matching settings from every page. */
	private String search = "";
	private boolean searchFocused;
	/** While searching: the page title to draw before that page's first match, and how many matched. */
	private String pendingHeader;
	private int matches;
	private boolean searching() {
		return favMode || !search.isBlank();
	}

	/** While drawing the Favorites page: only starred toggles show, and the rows after an unfolded one, up to its section's end. */
	private boolean favMode;
	/** The starred toggle whose settings are being shown below it, while drawing Favorites. */
	private String favGroup;
	/** Starred toggles unfolded on the Favorites page; folded again when you leave it. */
	private final java.util.Set<String> unfolded = new java.util.HashSet<>();

	private Slider dragging;
	/** The cape preview stays still until you drag it round; this is its turn in degrees, kept between openings. */
	public static float previewYaw = 0f;
	private boolean rotating, rotatingPet;
	private int headPetTab = -1;
	private float petPreviewYaw = 180f;
	private KeyMapping listening;
	private Field editing;
	private String espField = "";
	private final Field espBox = new Field() {
		public String get() {
			return espField;
		}

		public void set(String value) {
			espField = value;
		}

		public int max() {
			return 16;
		}

		public boolean accepts(String typed) {
			return typed.matches("\\w");
		}

		public void enter() {
			addEspName();
		}
	};

	public ZenithScreen() {
		super(Component.literal("Zenith"));
	}

	@Override
	public void added() {
		super.added();
		openedAt = Util.getMillis();
		blurBefore = minecraft.options.menuBackgroundBlurriness().get();
		show(page);
		soundsOn = true;
	}

	/** Hides the screen's own font so the whole menu can be written in the typeface picked. */
	private net.minecraft.client.gui.Font font = net.minecraft.client.Minecraft.getInstance().font;
	private int blurBefore = 5;
	private boolean soundsOn;

	private void show(Page p) {
		if (soundsOn && p != page) MenuSounds.tab();
		// Freecam lives on the Staff page now; staff pages are only for staff.
		if (p == Page.FREECAM) p = Page.STAFF;
		if (p.group == Group.STAFF && !Staff.is()) p = Page.CLICKER;
		boolean samePage = p == page;
		if (p != Page.FAVORITES) unfolded.clear();
		page = p;
		if (p.group != Group.NONE) open = p.group;
		pageFresh = Changelog.isNew(p.id);
		Changelog.seen(p.id);
		if (!samePage) scroll = 0;
		scrollShown = scroll;
		anim.set("scroll", scroll);
		editing = null;
		listening = null;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		minecraft.options.menuBackgroundBlurriness().set(blurBefore);
		Config.save();
		Features.save();
		super.removed();
	}

	// ------------------------------------------------------------------ frame

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		this.font = MenuFonts.get(minecraft.font);
		minecraft.options.menuBackgroundBlurriness().set(Config.get().menuBlur);
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		anim.frame();
		hits.clear();
		tooltip = null;
		this.mouseX = mouseX;
		sectionRowsShown.putAll(sectionRows);
		this.mouseY = mouseY;

		Theme.refresh();
		pw = Math.min(600, width - 20);
		ph = Math.min(390, height - 20);
		px = (width - pw) / 2;
		py = (height - ph) / 2;

		// The opening animation: how far in (0 to 1), and the fade, slide and zoom that go with the style picked.
		Config.MenuAnimation style = Config.get().menuAnimation;
		float raw = style == Config.MenuAnimation.NONE ? 1f : Anim.clamp01((Util.getMillis() - openedAt) / (style == Config.MenuAnimation.BOUNCE ? 420f : 260f));
		animating = raw < 1f;
		float eased = Anim.out(raw);
		float alpha = style == Config.MenuAnimation.NONE ? 1f : Math.min(1f, raw * 2.2f);
		float scale = switch (style) {
			case ZOOM -> 0.88f + 0.12f * eased;
			case BOUNCE -> back(raw);
			default -> 1f;
		};
		float lift = style == Config.MenuAnimation.SLIDE ? (1f - eased) * 28 : 0;

		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(px + pw / 2f, py + ph / 2f + lift);
		pose.scale(scale, scale);
		pose.translate(-(px + pw / 2f), -(py + ph / 2f));
		Draw.alpha = alpha;
		int[] saved = {Theme.CARD, Theme.CARD_HOVER, Theme.FIELD, Theme.FIELD_HOVER, Theme.OFF};
		try {
			Draw.rect(g, 0, 0, width, height, Theme.SCRIM);
			for (int i = 3; i >= 1; i--) Draw.round(g, px - i * 2, py - i * 2 + 2, pw + i * 4, ph + i * 4, R + i * 2, 0x14000000);
			Draw.round(g, px, py, pw, ph, R + 2, Theme.PANEL);
			boolean elysia = Theme.current() == MenuTheme.ELYSIA && Config.get().elysiaVideo;
			boolean akaliVideo = Theme.current() == MenuTheme.FIRESTARTER && Config.get().akaliArt || elysia;
			if (akaliVideo) {
				// The whole menu is the clip (Akali, or Elysia's), kept dark enough to read the text over it.
				akaliVideo = elysia ? dev.zenith.cape.ThemeVideo.elysia(Config.get().elysiaVariant).draw(g, px, py, pw, ph, R + 2, 0xFF8C8C8C)
						: dev.zenith.cape.ThemeVideo.akali().draw(g, px, py, pw, ph, R + 2, 0xFF777777);
				if (akaliVideo) {
					Theme.CARD = Theme.CARD & 0xFFFFFF | 0xA0000000;
					Theme.CARD_HOVER = Theme.CARD_HOVER & 0xFFFFFF | 0xB8000000;
					Theme.FIELD = Theme.FIELD & 0xFFFFFF | 0xB0000000;
					Theme.FIELD_HOVER = Theme.FIELD_HOVER & 0xFFFFFF | 0xC0000000;
					Draw.round(g, px, py, pw, ph, R + 2, 0x66000000);
					for (int i = 0; i < 16; i++) Draw.rect(g, px + 4, py + ph * i / 16, pw - 8, ph / 16 + 1, (i * 3) << 24);
				}
			}
			ThemeFx.videoActive = akaliVideo;
			boolean scenic = !akaliVideo && ThemeFx.hasBackdrop(Theme.current());
			if (!akaliVideo) ThemeFx.backdrop(g, px, py, pw, ph);
			if (scenic) {
				Theme.CARD = Theme.CARD & 0xFFFFFF | 0xA0000000;
				Theme.CARD_HOVER = Theme.CARD_HOVER & 0xFFFFFF | 0xB8000000;
				Theme.FIELD = Theme.FIELD & 0xFFFFFF | 0xB0000000;
				Theme.FIELD_HOVER = Theme.FIELD_HOVER & 0xFFFFFF | 0xC0000000;
			}
			int sideCol = akaliVideo ? 0x99000000 : scenic ? 0x88000000 : Theme.SIDEBAR;
			// One shape with square right corners: a wider rounded box cut at the divider. (A rounded box with a strip laid
			// over its right edge drew that strip twice, a dark band when the sidebar is see-through.)
			g.enableScissor(px, py, px + SIDEBAR, py + ph);
			Draw.round(g, px, py, SIDEBAR + R + 4, ph, R + 2, sideCol);
			g.disableScissor();
			// A faint sheen fading down from the very top (it started 10 pixels down, which left a darker strip above it).
			for (int i = 0; i < 14; i++) {
				int top = i == 0 ? py + 2 : py + i * 4, bottom = py + (i + 1) * 4;
				int inset = i == 0 ? R : 1;
				Draw.rect(g, px + inset, top, SIDEBAR - inset, bottom - top, Math.max(0, 11 - i) << 24 | 0xFFFFFF);
			}
			if (Theme.current() == MenuTheme.FIRESTARTER && Config.get().akaliArt && !akaliVideo) {
				int aw = SIDEBAR - 6, ah = Math.min(ph - 8, Math.round(aw * 1.6f));
				dev.zenith.cape.CapeThumb.backdrop(g, "akali_1", px + 3, py + ph - ah - 3, aw, ah, 0x58);
			}
			Draw.rect(g, px + SIDEBAR, py, 1, ph, Theme.LINE);
			Draw.roundOutline(g, px, py, pw, ph, R + 2, 0x30FFFFFF);
			// A thin accent line along the top, which shows off a rainbow nicely.
			if (Theme.current() != MenuTheme.FIRESTARTER) {
				if (Config.get().accentMode == Config.AccentMode.RAINBOW) rainbowBorder(g);
				else for (int i = 0; i < pw - 16; i += 4) Draw.rect(g, px + 8 + i, py, Math.min(4, pw - 16 - i), 1, Theme.accent(px + 8 + i, py));
			}
			Theme.snow(g, px + SIDEBAR, py, pw - SIDEBAR, ph);
			sidebar(g);
			content(g);
			ThemeFx.foreground(g, px, py, pw, ph, akaliVideo);
			if (!Config.get().themeDecorations) Theme.decorations(g, px, py, pw, ph);
			if (tooltip != null) Draw.tooltip(g, font, tooltip, mouseX, mouseY, width, height);
		} finally {
			Draw.alpha = 1f;
			pose.popMatrix();
			Theme.CARD = saved[0]; Theme.CARD_HOVER = saved[1]; Theme.FIELD = saved[2]; Theme.FIELD_HOVER = saved[3]; Theme.OFF = saved[4];
		}
		DropAlerts.drawOver(g); // the Preview button's flash and pop-up, over the menu
	}

	/** Ease-out with a small overshoot, for the Bounce opening. */
	private static String themeName(MenuTheme t) {
		return switch (t) {
			case DEFAULT -> "Default";
			case CHRISTMAS -> "Christmas";
			case MIDNIGHT -> "Midnight";
			case CUSTOM -> "Custom";
			case HALLOWEEN -> "Halloween";
			case VALENTINES -> "Valentine's";
			case SUMMER -> "Summer";
			case EASTER -> "Easter";
			case NEW_YEAR -> "New Year";
			case GALAXY -> "Galaxy";
			case OCEAN -> "Ocean";
			case SUNSET -> "Sunset";
			case AURORA -> "Aurora";
			case SAKURA -> "Sakura";
			case EMBER -> "Ember";
			case RAINBOW -> "Rainbow";
			case FIRESTARTER -> "Firestarter (Akali)";
			case ELYSIA -> "Elysia";
		};
	}

	private static float back(float t) {
		float c1 = 1.70158f, c3 = c1 + 1, u = t - 1;
		return 0.6f + 0.4f * (1 + c3 * u * u * u + c1 * u * u);
	}

	/** Whether the menu is still opening: clicks wait until it's in place. */
	private boolean animating;

	private void sidebar(GuiGraphicsExtractor g) {
		int x = px + 12, y = py + 14, w = SIDEBAR - 24;
		// Wordmark: a star-like mark and the name.
		MenuLogo.draw(g, Theme.current(), x - 1, y - 1);
		Draw.textScaled(g, font, "Zenith", x + 15, y, 1.45f, Theme.accent(x + 15, y));
		Draw.text(g, font, "v" + Changelog.VERSION, x + 15, y + 15, Theme.FAINT);

		// The page list scrolls between the wordmark and the buttons at the bottom when it doesn't fit.
		navTop = py + 44;
		navBottom = py + ph - FOOTER;
		List<Page> pages = visiblePages();
		int row = 17;
		sideScroll = Math.clamp(sideScroll, 0, Math.max(0, sideHeight - (navBottom - navTop)));
		float shownScroll = anim.to("sidescroll", sideScroll, 22f);
		g.enableScissor(px, navTop, px + SIDEBAR, navBottom);
		y = navTop + 2 - Math.round(shownScroll);
		int start = y;
		y = navItem(g, Page.FAVORITES, x, y, w, row, 0);
		y = navItem(g, Page.WHATSNEW, x, y, w, row, 0);
		y += 4;
		for (Group grp : Group.values()) {
			if (grp == Group.NONE) continue;
			List<Page> inside = pages.stream().filter(p -> p.group == grp).toList();
			if (inside.isEmpty()) continue;
			y = groupHeader(g, grp, inside, x, y, w);
			// The open section slides its pages out; the others fold away.
			float t = anim.to("grp" + grp, open == grp ? 1f : 0f, 16f);
			int full = inside.size() * (row + 2);
			int shown = Math.round(full * t);
			if (shown > 0) {
				g.enableScissor(px, Math.max(y, navTop), px + SIDEBAR, Math.min(y + shown, navBottom));
				int iy = y;
				clipBottom = y + shown;
				for (Page p : inside) iy = navItem(g, p, x, iy, w, row, 8);
				clipBottom = Integer.MAX_VALUE;
				g.disableScissor();
			}
			y += shown + 2;
		}
		sideHeight = y - start + 4;
		g.disableScissor();
		if (sideHeight > navBottom - navTop) {
			// A thin scroll bar, and a fade where the list runs under the buttons.
			int viewH = navBottom - navTop, barH = Math.max(14, viewH * viewH / sideHeight);
			int barY = navTop + Math.round((viewH - barH) * (shownScroll / Math.max(1, sideHeight - viewH)));
			Draw.round(g, px + SIDEBAR - 5, barY, 2, barH, 1, 0x30FFFFFF);
		}
		footer(g, x, w);
	}

	private static final int FOOTER = 38;
	private int navTop, navBottom, sideHeight, clipBottom = Integer.MAX_VALUE;
	private float sideScroll;

	/** Whether a sidebar row at y, h high, can be clicked: inside the list's visible area. */
	private boolean navClickable(int y, int h) {
		return y >= navTop && y + h <= Math.min(navBottom, clipBottom) + 1;
	}

	/** A section's heading: open it to see its pages. A green dot when anything in it is on. */
	private int groupHeader(GuiGraphicsExtractor g, Group grp, List<Page> inside, int x, int y, int w) {
		int h = 18;
		boolean hover = Draw.inside(mouseX, mouseY, x, y, w, h);
		boolean isOpen = open == grp;
		boolean holdsPage = page.group == grp && !searching();
		float hov = anim.to("grph" + grp, hover);
		if (hov > 0.01f) Draw.round(g, x, y, w, h, 5, Anim.withAlpha(0xFFFFFFFF, hov * 0.04f));
		float turn = anim.to("grpc" + grp, isOpen ? 1f : 0f, 16f);
		int iconColor = holdsPage ? Theme.accent(x, y) : Anim.lerpColor(Theme.FAINT, Theme.TEXT, hov);
		SideIcons.draw(g, grp.title, x + 4, y + 4, iconColor);
		Draw.text(g, font, grp.title, x + 18, y + 4, Anim.lerpColor(holdsPage ? Theme.TEXT : Theme.MUTED, Theme.TEXT, hov));
		Draw.text(g, font, turn > 0.5f ? "▾" : "▸", x + w - 11, y + 4, Theme.FAINT);
		boolean live = inside.stream().anyMatch(p -> stateColor(p) == Theme.GOOD);
		boolean fresh = inside.stream().anyMatch(p -> p != page && Changelog.isNew(p.id));
		int rx = x + w - 20;
		if (fresh && !isOpen) {
			Draw.circle(g, rx, y + 8, 2, Theme.accent(rx, y));
			rx -= 7;
		}
		if (live) Draw.circle(g, rx, y + 8, 2, Theme.GOOD);
		if (navClickable(y, h)) hits.add(new Hit(x, y, w, h, false, b -> {
			if (soundsOn) MenuSounds.category();
			open = isOpen ? Group.NONE : grp;
		}));
		return y + h + 1;
	}

	/** One page in the sidebar, {@code indent} pixels in. */
	private int navItem(GuiGraphicsExtractor g, Page p, int x, int y, int w, int h, int indent) {
		x += indent;
		w -= indent;
		boolean hover = Draw.inside(mouseX, mouseY, x, y, w, h) && navClickable(y, h) && mouseY >= navTop && mouseY < navBottom;
		float sel = anim.to("nav" + p, p == page && !searching());
		float hov = anim.to("navh" + p, hover);
		int bg = Anim.lerpColor(Anim.withAlpha(0xFFFFFFFF, hov * 0.05f), Theme.accentSoft(x, y, 0.2f), sel);
		Draw.round(g, x, y, w, h, 7, bg);
		boolean dot = p != Page.FAVORITES && p != Page.WHATSNEW;
		if (dot) Draw.circle(g, x + 9, y + h / 2, 2, stateColor(p));
		int tx = x + (dot ? 16 : 8);
		boolean fresh = p != page && Changelog.isNew(p.id);
		String title = Draw.fit(font, (p == Page.FAVORITES ? "★ " : "") + p.title, x + w - tx - (fresh ? 26 : 0) - 14);
		Draw.text(g, font, title, tx, y + (h - 8) / 2, Anim.lerpColor(Theme.MUTED, Theme.TEXT, Math.max(sel, hov)));
		if (fresh) newPill(g, tx + font.width(title) + 4, y + (h - 10) / 2);
		Page target = p;
		boolean clickable = navClickable(y, h);
		if (clickable) hits.add(new Hit(x, y, w, h, false, b -> {
			if (page != target || searching()) {
				search = "";
				show(target);
			}
		}));
		return y + h + 2;
	}

	/** The two buttons at the bottom of the sidebar: Edit HUD, and updates (glowing when there's one to install). */
	private void footer(GuiGraphicsExtractor g, int x, int w) {
		int h = 18, y = py + ph - h - 10, half = (w - 4) / 2;
		Draw.rect(g, px + 10, y - 6, SIDEBAR - 20, 1, Theme.LINE);
		footerButton(g, "hudbtn", "✎ Edit HUD", "Drag, resize and reset the HUD: the status labels, array list, info and the rest. /z hud works too.",
				x, y, half, h, false, () -> minecraft.setScreen(new HudEditorScreen(this)));
		var u = dev.zenith.update.Updater.state();
		boolean available = dev.zenith.update.Updater.available();
		String label = switch (u) {
			case CHECKING -> "Checking…";
			case DOWNLOADING -> "Downloading…";
			case READY -> "↻ Restart game";
			case AVAILABLE -> "⬇ Update";
			case FAILED -> "Retry";
			default -> "⟳ Updates";
		};
		String tip = switch (u) {
			case CHECKING -> "Checking GitHub for a newer version…";
			case UP_TO_DATE -> "You're on the newest version, v" + Changelog.VERSION + ". Click to check again.";
			case AVAILABLE -> "v" + dev.zenith.update.Updater.latest() + " is out. Click to download it; it installs when you close Minecraft.";
			case DOWNLOADING -> "Downloading v" + dev.zenith.update.Updater.latest() + "…";
			case READY -> "v" + dev.zenith.update.Updater.latest() + " is downloaded. Click to close Minecraft safely, install it and open the game again.";
			case FAILED -> "The update failed (" + dev.zenith.update.Updater.error() + "). Click to try again.";
			case UNAVAILABLE -> "Couldn't reach GitHub (" + dev.zenith.update.Updater.error() + "). Click to try again.";
		};
		boolean canUpdate = available || u == dev.zenith.update.Updater.State.FAILED;
		boolean ready = u == dev.zenith.update.Updater.State.READY;
		footerButton(g, "updbtn", label, tip, x + half + 4, y, w - half - 4, h, available || ready,
				ready ? dev.zenith.update.Updater::restart : canUpdate ? dev.zenith.update.Updater::update : dev.zenith.update.Updater::check);
	}

	private void footerButton(GuiGraphicsExtractor g, String id, String label, String tip, int x, int y, int w, int h, boolean glow, Runnable press) {
		boolean hover = Draw.inside(mouseX, mouseY, x, y, w, h);
		float hov = anim.to(id, hover);
		int base = glow ? Theme.accent(x, y) : Theme.FIELD;
		Draw.round(g, x, y, w, h, 5, Anim.lerpColor(base, glow ? Anim.lerpColor(base, 0xFFFFFFFF, 0.25f) : Theme.FIELD_HOVER, hov));
		if (glow) {
			float pulse = 0.35f + 0.35f * (float) Math.sin(Util.getMillis() / 260.0);
			Draw.roundOutline(g, x - 1, y - 1, w + 2, h + 2, 6, Anim.withAlpha(Theme.accent(x, y), pulse));
		}
		Draw.textCentered(g, font, Draw.fit(font, label, w - 6), x + w / 2, y + 5, glow || hover ? 0xFFFFFFFF : Theme.MUTED);
		if (hover) tooltip = tip;
		hits.add(new Hit(x, y, w, h, false, b -> press.run()));
	}

	/** With the rainbow accent: the rainbow runs all the way round the menu's edge, round the corners too. */
	private void rainbowBorder(GuiGraphicsExtractor g) {
		int r = R + 2;
		for (int i = r; i < pw - r; i += 3) {
			int w = Math.min(3, pw - r - i);
			Draw.rect(g, px + i, py, w, 1, Theme.accent(px + i, py));
			Draw.rect(g, px + i, py + ph - 1, w, 1, Theme.accent(px + i, py + ph));
		}
		for (int j = r; j < ph - r; j += 3) {
			int h = Math.min(3, ph - r - j);
			Draw.rect(g, px, py + j, 1, h, Theme.accent(px, py + j));
			Draw.rect(g, px + pw - 1, py + j, 1, h, Theme.accent(px + pw, py + j));
		}
		// The four corners, a pixel at a time along the curve.
		for (int k = 0; k <= 16; k++) {
			double a = Math.PI / 2 * k / 16;
			int dx = (int) Math.round(r - r * Math.cos(a)), dy = (int) Math.round(r - r * Math.sin(a));
			Draw.rect(g, px + dx, py + dy, 1, 1, Theme.accent(px + dx, py + dy));
			Draw.rect(g, px + pw - 1 - dx, py + dy, 1, 1, Theme.accent(px + pw - dx, py + dy));
			Draw.rect(g, px + dx, py + ph - 1 - dy, 1, 1, Theme.accent(px + dx, py + ph - dy));
			Draw.rect(g, px + pw - 1 - dx, py + ph - 1 - dy, 1, 1, Theme.accent(px + pw - dx, py + ph - dy));
		}
	}

	private void toggleFavorite(String toggleId) {
		var favs = Config.get().favoriteToggles;
		if (!favs.remove(toggleId)) favs.add(toggleId);
		Config.save();
	}

	/** A small NEW badge. */
	private void newPill(GuiGraphicsExtractor g, int x, int y) {
		Draw.round(g, x, y, 21, 10, 3, Theme.accent(x, y));
		Draw.textScaled(g, font, "NEW", x + 3.5f, y + 2.2f, 0.75f, 0xFFFFFFFF);
	}

	/** The dot by each page: green when that feature is doing something right now. */
	private int stateColor(Page p) {
		Config c = Config.get();
		boolean live = switch (p) {
			case FREECAM -> Freecam.active();
			case ESP -> c.espEnabled && (c.espAll || !c.espTargets.isEmpty());
			case CLICKER -> c.clickerEnabled && (c.leftMode != ClickMode.OFF || c.rightMode != ClickMode.OFF);
			case DROPS -> Features.in(Category.GENERAL).stream().anyMatch(Feature::enabled);
			case DUNGEONS -> Features.in(Category.DUNGEONS).stream().anyMatch(Feature::enabled);
			case CHAT -> c.chatCommandsEnabled;
			case AUTOGG -> c.autoGgEnabled;
			case AUTOW -> c.autoWEnabled;
			case CHATTOOLS -> c.emojiEnabled || c.customNamesEnabled;
			case UTILITIES -> c.offhandBlock || c.hotbarScrollLock;
			case VGENERAL -> c.hideArmor != Config.ArmorHide.OFF || c.antiDebuff && Staff.is() || c.discordPresence;
			case AFK -> dev.zenith.feature.Afk.active();
			case STORAGE -> c.storagePreview || c.invPreview;
			case ITEMS -> c.rarityMarks || c.damageNumbers;
			case ADVENT -> c.adventTracker && c.adventHud && !dev.zenith.feature.Advent.shown().isEmpty();
			case STAFF -> StaffTools.vanished() || StaffTools.nicked();
			case STAFFTOOLS -> false;
			case SOCIAL -> c.autoBoopBack || c.highFive || c.meowMode;
			case SOUNDS -> c.dopamine || c.meowmere || c.meowMode || c.witherSound != 0;
			case COMMANDS -> !c.commandBinds.isEmpty() || !c.aliases.isEmpty();
			case PETS -> c.petEnabled || !c.headPet.isEmpty();
			case JOKES -> c.pirateToken || c.jumpscares || c.playerSize != Config.PlayerSize.OFF;
			case COLLECTIBLES -> !c.unlocks.isEmpty();
			case ARRAYLIST -> c.arrayList;
			case ARCADE -> false;
			case MEDIA -> c.mediaPlayer;
			case CAPES, SPECIALCAPES -> dev.zenith.cape.Capes.mine() != null;
			case NAMETAGS -> c.ownNameTag || c.badges;
			case FAVORITES, APPEARANCE, MENUTHEME, WHATSNEW, UPDATES -> false;
		};
		return live ? Theme.GOOD : Theme.FAINT;
	}

	private void content(GuiGraphicsExtractor g) {
		int x = px + SIDEBAR + 16, w = pw - SIDEBAR - 32;
		int boxW = Math.min(150, w / 3), boxX = x + w - boxW;
		searchBox(g, boxX, py + 13, boxW);

		String title = searching() ? "Search" : page.title;
		String description = searching() ? "Settings from every page that match \"" + search.trim() + "\"." : page.description;
		Draw.textScaled(g, font, title, x, py + 14, 1.5f, Theme.TEXT);
		int titleEnd = x + Math.round(font.width(title) * 1.5f);
		if (pageFresh && !searching()) newPill(g, titleEnd + 7, py + 16);
		List<String> desc = Draw.wrap(font, description, w);
		int dy = py + 32;
		for (String line : desc) {
			Draw.text(g, font, line, x, dy, Theme.MUTED);
			dy += 10;
		}
		Draw.rect(g, x, dy + 4, w, 1, Theme.LINE);

		viewTop = dy + 10;
		viewBottom = py + ph - 8;
		int viewH = viewBottom - viewTop;
		// contentHeight is 0 until the first frame has been laid out; clamping then would throw the remembered position away.
		if (contentHeight > 0) scroll = Math.clamp(scroll, 0, Math.max(0, contentHeight - viewH));
		scrollShown = anim.to("scroll", scroll, 22f);

		g.enableScissor(px + SIDEBAR + 1, viewTop, px + pw - 1, viewBottom);
		int y = viewTop + 2 - Math.round(scrollShown);
		int start = y;
		if (searching()) y = searchResults(g, x, y, w);
		else if (page == Page.FAVORITES) y = favoritesPage(g, x, y, w);
		else y = render(page, g, x, y, w);
		g.disableScissor();
		contentHeight = y - start + 6;

		if (contentHeight > viewH) {
			int barH = Math.max(18, viewH * viewH / contentHeight);
			int barY = viewTop + Math.round((viewH - barH) * (scrollShown / (contentHeight - viewH)));
			barY0 = barY;
			barH0 = barH;
			boolean hot = barDrag || (Draw.inside(mouseX, mouseY, px + pw - 11, viewTop, 10, viewH));
			int bw = hot ? 5 : 3;
			Draw.round(g, px + pw - 4 - bw, barY, bw, barH, 2, barDrag ? 0xA0FFFFFF : hot ? 0x70FFFFFF : 0x40FFFFFF);
		} else {
			barH0 = 0;
		}
	}

	private int render(Page p, GuiGraphicsExtractor g, int x, int y, int w) {
		sectionFolded = false;
		sectionKey = null;
		renderingPage = p;
		searchGroup = null;
		searchPageWide = false;
		pageCalls = 0;
		return switch (p) {
			case FREECAM -> freecamPage(g, x, y, w);
			case ESP -> espPage(g, x, y, w);
			case CLICKER -> clickerPage(g, x, y, w);
			case DROPS -> {
				int yy = featurePage(g, x, y, w, Category.GENERAL);
				Config c = Config.get();
				yy = section(g, x, yy, "Drop scenes");
				yy = toggleRow(g, x, yy, w, "dropscenes", "Drop scenes", "Necron's Handle, Phoenix, Golden Egg and Void Core drops play a full-screen scene: the world dims, light gathers behind the item and it lands on the beat. The HUD hides while it plays.", c.dropScenes, v -> c.dropScenes = v);
				if (c.dropScenes) yy = toggleRow(g, x, yy, w, "dropscenesnd", "Scene sounds", "Each scene's own sounds, timed to the animation.", c.dropSceneSounds, v -> c.dropSceneSounds = v);
				if (c.dropScenes) {
					yy = toggleRow(g, x, yy, w, "scnecron", "Necron's Handle scene", "Play the scene for Necron's Handle drops.", c.sceneNecron, v -> c.sceneNecron = v);
					yy = toggleRow(g, x, yy, w, "scphoenix", "Phoenix scene", "Play the scene for Phoenix pet drops.", c.scenePhoenix, v -> c.scenePhoenix = v);
					yy = toggleRow(g, x, yy, w, "scegg", "Golden Egg scene", "Play the scene for Golden Egg drops.", c.sceneEgg, v -> c.sceneEgg = v);
					yy = toggleRow(g, x, yy, w, "scvoid", "Void Core scene", "Play the scene for Void Core drops.", c.sceneVoid, v -> c.sceneVoid = v);
					yy = toggleRow(g, x, yy, w, "scheart", "Warden Heart scene", "Play the scene for Warden Heart drops.", c.sceneHeart, v -> c.sceneHeart = v);
					yy = toggleRow(g, x, yy, w, "scjudge", "Judgement Core scene", "Play the scene for Judgement Core drops.", c.sceneJudgement, v -> c.sceneJudgement = v);
				}
				yy = buttonRow(g, x, yy, w, "dropscenepv", "Preview scenes", "Closes the menu and plays a scene over the game. Right-click for the next one, left-click to replay, Esc to come back.", "Preview",
						() -> minecraft.setScreen(new DropPreviewScreen(this, DropPreviewScreen.Kind.SCENE)));
				yield yy;
			}
			case DUNGEONS -> featurePage(g, x, y, w, Category.DUNGEONS);
			case CHAT -> chatPage(g, x, y, w);
			case AUTOGG -> autoGgPage(g, x, y, w);
			case AUTOW -> autoWPage(g, x, y, w);
			case CHATTOOLS -> chatToolsPage(g, x, y, w);
			case SOCIAL -> socialPage(g, x, y, w);
			case ARCADE -> arcadePage(g, x, y, w);
			case MEDIA -> mediaPage(g, x, y, w);
			case MENUTHEME -> menuThemePage(g, x, y, w);
			case CAPES -> capesPage(g, x, y, w, false);
			case SPECIALCAPES -> capesPage(g, x, y, w, true);
			case COLLECTIBLES -> collectiblesPage(g, x, y, w);
			case COMMANDS -> commandsPage(g, x, y, w);
			case PETS -> petsPage(g, x, y, w);
			case JOKES -> jokesPage(g, x, y, w);
			case ARRAYLIST -> arrayListPage(g, x, y, w);
			case UTILITIES -> utilitiesPage(g, x, y, w);
			case VGENERAL -> visualGeneralPage(g, x, y, w);
			case AFK -> afkPage(g, x, y, w);
			case ADVENT -> adventPage(g, x, y, w);
			case STORAGE -> storagePage(g, x, y, w);
			case ITEMS -> itemsPage(g, x, y, w);
			case STAFF -> staffPage(g, x, y, w);
			case STAFFTOOLS -> staffToolsPage(g, x, y, w);
			case APPEARANCE -> appearancePage(g, x, y, w);
			case SOUNDS -> soundsPage(g, x, y, w);
			case NAMETAGS -> nameTagsPage(g, x, y, w);
			case UPDATES -> updatesPage(g, x, y, w);
			case WHATSNEW -> whatsNewPage(g, x, y, w);
			case FAVORITES -> favoritesPage(g, x, y, w);
		};
	}

	private void searchBox(GuiGraphicsExtractor g, int x, int y, int w) {
		int h = 16;
		boolean over = Draw.inside(mouseX, mouseY, x, y, w, h);
		float focus = anim.to("searchfocus", searchFocused);
		Draw.round(g, x, y, w, h, 8, Anim.lerpColor(over ? Theme.FIELD_HOVER : Theme.FIELD, Theme.FIELD_HOVER, focus));
		if (focus > 0.01f) Draw.roundOutline(g, x, y, w, h, 8, Anim.withAlpha(Theme.accent(x, y), focus));
		Draw.text(g, font, "⌕", x + 7, y + 4, Theme.FAINT);
		if (search.isEmpty() && !searchFocused) {
			Draw.text(g, font, "Search settings…", x + 17, y + 4, Theme.FAINT);
		} else {
			String shown = search;
			while (font.width(shown) > w - 34 && !shown.isEmpty()) shown = shown.substring(1);
			Draw.text(g, font, shown, x + 17, y + 4, Theme.TEXT);
			if (searchFocused && Util.getMillis() / 500 % 2 == 0) Draw.rect(g, x + 18 + font.width(shown), y + 3, 1, 10, Theme.TEXT);
		}
		if (!search.isEmpty()) {
			boolean overX = Draw.inside(mouseX, mouseY, x + w - 14, y, 14, h);
			Draw.text(g, font, "×", x + w - 11, y + 4, overX ? Theme.TEXT : Theme.FAINT);
			hits.add(new Hit(x + w - 14, y, 14, h, false, b -> {
				search = "";
				scroll = 0;
			}));
		}
		hits.add(new Hit(x, y, w, h, false, b -> {
			searchFocused = true;
			editing = null;
		}));
	}

	/** Every setting on every page whose name or description holds the search, under its page's name. */
	private int searchResults(GuiGraphicsExtractor g, int x, int y, int w) {
		matches = 0;
		// Pages whose own name answers the search come first (searching "autoclicker" leads with the Auto Clicker page).
		List<Page> order = new ArrayList<>(visiblePages());
		order.sort(java.util.Comparator.comparingInt(p -> matches(p.title) ? 0 : 1));
		for (Page p : order) {
			if (p == Page.FAVORITES || p == Page.WHATSNEW) continue;
			pendingHeader = p.title;
			sectionMatch = false;
			y = render(p, g, x, y, w);
		}
		pendingHeader = null;
		if (matches == 0) {
			Draw.textCentered(g, font, "Nothing matches \"" + search.trim() + "\"", x + w / 2, y + 16, Theme.MUTED);
			y += 40;
		}
		return y;
	}

	private int favoritesPage(GuiGraphicsExtractor g, int x, int y, int w) {
		if (Config.get().favoriteToggles.isEmpty()) {
			Draw.round(g, x, y, w, 48, R, Theme.CARD);
			Draw.textCentered(g, font, "No favorites yet", x + w / 2, y + 12, Theme.MUTED);
			Draw.textCentered(g, font, Draw.fit(font, "Click the ☆ beside any feature's switch to star it", w - 20), x + w / 2, y + 27, Theme.FAINT);
			return y + 48 + GAP;
		}
		// Each page drawn with only its starred toggles showing (and an unfolded one's settings), under the page's name.
		boolean fresh = pageFresh;
		pageFresh = false;
		favMode = true;
		try {
			for (Page p : visiblePages()) {
				if (p == Page.FAVORITES || p == Page.WHATSNEW) continue;
				pendingHeader = p.title;
				favGroup = null;
				y = render(p, g, x, y, w);
			}
		} finally {
			favMode = false;
			favGroup = null;
			pendingHeader = null;
			pageFresh = fresh;
		}
		return y;
	}

	/** While searching: whether a row is hidden, because neither its name nor its description holds the search. */
	private boolean hidden(String label, String description) {
		if (favMode) return favGroup == null;
		if (!searching()) {
			if (sectionKey != null) {
				sectionRows.merge(sectionKey, 1, Integer::sum);
				if (description != null && !description.isBlank()) sectionDescs.putIfAbsent(sectionKey, label + ": " + description);
			}
			return sectionFolded;
		}
		pageCalls++;
		// Inside an opened result, or a section whose name matched: everything shows.
		if (searchGroup != null || sectionMatch) return false;
		return !(matches(label) || description != null && matchesLoose(description));
	}

	/** The search result whose settings are opened below it (its ▸), while searching. */
	private String searchGroup;
	/** Whether that result is its page's main switch, so its settings run to the end of the page. */
	private boolean searchPageWide;
	/** Rows looked at so far on the page being drawn: 0 means the next is the page's first, its main switch. */
	private int pageCalls;

	/** Lowercase letters and digits only, so "autoclicker", "auto clicker" and "Auto-Clicker" are all the same. */
	private static String squash(String s) {
		StringBuilder b = new StringBuilder(s.length());
		for (char ch : s.toLowerCase(java.util.Locale.ROOT).toCharArray()) if (Character.isLetterOrDigit(ch)) b.append(ch);
		return b.toString();
	}

	/** Whether a name answers the search: spaces and punctuation don't matter, and one slip of a letter is forgiven in longer searches. */
	private boolean matches(String label) {
		String q = squash(search), l = squash(label);
		if (q.isEmpty()) return false;
		if (l.contains(q)) return true;
		if (q.length() < 5) return false;
		for (int len = q.length() - 1; len <= q.length() + 1; len++)
			for (int i = 0; i + len <= l.length(); i++) if (within1(l.substring(i, i + len), q)) return true;
		return false;
	}

	/** Descriptions: the search's words, ignoring spaces, but without typo forgiveness (too many false hits). */
	private boolean matchesLoose(String text) {
		String q = squash(search);
		return !q.isEmpty() && squash(text).contains(q);
	}

	/** Whether two words are at most one letter apart (one added, removed or changed). */
	private static boolean within1(String a, String b) {
		if (Math.abs(a.length() - b.length()) > 1) return false;
		int i = 0, j = 0, edits = 0;
		while (i < a.length() && j < b.length()) {
			if (a.charAt(i) == b.charAt(j)) {
				i++;
				j++;
				continue;
			}
			if (++edits > 1) return false;
			if (a.length() > b.length()) i++;
			else if (a.length() < b.length()) j++;
			else {
				i++;
				j++;
			}
		}
		return edits + (a.length() - i) + (b.length() - j) <= 1;
	}

	/**
	 * While searching: a feature switch that matched gets a ▸ to open its settings below it. Returns whether it's a
	 * direct match (so it gets the ▸); opens the group when it's unfolded.
	 */
	private boolean searchResult(String id, String label, String description) {
		if (favMode || search.isBlank() || searchGroup != null || sectionMatch) return false;
		boolean first = pageCalls == 0;
		if (!(matches(label) || description != null && matchesLoose(description))) return false;
		if (unfolded.contains(id)) {
			searchGroup = id;
			searchPageWide = first;
			sectionMatch = true;
		}
		return true;
	}

	/** While searching: whether the section being drawn matched (by its name or an earlier row), so its rows all show. */
	private boolean sectionMatch;

	/** While searching: draws the page's name before its first match. Returns where the row starts. */
	private int heading(GuiGraphicsExtractor g, int x, int y) {
		if (!searching()) return y;
		matches++;
		if (pendingHeader == null) return y;
		Draw.text(g, font, pendingHeader.toUpperCase(), x + 2, y + 4, Theme.accent(x, y));
		pendingHeader = null;
		return y + 16;
	}

	// ------------------------------------------------------------------ pages

	private int freecamPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = toggleRow(g, x, y, w, "fc", "Freecam", "On or off right now. The toggle key below does the same in game.", Freecam.active(), on -> {
			if (on) Freecam.enable();
			else Freecam.disable();
		});
		y = keyRow(g, x, y, w, "fckey", "Toggle key", "Press it in game to start or stop flying.", Zenith.FREECAM_KEY, false);
		y = sliderRow(g, x, y, w, "fcspeed", "Flight speed", "How fast the camera flies. WASD to move, Space to go up, Shift to go down.",
				c.freecamSpeed, Config.MIN_SPEED, Config.MAX_SPEED, " b/s", v -> c.freecamSpeed = v);
		y = sliderRow(g, x, y, w, "fcboost", "Sprint boost", "Hold your sprint key to fly this many times faster.",
				c.freecamBoost, Config.MIN_BOOST, Config.MAX_BOOST, "×", v -> c.freecamBoost = v);
		y = toggleRow(g, x, y, w, "fcsmooth", "Smooth movement", "Ease in and out of moving instead of starting and stopping dead.", c.freecamSmooth, v -> c.freecamSmooth = v);
		y = toggleRow(g, x, y, w, "fchand", "Show main hand", "Shows your hand and held item while flying, like first person. When off, you see your body instead.",
				c.freecamShowHand, v -> c.freecamShowHand = v);
		return y;
	}

	private int espPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = toggleRow(g, x, y, w, "esp", "Player ESP", "Outline the players below through walls, in the color you pick.", c.espEnabled, v -> c.espEnabled = v);
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "espall", "Highlight everyone", "Every real player glows, listed or not. Same as /esp all.", c.espAll, PlayerEsp::setAll);
		y = colorRow(g, x, y, w, "espcolor", "Outline color", "The glow your highlighted players get.", Theme.SWATCHES, c.espColor, v -> c.espColor = v);
		y = section(g, x, y, "Players");
		if ((!searching() || sectionMatch) && !folded()) {
			y = addRow(g, x, y, w);
			y = playerList(g, x, y, w);
		}
		return y;
	}

	private int clickerPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = toggleRow(g, x, y, w, "ac", "Auto clicker", "Master switch for both mouse buttons.", c.clickerEnabled, v -> c.clickerEnabled = v);
		y = side(g, x, y, w, "Left click", "acl", c.leftMode, m -> c.leftMode = m, c.leftCps, v -> c.leftCps = v, Zenith.LEFT_KEY);
		y = side(g, x, y, w, "Right click", "acr", c.rightMode, m -> c.rightMode = m, c.rightCps, v -> c.rightCps = v, Zenith.RIGHT_KEY);
		y = section(g, x, y, "Extra keys");
		nextNew = pageFresh;
		y = keyRow(g, x, y, w, "extraattack", "Attack / destroy key", "A second key that attacks and breaks blocks, alongside your mouse button. It works just like the mouse: holding it breaks at the normal pace, not as fast as the key repeats.",
				Zenith.ATTACK_KEY, false);
		y = keyRow(g, x, y, w, "extrause", "Use / place key", "A second key that uses items and places blocks, alongside your mouse button, at the game's normal pace when held.",
				Zenith.USE_KEY, false);
		y = section(g, x, y, "Other");
		y = toggleRow(g, x, y, w, "acmenu", "Click in menus", "Keep clicking with a chest or inventory open. Each click goes to the slot under your mouse.", c.clickInMenus, v -> c.clickInMenus = v);
		return y;
	}

	private int side(GuiGraphicsExtractor g, int x, int y, int w, String name, String id, ClickMode mode, Consumer<ClickMode> setMode,
			int cps, IntConsumer setCps, KeyMapping key) {
		y = section(g, x, y, name);
		String how = switch (mode) {
			case OFF -> "Not clicking.";
			case HOLD -> "Clicks while you hold the button down.";
			case TOGGLE -> "Press the toggle key to start clicking, and again to stop.";
		};
		String[] labels = {"Off", "Hold", "Toggle"};
		y = segmentRow(g, x, y, w, id + "mode", "Mode", how, labels, mode.ordinal(), i -> setMode.accept(ClickMode.values()[i]));
		y = sliderRow(g, x, y, w, id + "cps", "Clicks per second", "Up to " + Config.MAX_CPS + ", spread evenly over each second.", cps, 1, Config.MAX_CPS, " CPS", setCps);
		nextNew = pageFresh;
		y = keyRow(g, x, y, w, id + "key", "Toggle key", (mode == ClickMode.TOGGLE ? "Starts and stops this button's clicking." : "Only used in Toggle mode.")
				+ " A key, or any mouse button: left, right, middle or a side button. Esc clears it.", key, mode != ClickMode.TOGGLE);
		return y;
	}

	/** A ported feature's page: each feature's switch, then its settings. */
	private int featurePage(GuiGraphicsExtractor g, int x, int y, int w, Category category) {
		for (Feature f : Features.in(category)) {
			sectionDescs.put((renderingPage == null ? "" : renderingPage.id) + "/" + f.name, f.description);
			y = section(g, x, y, f.name);
			nextNew = pageFresh;
			y = toggleRow(g, x, y, w, f.id, f.name, f.description, f.enabled(), f::setEnabled);
			for (Setting<?> s : f.settings()) if (!s.staff() || Staff.is()) y = settingRow(g, x, y, w, f.id + "." + s.key, s, !f.enabled());
		}
		return y;
	}

	private int settingRow(GuiGraphicsExtractor g, int x, int y, int w, String id, Setting<?> s, boolean dim) {
		if (s instanceof BoolSetting b) return toggleRow(g, x, y, w, id, s.name, s.description, b.on(), b::set);
		if (s instanceof IntSetting i) return sliderRow(g, x, y, w, id, s.name, s.description, i.get(), i.min, i.max, i.unit, i::set);
		if (s instanceof ChoiceSetting<?> c) return choiceRow(g, x, y, w, id, s.name, s.description, c.display(), c::cycle);
		if (s instanceof ColorSetting c) return colorRow(g, x, y, w, id, s.name, s.description, ColorSetting.PALETTE, c.argb(), c::set);
		if (s instanceof TextSetting t) return textRow(g, x, y, w, id, t);
		if (s instanceof ActionSetting a) return buttonRow(g, x, y, w, id, s.name, s.description, a.label(), a::press);
		return y;
	}

	private int chatPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "cc", "Chat commands", "Answer !commands typed in chat. Only one answer goes out every couple of seconds, so nobody can spam you into a kick.",
				c.chatCommandsEnabled, v -> c.chatCommandsEnabled = v);
		y = section(g, x, y, "Answer in");
		y = toggleRow(g, x, y, w, "ccparty", "Party chat", "Commands typed in party chat, answered with /pc.", c.replyParty, v -> c.replyParty = v);
		y = toggleRow(g, x, y, w, "ccguild", "Guild chat", "Commands typed in guild chat, answered with /guildchat.", c.replyGuild, v -> c.replyGuild = v);
		nextNew = pageFresh;
		y = segmentRow(g, x, y, w, "ccguilddelay", "Guild reply delay", "How long to wait before answering in guild chat. Its spam filter blocks messages sent too quickly.",
				new String[]{"1s", "1.5s", "2s", "2.5s", "3s"}, c.guildReplyDelay - 2, i -> c.guildReplyDelay = i + 2);
		y = toggleRow(g, x, y, w, "ccmsg", "Private messages", "Commands sent to you in a /msg, answered with a /msg back.", c.replyPrivate, v -> c.replyPrivate = v);
		y = toggleRow(g, x, y, w, "ccall", "Public chat", "Commands anyone types in public chat, answered in public chat.", c.replyPublic, v -> c.replyPublic = v);
		y = toggleRow(g, x, y, w, "ccaskpub", "Ask before answering in public", "When someone types a command in public chat, chat shows [Send] and [Skip] instead of answering on its own.", c.askBeforePublicReply, v -> c.askBeforePublicReply = v);
		y = toggleRow(g, x, y, w, "ccwarnpub", "Warn before sending a command", "Asks first when a command you type (like !dig) is about to go to public chat.", c.warnPublicCommands, v -> c.warnPublicCommands = v);
		y = section(g, x, y, "Commands");
		for (ChatCommands.Command cmd : ChatCommands.COMMANDS) y = commandRow(g, x, y, w, cmd);
		y = section(g, x, y, "Your own commands");
		y = noteRow(g, x, y, w, "{sender} is whoever typed it, {me} is you and {arg} is anything typed after the command. They answer in the same chats as above.");
		if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.customCommands.size(); i++) y = customCommandRow(g, x, y, w, i, c.customCommands.get(i));
		y = buttonRow(g, x, y, w, "ccownadd", "Add a command", "Use a name the built-in commands don't.",
				"Add", () -> c.customCommands.add(new Config.CustomCommand()));
		y = section(g, x, y, "Waypoints");
		y = sliderRow(g, x, y, w, "wpsecs", "Waypoint time", "How long a waypoint from !coords stays up. /z waypoints clear removes them all.",
				c.waypointSeconds, 10, 600, "s", v -> c.waypointSeconds = v);
		return y;
	}

	/** A compact row for one chat command: its usage, hovered for what it does, and its switch. */
	private int commandRow(GuiGraphicsExtractor g, int x, int y, int w, ChatCommands.Command cmd) {
		if (hidden("!" + cmd.name(), cmd.description())) return y;
		y = heading(g, x, y);
		Config c = Config.get();
		int h = 26;
		String id = "cmd" + cmd.name();
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, h);
		float hov = anim.to(id + "hover", hover);
		Draw.round(g, x, y, w, h, R, Anim.lerpColor(Theme.CARD, Theme.CARD_HOVER, hov));
		boolean on = c.commandOn(cmd.name());
		Draw.text(g, font, "!" + cmd.name(), x + 12, y + 9, on ? Theme.accent(x, y) : Theme.FAINT);
		String usage = cmd.usage().substring(cmd.usage().indexOf(' ') < 0 ? cmd.usage().length() : cmd.usage().indexOf(' '));
		Draw.text(g, font, usage, x + 14 + font.width("!" + cmd.name()), y + 9, Theme.MUTED);
		int nameW = font.width(cmd.usage()) + 4;
		if (inView(mouseY) && Draw.inside(mouseX, mouseY, x + 8, y + 4, nameW + 8, h - 8)) tooltip = cmd.description().isEmpty() ? "???" : cmd.description();
		else if (hover) Draw.textRight(g, font, "hover the name for info", x + w - 44, y + 9, Theme.FAINT);
		Draw.toggle(g, x + w - 32, y + 8, anim.to(id + "on", on), hov);
		hits.add(new Hit(x, y, w, h, true, b -> c.chatCommands.put(cmd.name(), !on)));
		return y + h + 4;
	}

	private int nameTagsPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Your name tag");
		y = toggleRow(g, x, y, w, "ownnametag", "Own name tag in third person", "Shows your name tag over your own head in F5, exactly as other players see it: rank, colors, a rainbow or gold name and your badge.", c.ownNameTag, v -> c.ownNameTag = v);
		y = section(g, x, y, "Badges");
		y = toggleRow(g, x, y, w, "badges", "Zenith badges", "A badge before the names of everyone playing with Zenith, in the tab list and over their heads. Pick yours below; other Zenith users see it.", c.badges, v -> c.badges = v);
		if (!searching() && !folded()) y = badgePicker(g, x, y, w);
		if (!searching() && !folded() && minecraft != null && minecraft.getUser() != null) {
			Component preview = Component.empty().append(dev.zenith.feature.Badges.mark(dev.zenith.feature.Badges.mine())).append(" ")
					.append(dev.zenith.feature.CustomNames.apply(Component.literal(minecraft.getUser().getName()), true));
			int pw2 = font.width(preview) + 16;
			Draw.round(g, x + 9, y, pw2, 16, 4, 0x66000000);
			g.text(font, preview, x + 17, y + 4, 0xFFFFFFFF, true);
			Draw.text(g, font, "How your name looks to other Zenith users", x + 9 + pw2 + 8, y + 4, Theme.FAINT);
			y += 24;
		}
		return y;
	}

	/** Every badge as a tile, big, with its name: click one to wear it. Pirate stays locked until you find a pirate token. */
	private int badgePicker(GuiGraphicsExtractor g, int x, int y, int w) {
		if (folded()) return y;
		int tile = 54, gap = 6, perRow = Math.max(1, (w - 18 + gap) / (tile + gap));
		var all = dev.zenith.feature.Badges.ALL;
		String mine = dev.zenith.feature.Badges.mine();
		String tip = null;
		for (int i = 0; i < all.size(); i++) {
			var b = all.get(i);
			int tx = x + 9 + (i % perRow) * (tile + gap), ty = y + (i / perRow) * (tile + gap);
			boolean on = b.id().equals(mine), ok = dev.zenith.feature.Badges.allowed(b.id());
			boolean over = Draw.inside(mouseX, mouseY, tx, ty, tile, tile);
			float h = anim.to("badge" + b.id(), over || on);
			Draw.round(g, tx, ty, tile, tile, 6, on ? 0x40000000 | Theme.accent(tx, ty) & 0xFFFFFF : Anim.lerpColor(Theme.CARD, Theme.CARD_HOVER, h));
			if (on) Draw.roundOutline(g, tx, ty, tile, tile, 6, Theme.accent(tx, ty));
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(tx + tile / 2f - 8, ty + 7);
			pose.scale(2f, 2f);
			g.text(font, dev.zenith.feature.Badges.mark(b.id()), 0, 0, ok ? 0xFFFFFFFF : 0x66FFFFFF, false);
			pose.popMatrix();
			String label = ok ? b.name() : "🔒";
			Draw.text(g, font, label, tx + (tile - font.width(label)) / 2, ty + tile - 12, on ? Theme.TEXT : ok ? Theme.MUTED : Theme.FAINT);
			if (over && !ok) tip = "Find a pirate token to unlock the Pirate badge.";
			else if (over) tip = b.name() + (on ? " (wearing)" : " · click to wear");
			if (ok) hits.add(new Hit(tx, ty, tile, tile, true, k -> dev.zenith.feature.Badges.pick(b.id())));
		}
		if (tip != null) g.setTooltipForNextFrame(font, Component.literal(tip), mouseX, mouseY);
		int rows = (all.size() + perRow - 1) / perRow;
		return y + rows * (tile + gap) + 4;
	}

	private int appearancePage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Window");
		y = toggleRow(g, x, y, w, "seethrough", "See-through window", "Fades the Minecraft window so you can watch something behind it. You can also set a key for it in Minecraft's Controls.", c.seeThrough, v -> c.seeThrough = v);
		y = sliderRow(g, x, y, w, "seethroughop", "Opacity", "How solid the window is while it's see-through.", c.seeThroughOpacity, 15, 95, "%", v -> c.seeThroughOpacity = v);
		y = toggleRow(g, x, y, w, "seethroughcross", "Bold crosshair", "While the window is see-through, a thick white crosshair with a dark edge so it's easy to spot over whatever shows through.", c.seeThroughCrosshair, v -> c.seeThroughCrosshair = v);
		y = toggleRow(g, x, y, w, "plaintitle", "Plain window title", "Names the window just Minecraft, so Discord recognizes the game for screen sharing and its activity.", c.plainWindowTitle, v -> {
			c.plainWindowTitle = v;
			minecraft.updateTitle();
		});
		y = toggleRow(g, x, y, w, "borderless", "Borderless fullscreen", "Covers the screen with a borderless window instead of true fullscreen, so Discord and other apps can capture the game for screen sharing. Leave game fullscreen off (F11) when using it.", c.borderless, v -> c.borderless = v);
		y = section(g, x, y, "Freelook");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "freelook", "Freelook", "Look all the way around yourself without turning: hold the key and move the mouse to swing the camera, while you keep walking the way you were facing.", c.freelook, v -> c.freelook = v);
		y = keyRow(g, x, y, w, "freelookkey", "Freelook key", "Left Alt to start with. Set it here or in Minecraft's Controls.", Zenith.FREELOOK_KEY, false);
		y = toggleRow(g, x, y, w, "freelookhold", "Hold the key", "On: Freelook lasts while you hold the key. Off: press once to start, again to stop.", c.freelookHold, v -> c.freelookHold = v);
		y = toggleRow(g, x, y, w, "freelook3p", "Third person while looking", "Switches to third person while Freelook is on, and back after. Off: stays in whatever view you're in.", c.freelookThirdPerson, v -> c.freelookThirdPerson = v);
		y = section(g, x, y, "Fullbright");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "fullbright", "Fullbright", "See clearly in the dark: caves, night and dungeons all look lit. Your video settings aren't changed.",
				c.fullbright, v -> c.fullbright = v);
		if (c.fullbright) {
			y = sliderRow(g, x, y, w, "fullbrightlvl", "Brightness", "How bright. 100% is the game's own brightest setting.", c.fullbrightLevel, 100, 1500, "%",
					v -> c.fullbrightLevel = Math.round(v / 50f) * 50);
		}
		y = section(g, x, y, "HUD");
		y = toggleRow(g, x, y, w, "hud", "Status HUD", "Small labels for whatever is running: freecam, the clickers, ESP.", c.statusHud, v -> c.statusHud = v);
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "hudping", "Ping / TPS", "Your ping and the server's ticks per second.", c.hudPing, v -> c.hudPing = v);
		y = sliderRow(g, x, y, w, "pingdelay", "Ping check delay", "How often the ping is measured. Longer means a steadier number that changes less often.",
				c.pingDelayTenths, 5, 50, v -> String.format(java.util.Locale.ROOT, "%.1fs", v / 10.0), v -> c.pingDelayTenths = v);
		y = toggleRow(g, x, y, w, "hudcoords", "Coordinates", "Your X, Y and Z, and which way you're facing.", c.hudCoords, v -> c.hudCoords = v);
		y = toggleRow(g, x, y, w, "hudclock", "Clock", "Your real time of day.", c.hudClock, v -> c.hudClock = v);
		if (c.hudClock) y = toggleRow(g, x, y, w, "hudsecs", "Clock seconds", "Show seconds on the clock.", c.hudClockSeconds, v -> c.hudClockSeconds = v);
		y = toggleRow(g, x, y, w, "hudsession", "Session time", "How long you've been on the server this time.", c.hudSession, v -> c.hudSession = v);
		y = buttonRow(g, x, y, w, "hudedit", "HUD layout", "Drag the status labels (and the vanish status, for staff) wherever you like. /z hud works too.",
				"Edit HUD", () -> minecraft.setScreen(new HudEditorScreen(this)));
		return y;
	}

	private int updatesPage(GuiGraphicsExtractor g, int x, int y, int w) {
		y = toggleRow(g, x, y, w, "updnotice2", "Tell me about updates", "A chat message with an Update button when a new version is out. The Updates button at the bottom of the sidebar checks and installs too.",
				Config.get().updateNotice, v -> Config.get().updateNotice = v);
		if (Config.get().updateNotice) {
			nextNew = pageFresh;
			y = segmentRow(g, x, y, w, "updremind", "Remind me", switch (Config.get().updateRemind) {
				case LOBBY -> "Every time you change lobby, until you update. [Later] in the message skips 30 minutes.";
				case HALF_HOUR -> "Every 30 minutes, until you update.";
				case SESSION, NEVER -> "Just once each time you play (and the moment a new version comes out).";
			}, new String[]{"Lobby", "30 min", "Once"}, Math.min(2, Config.get().updateRemind.ordinal()), i -> Config.get().updateRemind = Config.UpdateRemind.values()[i]);
		}
		return y;
	}

	/** Menu Theme: pick a theme, and everything else that shapes how the menu looks. */
	// ------------------------------------------------------------------ capes

	private String capePicked() {
		return Config.get().capeId == null ? "" : Config.get().capeId;
	}

	private String capePreviewId = null;

	/** The cape's shape, length and movement, shown under the choosing. */
	private int capeLook(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Look");
		y = segmentRow(g, x, y, w, "capeshape", "Shape", "Classic is the game's cape. Long flowing is taller and drapes further down your back.",
				new String[]{"Classic", "Long flowing"}, c.capeLong ? 1 : 0, i -> c.capeLong = i == 1);
		if (c.capeLong) {
			y = sliderRow(g, x, y, w, "capelengthlong", "Long length", "How long the long cape hangs. 70% is a good everyday length.", c.capeLengthPctLong, 25, 100, "%", v -> c.capeLengthPctLong = v);
		} else {
			y = sliderRow(g, x, y, w, "capelength", "Classic length", "How long the classic cape hangs. 100% is the game's own length.", c.capeLengthPct, 25, 100, "%", v -> c.capeLengthPct = v);
		}
		y = toggleRow(g, x, y, w, "capephys", "Cloth movement", "The cape swings and ripples as you move. Off keeps it hanging still.", c.capePhysics, v -> c.capePhysics = v);
		if (c.capePhysics) y = sliderRow(g, x, y, w, "capewave", "Waviness", "How much the cloth ripples and flutters. 100 is very wavy, like real cloth in the wind.", c.capeWave, 0, 100, "", v -> c.capeWave = v);
		y = toggleRow(g, x, y, w, "capestill", "Still preview", "The preview's cape hangs still. Off, it waves gently so you can see how the cloth moves (your own cape in game still follows Cloth movement).", c.capePreviewStill, v -> c.capePreviewStill = v);
		y = toggleRow(g, x, y, w, "capeothers", "See other players' capes", "Show the capes other Zenith users picked. They see yours too.", c.seeOtherCapes, v -> c.seeOtherCapes = v);

		return y;
	}

	/** The capes the cape page shows instead of its usual list (the Collectibles page's pirate capes), or null. */
	private java.util.List<dev.zenith.cape.Capes.Entry> capeList;

	private int mediaPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Media player");
		y = toggleRow(g, x, y, w, "media", "Media player", "Shows the song or video playing on your computer (Spotify, YouTube in a browser, or any app in your system's media controls) with its cover, a progress bar, and previous, play/pause and next buttons. Move and resize it with Edit HUD.",
				c.mediaPlayer, v -> c.mediaPlayer = v);
		if (c.mediaPlayer) {
			var t = dev.zenith.feature.MediaPlayer.track();
			y = noteRow(g, x, y, w, (t == null ? "Nothing playing right now. " : "Now playing: " + t.title() + (t.artist().isEmpty() ? "" : " – " + t.artist()) + ". ")
					+ dev.zenith.feature.MediaPlayer.status() + " Open chat to click its buttons.");
			if (!dev.zenith.feature.MediaPlayer.artError().isEmpty() && t != null && t.art().isEmpty())
				y = noteRow(g, x, y, w, "Its cover can't be shown: " + dev.zenith.feature.MediaPlayer.artError() + ".");
			y = section(g, x, y, "Look");
			// Themes: from the cover, then the array list's.
			String[] names = new String[Config.ArrayTheme.values().length + 1];
			names[0] = "COVER";
			for (int i = 0; i < Config.ArrayTheme.values().length; i++) names[i + 1] = Config.ArrayTheme.values()[i].name();
			if (!searching() && !folded()) {
				int cols = 3, gap = 4, cw = (w - gap * (cols - 1)) / cols, ch = 22;
				String keep = c.mediaTheme;
				for (int i = 0; i < names.length; i++) {
					String n = names[i];
					int tx = x + (i % cols) * (cw + gap), ty = y + (i / cols) * (ch + gap);
					c.mediaTheme = n;
					boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, tx, ty, cw, ch);
					Draw.round(g, tx, ty, cw, ch, 5, over ? Theme.CARD_HOVER : Theme.CARD);
					for (int k = 0; k < cw - 12; k += 2) Draw.rect(g, tx + 6 + k, ty + ch - 6, 2, 2, dev.zenith.feature.MediaPlayer.themeColor(k * 0.006f, tx + k, ty));
					String label = n.equals("COVER") ? "From the cover" : ArrayListHud.themeName(Config.ArrayTheme.valueOf(n));
					Draw.text(g, font, Draw.fit(font, label, cw - 12), tx + 7, ty + 5, dev.zenith.feature.MediaPlayer.themeColor(0.1f, tx, ty));
					if (n.equals(keep)) Draw.roundOutline(g, tx, ty, cw, ch, 5, dev.zenith.feature.MediaPlayer.themeColor(0, tx, ty));
					hits.add(new Hit(tx, ty, cw, ch, true, b -> c.mediaTheme = n));
				}
				c.mediaTheme = keep;
				y += (names.length + cols - 1) / cols * (ch + gap) + GAP - gap;
			}
			y = noteRow(g, x, y, w, c.mediaTheme.equals("COVER") ? "From the cover: its colors follow the album cover of whatever's playing." : "Colors for the progress bar, the buttons, the tint and the outline.");
			if (c.mediaTheme.equals("CUSTOM")) {
				y = colorRow(g, x, y, w, "mca", "First color", "Where the gradient starts.", Theme.ACCENTS, c.mediaColorA, v -> c.mediaColorA = v);
				y = colorRow(g, x, y, w, "mcb", "Second color", "Where it ends, before flowing back.", Theme.ACCENTS, c.mediaColorB, v -> c.mediaColorB = v);
			}
			y = segmentRow(g, x, y, w, "mediastyle", "Card", "Plain dark, tinted with the theme's colors, or see-through glass.", new String[]{"Dark", "Tinted", "Glass"}, Math.clamp(c.mediaStyle, 0, 2), i -> c.mediaStyle = i);
			y = toggleRow(g, x, y, w, "mediaoutline", "Outline", "A thin ring in the theme's colors around it.", c.mediaOutline, v -> c.mediaOutline = v);
			y = toggleRow(g, x, y, w, "mediaart", "Cover", "The album cover or video thumbnail beside the title.", c.mediaArt, v -> c.mediaArt = v);
			y = toggleRow(g, x, y, w, "mediaapp", "App name", "Which app it's playing in (Spotify, Chrome…).", c.mediaShowApp, v -> c.mediaShowApp = v);
			y = toggleRow(g, x, y, w, "mediapaused", "Hide when paused", "Only show it while something is playing.", c.mediaHidePaused, v -> c.mediaHidePaused = v);
			y = sliderRow(g, x, y, w, "mediaopacity", "Background", "How solid its background is.", c.mediaOpacity, 0, 100, "%", v -> c.mediaOpacity = v);
			y = section(g, x, y, "Keys");
			y = keyRow(g, x, y, w, "mediakeytoggle", "Play / pause", "Plays or pauses what's playing, without leaving the game.", Zenith.MEDIA_TOGGLE_KEY, false);
			y = keyRow(g, x, y, w, "mediakeynext", "Next", "Skips to the next song or video.", Zenith.MEDIA_NEXT_KEY, false);
			y = keyRow(g, x, y, w, "mediakeyprev", "Previous", "Goes back to the previous one.", Zenith.MEDIA_PREV_KEY, false);
		}
		return y;
	}

	private int arcadePage(GuiGraphicsExtractor g, int x, int y, int w) {
		y = section(g, x, y, "Arcade");
		return buttonRow(g, x, y, w, "arcade", "Zenith Arcade", "Garden Defense, Block Clicker with its casino, Snake, 2048: Ores, Flappy Phantom and Wordle. Also /z arcade.", "Play",
				() -> minecraft.setScreen(new dev.zenith.arcade.ArcadeScreen(this)));
	}

	private int collectiblesPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		boolean got = dev.zenith.feature.Cosmetics.unlocked("pirate");
		y = section(g, x, y, "Pirate token");
		y = infoRow(g, x, y, w, "colpirate", got ? "Unlocked: yours to keep" : "🔒 Locked",
				got ? "You found a pirate token. Switch each reward on or off; they stay yours forever."
						: "Find a pirate token to unlock these for good: turn the Pirate token on in Fun → Jokes, then every kill has a 1 in " + String.format("%,d", dev.zenith.feature.fun.PirateToken.ODDS) + " chance.");
		for (dev.zenith.feature.Cosmetics.Item it : dev.zenith.feature.Cosmetics.ITEMS) {
			if (!it.unlock().equals("pirate")) continue;
			if (got) y = toggleRow(g, x, y, w, "col" + it.key(), it.name(), it.description(), dev.zenith.feature.Cosmetics.on(it.key()), v -> dev.zenith.feature.Cosmetics.set(it.key(), v));
			else y = infoRow(g, x, y, w, "col" + it.key(), "🔒 " + it.name(), it.description());
		}
		capeList = dev.zenith.cape.Capes.collectibleCapes("pirate");
		try {
			if (!capeList.isEmpty()) y = capesPage(g, x, y, w, false);
		} finally {
			capeList = null;
		}
		return y;
	}

	private int capesPage(GuiGraphicsExtractor g, int x, int y, int w, boolean special) {
		Config c = Config.get();
		nextNew = pageFresh;
		java.util.List<dev.zenith.cape.Capes.Entry> list = capeList != null ? capeList : special ? dev.zenith.cape.Capes.specialCapes() : dev.zenith.cape.Capes.zenithCapes();
		String mine = capePicked();
		String base = mine.isEmpty() ? "" : dev.zenith.cape.Capes.baseOf(mine);
		if (!searching() && !folded()) {
			y = section(g, x, y, "Preview");
			int ph = 150;
			Draw.round(g, x, y, w, ph, R, Theme.CARD);
			String shown = null;
			for (dev.zenith.cape.Capes.Entry e : list) {
				if (capePreviewId != null && e.id().equals(dev.zenith.cape.Capes.baseOf(capePreviewId))) shown = capePreviewId;
				else if (shown == null && !mine.isEmpty() && e.id().equals(base)) shown = mine;
			}
			if (shown == null && !list.isEmpty()) shown = list.get(0).id();
			final String shownId = shown;
			if (shown == null) {
				Draw.textCentered(g, font, "Special capes appear here once they've downloaded", x + w / 2, y + ph / 2 - 4, Theme.MUTED);
			} else {
				int cxm = x + w / 2, cym = y + ph / 2 + 4;
				g.enableScissor(x, Math.max(y, 0), x + w, y + ph);
				dev.zenith.cape.CapePreview.draw(g, shown, c.capeLong, c.capePhysics, cxm, cym, ph - 22, previewYaw);
				g.disableScissor();
				// Drag anywhere on the preview to turn it.
				hits.add(new Hit(x + w / 4, y, w / 2, ph, true, b -> rotating = true));
				Draw.textCentered(g, font, "Drag to turn", cxm, y + ph - 11, Theme.FAINT);
				dev.zenith.cape.Capes.Entry e = dev.zenith.cape.Capes.find(shown);
				Draw.text(g, font, e != null ? e.name() : shown, x + 10, y + 8, Theme.TEXT);
				if (e != null && !e.blurb().isEmpty()) {
					int by2 = y + 20;
					for (String line : wrap(e.blurb(), w / 3, 2)) {
						Draw.text(g, font, line, x + 10, by2, Theme.MUTED);
						by2 += 10;
					}
				}
				boolean wearing = shown.equals(mine);
				String baseId = dev.zenith.cape.Capes.baseOf(shown);
				java.util.List<dev.zenith.cape.Capes.Entry> vs = dev.zenith.cape.Capes.variantsOf(baseId);
				if (!vs.isEmpty()) {
					java.util.List<dev.zenith.cape.Capes.Entry> opts = new ArrayList<>();
					opts.add(dev.zenith.cape.Capes.find(baseId));
					opts.addAll(vs);
					int vx = x + 10, vy = y + 48;
					for (dev.zenith.cape.Capes.Entry o : opts) {
						String lbl = o.variantOf() == null ? (o.variantLabel() == null || o.variantLabel().isEmpty() ? "Center" : o.variantLabel()) : (o.variantLabel().isEmpty() ? o.name() : o.variantLabel());
						int vw = font.width(lbl) + 14;
						boolean sel = o.id().equals(shown), ov = inView(mouseY) && Draw.inside(mouseX, mouseY, vx, vy, vw, 14);
						Draw.round(g, vx, vy, vw, 14, 5, sel ? Theme.accent(vx, vy) : ov ? Theme.FIELD_HOVER : Theme.FIELD);
						Draw.text(g, font, lbl, vx + 7, vy + 3, sel ? 0xFFFFFFFF : Theme.MUTED);
						final String oid = o.id();
						hits.add(new Hit(vx, vy, vw, 14, true, b -> {
							capePreviewId = oid;
							if (capePicked().equals(shownId)) c.capeId = oid;
						}));
						vx += vw + 4;
					}
				}
				dev.zenith.cape.Capes.Entry se = dev.zenith.cape.Capes.find(dev.zenith.cape.Capes.baseOf(shown));
				boolean locked = se != null && se.unlock() != null && !dev.zenith.feature.Cosmetics.unlocked(se.unlock());
				String label = locked ? "Locked" : wearing ? "Take off" : "Wear this";
				int bw = font.width(label) + 20, bx = x + w - bw - 10, by = y + ph - 24;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, 16);
				Draw.round(g, bx, by, bw, 16, 5, wearing ? (over ? Theme.FIELD_HOVER : Theme.FIELD) : Theme.accent(bx, by));
				Draw.textCentered(g, font, label, bx + bw / 2, by + 4, wearing ? Theme.TEXT : 0xFFFFFFFF);
				final String target = shown;
				hits.add(new Hit(bx, by, bw, 16, true, b -> {
					if (locked) return;
					if (wearing) c.capeId = "";
					else c.capeId = target;
				}));
			}
			y += ph + GAP;
		}

		y = section(g, x, y, capeList != null ? "Pirate capes" : special ? "Special capes" : "Zenith capes");
		if (list.isEmpty()) {
			y = infoRow(g, x, y, w, "capesnone", "Nothing here yet", special ? "Special capes download from the Zenith server when you're online." : "Capes will appear here.");
			return capeLook(g, x, y, w);
		}
		int cols = 3, gap = 5, cw = (w - gap * (cols - 1)) / cols, ch = special ? 74 : 46;
		int shownCount = 0;
		for (dev.zenith.cape.Capes.Entry e : list) {
			if (hidden(e.name(), e.blurb())) continue;
			int tx = x + (shownCount % cols) * (cw + gap), ty = y + (shownCount / cols) * (ch + gap);
			shownCount++;
			boolean picked = e.id().equals(base);
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, tx, ty, cw, ch);
			Draw.round(g, tx, ty, cw, ch, 6, over ? Theme.CARD_HOVER : Theme.CARD);
			if (special) {
				// The whole gif, fitted in the card (not cut down to the cape's shape), with the name under it.
				dev.zenith.cape.CapeThumb.drawWhole(g, e.id(), tx + 4, ty + 4, cw - 8, 44);
				Draw.text(g, font, Draw.fit(font, e.name(), cw - 12), tx + 6, ty + 52, Theme.TEXT);
				int nv = dev.zenith.cape.Capes.variantsOf(e.id()).size();
				String sub = picked ? "Wearing" : nv > 0 ? (nv + 1) + " looks" : e.blurb();
				Draw.text(g, font, Draw.fit(font, sub, cw - 12), tx + 6, ty + 62, picked ? Theme.accent(tx, ty) : Theme.MUTED);
			} else {
				dev.zenith.cape.CapeThumb.draw(g, e.id(), tx + 6, ty + 6, 24, ch - 12);
				Draw.text(g, font, Draw.fit(font, e.name(), cw - 42), tx + 36, ty + 8, Theme.TEXT);
				int ly = ty + 20;
				for (String line : wrap(picked ? "Wearing" : e.unlock() != null && !dev.zenith.feature.Cosmetics.unlocked(e.unlock()) ? "🔒 Locked" : e.blurb(), cw - 42, 2)) {
					Draw.text(g, font, line, tx + 36, ly, picked ? Theme.accent(tx, ty) : Theme.MUTED);
					ly += 10;
				}
			}
			if (picked) Draw.roundOutline(g, tx, ty, cw, ch, 6, Theme.accent(tx, ty));
			final String id = e.id();
			hits.add(new Hit(tx, ty, cw, ch, true, b -> {
				capePreviewId = id;
			}));
		}
		y += (shownCount + cols - 1) / cols * (ch + gap) + GAP - gap;
		y = noteRow(g, x, y, w, "Click a cape to preview it, then press Wear this. Other Zenith users see it too.");
		y = capeLook(g, x, y, w);
		if (!dev.zenith.cape.Capes.status().isEmpty()) {
			y = infoRow(g, x, y, w, "capestatus", "Couldn't share your cape", dev.zenith.cape.Capes.status() + ". It keeps trying every 15 seconds.");
			y = buttonRow(g, x, y, w, "caperetry", "Try again now", "Sends your cape to the Zenith server again and shows what happened.", "Retry", dev.zenith.cape.Capes::retryNow);
		}
		return y;
	}

	private int menuThemePage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Menu theme");
		nextNew = pageFresh;
		y = themePicker(g, x, y, w);
		y = toggleRow(g, x, y, w, "seasonal", "Seasonal theme", "Follows the calendar whatever theme is picked above: New Year on 31 Dec and 1 Jan, Christmas in December, "
				+ "Valentine's 1–14 Feb, Easter week, Summer in June to August, Halloween in October.", c.seasonalTheme, v -> c.seasonalTheme = v);
		MenuTheme now = Theme.current();
		if (Theme.hasDecorations(now)) {
			y = toggleRow(g, x, y, w, "decor", "Decorations", "The theme's animated touches: lights, snow, hearts, fireworks and the rest.",
					c.themeDecorations, v -> c.themeDecorations = v);
		}
		y = segmentRow(g, x, y, w, "anim", "Opening animation", "How the menu appears when you open it. None opens it instantly.",
				new String[]{"None", "Fade", "Slide", "Zoom", "Bounce"}, c.menuAnimation.ordinal(), i -> {
					c.menuAnimation = Config.MenuAnimation.values()[i];
					openedAt = Util.getMillis(); // play it once so you can see it
				});
		if (c.menuTheme == MenuTheme.CUSTOM) {
			y = sliderRow(g, x, y, w, "chue", "Hue", "Which color: red, through the rainbow, back to red.", c.customHue, 0, 360, "°", v -> c.customHue = v);
			y = sliderRow(g, x, y, w, "csat", "Saturation", "How strong the color is. 0 is gray.", c.customSat, 0, 100, "%", v -> c.customSat = v);
			y = toggleRow(g, x, y, w, "cblack", "Pure black", "Black surfaces instead of tinted ones. Hue and saturation still color the accent (the highlights and switches).", c.customBlack, v -> c.customBlack = v);
			if (!c.customBlack) y = sliderRow(g, x, y, w, "cbright", "Brightness", "How bright the menu's surfaces are.", c.customBright, 0, 100, "%", v -> c.customBright = v);
			int base = Theme.hsv(c.customHue / 360f, c.customSat / 100f, Math.max(0.15f, c.customBright / 100f));
			if (!searching() && !folded()) {
			Draw.round(g, x, y, w, 20, R, Theme.CARD);
			int[] shades = {Theme.SIDEBAR, Theme.PANEL | 0xFF000000, Theme.CARD, Theme.CARD_HOVER, Theme.FIELD, Theme.FIELD_HOVER, base};
			int sw = (w - 20) / shades.length;
			for (int i = 0; i < shades.length; i++) Draw.round(g, x + 10 + i * sw, y + 5, sw - 3, 10, 3, shades[i]);
			y += 20 + GAP;
			}
		}
		y = section(g, x, y, "Accent color");
		boolean themed = Theme.themeAccent(now) != null || Theme.isAnimated(now);
		y = segmentRow(g, x, y, w, "accmode", "Style", themed ? "This theme brings its own color, unless you pick Rainbow." : "A solid color, or a rainbow that can move.",
				new String[]{"Solid", "Rainbow"}, c.accentMode.ordinal(), i -> c.accentMode = AccentMode.values()[i]);
		if (c.accentMode == AccentMode.SOLID) {
			if (!themed) {
				y = colorRow(g, x, y, w, "acccolor", "Color", "Used for switches, sliders, highlights and badges.", Theme.ACCENTS, c.accentColor, v -> c.accentColor = v);
			}
		} else {
			String rb = switch (c.rainbowStyle) {
				case STATIC -> "A still rainbow spread across the menu.";
				case SHIFTING -> "One color at a time, cycling through the rainbow.";
				case WAVE -> "The rainbow rolls across the menu.";
			};
			y = segmentRow(g, x, y, w, "rbstyle", "Rainbow", rb, new String[]{"Static", "Shifting", "Wave"},
					c.rainbowStyle.ordinal(), i -> c.rainbowStyle = RainbowStyle.values()[i]);
			y = sliderRow(g, x, y, w, "rbspeed", "Speed", "How fast it moves. Static doesn't move.", c.rainbowSpeed, 1, 10, "", v -> c.rainbowSpeed = v);
		}
		if (!searching() && !folded()) {
			Draw.round(g, x, y, w, 20, R, Theme.CARD);
			for (int i = 0; i < w - 20; i += 2) Draw.rect(g, x + 10 + i, y + 8, 2, 4, Theme.accent(x + 10 + i, y + 8));
			y += 20 + GAP;
		}
		y = section(g, x, y, "Look");
		nextNew = pageFresh;
		y = sliderRow(g, x, y, w, "menublur", "Background blur", "How blurred the game looks behind the menu. 0 shows it sharp.", c.menuBlur, 0, 10, "", v -> c.menuBlur = v);
		y = choiceRow(g, x, y, w, "menufont", "Font", "The typeface the menu is written in.", MenuFonts.label(c.menuFont), d -> {
			Config.MenuFont[] all = Config.MenuFont.values();
			c.menuFont = all[Math.floorMod(c.menuFont.ordinal() + d, all.length)];
		});
		if (c.menuTheme == MenuTheme.FIRESTARTER) {
			y = toggleRow(g, x, y, w, "akaliart", "Akali artwork", "The animated Akali artwork behind the menu (needs the Akali file from the Zenith data).", c.akaliArt, v -> c.akaliArt = v);
			y = toggleRow(g, x, y, w, "firewrap", "Fire around the edges", "Let the fire climb the sides and top as well as the bottom.", c.fireWrap, v -> c.fireWrap = v);
		}
		if (c.menuTheme == MenuTheme.ELYSIA) {
			var clip = dev.zenith.cape.ThemeVideo.elysia(c.elysiaVariant);
			String state = !c.elysiaVideo ? "" : clip.failed() ? " (couldn't download)" : clip.ready() ? "" : " (downloading...)";
			y = toggleRow(g, x, y, w, "elysiavideo", "Elysia clip" + state, "Elysia's animated clip playing behind the menu (downloaded once from the Zenith data).", c.elysiaVideo, v -> c.elysiaVideo = v);
			y = choiceRow(g, x, y, w, "elysiavariant", "Clip", "Which of Elysia's clips plays.", c.elysiaVariant == 1 ? "Hi\u266a Love Elf\u2764" : "Herrscher of Human: Ego",
					d -> c.elysiaVariant = Math.floorMod(c.elysiaVariant + d, 2));
			y = toggleRow(g, x, y, w, "elysiapetals", "Rose petals", "Pink rose petals drifting down.", c.elysiaPetals, v -> c.elysiaPetals = v);
			y = toggleRow(g, x, y, w, "elysiahearts", "Crystal hearts", "Little crystal hearts floating up and catching the light.", c.elysiaHearts, v -> c.elysiaHearts = v);
			y = toggleRow(g, x, y, w, "elysiaribbons", "Ribbons", "Pink and lavender ribbons rippling along the bottom.", c.elysiaRibbons, v -> c.elysiaRibbons = v);
			y = toggleRow(g, x, y, w, "elysiasparkles", "Sparkles and notes", "Twinkling sparkles and music notes drifting about.", c.elysiaSparkles, v -> c.elysiaSparkles = v);
			y = toggleRow(g, x, y, w, "elysiaframe", "Golden frame", "Golden flourishes in the corners, each with a heart gem.", c.elysiaFrame, v -> c.elysiaFrame = v);
		}
		y = section(g, x, y, "Sounds");
		y = choiceRow(g, x, y, w, "soundtab", "Page change sound", "Plays when you click a page.", MenuSounds.label(c.menuSoundTab), d -> {
			Config.MenuSound[] all = Config.MenuSound.values();
			c.menuSoundTab = all[Math.floorMod(c.menuSoundTab.ordinal() + d, all.length)];
			MenuSounds.play(c.menuSoundTab, 1.0f);
		});
		y = choiceRow(g, x, y, w, "soundcat", "Category sound", "Plays when you open or close a category in the sidebar.", MenuSounds.label(c.menuSoundCategory), d -> {
			Config.MenuSound[] all = Config.MenuSound.values();
			c.menuSoundCategory = all[Math.floorMod(c.menuSoundCategory.ordinal() + d, all.length)];
			MenuSounds.play(c.menuSoundCategory, 1.0f);
		});
		y = choiceRow(g, x, y, w, "soundtoggle", "Switch sound", "Plays when you turn a switch on or off.", MenuSounds.label(c.menuSoundToggle), d -> {
			Config.MenuSound[] all = Config.MenuSound.values();
			c.menuSoundToggle = all[Math.floorMod(c.menuSoundToggle.ordinal() + d, all.length)];
			MenuSounds.play(c.menuSoundToggle, 1.2f);
		});
		y = sliderRow(g, x, y, w, "soundvol", "Sound volume", "How loud the menu sounds are.", c.menuSoundVolume, 0, 100, "%", v -> c.menuSoundVolume = v);
		y = section(g, x, y, "Menu");
		nextNew = false;
		y = toggleRow(g, x, y, w, "searchclick", "Click the search box to type", "Typing only goes to the search box after you click it (or press Ctrl+F). Off: typing anywhere in the menu searches.",
				c.searchNeedsClick, v -> c.searchNeedsClick = v);
		y = keyRow(g, x, y, w, "menukey", "Menu key", "Opens this menu. /z and /zenith work too.", Zenith.MENU_KEY, false);
		return y;
	}

	/** Which of the theme lists is open: -1 none, 0 seasonal, 1 animated and presets. */
	private int themeDrop = -1;
	private static final MenuTheme[] SEASONAL = {MenuTheme.CHRISTMAS, MenuTheme.HALLOWEEN, MenuTheme.VALENTINES, MenuTheme.SUMMER, MenuTheme.EASTER, MenuTheme.NEW_YEAR};
	private static final MenuTheme[] PRESETS = {MenuTheme.MIDNIGHT, MenuTheme.CUSTOM, MenuTheme.GALAXY, MenuTheme.OCEAN, MenuTheme.SUNSET, MenuTheme.AURORA,
			MenuTheme.SAKURA, MenuTheme.EMBER, MenuTheme.RAINBOW, MenuTheme.FIRESTARTER, MenuTheme.ELYSIA};

	private static String themeBlurb(MenuTheme t) {
		return switch (t) {
			case DEFAULT -> "The original dark blue-gray.";
			case CHRISTMAS -> "A snowy night: one big tree with ornaments, twinkling lights and a star, presents, snowmen and a cosy cabin.";
			case MIDNIGHT -> "Pure black, with a sky full of twinkling stars.";
			case CUSTOM -> "Built from a color you pick below.";
			case HALLOWEEN -> "A haunted house under the full moon, a graveyard, flickering jack-o'-lanterns and bats flitting across.";
			case VALENTINES -> "Rose and pink: heart garlands, love letters, roses, chocolates and heart balloons drifting up.";
			case SUMMER -> "A beach running into the sea: a palm, a parasol, a sandcastle, a bobbing floatie and a bouncing beach ball.";
			case EASTER -> "Big painted eggs in the grass under a bright sun, and now and then the golden egg rolls by.";
			case NEW_YEAR -> "A city skyline and fireworks that spell out Happy New Year.";
			case GALAXY -> "The Milky Way turning slowly, stars twinkling, comets and shooting stars.";
			case OCEAN -> "Under the sea: a shipwreck and treasure, kelp and coral, fish, a shark and a whale swimming by.";
			case SUNSET -> "Rose, orange and gold, with drifting sparks.";
			case AURORA -> "The northern lights rippling over snowy peaks, pines and a frozen lake.";
			case SAKURA -> "A blossoming branch at dusk, a pagoda in the mist and petals falling.";
			case EMBER -> "Red, orange and gold, with sparks rising from coals.";
			case RAINBOW -> "Ribbons of every color flowing across a night sky over a glowing grid, with the rainbow running through the accents.";
			case FIRESTARTER -> "Black and red with flames licking up from the bottom, drifting sparks, a flickering fire logo and an animated fire-colored accent. Shows the Akali artwork if you have it.";
			case ELYSIA -> "Rose pink, lavender and gold, with Elysia's clip playing behind the menu (two to choose from), rose petals, crystal hearts, ribbons, sparkles and music notes in a golden frame.";
		};
	}

	/** Three tabs (Default, Seasonal, Presets): the last two open a drop-down list of themes. */
	private int themePicker(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		if (hidden("Theme", "seasonal animated preset default firestarter midnight custom")) return y;
		y = heading(g, x, y);
		boolean seasonal = java.util.Arrays.asList(SEASONAL).contains(c.menuTheme), preset = java.util.Arrays.asList(PRESETS).contains(c.menuTheme);
		String[] labels = {"Default", seasonal ? themeName(c.menuTheme) + " ▾" : "Seasonal ▾", preset ? themeName(c.menuTheme).split(" \\(")[0] + " ▾" : "Presets ▾"};
		boolean[] active = {c.menuTheme == MenuTheme.DEFAULT, seasonal, preset};
		int gap = 6, cw = (w - gap * 2) / 3, h = 24;
		for (int i = 0; i < 3; i++) {
			int cx = x + i * (cw + gap);
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, y, cw, h);
			boolean open = themeDrop == i - 1;
			Draw.round(g, cx, y, cw, h, 6, over || open ? Theme.CARD_HOVER : Theme.CARD);
			if (active[i]) Draw.roundOutline(g, cx, y, cw, h, 6, Theme.accent(cx, y));
			Draw.textCentered(g, font, Draw.fit(font, labels[i], cw - 10), cx + cw / 2, y + 8, active[i] ? Theme.TEXT : Theme.MUTED);
			int idx = i;
			hits.add(new Hit(cx, y, cw, h, true, b -> {
				if (idx == 0) {
					c.menuTheme = MenuTheme.DEFAULT;
					themeDrop = -1;
				} else themeDrop = themeDrop == idx - 1 ? -1 : idx - 1;
			}));
		}
		y += h + GAP;
		if (themeDrop >= 0) {
			MenuTheme[] list = themeDrop == 0 ? SEASONAL : PRESETS;
			int cols = 2, rh = 22, lw = (w - gap) / cols;
			int rows = (list.length + cols - 1) / cols;
			Draw.round(g, x, y - 2, w, rows * (rh + 4) + 6, 6, Theme.CARD);
			for (int i = 0; i < list.length; i++) {
				MenuTheme t = list[i];
				int ix = x + 4 + (i % cols) * (lw), iy = y + 2 + (i / cols) * (rh + 4), iw = lw - 8;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, ix, iy, iw, rh);
				boolean picked = c.menuTheme == t;
				Draw.round(g, ix, iy, iw, rh, 5, over ? Theme.FIELD_HOVER : Theme.FIELD);
				int[] sw = Theme.sample(t);
				for (int k = 0; k < 14; k += 2) Draw.rect(g, ix + 6 + k, iy + 7, 2, 8, Anim.lerpColor(sw[0], sw[1], k / 14f));
				Draw.text(g, font, themeName(t), ix + 26, iy + 7, picked ? Theme.TEXT : Theme.MUTED);
				if (picked) Draw.roundOutline(g, ix, iy, iw, rh, 5, Theme.accent(ix, iy));
				if (over) tooltip = themeBlurb(t);
				hits.add(new Hit(ix, iy, iw, rh, true, b -> {
					c.menuTheme = t;
					themeDrop = -1;
				}));
			}
			y += rows * (rh + 4) + 6;
		}
		return noteRow(g, x, y, w, themeBlurb(c.menuTheme));
	}

	private int arrayListPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "al", "Array list", "Shows the features below while they're on, widest at the top. Move it and resize it (scroll over it) with Edit HUD.",
				c.arrayList, v -> c.arrayList = v);
		y = section(g, x, y, "Look");
		Config.ArrayTheme[] themes = Config.ArrayTheme.values();
		y = choiceRow(g, x, y, w, "altheme", "Theme", ArrayListHud.themeDescription(c.arrayTheme) + " Click to change; right-click to go back.",
				ArrayListHud.themeName(c.arrayTheme), step -> c.arrayTheme = themes[Math.floorMod(c.arrayTheme.ordinal() + step, themes.length)]);
		if (!searching() && !folded()) {
			// A preview of every theme: click one to use it.
			int cols = 3, gap = 4, cw = (w - gap * (cols - 1)) / cols, ch = 22;
			for (int i = 0; i < themes.length; i++) {
				Config.ArrayTheme t = themes[i];
				int tx = x + (i % cols) * (cw + gap), ty = y + (i / cols) * (ch + gap);
				boolean picked = c.arrayTheme == t;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, tx, ty, cw, ch);
				Draw.round(g, tx, ty, cw, ch, 5, over ? Theme.CARD_HOVER : Theme.CARD);
				for (int k = 0; k < cw - 12; k += 2) Draw.rect(g, tx + 6 + k, ty + ch - 6, 2, 2, ArrayListHud.color(t, k * 0.006f, tx + k, ty));
				String name = ArrayListHud.themeName(t);
				int nx = tx + 7;
				for (int k = 0; k < name.length(); k++) {
					String chr = name.substring(k, k + 1);
					Draw.text(g, font, chr, nx, ty + 5, ArrayListHud.color(t, (nx - tx) * 0.004f, nx, ty));
					nx += font.width(chr);
				}
				if (picked) Draw.roundOutline(g, tx, ty, cw, ch, 5, ArrayListHud.color(t, 0, tx, ty));
				hits.add(new Hit(tx, ty, cw, ch, true, b -> c.arrayTheme = t));
			}
			y += (themes.length + cols - 1) / cols * (ch + gap) + GAP - gap;
		}
		if (c.arrayTheme == Config.ArrayTheme.CUSTOM) {
			y = colorRow(g, x, y, w, "alca", "First color", "Where the gradient starts.", Theme.ACCENTS, c.arrayColorA, v -> c.arrayColorA = v);
			y = colorRow(g, x, y, w, "alcb", "Second color", "Where it ends, before flowing back.", Theme.ACCENTS, c.arrayColorB, v -> c.arrayColorB = v);
		}
		if (c.arrayTheme != Config.ArrayTheme.ACCENT) {
			y = sliderRow(g, x, y, w, "alspeed", "Flow speed", "How fast the colors move through the list.", c.arraySpeed, 1, 10, "", v -> c.arraySpeed = v);
		}
		y = toggleRow(g, x, y, w, "albg", "Background", "A dark strip behind each name, so it reads over anything.", c.arrayBackground, v -> c.arrayBackground = v);
		y = toggleRow(g, x, y, w, "albar", "Side bar", "A thin bar of color on the outer edge of each name.", c.arrayBar, v -> c.arrayBar = v);
		y = toggleRow(g, x, y, w, "alsuffix", "Details", "A short detail in gray after a name, like \"10 CPS\" or \"All\".", c.arraySuffix, v -> c.arraySuffix = v);
		y = toggleRow(g, x, y, w, "allower", "Lowercase", "Writes every name in lowercase.", c.arrayLowercase, v -> c.arrayLowercase = v);
		y = buttonRow(g, x, y, w, "aledit", "Position and size", "Drag it anywhere; scroll over it to make it bigger or smaller. On the right half of the screen it lines up on the right.",
				"Edit HUD", () -> minecraft.setScreen(new HudEditorScreen(this)));
		y = section(g, x, y, "Shown in the list");
		java.util.List<ArrayListHud.Module> mods = new ArrayList<>();
		for (ArrayListHud.Module m : ArrayListHud.modules()) if (!m.staffOnly() || Staff.is()) mods.add(m);
		if (searching()) {
			// Searching: one row each, so a feature can be found by name.
			for (ArrayListHud.Module m : mods) {
				String id = m.id();
				y = toggleRow(g, x, y, w, "alm" + id, m.name(), "Show " + m.name() + " in the list while it's on.", c.arrayModules.contains(id), v -> {
					if (v) c.arrayModules.add(id);
					else c.arrayModules.remove(id);
				});
			}
			return y;
		}
		// Every feature as a chip, many to a row: click one to show it in the list (lit) or not.
		y = noteRow(g, x, y, w, "Click a feature to show it in the list (lit up) or hide it. A dot means it's on right now.");
		int gap = 4, ch = 16, cx = x, rowY = y;
		for (String[] b : new String[][]{{"Show all", "all"}, {"Hide all", "none"}}) {
			int bw = font.width(b[0]) + 16;
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, rowY, bw, ch);
			Draw.round(g, cx, rowY, bw, ch, 8, over ? Theme.FIELD_HOVER : Theme.FIELD);
			Draw.text(g, font, b[0], cx + 8, rowY + 4, Theme.MUTED);
			hits.add(new Hit(cx, rowY, bw, ch, true, k -> {
				if (b[1].equals("all")) for (ArrayListHud.Module m : mods) c.arrayModules.add(m.id());
				else c.arrayModules.clear();
			}));
			cx += bw + gap;
		}
		cx = x;
		rowY += ch + gap + 2;
		for (ArrayListHud.Module m : mods) {
			String id = m.id();
			boolean shown = c.arrayModules.contains(id), live = m.on().getAsBoolean();
			int cw = font.width(m.name()) + 18 + (live ? 6 : 0);
			if (cx + cw > x + w) {
				cx = x;
				rowY += ch + gap;
			}
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, rowY, cw, ch);
			int acc = ArrayListHud.color(c.arrayTheme, (cx - x) * 0.004f, cx, rowY);
			Draw.round(g, cx, rowY, cw, ch, 8, shown ? Anim.withAlpha(acc, over ? 0.45f : 0.32f) : over ? Theme.CARD_HOVER : Theme.CARD);
			if (shown) Draw.roundOutline(g, cx, rowY, cw, ch, 8, acc);
			int tx = cx + 9;
			if (live) {
				Draw.rect(g, tx, rowY + 7, 3, 3, Theme.GOOD);
				tx += 6;
			}
			Draw.text(g, font, m.name(), tx, rowY + 4, shown ? Theme.TEXT : Theme.FAINT);
			hits.add(new Hit(cx, rowY, cw, ch, true, k -> {
				if (!c.arrayModules.add(id)) c.arrayModules.remove(id);
			}));
			cx += cw + gap;
		}
		return rowY + ch + GAP;
	}

	/** Breaks text into at most {@code max} lines of at most {@code width} pixels, ending the last with "..." if it still doesn't fit. */
	private java.util.List<String> wrap(String text, int width, int max) {
		java.util.List<String> out = new ArrayList<>();
		String[] words = text.split(" ");
		StringBuilder cur = new StringBuilder();
		for (int i = 0; i < words.length; i++) {
			String next = cur.length() == 0 ? words[i] : cur + " " + words[i];
			if (font.width(next) <= width) {
				cur = new StringBuilder(next);
				continue;
			}
			if (cur.length() > 0) out.add(cur.toString());
			cur = new StringBuilder(words[i]);
			if (out.size() == max - 1) {
				StringBuilder rest = new StringBuilder(words[i]);
				for (int j = i + 1; j < words.length; j++) rest.append(' ').append(words[j]);
				out.add(Draw.fit(font, rest.toString(), width));
				return out;
			}
		}
		if (cur.length() > 0) out.add(Draw.fit(font, cur.toString(), width));
		return out;
	}

	private int soundsPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Wither spawn sound");
		y = choiceRow(g, x, y, w, "withersound", "Sound", "What plays when a wither spawns, instead of its loud roar. Changing it plays a preview.",
				dev.zenith.feature.WitherSound.label(c.witherSound), d -> {
					c.witherSound = Math.floorMod(c.witherSound + d, dev.zenith.feature.WitherSound.NAMES.length);
					dev.zenith.feature.WitherSound.play(c.witherSound, c.witherVolume / 100f);
				});
		if (c.witherSound != dev.zenith.feature.WitherSound.NAMES.length - 1)
			y = sliderRow(g, x, y, w, "withervol", "Volume", "How loud the wither spawn sound is. 0 mutes it.", c.witherVolume, 0, 100, "%", v -> c.witherVolume = v);
		y = section(g, x, y, "Meow mode");
		y = toggleRow(g, x, y, w, "meowsounds", "Meow mode", "Celebrations, high fives, hugs and Zenith's other built-in sounds meow (Minecraft's cat sound) instead, and fireworks burst into cat faces. Sound pickers also have a Meow choice of their own.", c.meowMode, v -> c.meowMode = v);
		y = section(g, x, y, "Dopamine mode");
		y = toggleRow(g, x, y, w, "dopamine", "Dopamine mode", "A satisfying ding every time you click or swing, like the joke feature from the old 1.8.9 clients. Only you hear it.", c.dopamine, v -> c.dopamine = v);
		if (c.dopamine) {
			y = toggleRow(g, x, y, w, "dopall", "Every sound", "Like the original: every sound the game plays (hits, footsteps, menus, mobs...) becomes the ding instead, each at its own pitch, higher or lower depending on the sound. Music and rain stay as they are.", c.dopamineAllSounds, v -> c.dopamineAllSounds = v);
			y = toggleRow(g, x, y, w, "dopdvd", "Bouncing box", "A square saying Dopamine bounces around your screen like the old DVD logo, changing color every time it hits an edge.", c.dopamineDvd, v -> c.dopamineDvd = v);
			if (c.dopamineDvd) y = sliderRow(g, x, y, w, "dopdvdspeed", "Box speed", "How fast it drifts.", c.dopamineDvdSpeed, 25, 300, "%", v -> c.dopamineDvdSpeed = v);
			y = toggleRow(g, x, y, w, "dopmeow", "Meow dopamine", "A meow on every click instead of the ding.", c.dopamineSound == 5, v -> c.dopamineSound = v ? 5 : 0);
			y = choiceRow(g, x, y, w, "dopsound", "Sound", "Which sound plays.", dev.zenith.feature.Dopamine.name(c.dopamineSound), step -> {
				c.dopamineSound = Math.floorMod(c.dopamineSound + step, dev.zenith.feature.Dopamine.SOUNDS);
				dev.zenith.feature.Dopamine.ding();
			});
			y = sliderRow(g, x, y, w, "dopvol", "Volume", c.dopamineSound == 5 ? "How loud the meow is. Over 100% is louder than the game normally allows." : "How loud the ding is.", Math.min(c.dopamineVolume, c.dopamineSound == 5 ? 300 : 100), 10, c.dopamineSound == 5 ? 300 : 100, "%", v -> c.dopamineVolume = v);
			y = sliderRow(g, x, y, w, "doppitch", "Pitch", "Higher is more shrill.", c.dopaminePitch, 50, 200, "%", v -> c.dopaminePitch = v);
			y = toggleRow(g, x, y, w, "dopleft", "On left click", "Ding when you attack or break.", c.dopamineLeft, v -> c.dopamineLeft = v);
			y = toggleRow(g, x, y, w, "dopright", "On right click", "Ding when you use or place.", c.dopamineRight, v -> c.dopamineRight = v);
		}
		y = section(g, x, y, "Meowmere mode");
		y = toggleRow(g, x, y, w, "meowmere", "Meowmere mode", "Dopamine mode, but meows: the game's sounds turn into meows, each at its own pitch, and clicks meow. Only you hear it.", c.meowmere, v -> c.meowmere = v);
		if (c.meowmere) {
			y = sliderRow(g, x, y, w, "meowstrength", "Strength", "How far it goes. Low: only a few kinds of sound meow, and only now and then. Full: every sound meows, every time.", c.meowmereStrength, 1, 100, "%", v -> c.meowmereStrength = v);
			y = sliderRow(g, x, y, w, "meowmerevol", "Volume", "How loud the meows are. Over 100% is louder than the game normally allows.", c.meowmereVolume, 10, 300, "%", v -> c.meowmereVolume = v);
			y = buttonRow(g, x, y, w, "meowmeretry", "Preview", "One meow at this volume.", "Meow", dev.zenith.feature.Meowmere::preview);
			y = toggleRow(g, x, y, w, "meowdvd", "Bouncing cat", "A cat photo saying Meow bounces around your screen like the old DVD logo, its frame changing color every time it hits an edge.", c.meowmereDvd, v -> c.meowmereDvd = v);
			if (c.meowmereDvd) {
				y = segmentRow(g, x, y, w, "meowpic", "Picture", "Which cat bounces around.", new String[]{"Cat", "Mei Mei"}, Math.clamp(c.meowmerePicture, 0, 1), i -> c.meowmerePicture = i);
				y = sliderRow(g, x, y, w, "meowdvdspeed", "Cat speed", "How fast it drifts.", c.meowmereDvdSpeed, 25, 300, "%", v -> c.meowmereDvdSpeed = v);
			}
		}
		return y;
	}

	private int funSections(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Player size");
		nextNew = pageFresh;
		String how = switch (c.playerSize) {
			case OFF -> "Everyone looks normal.";
			case BIG_HEADS -> "Other players get big heads.";
			case TINY -> "Other players are shrunk down.";
			case BOBBLEHEADS -> "Tiny bodies and big heads: bobbleheads.";
		};
		y = segmentRow(g, x, y, w, "psize", "Player size", how + " Only on your screen.",
				new String[]{"Off", "Big head", "Tiny", "Bobble"}, c.playerSize.ordinal(), i -> c.playerSize = Config.PlayerSize.values()[i]);
		if (c.playerSize != Config.PlayerSize.OFF) {
			nextNew = pageFresh;
			y = segmentRow(g, x, y, w, "psizewho", "Who", switch (c.sizeTarget) {
				case OTHERS -> "Everyone but you.";
				case EVERYONE -> "Everyone, you included (you see yourself in third person and your inventory).";
				case ME -> "Only you; everyone else looks normal.";
			}, new String[]{"Others", "Everyone", "Only me"}, c.sizeTarget.ordinal(), i -> c.sizeTarget = Config.SizeTarget.values()[i]);
		}
		if (c.playerSize == Config.PlayerSize.BIG_HEADS || c.playerSize == Config.PlayerSize.BOBBLEHEADS) {
			y = sliderRow(g, x, y, w, "pheadsize", "Head size", "How many times bigger heads are.", c.bigHeadSize, 15, 40, "", v -> c.bigHeadSize = v);
		}
		if (c.playerSize == Config.PlayerSize.TINY || c.playerSize == Config.PlayerSize.BOBBLEHEADS) {
			y = sliderRow(g, x, y, w, "ptinysize", "Body size", "How big players are, as a share of normal.", c.tinySize, 20, 90, "%", v -> c.tinySize = v);
		}
		return y;
	}

	/** Which pet list is open: -1 none, 0 Zenith pets, 1 bobble heads, 2 skin pets. */
	private int petDrop = -1;
	private int petZoom = 100;
	private int petBoxX, petBoxY, petBoxW, petBoxH;

	private static String petTabName(int tab) {
		return tab == 0 ? "Zenith" : tab == 1 ? "Bobble" : "Skins";
	}

	/** One button with a pet's face and name. */
	private void petButton(GuiGraphicsExtractor g, int ix, int iy, int iw, int rh, String key, String name, boolean picked, Runnable pick) {
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, ix, iy, iw, rh);
		Draw.round(g, ix, iy, iw, rh, 5, over ? Theme.FIELD_HOVER : Theme.FIELD);
		if (key.isEmpty()) Draw.text(g, font, "–", ix + 8, iy + 8, Theme.MUTED);
		else dev.zenith.feature.PetIcons.draw(g, key, ix + 5, iy + (rh - 16) / 2, 16);
		Draw.text(g, font, Draw.fit(font, name, iw - 30), ix + 26, iy + (rh - 8) / 2, picked ? Theme.TEXT : Theme.MUTED);
		if (picked) Draw.roundOutline(g, ix, iy, iw, rh, 5, Theme.accent(ix, iy));
		hits.add(new Hit(ix, iy, iw, rh, true, b -> pick.run()));
	}

	/** A small "‹ label ›" control centered at cx; the arrows step by -1 and +1. */
	private void stepper(GuiGraphicsExtractor g, int cx, int y, String label, IntConsumer step) {
		int bw = 16, lw = font.width(label) + 12, tw = lw + bw * 2 + 4, x0 = cx - tw / 2;
		Draw.round(g, x0, y, tw, 16, 5, 0xB0101014);
		for (int k = 0; k < 2; k++) {
			int bx = k == 0 ? x0 : x0 + tw - bw;
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, y, bw, 16);
			Draw.round(g, bx, y, bw, 16, 5, over ? Theme.FIELD_HOVER : Theme.FIELD);
			Draw.textCentered(g, font, k == 0 ? "‹" : "›", bx + bw / 2, y + 4, Theme.TEXT);
			int dir = k == 0 ? -1 : 1;
			hits.add(new Hit(bx, y, bw, 16, true, b -> step.accept(dir)));
		}
		Draw.textCentered(g, font, label, cx, y + 4, Theme.TEXT);
	}

	private int petsPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Head pet");
		nextNew = pageFresh;
		// The preview comes first and is always there, with or without a pet.
		if (!searching() && !folded()) {
			int ph = 190;
			Draw.round(g, x, y, w, ph, R, Theme.CARD);
			int cxm = x + w / 2, cym = y + ph / 2 + 18;
			petBoxX = x;
			petBoxY = y;
			petBoxW = w;
			petBoxH = ph;
			int pct = switch (dev.zenith.feature.HeadPets.tabOf(c.headPet)) {
				case 1 -> c.headPetSizeBobble;
				case 2 -> c.headPetSizeSkin;
				default -> c.headPetSize;
			};
			float fit = 1f / (1f + Math.max(0, pct - 100) / 150f);
			g.enableScissor(x, Math.max(y, 0), x + w, y + ph);
			dev.zenith.cape.CapePreview.drawPet(g, c.headPet, cxm, cym, ph - 50, petPreviewYaw, 0.95f * fit * petZoom / 100f);
			g.disableScissor();
			hits.add(new Hit(x + w / 4, y, w / 2, ph, true, b -> rotatingPet = true));
			String hb = dev.zenith.feature.HeadPets.baseOf(c.headPet);
			// Sleeping angle at the top, where you can watch the pet nap while you turn it.
			if (hb.equals("sleepy") || hb.equals("fox")) {
				stepper(g, cxm, y + 6, "Sleeping " + c.headPetRestAngle + "°", step -> {
					c.headPetRestAngle = ((c.headPetRestAngle + step * 15) % 360 + 360) % 360;
					dev.zenith.feature.HeadPets.previewNap = true;
				});
				boolean nap = dev.zenith.feature.HeadPets.previewNap;
				String nl = nap ? "Wake up" : "Nap";
				int nw = font.width(nl) + 14, nx = x + w - nw - 8;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, nx, y + 6, nw, 16);
				Draw.round(g, nx, y + 6, nw, 16, 5, over ? Theme.FIELD_HOVER : Theme.FIELD);
				Draw.textCentered(g, font, nl, nx + nw / 2, y + 10, Theme.TEXT);
				hits.add(new Hit(nx, y + 6, nw, 16, true, b -> dev.zenith.feature.HeadPets.previewNap = !dev.zenith.feature.HeadPets.previewNap));
			}
			// The color, changed right here so the preview shows it at once.
			java.util.List<String> pvs = dev.zenith.feature.HeadPets.variants(c.headPet);
			if (!pvs.isEmpty()) {
				String cur = dev.zenith.feature.HeadPets.variantOf(c.headPet);
				int at = Math.max(0, pvs.indexOf(cur));
				stepper(g, cxm, y + ph - 22, "Color: " + dev.zenith.feature.HeadPets.variantLabel(cur), step -> {
					int k = ((at + step) % pvs.size() + pvs.size()) % pvs.size();
					c.headPet = hb + ":" + pvs.get(k);
				});
			} else {
				Draw.textCentered(g, font, "Drag to turn · scroll to zoom", cxm, y + ph - 11, Theme.FAINT);
			}
			// The pet's name, unless the sleeping control needs the top row.
			if (!hb.equals("sleepy") && !hb.equals("fox")) Draw.text(g, font, dev.zenith.feature.HeadPets.label(c.headPet).replaceAll(" \\(.*\\)", ""), x + 10, y + 8, Theme.TEXT);
			y += ph + GAP;
			y = sliderRow(g, x, y, w, "petzoom", "Preview zoom", "How close the preview is. You can also scroll over it.", petZoom, 40, 160, "%", v -> petZoom = v);
		}
		// Three tabs that drop down to a list of pets. Opening a tab never changes which pet you have.
		int mineTab = c.headPet.isEmpty() ? 0 : dev.zenith.feature.HeadPets.tabOf(c.headPet);
		int gap = 6, cw = (w - gap * 2) / 3, h = 24;
		boolean tabs = !favMode || favGroup != null;
		for (int i = 0; tabs && i < 3; i++) {
			int cx = x + i * (cw + gap);
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, y, cw, h);
			boolean open = petDrop == i;
			boolean active = !c.headPet.isEmpty() && mineTab == i;
			Draw.round(g, cx, y, cw, h, 6, over || open ? Theme.CARD_HOVER : Theme.CARD);
			if (active) Draw.roundOutline(g, cx, y, cw, h, 6, Theme.accent(cx, y));
			Draw.textCentered(g, font, Draw.fit(font, petTabName(i) + (open ? " ▴" : " ▾"), cw - 10), cx + cw / 2, y + 8, active ? Theme.TEXT : Theme.MUTED);
			int idx = i;
			hits.add(new Hit(cx, y, cw, h, true, b -> petDrop = petDrop == idx ? -1 : idx));
		}
		if (tabs) y += h + GAP;
		if (tabs && petDrop >= 0) {
			java.util.List<String> list = dev.zenith.feature.HeadPets.options(petDrop);
			if (list.isEmpty()) {
				y = noteRow(g, x, y, w, "No skins yet. Add skins in the floating pet's pets folder or the shared list and they show up here.");
			} else {
				int cols = 2, rh = 24, lw = (w - gap) / cols;
				int rows = (list.size() + cols - 1) / cols;
				Draw.round(g, x, y - 2, w, rows * (rh + 4) + 6, 6, Theme.CARD);
				for (int i = 0; i < list.size(); i++) {
					String key = list.get(i);
					int ix = x + 4 + (i % cols) * lw, iy = y + 2 + (i / cols) * (rh + 4), iw = lw - 8;
					boolean picked = dev.zenith.feature.HeadPets.baseOf(c.headPet).equals(dev.zenith.feature.HeadPets.baseOf(key));
					petButton(g, ix, iy, iw, rh, key, key.isEmpty() ? "None" : dev.zenith.feature.HeadPets.label(key).replaceAll(" \\(.*\\)", "").replace("Bobble head: ", "").replace("Baby ender dragon", "Dragon"), picked, () -> {
						c.headPet = key;
						petDrop = -1;
					});
				}
				y += rows * (rh + 4) + 6;
			}
		}
		// Options for the pet you have, under the choosing.
		if (!c.headPet.isEmpty()) {
			java.util.List<String> vs = dev.zenith.feature.HeadPets.variants(c.headPet);
			if (!vs.isEmpty()) {
				y = section(g, x, y, "Color");
				String base = dev.zenith.feature.HeadPets.baseOf(c.headPet), cur = dev.zenith.feature.HeadPets.variantOf(c.headPet);
				int cols = 3, rh = 24, lw = (w - gap * (cols - 1)) / cols;
				int rows = (vs.size() + cols - 1) / cols;
				for (int i = 0; i < vs.size(); i++) {
					String v = vs.get(i);
					int ix = x + (i % cols) * (lw + gap), iy = y + (i / cols) * (rh + 4);
					String key = base + ":" + v;
					petButton(g, ix, iy, lw, rh, key, dev.zenith.feature.HeadPets.variantLabel(v), v.equals(cur), () -> c.headPet = key);
				}
				y += rows * (rh + 4) + GAP;
			}
			String hb = dev.zenith.feature.HeadPets.baseOf(c.headPet);
			if ((hb.equals("sleepy") || hb.equals("fox")) && searching()) {
				y = section(g, x, y, "Sleeping");
				y = sliderRow(g, x, y, w, "petrest", "Sleeping angle", "Which way the pet faces while it sleeps. Stand still in the preview to see it nap.", c.headPetRestAngle, 0, 360, "°", v -> c.headPetRestAngle = v);
			}
			y = section(g, x, y, "Size");
			switch (dev.zenith.feature.HeadPets.tabOf(c.headPet)) {
				case 1 -> y = sliderRow(g, x, y, w, "headpetsizeb", "Bobble head size", "How big bobble heads are.", c.headPetSizeBobble, 30, 200, "%", v -> c.headPetSizeBobble = v);
				case 2 -> y = sliderRow(g, x, y, w, "headpetsizes", "Skin pet size", "How big skin pets are.", c.headPetSizeSkin, 30, 200, "%", v -> c.headPetSizeSkin = v);
				default -> y = sliderRow(g, x, y, w, "headpetsize", "Zenith pet size", "How big the built-in pets are.", c.headPetSize, 30, 200, "%", v -> c.headPetSize = v);
			}
		}
		y = section(g, x, y, "Sharing");
		y = toggleRow(g, x, y, w, "headpetshare", "Share my head pet", "Other Zenith users see your head pet (only pets from the shared list or built in, not skins from your own folder).", c.shareHeadPet, v -> c.shareHeadPet = v);
		y = toggleRow(g, x, y, w, "headpetothers", "See other players' head pets", "Show the head pets other Zenith users picked.", c.seeOtherHeadPets, v -> c.seeOtherHeadPets = v);

		y = section(g, x, y, "Floating pet");
		y = toggleRow(g, x, y, w, "pet", "Floating pet", "A little pet that floats beside you and follows you around. Only you see it.", c.petEnabled, v -> c.petEnabled = v);
		Config.PetKind[] kinds = Config.PetKind.values();
		y = segmentRow(g, x, y, w, "petkind", "Pet", switch (c.pet) {
			case CAT -> "A baby cat.";
			case DOG -> "A baby wolf puppy.";
			case DRAGON -> "A tiny ender dragon, flapping its wings.";
			case CUSTOM -> "A skin or picture of your choice, picked below.";
		}, new String[]{"Cat", "Dog", "Dragon", "Custom"}, c.pet.ordinal(), i -> c.pet = kinds[i]);
		if (c.pet == Config.PetKind.CUSTOM) {
			List<dev.zenith.feature.Pets.Choice> choices = dev.zenith.feature.Pets.choices();
			String current = dev.zenith.feature.Pets.currentName();
			y = choiceRow(g, x, y, w, "petimg", "Skin or picture", choices.isEmpty()
							? "None yet. Put a skin (a 64×64 skin PNG) or any picture in .minecraft/zenith/pets, or add it to the shared pets list."
							: "Click to go through them; right-click to go back. " + choices.size() + " to pick from.",
					choices.isEmpty() ? "None" : current, step -> dev.zenith.feature.Pets.cycle(step));
			y = buttonRow(g, x, y, w, "petfolder", "Pets folder", "Skins and pictures in .minecraft/zenith/pets, plus " + dev.zenith.feature.Pets.sharedStatus() + ".",
					"Open folder", dev.zenith.feature.Pets::openFolder);
			y = buttonRow(g, x, y, w, "petreload", "Reload pets", "Looks in the folder and the shared list again.", "Reload", dev.zenith.feature.Pets::reload);
		}
		y = stringRow(g, x, y, w, "petname", "Name", "A name shown over your pet. Leave it empty for none.", () -> c.petName, v -> c.petName = v, 24, "Name your pet…");
		y = sliderRow(g, x, y, w, "petsize", "Size", "How big your pet is.", c.petSize, 50, 200, "%", v -> c.petSize = v);
		return y;
	}

	private int autoWPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "aw", "Auto W", "Runs /allchat and says W when the server announces a live booster, like \"Steve just activated a live booster that gives Magic Find Booster\".",
				c.autoWEnabled, v -> c.autoWEnabled = v);
		y = stringRow(g, x, y, w, "awmsg", "Message", "What's said, unless Random W is on.", () -> c.autoWMessage, v -> c.autoWMessage = v, 100, "W");
		y = toggleRow(g, x, y, w, "awrandom", "Random W", "One to three Ws in random capitals with up to three \"!\" (like \"wW!!\"), or one of your own messages below.", c.autoWRandom, v -> c.autoWRandom = v);
		if (c.autoWRandom) {
			if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.autoWRandomMessages.size(); i++) y = listTextRow(g, x, y, w, "awown" + i, c.autoWRandomMessages, i, "W booster!");
			y = buttonRow(g, x, y, w, "awownadd", "Add a message", "Your own message for Random W to pick from.", "Add", () -> c.autoWRandomMessages.add(""));
			y = toggleRow(g, x, y, w, "awonce", "Send your message once", "With your own messages, send just one each time, even when Times to send is more than 1.", c.autoWRandomOnce, v -> c.autoWRandomOnce = v);
		}
		y = sliderRow(g, x, y, w, "awrep", "Times to send", "How many times the message is sent, a second apart.", c.autoWRepeat, 1, 10, "×", v -> c.autoWRepeat = v);
		y = toggleRow(g, x, y, w, "awown2", "Your own boosters", "Also say it when you're the one who activated the booster.", c.autoWOwn, v -> c.autoWOwn = v);
		y = section(g, x, y, "Boosters");
		for (dev.zenith.feature.AutoW.Kind k : dev.zenith.feature.AutoW.Kind.values()) {
			String id = k.name();
			y = toggleRow(g, x, y, w, "awk" + id, k.title, k == dev.zenith.feature.AutoW.Kind.OTHER ? "Any booster that isn't one of the kinds above." : "Say W for " + k.title + " boosters.",
					c.autoWKinds.contains(id), v -> {
						if (v) c.autoWKinds.add(id);
						else c.autoWKinds.remove(id);
					});
		}
		return y;
	}

	private int autoGgPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "gg", "Auto GG", "Runs /allchat and says your message when the server announces a rare drop, like \"WOW! [MVP+] Steve found a Warden Heart from the Atoned Horror!\"",
				c.autoGgEnabled, v -> c.autoGgEnabled = v);
		y = stringRow(g, x, y, w, "ggmsg", "Message", "What's said for any drop without its own message below.", () -> c.autoGgMessage, v -> c.autoGgMessage = v, 100, "GG!");
		y = toggleRow(g, x, y, w, "ggrandom", "Random GG", "Says gg with random capitals and 1 to 5 \"!\" (like \"gG!!!\") instead of the message above. Drops with their own message below keep it.", c.autoGgRandom, v -> c.autoGgRandom = v);
		if (c.autoGgRandom) {
			y = noteRow(g, x, y, w, "Random GG picks one of these each time. With none, it says gg with random capitals.");
			if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.autoGgRandomMessages.size(); i++) y = listTextRow(g, x, y, w, "ggown" + i, c.autoGgRandomMessages, i, "GG, nice drop!");
			y = buttonRow(g, x, y, w, "ggownadd", "Add a message", "Another message for Random GG to pick from.", "Add", () -> c.autoGgRandomMessages.add(""));
			y = toggleRow(g, x, y, w, "ggonce", "Send your message once", "With your own messages, send just one each time, even when Times to send is more than 1.", c.autoGgRandomOnce, v -> c.autoGgRandomOnce = v);
		}
		y = stringRow(g, x, y, w, "ggsuper", "Super rare drops", "Always just \"GG!\" for these, whatever else is set. Separate them with commas.", () -> c.autoGgSuperRare, v -> c.autoGgSuperRare = v, 300, "Necron's Handle, [Lvl 100] Phoenix");
		y = stringRow(g, x, y, w, "ggnever", "Never GG", "Announcements with any of these in them never get a GG: an item, a player, a mob. Separate them with commas.", () -> c.autoGgNever, v -> c.autoGgNever = v, 300, "Enchanted Book, SomePlayer");
		y = sliderRow(g, x, y, w, "ggrep", "Times to send", "How many times the message is sent, a second apart.", c.autoGgRepeat, 1, 10, "×", v -> c.autoGgRepeat = v);
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "ggparty", "Drop celebration", "Fireworks and confetti on your screen when Auto GG answers a super rare drop.", c.dropCelebration, v -> c.dropCelebration = v);
		if (c.dropCelebration) y = toggleRow(g, x, y, w, "ggpartyall", "Celebrate every drop", "Fireworks and confetti for every drop Auto GG answers, advent presents included, not only super rare ones.", c.dropCelebrationAll, v -> c.dropCelebrationAll = v);
		y = toggleRow(g, x, y, w, "meowgg", "Meow mode", "Celebrations, high fives, hugs and Zenith's other built-in sounds meow (Minecraft's cat sound) instead, and fireworks burst into cat faces. Sound pickers also have a Meow choice of their own.", c.meowMode, v -> c.meowMode = v);
		y = buttonRow(g, x, y, w, "meowggtry", "Try the celebration", "Plays the drop celebration now, as it looks with your settings.", "Play", dev.zenith.ui.Celebration::start);
		y = toggleRow(g, x, y, w, "ggadvent", "Advent calendar presents", "Also say it when someone opens an advent calendar present (\"❄ ADVENT CALENDAR ❄ … opened a present and found …\").", c.autoGgAdvent, v -> c.autoGgAdvent = v);
		if (c.autoGgAdvent) {
			y = toggleRow(g, x, y, w, "ggadvref", "Skip refined items", "No GG for presents with \"refined\" in the name; they aren't rare.", c.autoGgAdventSkipRefined, v -> c.autoGgAdventSkipRefined = v);
			y = toggleRow(g, x, y, w, "ggadvcommon", "Skip common presents", "No GG for Golden Eye, Ritual Residue, Goop, Flawless Amethyst, Crypt Cache (under 32), Frozen Fragment (under 24), Warden Catalyst (under 16), Void Fragments (16 or fewer), Bits (under 10,000) and Gems (under 1,000).", c.autoGgAdventSkipCommon, v -> c.autoGgAdventSkipCommon = v);
		}
		y = toggleRow(g, x, y, w, "ggstaff", "Staff drops too", "Also say it for rare drops found by [ADMIN], [MANAGER] and [OWNER] players (skipped otherwise).", c.autoGgStaffDrops, v -> c.autoGgStaffDrops = v);
		if (c.autoGgAdvent) y = toggleRow(g, x, y, w, "ggstaffadv", "Staff presents too", "Also say it for advent presents opened by [ADMIN], [MANAGER] and [OWNER] players.", c.autoGgStaffPresents, v -> c.autoGgStaffPresents = v);
		y = toggleRow(g, x, y, w, "ggown", "Your own drops", "Also say it when the drop is yours, whatever your rank (staff drops are skipped otherwise).", c.autoGgOwn, v -> c.autoGgOwn = v);
		y = section(g, x, y, "Message for each drop");
		List<Config.GgRule> rules = c.autoGgRules;
		if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < rules.size(); i++) y = ruleRow(g, x, y, w, i, rules.get(i));
		y = buttonRow(g, x, y, w, "ggadd", "Add a drop", "A drop whose name holds the text you give gets its own message. Part of a name is enough: \"heart\" matches Warden Heart.",
				"Add", () -> rules.add(new Config.GgRule("", "GG!")));
		return y;
	}

	/** One editable line of a list of messages, with a remove button. */
	private int listTextRow(GuiGraphicsExtractor g, int x, int y, int w, String id, List<String> list, int index, String hint) {
		if (folded()) return y;
		int h = 30, del = 18;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		textBox(g, id, x + 10, y + 7, w - 20 - del - 6, field(() -> index < list.size() ? list.get(index) : "", v -> {
			if (index < list.size()) list.set(index, v);
		}, 256), hint, id);
		removeButton(g, x + w - 10 - del, y + 7, () -> {
			if (index < list.size()) list.remove(index);
		});
		return y + h + GAP;
	}

	/** One Auto GG rule: the drop's name, its message, and a remove button. */
	private int ruleRow(GuiGraphicsExtractor g, int x, int y, int w, int index, Config.GgRule rule) {
		if (folded()) return y;
		int h = 30;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		int del = 18, gap = 6, boxW = (w - 24 - del - gap * 2) / 2;
		textBox(g, "rulem" + index, x + 10, y + 7, boxW, field(() -> rule.match, v -> rule.match = v, 40), "Drop name…", "rulem" + index);
		textBox(g, "rulemsg" + index, x + 10 + boxW + gap, y + 7, boxW, field(() -> rule.message, v -> rule.message = v, 100), "Message…", "rulemsg" + index);
		int dx = x + w - 10 - del;
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, dx, y + 7, del, 16);
		Draw.round(g, dx, y + 7, del, 16, 4, over ? 0x40F87171 : Theme.FIELD);
		Draw.textCentered(g, font, "×", dx + del / 2, y + 11, over ? Theme.BAD : Theme.MUTED);
		hits.add(new Hit(dx, y + 7, del, 16, true, b -> Config.get().autoGgRules.remove(rule)));
		return y + h + GAP;
	}

	private static final String[] STORAGE_THEMES;

	static {
		Config.MenuTheme[] all = Config.MenuTheme.values();
		STORAGE_THEMES = new String[all.length + 2];
		STORAGE_THEMES[0] = "MENU";
		STORAGE_THEMES[1] = "CLEAR";
		for (int i = 0; i < all.length; i++) STORAGE_THEMES[i + 2] = all[i].name();
	}

	private static String storageThemeLabel(String v) {
		if (v == null || v.equals("MENU")) return "Match menu";
		if (v.equals("CLEAR")) return "Clear";
		if (v.equals("NONE")) return "No theme";
		String s = v.replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	/** Which list the storage colors picker has open: -1 none, 0 themes. */
	private int storageDrop = -1;

	/** The storage colors, picked like the menu theme: Match menu, Clear, or a theme from the list (with swatches). */
	private int storageThemePicker(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		if (hidden("Colors", "storage theme clear match menu no theme vanilla colors")) return y;
		y = heading(g, x, y);
		String cur = c.storageTheme == null ? "MENU" : c.storageTheme;
		boolean themed = !cur.equals("NONE") && !cur.equals("CLEAR");
		String[] labels = {"No theme", "Clear", themed ? storageThemeLabel(cur).split(" \\(")[0] + " ▾" : "Themes ▾"};
		boolean[] active = {cur.equals("NONE"), cur.equals("CLEAR"), themed};
		int gap = 6, cw = (w - gap * 2) / 3, h = 24;
		for (int i = 0; i < 3; i++) {
			int cx = x + i * (cw + gap);
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, y, cw, h);
			Draw.round(g, cx, y, cw, h, 6, over || i == 2 && storageDrop == 0 ? Theme.CARD_HOVER : Theme.CARD);
			if (active[i]) Draw.roundOutline(g, cx, y, cw, h, 6, Theme.accent(cx, y));
			Draw.textCentered(g, font, Draw.fit(font, labels[i], cw - 10), cx + cw / 2, y + 8, active[i] ? Theme.TEXT : Theme.MUTED);
			int idx = i;
			hits.add(new Hit(cx, y, cw, h, true, b -> {
				if (idx == 0) { c.storageTheme = "NONE"; storageDrop = -1; }
				else if (idx == 1) { c.storageTheme = "CLEAR"; storageDrop = -1; }
				else storageDrop = storageDrop == 0 ? -1 : 0;
			}));
		}
		y += h + GAP;
		if (storageDrop == 0) {
			// "Match menu" first, then every theme.
			MenuTheme[] themes = MenuTheme.values();
			int n = themes.length + 1;
			int cols = 2, rh = 22, lw = (w - gap) / cols;
			int rows = (n + cols - 1) / cols;
			Draw.round(g, x, y - 2, w, rows * (rh + 4) + 6, 6, Theme.CARD);
			for (int i = 0; i < n; i++) {
				boolean match = i == 0;
				MenuTheme t = match ? Theme.current() : themes[i - 1];
				String value = match ? "MENU" : t.name();
				int ix = x + 4 + (i % cols) * lw, iy = y + 2 + (i / cols) * (rh + 4), iw = lw - 8;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, ix, iy, iw, rh);
				boolean picked = cur.equals(value);
				// The swatch is the theme's own panel color and accent, so you can see how it looks.
				int[] col = Theme.colorsFor(t);
				Draw.round(g, ix, iy, iw, rh, 5, over ? col[4] : col[3]);
				int[] sw = Theme.sample(t);
				for (int k = 0; k < 14; k += 2) Draw.rect(g, ix + 6 + k, iy + 7, 2, 8, Anim.lerpColor(sw[0], sw[1], k / 14f));
				Draw.text(g, font, match ? "Match menu" : themeName(t), ix + 26, iy + 7, picked ? col[8] : col[9]);
				if (picked) Draw.roundOutline(g, ix, iy, iw, rh, 5, Theme.accentFor(t, ix, iy));
				if (over) tooltip = match ? "Uses whatever theme the menu uses, and changes with it." : themeBlurb(t);
				hits.add(new Hit(ix, iy, iw, rh, true, b -> {
					c.storageTheme = value;
					storageDrop = -1;
				}));
			}
			y += rows * (rh + 4) + 6;
		}
		if (cur.equals("NONE")) y = sliderRow(g, x, y, w, "stdark", "Darkness", "How dark No theme is: 0% is a dark mode pack's grays, 100% is pure black. The slot lines stay visible either way.",
				c.storageNoneDark, 0, 100, "%", v -> c.storageNoneDark = v);
		return noteRow(g, x, y, w, cur.equals("NONE") ? "No theme: Minecraft's own chest look in dark grays, like a dark mode resource pack, with no effects. The opacity sliders still work." : cur.equals("CLEAR") ? "Clear: frames and text only, the game shows through." : cur.equals("MENU") ? "Uses whatever theme the menu uses." : themeBlurb(MenuTheme.valueOf(cur)));
	}

	private int jokesPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Pirate token");
		y = toggleRow(g, x, y, w, "pirate", "Pirate token", "Every mob you kill has a 1 in 137,500 chance to find a pirate token: a gold coin bursts onto your screen in a beam of light with a fanfare, and a line in chat. Only you see it.", c.pirateToken, v -> c.pirateToken = v);
		y = toggleRow(g, x, y, w, "pirateanim", "Reveal animation", "The fan-made reveal animation with its own sound (downloads once, about 12 MB). Off uses Zenith's drawn coin and fanfare. Fan content, not official and not endorsed by Epic.", c.pirateTokenAnimation, v -> c.pirateTokenAnimation = v);
		if (c.pirateToken) {
			int cur = 0;
			for (int i = 0; i < dev.zenith.feature.fun.PirateToken.BOOSTS.length; i++) if (dev.zenith.feature.fun.PirateToken.BOOSTS[i] == c.pirateBoost) cur = i;
			final int at = cur;
			y = choiceRow(g, x, y, w, "pirateboost", "Your own dev hour", "Boosts your pirate token chance, for you only. Finds with a boost on are just for fun: they don't unlock the pirate collectibles or count on the leaderboard.",
					(c.pirateBoost <= 1 ? "Off" : c.pirateBoost + "x") + "  (1 in " + String.format("%,d", dev.zenith.feature.fun.PirateToken.odds()) + ")",
					step -> c.pirateBoost = dev.zenith.feature.fun.PirateToken.BOOSTS[Math.floorMod(at + step, dev.zenith.feature.fun.PirateToken.BOOSTS.length)]);
		}
		y = buttonRow(g, x, y, w, "piratetry", "Preview", "Plays the pirate token over the game. Esc goes back to the menu.", "Preview",
				() -> minecraft.setScreen(new FunPreviewScreen(this, () -> dev.zenith.feature.fun.PirateToken.find(), dev.zenith.feature.fun.PirateToken::stop)));
		y = section(g, x, y, "Jumpscares");
		y = toggleRow(g, x, y, w, "scares", "Jumpscares", "Every second there's a small chance a mob's face lunges at your screen with its scream. Only you see and hear it.", c.jumpscares, v -> c.jumpscares = v);
		if (c.jumpscares) {
			y = sliderRow(g, x, y, w, "scareodds", "Chance each second", "1 in this many, each second. 10,000 is about once every three hours of play; 100 is about once every two minutes.",
					c.jumpscareOdds, 100, 100_000, v -> "1 in " + String.format("%,d", v), v -> c.jumpscareOdds = v);
			y = toggleRow(g, x, y, w, "scarecreeper", "Creeper", "Hisses, flashes and blows up in your face.", c.scareCreeper, v -> c.scareCreeper = v);
			y = toggleRow(g, x, y, w, "scareender", "Enderman", "Stares and screams.", c.scareEnderman, v -> c.scareEnderman = v);
			y = toggleRow(g, x, y, w, "scareghast", "Ghast", "Screams with its mouth open.", c.scareGhast, v -> c.scareGhast = v);
			y = toggleRow(g, x, y, w, "scarewarden", "Warden", "Roars, then the sonic boom.", c.scareWarden, v -> c.scareWarden = v);
			y = toggleRow(g, x, y, w, "scarespider", "Spider", "Red eyes and hissing.", c.scareSpider, v -> c.scareSpider = v);
		}
		y = buttonRow(g, x, y, w, "scaretry", "Try one", "Plays a random jumpscare over the game (from those switched on). Esc goes back to the menu.", "Scare me",
				() -> minecraft.setScreen(new FunPreviewScreen(this, () -> dev.zenith.feature.fun.Jumpscare.scare(null), dev.zenith.feature.fun.Jumpscare::stop)));
		return funSections(g, x, y, w);
	}

	private int itemsPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Rarity marks");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "rarity", "Rarity marks", "Marks each item in the color of its rarity (from its lore).", c.rarityMarks, v -> c.rarityMarks = v);
		if (c.rarityMarks) {
			y = toggleRow(g, x, y, w, "rarline", "Line", "A short accent along the bottom of the slot.", c.rarityLine, v -> c.rarityLine = v);
			y = toggleRow(g, x, y, w, "rarglow", "Glow", "A soft glow rising from the bottom of the slot.", c.rarityGlow, v -> c.rarityGlow = v);
			y = toggleRow(g, x, y, w, "rarbox", "Box", "A box around the whole slot.", c.rarityBox, v -> c.rarityBox = v);
			if (c.rarityBox) y = sliderRow(g, x, y, w, "rarboxop", "Box opacity", "How strong the box is.", c.rarityBoxOpacity, 10, 100, "%", v -> c.rarityBoxOpacity = v);
			y = toggleRow(g, x, y, w, "rarfill", "Fill", "The slot filled with the rarity color, behind the item.", c.rarityFill, v -> c.rarityFill = v);
			if (c.rarityFill) y = sliderRow(g, x, y, w, "rarfillop", "Fill opacity", "How strong the fill is.", c.rarityFillOpacity, 5, 80, "%", v -> c.rarityFillOpacity = v);
			y = toggleRow(g, x, y, w, "rarhot", "On the hotbar", "", c.rarityHotbar, v -> c.rarityHotbar = v);
			y = toggleRow(g, x, y, w, "rarscr", "In inventories and chests", "", c.rarityScreens, v -> c.rarityScreens = v);
			y = toggleRow(g, x, y, w, "rarsto", "In the storage view", "", c.rarityStorage, v -> c.rarityStorage = v);
			y = toggleRow(g, x, y, w, "rarprev", "In the inventory preview", "", c.rarityPreview, v -> c.rarityPreview = v);
		}
		y = section(g, x, y, "Damage numbers");
		y = toggleRow(g, x, y, w, "dmg", "Damage numbers", "Changes the floating damage numbers, only on your screen.", c.damageNumbers, v -> c.damageNumbers = v);
		if (c.damageNumbers) {
			var modes = dev.zenith.feature.DamageNumbers.Mode.values();
			y = segmentRow(g, x, y, w, "dmgmode", "Show", switch (c.damageMode) {
				case COMPACT -> "Shortened, like 8.49M.";
				case FULL -> "The full number.";
				case HIDE -> "No damage numbers at all.";
			}, new String[]{"Short", "Full", "Hide"}, c.damageMode.ordinal(), i -> c.damageMode = modes[i]);
			if (c.damageMode != dev.zenith.feature.DamageNumbers.Mode.HIDE) {
				y = toggleRow(g, x, y, w, "dmgcrit", "Crits only", "Hide plain and ability hits, keep crits.", c.damageCritsOnly, v -> c.damageCritsOnly = v);
				var cols = dev.zenith.feature.DamageNumbers.Colors.values();
				y = segmentRow(g, x, y, w, "dmgcol", "Colors", switch (c.damageColors) {
					case SERVER -> "The server's own colors.";
					case SOLID -> "One color, picked below.";
					case RAINBOW -> "A rainbow across each number.";
					case THEME -> "A flowing theme gradient, picked below.";
				}, new String[]{"Server", "Color", "Rainbow", "Theme"}, c.damageColors.ordinal(), i -> c.damageColors = cols[i]);
				if (c.damageColors == dev.zenith.feature.DamageNumbers.Colors.SOLID)
					y = colorRow(g, x, y, w, "dmgcolor", "Color", "The damage numbers' color.", Theme.SWATCHES, c.damageColor | 0xFF000000, v -> c.damageColor = v & 0xFFFFFF);
				if (c.damageColors == dev.zenith.feature.DamageNumbers.Colors.THEME) {
					var themes = Config.ArrayTheme.values();
					y = choiceRow(g, x, y, w, "dmgtheme", "Theme", "Which gradient.", c.damageTheme.name().charAt(0) + c.damageTheme.name().substring(1).toLowerCase(java.util.Locale.ROOT),
							step -> c.damageTheme = themes[Math.floorMod(c.damageTheme.ordinal() + step, themes.length)]);
				}
				if (c.damageColors == dev.zenith.feature.DamageNumbers.Colors.RAINBOW || c.damageColors == dev.zenith.feature.DamageNumbers.Colors.THEME) {
					y = toggleRow(g, x, y, w, "dmganim", "Moving colors", "The colors flow along each number.", c.damageAnimated, v -> c.damageAnimated = v);
					if (c.damageAnimated) y = sliderRow(g, x, y, w, "dmgspeed", "Speed", "How fast the colors move.", c.damageSpeed, 1, 10, "", v -> c.damageSpeed = v);
				}
			}
		}
		return y;
	}

	private int storagePage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Storage");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "stprev", "Storage preview", "Remembers each storage page when you open it, then shows its items when you hover that page in the Storage menu.", c.storagePreview, v -> c.storagePreview = v);
		if (c.storagePreview) {
			y = toggleRow(g, x, y, w, "stover", "Storage overview", "Replaces the Storage menu and its pages with one view of every page as a card, your inventory under them. Click a card to open that page.", c.storageOverview, v -> c.storageOverview = v);
			y = segmentRow(g, x, y, w, "stauto", "Check every page", "When Storage opens, Zenith quickly opens your ender chest and each page in turn so every card is up to date (no more empty pages after switching profiles), then brings you back. Press Esc to stop it.",
					new String[]{"Off", "First open", "Every open"}, c.storageAutoCheck, i -> c.storageAutoCheck = i);
			if (c.storageAutoCheck != 0) y = sliderRow(g, x, y, w, "stautodelay", "Time on each page", "How long each page stays open once its items have arrived. Lower is faster; raise it if pages come up empty.",
					c.storageCheckDelay, 0, 500, v -> v + "ms", v -> c.storageCheckDelay = v / 10 * 10);
			y = toggleRow(g, x, y, w, "stcap", "Remember pages", "Keeps a copy of each page you open (saved between restarts), so previews and search know what's in it.", c.storageCapture, v -> c.storageCapture = v);
			y = sliderRow(g, x, y, w, "stdelay", "Preview delay", "How long to hover a page before its preview shows.", c.storageDelay, 0, 800, " ms", v -> c.storageDelay = v);
			y = toggleRow(g, x, y, w, "stcounts", "Stack sizes", "Show item counts in previews.", c.storageCounts, v -> c.storageCounts = v);
			y = buttonRow(g, x, y, w, "stplace", "Preview position", "Drag the hover preview where you want it. Right-click it to put it back.", "Move", () -> minecraft.setScreen(new dev.zenith.storage.PreviewPlacementScreen(this)));
			y = section(g, x, y, "Look");
			y = storageThemePicker(g, x, y, w);
			y = toggleRow(g, x, y, w, "stdeco", "Theme decorations", "The theme's moving decorations (snow, petals, embers, stars...) on the storage panel, as in the menu.", c.storageDecorations, v -> c.storageDecorations = v);
			y = sliderRow(g, x, y, w, "stpanel", "Panel opacity", "How solid the storage panel is.", c.storagePanelOpacity, 0, 100, "%", v -> c.storagePanelOpacity = v);
			y = sliderRow(g, x, y, w, "stback", "Backdrop", "How much the world behind the storage view darkens. Zero is clear.", (int) Math.round(c.storageOpacity), 0, 100, "%", v -> c.storageOpacity = v);
			y = toggleRow(g, x, y, w, "stakali", "Theme clip", "With the Firestarter or Elysia colors, the theme's animated clip plays behind the storage panel (downloaded once, like the menu's).", c.storageAkali, v -> c.storageAkali = v);
			y = toggleRow(g, x, y, w, "strarity", "Rarity marks", "Rarity marks on items in the storage view (styles are on the Rarity Marks page).", c.rarityStorage, v -> c.rarityStorage = v);
			y = section(g, x, y, "Search");
			y = toggleRow(g, x, y, w, "stsearch", "Search box", "A search box in the storage view that rings matching items, and the pages they're on.", c.storageSearch, v -> c.storageSearch = v);
			y = toggleRow(g, x, y, w, "stsearchinv", "Search your inventory too", "Matches in your inventory light up as well.", c.storageSearchInventory, v -> c.storageSearchInventory = v);
			y = toggleRow(g, x, y, w, "stunsearched", "Mark unopened pages", "Pages Zenith hasn't seen yet are marked, since they can't be searched.", c.storageMarkUnsearched, v -> c.storageMarkUnsearched = v);
		}
		y = section(g, x, y, "Inventory preview");
		y = toggleRow(g, x, y, w, "invprev", "Inventory preview", "Your inventory's items on screen, in a grid you can move in Edit HUD.", c.invPreview, v -> c.invPreview = v);
		if (c.invPreview) {
			y = toggleRow(g, x, y, w, "invprevhot", "Include hotbar", "Show the nine hotbar slots too.", c.invPreviewHotbar, v -> c.invPreviewHotbar = v);
			y = sliderRow(g, x, y, w, "invprevop", "Background", "How dark the panel behind the grid is. Zero is clear.", (int) Math.round(c.invPreviewOpacity * 100), 0, 80, "%", v -> c.invPreviewOpacity = v / 100.0);
		}
		return y;
	}

	private int adventPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Quest tracker");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "advon", "Advent quest tracker", "Reads each present's quests when you open the advent calendar, then counts your kills (mobs you hurt that die near you) and boss kills from their DOWN! message. Opening the calendar again puts the server's exact numbers back.", c.adventTracker, v -> c.adventTracker = v);
		if (!c.adventTracker) return y;
		y = toggleRow(g, x, y, w, "advhud", "Show on screen", "A list of the quests you're tracking. Move it in Edit HUD.", c.adventHud, v -> c.adventHud = v);
		y = toggleRow(g, x, y, w, "advsync", "Keep numbers exact", "Quietly checks /advent in the background (it never opens on screen) and puts the server's exact numbers back, so kills a Hyperion or Death Bow blast missed still count. Checks a few seconds after you kill something and every so often, even mid-fight, but never while a menu of yours is open.", c.adventSync, v -> c.adventSync = v);
		if (c.adventSync) y = sliderRow(g, x, y, w, "advsyncs", "Check every", "Seconds between background checks when you haven't killed anything.", c.adventSyncSecs, 15, 300, "s", v -> c.adventSyncSecs = v);
		y = toggleRow(g, x, y, w, "advhidedone", "Hide finished presents", "Presents whose quests are all done (or that you've claimed) leave the list.", c.adventHideDone, v -> c.adventHideDone = v);
		y = toggleRow(g, x, y, w, "advhideq", "Hide finished quests", "Only quests still to do are listed.", c.adventHideDoneQuests, v -> c.adventHideDoneQuests = v);
		y = toggleRow(g, x, y, w, "advtoast", "Pop-up when a quest is done", "\"❄ Advent quest complete: Zealot kills (Day 4)\" when a quest reaches its goal.", c.adventToasts, v -> c.adventToasts = v);
		y = toggleRow(g, x, y, w, "advconfetti", "Confetti when a quest is done", "Confetti falls over the screen (with a little chime) when a quest reaches its goal.", c.adventConfetti, v -> c.adventConfetti = v);
		y = section(g, x, y, "Presents");
		var all = dev.zenith.feature.Advent.presents();
		if (all.isEmpty()) {
			y = noteRow(g, x, y, w, "Nothing read yet. Open the advent calendar on DragSim and your presents' quests show up here.");
		} else {
			y = noteRow(g, x, y, w, "Turn off the ones you don't want on screen.");
			for (var p : all.values()) {
				StringBuilder d = new StringBuilder();
				if (p.claimed) d.append("Claimed. ");
				for (var q : p.quests) d.append(q.name).append(" ").append(q.cur).append("/").append(q.target).append(q.done() ? " ✔" : "").append(" · ");
				String desc = d.length() > 3 && d.toString().endsWith(" · ") ? d.substring(0, d.length() - 3) : d.toString();
				String key = p.key;
				y = toggleRow(g, x, y, w, "advp" + key, dev.zenith.feature.Advent.menuLabel(p) + (p.done() ? " ✔" : ""), desc, !c.adventHidden.contains(key), v -> {
					if (v) c.adventHidden.remove(key);
					else if (!c.adventHidden.contains(key)) c.adventHidden.add(key);
				});
			}
			y = buttonRow(g, x, y, w, "advclear", "Forget presents", "Clears what Zenith has read. Open the calendar to read them again.", "Clear", dev.zenith.feature.Advent::clear);
		}
		y = section(g, x, y, "Advanced");
		y = stringRow(g, x, y, w, "advrunend", "Dungeon run finished text", "Chat text that means a dungeon run is done, for \"Dungeon runs completed\" quests. Separate several with commas.",
				() -> c.adventRunEnd, v -> c.adventRunEnd = v, 200, "Dungeon Cleared!");
		y = toggleRow(g, x, y, w, "advdebug", "Debug", "Says in chat each kill Zenith counts (or why not), to check the tracking.", c.adventDebug, v -> c.adventDebug = v);
		return y;
	}

	private int chatToolsPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Emojis");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "emoji", "Emoji autocomplete", "Type : and two letters (like :so) for a list of emojis with previews; Tab or Enter picks one. A full name like :sob: turns into the emoji in the chat box. "
				+ Emojis.count() + " emojis.", c.emojiEnabled, v -> c.emojiEnabled = v);
		y = section(g, x, y, "Chat filter");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "cfilter", "Chat filter", "Hides chat lines that contain any phrase below. Paste part of a message you never want to see; capitals and colors don't matter.", c.chatFilterOn, v -> c.chatFilterOn = v);
		if (c.chatFilterOn) {
			y = toggleRow(g, x, y, w, "cfiltplayers", "Never hide players' messages", "Only hides what the server says, like drop messages. A player who mentions a filtered phrase in chat, party or a private message still shows.", c.chatFilterSkipPlayers, v -> c.chatFilterSkipPlayers = v);
			if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.chatFilters.size(); i++) y = listTextRow(g, x, y, w, "cfilt" + i, c.chatFilters, i, "Paste a message or part of one…");
			y = buttonRow(g, x, y, w, "cfiltadd", "Add a phrase", "Another phrase to hide. " + c.chatFilters.size() + " so far.", "Add", () -> c.chatFilters.add(""));
		}
		y = section(g, x, y, "Gradient names");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "gradnames", "Animate gradient names", "Names the server sends in a gradient flow along their own colors in chat. Only colors change, so nothing grows or glitches.", c.gradientNames, v -> c.gradientNames = v);
		if (c.gradientNames) {
			y = sliderRow(g, x, y, w, "gradspeed", "Gradient speed", "How fast gradient names flow.", c.gradientSpeed, 1, 10, "", v -> c.gradientSpeed = v);
			y = segmentRow(g, x, y, w, "graddir", "Gradient direction", "Which way gradient names flow.", new String[]{"Left to right", "Right to left"}, c.gradientReverse ? 1 : 0, i -> c.gradientReverse = i == 1);
		}
		y = section(g, x, y, "Custom names");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "cnames", "Custom names", "Chosen players show with a custom name in an animated rainbow, in chat, the tab list and name tags, for everyone with Zenith. The list is a file on GitHub.",
				c.customNamesEnabled, v -> c.customNamesEnabled = v);
		y = sliderRow(g, x, y, w, "cnspeed", "Rainbow speed", "How fast the rainbow flows along custom names.", c.customNameSpeed, 1, 10, "", v -> c.customNameSpeed = v);
		y = segmentRow(g, x, y, w, "rainbowdir", "Rainbow direction", "Which way the rainbow flows along custom names.", new String[]{"Left to right", "Right to left"}, c.rainbowReverse ? 1 : 0, i -> c.rainbowReverse = i == 1);
		y = toggleRow(g, x, y, w, "cnrank", "Rainbow over rank", "Paint the rank in front of a custom name ([DRAGON], [MVP+]) in the rainbow too.", c.rainbowRank, v -> c.rainbowRank = v);
		y = buttonRow(g, x, y, w, "cnreload", "Name list", CustomNames.status() + ".", "Reload", CustomNames::fetch);
		y = stringRow(g, x, y, w, "cnurl", "List address", "Leave empty to use the address built into Zenith. Only change this to test a different list.",
				() -> c.dataUrl, v -> c.dataUrl = v, 200, CustomNames.DEFAULT_URL);
		y = section(g, x, y, "Fake messages");
		nextNew = pageFresh;
		int n = c.fakeTemplates.size();
		y = buttonRow(g, x, y, w, "fake", "Fake messages", "Chat lines only you can see, with & color codes. /fake <message>, or the editor for colors and templates (" + n + " saved).",
				"Open editor", () -> minecraft.setScreen(new FakeScreen(this)));
		return y;
	}

	private int visualGeneralPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Hide armor");
		y = segmentRow(g, x, y, w, "harmor", "Hide armor", switch (c.hideArmor) {
			case OFF -> "Armor shows normally.";
			case ME -> "Only your armor is hidden (third person and your inventory). Only on your screen.";
			case OTHERS -> "Everyone else's armor is hidden; yours shows. Only on your screen.";
			case EVERYONE -> "Everyone's armor is hidden, yours included. Only on your screen.";
		}, new String[]{"Off", "Only me", "Others", "Everyone"}, c.hideArmor.ordinal(), i -> c.hideArmor = Config.ArmorHide.values()[i]);
		if (c.hideArmor != Config.ArmorHide.OFF) {
			y = toggleRow(g, x, y, w, "hhelm", "Hide helmet", "Also hides heads and blocks worn on the head.", c.hideHelmet, v -> c.hideHelmet = v);
			y = toggleRow(g, x, y, w, "hchest", "Hide chestplate", "Capes that match your armor still use it.", c.hideChestplate, v -> c.hideChestplate = v);
			y = toggleRow(g, x, y, w, "hlegs", "Hide leggings", "", c.hideLeggings, v -> c.hideLeggings = v);
			y = toggleRow(g, x, y, w, "hboots", "Hide boots", "", c.hideBoots, v -> c.hideBoots = v);
		}
		y = section(g, x, y, "Discord");
		y = toggleRow(g, x, y, w, "discordrpc", "Discord activity", "Tells the Discord app you're playing Minecraft, even when it doesn't spot the game by itself. That also lets Discord offer the game for Go Live.", c.discordPresence, v -> c.discordPresence = v);
		if (c.discordPresence) y = toggleRow(g, x, y, w, "discordsrv", "Show DragSim in activity", "Shows Playing on DragSim under the game name when you're on DragSim; other servers show as Multiplayer.", c.discordShowServer, v -> c.discordShowServer = v);
		y = section(g, x, y, "Enchantment outlines");
		y = toggleRow(g, x, y, w, "glintench", "Shine counts as enchanted", "Items that shine count as enchanted for resource packs, even with no enchantments on them (SkyBlock items often shine without any). Lets enchantment outline packs outline them.", c.glintCountsEnchanted, v -> c.glintCountsEnchanted = v);
		y = toggleRow(g, x, y, w, "enchoutline", "Outlines", "Shows the outline from an enchantment outline pack made for Zenith (like the Nebula packs). Off hides it.", c.enchantOutlines, v -> c.enchantOutlines = v);
		if (c.enchantOutlines) {
			y = toggleRow(g, x, y, w, "outlinegear", "Only on gear", "Outlines only weapons, bows, drills and armor; everything else that shines doesn't get one.", c.outlineGearOnly, v -> c.outlineGearOnly = v);
			y = noteRow(g, x, y, w, "Something the server sends without a shine? Hold it and type /z glint to give it one (and its outline). /z glint again takes it off.");
			y = toggleRow(g, x, y, w, "outlinerainbow", "Rainbow", "Colors flow around the outline.", c.outlineRainbow, v -> c.outlineRainbow = v);
			if (!c.outlineRainbow) y = colorRow(g, x, y, w, "outlinecolor", "Outline color", "The outline's color.", ColorSetting.PALETTE, c.outlineColor, v -> c.outlineColor = v);
		}
		y = section(g, x, y, "Enchantment glint");
		y = toggleRow(g, x, y, w, "glinttint", "Color the glint", "Recolors the shine that sweeps over enchanted items, keeping its look from your resource pack. Off shows the pack's own.", c.glintTint, v -> c.glintTint = v);
		if (c.glintTint) {
			y = toggleRow(g, x, y, w, "glintmatch", "Match the outline", "The glint takes the enchantment outline's color (rainbow too).", c.glintMatchOutline, v -> c.glintMatchOutline = v);
			if (!c.glintMatchOutline) y = colorRow(g, x, y, w, "glintcolor", "Glint color", "The glint's color.", ColorSetting.PALETTE, c.glintColor, v -> c.glintColor = v);
		}
		y = sliderRow(g, x, y, w, "glintstrength", "Glint brightness", "How bright the glint is. Lower lets the outline and the item show through.", c.glintStrength, 0, 100, v -> v + "%", v -> c.glintStrength = v);
		y = sliderRow(g, x, y, w, "glintspeed", "Glint speed", "How fast (and so how often) the glint sweeps across.", c.glintSpeed, 0, 100, v -> v + "%", v -> c.glintSpeed = v);
		if (!Staff.is()) return y;
		y = section(g, x, y, "Anti-debuff");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "antidebuff", "Anti-debuff", "Takes the look of bad effects off your screen: no blindness or darkness fog closing in, no nausea wobble. The effects still apply; you just see clearly through them.", c.antiDebuff, v -> c.antiDebuff = v);
		if (c.antiDebuff) {
			y = toggleRow(g, x, y, w, "noblind", "No blindness", "No black fog from Blindness.", c.noBlindness, v -> c.noBlindness = v);
			y = toggleRow(g, x, y, w, "nodark", "No darkness", "No pulsing dark from Darkness.", c.noDarkness, v -> c.noDarkness = v);
			y = toggleRow(g, x, y, w, "nonausea", "No nausea", "No screen wobble from Nausea.", c.noNausea, v -> c.noNausea = v);
		}
		return y;
	}

	private int utilitiesPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Fire sale");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "firesale", "Auto fire sale", "Runs /firesale the instant the server announces \"⚔ FIRE SALE! Limited stock\".", c.firesaleAuto, v -> c.firesaleAuto = v);
		y = toggleRow(g, x, y, w, "firecursor", "Safe cursor", "When the fire sale menu opens, puts the mouse two slots above the gems emerald instead of on it.", c.firesaleCursor, v -> c.firesaleCursor = v);
		y = section(g, x, y, "Off-hand placement");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "offhand", "Disable off hand", "Your off hand does nothing: no placing blocks, no using items like books or food, no clicking blocks or mobs with it, and it never swings or dips on your screen, so it can't cut off your main hand's swing. Your main hand works as normal.",
				c.offhandBlock, v -> c.offhandBlock = v);
		y = keyRow(g, x, y, w, "offhandkey", "Toggle key", "Switch the off hand off or on in game.", Zenith.OFFHAND_KEY, false);
		y = section(g, x, y, "Waypoints");
		nextNew = pageFresh;
		y = noteRow(g, x, y, w, "/z waypoint <name> saves a waypoint where you stand, kept until you remove it (/z waypoint remove <name>, or /z waypoints clear). /z waypoints lists them.");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "portalwp", "Auto waypoint for Return Portal (Wormholes)", "Marks the wormholes' return portal with a waypoint as soon as its floating label is in sight, and keeps it while you're there.",
				c.portalWaypoint, v -> c.portalWaypoint = v);
		y = section(g, x, y, "Quick join");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "qj", "DragSim button", "A button on Minecraft's title screen, left of the main buttons, that joins " + QuickJoin.ADDRESS + " in one click.",
				c.quickJoinButton, v -> c.quickJoinButton = v);
		y = section(g, x, y, "Pet keybinds");
		nextNew = pageFresh;
		y = noteRow(g, x, y, w, "A key that summons a pet: it opens /pet, clicks the pet in that slot (counting across pages) and closes the menu. A pet that's already out is left out. Avoid keys Minecraft already uses, like 1-9.");
		if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.petBinds.size(); i++) y = petBindRow(g, x, y, w, i, c.petBinds.get(i));
		y = buttonRow(g, x, y, w, "petbindadd", "Add a pet keybind", "Set a key, then type which slot in /pet it summons: 1 is the first pet.",
				"Add", () -> {
					Config.CommandBind b = new Config.CommandBind();
					b.command = String.valueOf(c.petBinds.size() + 1);
					c.petBinds.add(b);
				});
		y = section(g, x, y, "Scythe effects");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "scythe", "Hide Frozen and Glacial Scythe effects", "Hides the ice trail and the sounds of Frozen and Glacial Scythes, yours and everyone else's.", c.scytheEffects, v -> c.scytheEffects = v);
		y = toggleRow(g, x, y, w, "scytheparts", "Hide the ice trail", "Hides the particles listed below.", c.scytheHideParticles, v -> c.scytheHideParticles = v);
		y = toggleRow(g, x, y, w, "scythesounds", "Mute the sounds", "Mutes the sounds listed below.", c.scytheHideSounds, v -> c.scytheHideSounds = v);
		y = toggleRow(g, x, y, w, "scytheline", "Show the beam as a line", "Draws one thin ice-blue line where the hidden trail was, so you can still see where the beam went.", c.scytheLine, v -> c.scytheLine = v);
		y = configText(g, x, y, w, "scytheplist", "Particles hidden", "Particle ids, separated by commas. Type /z effects and swing your scythe to see the ones near you, each with a Hide button.",
				() -> c.scytheParticles, v -> c.scytheParticles = v, 300);
		y = configText(g, x, y, w, "scytheslist", "Sounds muted", "Sound ids, separated by commas. /z effects lists these too.",
				() -> c.scytheSounds, v -> c.scytheSounds = v, 300);
		y = section(g, x, y, "Profile viewer");
		nextNew = pageFresh;
		y = noteRow(g, x, y, w, "/z <player> opens a player's DragSim profile: skills, slayers, dungeons, every bag, and their networth and item values from dragsim.co. These settings change how it looks.");
		y = segmentRow(g, x, y, w, "pvbg", "Background", "The viewer's background: the same as this menu, full black, or a color you pick.",
				new String[]{"Menu", "Black", "Custom"}, c.profileBg, v -> c.profileBg = v);
		if (c.profileBg == 2) y = colorRow(g, x, y, w, "pvbgcol", "Background color", "The color behind everything in the viewer.", null, c.profileBgColor, v -> c.profileBgColor = v & 0xFFFFFF);
		y = sliderRow(g, x, y, w, "pvalpha", "Background opacity", "How see-through the background is. 100% hides the game behind it completely.", c.profileBgOpacity, 20, 100, "%", v -> c.profileBgOpacity = v);
		y = segmentRow(g, x, y, w, "pvbar", "Bar color", "The color of skill, slayer and dungeon bars: your menu accent, a flowing rainbow, or a color you pick.",
				new String[]{"Accent", "Rainbow", "Custom"}, c.profileBar, v -> c.profileBar = v);
		if (c.profileBar == 2) y = colorRow(g, x, y, w, "pvbarcol", "Bar color", "The color the bars fill with.", null, c.profileBarColor, v -> c.profileBarColor = v & 0xFFFFFF);
		y = toggleRow(g, x, y, w, "pvmax", "Rainbow when maxed", "A bar turns into a flowing rainbow once that skill or slayer is at its max level.", c.profileMaxRainbow, v -> c.profileMaxRainbow = v);
		y = buttonRow(g, x, y, w, "pvopen", "Try it on yourself", "Opens your own profile.", "Open", () -> dev.zenith.profile.ProfileViewer.show(minecraft.getUser().getName()));
		y = section(g, x, y, "Hotbar");
		y = toggleRow(g, x, y, w, "scrolllock", "Lock hotbar scrolling", "Scrolling stops at the first and last slot instead of jumping from slot 9 back to slot 1 (or 1 to 9).",
				c.hotbarScrollLock, v -> c.hotbarScrollLock = v);
		return y;
	}

	private int afkPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		boolean on = dev.zenith.feature.Afk.active();
		y = section(g, x, y, "AFK mode");
		y = buttonRow(g, x, y, w, "afkgo", on ? "AFK mode is on" : "AFK mode",
				on ? "Zenith is keeping the /afk menu open. Close the menu yourself (Esc) or press the key to stop." : "Runs /afk (in the hub) and keeps its menu open, opening it again whenever the server closes it. Your auto clicker, fire sales and the advent check pause while it's on.",
				on ? "Leave AFK" : "Go AFK", () -> {
					dev.zenith.feature.Afk.toggle();
					if (dev.zenith.feature.Afk.active() && minecraft != null) minecraft.setScreen(null);
				});
		y = keyRow(g, x, y, w, "afkkey", "AFK key", "Starts or stops AFK mode in game.", Zenith.AFK_KEY, false);
		y = toggleRow(g, x, y, w, "afkhub", "Go to the hub first", "/afk only works in the hub (Village). When you're somewhere else, AFK mode runs /hub first.", c.afkGoHub, v -> c.afkGoHub = v);
		y = section(g, x, y, "Auto reconnect");
		y = toggleRow(g, x, y, w, "reconnect", "Auto reconnect", "When you're disconnected, joins the server again after a few seconds. Leaving yourself never reconnects. If you were AFK, /afk runs again once you're back.",
				c.autoReconnect, v -> c.autoReconnect = v);
		if (c.autoReconnect) {
			y = sliderRow(g, x, y, w, "reconnectdelay", "Wait before reconnecting", "Seconds before each try (a little longer after each failed one, up to a minute).", c.reconnectDelay, 3, 60, "s", v -> c.reconnectDelay = v);
			y = toggleRow(g, x, y, w, "reconnectkeep", "Keep trying", "If joining fails (server down or restarting), keep trying until it works, instead of trying once.", c.reconnectKeepTrying, v -> c.reconnectKeepTrying = v);
			y = toggleRow(g, x, y, w, "reconnectafk", "Only while AFK", "Only reconnect when AFK mode is on.", c.reconnectOnlyAfk, v -> c.reconnectOnlyAfk = v);
		}
		return y;
	}

	private int socialPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = friendsSection(g, x, y, w);
		y = section(g, x, y, "Boops and high fives");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "boopback", "Auto boop back", "When someone boops you, boop them back. Never someone you booped in the last minute, so two Zenith users can't boop each other forever.",
				c.autoBoopBack, v -> c.autoBoopBack = v);
		y = toggleRow(g, x, y, w, "meowsocial", "Meow mode", "Celebrations, high fives, hugs and Zenith's other built-in sounds meow (Minecraft's cat sound) instead, and fireworks burst into cat faces. Sound pickers also have a Meow choice of their own.", c.meowMode, v -> c.meowMode = v);
		y = toggleRow(g, x, y, w, "highfive", "High fives", "Look at a player and press the key below. If they have Zenith and press theirs within 10 seconds, you both get confetti. It's sent as /msg \"o/ High five!\".",
				c.highFive, v -> c.highFive = v);
		y = keyRow(g, x, y, w, "highfivekey", "High five key", "Offer a high five to the player you're looking at, or answer one.", Zenith.HIGH_FIVE_KEY, !c.highFive);
		nextNew = pageFresh;
		y = segmentRow(g, x, y, w, "highfivedelay", "High five delay", "The least time between presses of the high five key. None lets you press it as often as you like.",
				new String[]{"None", "0.5s", "1s", "1.5s", "2s", "2.5s", "3s"}, c.highFiveDelay, i -> c.highFiveDelay = i);
		y = section(g, x, y, "Hugs, pokes and slaps");
		y = noteRow(g, x, y, w, "Type /hug <name>, /poke <name> or /slap <name>. Zenith users who get one see a pop-up and hear a sound.");
		return y;
	}

	/** The friends list's settings: which layout (with a sketch of each), its theme, and what it shows. */
	private int friendsSection(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Friends list");
		nextNew = pageFresh;
		y = buttonRow(g, x, y, w, "fropen", "Friends list", "Your /f list as a menu, grouped by rank, with buttons to message, invite, boop or remove. Its theme, keys and sorting are in its Settings tab.",
				"Open", () -> minecraft.setScreen(new FriendsScreen(this, c.friendsStyle, false)));
		y = toggleRow(g, x, y, w, "zfon", "Zenith friends", "Private chat with other Zenith users, sent through Zenith and never the Minecraft server.", c.zenithFriends, v -> c.zenithFriends = v);
		y = toggleRow(g, x, y, w, "frcmd", "/f list opens the menu", "Typing /f list opens the friends menu instead of printing the list in chat.",
				c.friendListOpensMenu, v -> c.friendListOpensMenu = v);
		if (!searching() && !folded()) {
			Config.FriendsStyle[] styles = Config.FriendsStyle.values();
			String[] names = {"List", "Grid", "Side panel"};
			int gap = 6, cw = (w - gap * 2) / 3, ch = 62;
			for (int i = 0; i < 3; i++) {
				Config.FriendsStyle s = styles[i];
				int cx = x + i * (cw + gap);
				boolean picked = c.friendsStyle == s;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, y, cw, ch);
				Draw.round(g, cx, y, cw, ch, 6, over ? Theme.CARD_HOVER : Theme.CARD);
				if (picked) Draw.roundOutline(g, cx, y, cw, ch, 6, Theme.accent(cx, y));
				sketch(g, s, cx + 8, y + 7, cw - 16, 30);
				Draw.text(g, font, names[i], cx + 8, y + 42, picked ? Theme.TEXT : Theme.MUTED);
				// Preview, at the card's bottom right.
				String pv = "Preview";
				int pvx = cx + cw - 8 - font.width(pv);
				boolean overPv = inView(mouseY) && Draw.inside(mouseX, mouseY, pvx - 2, y + 40, font.width(pv) + 4, 12);
				Draw.text(g, font, pv, pvx, y + 42, overPv ? Theme.accent(pvx, y) : Theme.FAINT);
				hits.add(new Hit(cx, y, cw, ch, true, b -> {
					c.friendsStyle = s;
					Config.save();
				}));
				hits.add(new Hit(pvx - 2, y + 40, font.width(pv) + 4, 12, true, b -> minecraft.setScreen(new FriendsScreen(this, s, true))));
			}
			y += ch + GAP;
		}
		return y;
	}

	/** A tiny drawing of a friends list layout, for picking one. */
	private void sketch(GuiGraphicsExtractor g, Config.FriendsStyle s, int x, int y, int w, int h) {
		int line = 0x40FFFFFF, acc = Theme.accent(x, y);
		Draw.round(g, x, y, w, h, 3, 0x30000000);
		switch (s) {
			case LIST -> {
				int lw = w * 6 / 10;
				for (int i = 0; i < 4; i++) {
					Draw.rect(g, x + 3, y + 4 + i * 6, 4, 4, i == 0 ? acc : line);
					Draw.rect(g, x + 9, y + 5 + i * 6, lw - 12, 2, line);
				}
				Draw.round(g, x + lw + 2, y + 3, w - lw - 5, h - 6, 2, 0x30FFFFFF);
				Draw.rect(g, x + lw + (w - lw) / 2 - 3, y + 6, 6, 6, acc);
			}
			case GRID -> {
				for (int i = 0; i < 8; i++) {
					int cw = (w - 10) / 4, cx = x + 2 + (i % 4) * (cw + 2), cy = y + 2 + (i / 4) * 13;
					Draw.round(g, cx, cy, cw, 11, 2, 0x30FFFFFF);
					Draw.rect(g, cx + cw / 2 - 2, cy + 2, 4, 4, i == 0 ? acc : line);
				}
			}
			case PANEL -> {
				int pw = w / 3;
				Draw.round(g, x + w - pw - 2, y + 2, pw, h - 4, 2, 0x40FFFFFF);
				for (int i = 0; i < 4; i++) Draw.rect(g, x + w - pw + 1, y + 5 + i * 6, pw - 6, 2, i == 0 ? acc : line);
			}
		}
	}

	private static String friendsThemeName(Config.FriendsTheme t) {
		return switch (t) {
			case MENU -> "Match the menu";
			case SAKURA -> "Sakura";
			case RAINBOW -> "Rainbow";
			case GALAXY -> "Galaxy";
			case OCEAN -> "Ocean";
			case AURORA -> "Aurora";
			case EMBER -> "Ember";
			case SNOWFALL -> "Snowfall";
			case MIDNIGHT -> "Midnight";
		};
	}

	private int commandsPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Command keybinds");
		nextNew = pageFresh;
		if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.commandBinds.size(); i++) y = bindRow(g, x, y, w, i, c.commandBinds.get(i));
		y = buttonRow(g, x, y, w, "bindadd", "Add a command keybind", "A key that runs a command, like /warp end or /pets. Set the key, then type the command.",
				"Add", () -> c.commandBinds.add(new Config.CommandBind()));
		y = section(g, x, y, "Short commands");
		nextNew = pageFresh;
		if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.aliases.size(); i++) y = aliasRow(g, x, y, w, i, c.aliases.get(i));
		y = buttonRow(g, x, y, w, "aliasadd", "Add a short command", "A short command that runs a longer one: /w for /warp, so /w end runs /warp end. Anything after it is passed along.",
				"Add", () -> c.aliases.add(new Config.Alias()));
		return y;
	}

	/** The staff teleport key and the player it goes to. */
	private int staffTpRow(GuiGraphicsExtractor g, int x, int y, int w) {
		if (folded()) return y;
		Config c = Config.get();
		Config.CommandBind bind = c.staffTpKey;
		int h = 30;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		boolean waiting = bindingCommand == bind;
		String keyName = waiting ? "Press…" : bind.key < 0 ? "Set key" : InputConstants.Type.KEYSYM.getOrCreate(bind.key).getDisplayName().getString();
		int kw = Math.max(60, font.width(keyName) + 16), kx = x + 10;
		boolean overKey = inView(mouseY) && Draw.inside(mouseX, mouseY, kx, y + 7, kw, 16);
		Draw.round(g, kx, y + 7, kw, 16, 5, waiting ? Theme.accentSoft(kx, y, 0.25f) : overKey ? Theme.FIELD_HOVER : Theme.FIELD);
		if (waiting) Draw.roundOutline(g, kx, y + 7, kw, 16, 5, Theme.accent(kx, y));
		Draw.textCentered(g, font, keyName, kx + kw / 2, y + 11, bind.key < 0 && !waiting ? Theme.FAINT : Theme.TEXT);
		hits.add(new Hit(kx, y + 7, kw, 16, true, b -> bindingCommand = waiting ? null : bind));
		int tx = kx + kw + 6;
		Draw.text(g, font, "→ /tp", tx, y + 11, Theme.FAINT);
		int bx = tx + font.width("→ /tp") + 6;
		textBox(g, "tptarget", bx, y + 7, x + w - 10 - bx, field(() -> c.staffTpTarget, v -> c.staffTpTarget = v.replaceAll("[^A-Za-z0-9_]", ""), 16), "player name", "tptarget");
		return y + h + GAP;
	}

	/** One of your own chat commands: on/off, its name, its answer, and a remove button. */
	private int customCommandRow(GuiGraphicsExtractor g, int x, int y, int w, int index, Config.CustomCommand cmd) {
		if (folded()) return y;
		int h = 30;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		int tog = 26, del = 18, nameW = Math.min(110, w / 4);
		boolean overTog = inView(mouseY) && Draw.inside(mouseX, mouseY, x + 8, y + 6, tog, 18);
		Draw.toggle(g, x + 10, y + 10, anim.to("ccown" + index + "on", cmd.on), overTog ? 1f : 0f);
		hits.add(new Hit(x + 8, y + 6, tog, 18, true, b -> {
			cmd.on = !cmd.on;
			Config.save();
		}));
		int nx = x + 10 + tog + 6;
		Draw.text(g, font, "!", nx, y + 11, Theme.accent(nx, y));
		textBox(g, "ccownn" + index, nx + 7, y + 7, nameW, field(() -> cmd.name, v -> cmd.name = v.replaceAll("[^A-Za-z0-9_]", "").toLowerCase(java.util.Locale.ROOT), 20), "name", "ccownn" + index);
		int rx = nx + 7 + nameW + 6, rw = x + w - 10 - del - 6 - rx;
		textBox(g, "ccownr" + index, rx, y + 7, rw, field(() -> cmd.reply, v -> cmd.reply = v, 200), "What you answer…", "ccownr" + index);
		removeButton(g, x + w - 10 - del, y + 7, () -> c().customCommands.remove(cmd));
		return y + h + GAP;
	}

	/** One command keybind: its key, its command, and a remove button. */
	private int bindRow(GuiGraphicsExtractor g, int x, int y, int w, int index, Config.CommandBind bind) {
		if (folded()) return y;
		int h = 30;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		boolean waiting = bindingCommand == bind;
		String keyName = waiting ? "Press…" : bind.key < 0 ? "Set key" : InputConstants.Type.KEYSYM.getOrCreate(bind.key).getDisplayName().getString();
		int kw = Math.max(60, font.width(keyName) + 16), del = 18;
		int kx = x + 10;
		boolean overKey = inView(mouseY) && Draw.inside(mouseX, mouseY, kx, y + 7, kw, 16);
		Draw.round(g, kx, y + 7, kw, 16, 5, waiting ? Theme.accentSoft(kx, y, 0.25f) : overKey ? Theme.FIELD_HOVER : Theme.FIELD);
		if (waiting) Draw.roundOutline(g, kx, y + 7, kw, 16, 5, Theme.accent(kx, y));
		Draw.textCentered(g, font, keyName, kx + kw / 2, y + 11, bind.key < 0 && !waiting ? Theme.FAINT : Theme.TEXT);
		hits.add(new Hit(kx, y + 7, kw, 16, true, b -> bindingCommand = waiting ? null : bind));
		int tx = kx + kw + 6, tw = w - 20 - kw - 6 - del - 6;
		textBox(g, "bind" + index, tx, y + 7, tw, field(() -> bind.command, v -> bind.command = v, 120), "/warp end", "bind" + index);
		removeButton(g, x + w - 10 - del, y + 7, () -> c().commandBinds.remove(bind));
		return y + h + GAP;
	}

	/** One pet keybind: its key, the pet slot it summons, and a remove button. */
	private int petBindRow(GuiGraphicsExtractor g, int x, int y, int w, int index, Config.CommandBind bind) {
		if (folded()) return y;
		int h = 30;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		boolean waiting = bindingCommand == bind;
		String keyName = waiting ? "Press…" : bind.key < 0 ? "Set key" : InputConstants.Type.KEYSYM.getOrCreate(bind.key).getDisplayName().getString();
		int kw = Math.max(60, font.width(keyName) + 16), del = 18, kx = x + 10;
		boolean overKey = inView(mouseY) && Draw.inside(mouseX, mouseY, kx, y + 7, kw, 16);
		Draw.round(g, kx, y + 7, kw, 16, 5, waiting ? Theme.accentSoft(kx, y, 0.25f) : overKey ? Theme.FIELD_HOVER : Theme.FIELD);
		if (waiting) Draw.roundOutline(g, kx, y + 7, kw, 16, 5, Theme.accent(kx, y));
		Draw.textCentered(g, font, keyName, kx + kw / 2, y + 11, bind.key < 0 && !waiting ? Theme.FAINT : Theme.TEXT);
		hits.add(new Hit(kx, y + 7, kw, 16, true, b -> bindingCommand = waiting ? null : bind));
		int tx = kx + kw + 6;
		String summons = "→ pet in slot";
		Draw.text(g, font, summons, tx, y + 11, Theme.FAINT);
		int bx = tx + font.width(summons) + 6;
		textBox(g, "petbind" + index, bx, y + 7, 40, field(() -> bind.command, v -> bind.command = v.replaceAll("[^0-9]", ""), 3), "1", "petbind" + index);
		removeButton(g, x + w - 10 - del, y + 7, () -> c().petBinds.remove(bind));
		return y + h + GAP;
	}

	/** One short command: the short one, what it stands for, and a remove button. */
	private int aliasRow(GuiGraphicsExtractor g, int x, int y, int w, int index, Config.Alias alias) {
		if (folded()) return y;
		int h = 30;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		int del = 18, arrow = 14, boxW = (w - 20 - arrow - del - 12) / 2;
		textBox(g, "aliasf" + index, x + 10, y + 7, boxW, field(() -> alias.from, v -> alias.from = v, 24), "/w", "aliasf" + index);
		Draw.textCentered(g, font, "→", x + 10 + boxW + 3 + arrow / 2, y + 11, Theme.FAINT);
		textBox(g, "aliast" + index, x + 10 + boxW + arrow + 6, y + 7, boxW, field(() -> alias.to, v -> alias.to = v, 120), "/warp", "aliast" + index);
		removeButton(g, x + w - 10 - del, y + 7, () -> c().aliases.remove(alias));
		return y + h + GAP;
	}

	private void removeButton(GuiGraphicsExtractor g, int x, int y, Runnable remove) {
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, 18, 16);
		Draw.round(g, x, y, 18, 16, 4, over ? 0x40F87171 : Theme.FIELD);
		Draw.textCentered(g, font, "×", x + 9, y + 4, over ? Theme.BAD : Theme.MUTED);
		hits.add(new Hit(x, y, 18, 16, true, b -> {
			remove.run();
			Config.save();
		}));
	}

	private static Config c() {
		return Config.get();
	}

	/** The command keybind waiting for its key. */
	private Config.CommandBind bindingCommand;

	/** A text setting kept in the config: its label and description, with a box to type in underneath. */
	private int configText(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description,
			java.util.function.Supplier<String> get, java.util.function.Consumer<String> set, int max) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		Field field = new Field() {
			public String get() {
				return get.get();
			}

			public void set(String value) {
				set.accept(value);
			}

			public int max() {
				return max;
			}

			public boolean accepts(String typed) {
				return typed.codePointAt(0) >= 32 && typed.indexOf('§') < 0;
			}

			public void enter() {
				editing = null;
				Config.save();
			}
		};
		Card c = card(g, id, x, y, w, label, description, 0, false, 24);
		textBox(g, id, x + 12, y + c.h - 26, w - 24, field, "Type here…", id);
		return y + c.h + GAP;
	}

	private int staffToolsPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Punish menu");
		nextNew = pageFresh;
		y = noteRow(g, x, y, w, "Type /punish <player> to open the punish menu. Ban, mute, kick or warn by rule, with the exact command shown before you send it (hold to confirm bans). It also has teleports, server moves, captcha, history, alts and refunds.");
		y = toggleRow(g, x, y, w, "sthist", "History beside the menu", "Shows the player's /history next to the punish menu while it's open.", c.staffHistoryPopup, v -> c.staffHistoryPopup = v);
		y = toggleRow(g, x, y, w, "stclick", "Click names in chat", "Click a player's name in chat to open the punish menu for them.", c.staffClickNames, v -> c.staffClickNames = v);
		y = toggleRow(g, x, y, w, "stprofile", "Punish from the profile viewer", "Adds a Staff panel to the right of /z <player>, so you can ban, mute, teleport and more while looking at their profile.", c.staffProfilePunish, v -> c.staffProfilePunish = v);
		y = configText(g, x, y, w, "stban", "Ban rules", "The rules on the ban card: code name: 1st/2nd/3rd offense, separated by semicolons. \"set\" leaves the time to you.",
				() -> c.staffBanRules, v -> c.staffBanRules = v, 1000);
		y = configText(g, x, y, w, "stmute", "Mute rules", "The rules on the mute card, written the same way.", () -> c.staffMuteRules, v -> c.staffMuteRules = v, 1000);
		y = configText(g, x, y, w, "stdur", "Duration chips", "One-click durations when no rule is picked, comma separated.", () -> c.staffDurations, v -> c.staffDurations = v, 120);
		y = configText(g, x, y, w, "streason", "Reason chips", "One-click reasons for kicks and warnings, comma separated.", () -> c.staffReasons, v -> c.staffReasons = v, 300);
		y = section(g, x, y, "Alt check");
		y = toggleRow(g, x, y, w, "stalts", "CheckAlts menu", "/checkalts opens a clean menu instead of chat lines. Names are green if online, gray if offline and red if banned. Click one for punish shortcuts, or exclude accounts you've already checked.",
				c.staffCheckAltsMenu, v -> c.staffCheckAltsMenu = v);
		y = buttonRow(g, x, y, w, "staltsopen", "Open the alt check", "Runs /checkalts and opens the menu.", "Open", () -> minecraft.setScreen(new dev.zenith.staff.CheckAltsScreen(1)));
		y = section(g, x, y, "Staff chat");
		y = toggleRow(g, x, y, w, "stchat", "Staff chat panel", "Puts staff chat in its own panel on screen, separate from normal chat. Scroll it while chat is open.", c.staffChatPanel, v -> c.staffChatPanel = v);
		if (c.staffChatPanel) {
			y = toggleRow(g, x, y, w, "stchathide", "Hide from chat", "Keep staff chat out of the main chat; the panel has it.", c.staffChatHide, v -> c.staffChatHide = v);
			y = sliderRow(g, x, y, w, "stchatlines", "Lines shown", "How many staff lines stay on the panel.", c.staffChatLines, 1, 15, "", v -> c.staffChatLines = v);
			y = sliderRow(g, x, y, w, "stchatsecs", "Shown for", "How long a line stays on the panel.", c.staffChatSeconds, 10, 600, "s", v -> c.staffChatSeconds = v);
			y = sliderRow(g, x, y, w, "stchatwidth", "Panel width", "How wide the panel is before a line wraps.", c.staffChatWidth, 120, 500, "px", v -> c.staffChatWidth = v);
			String[] sounds = {"Pling", "Bell", "Chime", "None"};
			y = choiceRow(g, x, y, w, "stchatsound", "Sound", "Played when another staff member talks in staff chat.", sounds[Math.floorMod(c.staffChatSound, 4)],
					d -> c.staffChatSound = Math.floorMod(c.staffChatSound + d, 4));
		}
		y = toggleRow(g, x, y, w, "stkeep", "Stay in staff chat", "When you were in staff chat and change server, /sc is sent again so you stay in it.", c.staffChatKeep, v -> c.staffChatKeep = v);
		y = toggleRow(g, x, y, w, "stspy", "Chat spy panel", "\"[Spy DM]\" lines on their own HUD panel.", c.chatSpyPanel, v -> c.chatSpyPanel = v);
		if (c.chatSpyPanel) y = toggleRow(g, x, y, w, "stspyhide", "Hide spied DMs from chat", "Keep them out of the main chat; the panel has them.", c.chatSpyHide, v -> c.chatSpyHide = v);
		y = section(g, x, y, "Reports and watch list");
		y = toggleRow(g, x, y, w, "streports", "Report inbox", "Each report becomes a card with punish, teleport and done, and goes in the inbox (/reports). Punishing the player closes their reports.",
				c.staffReports, v -> c.staffReports = v);
		if (c.staffReports) {
			y = toggleRow(g, x, y, w, "strephide", "Replace the server's line", "Show only Zenith's card, not the line it came from.", c.staffReportsHide, v -> c.staffReportsHide = v);
			y = toggleRow(g, x, y, w, "streptoast", "Toast", "A toast when a report comes in.", c.staffReportsToast, v -> c.staffReportsToast = v);
			y = buttonRow(g, x, y, w, "stinbox", "Report inbox", "Every open report.", "Open", () -> minecraft.setScreen(new dev.zenith.staff.ReportsScreen()));
		}
		y = toggleRow(g, x, y, w, "stwatch", "Watch list", "Watched players get a red ⚠ in the tab list, over their head and in chat. /watch add <player> [note], /watch remove, /watch.", c.staffWatch, v -> c.staffWatch = v);
		if (c.staffWatch) {
			y = toggleRow(g, x, y, w, "stwatchjoin", "Join and leave alerts", "A toast and a chat line when a watched player comes or goes.", c.staffWatchJoins, v -> c.staffWatchJoins = v);
			y = toggleRow(g, x, y, w, "stwatchchat", "Flag their chat", "A red ⚠ after lines from or naming a watched player.", c.staffWatchChat, v -> c.staffWatchChat = v);
		}
		y = section(g, x, y, "Names");
		y = toggleRow(g, x, y, w, "stnicks", "Nick reveal", "Nicked staff show their real name in chat, the tab list and over their head (/nicklist is read quietly every few minutes). /nicks lists them.",
				c.staffNickReveal, v -> c.staffNickReveal = v);
		y = toggleRow(g, x, y, w, "stranks", "Rank colors in chat", "Staff names in chat in their rank's color: owner blue, admin red, manager dark red, mod green, helper aqua, dev dark blue.",
				c.staffRankColours, v -> c.staffRankColours = v);
		if (c.staffRankColours) y = toggleRow(g, x, y, w, "strankbold", "Bold", "Staff names bold as well as colored.", c.staffRankBold, v -> c.staffRankBold = v);
		y = section(g, x, y, "Status");
		y = toggleRow(g, x, y, w, "ststatus", "Staff status panel", "Shows whether you're vanished, your nick, your chat channel, every staff member in your lobby (from the tab list, with their rank and whether they're vanished) and open reports. Move it in the HUD editor.", c.staffStatusPanel, v -> c.staffStatusPanel = v);
		y = toggleRow(g, x, y, w, "stcaptcha", "Captcha results as toasts", "\"passed the check\" and \"failed the check\" pop up as toasts.", c.staffCaptchaToasts, v -> c.staffCaptchaToasts = v);
		y = noteRow(g, x, y, w, "/hop lists the servers to jump to. Opening the staff commands menu (/staffcommands) teaches Zenith every command on it, so they autocomplete in every lobby.");
		return y;
	}

	private int staffPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Freecam");
		nextNew = pageFresh;
		y = freecamPage(g, x, y, w);
		y = section(g, x, y, "Fly speed");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "fly", "Fly speed boost", "Faster normal flying (creative, or /fly), separate from freecam's speed. Not used while freecam is on.",
				c.flySpeedEnabled, v -> c.flySpeedEnabled = v);
		y = sliderRow(g, x, y, w, "flymult", "Fly speed", "How many times faster than normal flying, in steps of 0.1.", c.flySpeedTenths, 10, 200,
				v -> (v / 10) + "." + (v % 10) + "×", v -> c.flySpeedTenths = v);
		String how = switch (c.flySpeedMode) {
			case HOLD -> "Faster while you hold your sprint key.";
			case TOGGLE -> "Your sprint key switches the boost on and off while flying.";
			case ALWAYS -> "Faster whenever you fly.";
		};
		y = segmentRow(g, x, y, w, "flymode", "When", how, new String[]{"Hold", "Toggle", "Always"}, c.flySpeedMode.ordinal(),
				i -> c.flySpeedMode = dev.zenith.feature.FlySpeed.Mode.values()[i]);
		y = section(g, x, y, "While vanished");
		nextNew = pageFresh;
		y = noteRow(g, x, y, w, "These stay quiet while you're vanished unless you allow them here.");
		y = toggleRow(g, x, y, w, "vanclick", "Autoclicker", "Let the autoclicker click while you're vanished.", c.vanishClicker, v -> c.vanishClicker = v);
		y = toggleRow(g, x, y, w, "vangg", "Auto GG", "Let Auto GG reply while you're vanished.", c.vanishAutoGg, v -> c.vanishAutoGg = v);
		y = toggleRow(g, x, y, w, "vanw", "Auto W", "Let Auto W reply while you're vanished.", c.vanishAutoW, v -> c.vanishAutoW = v);
		y = toggleRow(g, x, y, w, "vancmd", "Chat commands", "Let chat commands answer while you're vanished.", c.vanishChatCommands, v -> c.vanishChatCommands = v);
		y = section(g, x, y, "Teleport key");
		y = noteRow(g, x, y, w, "/z tp add <name> binds a player; the key below then runs /tp <name>. /z tp clear forgets them.");
		if (!searching() && !folded()) y = staffTpRow(g, x, y, w);
		y = toggleRow(g, x, y, w, "tpnorot", "Keep my head still", "A teleport moves you without turning your head.", c.staffTpNoRotate, v -> c.staffTpNoRotate = v);
		if (c.staffTpNoRotate) y = toggleRow(g, x, y, w, "tpnorotvan", "Only while vanished", "Keep your head still on teleports only while you're vanished or supervanished.", c.staffTpNoRotateVanished, v -> c.staffTpNoRotateVanished = v);
		y = toggleRow(g, x, y, w, "tpreset", "Forget on lobby change", "Clear the bound player whenever you change lobby or world.", c.staffTpReset, v -> c.staffTpReset = v);
		y = section(g, x, y, "Follow");
		y = noteRow(g, x, y, w, "/follow <player> follows them while you fly, matching their speed. /follow off stops.");
		y = sliderRow(g, x, y, w, "followheight", "Follow height", "How many blocks above the player you stay. You're also lifted automatically when the ground gets close, so flying never drops out.", c.followHeight, 0, 10, " blocks", v -> c.followHeight = v);
		y = sliderRow(g, x, y, w, "followstuck", "Teleport when stuck", "How quickly you /tp to them when you can't get closer (half this many seconds; bumping into walls counts triple, and falling far behind is at once). 0 turns it off.", c.followStuck, 0, 10, "", v -> c.followStuck = v);
		y = toggleRow(g, x, y, w, "follownoclip", "Noclip while following", "Puts you in spectator mode while following (the server's own noclip), so walls and terrain never catch you; back to your game mode when you stop.", c.followNoclip, v -> c.followNoclip = v);
		y = sliderRow(g, x, y, w, "followsmooth", "Smoothing", "Evens out the followed player's small movements so you glide instead of stuttering. Higher is smoother but trails them a little more. 0 is off.", c.followSmooth, 0, 100, "%", v -> c.followSmooth = v);
		y = sliderRow(g, x, y, w, "followdist", "Follow distance", "How many blocks behind the player you stay.", c.followDistance, 1, 10, " blocks", v -> c.followDistance = v);
		y = section(g, x, y, "Check timers");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "chkbp", "Breaking power checks", "A timer while a player's breaking power is set, from the check line until \"No checks\".", c.checkBp, v -> c.checkBp = v);
		y = toggleRow(g, x, y, w, "chkms", "Mining speed checks", "A timer while a player's mining speed is set.", c.checkMs, v -> c.checkMs = v);
		y = toggleRow(g, x, y, w, "chkfrozen", "Frozen checks", "A timer while a player is frozen.", c.checkFrozen, v -> c.checkFrozen = v);
		y = toggleRow(g, x, y, w, "chkmsg", "How long it lasted", "When a check is lifted, a line in your chat says how long the player had it.", c.checkEndMessage, v -> c.checkEndMessage = v);
		y = sliderRow(g, x, y, w, "chklinger", "Keep on screen", "How long a timer stays up after its check is lifted. Move the timers with Edit HUD.", c.checkLinger, 1, 10, "s", v -> c.checkLinger = v);
		y = section(g, x, y, "Alert dings");
		y = toggleRow(g, x, y, w, "dingchkstart", "Check started", "A ding when a check timer starts (breaking power, mining speed or frozen).", c.dingCheckStart, v -> c.dingCheckStart = v);
		y = toggleRow(g, x, y, w, "dingchkend", "Check lifted", "A lower ding when a check timer ends with \"No checks\" or the value going back to normal.", c.dingCheckEnd, v -> c.dingCheckEnd = v);
		y = toggleRow(g, x, y, w, "ding180", "Turned 180°", "A ding for \"Turned <player> by 180.0°. They didn't move.\"", c.dingTurn180, v -> c.dingTurn180 = v);
		y = toggleRow(g, x, y, w, "dingaround", "Turned around", "A ding for \"Turned <player> around.\"", c.dingTurnAround, v -> c.dingTurnAround = v);
		y = toggleRow(g, x, y, w, "dingnudge", "Nudged", "A ding for \"Nudged <player>.\"", c.dingNudge, v -> c.dingNudge = v);
		y = toggleRow(g, x, y, w, "dingswap", "Held item swapped", "A ding for \"Swapped <player>'s held item with slot <number>.\"", c.dingSwap, v -> c.dingSwap = v);
		y = section(g, x, y, "Vanish, nick and checks");
		y = toggleRow(g, x, y, w, "vanishhud", "Vanish status", (StaffTools.vanished() ? "You're vanished right now. " : "")
				+ "Shows VANISHED on screen while you're vanished. Move it with Edit HUD on the Appearance page.", c.vanishHud, v -> c.vanishHud = v);
		y = toggleRow(g, x, y, w, "nickhud", "Nick status", (StaffTools.nicked() ? "You're nicked right now. " : "")
				+ "Shows NICKED and who you're nicked as (like [VIP] ieatgooddonuts, in the rank's color) while you're /nick'd, until /nick reset. Move it with Edit HUD.", c.nickHud, v -> c.nickHud = v);
		y = toggleRow(g, x, y, w, "macro", "Macro check on join", "Runs /macrocheck classic when you join an instance that isn't the hub, unless patrol menus already open as chests (the server remembers that across instance swaps). If it ever switches them back to full screen, it runs it again.",
				c.macroCheck, v -> c.macroCheck = v);
		return y;
	}

	/** Whether you're up to date, with an Update button when you aren't. */
	private int updateRow(GuiGraphicsExtractor g, int x, int y, int w) {
		if (folded()) return y;
		String description = switch (dev.zenith.update.Updater.state()) {
			case CHECKING -> "Checking GitHub for a newer version…";
			case UP_TO_DATE -> "You're on the newest version, v" + Changelog.VERSION + ".";
			case AVAILABLE -> "v" + dev.zenith.update.Updater.latest() + " is out. Update downloads it now; it installs when you close Minecraft.";
			case DOWNLOADING -> "Downloading v" + dev.zenith.update.Updater.latest() + "…";
			case READY -> "v" + dev.zenith.update.Updater.latest() + " is downloaded. Restart installs it and opens the game again; Close game installs it and you open it yourself.";
			case FAILED -> "The update failed (" + dev.zenith.update.Updater.error() + "). Try again.";
			case UNAVAILABLE -> "Couldn't reach GitHub to check (" + dev.zenith.update.Updater.error() + ").";
		};
		boolean canUpdate = dev.zenith.update.Updater.available() || dev.zenith.update.Updater.state() == dev.zenith.update.Updater.State.FAILED;
		boolean ready = dev.zenith.update.Updater.state() == dev.zenith.update.Updater.State.READY;
		String button = ready ? "Restart game" : canUpdate ? "Update" : "Check again";
		Runnable press = ready ? dev.zenith.update.Updater::restart : canUpdate ? dev.zenith.update.Updater::update : dev.zenith.update.Updater::check;
		y = buttonRow(g, x, y, w, "update", ready ? "Ready to install" : canUpdate ? "Update available" : "Updates", description, button, press);
		if (ready) y = buttonRow(g, x, y, w, "updclose", "Close game", "Closes Minecraft safely and installs the update. You open the game yourself.", "Close game", dev.zenith.update.Updater::close);
		y = toggleRow(g, x, y, w, "updnotice", "Tell me about updates", "A chat message with an Update button when a new version is out.",
				Config.get().updateNotice, v -> Config.get().updateNotice = v);
		return y;
	}

	/** A Zenith text setting: label, description and a full-width box under them. */
	private int stringRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description,
			java.util.function.Supplier<String> get, Consumer<String> set, int max, String hint) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		Card c = card(g, id, x, y, w, label, description, 0, false, 24);
		textBox(g, id, x + 12, y + c.h - 26, w - 24, field(get, set, max), hint, id);
		return y + c.h + GAP;
	}

	private Field field(java.util.function.Supplier<String> get, Consumer<String> set, int max) {
		return new Field() {
			public String get() {
				String v = get.get();
				return v == null ? "" : v;
			}

			public void set(String value) {
				set.accept(value);
			}

			public int max() {
				return max;
			}

			public boolean accepts(String typed) {
				return typed.codePointAt(0) >= 32 && typed.indexOf('§') < 0;
			}

			public void enter() {
				editing = null;
				Config.save();
			}
		};
	}

	private List<Page> visiblePages() {
		List<Page> out = new ArrayList<>();
		for (Page p : Page.values()) if (p != Page.FREECAM && (p.group != Group.STAFF || Staff.is())) out.add(p);
		return out;
	}

	private int whatsNewPage(GuiGraphicsExtractor g, int x, int y, int w) {
		if (dev.zenith.update.Updater.available() || dev.zenith.update.Updater.state() == dev.zenith.update.Updater.State.READY) {
			y = updateRow(g, x, y, w);
			y += 4;
		}
		boolean latest = true;
		for (Changelog.Release r : Changelog.RELEASES) {
			List<List<String>> bullets = new ArrayList<>();
			int h = 34;
			for (String line : Changelog.visibleLines(r)) {
				List<String> wrapped = Draw.wrap(font, line, w - 36);
				bullets.add(wrapped);
				h += wrapped.size() * 10 + 3;
			}
			h += 6;
			Draw.round(g, x, y, w, h, R, Theme.CARD);
			if (latest) Draw.roundOutline(g, x, y, w, h, R, Theme.accentSoft(x, y, 0.5f));
			int vx = x + 12;
			Draw.round(g, vx, y + 10, font.width("v" + r.version()) + 10, 13, 4, latest ? Theme.accent(vx, y) : Theme.FIELD);
			Draw.text(g, font, "v" + r.version(), vx + 5, y + 13, 0xFFFFFFFF);
			Draw.text(g, font, r.title(), vx + font.width("v" + r.version()) + 18, y + 13, Theme.TEXT);
			if (latest) Draw.textRight(g, font, "Latest", x + w - 12, y + 13, Theme.accent(x + w, y));
			int ly = y + 32;
			for (List<String> b : bullets) {
				Draw.circle(g, x + 17, ly + 4, 1, latest ? Theme.accent(x, ly) : Theme.FAINT);
				for (String part : b) {
					Draw.text(g, font, part, x + 24, ly, latest ? Theme.TEXT : Theme.MUTED);
					ly += 10;
				}
				ly += 3;
			}
			y += h + GAP + 2;
			latest = false;
		}
		return y;
	}

	// ------------------------------------------------------------------ rows

	private int section(GuiGraphicsExtractor g, int x, int y, String label) {
		if (favMode) {
			favGroup = null;
			return y;
		}
		if (searching()) {
			// An opened search result's settings run to the end of its section (or its page, for a page's main switch).
			if (searchGroup != null && !searchPageWide) searchGroup = null;
			sectionMatch = searchGroup != null || matches(label);
			return sectionMatch && searchGroup == null ? heading(g, x, y) : y;
		}
		// Every section folds: just its name until clicked open. Hovering it says what's inside.
		String key = (renderingPage == null ? "" : renderingPage.id) + "/" + label;
		sectionKey = key;
		boolean open = Config.get().unfoldedSections.contains(key);
		sectionFolded = !open;
		Integer rows = sectionRowsShown.get(key);
		sectionRows.put(key, 0);
		y += 4;
		int h = 24;
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w(x), h);
		float hov = anim.to(key + "#fold", over);
		Draw.round(g, x, y, w(x), h, R, Anim.lerpColor(Theme.CARD, Theme.CARD_HOVER, hov * .8f));
		Draw.round(g, x + 6, y + 7, 2, 10, 1, Theme.accent(x, y));
		Draw.text(g, font, open ? "▾" : "▸", x + 13, y + 8, over ? Theme.TEXT : Theme.MUTED);
		Draw.text(g, font, label, x + 24, y + 8, Theme.TEXT);
		if (nextNew) newPill(g, x + 28 + font.width(label), y + 7);
		nextNew = false;
		if (rows != null && rows > 0) {
			String n = rows + (rows == 1 ? " setting" : " settings");
			Draw.textRight(g, font, n, x + w(x) - 10, y + 8, Theme.FAINT);
		}
		if (over && !open) {
			String d = sectionDescs.get(key);
			if (d != null) tooltip = d;
		}
		hits.add(new Hit(x, y, w(x), h, true, b -> {
			MenuSounds.toggle();
			var set = Config.get().unfoldedSections;
			if (!set.remove(key)) set.add(key);
			Config.save();
		}));
		return y + h + (open ? 6 : GAP);
	}

	/** Width of the content column a row at {@code x} sits in. */
	private int w(int x) {
		return pw - SIDEBAR - 32 - (x - (px + SIDEBAR + 16));
	}

	/** Whether rows are being skipped because their section is folded (never while searching or on Favorites). */
	private boolean folded() {
		return sectionFolded && !favMode && !searching();
	}

	private boolean sectionFolded;
	private String sectionKey;
	private Page renderingPage;
	/** Each section's row count this frame, the last frame's (shown on its header), and a description for its tooltip. */
	private final java.util.Map<String, Integer> sectionRows = new java.util.HashMap<>(), sectionRowsShown = new java.util.HashMap<>();
	private final java.util.Map<String, String> sectionDescs = new java.util.HashMap<>();

	/**
	 * A card: its label, its description wrapped onto as many lines as it needs, and room on the right for a
	 * control {@code controlWidth} wide. Returns its height and how hovered it is.
	 */
	private Card card(GuiGraphicsExtractor g, String id, int x, int y, int w, String label, String description, int controlWidth, boolean dim, int extraHeight) {
		int textW = Math.max(60, w - 34 - controlWidth);
		List<String> lines = Draw.wrap(font, description, textW);
		int h = Math.max(MIN_CARD, 28 + lines.size() * 10) + extraHeight;
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, h);
		float hov = anim.to(id + "hover", hover);
		Draw.round(g, x, y, w, h, R, Anim.lerpColor(Theme.CARD, Theme.CARD_HOVER, hov));
		Draw.rect(g, x + R, y, w - R * 2, 1, 0x10FFFFFF);
		String shown = Draw.fit(font, label, textW);
		Draw.text(g, font, shown, x + 12, y + 9, dim ? Theme.MUTED : Theme.TEXT);
		if (nextNew) newPill(g, x + 16 + font.width(shown), y + 8);
		nextNew = false;
		for (int i = 0; i < lines.size(); i++) Draw.text(g, font, lines.get(i), x + 12, y + 21 + i * 10, dim ? Theme.FAINT : Theme.MUTED);
		return new Card(h, hov);
	}

	/** A line of plain muted text under a section heading: no card, nothing to click. */
	private int noteRow(GuiGraphicsExtractor g, int x, int y, int w, String text) {
		if (searching() || folded()) return y;
		List<String> lines = Draw.wrap(font, text, w - 14);
		for (int i = 0; i < lines.size(); i++) Draw.text(g, font, lines.get(i), x + 9, y + i * 10, Theme.FAINT);
		return y + lines.size() * 10 + 6;
	}

	/** A card that only explains something: no control. */
	private int infoRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		Card c = card(g, id, x, y, w, label, description, 0, false, 0);
		return y + c.h + GAP;
	}

	private int toggleRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, boolean value, Consumer<Boolean> set) {
		boolean starred = Config.get().favoriteToggles.contains(id);
		boolean result = searchResult(id, label, description);
		boolean main = favMode && starred || result;
		if (favMode && starred) favGroup = unfolded.contains(id) ? id : null;
		else if (!result && hidden(label, description)) return y;
		if (result) pageCalls++;
		y = heading(g, x, y);
		Card c = card(g, id, x, y, w, label, description, main ? 64 : 44, false, 0);
		Draw.toggle(g, x + w - 34, y + c.h / 2 - 5, anim.to(id + "on", value), c.hover);
		hits.add(new Hit(x, y, w, c.h, true, b -> {
			MenuSounds.toggle();
			set.accept(!value);
		}));
		// The star: adds the feature to Favorites (shown on hover, always once starred).
		int sx = x + w - 52, sy = y + c.h / 2 - 5;
		boolean overStar = inView(mouseY) && Draw.inside(mouseX, mouseY, sx - 3, sy - 3, 14, 15);
		if (starred || c.hover > 0.05f) {
			Draw.text(g, font, starred ? "★" : "☆", sx, sy + 1, starred ? Theme.accent(sx, sy) : overStar ? Theme.TEXT : Anim.withAlpha(Theme.FAINT, Math.max(c.hover, 0.4f)));
			if (overStar) tooltip = starred ? "Remove from favorites" : "Add to favorites";
			hits.add(new Hit(sx - 3, sy - 3, 14, 15, true, b -> toggleFavorite(id)));
		}
		// On Favorites: unfold the feature's own settings right here.
		if (main) {
			boolean open = unfolded.contains(id);
			int ux = sx - 18;
			boolean overU = inView(mouseY) && Draw.inside(mouseX, mouseY, ux - 3, sy - 3, 14, 15);
			Draw.text(g, font, open ? "▾" : "▸", ux, sy + 1, overU ? Theme.TEXT : Theme.MUTED);
			if (overU) tooltip = open ? "Fold its settings" : "Show its settings";
			hits.add(new Hit(ux - 3, sy - 3, 14, 15, true, b -> {
				if (!unfolded.remove(id)) unfolded.add(id);
			}));
		}
		return y + c.h + GAP;
	}

	/** The favorites star at (sx, sy) for a row, and on Favorites the ▸ that unfolds its settings beside it. */
	private void star(GuiGraphicsExtractor g, String id, boolean starred, boolean main, int sx, int sy, float hover) {
		boolean overStar = inView(mouseY) && Draw.inside(mouseX, mouseY, sx - 3, sy - 3, 14, 15);
		if (starred || hover > 0.05f) {
			Draw.text(g, font, starred ? "★" : "☆", sx, sy + 1, starred ? Theme.accent(sx, sy) : overStar ? Theme.TEXT : Anim.withAlpha(Theme.FAINT, Math.max(hover, 0.4f)));
			if (overStar) tooltip = starred ? "Remove from favorites" : "Add to favorites";
			hits.add(new Hit(sx - 3, sy - 3, 14, 15, true, b -> toggleFavorite(id)));
		}
		if (main) {
			boolean open = unfolded.contains(id);
			int ux = sx - 18;
			boolean overU = inView(mouseY) && Draw.inside(mouseX, mouseY, ux - 3, sy - 3, 14, 15);
			Draw.text(g, font, open ? "▾" : "▸", ux, sy + 1, overU ? Theme.TEXT : Theme.MUTED);
			if (overU) tooltip = open ? "Fold its settings" : "Show its settings";
			hits.add(new Hit(ux - 3, sy - 3, 14, 15, true, b -> {
				if (!unfolded.remove(id)) unfolded.add(id);
			}));
		}
	}

	private int sliderRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description,
			int value, int min, int max, String unit, IntConsumer set) {
		return sliderRow(g, x, y, w, id, label, description, value, min, max, v -> v + unit, set);
	}

	private int sliderRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description,
			int value, int min, int max, java.util.function.IntFunction<String> shown, IntConsumer set) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		int trackW = Math.clamp(w / 4, 80, 130);
		Card c = card(g, id, x, y, w, label, description, trackW + 48, false, 0);
		int tx = x + w - 14 - trackW, ty = y + c.h / 2 - 1;
		float t = anim.to(id + "val", max == min ? 0 : (value - min) / (float) (max - min), 24f);
		boolean active = dragging != null && dragging.id.equals(id);
		Draw.round(g, tx, ty, trackW, 3, 1, Theme.OFF);
		int fill = Math.max(3, Math.round(trackW * t));
		for (int i = 0; i < fill; i += 3) Draw.rect(g, tx + i, ty, Math.min(3, fill - i), 3, Theme.accent(tx + i, ty));
		int kx = tx + Math.round(trackW * t);
		float grow = anim.to(id + "knob", c.hover > 0.5f || active);
		Draw.circle(g, kx, ty + 1, 4 + Math.round(grow), 0xFFFFFFFF);
		Draw.circle(g, kx, ty + 1, 2, Theme.accent(kx, ty));
		Draw.textRight(g, font, shown.apply(value), tx - 10, ty - 3, Theme.TEXT);
		hits.add(new Hit(tx - 6, y + 4, trackW + 12, c.h - 8, true, b -> {
			dragging = new Slider(id, tx, trackW, min, max, set);
			dragging.at(mouseX);
		}));
		return y + c.h + GAP;
	}

	private int segmentRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, String[] labels, int selected, IntConsumer set) {
		// A choice of modes is a feature switch too (Off / Only me / Everyone), so it can be starred like a toggle.
		boolean starred = Config.get().favoriteToggles.contains(id);
		boolean result = searchResult(id, label, description);
		boolean main = favMode && starred || result;
		if (favMode && starred) favGroup = unfolded.contains(id) ? id : null;
		else if (!result && hidden(label, description)) return y;
		if (result) pageCalls++;
		y = heading(g, x, y);
		int segW = 0;
		for (String l : labels) segW = Math.max(segW, font.width(l) + 16);
		int segH = 16, total = segW * labels.length;
		// Too wide to sit beside the words: it goes on its own line under them, as wide as the card.
		boolean below = total > (w - 24) * 0.45f;
		if (below) segW = (w - 24) / labels.length;
		if (below) total = segW * labels.length;
		Card c = card(g, id, x, y, w, label, description, below ? (main ? 40 : 20) : total + (main ? 40 : 20), false, below ? segH + 8 : 0);
		int sx = x + w - 12 - total, sy = below ? y + c.h - segH - 9 : y + (c.h - segH) / 2;
		star(g, id, starred, main, below ? x + w - 22 : sx - 18, below ? y + 8 : y + c.h / 2 - 5, c.hover);
		Draw.round(g, sx, sy, total, segH, 5, Theme.FIELD);
		float at = anim.to(id + "seg", selected, 20f);
		int hx = sx + Math.round(at * segW) + 1;
		Draw.round(g, hx, sy + 1, segW - 2, segH - 2, 4, Theme.accent(hx, sy));
		for (int i = 0; i < labels.length; i++) {
			int bx = sx + i * segW;
			boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, sy, segW, segH);
			int color = i == selected ? 0xFFFFFFFF : hover ? Theme.TEXT : Theme.MUTED;
			Draw.textCentered(g, font, labels[i], bx + segW / 2, sy + 4, color);
			int index = i;
			hits.add(new Hit(bx, sy, segW, segH, true, b -> set.accept(index)));
		}
		return y + c.h + GAP;
	}

	/** A value that steps through choices: left click for the next, right click for the one before. */
	private int choiceRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, String value, IntConsumer cycle) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		String shown = "‹  " + value + "  ›";
		int bw = Math.max(80, font.width(shown) + 16), bh = 16;
		Card c = card(g, id, x, y, w, label, description, bw, false, 0);
		int bx = x + w - 12 - bw, by = y + (c.h - bh) / 2;
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, bh);
		Draw.round(g, bx, by, bw, bh, 5, Anim.lerpColor(Theme.FIELD, Theme.FIELD_HOVER, anim.to(id + "btn", hover)));
		int arrowW = 18;
		boolean overLeft = hover && mouseX < bx + arrowW, overRight = hover && mouseX >= bx + bw - arrowW;
		Draw.textCentered(g, font, value, bx + bw / 2, by + 4, Theme.TEXT);
		Draw.textCentered(g, font, "‹", bx + arrowW / 2, by + 4, overLeft ? Theme.accent(bx, by) : Theme.MUTED);
		Draw.textCentered(g, font, "›", bx + bw - arrowW / 2, by + 4, overRight ? Theme.accent(bx, by) : Theme.MUTED);
		// Later hits win, so the arrows (left = back, right = forward) sit on top of the whole button (forward).
		hits.add(new Hit(bx, by, bw, bh, true, b -> cycle.accept(b == 1 ? -1 : 1)));
		hits.add(new Hit(bx, by, arrowW, bh, true, b -> cycle.accept(-1)));
		hits.add(new Hit(bx + bw - arrowW, by, arrowW, bh, true, b -> cycle.accept(1)));
		return y + c.h + GAP;
	}

	private int buttonRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, String button, Runnable press) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		int bw = Math.max(70, font.width(button) + 20), bh = 16;
		Card c = card(g, id, x, y, w, label, description, bw, false, 0);
		int bx = x + w - 12 - bw, by = y + (c.h - bh) / 2;
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, bh);
		float hov = anim.to(id + "btn", hover);
		int base = Theme.accent(bx, by);
		Draw.round(g, bx, by, bw, bh, 5, Anim.lerpColor(base, Anim.lerpColor(base, 0xFFFFFFFF, 0.25f), hov));
		Draw.textCentered(g, font, button, bx + bw / 2, by + 4, 0xFFFFFFFF);
		hits.add(new Hit(bx, by, bw, bh, true, b -> press.run()));
		return y + c.h + GAP;
	}

	private int keyRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, KeyMapping key, boolean dim) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		boolean waiting = listening == key;
		boolean clicker = key == Zenith.LEFT_KEY || key == Zenith.RIGHT_KEY;
		String name = waiting ? (clicker ? "Press a key or click…" : "Press a key…") : Keys.name(key);
		int bw = Math.max(64, font.width(name) + 18), bh = 16;
		Card c = card(g, id, x, y, w, label, description, bw, dim, 0);
		int bx = x + w - 12 - bw, by = y + (c.h - bh) / 2;
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, bh);
		float hov = anim.to(id + "btn", hover);
		Draw.round(g, bx, by, bw, bh, 5, waiting ? Theme.accentSoft(bx, by, 0.25f) : Anim.lerpColor(Theme.FIELD, Theme.FIELD_HOVER, hov));
		if (waiting) {
			float pulse = 0.55f + 0.45f * (float) Math.sin(Util.getMillis() / 160.0);
			Draw.roundOutline(g, bx, by, bw, bh, 5, Anim.withAlpha(Theme.accent(bx, by), pulse));
		}
		int color = waiting ? Theme.TEXT : key.isUnbound() ? Theme.FAINT : dim ? Theme.MUTED : Theme.TEXT;
		Draw.textCentered(g, font, name, bx + bw / 2, by + 4, color);
		hits.add(new Hit(bx, by, bw, bh, true, b -> listening = waiting ? null : key));
		return y + c.h + GAP;
	}

	/**
	 * A colour picked on one slider: white at the left end, every hue across the middle, black at the right end. The
	 * slider keeps 0 to 1000; the knob sits where the current colour is (or its nearest hue).
	 */
	private int colorRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, int[] palette, int current, IntConsumer set) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		int trackW = Math.clamp(w / 3, 110, 170);
		Card c = card(g, id, x, y, w, label, description, trackW + 34, false, 0);
		int tx = x + w - 14 - trackW, ty = y + c.h / 2 - 3;
		boolean active = dragging != null && dragging.id.equals(id);
		// The strip, a pixel column at a time.
		for (int i = 0; i < trackW; i += 2) Draw.rect(g, tx + i, ty, Math.min(2, trackW - i), 7, slideColor(i * 1000 / Math.max(1, trackW - 1)));
		Draw.roundOutline(g, tx - 1, ty - 1, trackW + 2, 9, 2, 0x40FFFFFF);
		int value = slidePlace(current | 0xFF000000);
		float t = anim.to(id + "val", value / 1000f, 24f);
		int kx = tx + Math.round((trackW - 1) * t);
		float grow = anim.to(id + "knob", c.hover > 0.5f || active);
		Draw.circle(g, kx, ty + 3, 5 + Math.round(grow), 0xFFFFFFFF);
		Draw.circle(g, kx, ty + 3, 3 + Math.round(grow), current | 0xFF000000);
		// The colour itself, as a swatch beside the slider.
		Draw.round(g, tx - 22, ty - 2, 14, 11, 3, 0x60FFFFFF);
		Draw.round(g, tx - 21, ty - 1, 12, 9, 3, current | 0xFF000000);
		hits.add(new Hit(tx - 6, y + 4, trackW + 12, c.h - 8, true, b -> {
			dragging = new Slider(id, tx, trackW, 0, 1000, v -> set.accept(slideColor(v)));
			dragging.at(mouseX);
		}));
		return y + c.h + GAP;
	}

	/** The colour at a place (0 to 1000) on the colour slider: white, then the hues, then black. */
	private static int slideColor(int v) {
		float p = v / 1000f;
		if (p < 0.05f) return 0xFFFFFFFF;
		if (p > 0.95f) return 0xFF000000;
		if (p < 0.10f) return Anim.lerpColor(0xFFFFFFFF, Theme.hsv(0f, 0.72f, 1f), (p - 0.05f) / 0.05f);
		if (p > 0.90f) return Anim.lerpColor(Theme.hsv(0.999f, 0.72f, 1f), 0xFF000000, (p - 0.90f) / 0.05f);
		return Theme.hsv((p - 0.10f) / 0.80f, 0.72f, 1f);
	}

	/** Where a colour sits on the colour slider: white, black, or its hue. */
	private static int slidePlace(int color) {
		int r = color >> 16 & 0xFF, gr = color >> 8 & 0xFF, b = color & 0xFF;
		int mx = Math.max(r, Math.max(gr, b)), mn = Math.min(r, Math.min(gr, b));
		if (mx - mn < 24) return mx > 128 ? 0 : 1000;
		float[] hsv = java.awt.Color.RGBtoHSB(r, gr, b, null);
		return Math.round((0.10f + hsv[0] * 0.80f) * 1000);
	}

	/** A ported feature's text setting: its label and description, with a full-width box to type in underneath. */
	private int textRow(GuiGraphicsExtractor g, int x, int y, int w, String id, TextSetting t) {
		if (hidden(t.name, t.description)) return y;
		y = heading(g, x, y);
		Field field = new Field() {
			public String get() {
				return t.get();
			}

			public void set(String value) {
				t.set(value);
			}

			public int max() {
				return t.maxLength;
			}

			public boolean accepts(String typed) {
				return typed.codePointAt(0) >= 32 && typed.indexOf('§') < 0;
			}

			public void enter() {
				editing = null;
				Features.save();
			}
		};
		Card c = card(g, id, x, y, w, t.name, t.description, 0, false, 24);
		int fy = y + c.h - 26;
		textBox(g, id, x + 12, fy, w - 24, field, "Type here…", t);
		return y + c.h + GAP;
	}

	/** A box to type in; {@code owner} tells which setting it edits, so the right box shows the caret. */
	private void textBox(GuiGraphicsExtractor g, String id, int x, int y, int w, Field field, String hint, Object owner) {
		int h = 16;
		boolean focused = editing != null && java.util.Objects.equals(editingOwner, owner);
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, h);
		float focus = anim.to(id + "focus", focused);
		Draw.round(g, x, y, w, h, 5, Anim.lerpColor(hover ? Theme.FIELD_HOVER : Theme.FIELD, Theme.FIELD_HOVER, focus));
		if (focus > 0.01f) Draw.roundOutline(g, x, y, w, h, 5, Anim.withAlpha(Theme.accent(x, y), focus));
		String value = field.get();
		if (value.isEmpty() && !focused) {
			Draw.text(g, font, hint, x + 7, y + 4, Theme.FAINT);
		} else {
			// Long text shows its end, where you're typing.
			String shown = value;
			while (font.width(shown) > w - 16 && !shown.isEmpty()) shown = shown.substring(1);
			Draw.text(g, font, shown, x + 7, y + 4, Theme.TEXT);
			if (focused && Util.getMillis() / 500 % 2 == 0) Draw.rect(g, x + 8 + font.width(shown), y + 3, 1, 10, Theme.TEXT);
		}
		hits.add(new Hit(x, y, w, h, true, b -> {
			editing = field;
			editingOwner = owner;
		}));
	}

	private Object editingOwner;

	private int addRow(GuiGraphicsExtractor g, int x, int y, int w) {
		if (folded()) return y;
		int h = MIN_CARD;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		int bw = 48, fy = y + (h - 16) / 2;
		textBox(g, "espadd", x + 9, fy, w - 18 - bw - 6, espBox, "Player name…", espBox);
		int bx = x + w - 9 - bw;
		boolean canAdd = !espField.isBlank();
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, fy, bw, 16);
		float hov = anim.to("addbtn", hover && canAdd);
		int base = Theme.accent(bx, fy);
		Draw.round(g, bx, fy, bw, 16, 5, canAdd ? Anim.lerpColor(base, Anim.lerpColor(base, 0xFFFFFFFF, 0.25f), hov) : Theme.OFF);
		Draw.textCentered(g, font, "Add", bx + bw / 2, fy + 4, canAdd ? 0xFFFFFFFF : Theme.FAINT);
		hits.add(new Hit(bx, fy, bw, 16, true, b -> addEspName()));
		return y + h + GAP;
	}

	private void addEspName() {
		String name = espField.trim();
		if (name.isEmpty()) return;
		if (!PlayerEsp.tracking(name)) PlayerEsp.toggle(name);
		espField = "";
	}

	private int playerList(GuiGraphicsExtractor g, int x, int y, int w) {
		if (folded()) return y;
		Config c = Config.get();
		List<String> names = new ArrayList<>(c.espTargets);
		if (names.isEmpty()) {
			Draw.round(g, x, y, w, 44, R, Theme.CARD);
			Draw.textCentered(g, font, c.espAll ? "Everyone is highlighted" : "No players listed yet", x + w / 2, y + 12, Theme.MUTED);
			Draw.textCentered(g, font, Draw.fit(font, "Add one above, or type /esp <name> in chat", w - 20), x + w / 2, y + 25, Theme.FAINT);
			return y + 44 + GAP;
		}
		int pad = 9, chipH = 18, cx = x + pad, cy = y + pad;
		List<int[]> placed = new ArrayList<>();
		for (String n : names) {
			int cw = chipWidth(n);
			if (cx + cw > x + w - pad && cx > x + pad) {
				cx = x + pad;
				cy += chipH + 5;
			}
			placed.add(new int[]{cx, cy, cw});
			cx += cw + 5;
		}
		int h = cy + chipH + pad - y;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		for (int i = 0; i < names.size(); i++) {
			int[] p = placed.get(i);
			drawChip(g, names.get(i), p[0], p[1], p[2], chipH);
		}
		Draw.text(g, font, names.size() + " listed · click × to remove", x + 2, y + h + 5, Theme.FAINT);
		return y + h + 18;
	}

	private int chipWidth(String name) {
		String extra = distance(name);
		return font.width(name) + (extra.isEmpty() ? 0 : font.width(extra) + 5) + 32;
	}

	/** How far a listed player is, when they're near enough to be loaded, e.g. "24m". */
	private String distance(String name) {
		if (minecraft == null || minecraft.level == null || minecraft.player == null) return "";
		for (Player p : minecraft.level.players()) {
			if (p.getGameProfile().name().equalsIgnoreCase(name)) return Math.round(minecraft.player.distanceTo(p)) + "m";
		}
		return "";
	}

	private void drawChip(GuiGraphicsExtractor g, String name, int x, int y, int w, int h) {
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, h);
		float hov = anim.to("chip" + name, hover);
		Draw.round(g, x, y, w, h, 8, Anim.lerpColor(Theme.FIELD, Theme.FIELD_HOVER, hov));
		String dist = distance(name);
		Draw.circle(g, x + 9, y + 9, 2, dist.isEmpty() ? Theme.FAINT : Config.get().espColor);
		Draw.text(g, font, name, x + 15, y + 5, Theme.TEXT);
		if (!dist.isEmpty()) Draw.text(g, font, dist, x + 20 + font.width(name), y + 5, Theme.MUTED);
		int xx = x + w - 12;
		boolean overX = inView(mouseY) && Draw.inside(mouseX, mouseY, xx - 4, y, 14, h);
		Draw.text(g, font, "×", xx, y + 5, overX ? Theme.BAD : Theme.FAINT);
		hits.add(new Hit(xx - 4, y, 14, h, true, b -> PlayerEsp.remove(name)));
	}

	private boolean inView(double my) {
		return my >= viewTop && my < viewBottom;
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (animating) return true;
		if (bindingCommand != null) {
			bindingCommand = null;
			return true;
		}
		searchFocused = false;
		if (listening != null) {
			// Any mouse button can toggle the auto clickers, left and right included; other keys take the middle and side buttons.
			boolean clicker = listening == Zenith.LEFT_KEY || listening == Zenith.RIGHT_KEY;
			if (event.button() >= 2 || clicker) Keys.bind(listening, InputConstants.Type.MOUSE.getOrCreate(event.button()));
			listening = null;
			return true;
		}
		boolean wasEditing = editing != null;
		if (wasEditing) Features.save();
		editing = null;
		int viewH = viewBottom - viewTop;
		if (event.button() == 0 && barH0 > 0 && Draw.inside(event.x(), event.y(), px + pw - 12, viewTop, 11, viewH)) {
			// The scroll bar: grab the thumb where it is, or jump the thumb to the click.
			barGrab = event.y() >= barY0 && event.y() < barY0 + barH0 ? event.y() - barY0 : barH0 / 2.0;
			barDrag = true;
			dragBar(event.y());
			return true;
		}
		if (event.button() == 1 && event.x() > px + SIDEBAR && inView(event.y()) && contentHeight > viewH) {
			// Hold right and drag, like osu!'s song list: the cursor's height is the scroll position. Right click never toggles anything.
			rightDrag = true;
			dragRight(event.y());
			return true;
		}
		if (event.button() == 1 && event.x() > px + SIDEBAR) return true;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (h.scrolls && !inView(event.y())) continue;
			if (Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) {
				h.action.accept(event.button());
				return true;
			}
		}
		if (wasEditing) return true;
		return super.mouseClicked(event, doubleClick);
	}

	private void dragBar(double my) {
		int viewH = viewBottom - viewTop, max = Math.max(0, contentHeight - viewH);
		int travel = Math.max(1, viewH - barH0);
		scroll = (float) Math.clamp((my - barGrab - viewTop) / travel, 0, 1) * max;
	}

	private void dragRight(double my) {
		int viewH = viewBottom - viewTop, max = Math.max(0, contentHeight - viewH), pad = 14;
		scroll = (float) Math.clamp((my - viewTop - pad) / Math.max(1.0, viewH - 2.0 * pad), 0, 1) * max;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (barDrag) {
			dragBar(event.y());
			return true;
		}
		if (rightDrag) {
			dragRight(event.y());
			return true;
		}
		if (dragging != null) {
			dragging.at(event.x());
			return true;
		}
		if (rotating) {
			previewYaw -= (float) dx * 1.3f;
			return true;
		}
		if (rotatingPet) {
			petPreviewYaw -= (float) dx * 1.3f;
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		rotating = false;
		rotatingPet = false;
		barDrag = false;
		rightDrag = false;
		if (dragging != null) {
			dragging = null;
			Config.save();
			Features.save();
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (mx < px + SIDEBAR) {
			sideScroll -= (float) dy * 20;
			return true;
		}
		if (page == Page.PETS && mx >= petBoxX && mx < petBoxX + petBoxW && my >= petBoxY && my < petBoxY + petBoxH) {
			petZoom = Math.clamp(petZoom + Math.round((float) dy * 8), 40, 160);
			return true;
		}
		scroll -= (float) dy * 24;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (bindingCommand != null) {
			bindingCommand.key = key == GLFW.GLFW_KEY_ESCAPE ? -1 : key;
			bindingCommand = null;
			Config.save();
			return true;
		}
		if (listening != null) {
			// Setting a key comes before everything else: the search box never sees it.
			searchFocused = false;
			Keys.bind(listening, key == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(key));
			listening = null;
			return true;
		}
		if (searchFocused || editing == null && !search.isEmpty()) {
			if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
				search = search.substring(0, search.length() - 1);
				scroll = 0;
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE && (!search.isEmpty() || searchFocused)) {
				search = "";
				searchFocused = false;
				scroll = 0;
				return true;
			}
		}
		// Ctrl+V (Cmd+V on Mac) pastes into the box being typed in, or the search box.
		boolean shortcut = (event.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
		if (key == GLFW.GLFW_KEY_V && shortcut && (editing != null || searchFocused)) {
			String clip = minecraft.keyboardHandler.getClipboard();
			if (clip == null) clip = "";
			clip = clip.replace("\r", "").replace('\n', ' ').replace('\t', ' ');
			if (editing != null) {
				StringBuilder v = new StringBuilder(editing.get());
				clip.codePoints().forEach(cp -> {
					String ch = new String(Character.toChars(cp));
					if (v.length() < editing.max() && editing.accepts(ch)) v.append(ch);
				});
				editing.set(v.toString());
			} else {
				search = (search + clip.replace("§", "")).substring(0, Math.min(40, (search + clip.replace("§", "")).length()));
				scroll = 0;
			}
			return true;
		}
		// Ctrl+Backspace clears the box.
		if (key == GLFW.GLFW_KEY_BACKSPACE && shortcut && editing != null) {
			editing.set("");
			return true;
		}
		// Ctrl+F jumps to the search box.
		if (key == GLFW.GLFW_KEY_F && (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
			searchFocused = true;
			editing = null;
			return true;
		}
		if (editing != null) {
			String v = editing.get();
			if (key == GLFW.GLFW_KEY_BACKSPACE && !v.isEmpty()) editing.set(v.substring(0, v.length() - 1));
			else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				Field f = editing;
				f.enter();
				if (f == espBox) editing = espBox;
			} else if (key == GLFW.GLFW_KEY_ESCAPE) {
				editing = null;
				Features.save();
			}
			return true;
		}
		InputConstants.Key menu = KeyMappingHelper.getBoundKeyOf(Zenith.MENU_KEY);
		if (menu.getType() == InputConstants.Type.KEYSYM && menu.getValue() == key) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (editing == null && listening == null && bindingCommand == null) {
			// Typing with nothing else to type into goes to the search box.
			String typed = event.codepointAsString();
			if (Config.get().searchNeedsClick && !searchFocused) return true;
			if (typed.codePointAt(0) >= 32 && typed.indexOf('§') < 0 && search.length() < 40 && (searchFocused || !typed.isBlank())) {
				search += typed;
				searchFocused = true;
				scroll = 0;
			}
			return true;
		}
		if (editing == null) return super.charTyped(event);
		String typed = event.codepointAsString();
		if (editing.accepts(typed) && editing.get().length() < editing.max()) editing.set(editing.get() + typed);
		return true;
	}
}
