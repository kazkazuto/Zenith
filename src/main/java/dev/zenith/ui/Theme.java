package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.Config.MenuTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/**
 * The menu's colours (ARGB). The surface colours change with the menu theme (Default, Christmas, Midnight or
 * Custom); {@link #refresh()} sets them for the frame. The accent can be a solid colour or an animated rainbow.
 */
public final class Theme {
	private Theme() {
	}

	// Surfaces: set by refresh() from the chosen theme.
	public static int SCRIM, PANEL, SIDEBAR, CARD, CARD_HOVER, FIELD, FIELD_HOVER, LINE, TEXT, MUTED, FAINT, OFF, TOOLTIP;

	// Fixed colours.
	public static final int ACCENT = 0xFF8B6CFF;
	public static final int ACCENT_2 = 0xFF5BD3FF;
	public static final int GOOD = 0xFF4ADE80;
	public static final int BAD = 0xFFF87171;
	public static final int KNOB_OFF = 0xFFAEB4C4;
	/** Drop Alerts' colour for a drop whose rarity colour hasn't been seen. */
	public static final int HALO = 0xFFFFD166;
	public static final int CHRISTMAS_RED = 0xFFE23D3D, CHRISTMAS_GREEN = 0xFF2FA35A, CHRISTMAS_GOLD = 0xFFFFC94A;
	public static final int HALLOWEEN_ORANGE = 0xFFFF8A1F;
	public static final int VALENTINE_PINK = 0xFFFF4D8D, SUMMER_SUN = 0xFFFFC233, EASTER_GREEN = 0xFF8EE3A1, NEW_YEAR_GOLD = 0xFFFFD45E;

	/**
	 * The season's theme on a date, or null outside every season: New Year on 31 December and 1 January, Christmas
	 * through the rest of December, Valentine's from 1 to 14 February, Easter in the week before Easter Sunday and the
	 * day after, Summer through June, July and August, Halloween through October.
	 */
	public static MenuTheme season(java.time.LocalDate d) {
		int m = d.getMonthValue(), day = d.getDayOfMonth();
		if (m == 12 && day == 31 || m == 1 && day == 1) return MenuTheme.NEW_YEAR;
		if (m == 12) return MenuTheme.CHRISTMAS;
		if (m == 2 && day <= 14) return MenuTheme.VALENTINES;
		java.time.LocalDate easter = easter(d.getYear());
		if (!d.isBefore(easter.minusDays(7)) && !d.isAfter(easter.plusDays(1))) return MenuTheme.EASTER;
		if (m >= 6 && m <= 8) return MenuTheme.SUMMER;
		if (m == 10) return MenuTheme.HALLOWEEN;
		return null;
	}

	/** Easter Sunday in a year (the Western date, by the anonymous Gregorian algorithm). */
	public static java.time.LocalDate easter(int y) {
		int a = y % 19, b = y / 100, c = y % 100, d = b / 4, e = b % 4, f = (b + 8) / 25, g = (b - f + 1) / 3;
		int h = (19 * a + b - d - g + 15) % 30, i = c / 4, k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = (a + 11 * h + 22 * l) / 451;
		int month = (h + l - 7 * m + 114) / 31, day = (h + l - 7 * m + 114) % 31 + 1;
		return java.time.LocalDate.of(y, month, day);
	}

	/** The theme in use: the one picked, or the season's when Seasonal is on (Christmas in December, Halloween in October). */
	public static MenuTheme current() {
		Config c = Config.get();
		if (c.seasonalTheme) {
			MenuTheme season = season(java.time.LocalDate.now());
			if (season != null) return season;
		}
		return c.menuTheme;
	}

	/** ESP outline colours. */
	public static final int[] SWATCHES = {
			0xFF5BD3FF, 0xFF8B6CFF, 0xFFFF5C8A, 0xFFFF6B4A,
			0xFFFFC53D, 0xFF4ADE80, 0xFF2DD4BF, 0xFFFFFFFF
	};

	/** Menu accent colours. */
	public static final int[] ACCENTS = {
			0xFF8B6CFF, 0xFF5BD3FF, 0xFFFF5C8A, 0xFFFF6B4A,
			0xFFFFC53D, 0xFF4ADE80, 0xFF2DD4BF, 0xFFE879F9
	};

	static {
		refresh();
	}

	/** Sets the surface colours for the current theme. Cheap: call it every frame. */
	public static void refresh() {
		apply(current());
	}

	/** A theme's colors (scrim, panel, sidebar, card, card hover, field, field hover, line, text, muted, faint, off, tooltip) without switching to it. */
	public static int[] colorsFor(MenuTheme t) {
		int[] saved = snapshot();
		apply(t);
		int[] out = snapshot();
		set(saved[0], saved[1], saved[2], saved[3], saved[4], saved[5], saved[6], saved[7], saved[8], saved[9], saved[10], saved[11], saved[12]);
		return out;
	}

	private static int[] snapshot() {
		return new int[]{SCRIM, PANEL, SIDEBAR, CARD, CARD_HOVER, FIELD, FIELD_HOVER, LINE, TEXT, MUTED, FAINT, OFF, TOOLTIP};
	}

	/** A theme's accent at a spot: its own color, its flowing gradient, or the accent you picked. */
	public static int accentFor(MenuTheme t, int x, int y) {
		if (isGlass(t)) return glassAccent(t, y);
		Integer own = themeAccent(t);
		if (own != null) return own;
		if (isAnimated(t)) return animatedAccent(t, x, y);
		return Config.get().accentColor | 0xFF000000;
	}

	// ------------------------------------------------------------------ the Friends menu's glass

	/** The Friends palette behind a Glass theme, or null for the other themes. */
	private static Config.FriendsTheme palette(MenuTheme t) {
		return switch (t) {
			case GLASS_SAKURA -> Config.FriendsTheme.SAKURA;
			case GLASS_RAINBOW -> Config.FriendsTheme.RAINBOW;
			case GLASS_GALAXY -> Config.FriendsTheme.GALAXY;
			case GLASS_OCEAN -> Config.FriendsTheme.OCEAN;
			case GLASS_AURORA -> Config.FriendsTheme.AURORA;
			case GLASS_EMBER -> Config.FriendsTheme.EMBER;
			case GLASS_SNOWFALL -> Config.FriendsTheme.SNOWFALL;
			case GLASS_MIDNIGHT -> Config.FriendsTheme.MIDNIGHT;
			case GLASS_CUSTOM -> Config.FriendsTheme.CUSTOM;
			default -> null;
		};
	}

	public static boolean isGlass(MenuTheme t) {
		return palette(t) != null;
	}

	/** A Glass theme's color at the top or bottom of the menu. */
	static int glassTone(MenuTheme t, boolean end) {
		if (t == MenuTheme.GLASS_CUSTOM) return (end ? Config.get().glassBottom : Config.get().glassTop) | 0xFF000000;
		return FriendsScreen.tone(palette(t), end);
	}

	static int glassBase(MenuTheme t, boolean end) {
		return t == MenuTheme.GLASS_CUSTOM && Config.get().glassBlack ? 0xFF000000 : FriendsScreen.base(glassTone(t, end), end);
	}

	/** Where the glass gradient runs from and how far: the open menu, or with 0 the whole screen (for the HUD). */
	static int glassTop, glassSpan;

	private static int glassAccent(MenuTheme t, int y) {
		int span = glassSpan > 0 ? glassSpan : Math.max(1, net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight());
		return FriendsScreen.bright(Anim.lerpColor(glassTone(t, false), glassTone(t, true), Math.clamp((y - glassTop) / (float) span, 0f, 1f)));
	}

	/** Solid versions of the glass surfaces, for screens and panels that aren't see-through. */
	private static void glass(MenuTheme t) {
		int base = Anim.lerpColor(glassBase(t, false), glassBase(t, true), 0.5f), dark = 0xFF050914, white = 0xFFFFFFFF;
		set(0x58030712, glassBase(t, false) & 0xFFFFFF | 0xF2000000, Anim.lerpColor(base, dark, 0.35f), Anim.lerpColor(base, dark, 0.27f), Anim.lerpColor(base, white, 0.09f),
				Anim.lerpColor(base, 0xFF000000, 0.35f), Anim.lerpColor(base, white, 0.16f), Anim.lerpColor(base, white, 0.13f),
				0xFFECEEF4, 0xFF959CAF, 0xFF6C748A, Anim.lerpColor(base, white, 0.25f), 0xF5090A0F);
	}

	private static void apply(MenuTheme theme) {
		Config c = Config.get();
		if (isGlass(theme)) {
			glass(theme);
			return;
		}
		switch (theme) {
			case VALENTINES -> set(0x99000000, 0xF21C0B13, 0xFF13070D, 0xFF2A1220, 0xFF35172A, 0xFF3C1B30, 0xFF4A223B, 0xFF33162A,
					0xFFFBEFF4, 0xFFD2A9BC, 0xFF8A6577, 0xFF46253A, 0xF50E050A);
			case SUMMER -> set(0x99000000, 0xF20A1C24, 0xFF071419, 0xFF0F2A35, 0xFF133442, 0xFF173B4A, 0xFF1D4859, 0xFF15323E,
					0xFFF1FAFC, 0xFFA5C6D0, 0xFF5F8390, 0xFF22434F, 0xF5050F13);
			case EASTER -> set(0x99000000, 0xF2191726, 0xFF110F1C, 0xFF221F33, 0xFF2A273F, 0xFF302C47, 0xFF3A3656, 0xFF29263A,
					0xFFF6F4FF, 0xFFB9B3D6, 0xFF726C93, 0xFF37334F, 0xF50B0A14);
			case NEW_YEAR -> set(0xA6000000, 0xF5080A14, 0xFF04060D, 0xFF10131F, 0xFF161A2A, 0xFF1A1F31, 0xFF22283E, 0xFF181C2B,
					0xFFF6F3EA, 0xFFB5B0A2, 0xFF6C6A63, 0xFF2A2D3A, 0xF8020308);
			case HALLOWEEN -> set(0x99000000, 0xF2150D1B, 0xFF0E0812, 0xFF21142A, 0xFF2B1A37, 0xFF32203E, 0xFF3D284B, 0xFF2C1C37,
					0xFFF7EEE6, 0xFFC2ABB9, 0xFF7B6678, 0xFF3B2A45, 0xF50B0610);
			case CHRISTMAS -> set(0x99000000, 0xF20D1F17, 0xFF08150E, 0xFF12291D, 0xFF193526, 0xFF1F3B2C, 0xFF284A38, 0xFF22402E,
					0xFFF6F2E6, 0xFFB7C5B4, 0xFF6C8470, 0xFF34493B, 0xF5071009);
			case MIDNIGHT -> set(0x00000000, 0xF7040405, 0xFF000000, 0xFF0D0D0F, 0xFF151518, 0xFF1A1A1D, 0xFF232327, 0xFF1A1A1D,
					0xFFF2F2F2, 0xFF8E8E94, 0xFF505056, 0xFF2A2A2E, 0xF8000000);
			case GALAXY -> fromBase(hsv(0.74f, 0.70f, 0.85f), 0.12f);
			case OCEAN -> fromBase(hsv(0.55f, 0.75f, 0.85f), 0.12f);
			case SUNSET -> fromBase(hsv(0.92f, 0.65f, 0.85f), 0.12f);
			case AURORA -> fromBase(hsv(0.45f, 0.70f, 0.80f), 0.11f);
			case SAKURA -> fromBase(hsv(0.94f, 0.45f, 0.90f), 0.13f);
			case EMBER -> fromBase(hsv(0.03f, 0.85f, 0.85f), 0.12f);
			case RAINBOW -> fromBase(hsv(0.68f, 0.30f, 0.80f), 0.11f);
			case FIRESTARTER -> fromBase(hsv(0.02f, 0.92f, 0.80f), 0.10f);
			case ELYSIA -> fromBase(hsv(0.90f, 0.42f, 0.88f), 0.12f);
			case CUSTOM -> {
				int base = hsv(c.customHue / 360f, c.customSat / 100f, Math.max(0.15f, c.customBright / 100f));
				// Pure black: black surfaces with just enough steps between them to tell a card from the panel; the
				// colour you picked stays on the accent.
				if (c.customBlack) {
					set(0x99000000, 0xF5000000, 0xFF000000, 0xFF0D0D0D, 0xFF161616, 0xFF141414, 0xFF1D1D1D, 0xFF242424,
							0xFFECEEF4, 0xFF9DA3B4, 0xFF636A7E, 0xFF2A2A2A, 0xF7000000);
					break;
				}
				set(0x99000000, mix(base, 0.16f, 0xF2), mix(base, 0.10f, 0xFF), mix(base, 0.24f, 0xFF), mix(base, 0.30f, 0xFF),
						mix(base, 0.34f, 0xFF), mix(base, 0.42f, 0xFF), mix(base, 0.28f, 0xFF),
						0xFFECEEF4, 0xFF9DA3B4, 0xFF636A7E, mix(base, 0.40f, 0xFF), mix(base, 0.08f, 0xF5));
			}
			default -> set(0x99000000, 0xF20F1118, 0xFF0B0D13, 0xFF161922, 0xFF1C202C, 0xFF222736, 0xFF2A3042, 0xFF242937,
					0xFFECEEF4, 0xFF959CAF, 0xFF5D6478, 0xFF353B4B, 0xF5090A0F);
		}
	}

	/** Surfaces made from one colour, as Custom does: {@code depth} is how bright the lightest surface gets. */
	private static void fromBase(int base, float depth) {
		set(0x99000000, mix(base, depth * 0.9f, 0xF2), mix(base, depth * 0.55f, 0xFF), mix(base, depth * 1.35f, 0xFF), mix(base, depth * 1.7f, 0xFF),
				mix(base, depth * 1.9f, 0xFF), mix(base, depth * 2.3f, 0xFF), mix(base, depth * 1.55f, 0xFF),
				0xFFECEEF4, 0xFF9DA3B4, 0xFF636A7E, mix(base, depth * 2.1f, 0xFF), mix(base, depth * 0.45f, 0xF5));
	}

	private static void set(int scrim, int panel, int sidebar, int card, int cardHover, int field, int fieldHover, int line,
			int text, int muted, int faint, int off, int tooltip) {
		SCRIM = scrim;
		PANEL = panel;
		SIDEBAR = sidebar;
		CARD = card;
		CARD_HOVER = cardHover;
		FIELD = field;
		FIELD_HOVER = fieldHover;
		LINE = line;
		TEXT = text;
		MUTED = muted;
		FAINT = faint;
		OFF = off;
		TOOLTIP = tooltip;
	}

	/** {@code base} darkened to {@code amount} of its brightness (towards near-black), at this alpha. */
	private static int mix(int base, float amount, int alpha) {
		int dark = 0x08090C;
		int rgb = Anim.lerpColor(0xFF000000 | dark, base | 0xFF000000, amount) & 0xFFFFFF;
		return alpha << 24 | rgb;
	}

	/** The accent colour at a spot on screen: solid (red for the Christmas theme), or the rainbow there at this moment. */
	public static int accent(int x, int y) {
		if (dev.zenith.feature.RgbEverything.accents()) return dev.zenith.feature.RgbEverything.color(x, y);
		Config c = Config.get();
		if (isGlass(current())) return glassAccent(current(), y);
		if (c.accentMode != Config.AccentMode.RAINBOW) {
			Integer own = themeAccent(current());
			if (own != null) return own;
			if (isAnimated(current())) return animatedAccent(current(), x, y);
			return c.accentColor | 0xFF000000;
		}
		float place = (x + y * 0.6f) / 420f;
		float time = Util.getMillis() / 1000f * c.rainbowSpeed * 0.05f;
		float hue = switch (c.rainbowStyle) {
			case STATIC -> place;
			case SHIFTING -> time;
			case WAVE -> place - time;
		};
		return hsv(hue, 0.62f, 1f);
	}

	/** A seasonal theme's own accent, or null for themes that use the accent you pick. */
	public static Integer themeAccent(MenuTheme t) {
		return switch (t) {
			case CHRISTMAS -> CHRISTMAS_RED;
			case HALLOWEEN -> HALLOWEEN_ORANGE;
			case VALENTINES -> VALENTINE_PINK;
			case SUMMER -> SUMMER_SUN;
			case EASTER -> EASTER_GREEN;
			case NEW_YEAR -> NEW_YEAR_GOLD;
			default -> null;
		};
	}

	/** The flowing themes: they colour the menu's accent with a moving gradient. */
	public static boolean isAnimated(MenuTheme t) {
		return switch (t) {
			case GALAXY, OCEAN, SUNSET, AURORA, SAKURA, EMBER, RAINBOW, FIRESTARTER, ELYSIA -> true;
			default -> false;
		};
	}

	private static final int[] FIRE = {0xFFFF3B1D, 0xFFFF7A1A, 0xFFFFC53D, 0xFFFF5A1A};
	/** Elysia: rose pink, lavender, pale gold. */
	private static final int[] ELYSIA = {0xFFFF8FC8, 0xFFE7A6FF, 0xFFFFB8E0, 0xFFFFE2A0};

	/** An animated theme's accent at a spot: its gradient, flowing across the menu. */
	public static int animatedAccent(MenuTheme t, int x, int y) {
		float place = (x + y * 0.6f) / 420f;
		Config.ArrayTheme at = switch (t) {
			case GALAXY -> Config.ArrayTheme.GALAXY;
			case OCEAN -> Config.ArrayTheme.OCEAN;
			case SUNSET -> Config.ArrayTheme.SUNSET;
			case AURORA -> Config.ArrayTheme.AURORA;
			case SAKURA -> Config.ArrayTheme.SAKURA;
			case EMBER -> Config.ArrayTheme.EMBER;
			case RAINBOW -> Config.ArrayTheme.RAINBOW;
			default -> null;
		};
		if (at != null) return ArrayListHud.color(at, place, x, y);
		int[] cols = t == MenuTheme.ELYSIA ? ELYSIA : FIRE;
		float p = place - Util.getMillis() / 1000f * (t == MenuTheme.ELYSIA ? 0.25f : 0.5f);
		float f = (p - (float) Math.floor(p)) * cols.length;
		int i = (int) f % cols.length;
		float k = f - (int) f;
		return Anim.lerpColor(cols[i], cols[(i + 1) % cols.length], k * k * (3 - 2 * k));
	}

	/** Whether a theme has moving decorations the Decorations switch turns on and off. */
	public static boolean hasDecorations(MenuTheme t) {
		return themeAccent(t) != null || isAnimated(t) && t != MenuTheme.RAINBOW;
	}

	/** A theme's own two-colour sample, for its swatch in the picker. */
	public static int[] sample(MenuTheme t) {
		if (isGlass(t)) return new int[]{glassTone(t, false), glassTone(t, true)};
		Integer own = themeAccent(t);
		if (own != null) return new int[]{own, own};
		if (isAnimated(t)) return new int[]{animatedAccent(t, 0, 0), animatedAccent(t, 160, 0)};
		return switch (t) {
			case MIDNIGHT -> new int[]{0xFF2A2A2E, 0xFF8E8E94};
			case CUSTOM -> {
				int b = hsv(Config.get().customHue / 360f, Config.get().customSat / 100f, Math.max(0.3f, Config.get().customBright / 100f));
				yield new int[]{b, b};
			}
			default -> new int[]{0xFF2A3042, ACCENT};
		};
	}

	public static int accent() {
		return accent(0, 0);
	}

	public static int accentSoft(int x, int y, float alpha) {
		return Anim.withAlpha(accent(x, y), alpha);
	}

	/** Hue (any number, wraps round), saturation and value (0 to 1) as an opaque colour. */
	public static int hsv(float hue, float sat, float val) {
		float h = (hue - (float) Math.floor(hue)) * 6f;
		int i = Math.min(5, (int) h);
		float f = h - i, p = val * (1 - sat), q = val * (1 - sat * f), t = val * (1 - sat * (1 - f));
		float r, g, b;
		switch (i) {
			case 0 -> { r = val; g = t; b = p; }
			case 1 -> { r = q; g = val; b = p; }
			case 2 -> { r = p; g = val; b = t; }
			case 3 -> { r = p; g = q; b = val; }
			case 4 -> { r = t; g = p; b = val; }
			default -> { r = val; g = p; b = q; }
		}
		return 0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
	}

	// ------------------------------------------------------------------ Christmas decorations

	private static boolean festive() {
		return current() == MenuTheme.CHRISTMAS && Config.get().themeDecorations;
	}

	private static boolean spooky() {
		return current() == MenuTheme.HALLOWEEN && Config.get().themeDecorations;
	}

	/** Snow drifting down inside the panel, drawn behind the content. */
	public static void snow(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		if (!festive()) return;
		snowAlways(g, px, py, pw, ph);
	}

	/** Snow inside a box whatever the menu theme is (the storage view's Christmas colors). */
	public static void snowAlways(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		if (!Config.get().themeDecorations) return;
		long now = Util.getMillis();
		for (int i = 0; i < 46; i++) {
			float seedX = fract(i * 0.6180339f), seedY = fract(i * 0.4142135f), speed = 0.012f + fract(i * 0.271f) * 0.02f;
			float drift = (float) Math.sin(now / 900.0 + i) * 6;
			int x = px + 4 + Math.round(seedX * (pw - 8) + drift);
			int y = py + Math.round(fract(seedY + now * speed / 1000f) * ph);
			int r = i % 3 == 0 ? 2 : 1;
			Draw.round(g, x, y, r * 2, r * 2, r, 0x55FFFFFF);
		}
	}

	/** Christmas: fairy lights and holly. Halloween: bats, a cobweb and pumpkins. Drawn over everything. */
	public static void decorations(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		decorationsFor(current(), g, px, py, pw, ph);
	}

	/** A theme's moving decorations (snow, petals, embers and so on) inside a box, for any theme. */
	public static void decorationsFor(MenuTheme theme, GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		if (!Config.get().themeDecorations) return;
		switch (theme) {
			case VALENTINES -> {
				valentines(g, px, py, pw, ph);
				return;
			}
			case SUMMER -> {
				summer(g, px, py, pw, ph);
				return;
			}
			case EASTER -> {
				easter(g, px, py, pw, ph);
				return;
			}
			case NEW_YEAR -> {
				newYear(g, px, py, pw, ph);
				return;
			}
			case EMBER -> {
				embers(g, px, py, pw, ph, 0xFFFF7A1A, 0xFFFFC53D, 22);
				return;
			}
			case FIRESTARTER -> {
				flames(g, px, py, pw, ph);
				embers(g, px, py, pw, ph, 0xFFFF5A1A, 0xFFFFD76A, 30);
				return;
			}
			case SAKURA -> {
				petals(g, px, py, pw, ph);
				return;
			}
			case GALAXY -> {
				stars(g, px, py, pw, ph);
				return;
			}
			case OCEAN -> {
				bubbles(g, px, py, pw, ph);
				return;
			}
			case AURORA -> {
				ribbons(g, px, py, pw);
				return;
			}
			case SUNSET -> {
				embers(g, px, py, pw, ph, 0xFFFF8FB5, 0xFFFFD45E, 14);
				return;
			}
			default -> {
			}
		}
		if (theme == MenuTheme.HALLOWEEN) {
			halloween(g, px, py, pw, ph);
			return;
		}
		if (theme != MenuTheme.CHRISTMAS) return;
		long now = Util.getMillis();
		// The wire: a gentle sag between hooks every 60 pixels.
		int[] colours = {CHRISTMAS_RED, CHRISTMAS_GOLD, CHRISTMAS_GREEN, 0xFF5BB8FF};
		for (int x = px + 10; x < px + pw - 10; x += 2) {
			double t = ((x - px - 10) % 60) / 60.0;
			int sag = (int) Math.round(Math.sin(t * Math.PI) * 5);
			Draw.rect(g, x, py + 1 + sag, 2, 1, 0xFF2B3A2F);
		}
		int n = 0;
		for (int x = px + 25; x < px + pw - 12; x += 30, n++) {
			double t = ((x - px - 10) % 60) / 60.0;
			int sag = (int) Math.round(Math.sin(t * Math.PI) * 5);
			int col = colours[n % colours.length];
			boolean lit = ((now / 600) + n) % 3 != 0;
			if (lit) Draw.circle(g, x, py + 6 + sag, 5, Anim.withAlpha(col, 0.25f));
			Draw.rect(g, x - 1, py + 1 + sag, 3, 2, 0xFF5F6B60);
			Draw.round(g, x - 2, py + 3 + sag, 5, 6, 2, lit ? col : Anim.lerpColor(col, 0xFF000000, 0.55f));
		}
		// Holly: two leaves and three berries in the bottom-right corner.
		int hx = px + pw - 30, hy = py + ph - 22;
		Draw.round(g, hx - 10, hy + 2, 14, 7, 3, 0xFF1F7A3E);
		Draw.round(g, hx + 6, hy + 2, 14, 7, 3, 0xFF23884A);
		Draw.circle(g, hx + 4, hy + 2, 3, CHRISTMAS_RED);
		Draw.circle(g, hx + 9, hy + 1, 3, 0xFFC92F2F);
		Draw.circle(g, hx + 6, hy + 6, 3, 0xFFE85050);
	}

	// ------------------------------------------------------------------ the animated themes

	/** Sparks rising from the bottom, fading as they go. */
	private static void embers(GuiGraphicsExtractor g, int px, int py, int pw, int ph, int a, int b, int count) {
		long now = Util.getMillis();
		for (int i = 0; i < count; i++) {
			float t = fract(now / (4200f + i % 5 * 600f) + i * 0.37f);
			int x = px + 6 + Math.round(fract(i * 0.618f) * (pw - 12) + (float) Math.sin(now / 500.0 + i) * 5);
			int y = py + ph - Math.round(t * ph);
			int s = i % 4 == 0 ? 2 : 1;
			Draw.rect(g, x, y, s, s, Anim.withAlpha(i % 2 == 0 ? a : b, 0.85f * (1f - t)));
		}
	}

	/** Tongues of flame along the bottom edge, flickering. */
	private static void flames(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		long now = Util.getMillis();
		for (int x = 2; x < pw - 2; x += 3) {
			double n = Math.sin(x * 0.31 + now / 140.0) * 0.5 + Math.sin(x * 0.13 - now / 230.0) * 0.35 + Math.sin(x * 0.7 + now / 90.0) * 0.15;
			int h = 4 + (int) Math.round((n + 1) * 5);
			int bottom = py + ph - 1;
			Draw.rect(g, px + x, bottom - h, 3, h, 0x66E23D1D);
			Draw.rect(g, px + x, bottom - h * 2 / 3, 3, h * 2 / 3, 0x99FF7A1A);
			Draw.rect(g, px + x, bottom - h / 3, 3, h / 3, 0xCCFFC53D);
		}
	}

	private static void petals(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		long now = Util.getMillis();
		int[] pinks = {0xBBFFB7D0, 0xBBFF8FB5, 0x99FFFFFF};
		for (int i = 0; i < 22; i++) {
			float t = fract(now / 9000f + i * 0.29f);
			int x = px + 4 + Math.round(fract(i * 0.618f) * (pw - 8) + (float) Math.sin(now / 800.0 + i * 1.7) * 14);
			int y = py + Math.round(t * ph);
			boolean wide = (now / 300 + i) % 2 == 0;
			Draw.round(g, x, y, wide ? 4 : 3, wide ? 3 : 4, 1, pinks[i % pinks.length]);
		}
	}

	private static void stars(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		long now = Util.getMillis();
		for (int i = 0; i < 38; i++) {
			int x = px + 4 + Math.round(fract(i * 0.618f) * (pw - 8)), y = py + 4 + Math.round(fract(i * 0.4142f + 0.1f) * (ph - 8));
			float tw = 0.35f + 0.65f * (float) (Math.sin(now / 700.0 + i * 2.3) * 0.5 + 0.5);
			Draw.rect(g, x, y, 1, 1, Anim.withAlpha(0xFFFFFFFF, tw));
			if (i % 6 == 0) {
				Draw.rect(g, x - 1, y, 3, 1, Anim.withAlpha(0xFFC7A6F0, tw * 0.5f));
				Draw.rect(g, x, y - 1, 1, 3, Anim.withAlpha(0xFFC7A6F0, tw * 0.5f));
			}
		}
	}

	private static void bubbles(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		long now = Util.getMillis();
		for (int i = 0; i < 16; i++) {
			float t = fract(now / (6500f + i % 4 * 700f) + i * 0.31f);
			int x = px + 8 + Math.round(fract(i * 0.618f) * (pw - 16) + (float) Math.sin(now / 900.0 + i) * 4);
			int y = py + ph - Math.round(t * ph);
			int r = 2 + i % 3;
			Draw.roundOutline(g, x, y, r * 2, r * 2, r, Anim.withAlpha(0xFF9BE8FF, 0.6f * (1f - t)));
		}
	}

	/** Soft ribbons of light swaying across the top. */
	private static void ribbons(GuiGraphicsExtractor g, int px, int py, int pw) {
		long now = Util.getMillis();
		for (int x = 2; x < pw - 2; x += 3) {
			double w = Math.sin(x * 0.045 + now / 1400.0) * 6 + Math.sin(x * 0.02 - now / 2300.0) * 8;
			int y = py + 10 + (int) Math.round(w);
			float fade = 0.35f + 0.25f * (float) Math.sin(x * 0.03 + now / 1800.0);
			Draw.rect(g, px + x, y, 3, 14, Anim.withAlpha(animatedAccent(MenuTheme.AURORA, px + x, py), fade * 0.5f));
			Draw.rect(g, px + x, y + 14, 3, 10, Anim.withAlpha(animatedAccent(MenuTheme.AURORA, px + x, py), fade * 0.2f));
		}
	}

	private static void halloween(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		long now = Util.getMillis();
		// A cobweb in the top-left corner.
		int web = 0x50FFFFFF;
		for (int i = 0; i < 5; i++) {
			int r = 6 + i * 6;
			for (int a = 0; a <= 90; a += 6) {
				double rad = Math.toRadians(a);
				Draw.rect(g, px + (int) Math.round(Math.cos(rad) * r), py + (int) Math.round(Math.sin(rad) * r), 1, 1, web);
			}
		}
		for (int a = 0; a <= 90; a += 30) {
			double rad = Math.toRadians(a);
			for (int r = 0; r < 32; r += 2) Draw.rect(g, px + (int) Math.round(Math.cos(rad) * r), py + (int) Math.round(Math.sin(rad) * r), 1, 1, web);
		}
		// Bats flapping along the top.
		for (int i = 0; i < 4; i++) {
			float t = fract(now / 9000f + i * 0.27f);
			int bx = px + 40 + Math.round(t * (pw - 80)), by = py + 10 + (int) Math.round(Math.sin(now / 400.0 + i * 2) * 4);
			boolean up = (now / 160 + i) % 2 == 0;
			Draw.round(g, bx - 2, by - 1, 4, 4, 2, 0xFF1A1020);
			Draw.rect(g, bx - 7, by + (up ? -2 : 1), 5, 2, 0xFF1A1020);
			Draw.rect(g, bx + 2, by + (up ? -2 : 1), 5, 2, 0xFF1A1020);
		}
		// Two pumpkins in the bottom-right corner.
		pumpkin(g, px + pw - 36, py + ph - 20, 8);
		pumpkin(g, px + pw - 18, py + ph - 16, 6);
	}

	// ------------------------------------------------------------------ Valentine's, Summer, Easter, New Year

	/** A small pixel heart, centred on (cx, cy), {@code s} pixels per block. */
	private static void heart(GuiGraphicsExtractor g, int cx, int cy, int s, int color) {
		String[] rows = {".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."};
		int x0 = cx - 7 * s / 2, y0 = cy - 6 * s / 2;
		for (int r = 0; r < rows.length; r++)
			for (int c = 0; c < 7; c++) if (rows[r].charAt(c) == 'X') Draw.rect(g, x0 + c * s, y0 + r * s, s, s, color);
	}

	/** Hearts drifting up the panel, and a big one in the corner. */
	private static void valentines(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		long now = Util.getMillis();
		int[] pinks = {0x66FF4D8D, 0x55FF8FB5, 0x44FFFFFF, 0x66E8336F};
		for (int i = 0; i < 14; i++) {
			float t = fract(now / 7000f + i * 0.37f);
			int x = px + 20 + Math.round(fract(i * 0.618f) * (pw - 40) + (float) Math.sin(now / 700.0 + i) * 5);
			int y = py + ph - Math.round(t * ph);
			heart(g, x, y, i % 3 == 0 ? 2 : 1, Anim.withAlpha(pinks[i % pinks.length], (pinks[i % pinks.length] >>> 24) / 255f * (1f - t)));
		}
		heart(g, px + pw - 24, py + ph - 20, 2, VALENTINE_PINK);
	}

	/** A sun turning in the top corner and a gentle wave along the bottom. */
	private static void summer(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		long now = Util.getMillis();
		int cx = px + pw - 22, cy = py + 18;
		for (int i = 0; i < 12; i++) {
			double a = now / 3000.0 + i * Math.PI / 6;
			for (int r = 12; r < 17; r++) Draw.rect(g, cx + (int) Math.round(Math.cos(a) * r), cy + (int) Math.round(Math.sin(a) * r), 1, 1, 0xCCFFD45E);
		}
		Draw.circle(g, cx, cy, 9, SUMMER_SUN);
		Draw.circle(g, cx - 2, cy - 2, 4, 0xFFFFE38A);
		for (int x = px + 8; x < px + pw - 8; x += 2) {
			int wave = (int) Math.round(Math.sin((x - px) / 14.0 + now / 600.0) * 2);
			Draw.rect(g, x, py + ph - 6 + wave, 2, 2, 0x8840C4E0);
			Draw.rect(g, x, py + ph - 3 + wave, 2, 1, 0x5540C4E0);
		}
	}

	/** Pastel eggs in the corner and small flowers along the bottom. */
	private static void easter(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		long now = Util.getMillis();
		int[][] eggs = {{-44, 0xFFF7B2D9, 0xFFFFFFFF}, {-30, 0xFFA8D8FF, 0xFFFFF1A8}, {-16, 0xFFB8F2C4, 0xFFF7B2D9}};
		for (int[] e : eggs) {
			int ex = px + pw + e[0], ey = py + ph - 22;
			Draw.round(g, ex - 5, ey - 7, 10, 14, 5, e[1]);
			Draw.rect(g, ex - 4, ey - 1, 8, 2, e[2]);
		}
		int[] petals = {0xFFF7B2D9, 0xFFFFF1A8, 0xFFA8D8FF, 0xFFD7C2FF};
		for (int i = 0; i < 6; i++) {
			int fx = px + 24 + i * 22, fy = py + ph - 8 + (int) Math.round(Math.sin(now / 500.0 + i) * 1);
			Draw.rect(g, fx, fy, 1, 6, 0xFF4CAF6A);
			int col = petals[i % petals.length];
			Draw.rect(g, fx - 2, fy - 1, 2, 2, col);
			Draw.rect(g, fx + 1, fy - 1, 2, 2, col);
			Draw.rect(g, fx - 1, fy - 3, 3, 2, col);
			Draw.rect(g, fx, fy - 1, 1, 1, EASTER_GREEN);
		}
	}

	/** Fireworks bursting over the top of the panel, and gold sparkles. */
	private static void newYear(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		long now = Util.getMillis();
		int[] colours = {NEW_YEAR_GOLD, 0xFFFF5C8A, 0xFF5BD3FF, 0xFFB69CFF, 0xFFFFFFFF};
		for (int b = 0; b < 4; b++) {
			long period = 2400 + b * 370;
			float t = (now + b * 900L) % period / (float) period;
			int cx = px + 40 + Math.round(fract(b * 0.431f + (now + b * 900L) / period * 0.27f) * (pw - 80));
			int cy = py + 22 + (b % 2) * 18;
			int col = colours[(int) ((now + b * 900L) / period + b) % colours.length];
			if (t < 0.25f) {
				// The rocket rising.
				int ry = cy + Math.round((1f - t / 0.25f) * 40);
				Draw.rect(g, cx, ry, 1, 3, Anim.withAlpha(col, 0.8f));
				continue;
			}
			float burst = (t - 0.25f) / 0.75f;
			float fade = 1f - burst;
			int r = Math.round(4 + burst * 18);
			for (int i = 0; i < 12; i++) {
				double a = i * Math.PI / 6;
				int sx = cx + (int) Math.round(Math.cos(a) * r), sy = cy + (int) Math.round(Math.sin(a) * r + burst * burst * 6);
				Draw.rect(g, sx, sy, 2, 2, Anim.withAlpha(col, fade));
			}
		}
		for (int i = 0; i < 20; i++) {
			boolean on = ((now / 250) + i * 7) % 5 == 0;
			if (!on) continue;
			int x = px + 6 + Math.round(fract(i * 0.618f) * (pw - 12)), y = py + 6 + Math.round(fract(i * 0.414f) * (ph - 12));
			Draw.rect(g, x, y, 1, 1, NEW_YEAR_GOLD);
			Draw.rect(g, x - 1, y, 3, 1, 0x88FFD45E);
			Draw.rect(g, x, y - 1, 1, 3, 0x88FFD45E);
		}
	}

	private static void pumpkin(GuiGraphicsExtractor g, int cx, int cy, int r) {
		Draw.rect(g, cx - 1, cy - r - 3, 2, 4, 0xFF3C7A2E);
		Draw.round(g, cx - r, cy - r + 1, r * 2, r * 2 - 2, r - 1, HALLOWEEN_ORANGE);
		Draw.rect(g, cx - 1, cy - r + 2, 1, r * 2 - 4, 0xFFD96E0E);
		Draw.rect(g, cx - r / 2 - 1, cy - 2, 2, 2, 0xFF2A1405);
		Draw.rect(g, cx + r / 2 - 1, cy - 2, 2, 2, 0xFF2A1405);
		Draw.rect(g, cx - r / 2, cy + 2, r, 1, 0xFF2A1405);
	}

	private static float fract(float v) {
		return v - (float) Math.floor(v);
	}
}
