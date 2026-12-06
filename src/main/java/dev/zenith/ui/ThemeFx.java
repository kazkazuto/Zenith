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

	private ThemeFx() {
	}

	/** Whether the theme has a backdrop that the cards and sidebar should let show through. */
	public static boolean hasBackdrop(MenuTheme t) {
		return Config.get().themeDecorations && t != MenuTheme.DEFAULT && t != MenuTheme.MIDNIGHT && t != MenuTheme.CUSTOM;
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
			long now = Util.getMillis();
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
			long now = Util.getMillis();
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
		for (int i = 5; i >= 1; i--) {
			float k = i / 5f;
			Draw.circle(g, cx, cy, Math.max(1, Math.round(radius * k)), a(color, strength * (1.05f - k) * 0.55f + strength * 0.04f));
		}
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

	private static void plain(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0x30101624, 0x40181C30);
		int accent = Theme.accent(px + pw / 2, py);
		for (int i = 0; i < 2; i++) {
			int cx = px + Math.round(pw * (0.3f + 0.4f * i + 0.08f * (float) Math.sin(now / 5200.0 + i * 3)));
			int cy = py + Math.round(ph * (0.3f + 0.35f * i + 0.07f * (float) Math.cos(now / 4300.0 + i)));
			glow(g, cx, cy, Math.round(pw * 0.28f), accent, 0.10f);
		}
	}

	private static void midnight(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0x40000000, 0x40050510);
		stars(g, px, py, pw, ph, now, 26, 0.6f, 1f);
		glow(g, px + Math.round(pw * 0.86f), py + 26, 34, 0xFFB4C8FF, 0.10f);
		Draw.circle(g, px + Math.round(pw * 0.86f), py + 26, 7, 0x40DCE6FF);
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

	private static void galaxy(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF00A0620, 0xF0190B3A);
		double t = now / 11000.0;
		glow(g, px + Math.round(pw * (0.22f + 0.06f * (float) Math.sin(t))), py + Math.round(ph * 0.3f), Math.round(pw * 0.34f), 0xFF6A3DD9, 0.22f);
		glow(g, px + Math.round(pw * (0.78f + 0.05f * (float) Math.cos(t * 1.3))), py + Math.round(ph * 0.62f), Math.round(pw * 0.30f), 0xFFD94FA0, 0.18f);
		glow(g, px + Math.round(pw * 0.5f), py + Math.round(ph * (0.92f + 0.03f * (float) Math.sin(t * 0.8))), Math.round(pw * 0.30f), 0xFF3D7BD9, 0.20f);
		// A faint spiral galaxy turning slowly in the upper right.
		int cx = px + Math.round(pw * 0.8f), cy = py + Math.round(ph * 0.24f);
		double spin = now / 14000.0;
		for (int arm = 0; arm < 2; arm++) {
			for (int i = 0; i < 46; i++) {
				double ang = spin + arm * Math.PI + i * 0.19;
				double r = 2 + i * 0.95;
				int x = cx + (int) Math.round(Math.cos(ang) * r), y = cy + (int) Math.round(Math.sin(ang) * r * 0.45);
				px(g, x, y, 1, a(i % 3 == 0 ? 0xFFFFD9F5 : 0xFFB9A4FF, 0.10f + 0.4f * (1f - i / 46f)));
			}
		}
		glow(g, cx, cy, 8, 0xFFFFE6FA, 0.5f);
		stars(g, px, py, pw, ph, now, 34, 0.3f, 1f);
		stars(g, px, py, pw, ph, now + 777, 16, 0.9f, 1f);
	}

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

	private static void ocean(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF0076084, 0xF0031D33);
		// Beams of light slanting down from the surface.
		for (int r = 0; r < 5; r++) {
			g.nextStratum();
			float sway = (float) Math.sin(now / 3200.0 + r * 1.4) * 16;
			int baseX = px + Math.round(rnd(r, 3) * pw) + Math.round(sway);
			for (int y = 0; y < ph; y += 4) {
				float depth = 1f - y / (float) ph;
				int x = baseX + Math.round(y * 0.35f);
				Draw.rect(g, x, py + y, 10 + r % 3 * 6, 4, a(0xFFBFF3FF, 0.05f * depth * (0.7f + 0.3f * (float) Math.sin(now / 1700.0 + r))));
			}
		}
		// Seaweed.
		for (int s = 0; s < 9; s++) {
			int bx = px + Math.round((s < 5 ? s * 0.035f + 0.02f : 0.72f + (s - 5) * 0.06f) * pw);
			int hh = 26 + (int) (rnd(s, 6) * 26);
			for (int y = 0; y < hh; y += 2) {
				int sway = (int) Math.round(Math.sin(now / 700.0 + y * 0.18 + s) * (1 + y * 0.06));
				Draw.rect(g, bx + sway, py + ph - 4 - y, 2, 2, a(s % 2 == 0 ? 0xFF1E9E6A : 0xFF15805A, 0.75f));
			}
		}
		// Fish.
		for (int f = 0; f < 4; f++) {
			float t = fract(now / (16000f + f * 3000f) + f * 0.27f);
			boolean left = f % 2 == 0;
			int x = px + Math.round((left ? t : 1f - t) * (pw + 40)) - 20;
			int y = py + Math.round((0.25f + 0.17f * f) * ph + (float) Math.sin(now / 900.0 + f) * 3);
			int dir = left ? 1 : -1;
			int col = f % 2 == 0 ? 0xFF2AC7C0 : 0xFFFFA36B;
			Draw.round(g, x - 5, y - 2, 10, 5, 2, a(col, 0.55f));
			Draw.rect(g, x - 5 * dir - (dir > 0 ? 3 : 0), y - 2, 3, 5, a(col, 0.45f));
			px(g, x + 3 * dir, y - 1, 1, 0xB0FFFFFF);
		}
		// Waves along the bottom.
		for (int layer = 0; layer < 3; layer++) {
			int[] cols = {0x40BFF3FF, 0x5030C0E0, 0x70106C94};
			g.nextStratum();
			for (int x = 0; x < pw; x += 2) {
				int y = py + ph - 14 + layer * 4 + (int) Math.round(Math.sin(x / (22.0 + layer * 6) + now / (900.0 - layer * 180) + layer) * (3 - layer * 0.5));
				Draw.rect(g, px + x, y, 2, py + ph - y, cols[layer]);
			}
		}
	}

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

	private static void aurora(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF0030C1C, 0xF00A2230);
		stars(g, px, py, pw, ph, now, 30, 0.2f, 0.8f);
		for (int curtain = 0; curtain < 3; curtain++) {
			// Each curtain on a fresh layer: overlapping the one before, its strips would each be sorted above it.
			g.nextStratum();
			for (int x = 0; x < pw; x += 3) {
				double wave = Math.sin(x * 0.03 + now / (2100.0 + curtain * 600) + curtain * 2) * 14 + Math.sin(x * 0.011 - now / 3300.0 + curtain) * 18;
				int top = py + Math.round(ph * (0.10f + 0.12f * curtain)) + (int) Math.round(wave);
				float hue = 0.36f + 0.22f * (float) (Math.sin(x * 0.012 + now / 5200.0 + curtain) * 0.5 + 0.5) + curtain * 0.06f;
				int col = Theme.hsv(hue, 0.72f, 1f);
				float strength = 0.30f + 0.16f * (float) Math.sin(x * 0.05 + now / 1500.0 + curtain);
				int h = Math.round(ph * 0.42f);
				g.fillGradient(px + x, top, px + x + 3, top + h / 3, faded(a(col, 0f)), faded(a(col, strength * 0.7f)));
				g.fillGradient(px + x, top + h / 3, px + x + 3, top + h, faded(a(col, strength * 0.7f)), faded(a(col, 0f)));
			}
		}
		ridge(g, px, py, pw, ph, 0.84f, 10f, 0.03, 0.08, 0.5, 0xE0071522);
		ridge(g, px, py, pw, ph, 0.93f, 5f, 0.05, 0.12, 2.5, 0xF0040E18);
	}

	private static void dust(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now, int color, int count) {
		for (int i = 0; i < count; i++) {
			float t = fract(now / (11000f + i % 5 * 1500f) + i * 0.17f);
			int x = px + Math.round(rnd(i, 1) * pw + (float) Math.sin(now / 1500.0 + i) * 6);
			int y = py + ph - Math.round(t * ph);
			px(g, x, y, 1, a(color, 0.55f * (1f - t) * (0.6f + 0.4f * (float) Math.sin(now / 350.0 + i))));
		}
	}

	// ------------------------------------------------------------------ sakura

	private static void sakura(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF02A1226, 0xF04C2043);
		// Soft lights out of focus.
		for (int i = 0; i < 6; i++) {
			int cx = px + Math.round(rnd(i, 1) * pw), cy = py + Math.round((0.2f + rnd(i, 2) * 0.7f) * ph + (float) Math.sin(now / 4000.0 + i) * 6);
			glow(g, cx, cy, 14 + i * 5, i % 2 == 0 ? 0xFFFF9EC5 : 0xFFFFD3E4, 0.10f);
		}
		// A branch reaching in from the top right, in blossom.
		int bx = px + pw, by = py + Math.round(ph * 0.16f);
		int[][] pts = new int[26][2];
		for (int i = 0; i < 26; i++) {
			float t = i / 25f;
			int x = bx - Math.round(t * pw * 0.42f), y = by - Math.round(t * ph * 0.20f) + Math.round((float) Math.sin(t * 5) * 5);
			pts[i][0] = x;
			pts[i][1] = y;
			Draw.rect(g, x, y, 3, 3 - (i > 18 ? 1 : 0), 0xFF3A1A22);
			Draw.rect(g, x, y, 3, 1, 0xFF5A2A33);
		}
		for (int i = 0; i < 26; i += 3) {
			int sway = (int) Math.round(Math.sin(now / 1800.0 + i) * 1);
			blossom(g, pts[i][0] + sway, pts[i][1] + 4 + (i % 2) * 3, 3 + (i % 3 == 0 ? 1 : 0), now, i);
			if (i % 2 == 0) blossom(g, pts[i][0] - 3 + sway, pts[i][1] - 4, 2, now, i + 40);
		}
	}

	private static void blossom(GuiGraphicsExtractor g, int cx, int cy, int r, long now, int seed) {
		int petal = seed % 2 == 0 ? 0xFFFFB7D3 : 0xFFFF8FB8;
		for (int i = 0; i < 5; i++) {
			double ang = i * Math.PI * 2 / 5 + seed;
			Draw.circle(g, cx + (int) Math.round(Math.cos(ang) * r * 0.9), cy + (int) Math.round(Math.sin(ang) * r * 0.9), Math.max(1, r / 2 + 1), a(petal, 0.95f));
		}
		px(g, cx, cy, 2, 0xFFFFE27A);
	}

	private static void petals(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int[] pinks = {0xFFFFB7D0, 0xFFFF8FB5, 0xFFFFE0EB};
		float gust = (float) Math.sin(now / 6000.0) * 0.5f + 0.5f;
		for (int i = 0; i < 34; i++) {
			float speed = 7000f + (i % 5) * 1500f;
			float t = fract(now / speed + i * 0.29f);
			float depth = 0.6f + 0.4f * rnd(i, 4);
			int x = px + Math.round(rnd(i, 1) * (pw + 40) - 20 + (float) Math.sin(now / 800.0 + i * 1.7) * 14 * depth + t * 40 * gust);
			int y = py + Math.round(t * (ph + 10)) - 5;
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

	private static void rainbow(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF0120F22, 0xF01C1530);
		g.nextStratum();
		for (int x = 0; x < pw; x += 4) {
			float hue = fract((x + now / 28f) / (pw * 0.9f));
			int col = Theme.hsv(hue, 0.65f, 1f);
			int top = py + Math.round((float) Math.sin(x * 0.02 + now / 2500.0) * 8 + 14);
			g.fillGradient(px + x, top, px + x + 4, top + Math.round(ph * 0.5f), faded(a(col, 0.20f)), faded(a(col, 0f)));
		}
		// A rainbow arching out of the bottom corner.
		int cx = px + Math.round(pw * 0.93f), cy = py + ph + 18, base = Math.round(ph * 0.52f);
		for (int band = 0; band < 6; band++) {
			int col = Theme.hsv(band / 7.5f, 0.85f, 1f);
			for (int deg = 180; deg < 270; deg += 2) {
				double rad = Math.toRadians(deg);
				float shimmer = 0.16f + 0.05f * (float) Math.sin(now / 700.0 + deg * 0.1 + band);
				Draw.rect(g, cx + (int) Math.round(Math.cos(rad) * (base + band * 4)), cy + (int) Math.round(Math.sin(rad) * (base + band * 4)), 3, 3, a(col, shimmer));
			}
		}
	}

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

	private static void christmas(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF0071A12, 0xF00E2A1E);
		stars(g, px, py, pw, Math.round(ph * 0.5f), now, 14, 0.1f, 1f);
		// Pine trees at the bottom corners, with lights.
		for (int tree = 0; tree < 4; tree++) {
			int tx = tree < 2 ? px + 12 + tree * 26 : px + pw - 14 - (tree - 2) * 26;
			int th = 46 - (tree % 2) * 12;
			for (int row = 0; row < 4; row++) {
				int ty = py + ph - th + row * (th / 5), half = 5 + row * 4;
				for (int k = 0; k < half; k++) Draw.rect(g, tx - k, ty + k / 2 + row, k * 2 + 1, 2, 0xFF0C3B25);
			}
			for (int l = 0; l < 7; l++) {
				boolean on = (now / 400 + l + tree) % 2 == 0;
				int lx = tx + (l % 2 == 0 ? -1 : 1) * (2 + l * 2 / 2), ly = py + ph - th + 8 + l * 5;
				px(g, lx, ly, 2, on ? 0xFFFFC94A : 0xFFE23D3D);
			}
		}
		// Snow on the ground.
		g.nextStratum();
		for (int x = 0; x < pw; x += 2) {
			int h = 4 + (int) Math.round(Math.sin(x * 0.06) * 1.5 + Math.sin(x * 0.17) * 1);
			Draw.rect(g, px + x, py + ph - h, 2, h, 0xC8F4FAFF);
		}
	}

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

	private static void halloween(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF0140A1E, 0xF02B0F1C);
		int mx = px + Math.round(pw * 0.8f), my = py + Math.round(ph * 0.2f);
		glow(g, mx, my, 60, 0xFFFFD9A0, 0.22f);
		Draw.circle(g, mx, my, 16, 0xFFF4E3B0);
		Draw.circle(g, mx - 5, my - 3, 3, 0xFFD8C591);
		Draw.circle(g, mx + 4, my + 4, 4, 0xFFD8C591);
		Draw.circle(g, mx + 6, my - 6, 2, 0xFFD8C591);
		// A bare tree and tombstones along the bottom.
		int tx = px + 30;
		Draw.rect(g, tx, py + ph - 52, 4, 52, 0xFF0A0510);
		for (int b = 0; b < 5; b++) {
			int dir = b % 2 == 0 ? 1 : -1;
			for (int k = 0; k < 14 - b; k++) px(g, tx + 2 + dir * k, py + ph - 48 + b * 6 - k / 2, 2, 0xFF0A0510);
		}
		for (int s = 0; s < 3; s++) {
			int sx = px + Math.round(pw * (0.35f + 0.13f * s)), sh = 14 + s % 2 * 5;
			Draw.round(g, sx, py + ph - sh, 12, sh, 5, 0xFF1A1224);
			Draw.rect(g, sx + 5, py + ph - sh + 4, 2, 6, 0xFF2C2238);
			Draw.rect(g, sx + 3, py + ph - sh + 6, 6, 2, 0xFF2C2238);
		}
		Draw.rect(g, px, py + ph - 4, pw, 4, 0xFF0A0510);
	}

	private static void fog(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		for (int i = 0; i < 5; i++) {
			float t = fract(now / (48000f + i * 8000f) + i * 0.2f);
			int x = px + Math.round(t * (pw + 180)) - 90, y = py + ph - 12 - i * 9;
			Draw.round(g, x, y, 120, 8, 4, a(0xFFB8A8D8, 0.07f));
			Draw.round(g, x + 20, y + 3, 90, 6, 3, a(0xFFB8A8D8, 0.06f));
		}
	}

	private static void valentines(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF02A0F20, 0xF04C1731);
		glow(g, px + Math.round(pw * 0.2f), py + Math.round(ph * 0.3f), Math.round(pw * 0.3f), 0xFFFF4D8D, 0.16f);
		glow(g, px + Math.round(pw * 0.8f), py + Math.round(ph * 0.7f), Math.round(pw * 0.3f), 0xFFE8336F, 0.16f);
		for (int i = 0; i < 16; i++) {
			float t = fract(now / (8000f + i % 4 * 900f) + i * 0.37f);
			int x = px + 14 + Math.round(rnd(i, 1) * (pw - 28) + (float) Math.sin(now / 900.0 + i) * 6);
			int y = py + ph - Math.round(t * (ph + 10));
			int s = i % 3 == 0 ? 2 : 1;
			heartPx(g, x, y, s, a(i % 2 == 0 ? 0xFFFF4D8D : 0xFFFF9EBB, 0.5f * (1f - t * t)));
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

	private static void summer(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		int horizon = Math.round(ph * 0.68f);
		vgrad(g, px, py, pw, horizon, 0xF0175D8E, 0xF05FB5D6);
		vgrad(g, px, py + horizon, pw, ph - horizon, 0xF01E88A8, 0xF0095C78);
		for (int c = 0; c < 3; c++) {
			float t = fract(now / (70000f + c * 11000f) + c * 0.37f);
			cloud(g, px + Math.round(t * (pw + 100)) - 50, py + 14 + c * 16, 7 + c, 0x50FFFFFF);
		}
		// Sea glitter and waves.
		g.nextStratum();
		for (int x = 0; x < pw; x += 2) {
			double w = Math.sin(x / 16.0 + now / 700.0) * 2;
			Draw.rect(g, px + x, py + horizon + (int) Math.round(w), 2, 1, 0x70FFFFFF);
			if ((x / 2 + now / 300) % 11 == 0) Draw.rect(g, px + x, py + horizon + 6 + (x % 5) * 3, 2, 1, 0x80FFFFFF);
			Draw.rect(g, px + x, py + ph - 8 + (int) Math.round(Math.sin(x / 12.0 + now / 600.0 + 1) * 2), 2, 8, 0x5540C4E0);
		}
		// A palm frond in the top left.
		for (int f = 0; f < 6; f++) {
			double ang = Math.toRadians(20 + f * 26);
			for (int k = 0; k < 22; k++) {
				int x = px + (int) Math.round(Math.cos(ang) * k * 1.6), y = py + (int) Math.round(Math.sin(ang) * k * 1.0 + k * k * 0.012) + (int) Math.round(Math.sin(now / 1500.0 + f) * k * 0.05);
				Draw.rect(g, x, y, 2, 2, 0xE0178A4E);
			}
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

	private static void easter(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF01C2338, 0xF03A4466);
		for (int c = 0; c < 3; c++) {
			float t = fract(now / (80000f + c * 9000f) + c * 0.3f);
			cloud(g, px + Math.round(t * (pw + 100)) - 50, py + 12 + c * 14, 6 + c, 0x38FFFFFF);
		}
		ridge(g, px, py, pw, ph, 0.88f, 8f, 0.022, 0.06, 0.8, 0xF02F7A4E);
		ridge(g, px, py, pw, ph, 0.95f, 5f, 0.04, 0.09, 2.2, 0xF0248A55);
		// Blades of grass swaying.
		g.nextStratum();
		for (int x = 3; x < pw; x += 5) {
			int sway = (int) Math.round(Math.sin(now / 500.0 + x * 0.3) * 1.5);
			Draw.rect(g, px + x + sway, py + ph - 12 - (x * 7 % 5), 1, 8, 0xFF3FB36A);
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

	private static void newYear(GuiGraphicsExtractor g, int px, int py, int pw, int ph, long now) {
		vgrad(g, px, py, pw, ph, 0xF005060F, 0xF01A1230);
		glow(g, px + pw / 2, py + ph + 10, Math.round(pw * 0.5f), 0xFFFFD45E, 0.20f);
		stars(g, px, py, pw, ph, now, 22, 0.3f, 1f);
		// A skyline along the bottom with lit windows.
		for (int b = 0; b < 14; b++) {
			int bw = 16 + (int) (rnd(b, 1) * 14), bh = 14 + (int) (rnd(b, 2) * 28), bx = px + b * (pw / 14);
			Draw.rect(g, bx, py + ph - bh, bw, bh, 0xF0100C1E);
			for (int wy = 4; wy < bh - 3; wy += 5)
				for (int wx = 3; wx < bw - 3; wx += 5)
					if ((rnd(b * 31 + wy * 7 + wx, 3) > 0.55f) && ((now / 900 + wy + wx + b) % 13 != 0)) px(g, bx + wx, py + ph - bh + wy, 2, 0xB0FFD45E);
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
}
