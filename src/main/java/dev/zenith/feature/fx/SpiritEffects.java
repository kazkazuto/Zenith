package dev.zenith.feature.fx;

import dev.zenith.feature.fx.GlowAtlas.Shape;

import java.util.function.UnaryOperator;

import static dev.zenith.feature.fx.Effects.*;

/** Back pieces from Japanese brush painting and the five elements. {@code mid} is the middle of the back. */
final class SpiritEffects {
	private SpiritEffects() {
	}

	/** Upright, facing backward, at this place, turned {@code turn} and no more than flat. */
	private static UnaryOperator<double[]> upright(double x, double y, double z, double turn) {
		double c = Math.cos(turn), s = Math.sin(turn);
		return p -> v(x + p[0] * c - p[1] * s, y + p[0] * s + p[1] * c, z - p[2]);
	}

	/** A filled round disc: one color in the middle, another at its edge. */
	private static void disc(Glow g, double x, double y, double z, double r, int in, int out) {
		g.sheet(40, s -> v(x, y, z), s -> v(x + Math.cos(s * TAU) * r, y + Math.sin(s * TAU) * r, z), s -> in, s -> out);
	}

	private static final Kanji[] WRITTEN = {Kanji.DRAGON, Kanji.THUNDER, Kanji.WIND, Kanji.LIGHT, Kanji.HEAVEN, Kanji.POWER, Kanji.FIRE, Kanji.MOON};

	static void kanji(Glow g, double mid) {
		double t = g.t, y = mid + 0.16, z = -0.5, r = 0.62;
		// A red sun with bars of mist across it.
		g.shine(0, y, z + 0.2, 2.5, g.c(0, 0.42));
		g.near = 0.04;
		for (int i = 0; i < 6; i++) {
			double in = r * 0.92 * i / 6, out = r * 0.92 * (i + 1) / 6;
			int n = i;
			g.sheet(48, s -> v(Math.cos(s * TAU) * in, y + Math.sin(s * TAU) * in, z), s -> v(Math.cos(s * TAU) * out, y + Math.sin(s * TAU) * out, z),
					s -> g.c(0, 1, -0.5 + 0.08 * n + 0.16 * Math.sin(s * TAU)), s -> g.c(0, 1, -0.42 + 0.08 * n + 0.16 * Math.sin(s * TAU)));
		}
		g.near = 0.1;
		for (int i = 0; i < 5; i++) {
			double at = y - 0.42 + i * 0.12, half = Math.sqrt(Math.max(0, r * r * 0.8 - (at - y) * (at - y))) * 0.9, drift = Math.sin(t * 0.5 + i * 1.7) * 0.06;
			int n = i;
			g.ribbon(14, false, s -> v(lerp(-half, half, s) + drift, at + 0.012 * Math.sin(s * 5 + t + n), z), s -> 0.045 * Math.sin(s * Math.PI), s -> g.c(1, 0.16 + 0.05 * (n % 2), 0.2));
		}
		// The circle painted in one breath: many bristles side by side, thinning out where the brush runs dry.
		g.near = 0.1;
		g.halo = 0.22;
		double from = 1.9 + t * 0.12;
		for (int k = 0; k < 9; k++) {
			double off = (k - 4) / 4.0, dry = 0.72 + 0.28 * hash(k, 3);
			int n = k;
			g.ribbon(64, false, s -> {
				double a = from - s * 6.05, q = r * (1.12 + 0.03 * Math.sin(s * 5)) + off * 0.052 * (0.35 + 0.65 * Math.sin(Math.PI * Math.pow(s, 0.5)));
				return v(Math.cos(a) * q, y + Math.sin(a) * q, z);
			}, s -> 0.024 * Math.sqrt(Math.min(1, s * 14 + 0.1)), s -> {
				double left = s > dry ? Math.pow(Math.max(0, 1 - (s - dry) / (1.02 - dry)), 0.7) * (0.55 + 0.45 * Math.sin(s * 90 + n * 5)) : 1;
				return g.c(0.12 * n % 1 * 0.4 + 0.6, left * 0.95, -0.12 + 0.35 * hash(n, 7) + 0.45 * glint(s * 3 - t * 0.9, 12));
			});
		}
		g.halo = 1;
		for (int i = 0; i < 16; i++) {
			// Flecks of ink the brush threw.
			double a = from - hash(i, 1) * 6, q = r * 1.12 + (hash(i, 2) - 0.35) * 0.2;
			g.dot(Shape.DISC, Math.cos(a) * q, y + Math.sin(a) * q, z, 0.012 + hash(i, 3) * 0.022, g.c(1, 0.9, 0.1));
		}
		// A character written stroke by stroke, held, then carried off as the next begins.
		double turn = t / 5.2, age = frac(turn) * 5.2;
		int which = Math.floorMod((int) Math.floor(turn), WRITTEN.length);
		double written = Math.clamp(age / 2.1, 0, 1), on = Math.clamp((5.1 - age) * 1.8, 0, 1), beat = age > 2.1 ? Math.exp(-(age - 2.1) * 3.5) : 0;
		Kanji now = WRITTEN[which];
		double size = 0.4 * (1 + beat * 0.07);
		g.near = 0.2;
		var place = upright(0, y, z, 0);
		// Dark ink behind and light on top, so it reads against the sun.
		now.paint(g, p -> place.apply(v(p[0] + 0.012, p[1] - 0.014, 0)), size, 0.115, written, g.c(1, on * 0.85, -0.9), g.c(0, on * 0.85, -0.9));
		g.near = 0.28;
		now.paint(g, place, size, 0.082, written, g.c(1, on, 0.95), g.c(1, on, 0.42 + beat * 0.5 + 0.12 * Math.sin(t * 2)));
		double[] brush = written < 1 ? now.brush(written, size) : null;
		g.near = 0.32;
		if (brush != null) {
			double[] b = place.apply(brush);
			g.shine(b[0], b[1], b[2], 0.34, g.c(1, 0.8, 0.3));
			g.dot(Shape.SPARK, b[0], b[1], b[2], 0.24, g.c(1, 1, 0.8), t * 3);
		}
		if (beat > 0.03) g.ribbon(56, true, s -> v(Math.cos(s * TAU) * (1.1 - beat * 0.7), y + Math.sin(s * TAU) * (1.1 - beat * 0.7), z), s -> 0.04 * beat, s -> g.c(1, beat, 0.5));
		// Paper charms turning slowly round it, each with a word of its own.
		for (int i = 0; i < 8; i++) {
			double a = TAU * i / 8 - t * 0.16, q = 1.03 + 0.025 * Math.sin(t * 1.4 + i * 2), x = Math.cos(a) * q, cy = y + Math.sin(a) * q, lean = Math.cos(a) * -0.35 + Math.sin(t * 1.6 + i) * 0.07;
			var paper = upright(x, cy, z - 0.02, lean);
			int n = i;
			double w = 0.085, h = 0.2;
			g.near = 0;
			g.shine(x, cy, z + 0.08, 0.5, g.c(i % 2, 0.25));
			g.near = 0.1;
			Glow.Surface sheet = (u, s) -> paper.apply(v(u * w, h - s * 2 * h, 0.03 * Math.sin(s * 4 - t * 3 + n) * s));
			g.cloth(3, 9, sheet, (u, s, light) -> g.c(1, 0.96, 0.62 + light * 0.18 - 0.25 * Math.pow(Math.abs(s * 2 - 1), 8)));
			g.near = 0.2;
			g.halo = 0;
			g.ribbon(28, true, s -> {
				double e = s * 4 % 4, k = e % 1;
				double[] p = e < 1 ? sheet.at(-0.8 + 1.6 * k, 0.05) : e < 2 ? sheet.at(0.8, 0.05 + 0.9 * k) : e < 3 ? sheet.at(0.8 - 1.6 * k, 0.95) : sheet.at(-0.8, 0.95 - 0.9 * k);
				return p;
			}, s -> 0.01, s -> g.c(0, 0.95, -0.1));
			WRITTEN[(i * 3 + 1) % WRITTEN.length].paint(g, p -> paper.apply(v(p[0], p[1] + 0.06, 0.03 * Math.sin((0.35 - p[1] * 2.5) * 4 - t * 3 + n) * 0.35)), 0.07, 0.019, 1, 0, g.c(0, 1, -0.35));
			g.dot(Shape.DISC, paper.apply(v(0, -0.1, 0))[0], paper.apply(v(0, -0.1, 0))[1], z - 0.03, 0.062, g.c(0, 0.95, 0));
			g.halo = 1;
		}
		// A thin cord joining them, and embers rising.
		g.near = 0.03;
		g.ribbon(72, true, s -> v(Math.cos(s * TAU) * 1.03, y + Math.sin(s * TAU) * 1.03, z), s -> 0.012, s -> g.c(1, 0.8, 0.5 * glint(s * TAU * 2 - t, 10)));
		g.near = 0.2;
		for (int i = 0; i < g.sparkles(26); i++) {
			double at = t * 0.26 + hash(i, 1), p = frac(at);
			int k = (int) Math.floor(at);
			double x = (hash(i, k) - 0.5) * 2.2 + Math.sin(t * 1.4 + i) * 0.07, up = y - 0.9 + p * 1.9;
			if (i % 3 == 0) g.dot(Shape.PETAL, x, up, z - 0.1, 0.085, g.c(0.25, fade(p), 0.35), t * 1.3 + i);
			else g.dot(Shape.ORB, x, up, z - 0.05, 0.035, g.c(hash(i, 4), fade(p), 0.3));
		}
		g.near = 0;
	}

	// Fire makes earth, earth bears metal, metal gathers water, water feeds wood, wood feeds fire.
	private static final Kanji[] FIVE = {Kanji.FIRE, Kanji.EARTH, Kanji.METAL, Kanji.WATER, Kanji.WOOD};
	private static final int[] HUES = {0xFF5A1F, 0xD39A4A, 0xDCE6F5, 0x2F9BFF, 0x4FCB5C};

	private static int between(Glow g, double s, double alpha, double white) {
		double at = frac(s) * 5;
		int i = (int) at % 5, a = HUES[i], b = HUES[(i + 1) % 5], out = 0;
		double q = at - Math.floor(at);
		for (int shift = 0; shift <= 16; shift += 8) out |= (int) lerp(a >> shift & 255, b >> shift & 255, q) << shift;
		return g.own(out, alpha, white);
	}

	static void elements(Glow g, double mid) {
		double t = g.t, y = mid + 0.16, z = -0.5, r = 0.8, spin = Math.PI / 2 + t * 0.14;
		g.shine(0, y, z + 0.05, 2.3, g.c(0, 0.24));
		// The round of making, colors running from each into the next.
		for (int k = -1; k <= 1; k++) {
			int n = k;
			g.ribbon(80, true, s -> v(Math.cos(spin - s * TAU) * (r + n * 0.035), y + Math.sin(spin - s * TAU) * (r + n * 0.035), z), s -> n == 0 ? 0.035 : 0.01,
					s -> n == 0 ? between(g, s, 0.95, 0.1 + 0.7 * glint(s * TAU * 2.5 - t * 1.6, 14)) : g.c(0, 0.75, 0.2));
		}
		// The star of mastering, light running along its arms.
		g.near = 0.03;
		for (int i = 0; i < 5; i++) {
			double a = spin - TAU * i / 5, b = spin - TAU * (i + 2) / 5;
			int n = i;
			g.ribbon(16, false, s -> v(lerp(Math.cos(a), Math.cos(b), s) * r, y + lerp(Math.sin(a), Math.sin(b), s) * r, z), s -> 0.022, s -> g.c(1, 0.5 + 0.45 * glint(s * 3 - t * 1.6 + n, 6), 0.1 + 0.6 * glint(s * 3 - t * 1.6 + n, 10)));
		}
		// Marks round the hub.
		for (int i = 0; i < 24; i++) {
			double a = TAU * i / 24 - t * 0.2, in = i % 3 == 0 ? 0.31 : 0.335;
			g.line(v(Math.cos(a) * in, y + Math.sin(a) * in, z), v(Math.cos(a) * 0.37, y + Math.sin(a) * 0.37, z), i % 3 == 0 ? 0.02 : 0.01, g.c(0, 0.95, 0.2), g.c(0, 0.95, 0.5));
		}
		for (double q : new double[]{0.3, 0.385}) g.ribbon(48, true, s -> v(Math.cos(s * TAU) * q, y + Math.sin(s * TAU) * q, z), s -> 0.014, s -> g.c(0, 0.9, 0.25));
		balance(g, y, z, 0.245, -t * 0.7);
		for (int i = 0; i < 5; i++) {
			double a = spin - TAU * i / 5, bob = 0.015 * Math.sin(t * 1.5 + i * 1.3), x = Math.cos(a) * r, cy = y + Math.sin(a) * r + bob, m = 0.235;
			int hue = HUES[i];
			g.near = 0;
			g.shine(x, cy, z + 0.12, 0.95, g.own(hue, 0.5, 0));
			g.near = 0.06;
			around(g, i, x, cy, z, m, t);
			// A dark medallion with a lit rim, and its word.
			g.near = 0.15;
			disc(g, x, cy, z, m, g.own(hue, 0.97, -0.72), g.own(hue, 0.97, -0.9));
			g.near = 0.24;
			g.ribbon(40, true, s -> v(x + Math.cos(s * TAU) * m, cy + Math.sin(s * TAU) * m, z), s -> 0.032, s -> g.own(hue, 1, 0.05 + 0.6 * glint(s * TAU - t * 1.2, 10)));
			g.ribbon(40, true, s -> v(x + Math.cos(s * TAU) * m * 0.86, cy + Math.sin(s * TAU) * m * 0.86, z), s -> 0.008, s -> g.own(hue, 0.7, 0.3));
			g.near = 0.28;
			FIVE[i].paint(g, upright(x, cy, z, 0), m * 0.6, 0.036, 1, 0, g.own(hue, 1, 0.45 + 0.2 * Math.sin(t * 2 + i * 1.3)));
		}
		g.near = 0;
		sparklesBehind(g, 18, y, 0.4, 1.3, 0.6, 0.12);
	}

	/** Dark and light turning in one circle, each with a seed of the other. */
	private static void balance(Glow g, double y, double z, double r, double turn) {
		var to = upright(0, y, z, turn);
		int light = g.c(0, 1, 0.8), dim = g.c(0, 1, 0.5), dark = g.c(1, 1, -0.88), deep = g.c(1, 1, -0.7);
		Glow.Path middle = s -> {
			double h = r * Math.cos(Math.PI * s), half = h >= 0 ? h - r / 2 : h + r / 2, x = Math.sqrt(Math.max(0, r * r / 4 - half * half));
			return to.apply(v(h >= 0 ? x : -x, h, 0));
		};
		g.near = 0.08;
		for (int side = -1; side <= 1; side += 2) {
			int k = side;
			g.sheet(40, middle, s -> to.apply(v(k * r * Math.sin(Math.PI * s), r * Math.cos(Math.PI * s), 0)), s -> k > 0 ? light : dark, s -> k > 0 ? dim : deep);
		}
		g.near = 0.18;
		double[] a = to.apply(v(0, r / 2, 0)), b = to.apply(v(0, -r / 2, 0));
		disc(g, a[0], a[1], z, r * 0.15, light, light);
		disc(g, b[0], b[1], z, r * 0.15, dark, dark);
		g.ribbon(48, true, s -> to.apply(v(Math.cos(s * TAU) * r, Math.sin(s * TAU) * r, 0)), s -> 0.02, s -> g.c(0, 1, 0.35));
	}

	/** What each element does round its medallion. */
	private static void around(Glow g, int which, double x, double y, double z, double m, double t) {
		int hue = HUES[which];
		switch (which) {
			case 0 -> {
				for (int layer = 0; layer < 2; layer++) for (int i = 0; i < 16; i++) {
					double a = TAU * (i + layer * 0.5) / 16, tall = (layer == 0 ? 0.25 : 0.17) * (0.8 + 0.25 * Math.sin(t * 7 + i * 2.3 + layer)), c = Math.cos(a), s = Math.sin(a);
					g.along(Shape.FLAME, x + c * (m + tall * 0.2), y + s * (m + tall * 0.2) + 0.02, z, c * 0.75, s * 0.75 + 0.55, 0, tall, tall * 0.62, g.own(layer == 0 ? hue : 0xFFC03A, 0.9, 0.05));
				}
			}
			case 1 -> {
				for (int i = 0; i < 11; i++) {
					double a = TAU * i / 11 + t * 0.45, q = m + 0.055 + 0.03 * Math.sin(t * 1.4 + i * 2), size = 0.036 + hash(i, 5) * 0.03;
					AuraEffects.stone(g, i + 40, x + Math.cos(a) * q, y + Math.sin(a) * q, z + 0.04 * Math.sin(a * 3), size, t * 0.7 + i, hue);
				}
				for (int i = 0; i < 12; i++) {
					double a = TAU * hash(i, 2) + t * 0.3, q = m + 0.02 + hash(i, 3) * 0.12;
					g.dot(Shape.ORB, x + Math.cos(a) * q, y + Math.sin(a) * q, z, 0.022, g.own(hue, 0.8, 0.3));
				}
			}
			case 2 -> {
				// Blades set round it like the rays of a crest.
				for (int i = 0; i < 12; i++) {
					double a = TAU * i / 12 - t * 0.35, c = Math.cos(a), s = Math.sin(a), long1 = i % 2 == 0 ? 0.19 : 0.12, w = i % 2 == 0 ? 0.034 : 0.026, shine = glint(a * 1.5 - t * 1.3, 8);
					double[] tip = v(x + c * (m + long1), y + s * (m + long1), z), foot = v(x + c * (m - 0.03), y + s * (m - 0.03), z);
					for (int side = -1; side <= 1; side += 2) {
						double q = m + long1 * 0.3;
						double[] edge = v(x + c * q - s * w * side, y + s * q + c * w * side, z);
						int face = g.own(hue, 1, side < 0 ? -0.42 + shine * 0.7 : 0.05 + shine * 0.6);
						g.face(foot, edge, tip, tip, face, face, face, face);
					}
				}
			}
			case 3 -> {
				g.halo = 0.3;
				for (int k = 0; k < 3; k++) {
					double from = t * 1.5 + k * TAU / 3;
					int n = k;
					g.ribbon(26, false, s -> {
						double a = from - s * 2.6, q = m + 0.055 + 0.035 * Math.sin(s * 8 - t * 4 + n) + s * 0.04;
						return v(x + Math.cos(a) * q, y + Math.sin(a) * q, z);
					}, s -> 0.1 * drop(s), s -> g.own(hue, 0.85, 0.65 * (1 - s) - 0.05));
				}
				g.halo = 1;
				for (int i = 0; i < 9; i++) {
					double p = frac(t * 0.4 + hash(i, 1)), a = hash(i, 2) * TAU;
					g.dot(Shape.BUBBLE, x + Math.cos(a) * (m + 0.03 + p * 0.1), y + Math.sin(a) * (m + 0.03) + p * 0.16, z, 0.035 + hash(i, 3) * 0.04, g.own(hue, fade(p), 0.6));
				}
			}
			default -> {
				for (int k = 0; k < 2; k++) {
					int n = k;
					g.ribbon(44, true, s -> v(x + Math.cos(s * TAU) * (m + 0.04 + 0.022 * Math.sin(s * TAU * 6 + n * Math.PI)), y + Math.sin(s * TAU) * (m + 0.04 + 0.022 * Math.sin(s * TAU * 6 + n * Math.PI)), z), s -> 0.02, s -> g.own(0x8A5A34, 1, 0.05));
				}
				for (int i = 0; i < 20; i++) {
					double a = TAU * i / 20 + 0.05 * Math.sin(t + i), grow = 0.85 + 0.15 * Math.sin(t * 1.3 + i * 1.9), lean = a + (i % 2 == 0 ? 0.7 : -0.7) + 0.12 * Math.sin(t * 1.7 + i), l = 0.062 * grow, q = m + 0.045, c = Math.cos(lean), s = Math.sin(lean);
					g.plane(Shape.LEAF, x + Math.cos(a) * q + c * l, y + Math.sin(a) * q + s * l, z, s * l * 0.9, -c * l * 0.9, 0, c * l * 1.15, s * l * 1.15, 0, g.own(hue, 1, i % 2 == 0 ? 0.15 : -0.15));
				}
			}
		}
	}
}
