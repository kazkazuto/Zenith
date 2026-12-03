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

	/** The theme in use: the one picked, or the season's when Seasonal is on (Christmas in December, Halloween in October). */
	public static MenuTheme current() {
		Config c = Config.get();
		if (c.seasonalTheme) {
			int month = java.time.LocalDate.now().getMonthValue();
			if (month == 12) return MenuTheme.CHRISTMAS;
			if (month == 10) return MenuTheme.HALLOWEEN;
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
		Config c = Config.get();
		switch (current()) {
			case HALLOWEEN -> set(0x99000000, 0xF2150D1B, 0xFF0E0812, 0xFF21142A, 0xFF2B1A37, 0xFF32203E, 0xFF3D284B, 0xFF2C1C37,
					0xFFF7EEE6, 0xFFC2ABB9, 0xFF7B6678, 0xFF3B2A45, 0xF50B0610);
			case CHRISTMAS -> set(0x99000000, 0xF20D1F17, 0xFF08150E, 0xFF12291D, 0xFF193526, 0xFF1F3B2C, 0xFF284A38, 0xFF22402E,
					0xFFF6F2E6, 0xFFB7C5B4, 0xFF6C8470, 0xFF34493B, 0xF5071009);
			case MIDNIGHT -> set(0xB3000000, 0xF7040405, 0xFF000000, 0xFF0D0D0F, 0xFF151518, 0xFF1A1A1D, 0xFF232327, 0xFF1A1A1D,
					0xFFF2F2F2, 0xFF8E8E94, 0xFF505056, 0xFF2A2A2E, 0xF8000000);
			case CUSTOM -> {
				int base = hsv(c.customHue / 360f, c.customSat / 100f, Math.max(0.15f, c.customBright / 100f));
				set(0x99000000, mix(base, 0.16f, 0xF2), mix(base, 0.10f, 0xFF), mix(base, 0.24f, 0xFF), mix(base, 0.30f, 0xFF),
						mix(base, 0.34f, 0xFF), mix(base, 0.42f, 0xFF), mix(base, 0.28f, 0xFF),
						0xFFECEEF4, 0xFF9DA3B4, 0xFF636A7E, mix(base, 0.40f, 0xFF), mix(base, 0.08f, 0xF5));
			}
			default -> set(0x99000000, 0xF20F1118, 0xFF0B0D13, 0xFF161922, 0xFF1C202C, 0xFF222736, 0xFF2A3042, 0xFF242937,
					0xFFECEEF4, 0xFF959CAF, 0xFF5D6478, 0xFF353B4B, 0xF5090A0F);
		}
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
		Config c = Config.get();
		if (c.accentMode != Config.AccentMode.RAINBOW) {
			MenuTheme t = current();
			return t == MenuTheme.CHRISTMAS ? CHRISTMAS_RED : t == MenuTheme.HALLOWEEN ? HALLOWEEN_ORANGE : c.accentColor | 0xFF000000;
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
		if (spooky()) {
			halloween(g, px, py, pw, ph);
			return;
		}
		if (!festive()) return;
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
