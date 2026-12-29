package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.Config.MenuTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/**
 * Animated scenery for the menu themes. {@link #backdrop} paints the scene behind the content (sky, water, nebula...)
 * and {@link #foreground} the moving bits in front (sparks, petals, snow, fire). Both are clipped to the inside of the
 * menu, a few pixels in from its rounded edge, so nothing ever drifts outside it.
 */
public final class ThemeFx {
	private static final int INSET = 3;
	/** Set by the menu each frame: the Akali clip is showing, so Firestarter skips its own backdrop. */
	public static boolean videoActive;

	/** For the tests: when not negative, every theme is drawn as it looks at this moment. */
	public static long fixedTime = -1;

	private ThemeFx() {
	}

	private static long clock() {
		return fixedTime >= 0 ? fixedTime : Util.getMillis();
	}

	/** Whether the theme has a backdrop that the cards and sidebar should let show through. */
	public static boolean hasBackdrop(MenuTheme t) {
		return Config.get().themeDecorations && t != MenuTheme.DEFAULT && t != MenuTheme.MIDNIGHT && t != MenuTheme.CUSTOM && !Theme.isGlass(t);
	}

	public static void backdrop(GuiGraphicsExtractor g, int px, int py, int pw, int ph) {
		backdrop(g, px, py, pw, ph, Theme.current());
	}

	/**
	 * Every screen's effects are drawn at most menu-sized and stretched to fit. Their pieces grow with the panel (a
	 * strip every few pixels across), so on a big panel, drawn pixel for pixel, they would cost many times the menu's.
	 */
	private static final int MAX_W = 640, MAX_H = 460;

	private interface Fx {
		void draw(int px, int py, int pw, int ph);
	}

	private static void capped(GuiGraphicsExtractor g, int px, int py, int pw, int ph, Fx fx) {
		float k = Math.max(1f, Math.max(pw / (float) MAX_W, ph / (float) MAX_H));
		if (k <= 1f) {
			fx.draw(px, py, pw, ph);
			return;
		}
		int w = Math.round(pw / k), h = Math.round(ph / k);
		g.pose().pushMatrix();
		g.pose().translate(px, py);
		g.pose().scale(pw / (float) w, ph / (float) h);
		try {
			fx.draw(0, 0, w, h);
		} finally {
			g.pose().popMatrix();
		}
	}

	public static void backdrop(GuiGraphicsExtractor g, int px, int py, int pw, int ph, MenuTheme t) {
		if (!Config.get().themeDecorations) return;
		capped(g, px, py, pw, ph, (x, y, w, h) -> backdropAt(g, x, y, w, h, t));
	}

	private static void backdropAt(GuiGraphicsExtractor g, int px, int py, int pw, int ph, MenuTheme t) {
		g.enableScissor(px + INSET, py + INSET, px + pw - INSET, py + ph - INSET);
		try {
			long now = clock();
			switch (t) {
				case GALAXY -> galaxy(g, px, py, pw, ph, now);
				case OCEAN -> ocean(g, px, py, pw, ph, now);
				case SUNSET -> sunset(g, px, py, pw, ph, now);
				case AURORA -> aurora(g, px, py, pw, ph, now);
				case SAKURA -> sakura(g, px, py, pw, ph, now);
				case EMBER -> ember(g, px, py, pw, ph, now);
				case RAINBOW -> rainbow(g, px, py, pw, ph, now);
				case FIRESTARTER -> firestarterBase(g, px, py, pw, ph, now);
				case CHRISTMAS -> christmas(g, px, py, pw, ph, now);
				case HALLOWEEN -> halloween(g, px, py, pw, ph, now);
				case VALENTINES -> valentines(g, px, py, pw, ph, now);
				case SUMMER -> summer(g, px, py, pw, ph, now);
				case EASTER -> easter(g, px, py, pw, ph, now);
				case NEW_YEAR -> newYear(g, px, py, pw, ph, now);
				case MIDNIGHT -> midnight(g, px, py, pw, ph, now);
				case CUSTOM -> custom(g, px, py, pw, ph, now);
				case ELYSIA -> elysiaBase(g, px, py, pw, ph, now);
				default -> plain(g, px, py, pw, ph, now);
			}
		} finally {
			g.disableScissor();
		}
	}

	/** The moving bits in front of the content. {@code wrap} makes Firestarter's fire climb the sides and top too. */
	public static void foreground(GuiGraphicsExtractor g, int px, int py, int pw, int ph, boolean video) {
		foreground(g, px, py, pw, ph, Theme.current());
	}

	public static void foreground(GuiGraphicsExtractor g, int px, int py, int pw, int ph, MenuTheme t) {
		if (!Config.get().themeDecorations) return;
		capped(g, px, py, pw, ph, (x, y, w, h) -> foregroundAt(g, x, y, w, h, t));
	}

	private static void foregroundAt(GuiGraphicsExtractor g, int px, int py, int pw, int ph, MenuTheme t) {
		g.enableScissor(px + INSET, py + INSET, px + pw - INSET, py + ph - INSET);
		try {
			long now = clock();
			switch (t) {
				case GALAXY -> shootingStars(g, px, py, pw, ph, now);
				case OCEAN -> bubbles(g, px, py, pw, ph, now);
				case SUNSET -> birds(g, px, py, pw, ph, now);
				case AURORA -> dust(g, px, py, pw, ph, now, 0xFFB8FFE0, 14);
				case SAKURA -> petals(g, px, py, pw, ph, now);
				case EMBER -> {
					sparks(g, px, py, pw, ph, now, 34, 0xFFFF6A1A, 0xFFFFD76A);
				}
				case RAINBOW -> glitter(g, px, py, pw, ph, now);
				case FIRESTARTER -> {
					fire(g, px, py, pw, ph, now, Config.get().fireWrap);
					sparks(g, px, py, pw, ph, now, 36, 0xFFFF5C8A, 0xFFFFC27A);
				}
				case CHRISTMAS -> snowfall(g, px, py, pw, ph, now);
				case NEW_YEAR -> confetti(g, px, py, pw, ph, now);
				case VALENTINES -> sparkle(g, px, py, pw, ph, now, 0xFFFFC2D6);
				case EASTER -> butterflies(g, px, py, pw, ph, now);
				case SUMMER -> gulls(g, px, py, pw, ph, now);
				case HALLOWEEN -> fog(g, px, py, pw, ph, now);
				case ELYSIA -> elysia(g, px, py, pw, ph, now);
				default -> {
				}
			}
		} finally {
			g.disableScissor();
		}
	}

	// ------------------------------------------------------------------ helpers

	private static float fract(float v) {
		return v - (float) Math.floor(v);
	}

	private static float rnd(int i, float salt) {
		return fract((float) Math.sin(i * 12.9898 + salt * 78.233) * 43758.5453f);
	}

	private static int a(int color, float alpha) {
		return Anim.withAlpha(color, Math.max(0f, Math.min(1f, alpha)));
	}

	private static int faded(int argb) {
		return Draw.alpha >= 1f ? argb : Anim.withAlpha(argb, (argb >>> 24) / 255f * Draw.alpha);
	}

	/** A top-to-bottom gradient over the whole panel area (or a band of it). */
	private static void vgrad(GuiGraphicsExtractor g, int x, int y, int w, int h, int top, int bottom) {
		if (w <= 0 || h <= 0) return;
		g.fillGradient(x, y, x + w, y + h, faded(top), faded(bottom));
	}

	/** A soft glowing disc: a few circles, each fainter and wider than the last. */
	private static void glow(GuiGraphicsExtractor g, int cx, int cy, int radius, int color, float strength) {
		// The big soft circles are gone from every theme.
	}

	private static void px(GuiGraphicsExtractor g, int x, int y, int s, int color) {
		Draw.rect(g, x, y, s, s, color);
	}

	private static void stars(GuiGraphicsExtractor g, int x0, int y0, int w, int h, long now, int count, float speed, float maxY) {
		for (int i = 0; i < count; i++) {
			float fx = fract(rnd(i, 1) + now * speed / 100000f);
			int x = x0 + Math.round(fx * w), y = y0 + Math.round(rnd(i, 2) * h * maxY);
			float tw = 0.3f + 0.7f * (float) (Math.sin(now / (500.0 + rnd(i, 3) * 700) + i * 2.1) * 0.5 + 0.5);
			int size = rnd(i, 4) > 0.86f ? 2 : 1;
			px(g, x, y, size, a(0xFFFFFFFF, tw));
			if (size == 2) {
				Draw.rect(g, x - 1, y, 4, 1, a(0xFFCFE0FF, tw * 0.4f));
				Draw.rect(g, x, y - 1, 1, 4, a(0xFFCFE0FF, tw * 0.4f));
			}
		}
	}

	/** A dark silhouette: ridges of hills or mountains along the bottom. */
	private static void ridge(GuiGraphicsExtractor g, int x0, int y0, int w, int h, float base, float amp, double f1, double f2, double phase, int color) {
		g.nextStratum();
		for (int x = 0; x < w; x += 2) {
			double n = Math.sin(x * f1 + phase) * 0.6 + Math.sin(x * f2 + phase * 1.7) * 0.4;
			int top = y0 + Math.round(h * base - (float) (n * amp));
			Draw.rect(g, x0 + x, top, 2, y0 + h - top, color);
		}
	}

	private static void cloud(GuiGraphicsExtractor g, int cx, int cy, int s, int color) {
		Draw.round(g, cx - s * 2, cy, s * 4, s, s / 2 + 1, color);
		Draw.circle(g, cx - s / 2, cy, s * 2 / 3 + 1, color);
		Draw.circle(g, cx + s / 2, cy - s / 3, s * 3 / 4 + 1, color);
	}

	// ------------------------------------------------------------------ default, midnight, custom

	/** Default: just the menu's own colour. */
	private static void plain(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
	}

	private static void custom(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int accent = Theme.accent(px + pw / 2, py);
		vgrad(g, px, py, pw, ph, 0x18FFFFFF & 0x00FFFFFF | 0x10000000, 0x40000000);
		for (int i = 0; i < 6; i++) {
			float t = fract(now / (26000f + i * 3500f) + i * 0.21f);
			int cx = px + Math.round(rnd(i, 5) * pw + (float) Math.sin(now / 3000.0 + i) * 14);
			int cy = py + ph - Math.round(t * (ph + 40)) + 20;
			glow(g, cx, cy, 14 + i * 4, accent, 0.12f);
		}
	}

	// ------------------------------------------------------------------ galaxy

	private static void shootingStars(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int k = 0; k < 2; k++) {
			long period = 6500 + k * 3100;
			long local = (now + k * 2300L) % period;
			if (local > 900) continue;
			long id = (now + k * 2300L) / period;
			float t = local / 900f;
			int sx = px + Math.round(rnd((int) id + k * 7, 9) * pw * 0.7f) + 40, sy = py + Math.round(rnd((int) id + k * 7, 8) * ph * 0.4f);
			for (int i = 0; i < 14; i++) {
				float tt = t - i * 0.02f;
				if (tt < 0) continue;
				int x = sx - Math.round(tt * 90), y = sy + Math.round(tt * 45);
				px(g, x, y, i == 0 ? 2 : 1, a(0xFFFFFFFF, (1f - i / 14f) * (1f - t * 0.6f)));
			}
		}
	}

	// ------------------------------------------------------------------ ocean

	private static void bubbles(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int i = 0; i < 20; i++) {
			float t = fract(now / (6500f + i % 4 * 800f) + i * 0.31f);
			int x = px + 8 + Math.round(rnd(i, 1) * (pw - 16) + (float) Math.sin(now / 900.0 + i) * 4);
			int y = py + ph - Math.round(t * (ph + 8));
			int r = 2 + i % 3;
			float al = 0.65f * (1f - t * t);
			Draw.roundOutline(g, x, y, r * 2, r * 2, r, a(0xFFB8F0FF, al));
			px(g, x + 1, y + 1, 1, a(0xFFFFFFFF, al));
		}
	}

	// ------------------------------------------------------------------ sunset

	private static void sunset(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int horizon = Math.round(ph * 0.72f);
		vgrad(g, px, py, pw, horizon, 0xF01B0F3A, 0xF0A33478);
		vgrad(g, px, py + horizon, pw, ph - horizon, 0xF0A33478, 0xF0FF7E4A);
		stars(g, px, py, pw, Math.round(ph * 0.4f), now, 18, 0.2f, 1f);
		// The sun, sliced into the retro stripes as it sets into the horizon.
		int cx = px + Math.round(pw * 0.5f), r = Math.round(ph * 0.24f), cy = py + horizon - Math.round(r * 0.25f + 2 * (float) Math.sin(now / 3000.0));
		glow(g, cx, cy, r * 2, 0xFFFF9A5C, 0.30f);
		g.nextStratum();
		for (int y = -r; y < r; y++) {
			int sy = cy + y;
			if (sy > py + horizon) break;
			double half = Math.sqrt(r * r - (double) y * y);
			boolean cut = y > r * 0.05 && ((y + (int) (now / 220)) / 3) % 2 == 0 && y > 0 && ((y * 7) / r % 2 == 0 || y > r / 3);
			if (cut) continue;
			float k = (y + r) / (2f * r);
			Draw.rect(g, cx - (int) half, sy, (int) half * 2, 1, Anim.lerpColor(0xFFFFE37A, 0xFFFF4F8B, k));
		}
		for (int c = 0; c < 4; c++) {
			float t = fract(now / (60000f + c * 9000f) + c * 0.31f);
			int x = px + Math.round(t * (pw + 120)) - 60, y = py + 12 + c * Math.round(ph * 0.1f);
			Draw.round(g, x, y, 54 - c * 6, 4, 2, a(0xFFFFB0C8, 0.28f));
			Draw.round(g, x + 12, y + 4, 40 - c * 4, 3, 1, a(0xFFFFB0C8, 0.20f));
		}
		ridge(g, px, py, pw, ph, 0.86f, 7f, 0.035, 0.09, 1.0, 0xE0320F46);
		ridge(g, px, py, pw, ph, 0.94f, 4f, 0.06, 0.13, 3.0, 0xF01E0A2E);
	}

	private static void birds(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int b = 0; b < 3; b++) {
			float t = fract(now / (22000f + b * 5000f) + b * 0.33f);
			int x = px + Math.round(t * (pw + 40)) - 20, y = py + Math.round(ph * (0.18f + 0.07f * b)) + (int) Math.round(Math.sin(now / 600.0 + b) * 3);
			boolean up = (now / 260 + b) % 2 == 0;
			int c = 0xC0200A30;
			for (int i = 0; i < 4; i++) {
				px(g, x - i, y + (up ? -i / 2 : i / 2), 1, c);
				px(g, x + i, y + (up ? -i / 2 : i / 2), 1, c);
			}
		}
	}

	// ------------------------------------------------------------------ aurora

	private static void dust(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now, int color, int count) {
		for (int i = 0; i < count; i++) {
			float t = fract(now / (11000f + i % 5 * 1500f) + i * 0.17f);
			int x = px + Math.round(rnd(i, 1) * pw + (float) Math.sin(now / 1500.0 + i) * 6);
			int y = py + ph - Math.round(t * ph);
			px(g, x, y, 1, a(color, 0.55f * (1f - t) * (0.6f + 0.4f * (float) Math.sin(now / 350.0 + i))));
		}
	}

	// ------------------------------------------------------------------ sakura

	private static void petals(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int[] pinks = {0xFFFFB7D0, 0xFFFF8FB5, 0xFFFFE0EB};
		float gust = (float) Math.sin(now / 6000.0) * 0.5f + 0.5f;
		for (int i = 0; i < 34; i++) {
			float speed = 7000f + (i % 5) * 1500f;
			float t = fract(now / speed + i * 0.29f);
			float depth = 0.6f + 0.4f * rnd(i, 4);
			int x = px + Math.round(pw * 0.3f + rnd(i, 1) * pw * 0.75f + (float) Math.sin(now / 800.0 + i * 1.7) * 14 * depth - t * pw * (0.25f + 0.15f * gust));
			int y = py + Math.round(t * (ph + 10) + rnd(i, 3) * ph * 0.08f) - 5;
			int phase = (int) ((now / (160 + i % 4 * 40) + i) % 4);
			int w = phase == 0 ? 5 : phase == 2 ? 3 : 4, h = phase == 0 ? 3 : phase == 2 ? 5 : 4;
			Draw.round(g, x, y, Math.round(w * depth), Math.round(h * depth), 1, a(pinks[i % 3], 0.85f));
		}
	}

	// ------------------------------------------------------------------ ember

	private static void ember(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF0120403, 0xF02B0A04);
		int glowH = Math.round(ph * 0.45f);
		g.fillGradient(px, py + ph - glowH, px + pw, py + ph, faded(a(0xFFFF5A1A, 0f)), faded(a(0xFFFF5A1A, 0.34f + 0.06f * (float) Math.sin(now / 400.0))));
		// Smoke curling up.
		for (int i = 0; i < 7; i++) {
			float t = fract(now / (16000f + i * 1300f) + i * 0.19f);
			int cx = px + Math.round(rnd(i, 2) * pw + (float) Math.sin(now / 2000.0 + i * 2) * 16), cy = py + ph - Math.round(t * ph * 1.1f);
			glow(g, cx, cy, 16 + Math.round(t * 22), 0xFF5A5058, 0.10f * (1f - t));
		}
		// Embers glowing on the ground.
		for (int i = 0; i < 16; i++) {
			int x = px + 4 + Math.round(rnd(i, 3) * (pw - 8)), y = py + ph - 3 - (int) (rnd(i, 5) * 8);
			float tw = 0.4f + 0.6f * (float) (Math.sin(now / (300.0 + rnd(i, 6) * 400) + i) * 0.5 + 0.5);
			Draw.round(g, x, y, 4, 2, 1, a(0xFFFF7A2A, tw));
			px(g, x + 1, y, 1, a(0xFFFFD27A, tw));
		}
	}

	private static void sparks(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now, int count, int c1, int c2) {
		for (int i = 0; i < count; i++) {
			float t = fract(now / (4200f + i % 5 * 650f) + i * 0.37f);
			int x = px + 4 + Math.round(rnd(i, 1) * (pw - 8) + (float) Math.sin(now / 520.0 + i) * 6);
			int y = py + ph - Math.round(t * ph);
			int s = i % 4 == 0 ? 2 : 1;
			int col = i % 2 == 0 ? c1 : c2;
			float al = 0.9f * (1f - t) * (0.55f + 0.45f * (float) Math.sin(now / 90.0 + i * 3));
			px(g, x, y, s, a(col, al));
			// A short trail below each one.
			px(g, x, y + 2, 1, a(col, al * 0.5f));
			px(g, x, y + 4, 1, a(col, al * 0.25f));
		}
	}

	// ------------------------------------------------------------------ rainbow

	private static void glitter(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int i = 0; i < 26; i++) {
			if ((now / 220 + i * 5) % 7 > 1) continue;
			int x = px + 6 + Math.round(rnd(i, 1) * (pw - 12)), y = py + 6 + Math.round(rnd(i, 2) * (ph - 12));
			int col = Theme.hsv(fract(i * 0.13f + now / 3000f), 0.4f, 1f);
			px(g, x, y, 1, col);
			Draw.rect(g, x - 1, y, 3, 1, a(col, 0.5f));
			Draw.rect(g, x, y - 1, 1, 3, a(col, 0.5f));
		}
	}

	// ------------------------------------------------------------------ firestarter

	private static void firestarterBase(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		if (videoActive) return;
		vgrad(g, px, py, pw, ph, 0xF00E0308, 0xF02A0714);
		glow(g, px + pw / 2, py + ph, Math.round(pw * 0.55f), 0xFFD02A6A, 0.22f);
	}

	/**
	 * Fire along the bottom, and (when {@code wrap} is on) climbing up both sides and licking down from the top. Each
	 * tongue is built from layers: deep red, magenta, hot pink, orange and a pale core, like the fire in the clip.
	 */
	private static void fire(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now, boolean wrap) {
		int[] layer = {0x70701030, 0x88C0204F, 0x99FF4F86, 0xA8FF8A3A, 0xB8FFD27A, 0xC8FFF1D0};
		g.nextStratum();
		for (int s = 0; s < pw; s += 2) {
			float len = tongue(s, now, 1f);
			flameBar(g, px + s, py + ph, 2, len, layer, 0);
		}
		if (!wrap) return;
		for (int s = 0; s < ph; s += 2) {
			float lenL = tongue(s + 900, now, 0.55f), lenR = tongue(s + 1700, now + 400, 0.55f);
			flameBar(g, px, py + s, 2, lenL * 0.8f, layer, 1);
			flameBar(g, px + pw, py + s, 2, lenR * 0.8f, layer, 2);
		}
		g.nextStratum();
		for (int s = 0; s < pw; s += 2) {
			float len = tongue(s + 3000, now + 200, 0.4f);
			flameBar(g, px + s, py, 2, len * 0.75f, layer, 3);
		}
	}

	/** How long the flame at one spot along an edge is right now, 0..~14 units. */
	private static float tongue(int s, long now, float amp) {
		double n = Math.sin(s * 0.21 + now / 170.0) * 0.45 + Math.sin(s * 0.09 - now / 260.0) * 0.35 + Math.sin(s * 0.53 + now / 95.0) * 0.20;
		double rise = Math.max(0, Math.sin(s * 0.045 + now / 1400.0) * 0.5 + 0.5);
		return (float) ((n + 1) * 0.5 * (6 + rise * 8)) * amp + 1.5f;
	}

	/** One bar of fire from an edge, drawn in colour layers from the outside in. dir: 0 up from the bottom, 1 right from the left, 2 left from the right, 3 down from the top. */
	private static void flameBar(GuiGraphicsExtractor g, int x, int y, int thick, float len, int[] layers, int dir) {
		int total = Math.max(2, Math.round(len * 1.5f));
		for (int i = 0; i < layers.length; i++) {
			int l = Math.round(total * (1f - i / (float) layers.length * 0.82f));
			if (l < 1) continue;
			switch (dir) {
				case 0 -> Draw.rect(g, x, y - l, thick, l, layers[i]);
				case 1 -> Draw.rect(g, x, y, l, thick, layers[i]);
				case 2 -> Draw.rect(g, x - l, y, l, thick, layers[i]);
				default -> Draw.rect(g, x, y, thick, l, layers[i]);
			}
		}
	}

	// ------------------------------------------------------------------ seasonal backdrops

	private static void snowfall(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int i = 0; i < 56; i++) {
			float depth = 0.4f + rnd(i, 7) * 0.6f;
			float t = fract(now / (9000f / depth + 1f) + i * 0.173f);
			int x = px + Math.round(rnd(i, 1) * pw + (float) Math.sin(now / 1100.0 + i) * 6 * depth);
			int y = py + Math.round(t * (ph + 6)) - 3;
			int r = depth > 0.85f ? 2 : 1;
			Draw.round(g, x, y, r * 2, r * 2, r, a(0xFFFFFFFF, 0.35f + 0.4f * depth));
		}
	}

	private static void fog(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int i = 0; i < 5; i++) {
			float t = fract(now / (48000f + i * 8000f) + i * 0.2f);
			int x = px + Math.round(t * (pw + 180)) - 90, y = py + ph - 12 - i * 9;
			Draw.round(g, x, y, 120, 8, 4, a(0xFFB8A8D8, 0.07f));
			Draw.round(g, x + 20, y + 3, 90, 6, 3, a(0xFFB8A8D8, 0.06f));
		}
	}

	private static void heartPx(GuiGraphicsExtractor g, int cx, int cy, int s, int color) {
		String[] rows = {".XX.XX.", "XXXXXXX", "XXXXXXX", ".XXXXX.", "..XXX..", "...X..."};
		for (int r = 0; r < rows.length; r++)
			for (int c = 0; c < 7; c++) if (rows[r].charAt(c) == 'X') Draw.rect(g, cx - 7 * s / 2 + c * s, cy - 3 * s + r * s, s, s, color);
	}

	private static void sparkle(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now, int color) {
		for (int i = 0; i < 20; i++) {
			if ((now / 260 + i * 5) % 6 > 1) continue;
			int x = px + 6 + Math.round(rnd(i, 1) * (pw - 12)), y = py + 6 + Math.round(rnd(i, 2) * (ph - 12));
			px(g, x, y, 1, color);
			Draw.rect(g, x - 1, y, 3, 1, a(color, 0.5f));
			Draw.rect(g, x, y - 1, 1, 3, a(color, 0.5f));
		}
	}

	private static void gulls(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int b = 0; b < 3; b++) {
			float t = fract(now / (26000f + b * 4000f) + b * 0.4f);
			int x = px + Math.round((1f - t) * (pw + 40)) - 20, y = py + 24 + b * 14 + (int) Math.round(Math.sin(now / 700.0 + b) * 3);
			boolean up = (now / 280 + b) % 2 == 0;
			for (int i = 0; i < 4; i++) {
				px(g, x - i, y + (up ? -i / 2 : i / 2), 1, 0xE0FFFFFF);
				px(g, x + i, y + (up ? -i / 2 : i / 2), 1, 0xE0FFFFFF);
			}
		}
	}

	private static void butterflies(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int[] cols = {0xFFFFB3DA, 0xFFFFE27A, 0xFFA8D8FF};
		for (int b = 0; b < 3; b++) {
			double t = now / (2600.0 + b * 700);
			int x = px + Math.round(pw * (0.2f + 0.3f * b) + (float) Math.sin(t) * 40), y = py + Math.round(ph * (0.45f + 0.1f * b) + (float) Math.sin(t * 1.7) * 18);
			int wing = (int) ((now / 110 + b) % 4);
			int w = wing == 0 ? 1 : wing == 2 ? 4 : 3;
			Draw.round(g, x - w - 1, y - 2, w + 1, 4, 1, a(cols[b], 0.9f));
			Draw.round(g, x + 1, y - 2, w + 1, 4, 1, a(cols[b], 0.9f));
			Draw.rect(g, x, y - 1, 1, 3, 0xFF3A2A40);
		}
	}

	private static void confetti(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int[] cols = {0xFFFFD45E, 0xFFFF5C8A, 0xFF5BD3FF, 0xFFB69CFF, 0xFFFFFFFF};
		for (int i = 0; i < 40; i++) {
			float t = fract(now / (7000f + i % 5 * 1000f) + i * 0.137f);
			int x = px + Math.round(rnd(i, 1) * pw + (float) Math.sin(now / 600.0 + i) * 8);
			int y = py + Math.round(t * (ph + 8)) - 4;
			boolean flat = (now / 140 + i) % 3 == 0;
			Draw.rect(g, x, y, flat ? 4 : 2, flat ? 1 : 3, a(cols[i % cols.length], 0.85f));
		}
	}

	// ------------------------------------------------------------------ twinkling stars

	/** Stars fixed in place, each twinkling at its own pace and brightness; the brightest flare with a small cross. */
	private static void twinkles(GuiGraphicsExtractor g, int x0, int y0, int w, int h, long now, int count, float salt) {
		for (int i = 0; i < count; i++) {
			int x = x0 + Math.round(rnd(i, salt) * w), y = y0 + Math.round(rnd(i, salt + 1) * h);
			double period = 1400 + rnd(i, salt + 2) * 4600;
			float peak = 0.25f + 0.75f * rnd(i, salt + 3);
			float wave = (float) (Math.sin(now / period * Math.PI * 2 + i * 1.7) * 0.5 + 0.5);
			float al = peak * (0.12f + 0.88f * wave * wave);
			float hue = rnd(i, salt + 5);
			int col = hue > 0.82f ? 0xFFCFE0FF : hue < 0.08f ? 0xFFFFE2BE : 0xFFFFFFFF;
			boolean big = rnd(i, salt + 4) > 0.9f;
			px(g, x, y, big ? 2 : 1, a(col, al));
			if (big && wave > 0.65f) {
				float k = (wave - 0.65f) / 0.35f * al * 0.6f;
				Draw.rect(g, x - 2, y, 2, 1, a(col, k));
				Draw.rect(g, x + 2, y, 2, 1, a(col, k));
				Draw.rect(g, x, y - 2, 1, 2, a(col, k));
				Draw.rect(g, x, y + 2, 1, 2, a(col, k));
			}
		}
	}

	// ------------------------------------------------------------------ midnight

	private static void midnight(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0x40000000, 0x40050510);
		twinkles(g, px, py, pw, ph, now, 95, 11);
	}

	// ------------------------------------------------------------------ galaxy

	private static void galaxy(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "galaxy", px, py, pw, ph);
		ThemeArt.enter(g, px, py, pw, ph);
		try {
			// The Milky Way, seen at a slant, turning slowly.
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(300, 178);
			pose.scale(1.5f, 0.8f);
			pose.rotate((float) (now / 120000.0 * Math.PI * 2));
			ThemeArt.picture(g, "galaxy_spiral", 360, 360, -180, -180, 360, 360, 0.72f);
			pose.popMatrix();
			g.nextStratum();
			twinkles(g, 0, 0, ThemeArt.W, ThemeArt.H, now, 120, 3);
			comet(g, now, 0);
			comet(g, now + 9000, 1);
		} finally {
			ThemeArt.exit(g);
		}
	}

	/** A comet gliding slowly across, its tail streaming behind it. */
	private static void comet(GuiGraphicsExtractor g, long now, int k) {
		long period = 19000 + k * 5000L, travel = 8000;
		long local = now % period;
		if (local > travel) return;
		int id = (int) (now / period) * 3 + k;
		float t = local / (float) travel;
		boolean fromRight = rnd(id, 20) > 0.4f;
		float sx = fromRight ? 640 - rnd(id, 21) * 140 : -40 + rnd(id, 21) * 140, sy = -24 + rnd(id, 22) * 110;
		float dx = (fromRight ? -1 : 1) * (360 + rnd(id, 23) * 200), dy = 120 + rnd(id, 24) * 120;
		float x = sx + dx * t, y = sy + dy * t;
		float ang = (float) Math.atan2(-dy, -dx);
		float al = Math.min(1f, Math.min(t * 6, (1 - t) * 6));
		ThemeArt.spriteTurned(g, "galaxy_comet", 48, 7, 0, 0, 48, 7, x + (float) Math.cos(ang) * 24, y + (float) Math.sin(ang) * 24, 1f, ang, al);
	}

	// ------------------------------------------------------------------ ocean

	/** Pieces of the sea-life sheet: four fish, a shark and a whale. Left-facing at u=0, right-facing at u=105. */
	private static final int[][] SEA_LIFE = {{0, 0, 10, 6}, {0, 7, 10, 7}, {0, 15, 11, 6}, {0, 22, 9, 7}, {0, 30, 58, 22}, {0, 53, 104, 40}};

	private static void ocean(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "ocean", px, py, pw, ph);
		ThemeArt.enter(g, px, py, pw, ph);
		try {
			swimmer(g, now, 5, 70000, 3.2f, 60, 0.45f, 1f, 0);
			swimmer(g, now, 4, 26000, 2.4f, 150, 0.9f, 1f, 1);
			for (int i = 0; i < 12; i++)
				swimmer(g, now, i % 4, 15000 + (i % 5) * 2700, 1f, 95 + Math.round(rnd(i, 31) * 200), 0.95f, i % 3 == 0 ? 1.5f : 1f, i + 2);
		} finally {
			ThemeArt.exit(g);
		}
	}

	/** One creature crossing the scene; {@code gap} > 1 leaves it out of sight for part of each trip. */
	private static void swimmer(GuiGraphicsExtractor g, long now, int kind, int period, float gap, int y, float alpha, float scale, int seed) {
		int[] r = SEA_LIFE[kind];
		boolean right = rnd(seed, 34) > 0.5f;
		float w = r[2] * scale, span = ThemeArt.W + w + 20;
		float d = fract(now / (float) period + rnd(seed, 33)) * span * gap;
		if (d > span) return;
		float x = right ? -w - 10 + d : ThemeArt.W + 10 - d;
		float yy = y + (float) Math.sin(now / 1300.0 + seed) * 3;
		ThemeArt.sprite(g, "ocean_life", 210, 94, right ? 105 : 0, r[1], r[2], r[3], x, yy, scale, alpha);
	}

	// ------------------------------------------------------------------ aurora

	private static void aurora(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "aurora", px, py, pw, ph);
		ThemeArt.enter(g, px, py, pw, ph);
		try {
			twinkles(g, 0, 0, ThemeArt.W, 200, now, 50, 7);
			g.nextStratum();
			// Two curtains drifting at different speeds, slowly brightening and fading.
			float off2 = (now / 120f) % ThemeArt.W, off1 = (now / 70f) % ThemeArt.W;
			float a2 = 0.45f + 0.15f * (float) Math.sin(now / 4100.0), a1 = 0.8f + 0.2f * (float) Math.sin(now / 2900.0 + 1);
			ThemeArt.picture(g, "aurora_band2", 600, 170, -off2, 44, 600, 170, a2);
			ThemeArt.picture(g, "aurora_band2", 600, 170, ThemeArt.W - off2, 44, 600, 170, a2);
			g.nextStratum();
			ThemeArt.picture(g, "aurora_band", 600, 210, off1 - ThemeArt.W, 14, 600, 210, a1);
			ThemeArt.picture(g, "aurora_band", 600, 210, off1, 14, 600, 210, a1);
			g.nextStratum();
			ThemeArt.picture(g, "aurora_land", 600, 390, 0, 0, 600, 390, 1f);
		} finally {
			ThemeArt.exit(g);
		}
	}

	// ------------------------------------------------------------------ sakura

	private static void sakura(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "sakura", px, py, pw, ph);
	}

	// ------------------------------------------------------------------ rainbow

	private static void rainbow(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "rainbow", px, py, pw, ph);
		ThemeArt.enter(g, px, py, pw, ph);
		try {
			twinkles(g, 0, 0, ThemeArt.W, 230, now, 40, 29);
			// Seven ribbons of colour flowing across, each at its own speed, rising and falling and breathing gently.
			for (int k = 0; k < 7; k++) {
				g.nextStratum();
				float speed = 40f + k * 9f;
				float off = ((now / speed) * (k % 2 == 0 ? 1 : -1)) % ThemeArt.W;
				if (off < 0) off += ThemeArt.W;
				float y = 55 + k * 17 + (float) Math.sin(now / (2600.0 + k * 310) + k) * 6;
				float al = 0.75f + 0.25f * (float) Math.sin(now / (1900.0 + k * 230) + k * 1.7);
				ThemeArt.sprite(g, "rainbow_ribbons", 600, 630, 0, k * 90, 600, 90, off - ThemeArt.W, y, 1f, al);
				ThemeArt.sprite(g, "rainbow_ribbons", 600, 630, 0, k * 90, 600, 90, off, y, 1f, al);
			}
			// The grid's cross lines gliding towards you.
			g.nextStratum();
			int hz = 280;
			float phase = (now % 2400) / 2400f;
			for (int i = 0; i < 12; i++) {
				float t = (i + phase) / 12f;
				int y = hz + Math.round(t * t * (ThemeArt.H - hz));
				Draw.rect(g, 0, y, ThemeArt.W, 1, a(0xFFC85ADC, 0.15f + 0.3f * t));
			}
		} finally {
			ThemeArt.exit(g);
		}
	}

	// ------------------------------------------------------------------ christmas

	/** Where the lights on the big tree are, in picture pixels, with their colour. */
	private static final int[] TREE_LIGHTS = {360, 275, 0, 394, 204, 1, 357, 268, 2, 400, 240, 3, 474, 223, 0, 440, 222, 1, 404, 219, 2, 389, 172, 3, 422, 233, 0, 409, 273, 1,
			410, 122, 2, 366, 292, 3, 460, 249, 0, 429, 124, 1, 403, 167, 2, 407, 160, 3, 383, 244, 0, 396, 117, 1, 407, 226, 2, 446, 194, 3, 457, 184, 0, 462, 181, 1, 360, 243, 2,
			409, 130, 3, 443, 196, 0, 386, 187, 1, 395, 152, 2, 435, 126, 3, 435, 276, 0, 411, 145, 1, 476, 276, 2, 402, 125, 3, 449, 162, 0, 474, 234, 1, 403, 126, 2, 451, 227, 3,
			348, 266, 0, 454, 281, 1, 429, 174, 2, 407, 229, 3, 409, 232, 0, 458, 207, 1, 422, 119, 2, 419, 134, 3, 371, 243, 0, 442, 143, 1};
	private static final int[] LIGHT_COLOURS = {0xFFFF5050, 0xFFFFD45E, 0xFF5BD3FF, 0xFF8CFF8A};

	private static void christmas(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "christmas", px, py, pw, ph);
		ThemeArt.enter(g, px, py, pw, ph);
		try {
			twinkles(g, 0, 0, ThemeArt.W, 220, now, 40, 13);
			g.nextStratum();
			for (int i = 0; i < TREE_LIGHTS.length / 3; i++) {
				int x = TREE_LIGHTS[i * 3], y = TREE_LIGHTS[i * 3 + 1], c = LIGHT_COLOURS[TREE_LIGHTS[i * 3 + 2]];
				// The colours take turns, chasing round the tree, each bulb with a little flicker of its own.
				float on = (float) (Math.sin(now / 700.0 - TREE_LIGHTS[i * 3 + 2] * Math.PI / 2) * 0.5 + 0.5);
				float al = 0.35f + 0.65f * on * (0.85f + 0.15f * (float) Math.sin(now / 90.0 + i));
				Draw.rect(g, x - 1, y - 1, 3, 3, a(c, al * 0.35f));
				Draw.rect(g, x, y, 2, 2, a(c, al));
			}
			// The star on top glints.
			float s = (float) (Math.sin(now / 900.0) * 0.5 + 0.5);
			int len = 4 + Math.round(s * 6);
			Draw.rect(g, 420 - len, 77, len * 2 + 1, 1, a(0xFFFFF4C0, 0.3f + 0.5f * s));
			Draw.rect(g, 420, 77 - len, 1, len * 2 + 1, a(0xFFFFF4C0, 0.3f + 0.5f * s));
		} finally {
			ThemeArt.exit(g);
		}
	}

	// ------------------------------------------------------------------ halloween

	private static final int[] LANTERNS = {40, 374, 12, 80, 378, 9, 390, 376, 11, 530, 375, 13, 562, 380, 8};

	private static void halloween(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "halloween", px, py, pw, ph);
		ThemeArt.enter(g, px, py, pw, ph);
		try {
			// Candlelight flickering in the jack-o'-lanterns.
			for (int i = 0; i < LANTERNS.length / 3; i++) {
				int x = LANTERNS[i * 3], y = LANTERNS[i * 3 + 1], r = LANTERNS[i * 3 + 2];
				float f = (float) (Math.sin(now / 70.0 + i * 3) * 0.3 + Math.sin(now / 190.0 + i) * 0.4 + 0.5);
				Draw.rect(g, x - r, y - r / 2, r * 2, r, a(0xFFFF9A2A, 0.06f + 0.10f * f));
				Draw.rect(g, x - r / 2, y - r / 3, r, r * 2 / 3, a(0xFFFFC85A, 0.10f + 0.16f * f));
			}
			// Bats flitting across, some passing in front of the moon.
			for (int b = 0; b < 6; b++) {
				float period = 11000 + b * 2300;
				float t = fract(now / period + rnd(b, 41));
				boolean right = b % 2 == 0;
				float span = ThemeArt.W + 60;
				float d = t * span * 1.6f;
				if (d > span) continue;
				float x = right ? -30 + d : ThemeArt.W + 30 - d;
				float y = 40 + rnd(b, 42) * 170 + (float) Math.sin(now / 300.0 + b * 2) * 6 + (float) Math.sin(d / 40.0 + b) * 14;
				int frame = (int) ((now / 110 + b) % 2);
				float scale = b % 3 == 0 ? 2f : 1.5f;
				// The sheet's bats face right; mirror the ones flying left.
				var pose = g.pose();
				pose.pushMatrix();
				pose.translate(x, y);
				if (!right) pose.scale(-1f, 1f);
				ThemeArt.sprite(g, "halloween_bat", 23, 7, frame * 12, 0, 11, 7, -5.5f * scale, -3.5f * scale, scale, 0.95f);
				pose.popMatrix();
			}
		} finally {
			ThemeArt.exit(g);
		}
	}

	// ------------------------------------------------------------------ valentine's

	private static void valentines(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "valentine", px, py, pw, ph);
		ThemeArt.enter(g, px, py, pw, ph);
		try {
			// Heart balloons drifting up, swaying on their strings.
			for (int i = 0; i < 5; i++) {
				float t = fract(now / (24000f + i * 3700f) + rnd(i, 51));
				float x = 40 + rnd(i, 52) * 520 + (float) Math.sin(now / 2200.0 + i) * 10;
				float y = ThemeArt.H + 10 - t * (ThemeArt.H + 70);
				float tilt = (float) Math.sin(now / 1700.0 + i * 1.3) * 0.12f;
				float sc = i % 2 == 0 ? 1f : 0.75f;
				ThemeArt.spriteTurned(g, "valentine_balloon", 24, 46, 0, 0, 24, 46, x, y, sc, tilt, 0.9f);
			}
			// Little hearts rising.
			for (int i = 0; i < 14; i++) {
				float t = fract(now / (8000f + i % 4 * 900f) + i * 0.37f);
				int x = 14 + Math.round(rnd(i, 1) * 572 + (float) Math.sin(now / 900.0 + i) * 6);
				int y = ThemeArt.H - Math.round(t * (ThemeArt.H + 10));
				heartPx(g, x, y, i % 3 == 0 ? 2 : 1, a(i % 2 == 0 ? 0xFFFF4D8D : 0xFFFF9EBB, 0.5f * (1f - t * t)));
			}
		} finally {
			ThemeArt.exit(g);
		}
	}

	// ------------------------------------------------------------------ summer

	private static void summer(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "summer", px, py, pw, ph);
		ThemeArt.enter(g, px, py, pw, ph);
		try {
			// A floatie bobbing on the swell, drifting a little.
			float fx = 440 + (float) Math.sin(now / 7000.0) * 30, fy = 300 + (float) Math.sin(now / 900.0) * 3;
			ThemeArt.spriteTurned(g, "summer_floatie", 34, 16, 0, 0, 34, 16, fx, fy, 1.4f, (float) Math.sin(now / 1100.0) * 0.08f, 1f);
			Draw.rect(g, Math.round(fx) - 26, Math.round(fy) + 10, 52, 1, a(0xFFFFFFFF, 0.25f));
			// A beach ball bouncing along the sand, back and forth.
			double t = now / 1000.0;
			float bx = 150 + (float) Math.sin(t * 0.35) * 60;
			float by = 356 - (float) Math.abs(Math.sin(t * 2.2)) * 34;
			Draw.rect(g, Math.round(bx) - 7, 364, 14, 2, a(0xFF000000, 0.18f));
			ThemeArt.spriteTurned(g, "summer_ball", 16, 16, 0, 0, 16, 16, bx, by, 1f, (float) (Math.cos(t * 0.35) * t * 0.6), 1f);
		} finally {
			ThemeArt.exit(g);
		}
	}

	// ------------------------------------------------------------------ easter

	private static void easter(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		ThemeArt.scene(g, "easter", px, py, pw, ph);
		ThemeArt.enter(g, px, py, pw, ph);
		try {
			// Now and then the golden egg rolls across the grass.
			long period = 24000, roll = 9000, local = now % period;
			if (local < roll) {
				float t = local / (float) roll;
				boolean right = (now / period) % 2 == 0;
				float x = right ? -20 + t * 640 : 620 - t * 640;
				float ang = (right ? 1 : -1) * (x + 20) / 12f;
				float y = 368 - 2 * (float) Math.abs(Math.sin(ang));
				ThemeArt.spriteTurned(g, "easter_golden", 22, 28, 0, 0, 22, 28, x, y, 1f, ang, 1f);
				for (int i = 0; i < 4; i++) {
					float s = fract(now / 400f + i * 0.25f);
					Draw.rect(g, Math.round(x + (rnd(i, 61) - 0.5f) * 24), Math.round(y - 10 - s * 18), 1, 1, a(0xFFFFF0A0, 1f - s));
				}
			}
		} finally {
			ThemeArt.exit(g);
		}
	}

	// ------------------------------------------------------------------ new year

	private static void newYear(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF005060F, 0xF01A1230);
		twinkles(g, px, py, pw, Math.round(ph * 0.8f), now, 40, 17);
		g.nextStratum();
		fireworks(g, px, py, pw, ph, now);
		g.nextStratum();
		// A skyline along the bottom with lit windows.
		for (int b = 0; b < 14; b++) {
			int bw = 16 + (int) (rnd(b, 1) * 14), bh = 14 + (int) (rnd(b, 2) * 28), bx = px + b * (pw / 14);
			Draw.rect(g, bx, py + ph - bh, bw, bh, 0xF0100C1E);
			for (int wy = 4; wy < bh - 3; wy += 5)
				for (int wx = 3; wx < bw - 3; wx += 5)
					if ((rnd(b * 31 + wy * 7 + wx, 3) > 0.55f) && ((now / 900 + wy + wx + b) % 13 != 0)) px(g, bx + wx, py + ph - bh + wy, 2, 0xB0FFD45E);
		}
	}

	private static final int[] FIREWORK_COLOURS = {0xFFFFD45E, 0xFFFF5C8A, 0xFF5BD3FF, 0xFFB69CFF, 0xFF7CFFB0, 0xFFFFFFFF};
	/** One show: loose fireworks, then the rockets whose sparks spell out the greeting, a hold, and the sparks falling away. */
	private static final long SHOW = 22000, FORM = 9000, FORMED = 11500, HOLD = 16500, GONE = 19000;

	private static void fireworks(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		long show = now % SHOW;
		// Loose fireworks, except while the greeting is being drawn and shown.
		for (int k = 0; k < 4; k++) {
			long period = 1900 + k * 270L, shift = k * 577L;
			long local = (now + shift) % period, start = (now + shift - local) % SHOW;
			if (start > FORM - 1800 && start < HOLD) continue;
			int id = (int) ((now + shift) / period) * 5 + k;
			int cx = px + Math.round((0.12f + rnd(id, 71) * 0.76f) * pw), cy = py + Math.round((0.12f + rnd(id, 72) * 0.38f) * ph);
			int col = FIREWORK_COLOURS[(int) (rnd(id, 73) * FIREWORK_COLOURS.length) % FIREWORK_COLOURS.length];
			if (local < 550) {
				float t = local / 550f;
				int y = py + ph - Math.round((py + ph - cy) * (1 - (1 - t) * (1 - t)));
				px(g, cx, y, 1, a(0xFFFFE6B0, 0.9f));
				px(g, cx, y + 2, 1, a(0xFFFFB060, 0.4f));
				continue;
			}
			float e = Math.min(1f, (local - 550) / 1300f);
			for (int j = 0; j < 28; j++) {
				double ang = j * Math.PI * 2 / 28 + id;
				float v = 34 + rnd(j + id, 74) * 16;
				float d = v * (1 - (1 - e) * (1 - e));
				int x = cx + (int) Math.round(Math.cos(ang) * d), y = cy + (int) Math.round(Math.sin(ang) * d + e * e * 18);
				px(g, x, y, 1, a(j % 3 == 0 ? 0xFFFFFFFF : col, (1 - e) * (0.6f + 0.4f * (float) Math.sin(now / 50.0 + j))));
			}
		}
		if (show < FORM - 900 || show > GONE) return;
		// The greeting: sparks from four bursts fly to the pixels of the letters, hang there twinkling, then fall.
		float[] spots = greeting(pw, ph);
		int n = spots.length / 3;
		float cell = greetingCell;
		for (int i = 0; i < n; i++) {
			float tx = px + spots[i * 3], ty = py + spots[i * 3 + 1];
			int line = (int) spots[i * 3 + 2];
			int burst = i % 4;
			float bx = px + pw * (0.2f + burst * 0.2f), by = py + ph * (0.3f + (burst % 2) * 0.06f);
			int col = line == 0 ? (i % 5 == 0 ? 0xFFFFFFFF : 0xFFFFD45E) : (i % 4 == 0 ? 0xFFFFFFFF : 0xFFFF7AA8);
			float x, y, al;
			int size = Math.max(1, Math.round(cell) - 1);
			if (show < FORM) {
				// The rockets going up.
				if (i >= 4) continue;
				float t = (show - (FORM - 900)) / 900f;
				x = bx;
				y = py + ph - (py + ph - by) * (1 - (1 - t) * (1 - t));
				px(g, Math.round(x), Math.round(y), 2, a(0xFFFFE6B0, 0.9f));
				continue;
			}
			if (show < FORMED) {
				float f = (show - FORM) / (float) (FORMED - FORM);
				float k = 1 - (1 - f) * (1 - f) * (1 - f);
				// Out from the burst in a curve, settling on its spot.
				double ang = rnd(i, 75) * Math.PI * 2;
				float swirl = (float) Math.sin(f * Math.PI) * 30 * rnd(i, 76);
				x = bx + (tx - bx) * k + (float) Math.cos(ang) * swirl;
				y = by + (ty - by) * k + (float) Math.sin(ang) * swirl;
				al = 0.5f + 0.5f * k;
			} else if (show < HOLD) {
				x = tx;
				y = ty;
				al = 0.75f + 0.25f * (float) Math.sin(now / (160.0 + rnd(i, 77) * 220) + i);
			} else {
				float f = (show - HOLD) / (float) (GONE - HOLD);
				x = tx + (rnd(i, 78) - 0.5f) * 10 * f;
				y = ty + f * f * 80 * (0.6f + rnd(i, 79) * 0.8f);
				al = 1 - f;
			}
			Draw.rect(g, Math.round(x), Math.round(y), size, size, a(col, al));
		}
	}

	private static float[] greetingSpots;
	private static int greetingW, greetingH;
	private static float greetingCell;

	/** The spots of "HAPPY NEW YEAR" and the coming year in a small block font, centred near the top of the panel. */
	private static float[] greeting(int pw, int ph) {
		if (greetingSpots != null && greetingW == pw && greetingH == ph) return greetingSpots;
		var date = java.time.LocalDate.now();
		String year = String.valueOf(date.getMonthValue() == 1 ? date.getYear() : date.getYear() + 1);
		String[] lines = {"HAPPY NEW YEAR", year};
		java.util.List<Float> out = new java.util.ArrayList<>();
		float cell = Math.max(2, Math.min(4, (int) (pw * 0.62f / 83)));
		float top = ph * 0.24f;
		for (int l = 0; l < 2; l++) {
			float c = l == 0 ? cell : cell + 1;
			String text = lines[l];
			float width = (text.length() * 6 - 1) * c;
			float x0 = (pw - width) / 2, y0 = top + l * (cell * 5 + 8);
			for (int ch = 0; ch < text.length(); ch++) {
				String[] glyph = GLYPHS.get(text.charAt(ch));
				if (glyph == null) continue;
				for (int r = 0; r < 5; r++)
					for (int col = 0; col < 5; col++)
						if (glyph[r].charAt(col) == 'X') {
							out.add(x0 + (ch * 6 + col) * c);
							out.add(y0 + r * c);
							out.add((float) l);
						}
			}
		}
		float[] spots = new float[out.size()];
		for (int i = 0; i < spots.length; i++) spots[i] = out.get(i);
		greetingSpots = spots;
		greetingW = pw;
		greetingH = ph;
		greetingCell = cell;
		return spots;
	}

	private static final java.util.Map<Character, String[]> GLYPHS = java.util.Map.ofEntries(
			java.util.Map.entry('H', new String[]{"X...X", "X...X", "XXXXX", "X...X", "X...X"}),
			java.util.Map.entry('A', new String[]{".XXX.", "X...X", "XXXXX", "X...X", "X...X"}),
			java.util.Map.entry('P', new String[]{"XXXX.", "X...X", "XXXX.", "X....", "X...."}),
			java.util.Map.entry('Y', new String[]{"X...X", ".X.X.", "..X..", "..X..", "..X.."}),
			java.util.Map.entry('N', new String[]{"X...X", "XX..X", "X.X.X", "X..XX", "X...X"}),
			java.util.Map.entry('E', new String[]{"XXXXX", "X....", "XXXX.", "X....", "XXXXX"}),
			java.util.Map.entry('W', new String[]{"X...X", "X...X", "X.X.X", "XX.XX", "X...X"}),
			java.util.Map.entry('R', new String[]{"XXXX.", "X...X", "XXXX.", "X.X..", "X..XX"}),
			java.util.Map.entry('0', new String[]{".XXX.", "X..XX", "X.X.X", "XX..X", ".XXX."}),
			java.util.Map.entry('1', new String[]{"..X..", ".XX..", "..X..", "..X..", ".XXX."}),
			java.util.Map.entry('2', new String[]{".XXX.", "X...X", "..XX.", ".X...", "XXXXX"}),
			java.util.Map.entry('3', new String[]{"XXXX.", "....X", "..XX.", "....X", "XXXX."}),
			java.util.Map.entry('4', new String[]{"X..X.", "X..X.", "XXXXX", "...X.", "...X."}),
			java.util.Map.entry('5', new String[]{"XXXXX", "X....", "XXXX.", "....X", "XXXX."}),
			java.util.Map.entry('6', new String[]{".XXX.", "X....", "XXXX.", "X...X", ".XXX."}),
			java.util.Map.entry('7', new String[]{"XXXXX", "....X", "...X.", "..X..", "..X.."}),
			java.util.Map.entry('8', new String[]{".XXX.", "X...X", ".XXX.", "X...X", ".XXX."}),
			java.util.Map.entry('9', new String[]{".XXX.", "X...X", ".XXXX", "....X", ".XXX."}));

	// ------------------------------------------------------------------ elysia

	/** Without her clip: a dusky rose-to-lavender sky with soft light falling from the top and stars. */
	private static void elysiaBase(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		if (videoActive) return;
		vgrad(g, px, py, pw, ph, 0xF02A1430, 0xF04A1E44);
		g.nextStratum();
		for (int r = 0; r < 6; r++) {
			float sway = (float) Math.sin(now / 4200.0 + r * 1.3) * 12;
			int x = px + Math.round(pw * (0.1f + r * 0.16f) + sway);
			g.fillGradient(x, py, x + 14 + r % 3 * 8, py + Math.round(ph * 0.7f), faded(a(0xFFFFD6F0, 0.07f)), faded(a(0xFFFFD6F0, 0f)));
		}
		twinkles(g, px, py, pw, ph, now, 50, 23);
	}

	private static final String[] NOTE = {"..XX", "..XX", "..X.", "..X.", ".XX.", "XXX.", ".X.."};
	private static final String[] NOTES2 = {".XXXX", ".X..X", ".X..X", ".X..X", "XX.XX", "XX.XX"};

	private static void elysia(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		Config c = Config.get();
		// Each group on a layer of its own: pieces overlapping within one layer are slow to sort.
		if (c.elysiaRibbons) ribbons(g, px, py, pw, ph, now);
		g.nextStratum();
		if (c.elysiaPetals) rosePetals(g, px, py, pw, ph, now);
		g.nextStratum();
		if (c.elysiaHearts) crystalHearts(g, px, py, pw, ph, now);
		g.nextStratum();
		if (c.elysiaSparkles) sparklesAndNotes(g, px, py, pw, ph, now);
		g.nextStratum();
		if (c.elysiaFrame) goldenFrame(g, px, py, pw, ph, now);
	}

	/** Two ribbons, pink and lavender, rippling along the bottom edge and crossing each other. */
	private static void ribbons(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int[][] cols = {{0xFFFF8FC8, 0xFFFFD0EA}, {0xFFC9A0FF, 0xFFEBD9FF}};
		for (int r = 0; r < 2; r++) {
			g.nextStratum();
			for (int x = 0; x < pw; x += 3) {
				double ph1 = x * 0.028 + now / (900.0 + r * 300) + r * 2.4;
				int y = py + ph - 8 - r * 2 + (int) Math.round(Math.sin(ph1) * 3);
				// The ribbon is wide where it faces you and thin where it turns: its width follows the twist.
				float face = (float) Math.cos(ph1 * 0.5 + now / 1600.0);
				int w = 1 + Math.round(Math.abs(face) * 3);
				Draw.rect(g, px + x, y - w / 2, 3, w, a(cols[r][face > 0.8f ? 1 : face > 0 ? 0 : 1], 0.45f));
			}
		}
	}

	private static void rosePetals(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int[] cols = {0xFFFF7EB4, 0xFFFFA8CF, 0xFFE8508E, 0xFFFFD3E6};
		for (int i = 0; i < 20; i++) {
			float t = fract(now / (9000f + i % 5 * 1700f) + i * 0.31f);
			float depth = 0.6f + 0.4f * rnd(i, 81);
			int x = px + Math.round(rnd(i, 82) * (pw + 60) - 30 + (float) Math.sin(now / 900.0 + i * 1.9) * 16 * depth + t * 30);
			int y = py + Math.round(t * (ph + 12)) - 6;
			int turn = (int) ((now / (180 + i % 4 * 50) + i) % 4);
			int w = turn == 0 ? 5 : turn == 2 ? 2 : 4, h = turn == 0 ? 3 : turn == 2 ? 4 : 3;
			int col = cols[i % cols.length];
			Draw.round(g, x, y, Math.max(1, Math.round(w * depth)), Math.max(1, Math.round(h * depth)), 1, a(col, 0.8f));
			if (turn == 0) px(g, x + 1, y, 1, a(0xFFFFFFFF, 0.5f));
		}
	}

	/** Small faceted hearts rising slowly, catching the light as they turn. */
	private static void crystalHearts(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int i = 0; i < 7; i++) {
			float t = fract(now / (14000f + i * 1900f) + rnd(i, 85));
			int x = px + 20 + Math.round(rnd(i, 86) * (pw - 40) + (float) Math.sin(now / 1400.0 + i) * 8);
			int y = py + ph - Math.round(t * (ph + 20));
			float al = 0.75f * Math.min(1f, Math.min(t * 5, (1 - t) * 4));
			int s = i % 3 == 0 ? 2 : 1;
			int col = i % 2 == 0 ? 0xFFFF9ED2 : 0xFFD8B0FF;
			heartPx(g, x, y, s, a(col, al * 0.85f));
			// A facet glint that blinks as it turns.
			float glint = (float) Math.max(0, Math.sin(now / 500.0 + i * 2));
			px(g, x - 2 * s, y - 2 * s, s, a(0xFFFFFFFF, al * (0.4f + 0.6f * glint)));
			if (glint > 0.85f) {
				Draw.rect(g, x - 2 * s - 2, y - 2 * s, 5 + s, 1, a(0xFFFFFFFF, al * 0.6f));
				Draw.rect(g, x - 2 * s, y - 2 * s - 2, 1, 5 + s, a(0xFFFFFFFF, al * 0.6f));
			}
		}
	}

	private static void sparklesAndNotes(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int i = 0; i < 18; i++) {
			float tw = (float) Math.max(0, Math.sin(now / (380.0 + rnd(i, 91) * 500) + i * 1.3));
			if (tw < 0.2f) continue;
			int x = px + 8 + Math.round(rnd(i, 92) * (pw - 16)), y = py + 8 + Math.round(rnd(i, 93) * (ph - 16));
			int col = i % 3 == 0 ? 0xFFFFE6A0 : 0xFFFFD6F0;
			int len = 1 + Math.round(tw * 3);
			px(g, x, y, 1, a(0xFFFFFFFF, tw));
			Draw.rect(g, x - len, y, len, 1, a(col, tw * 0.6f));
			Draw.rect(g, x + 1, y, len, 1, a(col, tw * 0.6f));
			Draw.rect(g, x, y - len, 1, len, a(col, tw * 0.6f));
			Draw.rect(g, x, y + 1, 1, len, a(col, tw * 0.6f));
		}
		for (int i = 0; i < 6; i++) {
			float t = fract(now / (11000f + i * 1500f) + rnd(i, 95));
			int x = px + 14 + Math.round(rnd(i, 96) * (pw - 28) + (float) Math.sin(now / 700.0 + i * 2) * 10);
			int y = py + ph - 20 - Math.round(t * (ph * 0.8f));
			float al = 0.7f * Math.min(1f, Math.min(t * 5, (1 - t) * 3));
			String[] glyph = i % 2 == 0 ? NOTE : NOTES2;
			int col = i % 3 == 0 ? 0xFFFFE6A0 : i % 3 == 1 ? 0xFFFFA8D8 : 0xFFD8B8FF;
			for (int r = 0; r < glyph.length; r++)
				for (int k = 0; k < glyph[r].length(); k++) if (glyph[r].charAt(k) == 'X') Draw.rect(g, x + k, y + r, 1, 1, a(col, al));
		}
	}

	/** Golden flourishes in the four corners, each curling round a heart gem that glints now and then. */
	private static void goldenFrame(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int gold = 0xFFF2C96A, light = 0xFFFFF0B8, deep = 0xFFB8862E;
		for (int corner = 0; corner < 4; corner++) {
			boolean right = corner % 2 == 1, bottom = corner >= 2;
			int ox = right ? px + pw - 6 : px + 5, oy = bottom ? py + ph - 6 : py + 5;
			int sx = right ? -1 : 1, sy = bottom ? -1 : 1;
			// Two arms along the edges, tapering, with a little curl at each end.
			int nearX = sx > 0 ? ox : ox - 11, farX = sx > 0 ? ox + 12 : ox - 33, nearY = sy > 0 ? oy : oy - 11, farY = sy > 0 ? oy + 12 : oy - 33;
			Draw.rect(g, nearX, sy > 0 ? oy : oy - 1, 12, 2, a(gold, 0.9f));
			Draw.rect(g, farX, oy, 22, 1, a(gold, 0.65f));
			Draw.rect(g, sx > 0 ? ox : ox - 1, nearY, 2, 12, a(gold, 0.9f));
			Draw.rect(g, ox, farY, 1, 22, a(gold, 0.65f));
			for (int k = 9; k < 34; k += 9) {
				px(g, ox + sx * k, oy, 1, a(light, 0.9f));
				px(g, ox, oy + sy * k, 1, a(light, 0.9f));
			}
			int[][] curl = {{34, 1}, {35, 2}, {35, 3}, {34, 4}, {33, 4}, {32, 3}};
			for (int[] p : curl) {
				px(g, ox + sx * p[0], oy + sy * p[1], 1, a(gold, 0.7f));
				px(g, ox + sx * p[1], oy + sy * p[0], 1, a(gold, 0.7f));
			}
			// An inner sweep between the arms.
			for (int k = 0; k < 12; k++) {
				double ang = k / 11.0 * Math.PI / 2;
				int cx = ox + sx * (int) Math.round(6 + Math.cos(ang) * 10), cy = oy + sy * (int) Math.round(6 + Math.sin(ang) * 10);
				px(g, cx, cy, 1, a(deep, 0.8f));
			}
			// The heart gem.
			int hx = ox + sx * 7, hy = oy + sy * 7 + 1;
			heartPx(g, hx, hy, 1, 0xFFE8508E);
			px(g, hx - 2, hy - 2, 1, 0xFFFFC2DE);
			float glint = (float) Math.max(0, Math.sin(now / 900.0 + corner * 1.6) - 0.6) / 0.4f;
			if (glint > 0) {
				Draw.rect(g, hx - 4, hy - 2, 7, 1, a(0xFFFFFFFF, glint * 0.7f));
				Draw.rect(g, hx - 1, hy - 5, 1, 7, a(0xFFFFFFFF, glint * 0.7f));
			}
		}
	}
}
