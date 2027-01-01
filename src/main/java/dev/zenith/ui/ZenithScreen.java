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
import dev.zenith.channel.ZenithChannel;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.LootPreferences;
import dev.zenith.core.LootShare;
import dev.zenith.core.Staff;
import dev.zenith.feature.CustomNames;
import dev.zenith.share.RainbowNames;
import dev.zenith.feature.Emojis;
import dev.zenith.feature.QuickJoin;
import dev.zenith.feature.ChatCommands;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.PopupEditor;
import dev.zenith.feature.starfall.OrionMob;
import dev.zenith.core.LootPreferences;
import dev.zenith.feature.Dopamine;
import dev.zenith.feature.DopamineBass;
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

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** The settings menu: a sidebar of pages on the left, each page's settings as cards on the right. */
public final class ZenithScreen extends Screen implements dev.zenith.api.Rows {
	/** The sidebar's sections; each holds a few pages and opens to show them. */
	private enum Group {
		NONE(""), GENERAL("General"), CHAT("Chat"), SOCIAL("Social"), SKYBLOCK("DragSim"), LOOT("Items"), VISUALS("Visuals"), CAPES("Cosmetics"), ADDON("");

		String title;

		Group(String title) {
			this.title = title;
		}
	}

	private enum Page {
		FAVORITES("favorites", "Favorites", "Everything you've starred with ☆. Pin your most used to the top; ▸ opens a feature's settings.", Group.NONE),
		GENERAL("general", "Essentials", "AFK mode, auto reconnect, sign keys, off-hand placement, the DragSim quick join button, hotbar scroll lock, your Discord activity, update notices and where Zenith runs.", Group.GENERAL),
		COMMANDS("commands", "Keys and Commands", "Keys that run commands or summon pets, and short commands that stand for longer ones.", Group.GENERAL),
		AFK("afk", "Auto Clicker", "Clicks for you at up to 10 CPS, with its own mode and speed for each mouse button.", Group.GENERAL),
		SOUNDS("sounds", "Sounds", "The wither spawn and dragon growl sounds, Meow mode, and Dopamine and Meowmere mode, which turn the game's sounds into dings or meows.", Group.GENERAL),
		MENUTHEME("menutheme", "Menu", "Themes (seasonal, animated, glass and presets), decorations, colors, the opening animation, search and the menu key.", Group.GENERAL),
		CHATTOOLS("chattools", "General", "Hiding and stacking chat, chat tabs and windows, copy chat, the chat filter, emoji and fake messages.", Group.CHAT),
		CHAT("chat", "Chat Commands", "Commands anyone can type in chat with a ! in front, answered by you automatically. Hover a command to see what it does.", Group.CHAT),
		AUTOW("autow", "Auto W", "Says W when someone activates a live booster.", Group.CHAT),
		NAMES("names", "Names and Alerts", "Alerts for your name and private messages, custom names and gradient names.", Group.CHAT),
		SOCIAL("social", "General", "Your friends list and Zenith friends, boop, hug, poke and slap people, high fives and the profile viewer.", Group.SOCIAL),
		PARTY("party", "Party Finder", "Find or host parties for dragons, wardens, the Disturbed and wormholes, alerts for new ones, and your party on screen.", Group.SOCIAL),
		JOKES("jokes", "Fun", "The arcade, pirate tokens, jumpscares, and big heads and tiny players.", Group.SOCIAL),
		DSGENERAL("dsgeneral", "General", "Damage numbers, waypoints, faded souls and your active pet.", Group.SKYBLOCK),
		SLAYERS("slayers", "Slayers", "The slayer boss panel, the Voidgloom helper, weapon swap, the spawn marker and boss kill times.", Group.SKYBLOCK),
		COMBAT("combat", "End & Rift", "Dragons, the Disturbed, End nodes and the Endstone Protector; then the Rift.", Group.SKYBLOCK),
		TRACKERS("trackers", "Trackers", "Your logs, profits and drop prices.", Group.SKYBLOCK),
		DROPS("drops", "Loot & Drops", "Choose what to see in chat and which drops get an alert or Gamble animation.", Group.SKYBLOCK),
		GAMBLE("gamble", "Drop Gamble", "Gamble for your loot: a prize wheel for Wormhole Cores, and any style for each boss.", Group.SKYBLOCK),
		HIDEDROPS("hidedrops", "Hide Drops", "Keeps the drops you don't care about out of chat.", Group.SKYBLOCK),
		DUNGEONS("dungeons", "Dungeons", "The dungeon map, trails to the rooms still to do, room glow, alerts for keys, and help with terminals, devices and puzzles.", Group.SKYBLOCK),
		MINING("mining", "Mining", "Waypoints for corpses, wormhole cores and the return portal, and the wormhole map.", Group.SKYBLOCK),
		ORION("orion", "Orion", "Orion's Starfall: the constellation panel and star tags, the journal, waypoints, profit and a filter for its chat spam.", Group.SKYBLOCK),
		ADVENT("advent", "Advent Calendar", "Tracks your advent calendar quests on screen. Open the calendar once to read them; Zenith counts your kills until you open it again.", Group.SKYBLOCK),
		ITEMS("items", "General", "Item prices under the lore, your own item looks, and rarity marks on item slots.", Group.LOOT),
		INVENTORY("inventory", "Inventory", "Slot locking and binds, armor swap guard, animated and glass inventory, and your missing accessories.", Group.LOOT),
		RECIPES("recipes", "Recipes", "How items are made and what they're used in: the recipe and uses keys, and the side panel beside menus.", Group.LOOT),
		AUCTION("auction", "Auction", "Auction search and price help, and fire sales.", Group.LOOT),
		STORAGE("storage", "Storage", "A modern storage view (every page at once, with search) and previews of each page when you hover it, plus an inventory preview on screen. Colors follow a theme you pick, or Clear.", Group.LOOT),
		VGENERAL("vgeneral", "General", "The game window, freelook, fullbright, hidden armor, moving resource pack textures, enchantment looks, RGB text and scythe effects.", Group.VISUALS),
		APPEARANCE("appearance", "HUD", "The top bar, the status labels and how they look, and the pop-ups.", Group.VISUALS),
		ARRAYLIST("arraylist", "Array List", "A list of what's switched on, sliding in and out, colored by a flowing theme. Pick what it shows; anything it shows leaves the Status HUD.", Group.VISUALS),
		NAMETAGS("nametags", "Name Tags", "See your own name tag over your head in third person, and badges before the names of everyone playing with Zenith (pick yours here).", Group.VISUALS),
		WORLD("world", "World and Camera", "The third-person camera, Etherwarp outline, block swaps, explosion clouds and ability cooldowns.", Group.VISUALS),
		MEDIA("media", "Media Player", "What's playing on Spotify, YouTube or any other app, on your HUD with its cover, a progress bar and buttons.", Group.VISUALS),
		NAMECOLOR("namecolor", "Name Color", "Your rainbow and gold name, gradients and custom name animations.", Group.CAPES),
		FAVCAPES("favcapes", "Favorite Capes", "The capes you've starred, from every list. Star a cape with the ☆ on its card.", Group.CAPES),
		CAPES("capes", "Zenith Capes", "Animated capes made for Zenith. Pick a shape and a design and see it on the preview. Other Zenith users see yours.", Group.CAPES),
		SPECIALCAPES("specialcapes", "Special Capes", "Capes from clips and art, each fitting Classic and Long flowing.", Group.CAPES),
		LUNARCAPES("lunarcapes", "Lunar Cloaks", "Over 2,000 cloaks, many of them animated. Each downloads when it's first seen. Other Zenith users see yours.", Group.CAPES),
		PARTICLES("particles", "Particles", "Free particle cosmetics for your head, your back and around you, in any colors. Other Zenith users see yours.", Group.CAPES),
		EMOTES("emotes", "Emotes", "Preview the dance and control playback and sharing.", Group.CAPES),
		KILLFX("killfx", "Kill Effects", "An effect and a sound where a mob or boss dies, on your own kills. Only you see it.", Group.CAPES),
		STATUS("status", "Status", "A line over your head that other Zenith users see: your own words, or live values like your purse and held item.", Group.CAPES),
		COLLECTIBLES("collectibles", "Collectibles", "Pirate tokens, golden effects and pirate capes.", Group.CAPES),
		EXT0("", "", "", Group.ADDON),
		EXT1("", "", "", Group.ADDON),
		EXT2("", "", "", Group.ADDON),
		EXT3("", "", "", Group.ADDON),
		EXT4("", "", "", Group.ADDON),
		EXT5("", "", "", Group.ADDON),
		WHATSNEW("whatsnew", "What's New", "Everything that's changed, newest first.", Group.NONE);

		String id, title, description;
		final Group group;
		/** For the slots an add-on fills with its pages. */
		dev.zenith.api.ExtPage ext;

		/** Hands the add-on's pages to the slots, in order. */
		static void sync() {
			Page[] slots = {EXT0, EXT1, EXT2, EXT3, EXT4, EXT5};
			java.util.List<dev.zenith.api.ExtPage> pages = dev.zenith.api.Ext.pages();
			Group.ADDON.title = dev.zenith.api.Ext.pageGroup();
			for (int i = 0; i < slots.length; i++) {
				dev.zenith.api.ExtPage e = i < pages.size() ? pages.get(i) : null;
				slots[i].ext = e;
				slots[i].id = e == null ? "" : e.id();
				slots[i].title = e == null ? "" : e.title();
				slots[i].description = e == null ? "" : e.description();
			}
		}

		boolean shown() {
			return this != GAMBLE && this != HIDEDROPS && (group != Group.ADDON || ext != null && ext.visible());
		}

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
	private static Page page = Page.GENERAL;
	/** The sidebar section that's open; the one holding the page you're on opens with it. */
	private static Group open = Group.GENERAL;

	private final Anim anim = new Anim();
	private final List<Hit> hits = new ArrayList<>();
	/** Each row's card and what middle clicking it does: back to its default. */
	private final List<Hit> resets = new ArrayList<>();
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
	/** The search box's caret and the other end of what's selected in it (past the end means the end); the first letter in view. */
	private int searchCaret = Integer.MAX_VALUE, searchAnchor = Integer.MAX_VALUE, searchFrom;
	/** While searching: the page title to draw before that page's first match, and how many matched. */
	private String pendingHeader;
	private int matches;
	private static final java.util.Set<String> DROPS_ELSEWHERE = java.util.Set.of("anvilSound", "gamble");

	/** Opens the menu on the page with this id. */
	public static ZenithScreen at(String id) {
		for (Page p : Page.values()) if (p.id.equals(id)) page = p == Page.GAMBLE || p == Page.HIDEDROPS ? Page.DROPS : p;
		return new ZenithScreen();
	}

	private boolean searching() {
		return favMode || !search.isBlank();
	}

	/** While drawing the Favorites page: only starred toggles show, and the rows after an unfolded one, up to its section's end. */
	private boolean favMode;
	/** While looking through the pages for what's starred, before any of it is drawn; the page each one is on. */
	private boolean favScan;
	private final java.util.Map<String, Page> favPages = new java.util.LinkedHashMap<>();
	/** The one pinned favorite being drawn, or null; and whether the pinned ones are left out because they're up top. */
	private String favOnly;
	private boolean favPinsAbove;
	/** The sidebar section picked in the tabs on Favorites, or null for all of them. */
	private static Group favTab;
	/** Set for the next card to be one line, its description shown when you hover it. */
	private boolean compact;
	/** The starred toggle whose settings are being shown below it, while drawing Favorites. */
	private String favGroup;
	/** Whether the chat filter's phrases are showing. */
	private boolean filtersOpen;
	/** Starred toggles unfolded on the Favorites page; folded again when you leave it. */
	private final java.util.Set<String> unfolded = new java.util.HashSet<>();

	private Slider dragging;
	/** The cape preview stays still until you drag it round; this is its turn in degrees, kept between openings. */
	public static float previewYaw = 180f;
	private boolean rotating;
	private int headPetTab = -1;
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
		Page.sync();
		if (soundsOn && p != page) MenuSounds.tab();
		// Staff pages are only for staff.
		if (!p.shown()) p = Page.GENERAL;
		boolean samePage = p == page;
		if(!samePage) { refreshGrid=false; sections.clear(); gridChecked=directory=false; detail=null; filterTab=0; tracker=null; returnScroll=0; contentHeight=0; }
		if (p != Page.FAVORITES) unfolded.clear();
		page = p;
		if (p.group != Group.NONE) open = p.group;
		revealNav=true;
		pageFresh = Changelog.isNew(p.id);
		Changelog.seen(p.id);
		if (!samePage) {
			scroll = 0;
			if (pendingLoot != null) {
				pendingLoot = null;
				lootStatus = null;
			}
		}
		scrollShown = scroll;
		anim.set("scroll", scroll);
		editing = null;
		listening = null;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (modelScalePreview()) return;
		// Frosted blurs after the theme is drawn, and a frame can only be blurred once.
		if (frosted()) return;
		// In a world only the blur is the game's: how dark it gets is the dim setting, the same for every theme.
		if (minecraft.level != null) extractBlurredBackground(g);
		else super.extractBackground(g, mouseX, mouseY, delta);
	}

	/** How dark the game goes behind the menu with this theme, in percent. */
	private static int dim() {
		Config c = Config.get();
		// The Glass themes start as dark as the Friends menu.
		return c.menuThemeDim.getOrDefault(Theme.current().name(), glassy() ? 35 : c.menuDim);
	}

	/** Frosted glass needs a world behind it: on the title screen the game has already blurred. */
	public boolean modelScalePreview() {
		return minecraft != null && minecraft.level != null && (page == Page.VGENERAL || unfolded.contains("modelScale")) && dev.zenith.feature.ModelScale.preview();
	}

	private boolean frosted() {
		return !modelScalePreview() && glass() && minecraft.level != null;
	}

	/** One of the Glass themes, which look like the Friends menu. */
	private static boolean glassy() {
		return Theme.isGlass(Theme.current());
	}

	private static boolean glass() {
		return glassy() ? Config.get().glassFrosted : Config.get().menuFrosted;
	}

	private static int frostiness() {
		return glassy() ? Config.get().glassFrost : Config.get().menuFrost;
	}

	private static int tint() {
		return Math.round(Math.clamp(glassy() ? Config.get().glassTint : Config.get().menuGlass, 10, 90) * 2.55f);
	}

	/** The Friends menu's panel: a gradient from top to bottom, see-through when frosted. */
	private void glassPanel(GuiGraphicsExtractor g, int x, int w) {
		MenuTheme t = Theme.current();
		float alpha = frosted() ? tint() / 255f : 1f;
		Draw.round(g, x - 3, py, w + 6, ph + 5, 12, 0x24000000);
		FriendsScreen.gradient(g, x, py, w, ph, R + 2, Anim.withAlpha(Theme.glassBase(t, false), alpha), Anim.withAlpha(Theme.glassBase(t, true), alpha));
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
		minecraft.options.menuBackgroundBlurriness().set(modelScalePreview() ? 0 : frosted() ? frostiness() : Config.get().menuBlur);
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		anim.frame();
		hits.clear();
		resets.clear();
		tooltip = null;
		this.mouseX = mouseX;
		sectionRowsShown.putAll(sectionRows);
		this.mouseY = mouseY;

		Theme.refresh();
		// The cape preview pops out of the menu's right side: the menu moves left to make room for it.
		boolean tabWanted = capeTabSeen;
		capeTabSeen = false;
		float tabOpen = anim.to("capetab", tabWanted ? 1f : 0f, 14f);
		int shift = Math.round((TAB_W + TAB_GAP) * tabOpen);
		pw = modelScalePreview() && width >= 560 ? Math.min(560, width * 3 / 4) : Math.min(600, width - 20 - shift);
		ph = Math.min(390, height - 20);
		px = modelScalePreview() ? 10 : (width - pw - shift) / 2;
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
		dev.zenith.feature.RgbEverything.menu = Config.get().menuRgbText;
		if (glassy()) {
			Theme.glassTop = py;
			Theme.glassSpan = ph;
		}
		int[] saved = {Theme.CARD, Theme.CARD_HOVER, Theme.FIELD, Theme.FIELD_HOVER, Theme.OFF, Theme.LINE};
		try {
			if (!modelScalePreview()) Draw.rect(g, 0, 0, width, height, minecraft.level == null ? Theme.SCRIM : Math.round(dim() * 2.55f) << 24 | (glassy() ? 0x030712 : 0));
			if (frosted()) MenuBlur.request(Math.round(px + pw * (1 - scale) / 2), Math.round(py + lift + ph * (1 - scale) / 2), Math.round(pw * scale), Math.round(ph * scale),
					R + 2, frostiness(), Config.get().menuBlur);
			int tabW = Math.round(TAB_W * tabOpen);
			if (frosted() && tabW >= 12) {
				float mid = px + pw / 2f;
				MenuBlur.requestSecond(Math.round(mid + (px + pw + TAB_GAP - mid) * scale), Math.round(py + lift + ph * (1 - scale) / 2), Math.round(tabW * scale), Math.round(ph * scale), Math.min(R + 2, tabW / 2));
			}
			boolean glassy = glassy();
			if (!glassy) for (int i = 3; i >= 1; i--) Draw.round(g, px - i * 2, py - i * 2 + 2, pw + i * 4, ph + i * 4, R + i * 2, 0x14000000);
			boolean frost = glass();
			if (!frost && !glassy) Draw.round(g, px, py, pw, ph, R + 2, Theme.PANEL);
			int bright = Math.round(Math.clamp(Config.get().menuClipBright, 20, 100) * 2.55f);
			int clipColor = 0xFF000000 | bright << 16 | bright << 8 | bright;
			boolean elysia = Theme.current() == MenuTheme.ELYSIA && Config.get().elysiaVideo;
			boolean akaliVideo = Theme.current() == MenuTheme.FIRESTARTER && Config.get().akaliArt || elysia;
			if (akaliVideo) {
				// The whole menu is the clip (Akali, or Elysia's), kept dark enough to read the text over it.
				akaliVideo = elysia ? dev.zenith.cape.ThemeVideo.elysia(Config.get().elysiaVariant).draw(g, px, py, pw, ph, R + 2, clipColor)
						: dev.zenith.cape.ThemeVideo.akali().draw(g, px, py, pw, ph, R + 2, clipColor);
				if (akaliVideo) {
					Theme.CARD = Theme.CARD & 0xFFFFFF | 0xA0000000;
					Theme.CARD_HOVER = Theme.CARD_HOVER & 0xFFFFFF | 0xB8000000;
					Theme.FIELD = Theme.FIELD & 0xFFFFFF | 0xB0000000;
					Theme.FIELD_HOVER = Theme.FIELD_HOVER & 0xFFFFFF | 0xC0000000;
					if (!frost) {
						Draw.round(g, px, py, pw, ph, R + 2, 0x22000000);
						for (int i = 0; i < 16; i++) Draw.rect(g, px + 4, py + ph * i / 16, pw - 8, ph / 16 + 1, (i * 2) << 24);
					}
				}
			}
			if (akaliVideo) {
				// A soft shade behind the page's heading, so it reads over a bright clip.
				for (int i = 0; i < 20; i++) Draw.rect(g, px + SIDEBAR, py + 2 + i * 3, pw - SIDEBAR - 2, 3, Math.min(150, (20 - i) * 11) << 24);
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
			if (frost) {
				// Everything drawn so far goes behind the glass.
				if (frosted()) {
					g.nextStratum();
					g.blurBeforeThisStratum();
				}
				if (!glassy) Draw.round(g, px, py, pw, ph, R + 2, tint() << 24 | Theme.PANEL & 0xFFFFFF);
				Theme.CARD = Theme.CARD & 0xFFFFFF | 0x70000000;
				Theme.CARD_HOVER = Theme.CARD_HOVER & 0xFFFFFF | 0x98000000;
				Theme.FIELD = Theme.FIELD & 0xFFFFFF | 0x88000000;
				Theme.FIELD_HOVER = Theme.FIELD_HOVER & 0xFFFFFF | 0xA8000000;
				sideCol = 0x48000000;
			}
			if (glassy) {
				glassPanel(g, px, pw);
				Theme.CARD = 0x46050914;
				Theme.CARD_HOVER = 0x24FFFFFF;
				Theme.FIELD = 0x40000000;
				Theme.FIELD_HOVER = 0x30FFFFFF;
				Theme.OFF = 0x40FFFFFF;
				Theme.LINE = 0x21FFFFFF;
				sideCol = 0x30050914;
			}
			// One shape with square right corners: a wider rounded box cut at the divider. (A rounded box with a strip laid
			// over its right edge drew that strip twice, a dark band when the sidebar is see-through.)
			g.enableScissor(px, py, px + SIDEBAR, py + ph);
			Draw.round(g, px, py, SIDEBAR + R + 4, ph, R + 2, sideCol);
			g.disableScissor();
			// A faint sheen fading down from the very top (it started 10 pixels down, which left a darker strip above it).
			if (!glassy) for (int i = 0; i < 14; i++) {
				int top = i == 0 ? py + 2 : py + i * 4, bottom = py + (i + 1) * 4;
				int inset = i == 0 ? R : 1;
				Draw.rect(g, px + inset, top, SIDEBAR - inset, bottom - top, Math.max(0, 11 - i) << 24 | 0xFFFFFF);
			}
			if (Theme.current() == MenuTheme.FIRESTARTER && Config.get().akaliArt && !akaliVideo) {
				int aw = SIDEBAR - 6, ah = Math.min(ph - 8, Math.round(aw * 1.6f));
				dev.zenith.cape.CapeThumb.backdrop(g, "akali_1", px + 3, py + ph - ah - 3, aw, ah, 0x58);
			}
			Draw.rect(g, px + SIDEBAR, py, 1, ph, Theme.LINE);
			Draw.roundOutline(g, px, py, pw, ph, R + 2, glassy ? 0x38FFFFFF : 0x30FFFFFF);
			// A thin accent line along the top, which shows off a rainbow nicely.
			if (Theme.current() != MenuTheme.FIRESTARTER && !glassy) {
				if (Config.get().accentMode == Config.AccentMode.RAINBOW) rainbowBorder(g);
				else for (int i = 0; i < pw - 16; i += 4) Draw.rect(g, px + 8 + i, py, Math.min(4, pw - 16 - i), 1, Theme.accent(px + 8 + i, py));
			}
			Theme.snow(g, px + SIDEBAR, py, pw - SIDEBAR, ph);
			sidebar(g);
			content(g);
			ThemeFx.foreground(g, px, py, pw, ph, akaliVideo);
			if (!Config.get().themeDecorations) Theme.decorations(g, px, py, pw, ph);
			capeTab(g, px + pw + TAB_GAP, Math.round(TAB_W * tabOpen), tabOpen);
			drawPicker(g);
			if (tooltip != null && picker == null) Draw.tooltip(g, font, tooltip, mouseX, mouseY, width, height);
		} finally {
			Draw.alpha = 1f;
			dev.zenith.feature.RgbEverything.menu = false;
			Theme.glassTop = Theme.glassSpan = 0;
			pose.popMatrix();
			Theme.CARD = saved[0]; Theme.CARD_HOVER = saved[1]; Theme.FIELD = saved[2]; Theme.FIELD_HOVER = saved[3]; Theme.OFF = saved[4]; Theme.LINE = saved[5];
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
			case GLASS_SAKURA -> "Glass Sakura";
			case GLASS_RAINBOW -> "Glass Rainbow";
			case GLASS_GALAXY -> "Glass Galaxy";
			case GLASS_OCEAN -> "Glass Ocean";
			case GLASS_AURORA -> "Glass Aurora";
			case GLASS_EMBER -> "Glass Ember";
			case GLASS_SNOWFALL -> "Glass Snowfall";
			case GLASS_MIDNIGHT -> "Glass Midnight";
			case GLASS_CUSTOM -> "Glass Custom";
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
			if (revealNav && open==grp && t>.94f) {
				int current=Math.max(0,inside.indexOf(page));
				int anchor=y-start+current*(row+2);
				sideScroll=Math.clamp(sideScroll,Math.max(0,anchor+row+7-(navBottom-navTop)),Math.max(0,anchor-23));
				revealNav=false;
			}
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
			Scrollbar.draw(g,px+SIDEBAR-5,navTop,navBottom-navTop,sideHeight,shownScroll,v -> {sideScroll=v; anim.set("sidescroll",v);});
		}
		footer(g, x, w);
	}

	private static final int FOOTER = 38;
	private int navTop, navBottom, sideHeight, clipBottom = Integer.MAX_VALUE;
	private float sideScroll;
	private boolean revealNav=true;

	/** Whether a sidebar row at y, h high, can be clicked: enough of it shows in the list to aim at. */
	private boolean navClickable(int y, int h) {
		return Math.min(y + h, navLimit()) - Math.max(y, navTop) >= 3;
	}

	private int navLimit() {
		return Math.min(navBottom, clipBottom);
	}

	/** The click area for a sidebar row: only the part that shows, so what's hidden under it stays its own. */
	private Hit navHit(int x, int y, int w, int h, Consumer<Integer> action) {
		int top = Math.max(y, navTop);
		return new Hit(x, top, w, Math.min(y + h, navLimit()) - top, false, action);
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
		if (navClickable(y, h)) hits.add(navHit(x, y, w, h, b -> {
			if (soundsOn) MenuSounds.category();
			open = isOpen ? Group.NONE : grp;
			revealNav=!isOpen;
		}));
		return y + h + 1;
	}

	/** One page in the sidebar, {@code indent} pixels in. */
	private int navItem(GuiGraphicsExtractor g, Page p, int x, int y, int w, int h, int indent) {
		x += indent;
		w -= indent;
		boolean hover = Draw.inside(mouseX, mouseY, x, y, w, h) && navClickable(y, h) && mouseY >= navTop && mouseY < navLimit();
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
		if (clickable) hits.add(navHit(x, y, w, h, b -> {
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
		Draw.outline(g, px, py, pw, ph, R + 2, Theme::accent);
	}

	private void toggleFavorite(String toggleId) {
		var favs = Config.get().favoriteToggles;
		if (!favs.remove(toggleId)) favs.add(toggleId);
		else Config.get().pinnedFavorites.remove(toggleId);
		Config.save();
	}

	/** Whether a starred row belongs in the part of Favorites being drawn. */
	private boolean favShown(String id) {
		if (favScan) {
			favPages.putIfAbsent(id, renderingPage);
			return false;
		}
		if (favPages.get(id) != renderingPage) return false;
		return favOnly != null ? favOnly.equals(id) : !(favPinsAbove && Config.get().pinnedFavorites.contains(id));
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
			case GENERAL -> dev.zenith.feature.Afk.active() || c.offhandBlock || c.hotbarScrollLock || c.discordPresence || on(Category.UTILITY, f -> !AUCTIONS.contains(f.id));
			case AFK -> c.clickerEnabled && (c.leftMode != ClickMode.OFF || c.rightMode != ClickMode.OFF);
			case CHATTOOLS -> c.emojiEnabled || on(Category.CHAT, f -> !ALERTS.contains(f.id) && !f.id.equals("hideDrops") && !f.id.equals("closeMisses") && !f.id.equals("debugMessages"));
			case NAMES -> c.customNamesEnabled || on(Category.CHAT, f -> ALERTS.contains(f.id));
			case AUTOW -> c.autoWEnabled;
			case SOCIAL -> c.autoBoopBack || c.highFive;
			case PARTY -> on(Category.SOCIAL, f -> true);
			case JOKES -> c.pirateToken || c.jumpscares || c.playerSize != Config.PlayerSize.OFF;
			case DSGENERAL -> c.damageNumbers || listed(DS_GENERAL);
			case SLAYERS -> listed(SLAYER_IDS);
			case DUNGEONS -> on(Category.DUNGEONS, f -> true);
			case ITEMS -> c.rarityMarks || on(Category.ITEMS, f -> true);
			case DROPS -> on(Category.GENERAL, f -> !DROPS_ELSEWHERE.contains(f.id)) || Gamble.picked() || listed(List.of("hideDrops", "closeMisses", "debugMessages"));
			case GAMBLE -> Gamble.picked();
			case AUCTION -> c.firesaleAuto || on(Category.UTILITY, f -> AUCTIONS.contains(f.id));
			case VGENERAL -> c.hideArmor != Config.ArmorHide.OFF || c.fullbright;
			case CHAT -> c.chatCommandsEnabled;
			case MINING -> Features.in(Category.MINING).stream().anyMatch(f -> !ORION_IDS.contains(f.id) && f.enabled());
			case ORION -> listed(ORION_IDS);
			case COMBAT -> listed(END_IDS) || on(Category.RIFT, f -> true);
			case HIDEDROPS -> listed(java.util.List.of("hideDrops", "closeMisses", "debugMessages"));
			case INVENTORY -> on(Category.INVENTORY, f -> !f.id.equals("auctionTotal") && !f.id.equals("recipeViewer"));
			case RECIPES -> listed(java.util.List.of("recipeViewer"));
			case WORLD -> Features.in(Category.WORLD).stream().anyMatch(Feature::enabled);
			case TRACKERS -> on(Category.TRACKERS, f -> f instanceof dev.zenith.feature.price.Tracker || f.id.equals("collectionLog") || f.id.equals("dryStreaks") || f.id.equals("sessionRecap") || f.id.equals("achievements"));
			case STORAGE -> c.storagePreview || c.invPreview;
			case ADVENT -> c.adventTracker && c.adventHud && !dev.zenith.feature.Advent.shown().isEmpty();
			case EXT0, EXT1, EXT2, EXT3, EXT4, EXT5 -> p.ext != null && p.ext.marked();
			case SOUNDS -> c.dopamine || c.meowmere || c.meowMode || c.witherSound != 0 || listed(java.util.List.of("anvilSound"));
			case COMMANDS -> !c.commandBinds.isEmpty() || !c.aliases.isEmpty() || !c.petBinds.isEmpty();
			case FAVCAPES -> c.favoriteCapes.contains(c.capeId);
			case NAMECOLOR -> c.gradientNames || c.customNamesEnabled;
			case COLLECTIBLES -> !c.unlocks.isEmpty();
			case EMOTES -> dev.zenith.feature.emote.Emotes.on();
			case KILLFX -> Features.in(Category.COSMETICS).stream().anyMatch(f -> !f.id.equals("emotes") && f.enabled());
			case PARTICLES -> !c.fxHead.style.isEmpty() || !c.fxBack.style.isEmpty() || !c.fxAura.style.isEmpty();
			case STATUS -> c.statusOn;
			case ARRAYLIST -> c.arrayList;
			case MEDIA -> c.mediaPlayer;
			case CAPES, SPECIALCAPES -> dev.zenith.cape.Capes.mine() != null && !dev.zenith.cape.LunarCapes.is(dev.zenith.cape.Capes.mine());
			case LUNARCAPES -> dev.zenith.cape.LunarCapes.is(dev.zenith.cape.Capes.mine());
			case NAMETAGS -> c.ownNameTag || c.badges;
			case FAVORITES, APPEARANCE, MENUTHEME, WHATSNEW -> false;
		};
		return live ? Theme.GOOD : Theme.FAINT;
	}

	private final java.util.LinkedHashSet<String> sections = new java.util.LinkedHashSet<>();
	private boolean directory,gridChecked,hasIntro;
	private int filterTab,layoutStart;
	private String detail;
	private final java.util.Map<String,Boolean> cards=new java.util.LinkedHashMap<>();
	private String sectionLabel;
	private boolean refreshGrid;
	private float returnScroll;
	private String tracker;
	private boolean profitTab;

	private void resetPosition(float position) {
		scroll = scrollShown = position;
		contentHeight = 0;
		anim.set("scroll",scroll);
	}
	private void toggleDirectory() {
		if (page==Page.TRACKERS) {
			tracker=null;
			resetPosition(returnScroll);
		} else if(detail!=null) {
			detail=null;
			directory=true;
			refreshGrid=true;
			resetPosition(returnScroll);
		} else {
			if (!directory) returnScroll=scroll;
			directory=!directory;
			resetPosition(directory?0:returnScroll);
		}
	}
	private void shortcut(GuiGraphicsExtractor g,int x,int y,int w,int h,String label,String help,boolean fixed,Runnable action) {
		boolean hover=(fixed || inView(mouseY)) && Draw.inside(mouseX,mouseY,x,y,w,h);
		Draw.round(g,x,y,w,h,5,hover?Theme.CARD_HOVER:Theme.CARD);
		int mid=y+(h-8)/2;
		int labelRoom=w<34?w-6:w-21;
		float fontScale=Math.clamp(labelRoom/(float)Math.max(1,font.width(label)),.82f,1f);
		int room=(int)(labelRoom/fontScale), color=hover?Theme.accent(x,y):Theme.TEXT;
		if(h>=22 && font.width(label)>room) {
			List<String> lines=Draw.wrap(font,label,room);
			for(int line=0;line<Math.min(2,lines.size());line++)
				Draw.textScaled(g,font,Draw.fit(font,lines.get(line),room),x+7,mid-4+line*9,fontScale,color);
		} else Draw.textScaled(g,font,Draw.fit(font,label,room),x+7,mid+4*(1-fontScale),fontScale,color);
		if(w>=34) Draw.textRight(g,font,"›",x+w-6,mid,Theme.accent(x,y));
		if(hover) tooltip=help==null?label:font.width(label)>labelRoom?label+" · "+help:help;
		hits.add(new Hit(x,y,w,h,!fixed,b -> { if(b==0) action.run(); }));
	}
	private int pageTabs(GuiGraphicsExtractor g,int x,int y,int w,int current,IntConsumer choose,String... labels) {
		int cell=(w+5)/labels.length;
		for(int n=0;n<labels.length;n++) {
			int id=n,left=x+n*cell,tw=cell-5;
			boolean active=n==current,hover=inView(mouseY)&&Draw.inside(mouseX,mouseY,left,y,tw,19);
			Draw.round(g,left,y,tw,19,5,active?Anim.withAlpha(Theme.accent(left,y),.32f):hover?Theme.CARD_HOVER:Theme.CARD);
			Draw.textCentered(g,font,Draw.fit(font,labels[n],tw-4),left+tw/2,y+6,active?Theme.TEXT:Theme.MUTED);
			hits.add(new Hit(left,y,tw,19,true,b->{ if(b==0) { choose.accept(id); resetPosition(0); } }));
		}
		return y+25;
	}
	private int sectionIndex(GuiGraphicsExtractor g,int x,int y,int w) {
		int cols=w>=360?3:2, cell=(w+5)/cols,i=0;
		if(!cards.isEmpty()) y=pageTabs(g,x,y,w,filterTab,id->filterTab=id,"All","Enabled","Disabled");
		List<String> names=new ArrayList<>(sections);
		if(hasIntro) names.addFirst("");
		for(String label:names) {
			Boolean enabled=cards.get(label);
			if(filterTab!=0 && (enabled==null || enabled!=(filterTab==1))) continue;
			int left=x+i%cols*cell,top=y+i/cols*29;
			shortcut(g,left,top,cell-5,24,label.isEmpty()?"Overview":label,sectionDescs.get(page.id+"/"+label),false,()->{
				returnScroll=scroll;
				detail=label;
				directory=false;
				resetPosition(0);
			});
			Draw.round(g,left+1,top+7,2,10,1,enabled==null?Theme.accent(left,top):enabled?Theme.GOOD:Theme.FAINT);
			i++;
		}
		if(i==0) Draw.textCentered(g,font,"No matching features",x+w/2,y+7,Theme.MUTED);
		return y+((i+cols-1)/cols)*29;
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
		boolean back=page==Page.TRACKERS && tracker!=null;
		boolean index=!searching() && (page==Page.TRACKERS ? back : sections.size()>1);
		if(index) {
			shortcut(g,x,py+28,back?82:70,17,back?"All trackers":directory?"List":detail!=null?"Back":"Sections",
				back?"Choose another tracker":directory?"Show the full list":"Jump to any section on this page",true,this::toggleDirectory);
			String line=back?tracker:directory?"Choose a section":detail!=null?(detail.isEmpty()?"Overview":detail):description;
			if(!back && !directory && detail==null && font.width(line)>w-78) line=sections.size()+" sections";
			int gap=back?90:78;
			Draw.text(g,font,Draw.fit(font,line,w-gap),x+gap,py+33,Theme.MUTED);
			if(Draw.inside(mouseX,mouseY,x+gap,py+28,w-gap,17)) tooltip=back||directory?line:description;
		}
		List<String> desc = index?List.of():Draw.wrap(font,description,w);
		int dy = py + (index?46:32);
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
		else if(directory && !refreshGrid) y = sectionIndex(g,x,y,w);
		else {
			if(detail==null) { sections.clear(); cards.clear(); hasIntro=false; layoutStart=y; }
			y = render(page,g,x,y,w);
			refreshGrid=false;
			if(!gridChecked) {
				gridChecked=true;
				if(page!=Page.TRACKERS && sections.size()>=4 && jumpKey==null && jumpRow==null) {
					directory=true;
					returnScroll=scroll;
					resetPosition(0);
				}
			}
		}
		g.disableScissor();
		contentHeight = y - start + 6;
		if (jumpKey != null || jumpRow != null) {
			// Now its place is known: put that section at the top.
			if (jumpTop >= 0) {
				scroll = Math.clamp(jumpTop - start - 4, 0, Math.max(0, contentHeight - viewH));
				scrollShown = scroll;
				anim.set("scroll", scroll);
			}
			jumpKey = null;
			jumpRow = null;
			jumpTop = -1;
		}

		if (contentHeight > viewH) {
			int barH = Math.max(18, viewH * viewH / contentHeight);
			int barY = viewTop + Math.round((viewH - barH) * (scrollShown / (contentHeight - viewH)));
			barY0 = barY;
			barH0 = barH;
			boolean hot = barDrag || (Draw.inside(mouseX, mouseY, px + pw - 11, viewTop, 10, viewH));
			int bw = hot ? 7 : 5;
			Draw.round(g, px + pw - 4 - bw, barY, bw, barH, 2, barDrag || hot ? Theme.accent(px,barY) : 0xADCBD2EB);
		} else {
			barH0 = 0;
		}
	}

	private int render(Page p, GuiGraphicsExtractor g, int x, int y, int w) {
		sectionFolded = !searching() && !favMode && detail!=null && !detail.isEmpty();
		sectionKey = null;
		sectionLabel=null;
		renderingPage = p;
		searchGroup = null;
		searchPageWide = false;
		pageCalls = 0;
		return switch (p) {
			case GENERAL -> generalPage(g, x, y, w);
			case COMMANDS -> commandsPage(g, x, y, w);
			case AFK -> clickerPage(g, x, y, w);
			case SOUNDS -> soundsPage(g, x, y, w);
			case MENUTHEME -> menuThemePage(g, x, y, w);
			case CHATTOOLS -> chatToolsPage(g, x, y, w);
			case CHAT -> chatPage(g, x, y, w);
			case AUTOW -> autoWPage(g, x, y, w);
			case GAMBLE -> gamblePage(g, x, y, w);
			case NAMES -> namesPage(g, x, y, w);
			case SOCIAL -> socialPage(g, x, y, w);
			case PARTY -> featurePage(g, x, y, w, Category.SOCIAL, f -> true);
			case JOKES -> jokesPage(g, x, arcadePage(g, x, y, w), w);
			case DSGENERAL -> dragSimPage(g, x, y, w);
			case SLAYERS -> listedPage(g, x, y, w, SLAYER_IDS);
			case TRACKERS -> trackersPage(g,x,y,w);
			case DUNGEONS -> {
				int yy = featurePage(g, x, y, w, Category.DUNGEONS, f -> !SOLVER_IDS.contains(f.id));
				yield featurePage(g, x, divider(g, x, yy, w, "Solvers"), w, Category.DUNGEONS, f -> SOLVER_IDS.contains(f.id));
			}
			case HIDEDROPS -> listedPage(g, x, y, w, java.util.List.of("hideDrops", "closeMisses", "debugMessages"));
			case MINING -> miningPage(g, x, y, w);
			// Orion Profit is a tracker too, so a search, which already finds it there, leaves it out here.
			case ORION -> {
				int yy = listedPage(g, x, y, w, ORION_IDS);
				yy = orionAlerts(g, x, yy, w);
				yield searching() ? yy : listedPage(g, x, yy, w, List.of("orionProfit"));
			}
			case COMBAT -> featurePage(g, x, divider(g, x, listedPage(g, x, y, w, END_IDS), w, "Rift"), w, Category.RIFT);
			case INVENTORY -> featurePage(g, x, y, w, Category.INVENTORY, f -> !f.id.equals("auctionTotal") && !f.id.equals("recipeViewer"));
			case RECIPES -> listedPage(g, x, y, w, java.util.List.of("recipeViewer"));
			case WORLD -> featurePage(g, x, y, w, Category.WORLD, f -> !f.id.equals("abilityCooldowns"));
			case ADVENT -> adventPage(g, x, y, w);
			case ITEMS -> itemsPage(g, x, y, w);
			case DROPS -> {
				int yy = lootPage(g, x, y, w);
				yy = featurePage(g, x, yy, w, Category.GENERAL, f -> !DROPS_ELSEWHERE.contains(f.id));
				yy = listedPage(g, x, yy, w, List.of("hideDrops", "closeMisses", "debugMessages", "gamble"));
				Config c = Config.get();
				yy = section(g, x, yy, "Drop scenes");
				yy = toggleRow(g, x, yy, w, "dropscenes", "Drop scenes", "A few special drops, like Necron's Handle, Phoenix and the cores, play a full-screen scene: the world dims, light gathers behind the item and it lands on the beat. The HUD hides while it plays.", c.dropScenes, v -> c.dropScenes = v);
				if (c.dropScenes) yy = toggleRow(g, x, yy, w, "scenemedia", "Pause music and video", "Pauses what's playing on your computer (Spotify, a video, a browser tab) while a scene plays, and plays it again after. Windows only. It pauses only what is playing.", c.sceneMedia, v -> c.sceneMedia = v);
				if (c.dropScenes) yy = toggleRow(g, x, yy, w, "dropscenesnd", "Scene sounds", "Each scene's own sounds, timed to the animation.", c.dropSceneSounds, v -> c.dropSceneSounds = v);
				if (c.dropScenes) {
					yy = toggleRow(g, x, yy, w, "scnecron", "Necron's Handle scene", "Play the scene for Necron's Handle drops.", c.sceneNecron, v -> c.sceneNecron = v);
					yy = toggleRow(g, x, yy, w, "scphoenix", "Phoenix scene", "Play the scene for Phoenix pet drops.", c.scenePhoenix, v -> c.scenePhoenix = v);
					yy = toggleRow(g, x, yy, w, "scegg", "Golden Egg scene", "Play the scene for Golden Egg drops.", c.sceneEgg, v -> c.sceneEgg = v);
					yy = toggleRow(g, x, yy, w, "scvoid", "Void Core scene", "Play the scene for Void Core drops.", c.sceneVoid, v -> c.sceneVoid = v);
					yy = toggleRow(g, x, yy, w, "scheart", "Warden Heart scene", "Play the scene for Warden Heart drops.", c.sceneHeart, v -> c.sceneHeart = v);
					yy = toggleRow(g, x, yy, w, "scjudge", "Judgement Core scene", "Play the scene for Judgement Core drops.", c.sceneJudgement, v -> c.sceneJudgement = v);
					yy = toggleRow(g, x, yy, w, "scfrozen", "Frozen Core scene", "Play the scene for Frozen Core drops.", c.sceneFrozen, v -> c.sceneFrozen = v);
					yy = toggleRow(g, x, yy, w, "scwarden", "Warden Core scene", "Play the scene for Warden Core drops.", c.sceneWarden, v -> c.sceneWarden = v);
				}
				yy = buttonRow(g, x, yy, w, "dropscenepv", "Preview scenes", "Closes the menu and plays a scene over the game. Right-click for the next one, left-click to replay, Esc to come back.", "Preview",
						() -> minecraft.setScreen(new DropPreviewScreen(this, DropPreviewScreen.Kind.SCENE)));
				yield yy;
			}
			case AUCTION -> auctionPage(g, x, y, w);
			case STORAGE -> storagePage(g, x, y, w);
			case VGENERAL -> visualGeneralPage(g, x, y, w);
			case APPEARANCE -> appearancePage(g, x, y, w);
			case ARRAYLIST -> arrayListPage(g, x, y, w);
			case NAMETAGS -> nameTagsPage(g, x, y, w);
			case MEDIA -> mediaPage(g, x, y, w);
			case FAVCAPES -> favoriteCapesPage(g, x, y, w);
			case CAPES -> capesPage(g, x, y, w, false);
			case SPECIALCAPES -> capesPage(g, x, y, w, true);
			case LUNARCAPES -> lunarCapesPage(g, x, y, w);
			case EMOTES -> {
				int yy=buttonRow(g,x,y,w,"emoteOpen","Emote studio","Rotate the preview or scrub through the dance.","Open",EmoteScreen::open);
				yield listedPage(g,x,yy,w,List.of("emotes"));
			}
			case KILLFX -> featurePage(g, x, y, w, Category.COSMETICS, f -> !f.id.equals("emotes"));
			case PARTICLES -> {
				int yy = buttonRow(g, x, y, w, "fxopen", "Choose particles", "Pick a head, back and aura effect with a live preview, and color each one.", "Open",
						() -> minecraft.setScreen(new ParticlesScreen(this)));
				yield toggleRow(g, x, yy, w, "fxothers", "Show other players' particles", "See the particle cosmetics other Zenith users wear.", Config.get().fxOthers, v -> Config.get().fxOthers = v);
			}
			case STATUS -> {
				int yy = toggleRow(g, x, y, w, "statuson", "Status over your head", "Shows your picked status to you in third person and to every Zenith user. What it holds (purse, held item and so on) is shared with them.", Config.get().statusOn, v -> {
					Config.get().statusOn = v;
					dev.zenith.feature.Status.refresh();
				});
				yield buttonRow(g, x, yy, w, "statusopen", "Edit status", "Preview your nameplate, add live values and customize colors, symbols and frames.", "Open",
						() -> minecraft.setScreen(new StatusScreen(this)));
			}
			case NAMECOLOR -> nameColorPage(g, x, y, w);
			case COLLECTIBLES -> collectiblesPage(g, x, y, w);
			case EXT0, EXT1, EXT2, EXT3, EXT4, EXT5 -> p.ext == null ? y : p.ext.render(this, g, x, y, w);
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
			Draw.text(g, font, font.width("Search settings…") > w - 22 ? "Search…" : "Search settings…", x + 17, y + 4, Theme.FAINT);
		} else {
			int caret = Math.min(searchCaret, search.length()), anchor = Math.min(searchAnchor, search.length()), room = w - 34;
			// Only as much scrolling as keeps the caret in view.
			searchFrom = Math.min(searchFrom, caret);
			while (searchFrom < caret && font.width(search.substring(searchFrom, caret)) > room) searchFrom++;
			while (searchFrom > 0 && font.width(search.substring(searchFrom - 1)) <= room) searchFrom--;
			String shown = font.plainSubstrByWidth(search.substring(searchFrom), room);
			if (searchFocused && caret != anchor) {
				int from = Math.clamp(Math.min(caret, anchor) - searchFrom, 0, shown.length()), to = Math.clamp(Math.max(caret, anchor) - searchFrom, 0, shown.length());
				Draw.rect(g, x + 17 + font.width(shown.substring(0, from)), y + 3, font.width(shown.substring(from, to)), 10, Anim.withAlpha(Theme.accent(x, y), 0.55f));
			}
			Draw.text(g, font, shown, x + 17, y + 4, Theme.TEXT);
			if (searchFocused && Util.getMillis() / 500 % 2 == 0) Draw.rect(g, x + 17 + font.width(shown.substring(0, Math.clamp(caret - searchFrom, 0, shown.length()))), y + 3, 1, 10, Theme.TEXT);
		}
		// The box first and the × after it: the last hit added wins a click, so the × has to come later.
		hits.add(new Hit(x, y, w, h, false, b -> {
			searchFocused = true;
			editing = null;
			// The caret goes between the letters nearest the click.
			int from = Math.min(searchFrom, search.length());
			searchCaret = searchAnchor = from + font.plainSubstrByWidth(search.substring(from), Math.max(0, (int) mouseX - x - 17 + 3)).length();
		}));
		if (!search.isEmpty()) {
			boolean overX = Draw.inside(mouseX, mouseY, x + w - 14, y, 14, h);
			Draw.text(g, font, "×", x + w - 11, y + 4, overX ? Theme.TEXT : Theme.FAINT);
			hits.add(new Hit(x + w - 14, y, 14, h, false, b -> {
				search = "";
				scroll = 0;
				searchFocused = true;
			}));
		}
	}

	/** Every setting on every page whose name or description holds the search, under its page's name. */
	private int searchResults(GuiGraphicsExtractor g, int x, int y, int w) {
		matches = 0;
		spots.clear();
		// Pages whose own name answers the search come first (searching "autoclicker" leads with the Auto Clicker page).
		List<Page> order = new ArrayList<>(visiblePages());
		order.sort(java.util.Comparator.comparingInt(p -> matches(p.title) ? 0 : 1));
		for (Page p : order) {
			if (p == Page.FAVORITES || p == Page.WHATSNEW) continue;
			pendingHeader = p.title.equals("General") ? p.group.title + " · General" : p.title;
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
		Config c = Config.get();
		List<Page> pages = visiblePages().stream().filter(p -> p != Page.FAVORITES && p != Page.WHATSNEW).toList();
		// Each page is drawn with only its starred rows showing (and an opened one's settings), once their places are known.
		boolean fresh = pageFresh;
		pageFresh = false;
		favMode = true;
		favPages.clear();
		try {
			favScan = true;
			for (Page p : pages) favPage(p, g, x, y, w);
			favScan = false;
			if (favPages.isEmpty()) {
				Draw.round(g, x, y, w, 48, R, Theme.CARD);
				Draw.textCentered(g, font, "No favorites yet", x + w / 2, y + 12, Theme.MUTED);
				Draw.textCentered(g, font, Draw.fit(font, "Click the ☆ beside any feature to star it", w - 20), x + w / 2, y + 27, Theme.FAINT);
				return y + 48 + GAP;
			}
			java.util.Map<Group, Integer> counts = new java.util.EnumMap<>(Group.class);
			favPages.values().forEach(p -> counts.merge(p.group, 1, Integer::sum));
			if (!counts.containsKey(favTab)) favTab = null;
			y = favTabs(g, x, y, w, counts);
			favPinsAbove = favTab == null;
			List<String> pinned = c.pinnedFavorites.stream().filter(favPages::containsKey).toList();
			if (favPinsAbove && !pinned.isEmpty()) {
				boolean open = favFolder(g, x, y, w, "Pinned", null, pinned.size());
				y += 24;
				// In the order they were pinned.
				if (open) for (String id : pinned) {
					favOnly = id;
					y = favPage(favPages.get(id), g, x, y, w);
				}
				favOnly = null;
				y += open ? 4 : GAP - 2;
			}
			for (Group group : counts.keySet()) {
				if (favTab != null && favTab != group) continue;
				List<String> here = favPages.keySet().stream().filter(id -> favPages.get(id).group == group && !(favPinsAbove && pinned.contains(id))).toList();
				if (here.isEmpty()) continue;
				boolean open = true;
				if (favTab == null) {
					open = favFolder(g, x, y, w, group.title, group, here.size());
					y += 24;
				}
				if (open) for (Page p : pages) if (here.stream().anyMatch(id -> favPages.get(id) == p)) {
					pendingHeader = p.title;
					y = favPage(p, g, x, y, w);
				}
				pendingHeader = null;
				y += open ? 4 : GAP - 2;
			}
		} finally {
			favMode = favScan = favPinsAbove = compact = false;
			favGroup = favOnly = null;
			pendingHeader = null;
			pageFresh = fresh;
		}
		return y;
	}

	private int favPage(Page p, GuiGraphicsExtractor g, int x, int y, int w) {
		favGroup = null;
		return render(p, g, x, y, w);
	}

	/** The sections with something starred in them, as tabs; and one to close or open every folder. */
	private int favTabs(GuiGraphicsExtractor g, int x, int y, int w, java.util.Map<Group, Integer> counts) {
		List<Group> tabs = new ArrayList<>();
		tabs.add(null);
		tabs.addAll(counts.keySet());
		int cx = x;
		if (counts.size() > 1) for (Group tab : tabs) {
			String name = tab == null ? "All" : tab.title, n = String.valueOf(tab == null ? favPages.size() : counts.get(tab));
			int tw = font.width(name) + font.width(n) + 20;
			if (cx > x && cx + tw > x + w) {
				cx = x;
				y += 21;
			}
			float on = anim.to("favtab" + tab, tab == favTab);
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, y, tw, 17);
			Draw.round(g, cx, y, tw, 17, 8, over ? Theme.FIELD_HOVER : Theme.FIELD);
			if (on > 0.01f) Draw.round(g, cx, y, tw, 17, 8, Anim.withAlpha(Theme.accent(cx, y), on * 0.6f));
			Draw.text(g, font, name, cx + 8, y + 5, tab == favTab || over ? Theme.TEXT : Theme.MUTED);
			Draw.text(g, font, n, cx + 12 + font.width(name), y + 5, tab == favTab ? Theme.TEXT : Theme.FAINT);
			hits.add(new Hit(cx, y, tw, 17, true, b -> {
				MenuSounds.toggle();
				favTab = tab;
				scroll = 0;
			}));
			cx += tw + 4;
		}
		if (favTab != null) return y + 24;
		var folded = Config.get().foldedFavorites;
		List<String> names = new ArrayList<>(counts.keySet().stream().map(Group::name).toList());
		names.add("Pinned");
		boolean all = names.stream().filter(n -> !n.equals("Pinned")).allMatch(folded::contains);
		String text = all ? "Open all" : "Fold all";
		int tw = font.width(text) + 4;
		if (cx + tw > x + w) y += 21;
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, x + w - tw, y, tw, 17);
		Draw.text(g, font, text, x + w - tw + 2, y + 5, over ? Theme.TEXT : Theme.FAINT);
		hits.add(new Hit(x + w - tw, y, tw, 17, true, b -> {
			MenuSounds.toggle();
			// What's pinned stays in view.
			if (all) folded.removeAll(names);
			else names.stream().filter(n -> !n.equals("Pinned")).forEach(folded::add);
			Config.save();
		}));
		return y + 24;
	}

	/** A folder's heading on Favorites, 20 tall. Returns whether it's open. */
	private boolean favFolder(GuiGraphicsExtractor g, int x, int y, int w, String name, Group group, int count) {
		String key = group == null ? "Pinned" : group.name();
		boolean open = !Config.get().foldedFavorites.contains(key), over = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, 20);
		Draw.round(g, x, y, w, 20, 6, Anim.withAlpha(Theme.accent(x, y), 0.13f + 0.09f * anim.to("favfold" + key, over)));
		Draw.text(g, font, open ? "▾" : "▸", x + 7, y + 6, over ? Theme.TEXT : Theme.MUTED);
		if (group == null) pin(g, x + 18, y + 6, Theme.accent(x, y));
		else SideIcons.draw(g, name, x + 18, y + 6, Theme.accent(x, y));
		Draw.text(g, font, name, x + 32, y + 6, Theme.TEXT);
		Draw.textRight(g, font, String.valueOf(count), x + w - 9, y + 6, Theme.MUTED);
		hits.add(new Hit(x, y, w, 20, true, b -> {
			MenuSounds.toggle();
			var folded = Config.get().foldedFavorites;
			if (!folded.remove(key)) folded.add(key);
			Config.save();
		}));
		return open;
	}

	/** A small push pin, 7 by 9. */
	private static void pin(GuiGraphicsExtractor g, int x, int y, int color) {
		Draw.rect(g, x + 1, y, 5, 1, color);
		Draw.rect(g, x + 2, y + 1, 3, 3, color);
		Draw.rect(g, x, y + 4, 7, 1, color);
		Draw.rect(g, x + 3, y + 5, 1, 3, color);
	}

	/** On Favorites, the pin at (x, y) that keeps a row at the top. */
	private void pinButton(GuiGraphicsExtractor g, String id, int x, int y, float hover) {
		var pins = Config.get().pinnedFavorites;
		boolean on = pins.contains(id), over = inView(mouseY) && Draw.inside(mouseX, mouseY, x - 4, y - 3, 15, 15);
		if (!on && hover <= 0.05f) return;
		pin(g, x, y + 1, on ? Theme.accent(x, y) : over ? Theme.TEXT : Anim.withAlpha(Theme.FAINT, Math.max(hover, 0.4f)));
		if (over) tooltip = on ? "Unpin" : "Pin to the top";
		hits.add(new Hit(x - 4, y - 3, 15, 15, true, b -> {
			if (!pins.remove(id)) pins.add(id);
			Config.save();
		}));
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

	private int clickerPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = clickerWarning(g, x, y, w);
		y = section(g, x, y, "Auto clicker");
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

	/** The rule for the auto clicker, always showing and hard to miss. */
	private int clickerWarning(GuiGraphicsExtractor g, int x, int y, int w) {
		if (searching() || favMode) return y;
		List<String> lines = Draw.wrap(font, "It should only be used while actively doing things. If you are caught AFK with autoclicker you will be punished.", w - 24);
		int h = 30 + lines.size() * 11;
		Draw.round(g, x, y, w, h, R, 0xF03A0A0A);
		Draw.outline(g, x, y, w, h, R, (px, py) -> 0xFFFF4040);
		Draw.textScaled(g, font, "⚠ WARNING", x + 12, y + 8, 1.3f, 0xFFFF5555);
		for (int i = 0; i < lines.size(); i++) Draw.text(g, font, lines.get(i), x + 12, y + 24 + i * 11, 0xFFFFE070);
		return y + h + GAP;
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

	/** Features that sit on another tab than the rest of their category. */
	private static final java.util.Set<String> ALERTS = java.util.Set.of("nameMention", "messageAlert"),
			AUCTIONS = java.util.Set.of("auctionSearch", "auctionSell"),
			SOLVER_IDS = java.util.Set.of("terminals", "terminalHighlight", "arrowAlign", "lights", "simonSays", "puzzleSolvers");
	private static final java.util.List<String> DS_GENERAL = java.util.List.of("activePet", "fadedSouls"),
			SLAYER_IDS = java.util.List.of("slayerBoss", "cryptZombies", "voidgloomHelper", "slayerSwap", "slayerSpawn", "killTimes"),
			ORION_IDS = java.util.List.of("starfall", "starfallTrail", "orionHealth", "ophionTracker", "orionSpam"),
			END_IDS = java.util.List.of("dragonTimer", "dragonInfo", "dragonAlerts", "dragonMath", "goopTimers", "endNodes", "eyeProtection", "protectorStatus", "protectorAlert", "protectorWaypoint");

	private static boolean on(Category category, java.util.function.Predicate<Feature> here) {
		return Features.in(category).stream().anyMatch(f -> here.test(f) && f.enabled());
	}

	/** A ported feature's page: each feature's switch, then its settings. */
	private int featurePage(GuiGraphicsExtractor g, int x, int y, int w, Category category) {
		return featurePage(g, x, y, w, category, f -> true);
	}

	private int featurePage(GuiGraphicsExtractor g, int x, int y, int w, Category category, java.util.function.Predicate<Feature> here) {
		for (Feature f : Features.in(category)) if (here.test(f)) y = featureRows(g, x, y, w, f);
		return y;
	}

	/** Features picked by id, in that order, whatever category they're in. */
	private int listedPage(GuiGraphicsExtractor g, int x, int y, int w, java.util.List<String> ids) {
		for (String id : ids) for (Feature f : Features.all()) if (f.id.equals(id)) y = featureRows(g, x, y, w, f);
		return y;
	}

	private static boolean listed(java.util.List<String> ids) {
		return Features.all().stream().anyMatch(f -> ids.contains(f.id) && f.enabled());
	}

	/** A short bar with a name, between two kinds of thing on one page. */
	private int divider(GuiGraphicsExtractor g, int x, int y, int w, String label) {
		if (searching() || favMode || detail!=null) return y;
		int tw = font.width(label), mid = x + w / 2;
		Draw.rect(g, x, y + 11, w / 2 - tw / 2 - 8, 1, Theme.accent(x, y));
		Draw.rect(g, mid + tw / 2 + 8, y + 11, x + w - mid - tw / 2 - 8, 1, Theme.accent(x, y));
		Draw.text(g, font, label, mid - tw / 2, y + 7, Theme.TEXT);
		return y + 24;
	}

	private int emoteTab;
	private static int emoteGroup(Setting<?> option) {
		return switch(option.key) {
			case "share","see","friends","range" -> 1;
			default -> 0;
		};
	}
	private int featureRows(GuiGraphicsExtractor g, int x, int y, int w, Feature f) {
			sectionDescs.put((renderingPage == null ? "" : renderingPage.id) + "/" + f.name, f.description);
			if(!searching() && !favMode && detail==null) cards.put(f.name,f.enabled());
			boolean studio=f.id.equals("emotes") && !searching();
			if(!studio) y = section(g, x, y, f.name);
			nextNew = pageFresh && renderingPage != null && Changelog.fresh(renderingPage.id + "/" + f.name);
			if (renderingPage != Page.DROPS || !f.id.equals("closeMisses"))
				y = toggleRow(g, x, y, w, f.id, f.name, f.description, f.enabled(), f::setEnabled);
			if(studio) {
				if(jumpRow!=null) {
					if(jumpRow.equals("Emote wheel")) emoteTab=2;
					for(var option:f.settings()) if(jumpRow.equals(option.name)) emoteTab=emoteGroup(option);
				}
				y=pageTabs(g,x,y,w,emoteTab,id->emoteTab=id,"Playback","Sharing","Keys");
			}
			if (f.id.equals("emotes") && (!studio || emoteTab==2)) {
				y=keyRow(g,x,y,w,"emoteWheel","Emote wheel","Look at a dancer and press to join. Hold elsewhere to open the wheel.",Zenith.EMOTE_KEY,!f.enabled());
			}
			if (f instanceof dev.zenith.feature.ModelScale scale) return modelScaleRows(g, x, y, w, scale);
			for (Setting<?> s : f.settings()) {
				if(studio && emoteGroup(s)!=emoteTab) continue;
				if (s.staff() && !Staff.is() || s.under() != null
						|| renderingPage == Page.DROPS && lootQuickSetting(f.id, s.key)) continue;
				y = settingRow(g, x, y, w, f.id + "." + s.key, s, !f.enabled());
				y = foldedRows(g, x, y, w, f, s);
			}
			if (f instanceof dev.zenith.feature.pack.AnimatedInventory) y = inventoryLooks(g, x, y, w);
			if (f instanceof dev.zenith.feature.price.ItemPrices && !folded()) {
				y = keyRow(g, x, y, w, "upgradeskey", "Show upgrades", "Hold over an item to see individual costs. Either Ctrl key works by default. Clear the key to always show details.", Zenith.UPGRADES_KEY, !f.enabled());
			}
			if (f instanceof dev.zenith.feature.recipe.RecipeViewer && !folded()) {
				y = keyRow(g, x, y, w, "recipekey", "Recipe key", "Press it over an item to see how it's made.", Zenith.RECIPE_KEY, !f.enabled());
				y = keyRow(g, x, y, w, "useskey", "Uses key", "Press it over an item to see what it goes into.", Zenith.USES_KEY, !f.enabled());
			}
			if (f instanceof dev.zenith.feature.custom.ItemCustomizer && !folded()) {
				y = keyRow(g, x, y, w, "customizekey", "Customize key", "Press it over an item in a menu to customize how it looks.", Zenith.CUSTOMIZE_KEY, !f.enabled());
				y = keyRow(g, x, y, w, "loadoutkey", "Next loadout key", "Puts on your next saved loadout of item looks. /z loadout and its name puts on that one.", Zenith.LOADOUT_KEY, !f.enabled());
			}
			if (f instanceof dev.zenith.feature.price.SessionRecap && !folded()) {
				y = keyRow(g, x, y, w, "recapkey", "Recap key", "Opens your session recap. /z recap works too.", Zenith.RECAP_KEY, !f.enabled());
			}
			if (f instanceof dev.zenith.feature.party.PartyFinder && !folded()) {
				y = keyRow(g, x, y, w, "partykey", "Party finder key", "Opens the party finder. /zpf works too.", Zenith.PARTY_KEY, !f.enabled());
			}
			if (f instanceof dev.zenith.feature.clip.ClipThat && !folded()) {
				y = keyRow(g, x, y, w, "clipkey", "Clip key", "Saves the last moments, anywhere in the game.", Zenith.CLIP_KEY, !f.enabled());
			}
			if (f instanceof dev.zenith.feature.clip.ClipVoice && !folded()) {
				y = keyRow(g, x, y, w, "listenkey", "Listen key", "Hold it while you say the phrase, with Listen set to While holding key.", Zenith.LISTEN_KEY, !f.enabled());
			}
			if (f instanceof dev.zenith.feature.price.Tracker t) y = dropChips(g, x, y, w, t);
		return y;
	}

	/** The animated inventories to pick from, each with its picture. */
	private int inventoryLooks(GuiGraphicsExtractor g, int x, int y, int w) {
		if (folded() || searching() || favMode) return y;
		dev.zenith.feature.pack.InventoryLooks.refresh();
		var looks = dev.zenith.feature.pack.InventoryLooks.all();
		if (looks.isEmpty()) {
			if (!dev.zenith.feature.pack.InventoryLooks.unreachable()) return noteRow(g, x, y, w, "Getting the list of looks…");
			return buttonRow(g, x, y, w, "looks/retry", "The looks aren't here yet", "Zenith couldn't get the list of them. It also tries again by itself every minute.", "Try again", dev.zenith.feature.pack.InventoryLooks::retryList);
		}
		y = noteRow(g, x, y, w, "By " + String.join(", ", new java.util.TreeSet<>(looks.stream().map(dev.zenith.feature.pack.InventoryLooks.Look::by).toList())) + ". Click one to use it. It downloads once, and your packs reload for a moment.");
		int gap = 6, cols = Math.max(2, (w + gap) / 92), cw = (w - gap * (cols - 1)) / cols;
		int iw = cw - 6, ih = iw * dev.zenith.feature.pack.InventoryLooks.PICTURE_H / dev.zenith.feature.pack.InventoryLooks.PICTURE_W, ch = ih + 29;
		boolean on = dev.zenith.feature.pack.AnimatedInventory.on();
		for (int i = 0; i < looks.size(); i++) {
			var look = looks.get(i);
			int cx = x + i % cols * (cw + gap), cy = y + i / cols * (ch + gap);
			if (cy + ch < viewTop - 4 || cy > viewBottom + 4) continue;
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, cy, cw, ch), picked = look.id().equals(dev.zenith.feature.pack.AnimatedInventory.picked());
			Draw.round(g, cx, cy, cw, ch, 5, over ? Theme.CARD_HOVER : Theme.CARD);
			if (picked && on) Draw.roundOutline(g, cx, cy, cw, ch, 5, Theme.accent(cx, cy));
			g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, dev.zenith.feature.pack.InventoryLooks.picture(look), cx + 3, cy + 3, 0f, 0f, iw, ih, iw, ih);
			int progress = dev.zenith.feature.pack.InventoryLooks.progress(look);
			boolean failed = dev.zenith.feature.pack.InventoryLooks.failed(look), here = dev.zenith.feature.pack.InventoryLooks.has(look.id());
			if (progress >= 0) {
				Draw.rect(g, cx + 3, cy + ih, iw, 3, 0xB0000000);
				Draw.rect(g, cx + 3, cy + ih, iw * progress / 100, 3, Theme.accent(cx, cy));
			}
			String state = progress >= 0 ? "Getting it " + progress + "%" : failed ? "Failed, try again" : here ? picked && on ? "On" : "Ready" : Math.max(1, Math.round(look.size() / 1e6)) + " MB";
			Draw.text(g, font, Draw.fit(font, look.name(), cw - 10), cx + 5, cy + ih + 7, Theme.TEXT);
			Draw.text(g, font, Draw.fit(font, state, cw - 10), cx + 5, cy + ih + 17, picked && on && !failed ? Theme.accent(cx, cy) : Theme.MUTED);
			hits.add(new Hit(cx, cy, cw, ch, true, b -> dev.zenith.feature.pack.AnimatedInventory.pick(look.id())));
		}
		return y + (looks.size() + cols - 1) / cols * (ch + gap);
	}

	private String modelPresetName = "";
	private boolean modelScaleAdvanced;

	private int modelScaleRows(GuiGraphicsExtractor g, int x, int y, int w, dev.zenith.feature.ModelScale scale) {
		if (folded()) return y;
		if (!searching()) {
			y = modelScaleTabs(g, x, y, w);
			if (modelScaleAdvanced) return modelScaleAdvancedRows(g, x, y, w, scale);
		}
		if (dev.zenith.feature.PunchyHands.installed()) {
			y = toggleRow(g, x, y, w, "modelScale.punchyHands", "Use Punchy hands",
					"Use Punchy's first-person hands, items, and animations. Keep Punchy enabled in its own menu.",
					scale.punchyHandsEnabled(), scale::punchyHandsEnabled);
			if (scale.punchyHandsEnabled() && !searching()) return y;
		}
		var presets = dev.zenith.feature.ModelScale.Preset.values();
		String[] labels = java.util.Arrays.stream(presets).map(preset -> preset.label).toArray(String[]::new);
		y = segmentRow(g, x, y, w, "modelScale.preset", "Preset", "Pick a starting point for both hands.",
				labels, scale.preset().ordinal(), i -> scale.select(presets[i]));

		if(detail==null || searching()) y = section(g, x, y, "Hands");
		y = modelHandRows(g, x, y, w, "main", "Main hand", scale.mainHand());
		y = modelHandRows(g, x, y, w, "off", "Offhand", scale.offHand());
		if (!searching()) y = toggleRow(g, x, y, w, "modelScale.weaponHitQuick", "Weapon hit animation",
				"Add a windup and follow-through to weapon swings in the extended arm pose.",
				scale.weaponHitEnabled(), scale::weaponHitEnabled);

		if(detail==null || searching()) y = section(g, x, y, "Held items");
		y = sliderRow(g, x, y, w, "modelScale.mainItemSize", "Main item size", "Size of the item in your main hand.",
				scale.mainHand().itemSize(), 10, 300, "%", scale.mainHand()::itemSize);
		y = sliderRow(g, x, y, w, "modelScale.offItemSize", "Offhand item size", "Size of the item in your offhand.",
				scale.offHand().itemSize(), 10, 300, "%", scale.offHand()::itemSize);

		boolean saved = groupHeading(g, x, y, w, "Saved hand presets", Integer.toString(scale.savedNames().size()));
		y += 18;
		if (saved || searching()) {
			y = stringRow(g, x, y, w, "modelScale.presetName", "Preset name", "Enter a name for these hand and swing settings.",
					() -> modelPresetName, value -> modelPresetName = value, 24, "Preset name");
			y = buttonRow(g, x, y, w, "modelScale.savePreset", "Save current preset", "Saving with an existing name updates that preset.", "Save", () -> {
				if (scale.savePreset(modelPresetName)) Toasts.show("Preset saved", true);
				else Toasts.show("Enter a name other than a built-in preset", false);
			});
			for (String name : scale.savedNames()) {
				y = buttonRow(g, x, y, w, "modelScale.load/" + name, name, "Load this saved hand and swing setup.", "Load", () -> scale.loadPreset(name));
				y = buttonRow(g, x, y, w, "modelScale.delete/" + name, "Delete " + name, "Remove this saved preset.", "Delete", () -> scale.deletePreset(name));
			}
		}
		return searching() ? modelScaleAdvancedRows(g, x, y, w, scale) : y;
	}

	private int modelScaleTabs(GuiGraphicsExtractor g, int x, int y, int w) {
		int tabWidth = w / 2;
		Draw.round(g, x, y, w, 20, 5, Theme.FIELD);
		for (int i = 0; i < 2; i++) {
			boolean advanced = i == 1;
			int left = x + i * tabWidth;
			boolean active = modelScaleAdvanced == advanced;
			boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, left, y, tabWidth, 20);
			if (active) Draw.round(g, left + 1, y + 1, tabWidth - 2, 18, 4, Theme.accent(left, y));
			Draw.textCentered(g, font, advanced ? "Advanced" : "Basic", left + tabWidth / 2, y + 6,
					active ? 0xFFFFFFFF : hover ? Theme.TEXT : Theme.MUTED);
			hits.add(new Hit(left, y, tabWidth, 20, true, button -> {
				if (modelScaleAdvanced != advanced) MenuSounds.tab();
				modelScaleAdvanced = advanced;
			}));
		}
		return y + 20 + GAP;
	}

	private int modelScaleAdvancedRows(GuiGraphicsExtractor g, int x, int y, int w, dev.zenith.feature.ModelScale scale) {
		String[] headings = {"Model sizes and preview", "Main hand transforms", "Offhand transforms", "Arm pose and swing"};
		String[][] keys = {{"self", "others", "npc", "villagers", "preview"}, {"mainArm", "mainItem"},
				{"offArm", "offItem"}, {"extendedArms", "swing"}};
		for (int i = 0; i < headings.length; i++) {
			boolean open = searching() || groupHeading(g, x, y, w, headings[i], "");
			if (!searching()) y += 18;
			if (!open) continue;
			var groupKeys = java.util.List.of(keys[i]);
			for (Setting<?> setting : scale.advancedSettings()) {
				if (groupKeys.contains(setting.key) || setting.under() != null && groupKeys.contains(setting.under().key)) {
					y = settingRow(g, x, y, w, scale.id + "." + setting.key, setting, !scale.enabled());
				}
			}
		}
		return y;
	}

	private int modelHandRows(GuiGraphicsExtractor g, int x, int y, int w, String key, String name, dev.zenith.feature.ModelScale.Hand hand) {
		y = sliderRow(g, x, y, w, "modelScale." + key + "Distance", name + " distance", "Move the hand and its item away from the camera.",
				hand.distance(), -100, 150, "%", hand::distance);
		return toggleRow(g, x, y, w, "modelScale." + key + "Visible", name + " visible with item", "Draw the arm when this hand holds something.",
				hand.showHoldingArm(), hand::showHoldingArm);
	}

	private LootShare pendingLoot, previousLoot;
	private Path lootFile;
	private String lootStatus;

	private int lootSharing(GuiGraphicsExtractor g, int x, int y, int w) {
		String label = "Share loot settings";
		String description = "Export a code and text file. Import a copied code or drop the file here.";
		if (favMode || hidden(label, description)) return y;
		y = heading(g, x, y);
		boolean confirm = pendingLoot != null;
		if (confirm) {
			label = "Replace loot settings?";
			description = lootStatus;
		} else if (lootStatus != null) description = lootStatus;
		int buttons = 113 + (!confirm && lootFile != null ? 58 : 0) + (!confirm && previousLoot != null ? 46 : 0);
		boolean stacked = w - buttons < 175;
		var row = card(g, "lootSharing", x, y, w, label, description, stacked ? 0 : buttons, false, stacked ? 21 : 0);
		int by = stacked ? y+row.h-23 : y+(row.h-16)/2;
		int right = x+w-10;
		if (confirm) {
			right = lootButton(g,"Cancel",right,by,false,() -> { pendingLoot = null; lootStatus = null; });
			lootButton(g,"Apply",right-5,by,true,() -> {
				previousLoot = LootShare.capture();
				applyLoot(pendingLoot,"Imported. Undo restores your previous loot settings.");
			});
		} else {
			right = lootButton(g,"Import",right,by,true,() -> previewLoot(null));
			right = lootButton(g,"Export",right-5,by,false,this::exportLoot);
			if (lootFile != null) right = lootButton(g,"Folder",right-5,by,false,() -> Util.getPlatform().openFile(lootFile.getParent().toFile()));
			if (previousLoot != null) lootButton(g,"Undo",right-5,by,false,() -> {
				applyLoot(previousLoot,"Previous loot settings restored.");
				previousLoot = null;
			});
		}
		return y+row.h+GAP;
	}

	private int lootButton(GuiGraphicsExtractor g, String label, int right, int by, boolean main, Runnable press) {
		int bw = font.width(label) + 20, bx = right - bw;
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, 16);
		Draw.round(g, bx, by, bw, 16, 5, main ? Theme.accent(bx, by) : over ? Theme.FIELD_HOVER : Theme.FIELD);
		Draw.textCentered(g, font, label, bx + bw / 2, by + 4, main ? 0xFFFFFFFF : Theme.TEXT);
		hits.add(new Hit(bx, by, bw, 16, true, b -> press.run()));
		return bx;
	}


	private void exportLoot() {
		lootFile = null;
		try {
			String code = LootShare.capture().code();
			minecraft.keyboardHandler.setClipboard(code);
			try {
				lootFile = LootShare.writeFile(code);
				lootStatus = "Code copied. Click Folder to share the newest .txt file.";
			} catch (IOException e) {
				lootStatus = "Code copied. Could not save the text file.";
			}
		} catch (IOException e) {
			lootStatus = "Could not export this loot setup.";
		}
	}

	@Override public void onFilesDrop(List<Path> files) {
		if (page != Page.DROPS || searching() || favMode) return;
		scroll = 0;
		if (files.size() == 1) previewLoot(files.getFirst());
		else {
			pendingLoot = null;
			lootStatus = "Drop one Zenith loot text file at a time.";
		}
	}

	private void previewLoot(Path file) {
		try {
			pendingLoot = file == null ? LootShare.read(minecraft.keyboardHandler.getClipboard()) : LootShare.readFile(file);
			int count = pendingLoot.itemCount();
			lootStatus = "Incoming setup covers "+count+(count == 1 ? " item" : " items")+", chat filters, debug, alerts, Gamble and scenes."
					+(pendingLoot.pausesMedia() ? " Scenes will pause media." : "");
		} catch (IOException e) {
			pendingLoot = null;
			lootStatus = "Invalid or incompatible loot code. Copy the full code or drop a Zenith loot .txt file here.";
		}
	}

	private void applyLoot(LootShare setup, String message) {
		setup.apply();
		cachedGroups = null;
		pendingLoot = null;
		lootStatus = message;
	}

	private String lootQuery = "";
	private String lootItem;
	private boolean lootOverrides;

	private static boolean lootQuickSetting(String feature, String key) {
		return switch (feature) {
			case "closeMisses" -> key.equals("within");
			case "dropAlerts" -> key.equals("from");
			case "gamble" -> key.equals("busts");
			default -> false;
		};
	}

	private int lootPage(GuiGraphicsExtractor g, int x, int y, int w) {
		y = lootSharing(g, x, y, w);
		y = section(g, x, y, "Loot settings");
		for (Feature feature : Features.all()) {
			if (feature.id.equals("closeMisses")) {
				y = toggleRow(g, x, y, w, feature.id, "Close Misses Only", feature.description,
						feature.enabled(), feature::setEnabled);
			}
			for (Setting<?> setting : feature.settings()) {
				if (lootQuickSetting(feature.id, setting.key))
					y = settingRow(g, x, y, w, feature.id + "." + setting.key, setting, !feature.enabled());
			}
		}
		sectionFolded = false;
		sectionKey = null;
		if (searching() || favMode) return y;

		int h = 31;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		textBox(g, "lootItemSearch", x + 9, y + 7, w - 18,
				field(() -> lootQuery, value -> lootQuery = value, 64), "Find a drop…", "lootItemSearch");
		y += h + GAP;
		if (lootItem != null) y = lootItemRows(g, x, y, w);

		String query = dev.zenith.core.ChatPicks.key(lootQuery.strip());
		var groups = dropGroups();
		if (!query.isEmpty()) {
			var matching = groups.entrySet().stream().flatMap(group -> {
				String source = group.getKey().substring(group.getKey().lastIndexOf('|')+1);
				boolean byBoss = source.equalsIgnoreCase(query) || dev.zenith.feature.price.DropTable.nihil(source)
						&& (query.startsWith("nihil") || query.startsWith("voidbound"));
				return group.getValue().stream().filter(item -> byBoss || dev.zenith.core.ChatPicks.key(item).contains(query));
			}).distinct().sorted().limit(40).toList();
			if (matching.isEmpty()) return buttonRow(g, x, y, w, "lootCustomItem", "Use exact item name",
					lootQuery.strip(), "Select", () -> selectLootItem(lootQuery.strip()));
			groups = java.util.Map.of("", matching);
		}
		return chips(g, x, y, w, groups, (group, item) -> GRAY, (group, item) -> selectLootItem(item), false);
	}

	private void selectLootItem(String item) {
		lootItem = item;
		lootOverrides = false;
		scroll = 0;
	}

	private int lootItemRows(GuiGraphicsExtractor g, int x, int y, int w) {
		String item = lootItem;
		var rule = LootPreferences.get(item);
		String id = "loot/" + dev.zenith.core.ChatPicks.key(item);
		String description = switch (rule.preset()) {
			case AUTOMATIC -> "Uses saved choices and general settings. Expand to see this item's choices.";
			case ROUTINE -> "Hides this drop and its rolls, and skips alerts and Gamble.";
			case NOTABLE -> "Shows drops and successful rolls, alerts you, and uses the Gamble settings.";
			case JACKPOT -> "Shows drops and all rolls, alerts you, and qualifies for Gamble.";
		};
		y = segmentRow(g, x, y, w, id, item, description,
				new String[]{"Automatic", "Routine", "Notable", "Jackpot"}, rule.preset().ordinal(),
				i -> LootPreferences.set(item, LootPreferences.Rule.of(LootPreferences.Preset.values()[i])));
		y = buttonRow(g, x, y, w, id + "/overrides", "Individual settings",
				"Change chat, debug, alerts, or Gamble for this item.", lootOverrides ? "Collapse" : "Expand",
				() -> lootOverrides = !lootOverrides);
		if (!lootOverrides) return y;
		String[] choices = {"Preset", "On", "Off"};
		Config config = Config.get();
		y = segmentRow(g, x, y, w, id + "/chat", "Drop in chat", "Currently " + lootValue(rule.chatChoice(),
				dev.zenith.core.ChatPicks.get(config.shownDrops, item)),
				choices, rule.chat().ordinal(), i -> LootPreferences.set(item,
						new LootPreferences.Rule(rule.preset(), LootPreferences.Choice.values()[i], rule.debug(), rule.alert(), rule.gamble())));
		y = segmentRow(g, x, y, w, id + "/debug", "Debug rolls", "Currently " + switch (rule.debugChoice()) {
			case DEFAULT -> savedDebug(config, item);
			case HIDE -> "hidden";
			case HITS -> "hits only";
			case CLOSE -> "hits and close misses";
			case ALL -> "all rolls";
		}, new String[]{"Preset", "Off", "Hits", "Close", "All"}, rule.debug().ordinal(), i -> LootPreferences.set(item,
				new LootPreferences.Rule(rule.preset(), rule.chat(), LootPreferences.Debug.values()[i], rule.alert(), rule.gamble())));
		y = segmentRow(g, x, y, w, id + "/alert", "Drop alert", "Currently " + lootValue(rule.alertChoice(),
				dev.zenith.core.ChatPicks.get(config.dropPicks, item)) + ". Uses the main Drop Alerts switch.",
				choices, rule.alert().ordinal(), i -> LootPreferences.set(item,
						new LootPreferences.Rule(rule.preset(), rule.chat(), rule.debug(), LootPreferences.Choice.values()[i], rule.gamble())));
		return segmentRow(g, x, y, w, id + "/gamble", "Drop Gamble", "Currently " + lootValue(rule.gambleChoice(), null) + ". Uses the boss animation setting.",
				choices, rule.gamble().ordinal(), i -> LootPreferences.set(item,
						new LootPreferences.Rule(rule.preset(), rule.chat(), rule.debug(), rule.alert(), LootPreferences.Choice.values()[i])));
	}

	private static String savedDebug(Config config, String item) {
		Boolean debug = dev.zenith.core.ChatPicks.get(config.debugPicks, item);
		if (debug != null) return debug ? "all rolls (saved choice)" : "hidden (saved choice)";
		Boolean miss = dev.zenith.core.ChatPicks.get(config.missPicks, item);
		if (miss != null) return miss ? "all misses allowed (saved choice)" : "misses hidden (saved choice)";
		return "automatic";
	}

	private static String lootValue(LootPreferences.Choice choice, Boolean saved) {
		return switch (choice) {
			case DEFAULT -> saved == null ? "automatic" : saved ? "on (saved choice)" : "off (saved choice)";
			case SHOW -> "on";
			case HIDE -> "off";
		};
	}

	/** Every known drop under the boss or mob that gives it. */
	private static java.util.Map<String, List<String>> dropGroups() {
		long now = System.currentTimeMillis();
		// Built over again it was a pause every frame; the lists only change when something new is picked up.
		if (cachedGroups != null && now - cachedGroupsAt < 1500) return cachedGroups;
		java.util.Map<String, List<String>> made = java.util.Map.of();
		for (Feature f : Features.all()) if (f instanceof dev.zenith.feature.chat.HideDrops h) {
			made = h.groups();
			break;
		}
		cachedGroups = made;
		cachedGroupsAt = now;
		ARMOR_CHIPS.clear();
		return made;
	}

	private static java.util.Map<String, List<String>> cachedGroups;
	private static long cachedGroupsAt;
	private static final java.util.Map<List<String>, java.util.Map<String, List<String>>> ARMOR_CHIPS = new java.util.IdentityHashMap<>();

	/** Set your own price for a drop, for the profit panels. */
	private void pickTracker(String name) {
		returnScroll=scroll;
		tracker=name;
		resetPosition(0);
	}
	private int trackersPage(GuiGraphicsExtractor g,int x,int y,int w) {
		var items=Features.in(Category.TRACKERS).stream().filter(f -> f instanceof dev.zenith.feature.price.Tracker ||
			java.util.Set.of("collectionLog","dryStreaks","sessionRecap","achievements").contains(f.id)).toList();
		if(searching()) {
			y=dropPricesSection(g,x,y,w);
			for(var f:items) y=featureRows(g,x,y,w,f);
			return y;
		}
		if(tracker!=null) {
			if(tracker.equals("Drop prices")) return dropPricesSection(g,x,y,w);
			for(var f:items) if(tracker.equals(f.name)) return featureRows(g,x,y,w,f);
			tracker=null;
		}
		int third=(w+5)/3;
		for(int i=0;i<3;i++) {
			int left=x+i*third, id=i;
			boolean active=i==(profitTab?1:0);
			boolean hover=inView(mouseY) && Draw.inside(mouseX,mouseY,left,y,third-5,19);
			int accent=Theme.accent(left,y);
			Draw.round(g,left,y,third-5,19,5,active?Anim.withAlpha(accent,.32f):hover?Theme.CARD_HOVER:Theme.CARD);
			Draw.textCentered(g,font,i==0?"Logs":i==1?"Profit":"Prices",left+(third-5)/2,y+6,active?Theme.TEXT:Theme.MUTED);
			hits.add(new Hit(left,y,third-5,19,true,b->{
				if(id==2) pickTracker("Drop prices");
				else { profitTab=id==1; resetPosition(0); }
			}));
		}
		y+=25;
		if(!profitTab) {
			for(var f:items) {
				if(f instanceof dev.zenith.feature.price.Tracker) continue;
				Runnable open=switch(f.id) {
					case "achievements" -> AchievementScreen::open;
					case "sessionRecap" -> RecapScreen::open;
					default -> CollectionScreen::open;
				};
				int gear=w>=180?67:24;
				shortcut(g,x,y,w-gear-4,25,f.name,f.id.equals("dryStreaks")?"Pin drops in the Collection Log":f.description,false,open);
				shortcut(g,x+w-gear,y,gear,25,gear==24?"⚙":"Settings","Customize "+f.name,false,()->pickTracker(f.name));
				Draw.round(g,x+1,y+7,2,11,1,f.enabled()?Theme.GOOD:Theme.FAINT);
				y+=30;
			}
			return y;
		}
		int cols=w>=360?3:2, cell=(w+5)/cols,i=0;
		for(var f:items) if(f instanceof dev.zenith.feature.price.Tracker) {
			int left=x+i%cols*cell, top=y+i/cols*29;
			String name=f.name.replaceFirst("(?i) profit$","");
			shortcut(g,left,top,cell-5,24,name,f.description,false,()->pickTracker(f.name));
			Draw.round(g,left+1,top+7,2,10,1,f.enabled()?Theme.GOOD:Theme.FAINT);
			i++;
		}
		return y+((i+cols-1)/cols)*29;
	}

	private int orionAlerts(GuiGraphicsExtractor g, int x, int y, int w) {
		sectionDescs.put("orion/Spawn banners", "Choose which Orion creatures and bosses get a spawn banner. Edit their wording in /z popups.");
		sectionDescs.put("orion/Orion drop alerts", "Choose individual drops from common materials to mythic rewards.");
		y = section(g, x, y, "Spawn banners");
		var editor = PopupEditor.get();
		var config = Config.get();
		y = toggleRow(g, x, y, w, "orion.phases", "Boss phases", "Show ability titles during the fight.",
				config.orionPhases, on -> { config.orionPhases = on; Config.save(); });
		for (var mob : OrionMob.ALL) {
			y = toggleRow(g, x, y, w, "orion.spawn." + mob.title(), mob.name(), mob.tier().label,
					editor.rule(mob.title()).mode() != PopupEditor.Mode.HIDDEN, on -> editor.showSpawn(mob, on));
		}
		y = section(g, x, y, "Orion drop alerts");
		for (var f : Features.all()) if (f instanceof DropAlerts) {
			y = toggleRow(g, x, y, w, "orion.dropAlerts", "Drop alerts", "Shared switch for alerts from all activities.", f.enabled(), f::setEnabled);
		}
		if (!folded() && !searching() && !favMode) {
			y = noteRow(g, x, y, w, "Click to cycle between automatic, always (green) and never (red).");
			y = orionPills(g, x, y, w, "Common", 0xFFFFFFFF, OrionMob.COMMON);
			y = orionPills(g, x, y, w, "Mythic", 0xFFFF55FF, dev.zenith.core.Drops.ORION_REWARDS);
		}
		sectionFolded = false;
		sectionKey = null;
		sectionLabel = null;
		return y;
	}

	private int orionPills(GuiGraphicsExtractor g, int x, int y, int w, String title, int color, List<String> items) {
		Draw.text(g, font, title, x + 4, y + 4, color);
		return chips(g, x, y + 18, w, java.util.Map.of("", items), (group, item) -> {
			var pick = DropAlerts.pick(item);
			return pick == null ? GRAY : pick ? GREEN : RED;
		}, (group, item) -> {
			var r = LootPreferences.get(item);
			if (r.alertChoice() == LootPreferences.Choice.DEFAULT) DropAlerts.cyclePick(item);
			else {
				var next = r.alertChoice() == LootPreferences.Choice.SHOW ? LootPreferences.Choice.HIDE
						: r.preset() == LootPreferences.Preset.ROUTINE ? LootPreferences.Choice.SHOW : LootPreferences.Choice.DEFAULT;
				LootPreferences.set(item, new LootPreferences.Rule(r.preset(), r.chat(), r.debug(), next, r.gamble()));
			}
		}, false) + GAP;
	}

	private int dropPricesSection(GuiGraphicsExtractor g, int x, int y, int w) {
		y = section(g, x, y, "Drop prices");
		if (folded() || searching() || favMode) return y;
		dev.zenith.feature.price.Tracker market = null;
		for (Feature f : Features.all()) if (f instanceof dev.zenith.feature.price.Tracker t) market = t;
		y = noteRow(g, x, y, w, "Type your own price for a drop (250000, 800k, 2.5m or 1b). The profit panels use it over the market price. Leave it empty to use the market.");
		String[] section = {""};
		var groups = dropGroups();
		for (var group : groups.entrySet()) {
			String key = group.getKey(), name = key;
			int bar = key.indexOf('|');
			if (bar >= 0) {
				String top = key.substring(0, bar);
				name = key.substring(bar + 1);
				if (!top.equals(section[0])) {
					section[0] = top;
					long set = groups.entrySet().stream().filter(e -> e.getKey().startsWith(top + "|")).flatMap(e -> e.getValue().stream()).distinct()
							.filter(i -> !dev.zenith.feature.price.DropPrices.typed(i).isEmpty()).count();
					groupHeading(g, x, y, w, top, set + " set");
					y += 18;
				}
				if (!unfoldedGroup(top)) continue;
			}
			boolean open = groupHeading(g, x + (bar >= 0 ? 8 : 0), y, w - (bar >= 0 ? 8 : 0), name, (int) group.getValue().stream().filter(i -> !dev.zenith.feature.price.DropPrices.typed(i).isEmpty()).count() + " set");
			y += 18;
			if (!open) continue;
			for (String item : group.getValue()) {
				if (y + 19 < viewTop - 4 || y > viewBottom + 4) {
					y += 19;
					continue;
				}
				Draw.text(g, font, item, x + 9, y + 4, Theme.TEXT);
				double now = market == null ? 0 : marketNow(market, item);
				Draw.textRight(g, font, now > 0 ? "market " + dev.zenith.feature.price.PriceMath.coins(now) : "no market price", x + w - 92, y + 4, Theme.FAINT);
				textBox(g, "price/" + group.getKey() + "/" + item, x + w - 84, y, 84, priceField(item), "market", ("price/" + group.getKey() + "/" + item).intern());
				y += 19;
			}
			y += 4;
		}
		return y + GAP;
	}

	private final java.util.Map<String, Double> marketSeen = new java.util.HashMap<>();
	private long marketSeenAt;

	/** A market price looked up at most every couple of seconds: it is far too slow to ask for on every frame. */
	private double marketNow(dev.zenith.feature.price.Tracker market, String item) {
		long now = System.currentTimeMillis();
		if (now - marketSeenAt > 2500) {
			marketSeen.clear();
			marketSeenAt = now;
		}
		return marketSeen.computeIfAbsent(item, market::marketPrice);
	}

	private Field priceField(String item) {
		return new Field() {
			public String get() {
				return dev.zenith.feature.price.DropPrices.typed(item);
			}

			public void set(String value) {
				dev.zenith.feature.price.DropPrices.set(item, value);
			}

			public int max() {
				return 14;
			}

			public boolean accepts(String typed) {
				return "0123456789.,kKmMbB".indexOf(typed.codePointAt(0)) >= 0;
			}

			public void enter() {
				editing = null;
				Config.save();
			}
		};
	}

	/** A tracker's drops as chips: lit ones are counted. */
	private int dropChips(GuiGraphicsExtractor g, int x, int y, int w, dev.zenith.feature.price.Tracker t) {
		if (folded() || searching() || favMode || t.choices().isEmpty()) return y;
		y = noteRow(g, x, y, w, "Drops to count (lit up). Click one to switch it.");
		return chips(g, x, y, w, t.groups(), (group, item) -> t.counted(group, item) ? LIT : GRAY, (group, item) -> t.setCounted(group, item, !t.counted(group, item)));
	}

	private static final int GRAY = 0, LIT = 1, GREEN = 2, RED = 3;

	/** Names as chips under their folding headings, each switched by a click and colored by its state. */
	private int chips(GuiGraphicsExtractor g, int x, int y, int w, java.util.Map<String, List<String>> groups,
			java.util.function.ToIntBiFunction<String, String> state, java.util.function.BiConsumer<String, String> press) {
		return chips(g, x, y, w, groups, state, press, true);
	}

	private int chips(GuiGraphicsExtractor g, int x, int y, int w, java.util.Map<String, List<String>> groups,
			java.util.function.ToIntBiFunction<String, String> state, java.util.function.BiConsumer<String, String> press,
			boolean groupArmor) {
		int gap = 4, ch = 16, rowY = y;
		String section = "";
		for (var group : groups.entrySet()) {
			String key = group.getKey();
			// A dragon's four armor pieces share one chip, which switches them together.
			java.util.Map<String, List<String>> chips = itemChips(group.getValue(), groupArmor);
			int bar = key.indexOf('|'), indent = bar >= 0 ? 8 : 0;
			if (bar >= 0) {
				String top = key.substring(0, bar);
				if (!top.equals(section)) {
					section = top;
					int marked = 0, all = 0;
					for (var e : groups.entrySet()) {
						if (!e.getKey().startsWith(top + "|")) continue;
						for (var pieces : itemChips(e.getValue(), groupArmor).values()) {
							all++;
							if (shared(state, e.getKey(), pieces) != GRAY) marked++;
						}
					}
					groupHeading(g, x, rowY, w, top, groupArmor ? marked + " of " + all : all + " items");
					rowY += 18;
				}
				if (!unfoldedGroup(top)) continue;
			}
			if (!key.isEmpty()) {
				int marked = (int) chips.values().stream().filter(pieces -> shared(state, key, pieces) != GRAY).count();
				boolean open = groupHeading(g, x + indent, rowY, w - indent, key.substring(bar + 1), groupArmor ? marked + " of " + chips.size() : chips.size() + " items");
				rowY += 18;
				if (!open) continue;
			}
			int cx = x + indent;
			for (var chip : chips.entrySet()) {
				String item = chip.getKey();
				List<String> pieces = chip.getValue();
				int cw = font.width(item) + 18;
				if (cx + cw > x + w) {
					cx = x + indent;
					rowY += ch + gap;
				}
				// Chips scrolled out of sight keep their place but aren't worked out or drawn.
				if (rowY + ch < viewTop - 4 || rowY > viewBottom + 4) {
					cx += cw + gap;
					continue;
				}
				int now = shared(state, key, pieces);
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, rowY, cw, ch);
				int color = now == GREEN ? 0xFF45C46A : now == RED ? 0xFFE0524F : Theme.accent();
				Draw.round(g, cx, rowY, cw, ch, 8, now != GRAY ? Anim.withAlpha(color, over ? 0.45f : 0.32f) : over ? Theme.CARD_HOVER : Theme.CARD);
				if (now != GRAY) Draw.roundOutline(g, cx, rowY, cw, ch, 8, color);
				Draw.text(g, font, item, cx + 9, rowY + 4, now != GRAY ? Theme.TEXT : Theme.FAINT);
				hits.add(new Hit(cx, rowY, cw, ch, true, k -> {
					press.accept(key, pieces.get(0));
					int target = state.applyAsInt(key, pieces.get(0));
					// The other pieces follow the first; a pill has three states, so two more clicks reach any of them.
					for (String piece : pieces.subList(1, pieces.size()))
						for (int i = 0; i < 2 && state.applyAsInt(key, piece) != target; i++) press.accept(key, piece);
				}));
				cx += cw + gap;
			}
			rowY += ch + gap + 4;
		}
		return rowY + GAP;
	}

	private static java.util.Map<String, List<String>> itemChips(List<String> items, boolean groupArmor) {
		if (groupArmor) return armorChips(items);
		var chips = new java.util.LinkedHashMap<String, List<String>>();
		for (String item : items) chips.put(item, List.of(item));
		return chips;
	}

	private static final java.util.regex.Pattern ARMOR = java.util.regex.Pattern.compile("^(.+ Dragon) (?:Helmet|Chestplate|Leggings|Boots)$");

	/** A list's chips: each drop its own, but a dragon's armor pieces together under "... Dragon Armor". */
	private static java.util.Map<String, List<String>> armorChips(List<String> items) {
		var known = ARMOR_CHIPS.get(items);
		if (known != null) return known;
		if (ARMOR_CHIPS.size() > 600) ARMOR_CHIPS.clear();
		java.util.Map<String, List<String>> out = new java.util.LinkedHashMap<>();
		ARMOR_CHIPS.put(items, out);
		for (String item : items) {
			var armor = ARMOR.matcher(item);
			out.computeIfAbsent(armor.matches() ? armor.group(1) + " Armor" : item, k -> new java.util.ArrayList<>()).add(item);
		}
		return out;
	}

	/** The state all the pieces are in; gray when they differ. */
	private static int shared(java.util.function.ToIntBiFunction<String, String> state, String group, List<String> pieces) {
		int first = state.applyAsInt(group, pieces.get(0));
		for (String piece : pieces) if (state.applyAsInt(group, piece) != first) return GRAY;
		return first;
	}

	private boolean unfoldedGroup(String name) {
		return Config.get().unfoldedSections.contains((renderingPage == null ? "" : renderingPage.id) + "#" + name);
	}

	/** One boss's or mob's heading, folded until clicked, so long lists don't need scrolling past. Says whether it's open. */
	private boolean groupHeading(GuiGraphicsExtractor g, int x, int y, int w, String name, String note) {
		String key = (renderingPage == null ? "" : renderingPage.id) + "#" + name;
		boolean open = Config.get().unfoldedSections.contains(key);
		// Nothing of a page shows on Favorites but what's starred.
		if (favMode && favGroup == null) return open;
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, 15);
		Draw.text(g, font, (open ? "▾ " : "▸ ") + name, x + 2, y + 3, over ? Theme.TEXT : Theme.MUTED);
		int after = x + font.width("▸ " + name) + 10, end = x + w - font.width(note) - 8;
		Draw.rect(g, after, y + 7, Math.max(0, end - after), 1, 0x30FFFFFF);
		Draw.textRight(g, font, note, x + w - 2, y + 3, Theme.FAINT);
		hits.add(new Hit(x, y, w, 15, true, k -> {
			MenuSounds.toggle();
			var set = Config.get().unfoldedSections;
			if (!set.remove(key)) set.add(key);
			Config.save();
		}));
		return open;
	}

	/** The settings folded under {@code parent}, behind a line that opens them. */
	private int foldedRows(GuiGraphicsExtractor g, int x, int y, int w, Feature f, Setting<?> parent) {
		List<Setting<?>> below = new ArrayList<>();
		for (Setting<?> s : f.settings()) if (s.under() == parent) below.add(s);
		if (below.isEmpty() || folded()) return y;
		String key = f.id + "." + parent.key + ".more";
		boolean open = searching() || unfolded.contains(key);
		if (!searching()) {
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, x + 10, y, w - 10, 14);
			String label = f instanceof dev.zenith.feature.ModelScale ? "Adjust " + parent.name.toLowerCase(java.util.Locale.ROOT) : "Choose the lines (" + below.size() + ")";
			Draw.text(g, font, (open ? "▾ " : "▸ ") + label, x + 12, y + 2, over ? Theme.TEXT : Theme.MUTED);
			hits.add(new Hit(x + 10, y, w - 10, 14, true, b -> {
				if (!unfolded.remove(key)) unfolded.add(key);
			}));
			y += 14 + GAP;
		}
		if (open) for (Setting<?> s : below) y = settingRow(g, x + 12, y, w - 12, f.id + "." + s.key, s, !f.enabled());
		return y;
	}

	private int settingRow(GuiGraphicsExtractor g, int x, int y, int w, String id, Setting<?> s, boolean dim) {
		if (s instanceof BoolSetting b) return toggleRow(g, x, y, w, id, s.name, s.description, b.on(), b::set);
		if (s instanceof dev.zenith.setting.DecimalSetting d) return configText(g, x, y, w, id, s.name, s.description, d::text, d::type, 12);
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
		y = noteRow(g, x, y, w, dev.zenith.core.Manners.WARNING);
		if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.customCommands.size(); i++) y = customCommandRow(g, x, y, w, i, c.customCommands.get(i));
		y = buttonRow(g, x, y, w, "ccownadd", "Add a command", "Use a name the built-in commands don't.",
				"Add", () -> c.customCommands.add(new Config.CustomCommand()));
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
		var all = dev.zenith.feature.Badges.choices();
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
			var icon = dev.zenith.feature.Badges.mark(b.id());
			pose.translate(tx + tile / 2f - (font.width(icon) - 1) * 2f, ty + 3);
			pose.scale(4f, 4f);
			g.text(font, icon, 0, 0, ok ? 0xFFFFFFFF : 0x66FFFFFF, false);
			pose.popMatrix();
			String label = ok ? b.name() : "🔒";
			Draw.text(g, font, label, tx + (tile - font.width(label)) / 2, ty + tile - 12, on ? Theme.TEXT : ok ? Theme.MUTED : Theme.FAINT);
			if (over && !ok) tip = "Find a pirate token to unlock the Pirate badge.";
			else if (over) tip = b.name() + (on ? " (wearing)" : " · click to wear");
			if (ok) hits.add(new Hit(tx, ty, tile, tile, true, k -> dev.zenith.feature.Badges.pick(b.id())));
		}
		if (tip != null) tooltip = tip;
		int rows = (all.size() + perRow - 1) / perRow;
		return y + rows * (tile + gap) + 4;
	}

	private int appearancePage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = featurePage(g, x, y, w, Category.DISPLAY);
		y = featurePage(g, x, y, w, Category.WORLD, f -> f.id.equals("abilityCooldowns"));
		y = section(g, x, y, "HUD");
		y = toggleRow(g, x, y, w, "hud", "Status HUD", "Status labels for active features including freecam, the clickers, ESP.", c.statusHud, v -> c.statusHud = v);
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "hudping", "Ping", "Your ping to the server.", c.hudPing, v -> c.hudPing = v);
		y = toggleRow(g, x, y, w, "hudtps", "TPS", "The server's ticks per second.", c.hudTps, v -> c.hudTps = v);
		y = sliderRow(g, x, y, w, "pingdelay", "Ping update delay", "How often the ping and TPS numbers change. Longer is steadier.",
				c.pingDelayTenths, 5, 50, v -> String.format(java.util.Locale.ROOT, "%.1fs", v / 10.0), v -> c.pingDelayTenths = v);
		y = toggleRow(g, x, y, w, "hudcoords", "Coordinates", "Your X, Y and Z.", c.hudCoords, v -> c.hudCoords = v);
		y = toggleRow(g, x, y, w, "hudfacing", "Facing", "Which way you're facing.", c.hudFacing, v -> c.hudFacing = v);
		y = toggleRow(g, x, y, w, "hudclock", "Clock", "Your real time of day.", c.hudClock, v -> c.hudClock = v);
		if (c.hudClock) y = toggleRow(g, x, y, w, "hudsecs", "Clock seconds", "Show seconds on the clock.", c.hudClockSeconds, v -> c.hudClockSeconds = v);
		y = toggleRow(g, x, y, w, "hudsession", "Session time", "How long you've been on the server this time.", c.hudSession, v -> c.hudSession = v);
		y = hudLooks(g, x, y, w);
		y = toggleRow(g, x, y, w, "hudchatdrag", "Move HUDs in chat", "While chat is open, drag any HUD you can see to move it. Hold Shift to place it freely, without it lining up with the others. From Eclipse by StylerWKeys.", c.hudChatDrag, v -> c.hudChatDrag = v);
		y = buttonRow(g, x, y, w, "hudedit", "HUD layout", "Drag the status labels (and the vanish status, for staff) wherever you like. /z hud works too.",
				"Edit HUD", () -> minecraft.setScreen(new HudEditorScreen(this)));
		return popUpRows(g, x, y, w);
	}

	/** Every HUD element as a chip; clicking one opens its box and text options underneath. */
	private int hudLooks(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "HUD boxes and colors");
		y = sliderRow(g, x, y, w, "hudcorner", "Curved corners", "How round every HUD box's corners are. 0 is square.", c.hudCorner, 0, 12, "", v -> c.hudCorner = v);
		if (folded() || searching()) return y;
		y = noteRow(g, x, y, w, "Click a HUD element to change its box, color, opacity and text.");
		int gap = 4, ch = 16, cx = x, rowY = y;
		Hud.Element picked = null;
		for (Hud.Element e : Hud.elements()) {
			if (!e.available() || !e.switchedOn()) continue;
			int cw = font.width(e.name()) + 18;
			if (cx + cw > x + w) {
				cx = x;
				rowY += ch + gap;
			}
			boolean on = e.id().equals(hudEditing), over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, rowY, cw, ch);
			if (on) picked = e;
			Draw.round(g, cx, rowY, cw, ch, 8, on ? Anim.withAlpha(Theme.accent(), 0.35f) : over ? Theme.CARD_HOVER : Theme.CARD);
			if (on) Draw.roundOutline(g, cx, rowY, cw, ch, 8, Theme.accent());
			Draw.text(g, font, e.name(), cx + 9, rowY + 4, on ? Theme.TEXT : Theme.MUTED);
			String id = e.id();
			hits.add(new Hit(cx, rowY, cw, ch, true, k -> hudEditing = id.equals(hudEditing) ? null : id));
			cx += cw + gap;
		}
		y = rowY + ch + GAP + 2;
		return picked == null ? y : hudLookRows(g, x, y, w, picked);
	}

	private int hudLookRows(GuiGraphicsExtractor g, int x, int y, int w, Hud.Element e) {
		Config c = Config.get();
		String id = e.id(), key = "look." + id;
		y = section(g, x, y, e.name());
		Config.HudLook look = c.hudLook(id);
		// Kept only once something is changed.
		Consumer<Consumer<Config.HudLook>> change = edit -> edit.accept(c.hudLooks.computeIfAbsent(id, k -> new Config.HudLook()));
		if (id.equals("media")) {
			y = noteRow(g, x, y, w, "The media player's style, outline and opacity are in its own settings.");
		} else {
			if (id.equals("arraylist")) {
				y = toggleRow(g, x, y, w, key + ".albg", "Box", "A dark strip behind each name.", c.arrayBackground, v -> c.arrayBackground = v);
				y = toggleRow(g, x, y, w, key + ".albar", "Side bar", "A thin bar of color on the outer edge of each name.", c.arrayBar, v -> c.arrayBar = v);
			} else {
				y = toggleRow(g, x, y, w, key + ".box", "Box", "Off leaves just the text and icons.", look.box, v -> change.accept(l -> l.box = v));
			}
			y = colorRow(g, x, y, w, key + ".color", "Box color", "The box behind it.", ColorSetting.PALETTE, look.color,
					v -> change.accept(l -> l.color = v));
			y = sliderRow(g, x, y, w, key + ".opacity", "Box opacity", "How solid the box is.", look.opacity, 0, 100, "%", v -> change.accept(l -> l.opacity = v));
		}
		y = toggleRow(g, x, y, w, key + ".shadow", "Text shadow", "A shadow behind the letters.", look.shadow, v -> change.accept(l -> l.shadow = v));
		if (id.equals("ping") || id.equals("coords") || id.equals("clock") || id.equals("session") || id.equals("status") || e instanceof dev.zenith.feature.ProtectorStatus) {
			y = toggleRow(g, x, y, w, key + ".own", "Own text color", "Off: the usual colors.", look.text != 0, v -> change.accept(l -> l.text = v ? 0xFFFFFFFF : 0));
			if (look.text != 0) y = colorRow(g, x, y, w, key + ".text", "Text color", "The color of its text.", ColorSetting.PALETTE, look.text, v -> change.accept(l -> l.text = v));
		}
		if (e instanceof Feature f)
			for (Setting<?> s : f.settings())
				if (s instanceof ColorSetting || s.key.equals("rgb")) y = settingRow(g, x, y, w, key + "." + s.key, s, false);
		return buttonRow(g, x, y, w, key + ".reset", "Back to default", "The plain black box and the usual text.", "Reset", () -> c.hudLooks.remove(id));
	}

	/** A switch for each thing that shows the little pill at the top of the screen. */
	private int popUpRows(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Top pop-ups");
		y = toggleRow(g, x, y, w, "topPopups", "All top pop-ups", "Mute all top pills without losing your source choices. Scroll over Top pop-ups in Edit HUD to resize.", c.topPopups, v -> c.topPopups = v);
		for (Toasts.Source s : Toasts.Source.values()) {
			if (s.staff && !Staff.is()) continue;
			y = toggleRow(g, x, y, w, "pop" + s.name(), s.label, "The pill at the top of the screen for " + s.label.toLowerCase(java.util.Locale.ROOT) + ".",
					!c.hiddenToasts.contains(s.name()), v -> {
						if (v) c.hiddenToasts.remove(s.name());
						else c.hiddenToasts.add(s.name());
					});
		}
		return y;
	}

	private int updatesPage(GuiGraphicsExtractor g, int x, int y, int w) {
		y = toggleRow(g, x, y, w, "updauto2", "Install updates automatically", "Downloads a new version by itself and installs it when you close Minecraft. Nothing restarts while you play.",
				Config.get().updateAuto, v -> Config.get().updateAuto = v);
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
		y = toggleRow(g, x, y, w, "capeanimothers", "Animate other players' capes", "Off holds their animated capes still, which is easier on the game in a crowd.", c.capeOthersAnimate, v -> c.capeOthersAnimate = v);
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
		if (!searching()) y = buttonRow(g,x,y,w,"nameColorShortcut","Name color","Manage rainbow and gold names in Cosmetics.","Open",() -> jump(Page.NAMECOLOR,""));
		boolean got = dev.zenith.feature.Cosmetics.unlocked("pirate");
		y = section(g, x, y, "Pirate token");
		y = infoRow(g, x, y, w, "colpirate", got ? "Unlocked: yours to keep" : "🔒 Locked",
				got ? "You found a pirate token. Switch each reward on or off; they stay yours forever."
						: "Find a pirate token to unlock these for good: turn the Pirate token on in Social → Fun, then every kill has a 1 in " + String.format("%,d", dev.zenith.feature.fun.PirateToken.ODDS) + " chance.");
		for (dev.zenith.feature.Cosmetics.Item it : dev.zenith.feature.Cosmetics.ITEMS) {
			if (!it.unlock().equals("pirate") || it.key().equals("goldname")) continue;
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
		// The preview is the tab on the menu's side: this works out which cape it shows.
		String shown = null;
		if (!capeOff) {
			for (dev.zenith.cape.Capes.Entry e : list) {
				if (capePreviewId != null && e.id().equals(dev.zenith.cape.Capes.baseOf(capePreviewId))) shown = capePreviewId;
				else if (shown == null && !mine.isEmpty() && e.id().equals(base)) shown = mine;
			}
			// The Lunar page turns through many pages: what you picked stays on show from any of them.
			if (capeTitle != null && lunarList) {
				if (capePreviewId != null && dev.zenith.cape.Capes.find(capePreviewId) != null) shown = capePreviewId;
				else if (dev.zenith.cape.Capes.find(mine) != null) shown = mine;
			}
			if (shown == null && !list.isEmpty()) shown = list.get(0).id();
		}
		capeTabShown = shown;
		capeTabSeen = true;

		y = section(g, x, y, capeTitle != null ? capeTitle : capeList != null ? "Pirate capes" : special ? "Special capes" : "Zenith capes");
		if (list.isEmpty()) {
			y = infoRow(g, x, y, w, "capesnone", "Nothing here yet", special ? "Special capes download from the Zenith server when you're online." : "Capes will appear here.");
			return capeLook(g, x, y, w);
		}
		// Cloak names run long, so their cards are wider.
		boolean cloaks = capeTitle != null;
		int cols = cloaks ? 2 : 3, gap = 5, cw = (w - gap * (cols - 1)) / cols, ch = special ? 74 : cloaks ? 52 : 46;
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
				int th = ch - 10, tw = th * 10 / 16;
				dev.zenith.cape.CapeThumb.draw(g, e.id(), tx + 5 + (26 - tw) / 2, ty + 5, tw, th);
				int ly = ty + 8;
				if (cloaks) {
					for (String line : wrap(e.name(), cw - 42, 2)) {
						Draw.text(g, font, line, tx + 36, ly, Theme.TEXT);
						ly += 10;
					}
					ly = ty + 31;
				} else {
					Draw.text(g, font, Draw.fit(font, e.name(), cw - 42), tx + 36, ly, Theme.TEXT);
					ly = ty + 20;
				}
				for (String line : wrap(picked ? "Wearing" : e.unlock() != null && !dev.zenith.feature.Cosmetics.unlocked(e.unlock()) ? "🔒 Locked" : e.blurb(), cw - 42, cloaks ? 1 : 2)) {
					Draw.text(g, font, line, tx + 36, ly, picked ? Theme.accent(tx, ty) : Theme.MUTED);
					ly += 10;
				}
			}
			if (picked) Draw.roundOutline(g, tx, ty, cw, ch, 6, Theme.accent(tx, ty));
			final String id = e.id();
			hits.add(new Hit(tx, ty, cw, ch, true, b -> {
				capePreviewId = id;
				capeOff = false;
			}));
			// Added after the card, so a click on the star is the star's.
			boolean fav = c.favoriteCapes.contains(id);
			int sx = tx + cw - 15, sy = ty + 2;
			boolean overStar = inView(mouseY) && Draw.inside(mouseX, mouseY, sx, sy, 13, 13);
			Draw.textCentered(g, font, fav ? "★" : "☆", sx + 7, sy + 3, fav ? 0xFFFFC83D : overStar ? Theme.TEXT : Theme.FAINT);
			hits.add(new Hit(sx, sy, 13, 13, true, b -> {
				if (!c.favoriteCapes.remove(id)) c.favoriteCapes.add(id);
				Config.save();
			}));
		}
		y += (shownCount + cols - 1) / cols * (ch + gap) + GAP - gap;
		y = noteRow(g, x, y, w, "Click a cape to preview it, then press Wear this. The ☆ keeps it under Favorite Capes.");
		y = capeLook(g, x, y, w);
		if (!dev.zenith.cape.Capes.status().isEmpty()) {
			y = infoRow(g, x, y, w, "capestatus", "Couldn't share your cape", dev.zenith.cape.Capes.status() + ". It keeps trying every 15 seconds.");
			y = buttonRow(g, x, y, w, "caperetry", "Try again now", "Sends your cape to the Zenith server again and shows what happened.", "Retry", dev.zenith.cape.Capes::retryNow);
		}
		return y;
	}

	private static final int LUNAR_PER_PAGE = 12;
	private String capeTitle;
	/** Set while the Lunar page draws its cards, whose picked cape may be on another page. */
	private boolean lunarList;
	/** Take off was pressed: the preview stands bare until another cape is clicked. */
	private static boolean capeOff;
	private static int favPage;

	/** A button ending at {@code right}; returns where it starts. */
	private static final int TAB_W = 128, TAB_GAP = 6;
	/** Whether a cape page drew last frame (the tab stays out while one does), and the cape the tab shows. */
	private boolean capeTabSeen;
	private String capeTabShown;

	/** The preview tab on the menu's right side: the cape on you, its name above, and the buttons to wear it. */
	private void capeTab(GuiGraphicsExtractor g, int tx, int tw, float open) {
		if (tw < 12) return;
		Config c = Config.get();
		float savedAlpha = Draw.alpha;
		Draw.alpha = savedAlpha * open;
		int hitsBefore = hits.size();
		try {
			boolean glassy = glassy();
			if (glassy) glassPanel(g, tx, tw);
			else for (int i = 3; i >= 1; i--) Draw.round(g, tx - i * 2, py - i * 2 + 2, tw + i * 4, ph + i * 4, R + i * 2, 0x14000000);
			if (!glassy) Draw.round(g, tx, py, tw, ph, R + 2, c.menuFrosted ? tint() << 24 | Theme.PANEL & 0xFFFFFF : Theme.PANEL);
			Draw.roundOutline(g, tx, py, tw, ph, R + 2, glassy ? 0x38FFFFFF : 0x30FFFFFF);
			g.enableScissor(tx, py, tx + tw, py + ph);
			capeTabContent(g, tx, c);
			g.disableScissor();
		} finally {
			Draw.alpha = savedAlpha;
		}
		// Nothing in it can be pressed until it is all the way out.
		if (open < 0.95f) while (hits.size() > hitsBefore) hits.remove(hits.size() - 1);
	}

	private void capeTabContent(GuiGraphicsExtractor g, int tx, Config c) {
		String shown = capeTabShown, mine = capePicked();
		int cx = tx + TAB_W / 2;
		dev.zenith.cape.Capes.Entry entry = dev.zenith.cape.Capes.find(shown);
		String name = entry != null ? entry.name() : shown != null ? shown : capeOff ? "No cape" : "No cape yet";
		// The name in a box as wide as it needs, wrapping when it's long.
		java.util.List<String> lines = wrap(name, TAB_W - 28, 3);
		int textW = 0;
		for (String l : lines) textW = Math.max(textW, font.width(l));
		int bw = textW + 16, bh = lines.size() * 10 + 8, bx = cx - bw / 2, by = py + 10;
		Draw.round(g, bx, by, bw, bh, 6, Theme.CARD);
		Draw.roundOutline(g, bx, by, bw, bh, 6, Theme.accent(bx, by));
		int ly = by + 5;
		for (String l : lines) {
			Draw.textCentered(g, font, l, cx, ly, Theme.TEXT);
			ly += 10;
		}
		int top = by + bh + 4;
		if (entry != null && !entry.blurb().isEmpty())
			for (String l : wrap(entry.blurb(), TAB_W - 16, 2)) {
				Draw.textCentered(g, font, l, cx, top, Theme.MUTED);
				top += 10;
			}

		boolean wearing = shown != null && shown.equals(mine);
		String baseId = shown == null ? "" : dev.zenith.cape.Capes.baseOf(shown);
		dev.zenith.cape.Capes.Entry baseEntry = shown == null ? null : dev.zenith.cape.Capes.find(baseId);
		boolean locked = baseEntry != null && baseEntry.unlock() != null && !dev.zenith.feature.Cosmetics.unlocked(baseEntry.unlock());
		final String target = shown;

		// The buttons sit at the bottom: Wear this over Take off.
		int btn = py + ph - 8;
		if (!mine.isEmpty()) {
			btn -= 16;
			tabButton(g, "Take off", tx + 8, btn, TAB_W - 16, false, () -> {
				c.capeId = "";
				capePreviewId = null;
				capeOff = true;
			});
			btn -= 4;
		}
		if (shown != null && !wearing) {
			btn -= 16;
			tabButton(g, locked ? "Locked" : "Wear this", tx + 8, btn, TAB_W - 16, true, () -> {
				if (locked) return;
				c.capeId = target;
				capePreviewId = target;
			});
			btn -= 4;
		}

		// Looks of the same cape, wrapped onto rows above the buttons.
		java.util.List<dev.zenith.cape.Capes.Entry> vs = shown == null ? java.util.List.of() : dev.zenith.cape.Capes.variantsOf(baseId);
		int controls = btn;
		if (!vs.isEmpty()) {
			java.util.List<dev.zenith.cape.Capes.Entry> opts = new ArrayList<>();
			opts.add(baseEntry);
			opts.addAll(vs);
			int[] xs = new int[opts.size()], rows = new int[opts.size()], ws = new int[opts.size()];
			int cursor = 8, row = 0;
			for (int i = 0; i < opts.size(); i++) {
				dev.zenith.cape.Capes.Entry o = opts.get(i);
				ws[i] = font.width(variantLabel(o)) + 14;
				if (cursor + ws[i] > TAB_W - 8 && cursor > 8) {
					cursor = 8;
					row++;
				}
				xs[i] = cursor;
				rows[i] = row;
				cursor += ws[i] + 4;
			}
			int vy0 = controls - 2 - (row + 1) * 18 + 4;
			for (int i = 0; i < opts.size(); i++) {
				dev.zenith.cape.Capes.Entry o = opts.get(i);
				int vx = tx + xs[i], vy = vy0 + rows[i] * 18;
				boolean sel = o.id().equals(shown), ov = Draw.inside(mouseX, mouseY, vx, vy, ws[i], 14);
				Draw.round(g, vx, vy, ws[i], 14, 5, sel ? Theme.accent(vx, vy) : ov ? Theme.FIELD_HOVER : Theme.FIELD);
				Draw.text(g, font, variantLabel(o), vx + 7, vy + 3, sel ? 0xFFFFFFFF : Theme.MUTED);
				final String oid = o.id();
				hits.add(new Hit(vx, vy, ws[i], 14, false, b -> {
					capePreviewId = oid;
					capeOff = false;
					if (capePicked().equals(target)) c.capeId = oid;
				}));
			}
			controls = vy0 - 2;
		}

		// What's left in the middle is the player.
		int hint = controls - 11;
		int areaTop = top + 2, areaBottom = hint - 2, areaH = Math.max(40, areaBottom - areaTop);
		if (shown == null && !capeOff) {
			int ty = areaTop + areaH / 2 - 10;
			for (String l : wrap("Special capes appear here once they've downloaded", TAB_W - 20, 4)) {
				Draw.textCentered(g, font, l, cx, ty, Theme.MUTED);
				ty += 10;
			}
			return;
		}
		g.enableScissor(tx, areaTop, tx + TAB_W, areaTop + areaH + 4);
		dev.zenith.cape.CapePreview.draw(g, shown, c.capeLong, c.capePhysics, cx, areaTop + areaH / 2 + 4, Math.min(areaH - 6, 150), previewYaw);
		g.disableScissor();
		// Drag anywhere on the player to turn it.
		hits.add(new Hit(tx, areaTop, TAB_W, areaH, false, b -> rotating = true));
		Draw.textCentered(g, font, "Drag to turn", cx, hint, Theme.FAINT);
	}

	private static String variantLabel(dev.zenith.cape.Capes.Entry o) {
		return o.variantOf() == null ? (o.variantLabel() == null || o.variantLabel().isEmpty() ? "Center" : o.variantLabel())
				: (o.variantLabel().isEmpty() ? o.name() : o.variantLabel());
	}

	private void tabButton(GuiGraphicsExtractor g, String label, int x, int y, int w, boolean main, Runnable press) {
		boolean over = Draw.inside(mouseX, mouseY, x, y, w, 16);
		Draw.round(g, x, y, w, 16, 5, main ? Theme.accent(x, y) : over ? Theme.FIELD_HOVER : Theme.FIELD);
		Draw.textCentered(g, font, label, x + w / 2, y + 4, main ? 0xFFFFFFFF : Theme.TEXT);
		hits.add(new Hit(x, y, w, 16, false, b -> press.run()));
	}


	private int favoriteCapesPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		// Open on the first visit, like the Lunar page.
		if (!c.favCapesOpened) {
			c.favCapesOpened = true;
			for (String part : new String[]{"Preview", "Favorite capes"}) c.unfoldedSections.add(Page.FAVCAPES.id + "/" + part);
		}
		java.util.List<dev.zenith.cape.Capes.Entry> all = new ArrayList<>();
		for (String id : c.favoriteCapes) {
			dev.zenith.cape.Capes.Entry e = dev.zenith.cape.Capes.find(id);
			// Ones whose list hasn't loaded yet stay saved and show up later.
			if (e != null) all.add(e);
		}
		if (all.isEmpty()) {
			y = section(g, x, y, "Favorite capes");
			y = infoRow(g, x, y, w, "favnone", "No favorites yet", "Press the ☆ on a cape in Zenith Capes, Special Capes or Lunar Cloaks.");
			return capeLook(g, x, y, w);
		}
		int pages = (all.size() + LUNAR_PER_PAGE - 1) / LUNAR_PER_PAGE;
		favPage = Math.floorMod(favPage, pages);
		if (pages > 1) {
			y = stepRow(g, x, y, w, "favpage", "Page", (favPage + 1) + " of " + pages, by -> favPage += by);
		}
		capeList = all.subList(favPage * LUNAR_PER_PAGE, Math.min(all.size(), (favPage + 1) * LUNAR_PER_PAGE));
		capeTitle = "Favorite capes";
		try {
			return capesPage(g, x, y, w, false);
		} finally {
			capeList = null;
			capeTitle = null;
		}
	}
	/** The Lunar page's search, category (-1 for all) and page, kept while the game is open. */
	private static String lunarSearch = "";
	private static String lunarCategory;
	private static int lunarPage;
	private static boolean lunarMoving, lunarLogo;

	private int lunarCapesPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		java.util.List<String> cats = dev.zenith.cape.LunarCapes.categories();
		// Open on the first visit, so the cloaks are right there; folding them after that sticks.
		if (!c.lunarPageOpened) {
			c.lunarPageOpened = true;
			for (String part : new String[]{"Find a cloak", "Preview", "Lunar cloaks"}) c.unfoldedSections.add(Page.LUNARCAPES.id + "/" + part);
		}
		y = section(g, x, y, "Find a cloak");
		if (!searching() && !folded()) {
			Field field = new Field() {
				public String get() {
					return lunarSearch;
				}

				public void set(String value) {
					lunarSearch = value;
					lunarPage = 0;
				}

				public int max() {
					return 30;
				}

				public boolean accepts(String typed) {
					return typed.codePointAt(0) >= 32 && typed.indexOf('§') < 0;
				}

				public void enter() {
					editing = null;
				}
			};
			textBox(g, "lunarsearch", x, y, w, field, "Search cloaks by name…", "lunarsearch");
			y += 16 + GAP;
		}
		y = segmentRow(g, x, y, w, "lunarmoving", "Show", "Every cloak, or only the animated ones.", new String[]{"All", "Animated"}, lunarMoving ? 1 : 0, i -> {
			lunarMoving = i == 1;
			lunarPage = 0;
		});
		y = segmentRow(g, x, y, w, "lunarlogo", "Lunar logo", "Only the cloaks named for Lunar, in any color.", new String[]{"Any", "Lunar"}, lunarLogo ? 1 : 0, i -> {
			lunarLogo = i == 1;
			lunarPage = 0;
		});
		// Only categories that have something under the current search and All/Animated are offered.
		java.util.Set<String> present = new java.util.HashSet<>();
		for (dev.zenith.cape.LunarCapes.Cloak l : dev.zenith.cape.LunarCapes.matching(lunarSearch, null, lunarMoving, lunarLogo)) present.add(l.category());
		if (lunarCategory != null && !present.contains(lunarCategory)) lunarCategory = null;
		y = categoryPills(g, x, y, w, cats, present);
		java.util.List<dev.zenith.cape.LunarCapes.Cloak> found = dev.zenith.cape.LunarCapes.matching(lunarSearch,
				lunarCategory, lunarMoving, lunarLogo);
		int pages = Math.max(1, (found.size() + LUNAR_PER_PAGE - 1) / LUNAR_PER_PAGE);
		lunarPage = Math.floorMod(lunarPage, pages);
		y = stepRow(g, x, y, w, "lunarpage", "Page", (lunarPage + 1) + " of " + pages + "  (" + found.size() + " cloaks)", by -> lunarPage += by);
		java.util.List<dev.zenith.cape.Capes.Entry> shown = new ArrayList<>();
		for (int i = lunarPage * LUNAR_PER_PAGE; i < Math.min(found.size(), (lunarPage + 1) * LUNAR_PER_PAGE); i++) {
			shown.add(dev.zenith.cape.Capes.find(found.get(i).id()));
		}
		if (shown.isEmpty()) {
			y = infoRow(g, x, y, w, "lunarnone", "No cloak matches", "Try another name or category.");
		} else {
			capeList = shown;
			capeTitle = "Lunar cloaks";
			lunarList = true;
			try {
				y = capesPage(g, x, y, w, false);
			} finally {
				capeList = null;
				capeTitle = null;
				lunarList = false;
			}
		}
		y = section(g, x, y, "Downloads");
		y = sliderRow(g, x, y, w, "lunarlimit", "Keep up to", String.format("Downloaded cloaks are kept so they show at once. Past this, the ones not seen for longest are deleted. Using %.1f MB now.",
				dev.zenith.cape.LunarCapes.cacheBytes() / 1048576.0), c.lunarCapeCacheMb, 20, 500, " MB", v -> c.lunarCapeCacheMb = v);
		y = toggleRow(g, x, y, w, "lunarclose", "Delete capes when the game closes", "Leaves no downloaded cloaks behind. They download again next time.",
				c.lunarCapeDeleteOnClose, v -> c.lunarCapeDeleteOnClose = v);
		return buttonRow(g, x, y, w, "lunarclear", "Clear cape cache", "Deletes every downloaded cloak now.", "Clear", dev.zenith.cape.LunarCapes::clear);
	}

	/** Every category as a pill, wrapping onto as many lines as it takes; one click picks it. */
	private int categoryPills(GuiGraphicsExtractor g, int x, int y, int w, java.util.List<String> cats, java.util.Set<String> present) {
		if (searching() || folded()) return y;
		java.util.List<String> labels = new ArrayList<>();
		labels.add(null);
		for (String cat : cats) if (present.contains(cat)) labels.add(cat);
		int px = x, py = y, ph = 15, gap = 4;
		for (String cat : labels) {
			String label = cat == null ? "All" : cat;
			int pw = font.width(label) + 14;
			if (px + pw > x + w) {
				px = x;
				py += ph + gap;
			}
			boolean sel = java.util.Objects.equals(cat, lunarCategory), over = inView(mouseY) && Draw.inside(mouseX, mouseY, px, py, pw, ph);
			Draw.round(g, px, py, pw, ph, 7, sel ? Theme.accent(px, py) : over ? Theme.FIELD_HOVER : Theme.FIELD);
			Draw.text(g, font, label, px + 7, py + 4, sel ? 0xFFFFFFFF : over ? Theme.TEXT : Theme.MUTED);
			hits.add(new Hit(px, py, pw, ph, true, b -> {
				lunarCategory = cat;
				lunarPage = 0;
			}));
			px += pw + gap;
		}
		return py + ph + GAP + 2;
	}

	/** A setting stepped through with arrows: for lists too long to lay out side by side. */
	private int stepRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String value, IntConsumer step) {
		if (searching() || folded()) return y;
		int h = 22;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		Draw.text(g, font, label, x + 10, y + 7, Theme.TEXT);
		int right = x + w - 8, bw = 16, vw = 150;
		for (int side = -1; side <= 1; side += 2) {
			int bx = side < 0 ? right - bw * 2 - vw : right - bw, by = y + 3;
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, 16);
			Draw.round(g, bx, by, bw, 16, 5, over ? Theme.FIELD_HOVER : Theme.FIELD);
			Draw.textCentered(g, font, side < 0 ? "‹" : "›", bx + bw / 2, by + 4, Theme.TEXT);
			final int by1 = side;
			hits.add(new Hit(bx, by, bw, 16, true, b -> step.accept(by1)));
		}
		Draw.textCentered(g, font, Draw.fit(font, value, vw - 4), right - bw - vw / 2, y + 7, Theme.MUTED);
		return y + h + GAP;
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
		if (Theme.isGlass(now)) {
			y = section(g, x, y, "Glass colors");
			int top = Theme.glassTone(now, false), bottom = Theme.glassTone(now, true);
			y = colorRow(g, x, y, w, "glasstop", "Top", "The color at the top of the menu. Changing either one makes it Glass Custom.", Theme.ACCENTS, top, v -> glassColors(v, bottom));
			y = colorRow(g, x, y, w, "glassbottom", "Bottom", "The color it fades to.", Theme.ACCENTS, bottom, v -> glassColors(top, v));
			if (now == MenuTheme.GLASS_CUSTOM) y = toggleRow(g, x, y, w, "glassblack", "Pure black", "Use the gradient on highlights only.", c.glassBlack, v -> c.glassBlack = v);
		} else {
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
		}
		y = section(g, x, y, "Rainbow text");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "menurgb", "Rainbow menu text", "Flowing rainbow letters in this menu, like RGB Everything, with sliders of its own.", c.menuRgbText, v -> {
			c.menuRgbText = v;
			// Start from RGB Everything's sliders the first time; after that the two are separate.
			if (v) dev.zenith.feature.RgbEverything.seedMenu();
		});
		if (c.menuRgbText) {
			y = sliderRow(g, x, y, w, "menurgbspeed", "Speed", "How fast the colors move. 0 holds them still.", c.menuRgbSpeed, 0, 10, "", v -> c.menuRgbSpeed = v);
			y = sliderRow(g, x, y, w, "menurgbspread", "Spread", "How much of the rainbow shows across the screen. 0 is one color at a time.", c.menuRgbSpread, 0, 10, "", v -> c.menuRgbSpread = v);
			y = sliderRow(g, x, y, w, "menurgbsat", "Saturation", "Lower is softer on the eyes.", c.menuRgbSaturation, 10, 100, "%", v -> c.menuRgbSaturation = v);
		}
		y = section(g, x, y, "Look");
		nextNew = pageFresh;
		y = sliderRow(g, x, y, w, "menublur", "Background blur", "How blurred the game looks behind the menu. 0 shows it sharp.", c.menuBlur, 0, 10, "", v -> c.menuBlur = v);
		y = sliderRow(g, x, y, w, "menudim", "Dim, every theme", "How dark the game goes behind the menu. Moving this sets all themes the same.", c.menuDim, 0, 95, "%", v -> {
			c.menuDim = v;
			c.menuThemeDim.clear();
			for (MenuTheme t : GLASS) c.menuThemeDim.put(t.name(), v);
		});
		y = sliderRow(g, x, y, w, "themedim", "Dim, this theme", "Darker or brighter for the theme you have on now only.", dim(), 0, 95, "%", v -> c.menuThemeDim.put(Theme.current().name(), v));
		y = choiceRow(g, x, y, w, "menufont", "Font", "The typeface the menu is written in.", MenuFonts.label(c.menuFont), d -> {
			Config.MenuFont[] all = Config.MenuFont.values();
			c.menuFont = all[Math.floorMod(c.menuFont.ordinal() + d, all.length)];
		});
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "frosted", "Frosted glass", "See-through panels with the theme and the game blurred behind them. Works with every theme.", glass(), v -> {
			if (glassy()) c.glassFrosted = v;
			else c.menuFrosted = v;
		});
		if (glass()) {
			y = sliderRow(g, x, y, w, "frost", "Frost", "How blurred things look through the glass.", frostiness(), 1, 10, "", v -> {
				if (glassy()) c.glassFrost = v;
				else c.menuFrost = v;
			});
			y = sliderRow(g, x, y, w, "glass", "Glass tint", "How dark the glass is: lower shows more of what's behind.", glassy() ? c.glassTint : c.menuGlass, 10, 90, "%", v -> {
				if (glassy()) c.glassTint = v;
				else c.menuGlass = v;
			});
		}
		if (now == MenuTheme.FIRESTARTER || now == MenuTheme.ELYSIA) {
			y = sliderRow(g, x, y, w, "clipbright", "Video brightness", "How bright the theme's video plays behind the menu.", c.menuClipBright, 20, 100, "%", v -> c.menuClipBright = v);
		}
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

	private static void glassColors(int top, int bottom) {
		Config c = Config.get();
		c.glassTop = top;
		c.glassBottom = bottom;
		c.menuTheme = MenuTheme.GLASS_CUSTOM;
	}

	/** Which of the theme lists is open: -1 none, 0 seasonal, 1 animated and presets, 2 glass. */
	private int themeDrop = -1;

	/** The HUD element whose look is open in the editor. */
	private static String hudEditing;
	private static final MenuTheme[] SEASONAL = {MenuTheme.CHRISTMAS, MenuTheme.HALLOWEEN, MenuTheme.VALENTINES, MenuTheme.SUMMER, MenuTheme.EASTER, MenuTheme.NEW_YEAR};
	private static final MenuTheme[] PRESETS = {MenuTheme.MIDNIGHT, MenuTheme.CUSTOM, MenuTheme.GALAXY, MenuTheme.OCEAN, MenuTheme.SUNSET, MenuTheme.AURORA,
			MenuTheme.SAKURA, MenuTheme.EMBER, MenuTheme.RAINBOW, MenuTheme.FIRESTARTER, MenuTheme.ELYSIA};

	private static final MenuTheme[] GLASS = {MenuTheme.GLASS_SAKURA, MenuTheme.GLASS_RAINBOW, MenuTheme.GLASS_GALAXY, MenuTheme.GLASS_OCEAN, MenuTheme.GLASS_AURORA, MenuTheme.GLASS_EMBER, MenuTheme.GLASS_SNOWFALL, MenuTheme.GLASS_MIDNIGHT, MenuTheme.GLASS_CUSTOM};

	private static String themeBlurb(MenuTheme t) {
		if (t == MenuTheme.GLASS_CUSTOM) return "The Friends menu's frosted glass in two colors you pick below.";
		if (Theme.isGlass(t)) return "The Friends menu's frosted glass, in its " + themeName(t).substring(6) + " palette.";
		return switch (t) {
			case GLASS_SAKURA, GLASS_RAINBOW, GLASS_GALAXY, GLASS_OCEAN, GLASS_AURORA, GLASS_EMBER, GLASS_SNOWFALL, GLASS_MIDNIGHT, GLASS_CUSTOM -> "";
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

	/** Four tabs (Default, Seasonal, Presets, Glass): the last three open a drop-down list of themes. */
	private int themePicker(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		return themePicker(g, x, y, w, "Theme", c.menuTheme, t -> c.menuTheme = t, themeDrop, d -> themeDrop = d);
	}

	private int themePicker(GuiGraphicsExtractor g, int x, int y, int w, String title, MenuTheme now, java.util.function.Consumer<MenuTheme> set, int themeDrop, java.util.function.IntConsumer drop) {
		if (hidden(title, "seasonal animated preset default firestarter midnight custom glass friends frosted")) return y;
		y = heading(g, x, y);
		boolean seasonal = java.util.Arrays.asList(SEASONAL).contains(now), preset = java.util.Arrays.asList(PRESETS).contains(now), glassTheme = Theme.isGlass(now);
		String[] labels = {"Default", seasonal ? themeName(now) + " ▾" : "Seasonal ▾", preset ? themeName(now).split(" \\(")[0] + " ▾" : "Presets ▾", glassTheme ? themeName(now) + " ▾" : "Glass ▾"};
		boolean[] active = {now == MenuTheme.DEFAULT, seasonal, preset, glassTheme};
		int gap = 6, across = w >= 340 ? 4 : 2, cw = (w - gap * (across - 1)) / across, h = 24;
		for (int i = 0; i < 4; i++) {
			int cx = x + i % across * (cw + gap);
			if (i == across) y += h + gap;
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, y, cw, h);
			boolean open = themeDrop == i - 1;
			Draw.round(g, cx, y, cw, h, 6, over || open ? Theme.CARD_HOVER : Theme.CARD);
			if (active[i]) Draw.roundOutline(g, cx, y, cw, h, 6, Theme.accent(cx, y));
			Draw.textCentered(g, font, Draw.fit(font, labels[i], cw - 10), cx + cw / 2, y + 8, active[i] ? Theme.TEXT : Theme.MUTED);
			int idx = i;
			hits.add(new Hit(cx, y, cw, h, true, b -> {
				if (idx == 0) {
					set.accept(MenuTheme.DEFAULT);
					drop.accept(-1);
				} else drop.accept(themeDrop == idx - 1 ? -1 : idx - 1);
			}));
		}
		y += h + GAP;
		if (themeDrop >= 0) {
			MenuTheme[] list = themeDrop == 0 ? SEASONAL : themeDrop == 1 ? PRESETS : GLASS;
			int cols = 2, rh = 22, lw = (w - gap) / cols;
			int rows = (list.length + cols - 1) / cols;
			Draw.round(g, x, y - 2, w, rows * (rh + 4) + 6, 6, Theme.CARD);
			for (int i = 0; i < list.length; i++) {
				MenuTheme t = list[i];
				int ix = x + 4 + (i % cols) * (lw), iy = y + 2 + (i / cols) * (rh + 4), iw = lw - 8;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, ix, iy, iw, rh);
				boolean picked = now == t;
				Draw.round(g, ix, iy, iw, rh, 5, over ? Theme.FIELD_HOVER : Theme.FIELD);
				int[] sw = Theme.sample(t);
				for (int k = 0; k < 14; k += 2) Draw.rect(g, ix + 6 + k, iy + 7, 2, 8, Anim.lerpColor(sw[0], sw[1], k / 14f));
				Draw.text(g, font, themeName(t), ix + 26, iy + 7, picked ? Theme.TEXT : Theme.MUTED);
				if (picked) Draw.roundOutline(g, ix, iy, iw, rh, 5, Theme.accent(ix, iy));
				if (over) tooltip = themeBlurb(t);
				hits.add(new Hit(ix, iy, iw, rh, true, b -> {
					set.accept(t);
					drop.accept(-1);
				}));
			}
			y += rows * (rh + 4) + 6;
		}
		return noteRow(g, x, y, w, themeBlurb(now));
	}

	/** What the array list picker keeps apart: chat and cosmetic things, not something you have running. */
	private static final java.util.Set<String> ARRAY_EXTRAS = java.util.Set.of("chatcmds", "autoboop", "highfive", "autogg", "autow", "emojis", "names", "chatfilter", "gradnames", "rainbowrank", "nametag", "badges", "playersize", "headpet", "pet", "dopamine", "meowmere", "meowmode", "jumpscares", "scythe", "withersound", "growlsound", "pirate", "discord", "f.copyChat", "f.rngHighlight", "f.nameMention", "f.messageAlert", "f.chatStack", "f.bossSpam", "f.rgbEverything", "f.itemCustomizer", "f.auctionSearch", "f.auctionSell", "f.signKeys", "f.zealotTracker", "f.cacheTracker", "f.disturbedTracker", "f.activePet");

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
		rowY += ch + gap + 2;
		for (boolean extras : new boolean[]{false, true}) {
			java.util.List<ArrayListHud.Module> group = new ArrayList<>();
			for (ArrayListHud.Module m : mods) if (ARRAY_EXTRAS.contains(m.id()) == extras) group.add(m);
			// The ones that are on come first, together.
			group.sort(java.util.Comparator.comparing((ArrayListHud.Module m) -> !m.on().getAsBoolean()));
			Draw.text(g, font, extras ? "Chat and cosmetics" : "Features", x, rowY + 2, Theme.TEXT);
			rowY += 14;
			cx = x;
			for (ArrayListHud.Module m : group) {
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
			rowY += ch + gap + 6;
		}
		return rowY + GAP;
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

	private int dopamineTab;

	private int dopamineSettings(GuiGraphicsExtractor g, int x, int y, int w, Config c) {
		y = toggleRow(g, x, y, w, "dopmax", "Max Dopamine", "Switch between two saved mixes. Max starts with 128 rainbow boxes, shuffled sounds and deep bass.", c.dopamineMax, v -> c.dopamineMax = v);
		var m = c.dopamineMix();
		y = segmentRow(g, x, y, w, "doptab", c.dopamineMax ? "Editing Max" : "Editing regular", "Changes save to this mix only.", new String[]{"Boxes", "Effects", "Bass", "Audio"}, dopamineTab, v -> dopamineTab = v);
		boolean all = searching() || favMode;
		if (all || dopamineTab == 0) {
			y = toggleRow(g, x, y, w, "dopdvd", "Bouncing boxes", "Turn off to keep only the edge waves and sounds.", m.dvd, v -> m.dvd = v);
			if (m.dvd) {
				y = sliderRow(g, x, y, w, "dopdvdcount", "Box count", "Above 32, boxes switch to compact icons.", m.dvdCount, 1, Config.MAX_DVD_BOXES, "", v -> m.dvdCount = v);
				y = sliderRow(g, x, y, w, "dopdvdspeed", "Box speed", "100% is the original speed.", m.dvdSpeed, 25, Config.MAX_DVD_SPEED, "%", v -> m.dvdSpeed = Math.round(v / 25f) * 25);
				y = sliderRow(g, x, y, w, "dopsize", "Box size", "Size before the beat hits.", m.boxSize, 20, 200, "%", v -> m.boxSize = v);
				y = sliderRow(g, x, y, w, "dopopacity", "Box opacity", "Fade boxes and trails together.", m.opacity, 5, 100, "%", v -> m.opacity = v);
				y = toggleRow(g, x, y, w, "doprainbow", "Rainbow boxes", "Cycle colors continuously. When off, colors change on impact.", m.rainbow, v -> m.rainbow = v);
			}
			if (m.rainbow && m.dvd || m.waves) y = sliderRow(g, x, y, w, "dopcycle", "Rainbow speed", "Color cycle for boxes and edge waves.", m.rainbowSpeed, 10, 400, "%", v -> m.rainbowSpeed = v);
		}
		if (all || dopamineTab == 1) {
			if (m.dvd) {
				y = toggleRow(g, x, y, w, "doptrails", "Neon trails", "Leave a fading trail behind each box.", m.trails, v -> m.trails = v);
				if (m.trails) y = sliderRow(g, x, y, w, "doptrailcount", "Trail length", "Number of afterimages per box.", m.trailLength, 1, 12, "", v -> m.trailLength = v);
				y = toggleRow(g, x, y, w, "dopsparks", "Impact sparks", "Scatter sparks along the edges on impact.", m.sparks, v -> m.sparks = v);
				if (m.sparks) y = sliderRow(g, x, y, w, "dopsparkcount", "Sparks per burst", "Number of sparks in each fan.", m.sparkCount, 1, 15, "", v -> m.sparkCount = v);
			}
			y = toggleRow(g, x, y, w, "dopwaves", "Edge waves", "Show pulses along both edges, even with boxes off.", m.waves, v -> m.waves = v);
			if (m.waves) y = sliderRow(g, x, y, w, "dopwavewidth", "Wave width", "How far the waves reach into the screen.", m.waveWidth, 10, 250, "%", v -> m.waveWidth = v);
			y = toggleRow(g, x, y, w, "dopclickpulse", "Click pulses", "Trigger visual pulses on enabled clicks and swings.", m.clickPulse, v -> m.clickPulse = v);
			if (m.dvd) {
				y = toggleRow(g, x, y, w, "doppulsesize", "Pulse size", "Grow the boxes on each pulse.", m.pulseSize, v -> m.pulseSize = v);
				y = toggleRow(g, x, y, w, "doppulsebright", "Pulse brightness", "Brighten the boxes on each pulse.", m.pulseBrightness, v -> m.pulseBrightness = v);
				y = toggleRow(g, x, y, w, "doppulsespeed", "Pulse speed", "Speed up the boxes on each pulse.", m.pulseSpeed, v -> m.pulseSpeed = v);
			}
		}
		if (all || dopamineTab == 2) {
			if (DopamineBass.SUPPORTED) {
				y = toggleRow(g, x, y, w, "dopbass", "Bass sync", "React to music and game audio on your default Windows output.", m.bass, v -> m.bass = v);
				if (m.bass) {
					String status = !(m.dvd || m.waves) ? "Enable boxes or edge waves." : !DopamineBass.connected() ? "Waiting for playback output." : "Live bass   " + Math.round(DopamineBass.level(m) * 100) + "%";
					y = noteRow(g, x, y, w, status);
					y = segmentRow(g, x, y, w, "dopresponse", "Bass response", "Blend follows both. Kicks isolates attacks. Sustain follows long low notes.", new String[]{"Blend", "Kicks", "Sustain"}, m.response, v -> m.response = v);
					y = sliderRow(g, x, y, w, "dopsens", "Sensitivity", "Raise for quieter bass. Lower if the meter stays near 100%.", m.sensitivity, 25, 300, "%", v -> m.sensitivity = v);
					y = sliderRow(g, x, y, w, "doppulse", "Pulse strength", "How far the visuals move with detected bass.", m.pulse, 1, Config.MAX_DVD_PULSE, "%", v -> m.pulse = v);
				}
			}
			y = sliderRow(g, x, y, w, "dopmix", "Sub-bass", "Layer a deep impact under the selected sound.", m.bassMix, 0, 100, "%", v -> m.bassMix = v);
			y = sliderRow(g, x, y, w, "dopkick", "Kick drum", "Add a short punch to each hit.", m.kickMix, 0, 100, "%", v -> m.kickMix = v);
			y = buttonRow(g, x, y, w, "doppreview", "Preview mix", "Hear one hit at the current volume.", "Play", Dopamine::ding);
		}
		if (all || dopamineTab == 3) {
			y = choiceRow(g, x, y, w, "dopsound", "Sound", "Choose a sound or go back from Orb ding for Shuffle.", Dopamine.name(m.sound), step -> {
				m.sound = Math.floorMod(m.sound + step, Dopamine.SOUNDS);
				Dopamine.ding();
			});
			y = toggleRow(g, x, y, w, "dopmeow", "Meow dopamine", "Switch the selected sound to Meow.", m.sound == 5, v -> m.sound = v ? 5 : 0);
			y = toggleRow(g, x, y, w, "dopall", "Every sound", "Replace footsteps, hits and menus. Keep music, records and ambient loops.", m.allSounds, v -> m.allSounds = v);
			y = sliderRow(g, x, y, w, "dopvol", "Volume", "Controls all Dopamine sounds. Set to 0% for visuals only.", m.volume, 0, m.sound == 5 ? 300 : 100, "%", v -> m.volume = v);
			y = sliderRow(g, x, y, w, "doppitch", "Pitch", "Pitch of the selected sound.", m.pitch, 50, 200, "%", v -> m.pitch = v);
			if (m.dvd) {
				y = toggleRow(g, x, y, w, "dopbounce", "Bounce sounds", "Play one shared hit for simultaneous rebounds.", m.bounceSound, v -> m.bounceSound = v);
				if (m.bounceSound) {
					y = sliderRow(g, x, y, w, "dopbouncevol", "Bounce volume", "Relative to Dopamine volume.", m.bounceVolume, 0, 100, "%", v -> m.bounceVolume = v);
					y = sliderRow(g, x, y, w, "dopinterval", "Bounce spacing", "Minimum time between rebound sounds.", m.bounceInterval, 100, 1500, " ms", v -> m.bounceInterval = Math.round(v / 50f) * 50);
				}
			}
			y = toggleRow(g, x, y, w, "dopleft", "On left click", "Trigger on attacks and swings.", m.left, v -> m.left = v);
			y = toggleRow(g, x, y, w, "dopright", "On right click", "Trigger on use and placement.", m.right, v -> m.right = v);
		}
		return y;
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
		y = section(g, x, y, "Dragon growl sound");
		y = choiceRow(g, x, y, w, "growlsound", "Sound", "What plays for the dragon growl you hear when a slayer quest starts (and from dragons). Changing it plays a preview.",
				dev.zenith.feature.WitherSound.label(c.growlSound), d -> {
					c.growlSound = Math.floorMod(c.growlSound + d, dev.zenith.feature.WitherSound.NAMES.length);
					dev.zenith.feature.WitherSound.playGrowl(c.growlSound, c.growlVolume / 100f);
				});
		if (c.growlSound != dev.zenith.feature.WitherSound.NAMES.length - 1)
			y = sliderRow(g, x, y, w, "growlvol", "Volume", "How loud the growl is. 0 mutes it.", c.growlVolume, 0, 100, "%", v -> c.growlVolume = v);
		y = section(g, x, y, "Meow mode");
		y = toggleRow(g, x, y, w, "meowsounds", "Meow mode", "Celebrations, high fives, hugs and Zenith's other built-in sounds meow (Minecraft's cat sound) instead, and fireworks burst into cat faces. Sound pickers also have a Meow choice of their own.", c.meowMode, v -> c.meowMode = v);
		y = section(g, x, y, "Dopamine mode");
		y = toggleRow(g, x, y, w, "dopamine", "Dopamine mode", "Add sounds and bouncing boxes to your clicks and swings. Only you see and hear them.", c.dopamine, v -> c.dopamine = v);
		if (c.dopamine) y = dopamineSettings(g, x, y, w, c);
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
		return listedPage(g, x, y, w, java.util.List.of("anvilSound"));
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

	private int autoWPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Auto W");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "aw", "Auto W", "Runs /allchat and says W when the server announces a live booster, like \"Steve just activated a live booster that gives Magic Find Booster\".",
				c.autoWEnabled, v -> c.autoWEnabled = v);
		y = noteRow(g, x, y, w, dev.zenith.core.Manners.WARNING);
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

	private int gamblePage(GuiGraphicsExtractor g, int x, int y, int w) {
		Feature gamble = Features.all().stream().filter(f -> f.id.equals("gamble")).findFirst().orElseThrow();
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, gamble.id, gamble.name, gamble.description, gamble.enabled(), gamble::setEnabled);
		if (!Gamble.bosses() && !searching() && !favMode) {
			y = noteRow(g, x, y, w, "Only Wormhole Cores spin so far. Click a boss to pick Wheel, Reel, Slots or Cards.");
		}
		for (Setting<?> st : gamble.settings()) y = settingRow(g, x, y, w, "gamble." + st.key, st, !gamble.enabled());
		return y;
	}

	/** One editable line of a list of messages, with a remove button. */
	private int listTextRow(GuiGraphicsExtractor g, int x, int y, int w, String id, List<String> list, int index, String hint) {
		if (folded()) return y;
		int h = 30, del = 18;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		Field text = field(() -> index < list.size() ? list.get(index) : "", v -> {
			if (index < list.size()) list.set(index, v);
		}, 256);
		if (id.equals(revealBox)) {
			revealBox = null;
			editing = text;
			editingOwner = id;
			caret = Integer.MAX_VALUE;
			editAnchor = -1;
			// Scrolls so the box, and the "Add" row under it, are on screen.
			int below = y + h + GAP + MIN_CARD + 20 - viewBottom;
			if (below > 0) scroll += below;
			else if (y < viewTop) scroll -= viewTop - y + 4;
		}
		textBox(g, id, x + 10, y + 7, w - 20 - del - 6, text, hint, id);
		removeButton(g, x + w - 10 - del, y + 7, () -> {
			if (index < list.size()) list.remove(index);
		});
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
		y = featurePage(g, x, y, w, Category.ITEMS);
		y = section(g, x, y, "Item tooltips");
		var designs = Config.ItemDesign.values();
		y = segmentRow(g, x, y, w, "itemdesign", "Design", switch (c.itemDesign) {
			case SERVER -> "Just as the server sends them.";
			case CLASSIC -> "A plain list, like Hypixel: no icons, the rarity in bold at the bottom.";
			case CARDS -> "The item and its rarity on top, stats lined up with dots, ruled sections.";
		}, new String[]{"Server", "Classic", "Cards"}, c.itemDesign.ordinal(), i -> c.itemDesign = designs[i]);
		if (c.itemDesign == Config.ItemDesign.CARDS) y = sliderRow(g, x, y, w, "cardsblack", "Black opacity", "How solid the black at the top of a card is.", c.cardsBlackOpacity, 0, 100, "%", v -> c.cardsBlackOpacity = v);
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
			y = toggleRow(g, x, y, w, "rargrad", "Gradient highlight", "The rarity color fading up through the slot.", c.rarityGradient, v -> c.rarityGradient = v);
			y = toggleRow(g, x, y, w, "rarback", "Gradient background", "A rarity colored plate behind the item, darker at the top.", c.rarityBackground, v -> c.rarityBackground = v);
			if (c.rarityBackground) y = sliderRow(g, x, y, w, "rarbackop", "Background opacity", "How strong the plate is.", c.rarityBackgroundOpacity, 20, 100, "%", v -> c.rarityBackgroundOpacity = v);
			y = toggleRow(g, x, y, w, "rarhot", "On the hotbar", "", c.rarityHotbar, v -> c.rarityHotbar = v);
			y = toggleRow(g, x, y, w, "rarscr", "In inventories and chests", "", c.rarityScreens, v -> c.rarityScreens = v);
			y = toggleRow(g, x, y, w, "rarsto", "In the storage view", "", c.rarityStorage, v -> c.rarityStorage = v);
			y = toggleRow(g, x, y, w, "rarprev", "In the inventory preview", "", c.rarityPreview, v -> c.rarityPreview = v);
		}
		return y;
	}

	private int dragSimPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = listedPage(g, x, y, w, DS_GENERAL);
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
		y = section(g, x, y, "Waypoints");
		nextNew = pageFresh;
		y = noteRow(g, x, y, w, "/z waypoint <name> saves a waypoint where you stand, kept until you remove it (/z waypoint remove <name>, or /z waypoints clear). /z waypoints lists them.");
		y = sliderRow(g, x, y, w, "wpsecs", "Waypoint time", "How long a waypoint from !coords stays up. /z waypoints clear removes them all.",
				c.waypointSeconds, 10, 600, "s", v -> c.waypointSeconds = v);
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
		y = toggleRow(g, x, y, w, "advsync", "Keep numbers exact", "Quietly checks /advent in the background (it never opens on screen) and puts the server's exact numbers back, so kills a Hyperion or Death Bow blast missed still count. Checks a few seconds after you kill something, every 8 seconds while you mine for a quest, and every so often otherwise, but never while a menu of yours is open.", c.adventSync, v -> c.adventSync = v);
		if (c.adventSync) y = sliderRow(g, x, y, w, "advsyncs", "Check every", "Seconds between background checks when you haven't killed anything.", c.adventSyncSecs, 15, 300, "s", v -> c.adventSyncSecs = v);
		y = toggleRow(g, x, y, w, "advsortdue", "Soonest due first", "Orders the presents by how soon their gift lapses, instead of by day. Today's can be claimed through tomorrow.", c.adventSortDue, v -> c.adventSortDue = v);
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
		return y;
	}

	private int chatToolsPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = featurePage(g, x, y, w, Category.CHAT, f -> !ALERTS.contains(f.id) && !f.id.equals("hideDrops") && !f.id.equals("closeMisses") && !f.id.equals("debugMessages"));
		y = section(g, x, y, "Emojis");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "emoji", "Emoji autocomplete", "Type : and two letters (like :so) for a list of emojis with previews; Tab or Enter picks one. A full name like :sob: turns into the emoji in the chat box. "
				+ Emojis.count() + " emojis.", c.emojiEnabled, v -> c.emojiEnabled = v);
		y = section(g, x, y, "Chat filter");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "cfilter", "Chat filter", "Hides chat lines that contain any phrase below. Paste part of a message you never want to see; capitals and colors don't matter.", c.chatFilterOn, v -> c.chatFilterOn = v);
		if (c.chatFilterOn) {
			y = toggleRow(g, x, y, w, "cfiltplayers", "Never hide players' messages", "Only hides what the server says, like drop messages. A player who mentions a filtered phrase in chat, party or a private message still shows.", c.chatFilterSkipPlayers, v -> c.chatFilterSkipPlayers = v);
			// The phrases stay folded away until asked for, so a long list doesn't bury the rest of the page.
			if (!c.chatFilters.isEmpty()) y = buttonRow(g, x, y, w, "cfiltshow", "Filtered phrases", c.chatFilters.size() + " saved.", filtersOpen ? "Hide ▴" : "Show ▾", () -> filtersOpen = !filtersOpen);
			if (filtersOpen && (!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.chatFilters.size(); i++) y = listTextRow(g, x, y, w, "cfilt" + i, c.chatFilters, i, "Paste a message or part of one…");
			y = buttonRow(g, x, y, w, "cfiltadd", "Add a phrase", "Another phrase to hide.", "Add", () -> {
				c.chatFilters.add("");
				filtersOpen = true;
				// Straight into the new box, ready to paste.
				revealBox = "cfilt" + (c.chatFilters.size() - 1);
			});
		}
		y = section(g, x, y, "Fake messages");
		nextNew = pageFresh;
		int n = c.fakeTemplates.size();
		y = buttonRow(g, x, y, w, "fake", "Fake messages", "Chat lines only you can see, with & color codes. /fake <message>, or the editor for colors and templates (" + n + " saved).",
				"Open editor", () -> minecraft.setScreen(new FakeScreen(this)));
		return y;
	}

	private int nameColorPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		if (CustomNames.hasRainbow(minecraft.getUser().getName())) {
			String description = "Show your rainbow in chat, the tab list and name tags for you and other Zenith users.";
			if (RainbowNames.pending()) description = "Changed on this device. Waiting to sync with other Zenith users.";
			else if (dev.zenith.feature.Cosmetics.on("goldname")) description += " Gold Name takes priority.";
			else if (!Config.get().customNamesEnabled) description += " Custom names are hidden on your device.";
			y = toggleRow(g,x,y,w,"myRainbow","Rainbow Name",description,RainbowNames.enabled(),RainbowNames::set);
		}
		if (dev.zenith.feature.Cosmetics.unlocked("pirate"))
			y = toggleRow(g,x,y,w,"colgoldname","Gold name","Show your gold name in chat, in the tab list and over your head.",
				dev.zenith.feature.Cosmetics.on("goldname"),v -> dev.zenith.feature.Cosmetics.set("goldname",v));
		else y = infoRow(g,x,y,w,"colgoldname","Gold name","Unlock this color with a pirate token.");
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
		return y;
	}

	private int namesPage(GuiGraphicsExtractor g, int x, int y, int w) {
		y = buttonRow(g,x,y,w,"nameColorPage","Name color","Rainbow, gold, gradients and custom names in Cosmetics.","Open",() -> {search=""; jump(Page.NAMECOLOR,"");});
		y = featurePage(g, x, y, w, Category.CHAT, f -> ALERTS.contains(f.id));
		return y;
	}

	private int visualGeneralPage(GuiGraphicsExtractor g, int x, int y, int w) {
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
		y = featurePage(g, x, y, w, Category.VISUAL);
		y = section(g, x, y, "Resource packs");
		nextNew = pageFresh;
		int moving = dev.zenith.feature.pack.AnimatedTextures.count();
		y = toggleRow(g, x, y, w, "packanim", "Animated textures", dev.zenith.feature.pack.AnimatedTextures.elsewhere() ? "Animatica is installed and already does this."
				: "Plays the moving menus, mobs and armor some resource packs have (the ones that used to need OptiFine or Animatica). " + (moving == 0 ? "Your packs have none right now." : "Your packs have " + moving + "."),
				c.packAnimations, v -> c.packAnimations = v);
		y = toggleRow(g, x, y, w, "keephud", "Keep my hotbar", "DragSim sends a pack with a plain hotbar, experience bar and crosshair that covers the ones in yours. This shows yours. Changing it reloads your packs for a moment.",
				c.keepHud, v -> c.keepHud = v);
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
		y = section(g, x, y, "Scythe effects");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "scythe", "Hide Frozen and Glacial Scythe effects", "Hides the ice trail and the sounds of Frozen and Glacial Scythes, yours and everyone else's.", c.scytheEffects, v -> c.scytheEffects = v);
		y = toggleRow(g, x, y, w, "scytheparts", "Hide the ice trail", "Hides the particles listed below.", c.scytheHideParticles, v -> c.scytheHideParticles = v);
		y = toggleRow(g, x, y, w, "scythesounds", "Mute the sounds", "Mutes the sounds listed below.", c.scytheHideSounds, v -> c.scytheHideSounds = v);
		y = toggleRow(g, x, y, w, "scytheline", "Show the beam as a line", "Draws one thin ice-blue line where the hidden trail was, so you can still see where the beam went.", c.scytheLine, v -> c.scytheLine = v);
		y = configText(g, x, y, w, "scytheplist", "Particles hidden", "Particle ids, separated by commas. Type /z effects near the effect (a scythe swing, a rune) to see the ones around you, each with a Hide button.",
				() -> c.scytheParticles, v -> c.scytheParticles = v, 300);
		y = configText(g, x, y, w, "scyteelist", "Entities hidden", "Entity ids, separated by commas, for effects that are not particles (a rune's flames can be display entities). /z effects lists the ones near you too, each with a Hide button.",
				() -> c.scytheEntities, v -> c.scytheEntities = v, 300);
		y = configText(g, x, y, w, "scytheslist", "Sounds muted", "Sound ids, separated by commas. /z effects lists these too.",
				() -> c.scytheSounds, v -> c.scytheSounds = v, 300);
		return y;
	}

	private int miningPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = featurePage(g, x, y, w, Category.MINING, f -> !ORION_IDS.contains(f.id));
		y = section(g, x, y, "Return portal");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "portalwp", "Auto waypoint for Return Portal (Wormholes)", "Marks the wormholes' return portal with a waypoint as soon as its floating label is in sight, and keeps it while you're there.",
				c.portalWaypoint, v -> c.portalWaypoint = v);
		return y;
	}

	private int generalPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = afkPage(g, x, y, w);
		y = featurePage(g, x, y, w, Category.UTILITY, f -> !AUCTIONS.contains(f.id));
		y = section(g, x, y, "Off-hand placement");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "offhand", "Disable off hand", "Your off hand does nothing: no placing blocks, no using items like books or food, no clicking blocks or mobs with it, and it never swings or dips on your screen, so it can't cut off your main hand's swing. Your main hand works as normal.",
				c.offhandBlock, v -> c.offhandBlock = v);
		y = keyRow(g, x, y, w, "offhandkey", "Toggle key", "Switch the off hand off or on in game.", Zenith.OFFHAND_KEY, false);
		y = section(g, x, y, "Quick join");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "qj", "DragSim button", "A button on Minecraft's title screen, left of the main buttons, that joins " + QuickJoin.ADDRESS + " in one click.",
				c.quickJoinButton, v -> c.quickJoinButton = v);
		y = section(g, x, y, "Hotbar");
		y = toggleRow(g, x, y, w, "scrolllock", "Lock hotbar scrolling", "Scrolling stops at the first and last slot instead of jumping from slot 9 back to slot 1 (or 1 to 9).",
				c.hotbarScrollLock, v -> c.hotbarScrollLock = v);
		y = section(g, x, y, "Discord");
		y = toggleRow(g, x, y, w, "discordrpc", "Discord activity", "Tells the Discord app you're playing Minecraft, even when it doesn't spot the game by itself. That also lets Discord offer the game for Go Live.", c.discordPresence, v -> c.discordPresence = v);
		if (c.discordPresence) y = buttonRow(g, x, y, w, "discordedit", "Customize activity", "Your own two lines with live values, pictures, the timer and up to two link buttons, with a preview.", "Open",
				() -> minecraft.setScreen(new DiscordScreen(this)));
		if (c.discordPresence) y = toggleRow(g, x, y, w, "discordafk", "AFK in activity", "While Zenith's AFK mode is on, your activity says AFKing with the credits gained and the time.", c.rpcAfk, v -> c.rpcAfk = v);
		if (c.discordPresence) y = toggleRow(g, x, y, w, "discordsrv", "Show DragSim in activity", "Shows Playing on DragSim under the game name when you're on DragSim; other servers show as Multiplayer.", c.discordShowServer, v -> c.discordShowServer = v);
		y = section(g, x, y, "Where Zenith runs");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "onlydragsim", "Only on DragSim", "Holds Zenith's features off everywhere except dragsim.co, its beta server and its regional proxies (EU, Asia, AU, US), and brings them back when you return. This menu still works anywhere.",
				c.onlyDragSim, v -> c.onlyDragSim = v);
		y = toggleRow(g, x, y, w, "zenithchannel", "Automatic /zenith on", "Turns on DragSim's Zenith data when you join dragsim.co or any of its addresses. The trackers read drops, kills, sacks and slayers from it. /zenith off switches this off too.",
				c.zenithChannel, ZenithChannel::choose);
		y = section(g, x, y, "Updates");
		return updatesPage(g, x, y, w);
	}

	private int auctionPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = featurePage(g, x, y, w, Category.UTILITY, f -> AUCTIONS.contains(f.id));
		y = featurePage(g, x, y, w, Category.INVENTORY, f -> f.id.equals("auctionTotal"));
		y = section(g, x, y, "Fire sale");
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "firesale", "Auto fire sale", "Runs /firesale the instant the server announces \"⚔ FIRE SALE! Limited stock\".", c.firesaleAuto, v -> c.firesaleAuto = v);
		y = toggleRow(g, x, y, w, "firecursor", "Safe cursor", "When the fire sale menu opens, puts the mouse two slots above the gems emerald instead of on it.", c.firesaleCursor, v -> c.firesaleCursor = v);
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
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "afkcommand", "/afk starts AFK mode", "Typing /afk on DragSim does the same as /z afk, so the menu is kept open for you.", c.afkCommand, v -> c.afkCommand = v);
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "afkperformance", "Performance mode", "While AFK mode has the /afk menu open, the world, HUD and other panels aren't drawn and the game runs at up to " + dev.zenith.feature.Afk.QUIET_FPS + " FPS. Everything comes back when the menu closes.", c.afkPerformance, v -> c.afkPerformance = v);
		nextNew = pageFresh;
		y = toggleRow(g, x, y, w, "afkcredits", "Dragon credits list", "Lists the credits you've earned beside the /afk menu: how many of each dragon, the total and your time AFK, for this session and in all.", c.afkCredits, v -> c.afkCredits = v);
		y = buttonRow(g, x, y, w, "afkcreditsopen", "See your credits", "Opens the list on its own. /z afk credits does the same.", "Open", () -> dev.zenith.feature.AfkCredits.open(this));
		y = section(g, x, y, "Auto reconnect");
		y = toggleRow(g, x, y, w, "reconnect", "Auto reconnect", "When you're disconnected, joins the server again after a few seconds, whatever the reason was. Leaving yourself never reconnects. If you were AFK, /afk runs again once you're back.",
				c.autoReconnect, v -> c.autoReconnect = v);
		if (c.autoReconnect) {
			y = sliderRow(g, x, y, w, "reconnectdelay", "Wait before reconnecting", "Seconds before each try (a little longer after each failed one, up to a minute).", c.reconnectDelay, 3, 60, "s", v -> c.reconnectDelay = v);
			y = toggleRow(g, x, y, w, "reconnectkeep", "Keep trying", "If joining fails (server down or restarting), keep trying until it works, instead of trying once. After a few failed tries it also uses DragSim's other addresses (us, eu, asia and au).", c.reconnectKeepTrying, v -> c.reconnectKeepTrying = v);
			y = toggleRow(g, x, y, w, "reconnectafk", "Only while AFK", "Only reconnect when AFK mode is on or the /afk menu was open.", c.reconnectOnlyAfk, v -> c.reconnectOnlyAfk = v);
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
		y = toggleRow(g, x, y, w, "highfive", "High fives", "Look at a player and press the key below. If they have Zenith and press theirs within 10 seconds, you both get confetti. It's sent as /msg \"o/ High five!\".",
				c.highFive, v -> c.highFive = v);
		y = keyRow(g, x, y, w, "highfivekey", "High five key", "Offer a high five to the player you're looking at, or answer one.", Zenith.HIGH_FIVE_KEY, !c.highFive);
		nextNew = pageFresh;
		y = segmentRow(g, x, y, w, "highfivedelay", "High five delay", "The least time between presses of the high five key. None lets you press it as often as you like.",
				new String[]{"None", "0.5s", "1s", "1.5s", "2s", "2.5s", "3s"}, c.highFiveDelay, i -> c.highFiveDelay = i);
		y = section(g, x, y, "Hugs, pokes and slaps");
		y = noteRow(g, x, y, w, "Type /hug <name>, /poke <name> or /slap <name>. Zenith users who get one see a pop-up and hear a sound.");
		y = section(g, x, y, "Profile viewer");
		nextNew = pageFresh;
		y = noteRow(g, x, y, w, "/zv <player> or /zp <player> opens a player's DragSim profile: skills, slayers, dungeons, every bag, and their networth and item values, priced with dragsim.co and DSM. These settings change how it looks.");
		y = toggleRow(g, x, y, w, "pvcmd", "/zp command", "Type /zp and a name to open their profile. Off removes the command, and /z and a name opens the profile instead.", c.zpCommand, v -> c.zpCommand = v);
		y = segmentRow(g, x, y, w, "pvbg", "Background", "The viewer's background: match Friends, use black, or pick a color. Set a second color in the profile Settings tab.",
				new String[]{"Friends", "Black", "Custom"}, c.profileBg, v -> c.profileBg = v);
		if (c.profileBg == 2) y = colorRow(g, x, y, w, "pvbgcol", "Background color", "The color behind everything in the viewer.", null, c.profileBgColor, v -> c.profileBgColor = v & 0xFFFFFF);
		y = sliderRow(g, x, y, w, "pvalpha", "Background opacity", "How see-through the background is. 100% hides the game behind it completely.", c.profileBgOpacity, 20, 100, "%", v -> c.profileBgOpacity = v);
		y = segmentRow(g, x, y, w, "pvbar", "Bar color", "The color of skill, slayer and dungeon bars: your menu accent, a flowing rainbow, or a color you pick.",
				new String[]{"Accent", "Rainbow", "Custom"}, c.profileBar, v -> c.profileBar = v);
		if (c.profileBar == 2) y = colorRow(g, x, y, w, "pvbarcol", "Bar color", "The color the bars fill with.", null, c.profileBarColor, v -> c.profileBarColor = v & 0xFFFFFF);
		y = toggleRow(g, x, y, w, "pvmax", "Rainbow when maxed", "A bar turns into a flowing rainbow once that skill or slayer is at its max level.", c.profileMaxRainbow, v -> c.profileMaxRainbow = v);
		y = buttonRow(g, x, y, w, "pvopen", "Try it on yourself", "Opens your own profile.", "Open", () -> dev.zenith.profile.ProfileViewer.show(minecraft.getUser().getName()));
		return y;
	}

	/** The friends list's settings: which layout (with a sketch of each), its theme, and what it shows. */
	private int friendsSection(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Friends list");
		nextNew = pageFresh;
		y = buttonRow(g, x, y, w, "fropen", "Friends list", "Browse server friends, send invites and open Zenith chats.",
				"Open", () -> minecraft.setScreen(new FriendsScreen(this, c.friendsStyle, false)));
		y = buttonRow(g, x, y, w, "frsettings", "Friends settings", "Edit your gradient, glass, layout, shortcuts and notifications.",
				"Customize", () -> minecraft.setScreen(new FriendsSettingsScreen(this)));
		y = toggleRow(g, x, y, w, "zfon", "Zenith friends", "Private chat with other Zenith users, sent through Zenith and never the Minecraft server.", c.zenithFriends, v -> c.zenithFriends = v);
		y = toggleRow(g, x, y, w, "frcmd", "/f list opens the menu", "Typing /f list opens the friends menu instead of printing the list in chat.",
				c.friendListOpensMenu, v -> c.friendListOpensMenu = v);
		if (!searching() && !folded()) {
			Config.FriendsStyle[] styles = Config.FriendsStyle.values();
			String[] names = {"List", "Grid", "Side panel"};
			int gap = 6, cw = (w - gap * 2) / 3, ch = 76;
			for (int i = 0; i < 3; i++) {
				Config.FriendsStyle s = styles[i];
				int cx = x + i * (cw + gap);
				boolean picked = c.friendsStyle == s;
				boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, cx, y, cw, ch);
				Draw.round(g, cx, y, cw, ch, 6, over ? Theme.CARD_HOVER : Theme.CARD);
				if (picked) Draw.roundOutline(g, cx, y, cw, ch, 6, Theme.accent(cx, y));
				sketch(g, s, cx + 6, y + 6, cw - 12, 43);
				Draw.text(g, font, names[i], cx + 7, y + 57, picked ? Theme.TEXT : Theme.MUTED);
				String pv = cw < 116 ? "›" : "Preview";
				int pvx = cx + cw - 12 - font.width(pv);
				boolean overPv = inView(mouseY) && Draw.inside(mouseX, mouseY, pvx - 5, y + 53, font.width(pv) + 10, 16);
				Draw.round(g, pvx - 5, y + 53, font.width(pv) + 10, 16, 5, overPv ? 0x36FFFFFF : 0x17FFFFFF);
				Draw.text(g, font, pv, pvx, y + 57, overPv ? Theme.TEXT : Theme.MUTED);
				hits.add(new Hit(cx, y, cw, ch, true, b -> {
					c.friendsStyle = s;
					Config.save();
				}));
				hits.add(new Hit(pvx - 5, y + 53, font.width(pv) + 10, 16, true, b -> minecraft.setScreen(new FriendsScreen(this, s, true))));
			}
			y += ch + GAP;
		}
		return y;
	}

	/** A tiny drawing of a friends list layout, for picking one. */
	private void sketch(GuiGraphicsExtractor g, Config.FriendsStyle s, int x, int y, int w, int h) {
		var theme = Config.get().friendsTheme;
		int acc = FriendsScreen.tone(theme, false), end = FriendsScreen.tone(theme, true);
		int tint = Anim.lerpColor(0xFF070915, acc, .3f);
		FriendsScreen.gradient(g, x, y, w, h, 5, tint, Anim.lerpColor(0xFF070915, end, .18f));
		if (s == Config.FriendsStyle.GRID) {
			int cw = (w - 14) / 3;
			for (int i = 0; i < 6; i++) {
				int bx = x + 4 + i % 3 * (cw + 3), by = y + 4 + i / 3 * 19;
				Draw.round(g, bx, by, cw, 16, 3, 0x65050710);
				Draw.round(g, bx + cw / 2 - 3, by + 3, 6, 6, 1, i == 0 ? acc : 0x80FFFFFF);
				Draw.rect(g, bx + cw / 4, by + 11, cw / 2, 1, 0x99FFFFFF);
			}
			return;
		}
		int lw = w / 2, lx = x + 4;
		if (s == Config.FriendsStyle.PANEL) {
			if (Config.get().friendsPanelRight) lx = x + w - lw - 4;
			Draw.round(g, lx - 2, y + 2, lw + 4, h - 4, 3, 0xA0080A14);
		} else {
			int cx = x + (w + lw) / 2;
			Draw.round(g, x + lw + 5, y + 4, w - lw - 9, h - 8, 4, 0x60050914);
			Draw.round(g, cx - 4, y + 9, 10, 10, 2, acc);
			Draw.rect(g, cx - 7, y + 22, 16, 2, 0x99FFFFFF);
			Draw.round(g, x + lw + 9, y + 29, w - lw - 17, 5, 2, end);
		}
		for (int i = 0; i < 4; i++) {
			int by = y + 5 + i * 9;
			Draw.round(g, lx, by, lw, 7, 2, i == 0 ? 0x28FFFFFF : 0x40000000);
			Draw.rect(g, lx + 2, by + 1, 5, 5, i == 0 ? acc : 0x70FFFFFF);
			Draw.rect(g, lx + 10, by + 3, lw - 18 - i % 2 * 6, 1, 0xAAFFFFFF);
			Draw.rect(g, lx + lw - 5, by + 2, 2, 2, 0xFF5BE5AD);
		}
	}

	private int commandsPage(GuiGraphicsExtractor g, int x, int y, int w) {
		Config c = Config.get();
		y = section(g, x, y, "Command keybinds");
		nextNew = pageFresh;
		y = noteRow(g, x, y, w, dev.zenith.core.Manners.WARNING);
		if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.commandBinds.size(); i++) y = bindRow(g, x, y, w, i, c.commandBinds.get(i));
		y = buttonRow(g, x, y, w, "bindadd", "Add a command keybind", "A key that runs a command, like /warp end or /pets. Set the key, then type the command.",
				"Add", () -> c.commandBinds.add(new Config.CommandBind()));
		y = section(g, x, y, "Short commands");
		nextNew = pageFresh;
		if ((!searching() || sectionMatch) && !folded()) for (int i = 0; i < c.aliases.size(); i++) y = aliasRow(g, x, y, w, i, c.aliases.get(i));
		y = buttonRow(g, x, y, w, "aliasadd", "Add a short command", "A short command that runs a longer one: /w for /warp, so /w end runs /warp end. Anything after it is passed along.",
				"Add", () -> c.aliases.add(new Config.Alias()));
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
		return y;
	}

	/** The staff teleport key and the player it goes to. */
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
		String keyName = waiting ? "Press…" : bind.key < 0 ? "Set key" : Keys.savedName(bind.key);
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
		String keyName = waiting ? "Press…" : bind.key < 0 ? "Set key" : Keys.savedName(bind.key);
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
	@Override
	public int configText(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description,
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
		y = toggleRow(g, x, y, w, "updauto", "Install updates automatically", "Downloads a new version by itself and installs it when you close Minecraft. Nothing restarts while you play.",
				Config.get().updateAuto, v -> Config.get().updateAuto = v);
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
		Page.sync();
		for (Page p : Page.values()) if (p.shown()) out.add(p);
		return out;
	}

	/** Where a setting drawn in the search results lives, so Shift + click can take you there. */
	private record SearchSpot(int y, int h, Page page, String section, String label) {
	}

	private final List<SearchSpot> spots = new ArrayList<>();
	/** The section being drawn, for the spots. */
	private String spotSection = "";
	/** The setting a Shift + click is taking you to, until its page has been drawn and scrolled to; and the one flashing after. */
	private String jumpRow, flashLabel;
	private Page jumpRowPage;
	private long flashAt;

	/** The section a What's New line is taking you to, until it has been drawn and scrolled to. */
	private String jumpKey;
	private int jumpTop = -1;
	/** A list's text box to start typing in as soon as it is drawn. */
	private String revealBox;

	/** Opens a page and, when a section is named, unfolds it and scrolls to it. */
	private void jump(Page to, String section) {
		MenuSounds.toggle();
		show(to);
		directory=false; detail=null; gridChecked=true;
		if(to==Page.TRACKERS) tracker=section.isEmpty()?null:section;
		scroll = 0;
		scrollShown = 0;
		anim.set("scroll", 0);
		contentHeight = 0;
		if (section.isEmpty()) return;
		jumpKey = to.id + "/" + section;
		Config.get().unfoldedSections.add(jumpKey);
		Config.save();
	}

	/** Where an older What's New link leads now that settings have changed tabs. */
	private static String moved(String link) {
		return switch (link) {
			case "collectibles/Name color" -> "namecolor";
			case "names/Gradient names" -> "namecolor/Gradient names";
			case "names/Custom names" -> "namecolor/Custom names";
			case "drops/Drop Gamble" -> "drops";
			case "chattools/Name Mention Alert" -> "names/Name Mention Alert";
			case "chattools/Private Message Alert" -> "names/Private Message Alert";
			case "dungeons/Puzzle Solvers" -> "solvers/Puzzle Solvers";
			case "items/Slayer Profit" -> "trackers/Slayer Profit";
			case "utilities/Auction Search" -> "auction/Auction Search";
			case "utilities/Enter Finishes Signs" -> "general/Enter Finishes Signs";
			case "utilities/Protector Tracker" -> "trackers/Protector Tracker";
			case "utilities" -> "general";
			case "vgeneral/Discord" -> "general/Discord";
			case "vgeneral/Top pop-ups" -> "appearance/Top pop-ups";
			default -> link;
		};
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
			List<Page> targets = new ArrayList<>();
			List<String> sections = new ArrayList<>();
			for (String raw : Changelog.visibleLines(r)) {
				String link = moved(Changelog.link(raw));
				int cut = link.indexOf('/');
				String id = cut < 0 ? link : link.substring(0, cut);
				Page to = visiblePages().stream().filter(p -> p.id.equals(id)).findFirst().orElse(null);
				targets.add(to);
				sections.add(cut < 0 ? "" : link.substring(cut + 1));
				List<String> wrapped = Draw.wrap(font, Changelog.text(raw), w - 46);
				bullets.add(wrapped);
				h += wrapped.size() * 10 + 3;
			}
			h += 6;
			Draw.round(g, x, y, w, h, R, Theme.CARD);
			if (latest) Draw.roundOutline(g, x, y, w, h, R, Theme.accentSoft(x, y, 0.5f));
			int vx = x + 12;
			Draw.round(g, vx, y + 10, font.width("v" + r.version()) + 10, 13, 4, latest ? Theme.accent(vx, y) : Theme.FIELD);
			Draw.text(g, font, "v" + r.version(), vx + 5, y + 13, 0xFFFFFFFF);
			int tx = vx + font.width("v" + r.version()) + 18;
			int room = x + w - 12 - tx - (latest ? font.width("Latest") + 8 : 0);
			String title = font.width(r.title()) <= room ? r.title() : font.plainSubstrByWidth(r.title(), room - font.width("…")) + "…";
			Draw.text(g, font, title, tx, y + 13, Theme.TEXT);
			if (latest) Draw.textRight(g, font, "Latest", x + w - 12, y + 13, Theme.accent(x + w, y));
			int ly = y + 32;
			for (int n = 0; n < bullets.size(); n++) {
				List<String> b = bullets.get(n);
				Page to = targets.get(n);
				int tall = b.size() * 10;
				boolean over = to != null && inView(mouseY) && Draw.inside(mouseX, mouseY, x + 8, ly - 2, w - 16, tall + 2);
				if (over) Draw.round(g, x + 8, ly - 2, w - 16, tall + 2, 4, Theme.CARD_HOVER);
				if (to != null) {
					Draw.textRight(g, font, "›", x + w - 12, ly, over ? Theme.accent(x + w, ly) : Theme.FAINT);
					if (over) tooltip = "Open " + to.title;
					String section = sections.get(n);
					hits.add(new Hit(x + 8, ly - 2, w - 16, tall + 2, true, button -> jump(to, section)));
				}
				Draw.circle(g, x + 17, ly + 4, 1, latest ? Theme.accent(x, ly) : Theme.FAINT);
				for (String part : b) {
					Draw.text(g, font, part, x + 24, ly, over || latest ? Theme.TEXT : Theme.MUTED);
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

	@Override
	public int section(GuiGraphicsExtractor g, int x, int y, String label) {
		spotSection = label;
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
		sectionLabel=label;
		if (renderingPage==Page.TRACKERS && tracker!=null && tracker.equals(label)) {
			sectionFolded=false;
			nextNew=false;
			return y;
		}
		if(detail!=null) {
			sectionFolded=!detail.equals(label);
			nextNew=false;
			return y;
		}
		if(sections.isEmpty()) hasIntro=y>layoutStart;
		sections.add(label);
		boolean open = Config.get().unfoldedSections.contains(key);
		sectionFolded = !open;
		Integer rows = sectionRowsShown.get(key);
		sectionRows.put(key, 0);
		y += 4;
		int h = 24;
		if (key.equals(jumpKey)) jumpTop = y;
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
		int textW = Math.max(60, w - (compact ? 22 : 34) - controlWidth);
		boolean small = compact;
		compact = false;
		List<String> lines = small ? List.of() : Draw.wrap(font, description, textW);
		int h = (small ? 24 : Math.max(MIN_CARD, 28 + lines.size() * 10)) + extraHeight;
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, h);
		float hov = anim.to(id + "hover", hover);
		Draw.round(g, x, y, w, h, R, Anim.lerpColor(Theme.CARD, Theme.CARD_HOVER, hov));
		if (searching() && !favMode && renderingPage != null) spots.add(new SearchSpot(y, h, renderingPage, spotSection, label));
		else if (!searching() && label.equals(jumpRow) && renderingPage == jumpRowPage) {
			jumpTop = y;
			flashLabel = label;
			flashAt = Util.getMillis();
		}
		if (label.equals(flashLabel) && renderingPage == jumpRowPage && Util.getMillis() - flashAt < 2000)
			Draw.roundOutline(g, x, y, w, h, R, Anim.withAlpha(Theme.accent(x, y), 1f - (Util.getMillis() - flashAt) / 2000f));
		Draw.rect(g, x + R, y, w - R * 2, 1, 0x10FFFFFF);
		String shown = Draw.fit(font, label, textW);
		if (small && hover && mouseX < x + textW && !description.isBlank()) tooltip = description;
		Draw.text(g, font, shown, x + 12, y + (small ? 8 : 9), dim ? Theme.MUTED : Theme.TEXT);
		if (nextNew) newPill(g, x + 16 + font.width(shown), y + 8);
		nextNew = false;
		for (int i = 0; i < lines.size(); i++) Draw.text(g, font, lines.get(i), x + 12, y + 21 + i * 10, dim ? Theme.FAINT : Theme.MUTED);
		return new Card(h, hov);
	}

	private void resettable(int x, int y, int w, int h, Runnable first, Runnable second, Runnable undo) {
		resets.add(new Hit(x, y, w, h, true, b -> {
			if (!Reset.run(first, second, undo)) return;
			MenuSounds.toggle();
			Config.save();
			Features.save();
			Toasts.show("Reset to default", true);
		}));
	}

	/** A line of plain muted text under a section heading: no card, nothing to click. */
	@Override
	public int noteRow(GuiGraphicsExtractor g, int x, int y, int w, String text) {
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

	@Override
	public int toggleRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, boolean value, Consumer<Boolean> set) {
		if(!searching() && sectionLabel!=null && detail==null) cards.putIfAbsent(sectionLabel,value);
		boolean starred = Config.get().favoriteToggles.contains(id);
		boolean result = searchResult(id, label, description);
		boolean main = favMode && starred && favShown(id) || result;
		if (favMode && main) favGroup = unfolded.contains(id) ? id : null;
		else if (!result && hidden(label, description)) return y;
		if (result) pageCalls++;
		y = heading(g, x, y);
		compact = favMode && main;
		Card c = card(g, id, x, y, w, label, description, main ? favMode ? 100 : 82 : 44, false, 0);
		Draw.toggle(g, x + w - 34, y + c.h / 2 - 5, anim.to(id + "on", value), c.hover);
		hits.add(new Hit(x, y, w, c.h, true, b -> {
			MenuSounds.toggle();
			set.accept(!value);
		}));
		resettable(x, y, w, c.h, () -> set.accept(!value), () -> set.accept(value), () -> {
		});
		// The star: adds the feature to Favorites (shown on hover, always once starred).
		int sx = x + w - 52, sy = y + c.h / 2 - 5;
		boolean overStar = inView(mouseY) && Draw.inside(mouseX, mouseY, sx - 3, sy - 3, 14, 15);
		if (starred || c.hover > 0.05f) {
			Draw.text(g, font, starred ? "★" : "☆", sx, sy + 1, starred ? Theme.accent(sx, sy) : overStar ? Theme.TEXT : Anim.withAlpha(Theme.FAINT, Math.max(c.hover, 0.4f)));
			if (overStar) tooltip = starred ? "Remove from favorites" : "Add to favorites";
			hits.add(new Hit(sx - 3, sy - 3, 14, 15, true, b -> toggleFavorite(id)));
		}
		// On Favorites: unfold the feature's own settings right here.
		if (main) unfoldButton(g, id, sx, sy);
		if (favMode && main) pinButton(g, id, sx - 47, sy, c.hover);
		return y + c.h + GAP;
	}

	/** The button left of the star that shows a favorite's settings. */
	private void unfoldButton(GuiGraphicsExtractor g, String id, int sx, int sy) {
		boolean open = unfolded.contains(id);
		int bw = 26, bh = 20, bx = sx - bw - 6, by = sy - 5;
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, bh);
		Draw.round(g, bx, by, bw, bh, 5, over ? Theme.accentSoft(bx, by, 0.35f) : Theme.FIELD);
		Draw.textScaled(g, font, open ? "▾" : "▸", bx + 9, by + 4, 1.5f, over ? Theme.TEXT : Theme.MUTED);
		if (over) tooltip = open ? "Fold its settings" : "Show its settings";
		hits.add(new Hit(bx, by, bw, bh, true, b -> {
			if (!unfolded.remove(id)) unfolded.add(id);
		}));
	}

	/** The favorites star at (sx, sy) for a row, and on Favorites the ▸ that unfolds its settings beside it. */
	private void star(GuiGraphicsExtractor g, String id, boolean starred, boolean main, int sx, int sy, float hover) {
		boolean overStar = inView(mouseY) && Draw.inside(mouseX, mouseY, sx - 3, sy - 3, 14, 15);
		if (starred || hover > 0.05f) {
			Draw.text(g, font, starred ? "★" : "☆", sx, sy + 1, starred ? Theme.accent(sx, sy) : overStar ? Theme.TEXT : Anim.withAlpha(Theme.FAINT, Math.max(hover, 0.4f)));
			if (overStar) tooltip = starred ? "Remove from favorites" : "Add to favorites";
			hits.add(new Hit(sx - 3, sy - 3, 14, 15, true, b -> toggleFavorite(id)));
		}
		if (main) unfoldButton(g, id, sx, sy);
		if (favMode && main) pinButton(g, id, sx - 47, sy, hover);
	}

	@Override
	public int sliderRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description,
			int value, int min, int max, String unit, IntConsumer set) {
		return sliderRow(g, x, y, w, id, label, description, value, min, max, v -> v + unit, set);
	}

	@Override
	public int sliderRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description,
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
		resettable(x, y, w, c.h, () -> set.accept(min), () -> set.accept(max), () -> set.accept(value));
		return y + c.h + GAP;
	}

	@Override
	public int segmentRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, String[] labels, int selected, IntConsumer set) {
		// A choice of modes is a feature switch too (Off / Only me / Everyone), so it can be starred like a toggle.
		boolean starred = Config.get().favoriteToggles.contains(id);
		boolean result = searchResult(id, label, description);
		boolean main = favMode && starred && favShown(id) || result;
		if (favMode && main) favGroup = unfolded.contains(id) ? id : null;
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
		compact = favMode && main;
		int beside = main ? favMode ? 74 : 54 : 20;
		Card c = card(g, id, x, y, w, label, description, below ? beside : total + beside, false, below ? segH + 8 : 0);
		resettable(x, y, w, c.h, () -> set.accept(selected == 0 ? 1 : 0), () -> set.accept(selected), () -> {
		});
		int sx = x + w - 12 - total, sy = below ? y + c.h - segH - 9 : y + (c.h - segH) / 2;
		star(g, id, starred, main, below ? x + w - 22 : sx - 18, below ? y + 7 : y + c.h / 2 - 5, c.hover);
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
	@Override
	public int choiceRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, String value, IntConsumer cycle) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		String shown = "‹  " + value + "  ›";
		int bw = Math.max(80, font.width(shown) + 16), bh = 16;
		Card c = card(g, id, x, y, w, label, description, bw, false, 0);
		int bx = x + w - 12 - bw, by = y + (c.h - bh) / 2;
		resettable(x, y, w, c.h, () -> cycle.accept(1), () -> cycle.accept(-1), () -> {
		});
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

	@Override
	public int buttonRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, String button, Runnable press) {
		// What opens a screen of its own can be starred too; a button that belongs to one item of a list can't.
		boolean star = id.indexOf('/') < 0, starred = star && Config.get().favoriteToggles.contains(id), main = favMode && starred && favShown(id);
		if (!main && hidden(label, description)) return y;
		y = heading(g, x, y);
		int bw = main ? font.width(button) + 16 : Math.max(70, font.width(button) + 20), bh = 16;
		compact = main;
		Card c = card(g, id, x, y, w, label, description, bw + (main ? 38 : star ? 18 : 0), false, 0);
		int bx = x + w - 12 - bw, by = y + (c.h - bh) / 2;
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, bh);
		float hov = anim.to(id + "btn", hover);
		int base = Theme.accent(bx, by);
		Draw.round(g, bx, by, bw, bh, 5, Anim.lerpColor(base, Anim.lerpColor(base, 0xFFFFFFFF, 0.25f), hov));
		Draw.textCentered(g, font, button, bx + bw / 2, by + 4, 0xFFFFFFFF);
		if (star) star(g, id, starred, false, bx - 17, y + c.h / 2 - 5, c.hover);
		if (main) pinButton(g, id, bx - 33, y + c.h / 2 - 5, c.hover);
		hits.add(new Hit(bx, by, bw, bh, true, b -> press.run()));
		return y + c.h + GAP;
	}

	@Override
	public int keyRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, KeyMapping key, boolean dim) {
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
		resets.add(new Hit(x, y, w, c.h, true, b -> {
			MenuSounds.toggle();
			Keys.bind(key, key.getDefaultKey());
			Toasts.show("Reset to default", true);
		}));
		return y + c.h + GAP;
	}

	/** A color setting: its swatch and hex code, which open the picker. */
	@Override
	public int colorRow(GuiGraphicsExtractor g, int x, int y, int w, String id, String label, String description, int[] palette, int current, IntConsumer set) {
		if (hidden(label, description)) return y;
		y = heading(g, x, y);
		int shown = current | 0xFF000000;
		int bw = font.width("#DDDDDD") + 32, bh = 18;
		Card c = card(g, id, x, y, w, label, description, bw, false, 0);
		int bx = x + w - 12 - bw, by = y + (c.h - bh) / 2;
		boolean open = picker != null && picker.owner.equals(id);
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, bh);
		Draw.round(g, bx, by, bw, bh, 5, Anim.lerpColor(Theme.FIELD, Theme.FIELD_HOVER, anim.to(id + "btn", hover || open)));
		if (open) Draw.roundOutline(g, bx, by, bw, bh, 5, Theme.accent(bx, by));
		Draw.round(g, bx + 3, by + 3, 14, 12, 4, 0x60FFFFFF);
		Draw.round(g, bx + 4, by + 4, 12, 10, 3, shown);
		Draw.text(g, font, ColorPicker.hex(shown), bx + 22, by + 5, Theme.TEXT);
		resettable(x, y, w, c.h, () -> set.accept(shown ^ 0x00FFFFFF), () -> set.accept(shown), () -> {
		});
		hits.add(new Hit(bx, by, bw, bh, true, b -> {
			// Beside the button, kept on the screen.
			int left = Math.clamp(bx - ColorPicker.WIDTH - 6, 4, Math.max(4, width - ColorPicker.WIDTH - 4));
			int top = Math.clamp(by - ColorPicker.HEIGHT / 2, 4, Math.max(4, height - ColorPicker.HEIGHT - 4));
			picker = new ColorPicker(id, left, top, shown, set);
		}));
		return y + c.h + GAP;
	}

	/** The open color popup, or null. */
	private ColorPicker picker;

	private void drawPicker(GuiGraphicsExtractor g) {
		if (picker == null) return;
		g.nextStratum();
		picker.draw(g);
		ColorPicker p = picker;
		textBox(g, "pickerhex", p.x + ColorPicker.PAD + 22, p.hexY(), ColorPicker.WIDTH - ColorPicker.PAD * 2 - 22, hexField(), "#RRGGBB", "pickerhex");
	}

	private Field hexField() {
		ColorPicker p = picker;
		return new Field() {
			public String get() {
				return p.text();
			}

			public void set(String value) {
				p.type(value);
			}

			public int max() {
				return 7;
			}

			public boolean accepts(String typed) {
				return typed.matches("[0-9a-fA-F#]");
			}

			public void enter() {
				editing = null;
				p.stopTyping();
				Config.save();
				Features.save();
			}
		};
	}

	private void closePicker() {
		if (picker == null) return;
		picker = null;
		editing = null;
		Config.save();
		Features.save();
	}

	/** A click while the picker is open: inside it works the picker, anywhere else just closes it. */
	private void pickerClick(double mx, double my) {
		if (!picker.over(mx, my)) {
			closePicker();
			return;
		}
		if (picker.overHex(mx, my)) {
			editing = hexField();
			editingOwner = "pickerhex";
			caret = picker.text().length();
			editAnchor = -1;
			return;
		}
		editing = null;
		picker.press(mx, my);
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
		resets.add(new Hit(x, y, w, c.h, true, b -> {
			MenuSounds.toggle();
			t.reset();
			Features.save();
			Toasts.show("Reset to default", true);
		}));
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
			// The text scrolls just enough to keep the caret in view.
			int len = value.length(), at = focused ? Math.clamp(caret, 0, len) : len;
			int start = Math.clamp(boxStart.getOrDefault(id, 0), 0, len);
			if (start > at) start = at;
			while (start < at && font.width(value.substring(start, at)) > w - 18) start++;
			boxStart.put(id, start);
			String shown = value.substring(start);
			while (font.width(shown) > w - 16 && !shown.isEmpty()) shown = shown.substring(0, shown.length() - 1);
			if (focused && editAnchor >= 0 && editAnchor != at) {
				int lo = Math.clamp(Math.min(at, editAnchor), start, start + shown.length()), hi = Math.clamp(Math.max(at, editAnchor), start, start + shown.length());
				if (hi > lo) {
					int sx = x + 7 + font.width(value.substring(start, lo)), ex = x + 7 + font.width(value.substring(start, hi));
					Draw.rect(g, sx, y + 2, ex - sx, 11, 0x663399FF);
				}
			}
			Draw.text(g, font, shown, x + 7, y + 4, Theme.TEXT);
			if (focused && Util.getMillis() / 500 % 2 == 0) Draw.rect(g, x + 8 + font.width(value.substring(start, at)), y + 3, 1, 10, Theme.TEXT);
		}
		hits.add(new Hit(x, y, w, h, true, b -> {
			editing = field;
			editingOwner = owner;
			// A click puts the caret between the letters nearest to it.
			String v = field.get();
			int start = Math.clamp(boxStart.getOrDefault(id, 0), 0, v.length()), best = v.length();
			double rel = mouseX - (x + 7);
			for (int i = start; i <= v.length(); i++) {
				if (font.width(v.substring(start, i)) >= rel - 2) {
					best = i > start && rel - font.width(v.substring(start, i - 1)) < font.width(v.substring(start, i)) - rel ? i - 1 : i;
					break;
				}
			}
			boolean shift = TextField.shiftHeld();
			int was = Math.clamp(caret, 0, v.length());
			if (!shift) editAnchor = -1;
			else if (editAnchor < 0) editAnchor = was;
			caret = best;
		}));
	}

	private Object editingOwner;
	/** Where the caret is in the box being typed in (a number past the end means the end), and how far each box is scrolled. */
	private int caret = Integer.MAX_VALUE;
	/** The other end of what's selected in the box being typed in; negative when nothing is. */
	private int editAnchor = -1;

	/** Puts {@code with} in place of the box's letters from {@code from} to {@code to}, as many as fit and are allowed. */
	private void editReplace(int from, int to, String with) {
		String v = editing.get();
		String head = v.substring(0, from), tail = v.substring(to);
		int room = editing.max() - head.length() - tail.length();
		StringBuilder in = new StringBuilder();
		for (int i = 0; i < with.length(); ) {
			int cp = with.codePointAt(i);
			String ch = new String(Character.toChars(cp));
			i += ch.length();
			if (in.length() + ch.length() <= room && editing.accepts(ch)) in.append(ch);
		}
		editing.set(head + in + tail);
		caret = from + in.length();
		editAnchor = -1;
	}
	private final java.util.Map<String, Integer> boxStart = new java.util.HashMap<>();

	private static int wordStart(String v, int at) {
		int i = at;
		while (i > 0 && v.charAt(i - 1) == ' ') i--;
		while (i > 0 && v.charAt(i - 1) != ' ') i--;
		return i;
	}

	private static int wordEnd(String v, int at) {
		int i = at;
		while (i < v.length() && v.charAt(i) == ' ') i++;
		while (i < v.length() && v.charAt(i) != ' ') i++;
		return i;
	}

	@Override
	public int commandKeyRow(GuiGraphicsExtractor g, int x, int y, int w, Config.CommandBind bind, String arrow, java.util.function.Supplier<String> get,
			Consumer<String> set, String hint, int max, String id) {
		if (folded()) return y;
		int h = 30;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		boolean waiting = bindingCommand == bind;
		String keyName = waiting ? "Press…" : bind.key < 0 ? "Set key" : Keys.savedName(bind.key);
		int kw = Math.max(60, font.width(keyName) + 16), kx = x + 10;
		boolean overKey = inView(mouseY) && Draw.inside(mouseX, mouseY, kx, y + 7, kw, 16);
		Draw.round(g, kx, y + 7, kw, 16, 5, waiting ? Theme.accentSoft(kx, y, 0.25f) : overKey ? Theme.FIELD_HOVER : Theme.FIELD);
		if (waiting) Draw.roundOutline(g, kx, y + 7, kw, 16, 5, Theme.accent(kx, y));
		Draw.textCentered(g, font, keyName, kx + kw / 2, y + 11, bind.key < 0 && !waiting ? Theme.FAINT : Theme.TEXT);
		hits.add(new Hit(kx, y + 7, kw, 16, true, b -> bindingCommand = waiting ? null : bind));
		int tx = kx + kw + 6;
		Draw.text(g, font, arrow, tx, y + 11, Theme.FAINT);
		int bx = tx + font.width(arrow) + 6;
		textBox(g, id, bx, y + 7, x + w - 10 - bx, field(get, set, max), hint, id);
		return y + h + GAP;
	}

	@Override
	public void markNew() {
		nextNew = pageFresh;
	}

	@Override
	public boolean plain() {
		return !searching() && !folded();
	}

	@Override
	public boolean listVisible() {
		return (!searching() || sectionMatch) && !folded();
	}

	@Override
	public void open(Screen screen) {
		minecraft.setScreen(screen);
	}

	@Override
	public int nameList(GuiGraphicsExtractor g, int x, int y, int w, String addHint, List<String> names, Consumer<String> add, Consumer<String> remove,
			java.util.function.Function<String, String> detail, java.util.function.IntSupplier dot, String emptyTitle, String emptyHint) {
		listAdd = add;
		y = addRow(g, x, y, w, addHint);
		return playerList(g, x, y, w, names, remove, detail, dot, emptyTitle, emptyHint);
	}

	private Consumer<String> listAdd = n -> {
	};
	private Consumer<String> listRemove = n -> {
	};
	private java.util.function.Function<String, String> listDetail = n -> "";
	private java.util.function.IntSupplier listDot = () -> Theme.ACCENT_2;

	private int addRow(GuiGraphicsExtractor g, int x, int y, int w, String hint) {
		if (folded()) return y;
		int h = MIN_CARD;
		Draw.round(g, x, y, w, h, R, Theme.CARD);
		int bw = 48, fy = y + (h - 16) / 2;
		textBox(g, "listadd", x + 9, fy, w - 18 - bw - 6, espBox, hint, espBox);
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
		listAdd.accept(name);
		espField = "";
	}

	private int playerList(GuiGraphicsExtractor g, int x, int y, int w, List<String> shownNames, Consumer<String> remove,
			java.util.function.Function<String, String> detail, java.util.function.IntSupplier dot, String emptyTitle, String emptyHint) {
		if (folded()) return y;
		listRemove = remove;
		listDetail = detail;
		listDot = dot;
		List<String> names = new ArrayList<>(shownNames);
		if (names.isEmpty()) {
			Draw.round(g, x, y, w, 44, R, Theme.CARD);
			Draw.textCentered(g, font, emptyTitle, x + w / 2, y + 12, Theme.MUTED);
			Draw.textCentered(g, font, Draw.fit(font, emptyHint, w - 20), x + w / 2, y + 25, Theme.FAINT);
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
		String extra = listDetail.apply(name);
		return font.width(name) + (extra.isEmpty() ? 0 : font.width(extra) + 5) + 32;
	}

	private void drawChip(GuiGraphicsExtractor g, String name, int x, int y, int w, int h) {
		boolean hover = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, h);
		float hov = anim.to("chip" + name, hover);
		Draw.round(g, x, y, w, h, 8, Anim.lerpColor(Theme.FIELD, Theme.FIELD_HOVER, hov));
		String dist = listDetail.apply(name);
		Draw.circle(g, x + 9, y + 9, 2, dist.isEmpty() ? Theme.FAINT : listDot.getAsInt());
		Draw.text(g, font, name, x + 15, y + 5, Theme.TEXT);
		if (!dist.isEmpty()) Draw.text(g, font, dist, x + 20 + font.width(name), y + 5, Theme.MUTED);
		int xx = x + w - 12;
		boolean overX = inView(mouseY) && Draw.inside(mouseX, mouseY, xx - 4, y, 14, h);
		Draw.text(g, font, "×", xx, y + 5, overX ? Theme.BAD : Theme.FAINT);
		Consumer<String> rm = listRemove;
		hits.add(new Hit(xx - 4, y, 14, h, true, b -> rm.accept(name)));
	}

	private boolean inView(double my) {
		return my >= viewTop && my < viewBottom;
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (animating) return true;
		if (picker != null) {
			pickerClick(event.x(), event.y());
			return true;
		}
		if (bindingCommand != null) {
			bindingCommand.key = Keys.combo(Keys.MOUSE_BASE + event.button(), event.modifiers());
			modifierWaiting = -1;
			bindingCommand = null;
			Config.save();
			return true;
		}
		searchFocused = false;
		if (listening != null) {
			// Any mouse button binds, left and right and the side ones too.
			Keys.bind(listening, InputConstants.Type.MOUSE.getOrCreate(event.button()), event.modifiers());
			modifierWaiting = -1;
			listening = null;
			return true;
		}
		if (event.button() == 2 && event.x() > px + SIDEBAR && inView(event.y())) {
			for (int i = resets.size() - 1; i >= 0; i--) {
				Hit h = resets.get(i);
				if (!Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) continue;
				h.action.accept(2);
				break;
			}
			return true;
		}
		if (event.button() == 0 && (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0 && searching() && !favMode && inView(event.y())) {
			// Shift + click on a search result: leave the search and show the setting where it lives.
			for (SearchSpot s : spots) {
				if (event.y() < s.y || event.y() >= s.y + s.h) continue;
				search = "";
				jump(s.page, s.section);
				jumpRow = s.label;
				jumpRowPage = s.page;
				return true;
			}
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
		anim.set("scroll",scroll);
	}

	private void dragRight(double my) {
		int viewH = viewBottom - viewTop, max = Math.max(0, contentHeight - viewH), pad = 14;
		scroll = (float) Math.clamp((my - viewTop - pad) / Math.max(1.0, viewH - 2.0 * pad), 0, 1) * max;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (picker != null) {
			picker.drag(event.x(), event.y());
			return true;
		}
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
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		rotating = false;
		if (picker != null) {
			picker.release();
			Config.save();
			Features.save();
		}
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
		closePicker();
		if (mx < px + SIDEBAR) {
			sideScroll -= (float) dy * 20;
			return true;
		}
		scroll -= (float) dy * 24;
		return true;
	}

	/** The search box's editing keys, as in any text box: arrows, Home and End (Shift selects), Ctrl+A, C, X and V. */
	private boolean searchKey(KeyEvent event) {
		int key = event.key(), length = search.length();
		int caret = Math.min(searchCaret, length), anchor = Math.min(searchAnchor, length);
		int low = Math.min(caret, anchor), high = Math.max(caret, anchor);
		boolean ctrl = (event.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0, shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
		if (ctrl && key == GLFW.GLFW_KEY_A) {
			searchAnchor = 0;
			searchCaret = length;
			searchFocused = true;
		} else if (ctrl && (key == GLFW.GLFW_KEY_C || key == GLFW.GLFW_KEY_X)) {
			if (low == high) return true;
			minecraft.keyboardHandler.setClipboard(search.substring(low, high));
			if (key == GLFW.GLFW_KEY_X) searchReplace(low, high, "");
		} else if (ctrl && key == GLFW.GLFW_KEY_V) {
			String clip = minecraft.keyboardHandler.getClipboard();
			if (clip != null) searchReplace(low, high, clip.replace("\r", "").replace('\n', ' ').replace('\t', ' ').replace("§", ""));
			searchFocused = true;
		} else if (key == GLFW.GLFW_KEY_BACKSPACE) {
			if (low != high) searchReplace(low, high, "");
			else if (caret > 0) searchReplace(ctrl ? wordStart(search, caret) : caret - 1, caret, "");
		} else if (key == GLFW.GLFW_KEY_DELETE) {
			if (low != high) searchReplace(low, high, "");
			else if (caret < length) searchReplace(caret, ctrl ? wordEnd(search, caret) : caret + 1, "");
		} else if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_END) {
			boolean left = key == GLFW.GLFW_KEY_LEFT;
			if (key == GLFW.GLFW_KEY_HOME) caret = 0;
			else if (key == GLFW.GLFW_KEY_END) caret = length;
			// Without Shift, an arrow first drops to that end of the selection.
			else if (!shift && low != high) caret = left ? low : high;
			else if (left) caret = ctrl ? wordStart(search, caret) : Math.max(0, caret - 1);
			else caret = ctrl ? wordEnd(search, caret) : Math.min(length, caret + 1);
			searchCaret = caret;
			searchAnchor = shift ? anchor : caret;
		} else return false;
		return true;
	}

	/** Puts {@code with} in place of the search's letters from {@code from} to {@code to}, up to its length limit. */
	private void searchReplace(int from, int to, String with) {
		String kept = search.substring(0, from) + search.substring(to);
		with = with.substring(0, Math.clamp(40 - kept.length(), 0, with.length()));
		search = kept.substring(0, from) + with + kept.substring(from);
		searchCaret = searchAnchor = from + with.length();
		scroll = 0;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key==GLFW.GLFW_KEY_ESCAPE && !searching() && !searchFocused && picker==null && editing==null
				&& bindingCommand==null && listening==null && (detail!=null || tracker!=null)) {
			toggleDirectory();
			return true;
		}
		if ((bindingCommand != null || listening != null) && Keys.isModifier(key)) {
			modifierWaiting = key;
			return true;
		}
		modifierWaiting = -1;
		if (picker != null && key == GLFW.GLFW_KEY_ESCAPE) {
			closePicker();
			return true;
		}
		if (bindingCommand != null) {
			bindingCommand.key = key == GLFW.GLFW_KEY_ESCAPE ? -1 : Keys.combo(key, event.modifiers());
			bindingCommand = null;
			Config.save();
			return true;
		}
		if (listening != null) {
			// Setting a key comes before everything else: the search box never sees it.
			searchFocused = false;
			Keys.bind(listening, key == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(key), event.modifiers());
			listening = null;
			return true;
		}
		if (searchFocused || editing == null && !search.isEmpty()) {
			if (searchKey(event)) return true;
			if (key == GLFW.GLFW_KEY_ESCAPE && (!search.isEmpty() || searchFocused)) {
				search = "";
				searchFocused = false;
				scroll = 0;
				return true;
			}
		}
		boolean shortcut = (event.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
		// Ctrl+F jumps to the search box.
		if (key == GLFW.GLFW_KEY_F && (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
			searchFocused = true;
			editing = null;
			return true;
		}
		if (editing != null) {
			String v = editing.get();
			int len = v.length(), cp = Math.clamp(caret, 0, len), an = editAnchor < 0 ? cp : Math.clamp(editAnchor, 0, len);
			int low = Math.min(cp, an), high = Math.max(cp, an);
			boolean shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
			boolean word = (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0;
			if (shortcut && key == GLFW.GLFW_KEY_A) {
				editAnchor = 0;
				caret = len;
			} else if (shortcut && (key == GLFW.GLFW_KEY_C || key == GLFW.GLFW_KEY_X)) {
				if (low != high) {
					minecraft.keyboardHandler.setClipboard(v.substring(low, high));
					if (key == GLFW.GLFW_KEY_X) editReplace(low, high, "");
				}
			} else if (shortcut && key == GLFW.GLFW_KEY_V) {
				String clip = minecraft.keyboardHandler.getClipboard();
				if (clip != null) editReplace(low, high, clip.replace("\r", "").replace('\n', ' ').replace('\t', ' '));
			} else if (key == GLFW.GLFW_KEY_BACKSPACE) {
				if (shortcut) {
					// Ctrl+Backspace clears the box.
					editing.set("");
					caret = 0;
					editAnchor = -1;
				} else if (low != high) editReplace(low, high, "");
				else if (cp > 0) editReplace(cp - 1, cp, "");
			} else if (key == GLFW.GLFW_KEY_DELETE) {
				if (low != high) editReplace(low, high, "");
				else if (cp < len) editReplace(cp, word ? wordEnd(v, cp) : cp + 1, "");
			} else if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_HOME || key == GLFW.GLFW_KEY_END) {
				boolean left = key == GLFW.GLFW_KEY_LEFT;
				int to;
				if (key == GLFW.GLFW_KEY_HOME) to = 0;
				else if (key == GLFW.GLFW_KEY_END) to = len;
				// Without Shift, an arrow first drops to that end of the selection.
				else if (!shift && low != high) to = left ? low : high;
				else if (left) to = word ? wordStart(v, cp) : Math.max(0, cp - 1);
				else to = word ? wordEnd(v, cp) : Math.min(len, cp + 1);
				editAnchor = shift ? (editAnchor < 0 ? cp : an) : -1;
				caret = to;
			} else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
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
		if (menu.getType() == InputConstants.Type.KEYSYM && menu.getValue() == key && Keys.allows(Zenith.MENU_KEY)) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	/** A modifier pressed while binding, waiting to see whether another key follows. */
	private int modifierWaiting = -1;

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (modifierWaiting == event.key() && (bindingCommand != null || listening != null)) {
			modifierWaiting = -1;
			if (bindingCommand != null) {
				bindingCommand.key = event.key();
				bindingCommand = null;
				Config.save();
			} else {
				Keys.bind(listening, InputConstants.Type.KEYSYM.getOrCreate(event.key()));
				listening = null;
			}
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (editing == null && listening == null && bindingCommand == null) {
			// Typing with nothing else to type into goes to the search box.
			String typed = event.codepointAsString();
			if (Config.get().searchNeedsClick && !searchFocused) return true;
			if (typed.codePointAt(0) >= 32 && typed.indexOf('§') < 0 && (searchFocused || !typed.isBlank())) {
				int caret = Math.min(searchCaret, search.length()), anchor = Math.min(searchAnchor, search.length());
				searchReplace(Math.min(caret, anchor), Math.max(caret, anchor), typed);
				searchFocused = true;
			}
			return true;
		}
		if (editing == null) return super.charTyped(event);
		String typed = event.codepointAsString();
		if (editing.accepts(typed)) {
			String v = editing.get();
			int cp = Math.clamp(caret, 0, v.length()), an = editAnchor < 0 ? cp : Math.clamp(editAnchor, 0, v.length());
			editReplace(Math.min(cp, an), Math.max(cp, an), typed);
		}
		return true;
	}
}
