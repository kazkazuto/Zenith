package dev.zenith.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.zenith.Config;
import dev.zenith.Keys;
import dev.zenith.Zenith;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The friends list's own settings, as the third tab beside Server friends and Zenith friends: its theme, keys, sorting
 * and what each friend shows. In the friends list's colors and gradient.
 */
public final class FriendsSettingsScreen extends Screen {
	private record Hit(int x, int y, int w, int h, Consumer<Integer> action) {
	}

	private final Screen parent;
	private final List<Hit> hits = new ArrayList<>();
	private final Anim anim = new Anim();
	private int px, py, pw, ph, viewTop, viewBottom, mouseX, mouseY, contentHeight;
	private float scroll, scrollShown;
	private KeyMapping listening;
	private String tooltip;

	public FriendsSettingsScreen(Screen parent) {
		super(Component.literal("Friends settings"));
		this.parent = parent;
	}

	public static void open() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		mc.setScreen(new FriendsSettingsScreen(null));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		Config.save();
		minecraft.setScreen(parent);
	}

	private static String themeName(Config.FriendsTheme t) {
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
			case CUSTOM -> "Custom";
		};
	}

	static void tabs(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, int x, int y, int w, int mx, int my, int active, Screen parent, TabHit hit) {
		int unread = dev.zenith.feature.ZenithFriends.unreadTotal() + dev.zenith.feature.ZenithFriends.incoming().size();
		String[] names = w < 320 ? new String[]{"Server", "Zenith", "Settings"} : new String[]{"Server friends", "Zenith friends", "Settings"};
		if (unread > 0) names[1] += " " + Math.min(99, unread);
		int tx = x;
		for (int i = 0; i < names.length; i++) {
			int tw = f.width(names[i]) + (w < 310 ? 12 : 22);
			boolean on = i == active, over = Draw.inside(mx, my, tx, y, tw, 19);
			int accent = FriendsScreen.accent(tx, y);
			if (on || over) Draw.round(g, tx, y, tw, 19, 5, on ? Anim.withAlpha(accent, .17f) : 0x18FFFFFF);
			Draw.textCentered(g, f, names[i], tx + tw / 2, y + 6, on ? accent : over ? Theme.TEXT : Theme.MUTED);
			if (on) Draw.round(g, tx + 8, y + 23, tw - 16, 2, 1, accent);
			else {
				int idx = i;
				hit.add(tx, y, tw, 19, () -> net.minecraft.client.Minecraft.getInstance().setScreen(switch (idx) {
					case 0 -> new FriendsScreen(parent, Config.get().friendsStyle, false);
					case 1 -> new ZenithFriendsScreen(parent);
					default -> new FriendsSettingsScreen(parent);
				}));
			}
			tx += tw + 2;
		}
		int bx = x + w - 17;
		boolean over = Draw.inside(mx, my, bx, y, 17, 19);
		Draw.textCentered(g, f, "×", bx + 8, y + 6, over ? Theme.BAD : Theme.MUTED);
		hit.add(bx, y, 17, 19, () -> net.minecraft.client.Minecraft.getInstance().screen.onClose());
	}

	private int section;

	interface TabHit {
		void add(int x, int y, int w, int h, Runnable action);
	}

	/** How many of the hits, from the first, are the tabs: everything after scrolls and only counts inside the panel. */
	private int tabHits;

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		anim.frame();
		Theme.refresh();
		hits.clear();
		tooltip = null;
		mouseX = mx;
		mouseY = my;
		pw = Math.min(574, width - 16);
		ph = Math.min(356, height - 16);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		Draw.rect(g, 0, 0, width, height, 0x58030712);
		FriendsScreen.panel(g, px, py, pw, ph);
		tabs(g, font, px + 10, py + 6, pw - 20, mx, my, 2, parent, (x, y, w, h, a) -> hits.add(new Hit(x, y, w, h, b -> a.run())));
		String[] sections = {"Appearance", "Friends list", "Messages"};
		int sw = (pw - 24) / 3;
		for (int i = 0; i < sections.length; i++) {
			int bx = px + 12 + i * sw, by = py + 38;
			boolean over = Draw.inside(mx, my, bx, by, sw - 2, 18);
			Draw.round(g, bx, by, sw - 2, 18, 5, section == i ? FriendsScreen.accent(bx, by) : over ? 0x30FFFFFF : 0x45000000);
			Draw.textCentered(g, font, sections[i], bx + sw / 2, by + 5, section == i ? 0xFF11131F : Theme.TEXT);
			int idx = i;
			hits.add(new Hit(bx, by, sw - 2, 18, b -> {
				section = idx;
				scroll = 0;
				anim.set("scroll", 0);
			}));
		}
		tabHits = hits.size();
		viewTop = py + 61;
		viewBottom = py + ph - 8;
		scroll = Math.clamp(scroll, 0, Math.max(0, contentHeight - (viewBottom - viewTop)));
		scrollShown = anim.to("scroll", scroll, 22f);
		int x = px + 14, w = pw - 28;
		int y = viewTop - Math.round(scrollShown), start = y;
		g.enableScissor(px + 2, viewTop, px + pw - 2, viewBottom);
		Config c = Config.get();
		if (section == 0) {
			y = heading(g, x, y, "Palette  ·  " + themeName(c.friendsTheme));
			var themes = Config.FriendsTheme.values();
			for (int i = 0; i < themes.length; i++) {
				var t = themes[i];
				int bx = x + i * w / themes.length, bw = (i + 1) * w / themes.length - i * w / themes.length - 3;
				boolean over = inView(my) && Draw.inside(mx, my, bx, y, bw, 24);
				FriendsScreen.gradient(g, bx + 2, y + 2, bw - 4, 20, 5, FriendsScreen.tone(t, false), FriendsScreen.tone(t, true));
				if (over || t == c.friendsTheme) Draw.roundOutline(g, bx, y, bw, 24, 6, over ? 0xBBFFFFFF : 0xFFFFFFFF);
				if (over) tooltip = themeName(t);
				hits.add(new Hit(bx, y, bw, 24, b -> c.friendsTheme = t));
			}
			y += 30;
			int a = FriendsScreen.tone(c.friendsTheme, false), b = FriendsScreen.tone(c.friendsTheme, true);
			color(g, x, y, (w - 4) / 2, "Top", a, v -> custom(v, b));
			color(g, x + (w + 4) / 2, y, (w - 4) / 2, "Bottom", b, v -> custom(a, v));
			y += 30;
			if (c.friendsTheme == Config.FriendsTheme.CUSTOM)
				y = toggle(g, x, y, w, "Pure black", "Use the gradient on highlights only.", c.friendsBlack, v -> c.friendsBlack = v);
			y = toggle(g, x, y, w, "Frosted glass", "Blur the world behind the menu.", c.friendsFrosted, v -> c.friendsFrosted = v);
			if (c.friendsFrosted) {
				y = choice(g, x, y, w, "Frost", "Adjust the blur strength.", Integer.toString(c.friendsFrost),
						step -> c.friendsFrost = Math.clamp(c.friendsFrost + step, 1, 10));
				y = choice(g, x, y, w, "Glass tint", "Lower values reveal more of the world.", c.friendsGlass + "%",
						step -> c.friendsGlass = Math.clamp(c.friendsGlass + step * 5, 10, 90));
			}
		} else if (section == 1) {
			y = heading(g, x, y, "Layout");
			y = segment(g, x, y, w, "View", "Your default friends layout.", new String[]{"List", "Grid", "Panel"}, c.friendsStyle.ordinal(), i -> c.friendsStyle = Config.FriendsStyle.values()[i]);
			y = segment(g, x, y, w, "Panel side", "Which side the side panel slides in from.", new String[]{"Left", "Right"}, c.friendsPanelRight ? 1 : 0, i -> c.friendsPanelRight = i == 1);

			y = heading(g, x, y, "Keys");
			y = key(g, x, y, w, "Friends key", "Opens the friends list in the layout you picked.", Zenith.FRIENDS_KEY);
			y = key(g, x, y, w, "Quick panel key", "Slides the side panel in over the game.", Zenith.FRIENDS_PANEL_KEY);

			y = heading(g, x, y, "The list");
			y = segment(g, x, y, w, "Sort", "How friends are ordered (online first either way).", new String[]{"Rank", "Name", "Place"}, c.friendsSort.ordinal(), i -> c.friendsSort = Config.FriendsSort.values()[i]);
			y = toggle(g, x, y, w, "Group by rank", "Online friends under a heading for each rank.", c.friendsGroupByRank, v -> c.friendsGroupByRank = v);
			y = toggle(g, x, y, w, "Hide offline", "Only show who's online.", c.friendsHideOffline, v -> c.friendsHideOffline = v);
			y = toggle(g, x, y, w, "Fold offline friends", "Offline friends start folded under one heading.", c.friendsOfflineFolded, v -> c.friendsOfflineFolded = v);

			y = heading(g, x, y, "What each friend shows");
			y = toggle(g, x, y, w, "Where they are", "The Village, the End, rift-1…", c.friendsShowLocation, v -> c.friendsShowLocation = v);
			y = toggle(g, x, y, w, "Ranks", "Ranks like [DRAGON] in their colors.", c.friendsShowRank, v -> c.friendsShowRank = v);
			y = toggle(g, x, y, w, "Custom names", "Players' custom (rainbow) names, as in chat.", c.friendsCustomNames, v -> c.friendsCustomNames = v);
			y = toggle(g, x, y, w, "Ironman icon", "♲ by players on an Ironman profile.", c.friendsShowIronman, v -> c.friendsShowIronman = v);
			y = toggle(g, x, y, w, "Zenith icon", "The Zenith icon by friends known to use Zenith.", c.friendsShowZenith, v -> c.friendsShowZenith = v);

		} else {
			y = heading(g, x, y, "Zenith friends");
			y = toggle(g, x, y, w, "Message pop-ups", "A card with their head when a Zenith friend messages you.", c.friendMessageToasts, v -> c.friendMessageToasts = v);
			if (c.friendMessageToasts) {
				y = choice(g, x, y, w, "Pop-up corner", "Where the card shows.", new String[]{"Bottom right", "Bottom left", "Top right", "Top left"}[Math.floorMod(c.friendToastCorner, 4)], step -> {
					c.friendToastCorner = Math.floorMod(c.friendToastCorner + step, 4);
					MessageToasts.preview();
				});
			}
			y = toggle(g, x, y, w, "Message sound", "A sound when a Zenith friend messages you.", c.friendMessageSound, v -> c.friendMessageSound = v);
			if (c.friendMessageSound) {
				y = choice(g, x, y, w, "Sound volume", "Each change plays it, to hear how loud it is.", c.friendSoundVolume + "%", step -> {
					c.friendSoundVolume = Math.clamp(c.friendSoundVolume + step * 10, 10, 100);
					MessageToasts.sound();
				});
			}
		}
		g.disableScissor();
		contentHeight = y - start;
		Scrollbar.draw(g, px + pw - 7, viewTop, viewBottom - viewTop, contentHeight, scrollShown, v -> {scroll=scrollShown=v; anim.set("scroll",v);});
		if (picker != null) {
			tooltip = null;
			picker.drawEditable(g, font);
		}
		if (tooltip != null) MenuTooltip.panel(g, font, tooltip, mx, my, width, height);
	}

	private static void custom(int top, int bottom) {
		Config c = Config.get();
		c.friendsColor = top;
		c.friendsColorEnd = bottom;
		c.friendsTheme = Config.FriendsTheme.CUSTOM;
	}

	private void color(GuiGraphicsExtractor g, int x, int y, int w, String title, int current, IntConsumer set) {
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, 24);
		Draw.round(g, x, y, w, 24, 5, over ? 0x28FFFFFF : 0x54050914);
		Draw.round(g, x + 7, y + 6, 12, 12, 3, current);
		Draw.text(g, font, title, x + 25, y + 8, Theme.MUTED);
		Draw.textRight(g, font, ColorPicker.hex(current), x + w - 8, y + 8, Theme.TEXT);
		hits.add(new Hit(x, y, w, 24, b -> {
			picker = new ColorPicker(title, Math.clamp(x + w / 2 - ColorPicker.WIDTH / 2, 4, width - ColorPicker.WIDTH - 4),
					Math.clamp(y - ColorPicker.HEIGHT / 2, 4, height - ColorPicker.HEIGHT - 4), current, set);
		}));
	}

	/** The open color popup, or null. */
	private ColorPicker picker;

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (picker == null) return super.mouseDragged(event, dx, dy);
		picker.drag(event.x(), event.y());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (picker != null) {
			picker.release();
			Config.save();
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
		if (picker == null) return super.charTyped(event);
		picker.input(event.codepointAsString());
		return true;
	}

	@Override
	public void removed() {
		FriendsScreen.unfrost();
		super.removed();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		// The glass does its own blur, and a frame can only be blurred once.
	}

	private int heading(GuiGraphicsExtractor g, int x, int y, String text) {
		Draw.rect(g, x, y + 6, 2, 9, FriendsScreen.accent(x, y));
		Draw.text(g, font, text.toUpperCase(java.util.Locale.ROOT), x + 7, y + 7, Theme.MUTED);
		return y + 21;
	}

	/** A row's card with its label and one-line description; returns the card's height. */
	private int card(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, int controlW) {
		int h = 30;
		Draw.round(g, x, y, w, h, 6, inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w, h) ? 0x18FFFFFF : 0x46050914);
		Draw.text(g, font, Draw.fit(font, label, w - controlW - 26), x + 10, y + 6, Theme.TEXT);
		Draw.text(g, font, Draw.fit(font, desc, w - controlW - 30), x + 10, y + 17, Theme.MUTED);
		if (inView(mouseY) && Draw.inside(mouseX, mouseY, x, y, w - controlW - 20, h) && font.width(desc) > w - controlW - 30) tooltip = desc;
		return h;
	}

	private int toggle(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, boolean on, Consumer<Boolean> set) {
		int h = card(g, x, y, w, label, desc, 30);
		int sw = 26, sh = 14, sx = x + w - 10 - sw, sy = y + (h - sh) / 2;
		float k = anim.to("t" + label, on ? 1f : 0f, 16f);
		Draw.round(g, sx, sy, sw, sh, 7, Anim.lerpColor(0x40FFFFFF, FriendsScreen.accent(sx, sy), k));
		Draw.circle(g, sx + 7 + Math.round(k * (sw - 14)), sy + 7, 5, 0xFFFFFFFF);
		hits.add(new Hit(x, y, w, h, b -> set.accept(!on)));
		return y + h + 4;
	}

	private int choice(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, String value, IntConsumer step) {
		int bw = Math.max(120, font.width(value) + 40);
		int h = card(g, x, y, w, label, desc, bw);
		int bx = x + w - 10 - bw, by = y + (h - 16) / 2;
		Draw.round(g, bx, by, bw, 16, 5, 0x40000000);
		Draw.textCentered(g, font, value, bx + bw / 2, by + 4, Theme.TEXT);
		for (int k = 0; k < 2; k++) {
			int ax = k == 0 ? bx : bx + bw - 16;
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, ax, by, 16, 16);
			Draw.textCentered(g, font, k == 0 ? "‹" : "›", ax + 8, by + 4, over ? FriendsScreen.accent(ax, by) : Theme.MUTED);
			int dir = k == 0 ? -1 : 1;
			hits.add(new Hit(ax, by, 16, 16, b -> step.accept(dir)));
		}
		hits.add(new Hit(bx + 16, by, bw - 32, 16, b -> step.accept(b == 1 ? -1 : 1)));
		return y + h + 4;
	}

	private int segment(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, String[] options, int sel, IntConsumer set) {
		int each = 0;
		for (String o : options) each = Math.max(each, font.width(o) + 14);
		int total = each * options.length;
		int h = card(g, x, y, w, label, desc, total);
		int sx = x + w - 10 - total, sy = y + (h - 16) / 2;
		Draw.round(g, sx, sy, total, 16, 5, 0x40000000);
		for (int i = 0; i < options.length; i++) {
			int ox = sx + i * each;
			boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, ox, sy, each, 16);
			if (i == sel) Draw.round(g, ox, sy, each, 16, 5, FriendsScreen.accent(ox, sy));
			else if (over) Draw.round(g, ox, sy, each, 16, 5, 0x30FFFFFF);
			Draw.textCentered(g, font, options[i], ox + each / 2, sy + 4, i == sel ? 0xFF111111 : Theme.MUTED);
			int idx = i;
			hits.add(new Hit(ox, sy, each, 16, b -> set.accept(idx)));
		}
		return y + h + 4;
	}

	private int key(GuiGraphicsExtractor g, int x, int y, int w, String label, String desc, KeyMapping key) {
		boolean waiting = listening == key;
		String name = waiting ? "Press a key…" : Keys.name(key);
		int bw = Math.max(70, font.width(name) + 18);
		int h = card(g, x, y, w, label, desc, bw);
		int bx = x + w - 10 - bw, by = y + (h - 16) / 2;
		boolean over = inView(mouseY) && Draw.inside(mouseX, mouseY, bx, by, bw, 16);
		Draw.round(g, bx, by, bw, 16, 5, waiting ? Anim.withAlpha(FriendsScreen.accent(bx, by), 0.35f) : over ? 0x50FFFFFF : 0x40000000);
		Draw.textCentered(g, font, name, bx + bw / 2, by + 4, key.isUnbound() && !waiting ? Theme.FAINT : Theme.TEXT);
		hits.add(new Hit(bx, by, bw, 16, b -> listening = waiting ? null : key));
		return y + h + 4;
	}

	private boolean inView(double my) {
		return my >= viewTop && my < viewBottom;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (listening != null) {
			Keys.bind(listening, InputConstants.Type.MOUSE.getOrCreate(event.button()), event.modifiers());
			listening = null;
			return true;
		}
		if (picker != null) {
			if (!picker.over(event.x(), event.y())) {
				picker = null;
				Config.save();
			} else picker.clickEditable(font, event.x(), event.y());
			return true;
		}
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			boolean tab = i < tabHits;
			if (!tab && !inView(event.y())) continue;
			if (Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) {
				h.action.accept(event.button());
				Config.save();
				return true;
			}
		}
		if (!Draw.inside(event.x(), event.y(), px, py, pw, ph)) {
			onClose();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (picker != null) return true;
		scroll -= (float) dy * 22;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (listening != null) {
			int key = event.key();
			if (Keys.isModifier(key)) return true;
			Keys.bind(listening, key == GLFW.GLFW_KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.Type.KEYSYM.getOrCreate(key), event.modifiers());
			listening = null;
			return true;
		}
		if (picker != null) {
			if (event.key() == GLFW.GLFW_KEY_ESCAPE || event.key() == GLFW.GLFW_KEY_ENTER) picker = null;
			else picker.key(event);
			Config.save();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (listening != null && Keys.isModifier(event.key())) {
			Keys.bind(listening, InputConstants.Type.KEYSYM.getOrCreate(event.key()));
			listening = null;
			return true;
		}
		return super.keyReleased(event);
	}
}
