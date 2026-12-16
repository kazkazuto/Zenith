package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Rainbow text everywhere text is drawn. Only letters change color: the screen, items and icons stay as they are. */
public final class RgbEverything extends Feature {
	/** What is being drawn right now, so each part can be left alone. */
	public enum Area {CHAT, SCOREBOARD, TAB, TITLES, TOOLTIP, SUGGESTIONS}

	private static RgbEverything instance;
	public static Area area;
	/** Set while the Zenith menu draws with its own rainbow text on. */
	public static boolean menu;

	private final IntSetting speed = add(new IntSetting("speed", "Speed", "How fast the colors move. 0 holds them still.", 3, 0, 10, ""));
	private final IntSetting spread = add(new IntSetting("spread", "Spread", "How much of the rainbow shows across the screen. 0 is one color at a time.", 3, 0, 10, ""));
	private final IntSetting saturation = add(new IntSetting("saturation", "Saturation", "Lower is softer on the eyes.", 55, 10, 100, "%"));
	private final IntSetting brightness = add(new IntSetting("brightness", "Brightness", "Lower is dimmer.", 100, 40, 100, "%"));
	private final BoolSetting plainOnly = add(new BoolSetting("plainOnly", "Only white and gray text", "Leaves colored text alone, so rank and rarity colors still mean something.", false));
	private final BoolSetting chat = add(new BoolSetting("chat", "Chat", "Rainbow chat.", false));
	private final BoolSetting scoreboard = add(new BoolSetting("scoreboard", "Scoreboard", "Rainbow sidebar.", true));
	private final BoolSetting tab = add(new BoolSetting("tab", "Tab list", "Rainbow player list.", true));
	private final BoolSetting titles = add(new BoolSetting("titles", "Titles and boss bars", "Rainbow titles, action bar and boss bar names.", true));
	private final BoolSetting menus = add(new BoolSetting("menus", "Menus and tooltips", "Rainbow text in menus and inventories.", true));
	private final BoolSetting lore = add(new BoolSetting("lore", "Item tooltips", "Rainbow item names and lore when you hover an item. Off keeps their own colors.", true));
	private final BoolSetting hud = add(new BoolSetting("hud", "HUD", "Rainbow text on Zenith's panels and the rest of the screen.", true));
	private final BoolSetting nametags = add(new BoolSetting("nametags", "Name tags", "Rainbow names and labels in the world.", true));
	private final BoolSetting accents = add(new BoolSetting("accents", "Zenith highlights", "Zenith's switches, outlines, bars and array list go rainbow too.", true));

	public RgbEverything() {
		super("rgbEverything", "RGB Everything", "Animated rainbow text everywhere. Pick which parts below.", Category.VISUAL, false);
		instance = this;
	}

	@Override
	public void init() {
	}

	private static boolean on() {
		return instance != null && instance.enabled();
	}

	/** The rainbow at a place across the screen, at this moment. */
	public static int color(float x, float y) {
		RgbEverything r = instance;
		return rainbow(x, y, r.speed.get(), r.spread.get(), r.saturation.get(), r.brightness.get());
	}

	private static int rainbow(float x, float y, int speed, int spread, int saturation, int brightness) {
		float width = Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledWidth());
		float hue = (x + y * 0.6f) / width * spread * 0.4f - (Util.getMillis() % 1_000_000) / 1000f * speed * 0.06f;
		return 0xFF000000 | Mth.hsvToRgb(Mth.positiveModulo(hue, 1f), saturation / 100f, brightness / 100f);
	}

	/** Copies this feature's sliders to the menu's own, where the menu's haven't been set yet. */
	public static void seedMenu() {
		dev.zenith.Config c = dev.zenith.Config.get();
		if (c.menuRgbSpeed < 0) c.menuRgbSpeed = instance.speed.get();
		if (c.menuRgbSpread < 0) c.menuRgbSpread = instance.spread.get();
		if (c.menuRgbSaturation < 0) c.menuRgbSaturation = instance.saturation.get();
	}

	private int menuColor(float x, float y) {
		dev.zenith.Config c = dev.zenith.Config.get();
		return rainbow(x, y, c.menuRgbSpeed, c.menuRgbSpread, c.menuRgbSaturation, brightness.get());
	}

	/** Whether Zenith's own highlights go rainbow. */
	public static boolean accents() {
		return on() && instance.accents.on();
	}

	private boolean wants(Area a) {
		if (a == null) return Minecraft.getInstance().screen != null ? menus.on() : hud.on();
		return switch (a) {
			case CHAT -> chat.on();
			case SCOREBOARD -> scoreboard.on();
			case TAB -> tab.on();
			case TITLES -> titles.on();
			case TOOLTIP -> lore.on();
			// The command popup stays as it is: the yellow entry is the one you're on.
			case SUGGESTIONS -> false;
		};
	}

	/** Letters of an ordinary font; the server's picture fonts and icons keep their own colors. */
	private static boolean letters(Style style, int codepoint) {
		if (codepoint >= 0xE000 && codepoint <= 0xF8FF) return false;
		if (!(style.getFont() instanceof FontDescription.Resource r)) return false;
		String space = r.id().getNamespace();
		return space.equals("minecraft") || space.equals("zenith");
	}

	private Style paint(Style style, int codepoint, float x, float y) {
		if (!letters(style, codepoint)) return style;
		TextColor c = style.getColor();
		if (!menu && plainOnly.on() && c != null) {
			int rgb = c.getValue(), red = rgb >> 16 & 255, green = rgb >> 8 & 255, blue = rgb & 255;
			if (Math.max(red, Math.max(green, blue)) - Math.min(red, Math.min(green, blue)) > 24) return style;
		}
		return style.withColor((menu ? menuColor(x, y) : color(x, y)) & 0xFFFFFF);
	}

	/** A line of text about to be drawn at a place on screen, in rainbow if its part is picked. */
	public static FormattedCharSequence recolor(FormattedCharSequence text, float x, float y, int base) {
		if (instance == null || !menu && (!on() || !instance.wants(area))) return text;
		RgbEverything r = instance;
		return sink -> {
			List<int[]> letters = new ArrayList<>();
			List<Style> styles = new ArrayList<>();
			text.accept((index, style, codepoint) -> {
				// Near-black text sits on a colored badge or outlines other text: it stays dark.
				int color = style.getColor() != null ? style.getColor().getValue() : base;
				letters.add(new int[]{index, codepoint, color});
				styles.add(style);
				return true;
			});
			boolean[] gradient = gradientWords(letters);
			for (int k = 0; k < letters.size(); k++) {
				int[] l = letters.get(k);
				Style style = styles.get(k);
				float at = x + 6 * k;
				if (!sink.accept(l[0], dark(l[2]) && !gradient[k] ? style : r.paint(style, l[1], at, y), l[1])) return false;
			}
			return true;
		};
	}

	/**
	 * Which letters belong to a word in three or more colors, such as a gradient name. A gradient that passes through
	 * black is painted all the way through: its dark letters are not a badge or an outline.
	 */
	private static boolean[] gradientWords(List<int[]> letters) {
		boolean[] out = new boolean[letters.size()];
		Set<Integer> colors = new HashSet<>();
		int start = 0;
		for (int k = 0; k <= letters.size(); k++) {
			if (k < letters.size() && !Character.isWhitespace(letters.get(k)[1])) {
				colors.add(letters.get(k)[2]);
				continue;
			}
			if (colors.size() >= 3) java.util.Arrays.fill(out, start, k, true);
			colors.clear();
			start = k + 1;
		}
		return out;
	}

	private static boolean dark(int rgb) {
		// Only black and near black: the server's gradients use dark blues and greens, which are painted like the rest.
		return Math.max(rgb >> 16 & 255, Math.max(rgb >> 8 & 255, rgb & 255)) < 64;
	}

	/** A name tag in the world, letter by letter. */
	public static Component nameTag(Component text) {
		if (!on() || !instance.nametags.on()) return text;
		MutableComponent out = Component.empty();
		int[] place = {0};
		text.getVisualOrderText().accept((index, style, codepoint) -> {
			out.append(Component.literal(Character.toString(codepoint)).withStyle(instance.paint(style, codepoint, 8 * place[0]++, 0)));
			return true;
		});
		return out;
	}
}
