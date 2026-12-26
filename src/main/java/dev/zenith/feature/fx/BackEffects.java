package dev.zenith.feature.fx;

import dev.zenith.feature.fx.GlowAtlas.Shape;

import java.util.function.UnaryOperator;

import static dev.zenith.feature.fx.Effects.*;

/** The back pieces: wings, capes that hang and blow like cloth, and the cosmos. {@code mid} is the middle of the back. */
final class BackEffects {
	private BackEffects() {
	}

	// ------------------------------------------------------------------ wings

	/** From a flat wing (out from the shoulder, up, and off the back) to where it's held, opened {@code open} back from straight out. */
	private static UnaryOperator<double[]> wing(int side, double base, double open, double lift) {
		double c = Math.cos(open), s = Math.sin(open);
		return p -> v(side * (0.08 + p[0] * c - p[2] * s * 0.4), base + p[1] + p[0] * lift, -(0.17 + p[0] * s + p[2]));
	}

	private static double[] bend(double[] a, double[] b, double[] c, double s) {
		double q = 1 - s, x = q * q, y = 2 * q * s, z = s * s;
		return v(a[0] * x + b[0] * y + c[0] * z, a[1] * x + b[1] * y + c[1] * z, a[2] * x + b[2] * y + c[2] * z);
	}

	/** One feather from its root, curving as it goes, with a quill down the middle. */
	private static void feather(Glow g, UnaryOperator<double[]> to, double[] root, double angle, double length, double wide, double curve, double off, Glow.Tint tint, double quill) {
		java.util.function.DoubleFunction<Glow.Path> at = h -> s -> {
			double a = angle + curve * s * 0.5, b = angle + curve * s + Math.PI / 2, w = h * wide * Math.sqrt(Math.sin(Math.PI * Math.pow(s * 0.95 + 0.025, 0.72)));
			return to.apply(v(root[0] + Math.cos(a) * length * s + Math.cos(b) * w, root[1] + Math.sin(a) * length * s + Math.sin(b) * w, off - 0.02 * h * h + 0.03 * s));
		};
		for (int h = -1; h <= 1; h += 2) {
			double shade = h < 0 ? -0.2 : -0.02;
			g.sheet(9, at.apply(0), at.apply(h), tint, s -> darker(tint.at(s), shade));
		}
		if (quill > 0) g.ribbon(7, false, at.apply(0), s -> 0.012 * (1 - s * 0.7), s -> Glow.fade(darker(tint.at(s), 0.5), quill));
	}

	/** A color with some shade (below 0) or light added. */
	private static int darker(int argb, double by) {
		int out = argb & 0xFF000000;
		for (int shift = 0; shift <= 16; shift += 8) {
			double c = argb >> shift & 255;
			out |= (int) Math.clamp(by < 0 ? c * (1 + by) : c + (255 - c) * by, 0, 255) << shift;
		}
		return out;
	}

	static void seraph(Glow g, double mid) {
		double t = g.t, beat = Math.sin(t * 1.5);
		g.shine(0, mid + 0.25, -0.5, 2.6, g.c(0.8, 0.2));
		for (int side = -1; side <= 1; side += 2) {
			var to = wing(side, mid + 0.06, 0.42 + beat * 0.13, 0.05 + beat * 0.07);
			double[] a = v(0, 0, 0), b = v(0.2, 0.62, 0), c = v(0.68, 0.6, 0);
			// Long flight feathers fanned from the tip, then shorter rows laid over their roots like roof tiles.
			for (int i = 0; i < 11; i++) {
				double p = i / 10.0, wave = Math.sin(t * 1.5 - p * 1.2) * 0.05;
				int n = i;
				feather(g, to, bend(a, b, c, 0.55 + p * 0.45), lerp(-1.5, 0.3, p) + wave, 0.62 + 0.2 * Math.sin(p * 2.4), 0.066, -0.35, 0, s -> g.c(Math.pow(s, 1.6), 0.97, -0.05 + 0.1 * (n % 2) + 0.5 * glint(s * 3 - t * 1.3 + n * 0.3, 14)), 0.35);
			}
			for (int i = 0; i < 9; i++) {
				double p = i / 8.0;
				int n = i;
				feather(g, to, bend(a, b, c, 0.08 + p * 0.55), lerp(-1.75, -1.35, p) + beat * 0.02, 0.5 + p * 0.2, 0.07, -0.2, 0.02, s -> g.c(Math.pow(s, 2) * 0.8, 0.97, 0.02 + 0.08 * (n % 2)), 0.3);
			}
			for (int row = 0; row < 2; row++) for (int i = 0; i < 11; i++) {
				double p = (i + row * 0.5) / 11.0;
				int n = i, k = row;
				feather(g, to, bend(a, b, c, 0.04 + p * 0.94), lerp(-1.7, -0.35, p * p), row == 0 ? 0.34 : 0.2, row == 0 ? 0.055 : 0.048, -0.15, 0.04 + row * 0.02, s -> g.c(s * (k == 0 ? 0.45 : 0.25), 1, 0.1 + 0.1 * (n % 2)), 0.2);
			}
			// The leading edge, lit gold.
			g.tube(16, 6, s -> {
				double[] p = bend(a, b, c, s);
				return to.apply(v(p[0], p[1] + 0.015, 0.06));
			}, s -> 0.034 * (1 - s * 0.55), (s, r, nx, ny, nz) -> g.soft(0.25, 1, nx, ny, nz));
			g.ribbon(18, false, s -> {
				double[] p = bend(a, b, c, s);
				return to.apply(v(p[0], p[1] + 0.04, 0.09));
			}, s -> 0.016, s -> g.c(1, 0.75, 0.3 + 0.6 * glint(s * 3 - t * 1.6, 10)));
		}
		// Loose down drifting off.
		for (int i = 0; i < g.sparkles(9); i++) {
			double at = t * 0.16 + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			double x = (hash(i, turn) - 0.5) * 2.1 + Math.sin(t * 1.3 + i) * 0.08, y = mid + 0.4 - p * 1.2, z = -0.55 - hash(turn, i) * 0.2, lean = Math.sin(t * 1.3 + i) * 0.7;
			g.dot(Shape.LEAF, x, y, z, 0.13, g.c(0.2, fade(p) * 0.9, 0.35), lean + 1.2);
		}
		sparklesBehind(g, 16, mid + 0.2, 0.2, 1.25, 0.6, 0.13);
	}

	static void dragonwings(Glow g, double mid) {
		double t = g.t, beat = Math.sin(t * 1.7);
		g.shine(0, mid + 0.2, -0.55, 2.2, g.c(0.6, 0.18));
		for (int side = -1; side <= 1; side += 2) {
			double fold = beat * 0.06;
			var to = wing(side, mid + 0.02, 0.4 + beat * 0.2, beat * 0.1);
			double[] shoulder = v(0, 0, 0), elbow = v(0.3, 0.34, 0.02), wrist = v(0.56, 0.7 + fold, 0);
			double[][] tip = {v(1.36, 0.72 + fold, 0), v(1.3, 0.1, 0.03), v(0.98, -0.4, 0.04), v(0.52, -0.66, 0.04), v(0.02, -0.5, 0)};
			double[][] knee = {v(1.02, 0.98 + fold, 0), v(1.02, 0.6, 0.05), v(0.84, 0.18, 0.07), v(0.55, -0.02, 0.07)};
			// The skin between the fingers, sagging between them and scalloped along the edge.
			for (int k = 0; k < 4; k++) {
				int n = k;
				g.cloth(9, 11, (u, s) -> {
					double q = (u + 1) / 2, reach = s * (1 - 0.2 * Math.sin(q * Math.PI));
					double[] x = bend(wrist, knee[n], tip[n], reach);
					double[] y = n < 3 ? bend(wrist, knee[n + 1], tip[n + 1], reach) : armTo(shoulder, elbow, wrist, tip[4], s);
					double sag = Math.sin(q * Math.PI) * Math.sin(Math.min(1, s * 1.1) * Math.PI * 0.8) * (0.09 + 0.02 * Math.sin(t * 3.4 + n));
					return to.apply(v(lerp(x[0], y[0], q), lerp(x[1], y[1], q), lerp(x[2], y[2], q) + sag));
				}, (u, s, light) -> {
					double edge = Math.pow(s, 3), vein = glint(u * 7 + Math.sin(s * 7 + n) * 0.9, 24) * 0.35;
					return g.c(Math.min(1, edge * 0.85 + vein * 0.6), 0.93, -0.52 + light * 0.28 + edge * 0.45 + vein);
				});
				// Its glowing hem.
				g.ribbon(12, false, q -> {
					double reach = 1 - 0.2 * Math.sin(q * Math.PI);
					double[] x = bend(wrist, knee[n], tip[n], reach), y = n < 3 ? bend(wrist, knee[n + 1], tip[n + 1], reach) : armTo(shoulder, elbow, wrist, tip[4], 1);
					return to.apply(v(lerp(x[0], y[0], q), lerp(x[1], y[1], q), lerp(x[2], y[2], q) + Math.sin(q * Math.PI) * 0.055));
				}, s -> 0.014, s -> g.c(1, 0.9, 0.25 + 0.5 * glint(s * 3 + n * 3 - t * 2, 8)));
			}
			// Bones.
			for (int k = 0; k < 4; k++) {
				int n = k;
				g.tube(14, 6, s -> {
					double[] p = bend(wrist, knee[n], tip[n], s);
					return to.apply(v(p[0], p[1], p[2] + 0.012));
				}, s -> 0.026 * Math.pow(1 - s, 0.7) + 0.003, (s, r, nx, ny, nz) -> darker(g.soft(s * 0.5, 1, nx, ny, nz), -0.3 + s * 0.3));
			}
			g.tube(18, 7, s -> {
				double[] p = bend(shoulder, v(0.34, 0.24, 0), wrist, s);
				return to.apply(v(p[0], p[1], 0.02));
			}, s -> 0.052 - 0.022 * s + 0.012 * Math.sin(s * Math.PI * 3), (s, r, nx, ny, nz) -> darker(g.soft(0.05, 1, nx, ny, nz), -0.25));
			// The thumb claw, and one at each fingertip.
			claw(g, to, wrist, v(0.5, 0.92 + fold, 0.02), 0.03);
			for (int k = 0; k < 3; k++) claw(g, to, tip[k], v(tip[k][0] + 0.07, tip[k][1] - 0.05, tip[k][2]), 0.014);
			double[] at = to.apply(v(wrist[0], wrist[1], 0.05));
			g.shine(at[0], at[1], at[2], 0.35, g.c(1, 0.4 + 0.15 * beat));
		}
		for (int i = 0; i < g.sparkles(20); i++) {
			double at = t * 0.4 + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			g.dot(i % 3 == 0 ? Shape.SPARK : Shape.ORB, (hash(i, turn) - 0.5) * 2.5, mid - 0.5 + hash(turn, i) + p * 0.5, -0.45 - hash(i, 5) * 0.4, (i % 3 == 0 ? 0.12 : 0.045) * Math.sin(p * Math.PI), g.c(0.6 + hash(i, 3) * 0.4, fade(p), 0.3), t);
		}
	}

	/** Along the arm and then down to the flank, for the last piece of a wing's skin. */
	private static double[] armTo(double[] shoulder, double[] elbow, double[] wrist, double[] flank, double s) {
		return bend(wrist, v(elbow[0] * 0.55, elbow[1] * 0.75, 0), flank, s);
	}

	private static void claw(Glow g, UnaryOperator<double[]> to, double[] from, double[] end, double thick) {
		g.tube(5, 5, s -> to.apply(v(lerp(from[0], end[0], s) - Math.sin(s * Math.PI) * 0.02, lerp(from[1], end[1], s), 0.02)), s -> thick * (1 - s) + 0.001, (s, r, nx, ny, nz) -> g.soft(1, 1, nx, ny, nz));
	}

	/** How far a butterfly's wing reaches at each angle, 0 its lower side and 1 its upper. */
	private static double outline(boolean upper, double a) {
		double round = Math.max(0, upper ? (a - 0.8) / 0.2 : (0.22 - a) / 0.22);
		if (upper) return 0.76 + 0.52 * Math.exp(-Math.pow((a - 0.78) / 0.32, 2)) * (1 - round * round * 0.95) + 0.012 * Math.cos(a * 38);
		return 0.62 + 0.26 * Math.exp(-Math.pow((a - 0.34) / 0.24, 2)) - 0.24 * round * round + 0.02 * Math.cos(a * 34);
	}

	private static double[] cell(boolean upper, double a, double r) {
		double angle = upper ? lerp(-0.14, 1.16, a) : lerp(-1.42, -0.1, a), reach = outline(upper, a) * r;
		return v(Math.cos(angle) * reach, Math.sin(angle) * reach + 0.02, (upper ? 0.02 : 0) + 0.05 * r * r * Math.sin(a * Math.PI));
	}

	static void monarch(Glow g, double mid) {
		double t = g.t, beat = Math.pow(0.5 + 0.5 * Math.sin(t * 2.6), 1.6);
		g.shine(0, mid + 0.1, -0.5, 2.1, g.c(0.3, 0.22));
		for (int side = -1; side <= 1; side += 2) {
			var to = wing(side, mid + 0.02, 0.12 + beat * 0.55, 0.04);
			for (int half = 0; half < 2; half++) {
				boolean upper = half == 1;
				int veins = upper ? 7 : 6;
				// Stained glass: bright cells between dark veins, and a dark border.
				g.cloth(26, 14, (u, r) -> to.apply(cell(upper, (u + 1) / 2, r)), (u, r, light) -> {
					double a = (u + 1) / 2, border = Math.max(Math.clamp((r - 0.76) * 9, 0, 1), upper ? Math.clamp((a - 0.9) * 14, 0, 1) : 0);
					double line = Math.clamp((glint(a * Math.PI * veins, 14) - 0.35) * 1.6, 0, 1) * Math.clamp((r - 0.2) * 5, 0, 1);
					double dark = Math.max(border, line);
					return g.c(Math.pow(1 - r, 0.8), 0.94, dark > 0.02 ? lerp(0.05, -0.93, dark) : 0.05 + light * 0.12 + 0.3 * glint(r * 4 - t * 1.4, 12));
				});
				for (int i = 0; i <= veins; i++) {
					double a = (double) i / veins;
					g.ribbon(8, false, s -> {
						double[] p = cell(upper, a, 0.12 + s * 0.86);
						return to.apply(v(p[0], p[1], p[2] + 0.012));
					}, s -> 0.012 * (1 - s * 0.5), s -> g.c(1, 0.5 * (1 - s), 0.2));
				}
				g.ribbon(30, false, s -> {
					double[] p = cell(upper, s, 1.005);
					return to.apply(v(p[0], p[1], p[2] + 0.01));
				}, s -> 0.016, s -> g.c(0.4, 0.95, 0.15 + 0.7 * glint(s * 5 - t * 1.8, 10)));
				// Pale spots in the border, two rows of them.
				for (int i = 0; i < 22; i++) {
					double a = (i + 0.5) / 22, r = i % 2 == 0 ? 0.94 : 0.86;
					double[] p = cell(upper, a * 0.98, r), q = to.apply(v(p[0], p[1], p[2] + 0.02));
					g.dot(Shape.ORB, q[0], q[1], q[2], i % 2 == 0 ? 0.05 : 0.036, g.c(1, 0.95, 0.6));
				}
			}
		}
		// A slim body between them.
		g.tube(12, 7, s -> v(0, mid + 0.22 - s * 0.62, -0.2 - 0.05 * Math.sin(s * 3)), s -> 0.062 * Math.sin(Math.PI * Math.pow(s * 0.94 + 0.03, 0.7)) + 0.004, (s, r, nx, ny, nz) -> darker(g.soft(0.2, 1, nx, ny, nz), -0.7 + 0.25 * glint(s * 22, 4)));
		for (int side = -1; side <= 1; side += 2) {
			int k = side;
			g.ribbon(10, false, s -> v(k * 0.17 * s * s + k * 0.02, mid + 0.22 + 0.25 * s, -0.22 - 0.12 * s), s -> 0.012, s -> g.c(1, 0.9, 0.1));
			g.dot(Shape.ORB, k * 0.19, mid + 0.47, -0.34, 0.055, g.c(1, 1, 0.4));
		}
		// Dust shaken off the wings.
		for (int i = 0; i < g.sparkles(26); i++) {
			double at = t * 0.45 + hash(i, 1), p = frac(at), a = hash(i, (int) Math.floor(at)) * TAU, r = 0.4 + hash(i, 2) * 0.75;
			g.dot(i % 4 == 0 ? Shape.SPARK : Shape.ORB, Math.cos(a) * r, mid + Math.sin(a) * r - p * 0.35, -0.5 - hash(i, 4) * 0.3, (i % 4 == 0 ? 0.13 : 0.035) * Math.sin(p * Math.PI), g.c(hash(i, 3), fade(p), 0.35), t);
		}
	}

	static void firebird(Glow g, double mid) {
		double t = g.t, beat = Math.sin(t * 1.9);
		g.shine(0, mid + 0.2, -0.55, 2.7, g.c(0.6, 0.32));
		for (int side = -1; side <= 1; side += 2) {
			var to = wing(side, mid + 0.02, 0.38 + beat * 0.16, 0.1 + beat * 0.09);
			double[] a = v(0, 0, 0), b = v(0.22, 0.56, 0), c = v(0.66, 0.62, 0);
			for (int layer = 0; layer < 3; layer++) {
				int n = layer == 0 ? 12 : layer == 1 ? 10 : 9;
				for (int i = 0; i < n; i++) {
					double p = (double) i / (n - 1), lick = Math.sin(t * 5 + i * 1.7 + layer) * 0.07;
					double from = layer == 0 ? 0.4 + p * 0.6 : 0.05 + p * 0.92, length = (layer == 0 ? 0.6 + 0.26 * p : layer == 1 ? 0.46 : 0.24) * (0.93 + 0.07 * Math.sin(t * 6 + i * 2.3));
					int k = layer, m = i;
					feather(g, to, bend(a, b, c, from), lerp(-1.65, layer == 0 ? 0.62 : 0.1, p * (layer == 0 ? 1 : p)) + lick * 0.6, length, 0.07 - layer * 0.008, 0.45 + lick * 4, layer * 0.022,
							s -> g.c(Math.min(1, s * (k == 0 ? 1.15 : 0.85) + (k == 2 ? 0 : 0.05)), 0.97 * (1 - Math.pow(s, 4)), 0.4 - s * 0.45 + 0.3 * glint(s * 4 - t * 4 + m, 6)), k == 0 ? 0.8 : 0.4);
				}
			}
			// Tongues of flame along the top edge.
			for (int i = 0; i < 9; i++) {
				double p = 0.1 + i * 0.11, tall = 0.24 + 0.08 * Math.sin(t * 7 + i * 2.1);
				double[] at = bend(a, b, c, Math.min(1, p)), q = to.apply(v(at[0], at[1] + tall * 0.3, 0.05));
				g.along(Shape.FLAME, q[0], q[1], q[2], side * 0.35, 1, 0, tall, tall * 0.7, g.c(0.35 + 0.3 * hash(i, 2), 0.85, 0.15));
			}
		}
		// Three long tail plumes, each ending in an eye.
		for (int k = -1; k <= 1; k++) {
			int n = k;
			Glow.Path plume = s -> v(n * (0.08 + 0.34 * s) + Math.sin(t * 1.8 + s * 4 + n) * 0.06 * s, mid - 0.2 - (1.02 - Math.abs(n) * 0.1) * s, -0.22 - 0.3 * Math.sin(s * 2.4) - Math.abs(n) * 0.01);
			g.sheet(16, s -> shift(plume.at(s), -0.055 * Math.sin(Math.PI * Math.pow(s, 0.6))), s -> shift(plume.at(s), 0.055 * Math.sin(Math.PI * Math.pow(s, 0.6))), s -> g.c(s, 0.85 * (1 - s * 0.3), 0.2 - s * 0.2), s -> g.c(s, 0.85 * (1 - s * 0.3), -s * 0.15));
			g.ribbon(18, false, plume, s -> 0.024, s -> g.c(0.1, 0.95, 0.4 + 0.5 * glint(s * 6 - t * 4, 6)));
			double[] end = plume.at(0.97);
			g.shine(end[0], end[1], end[2], 0.42, g.c(0.8, 0.6));
			g.dot(Shape.FLAME, end[0], end[1], end[2] - 0.01, 0.25, g.c(1, 0.95), Math.PI);
			g.dot(Shape.ORB, end[0], end[1] + 0.01, end[2] - 0.02, 0.11, g.c(0, 1, 0.45));
		}
		for (int i = 0; i < g.sparkles(34); i++) {
			double at = t * 0.55 + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			double x = (hash(i, turn) - 0.5) * 2.4 + Math.sin(t * 3 + i) * 0.05, y = mid - 0.3 + hash(turn, i) * 0.8 + p * 0.7;
			if (i % 4 == 0) g.dot(Shape.FLAME, x, y, -0.6, 0.13 * (1 - p), g.c(p, fade(p), 0.1), Math.sin(t * 4 + i) * 0.3);
			else g.dot(Shape.ORB, x, y, -0.5 - hash(i, 4) * 0.25, 0.045 * (1 - p * 0.6), g.c(p * 0.9, fade(p), 0.45 * (1 - p)));
		}
	}

	private static double[] shift(double[] p, double x) {
		return v(p[0] + x, p[1], p[2]);
	}

	static void crystalwings(Glow g, double mid) {
		double t = g.t, beat = Math.sin(t * 1.3);
		g.shine(0, mid + 0.2, -0.5, 2.3, g.c(0.5, 0.2));
		for (int side = -1; side <= 1; side += 2) {
			var to = wing(side, mid + 0.04, 0.4 + beat * 0.13, 0.06 + beat * 0.07);
			double[] a = v(0, 0, 0), b = v(0.22, 0.6, 0), c = v(0.72, 0.62, 0);
			// Clear crystals hung along the arm where feathers would be: a long row, and a short one over their roots.
			for (int row = 0; row < 2; row++) for (int i = 0; i < 10 - row * 2; i++) {
				double p = i / (9.0 - row * 2), fan = lerp(-1.55, row == 0 ? 0.5 : 0.1, p) + Math.sin(t * 1.3 - p * 2) * 0.035, length = row == 0 ? 0.42 + 0.42 * Math.sin(0.35 + p * 1.75) : 0.36;
				double[] root = bend(a, b, c, (row == 0 ? 0.08 : 0.16) + p * (row == 0 ? 0.92 : 0.78));
				double out = length * 0.5 + 0.015 * Math.sin(t * 2 + i), cf = Math.cos(fan), sf = Math.sin(fan), off = row * 0.075 + (i % 2) * 0.02;
				double[] at = to.apply(v(root[0] + cf * out, root[1] + sf * out, off));
				if (row == 0) g.shine(at[0], at[1], at[2], 0.5, g.c(p, 0.22));
				shard(g, at[0], at[1], at[2], side * (Math.PI / 2 - fan), length, row == 0 ? 0.125 : 0.095, t * 0.25 + i, row == 0 ? p * 0.75 : 1 - p * 0.8);
				double[] tip = to.apply(v(root[0] + cf * (length + 0.02), root[1] + sf * (length + 0.02), off));
				if (row == 0) g.dot(Shape.SPARK, tip[0], tip[1], tip[2] - 0.02, 0.26 * glint(t * 1.1 + i * 0.9 + side, 10), g.c(p, 1, 0.9));
			}
			// Small gems set along the leading edge.
			for (int i = 0; i < 9; i++) {
				double p = 0.06 + i * 0.115;
				double[] m = bend(a, b, c, p), n = bend(a, b, c, p + 0.04), at = to.apply(v(m[0], m[1] + 0.02, 0.12));
				shard(g, at[0], at[1], at[2], side * (Math.PI / 2 - Math.atan2(n[1] - m[1], n[0] - m[0])), 0.13, 0.062, t * 0.6 + i, i % 2);
			}
			double[] heart = to.apply(v(0.13, 0.12, 0.08));
			shard(g, heart[0], heart[1], heart[2], side * 0.5, 0.3, 0.13, -t * 0.5, 0.5);
			g.shine(heart[0], heart[1], heart[2], 0.55, g.c(0.5, 0.5, 0.2));
		}
		for (int i = 0; i < 8; i++) {
			double at = t * 0.2 + i / 8.0, p = frac(at);
			int turn = (int) Math.floor(at);
			shard(g, (hash(i, turn) - 0.5) * 2, mid - 0.5 + p * 1.3, -0.75, t + i, 0.12 * Math.sin(p * Math.PI), 0.045, t * 1.5 + i, hash(i, 3));
		}
		sparklesBehind(g, 16, mid + 0.2, 0.2, 1.3, 0.65, 0.15);
	}

	static void nebulawings(Glow g, double mid) {
		double t = g.t, beat = Math.sin(t * 1.2);
		for (int side = -1; side <= 1; side += 2) {
			var to = wing(side, mid + 0.04, 0.4 + beat * 0.12, 0.04 + beat * 0.06);
			double[] a = v(0, 0, 0), b = v(0.25, 0.62, 0), c = v(0.8, 0.68, 0);
			// Clouds of gas in the shape of a wing: thin and dark at the back, bright and small in front.
			for (int i = 0; i < 44; i++) {
				double p = hash(i, 1), fan = lerp(-1.6, 0.25, p), out = Math.sqrt(hash(i, 2)) * (0.45 + 0.35 * Math.sin(p * 2.6));
				double[] root = bend(a, b, c, 0.1 + p * 0.85), q = to.apply(v(root[0] + Math.cos(fan) * out, root[1] + Math.sin(fan) * out, 0.02 + hash(i, 3) * 0.12));
				double size = (0.62 - out * 0.35) * (0.75 + hash(i, 4) * 0.5);
				g.dot(Shape.NEBULA, q[0], q[1], q[2], size, g.c(out * 1.2 + hash(i, 5) * 0.3, 0.75, 0.25 - out * 0.6), hash(i, 6) * TAU + t * (hash(i, 7) - 0.5) * 0.25);
			}
			// Streams of stars where feathers would lie.
			for (int k = 0; k < 9; k++) {
				double p = k / 8.0, fan = lerp(-1.55, 0.35, p) + Math.sin(t * 1.2 - p * 2) * 0.05, len = 0.56 + 0.26 * Math.sin(p * 2.5);
				double[] root = bend(a, b, c, 0.15 + p * 0.85);
				int n = k;
				Glow.Path feather = s -> to.apply(v(root[0] + Math.cos(fan - s * 0.25) * len * s, root[1] + Math.sin(fan - s * 0.25) * len * s, 0.13));
				g.ribbon(14, false, feather, s -> 0.03 * drop(s), s -> g.c(s, 0.75 * (1 - s), 0.35 + 0.4 * glint(s * 4 - t * 1.6 + n, 8)));
				for (int i = 0; i < 6; i++) {
					double s = (i + hash(i, k)) / 6, tw = 0.5 + 0.5 * Math.sin(t * 2.5 + i * 2 + k * 1.3);
					double[] q = feather.at(s);
					g.dot(i == 5 ? Shape.SPARK : Shape.ORB, q[0] + (hash(k, i) - 0.5) * 0.08, q[1] + (hash(i, k + 3) - 0.5) * 0.08, q[2] - 0.02, i == 5 ? 0.13 + tw * 0.05 : 0.026 + 0.02 * tw, g.c(s, 0.5 + tw * 0.5, 0.65));
				}
			}
			// A constellation along the arm.
			double[] before = null;
			for (int i = 0; i < 6; i++) {
				double[] p = bend(a, b, c, i / 5.0), q = to.apply(v(p[0], p[1] + (i % 2) * 0.07, 0.16));
				if (before != null) link(g, before, q, i);
				g.shine(q[0], q[1], q[2], 0.34, g.c(i / 5.0, 0.5));
				g.dot(Shape.SPARK, q[0], q[1], q[2] - 0.01, 0.23 + 0.05 * Math.sin(t * 2 + i), g.c(i / 5.0, 1, 0.75));
				before = q;
			}
		}
		sparklesBehind(g, 20, mid + 0.2, 0.2, 1.35, 0.7, 0.13);
	}

	// ------------------------------------------------------------------ capes

	/** Cloth hung from the shoulders, swinging out as the wearer moves, with folds and a slow wind in it. */
	private static Glow.Surface cloak(Glow g, double mid, double top, double hem, double length, double off, double phase) {
		if (g.cloth != null) return wavy(g, mid, top, hem, length, off, phase);
		double t = g.t, swing = Math.toRadians(Math.clamp(g.sway, 5, 80)), aside = Math.sin(Math.toRadians(Math.clamp(g.sweep, -30, 30)));
		return (u, s) -> {
			double a = swing * (0.8 + 0.3 * s), wind = Math.pow(s, 0.8);
			double fold = (Math.cos(u * 10 + phase) * 0.03 + Math.sin(s * 5.2 - t * 2.3 + u * 1.3 + phase) * 0.045) * wind;
			double x = u * lerp(top, hem, Math.pow(s, 0.85)) + (Math.sin(t * 1.1 + s * 2 + phase) * 0.025 + aside * 0.6) * s;
			double y = mid + (g.crouched ? 0.21 : 0.15) - length * s * Math.cos(a) - 0.05 * u * u * (1 - s) + fold * Math.sin(a);
			return v(x, y, -((g.crouched ? 0.2 : 0.15) + off + length * s * Math.sin(a) - 0.05 * u * u * (1 - s) + fold * Math.cos(a)));
		};
	}

	/** The same cloth laid along the line the wavy cloaks hang by, so it lifts, ripples and settles as they do. */
	private static Glow.Surface wavy(Glow g, double mid, double top, double hem, double length, double off, double phase) {
		float[][] line = g.cloth;
		int last = line.length - 1;
		double t = g.t, aside = Math.sin(Math.toRadians(Math.clamp(g.sweep, -30, 30))), step = length / last, high = mid + (g.crouched ? 0.21 : 0.15), out = g.crouched ? 0.205 : 0.155;
		return (u, s) -> {
			// Rounded between the line's points, with the way it runs there.
			double at = Math.clamp(s, 0, 1) * last;
			int i = Math.min(last - 1, (int) at);
			double q = at - i;
			float[] a = line[Math.max(0, i - 1)], b = line[i], c = line[i + 1], d = line[Math.min(last, i + 2)];
			double down = curve(a[1], b[1], c[1], d[1], q) * step, back = -curve(a[2], b[2], c[2], d[2], q) * step;
			double dy = c[1] - b[1], dz = b[2] - c[2], l = Math.max(1e-6, Math.hypot(dy, dz));
			// Soft folds down its length, and the middle filling with air like a sail.
			double fold = Math.cos(u * 9 + phase) * 0.022 * Math.pow(s, 0.7) + Math.sin(s * 4.4 - t * 2 + u * 1.8 + phase) * 0.022 * s + (1 - u * u) * 0.05 * s * (0.5 + back) + 0.03 * Math.min(1, s * 5);
			double x = u * lerp(top, hem, Math.pow(s, 0.85)) + (Math.sin(t * 1.1 + s * 2 + phase) * 0.015 + aside * 0.6) * s;
			double z = Math.max(0, back + fold * dy / l) + off - 0.05 * u * u * (1 - s);
			return v(x, high - down + fold * dz / l - 0.05 * u * u * (1 - s), -(out + z));
		};
	}

	private static double curve(double a, double b, double c, double d, double q) {
		return 0.5 * (2 * b + (c - a) * q + (2 * a - 5 * b + 4 * c - d) * q * q + (3 * b - a - 3 * c + d) * q * q * q);
	}

	/** Lines of trim down both sides and along the hem. */
	private static void trim(Glow g, Glow.Surface cloth, double in, double width, double mix) {
		double t = g.t;
		Glow.Path round = s -> {
			double[] p = s < 0.38 ? cloth.at(-1 + in, s / 0.38 * (1 - in * 0.6)) : s < 0.62 ? cloth.at(lerp(-1 + in, 1 - in, (s - 0.38) / 0.24), 1 - in * 0.6) : cloth.at(1 - in, (1 - s) / 0.38 * (1 - in * 0.6));
			return v(p[0], p[1], p[2] - 0.012);
		};
		g.near = 0.05;
		g.ribbon(84, false, round, s -> width, s -> g.c(mix, 0.95, 0.15 + 0.7 * glint(s * 7 - t * 1.6, 16)));
		g.near = 0;
	}

	/** The clasps that hold a cape at the shoulders, with a chain between them. */
	private static void clasps(Glow g, double mid, double mix) {
		g.ribbon(16, false, s -> v(lerp(-0.22, 0.22, s), mid + 0.17 - 0.07 * Math.sin(s * Math.PI), -0.19), s -> 0.02, s -> g.c(mix, 1, 0.2 + 0.3 * glint(s * 40, 2)));
		for (int k = -1; k <= 1; k += 2) {
			g.shine(k * 0.23, mid + 0.17, -0.2, 0.26, g.c(mix, 0.4));
			g.dot(Shape.GEM, k * 0.23, mid + 0.17, -0.21, 0.14, g.c(mix, 1, 0.15));
		}
	}

	static void starcape(Glow g, double mid) {
		double t = g.t;
		Glow.Surface cloth = cloak(g, mid, 0.27, 0.5, 1.28, 0, 0);
		g.cloth(32, 32, cloth, (u, s, light) -> {
			// Deep night with bands of gas drifting through it.
			double x = u * 1.6 + s * 0.8, y = s * 3.2 - t * 0.12;
			double gas = 0.5 + 0.25 * Math.sin(x * 2.1 + Math.sin(y * 1.7 + t * 0.2) * 1.4) + 0.25 * Math.sin(y * 2.3 + Math.sin(x * 2.6 - t * 0.17) * 1.5);
			// The Milky Way runs down the middle of it.
			double way = Math.exp(-Math.pow((u - Math.sin(s * 5 + 0.6) * 0.42) / 0.3, 2)) * (0.45 + 0.55 * gas);
			gas = Math.min(1, Math.pow(gas, 2.2) * 0.75 + way * 0.5);
			return g.c(gas * 0.95, 0.98, -0.86 + gas * 0.85 + (light - 0.7) * 0.35);
		});
		// Stars in it, and constellations stitched in light.
		g.near = 0.05;
		for (int i = 0; i < g.pieces(110); i++) {
			double u = hash(i, 1) * 1.86 - 0.93, s = 0.03 + hash(i, 2) * 0.94, tw = 0.5 + 0.5 * Math.sin(t * (1.5 + hash(i, 3) * 2) + i * 2.1);
			double[] p = cloth.at(u, s);
			boolean big = i % 11 == 0;
			g.dot(big ? Shape.SPARK : Shape.ORB, p[0], p[1], p[2] - 0.022, big ? 0.09 + tw * 0.06 : 0.016 + hash(i, 5) * 0.016, g.c(hash(i, 4), 0.35 + tw * 0.65, 0.75));
		}
		double[][] stars = {{-0.55, 0.42}, {-0.2, 0.33}, {0.1, 0.45}, {0.45, 0.36}, {0.62, 0.58}, {0.28, 0.7}, {-0.1, 0.62}, {-0.45, 0.76}, {-0.6, 0.6}};
		for (int i = 0; i < stars.length; i++) {
			double[] a = cloth.at(stars[i][0], stars[i][1]), b = cloth.at(stars[(i + 1) % stars.length][0], stars[(i + 1) % stars.length][1]);
			link(g, v(a[0], a[1], a[2] - 0.03), v(b[0], b[1], b[2] - 0.03), i);
			g.dot(Shape.SPARK, a[0], a[1], a[2] - 0.035, 0.16 + 0.03 * Math.sin(t * 2 + i), g.c(1, 1, 0.75));
		}
		g.near = 0;
		trim(g, cloth, 0, 0.022, 1);
		trim(g, cloth, 0.07, 0.008, 1);
		double shot = t * 0.33, p = frac(shot) * 2.6;
		if (p < 1.3) {
			double from = hash((int) shot, 7) - 0.8;
			g.ribbon(10, false, s -> {
				double q = Math.clamp(p - s * 0.35, 0, 1);
				double[] a = cloth.at(from + q * 0.9, 0.1 + q * 0.6);
				return v(a[0], a[1], a[2] - 0.04);
			}, s -> 0.03 * drop(s), s -> g.c(1, (1 - s) * Math.clamp((1.3 - p) * 4, 0, 1), 0.7));
		}
		clasps(g, mid, 1);
		sparklesBehind(g, 12, mid - 0.4, 0.3, 0.8, 0.6, 0.12);
	}

	static void auroracape(Glow g, double mid) {
		double t = g.t;
		g.shine(0, mid - 0.4, -0.5, 1.9, g.c(0.4, 0.22));
		// Three curtains of light, one behind the other, brightest where they fold.
		for (int layer = 0; layer < 3; layer++) {
			int k = layer;
			Glow.Surface cloth = cloak(g, mid, 0.26 + layer * 0.02, 0.52 + layer * 0.1, 1.2 + layer * 0.1, 0.03 + layer * 0.05, layer * 2.1);
			g.cloth(38, 16, cloth, (u, s, light) -> {
				double x = u * 9 + Math.sin(t * 0.6 + k * 2) * 2 + Math.sin(s * 2 + t * 0.5) * 0.8;
				double rays = 0.5 + 0.3 * Math.sin(x + t * 0.9) + 0.2 * Math.sin(x * 2.7 - t * 1.4 + k);
				double hang = Math.min(1, s * 6 + 0.35) * Math.pow(1 - s, 0.55) * (1 - Math.pow(Math.abs(u), 6) * 0.7);
				return g.c(s * 0.9 + 0.2 * Math.sin(u * 2 + t * 0.5 + k), hang * (0.22 + rays * 0.75) * (k == 0 ? 1 : 0.7), rays * 0.42 - 0.12);
			});
			g.ribbon(36, false, s -> cloth.at(s * 2 - 1, 0.02), s -> 0.022, s -> g.c(0, 0.9 - k * 0.25, 0.4));
			for (int i = 0; i < 7; i++) {
				double u = (i + 0.5) / 7 * 2 - 1 + Math.sin(t * 0.7 + i * 2 + k) * 0.08, tall = 0.55 + hash(i, k) * 0.35;
				g.ribbon(9, false, s -> {
					double[] p = cloth.at(u, s * tall);
					return v(p[0], p[1], p[2] - 0.012);
				}, s -> 0.02 * drop(s), s -> g.c(s, 0.65 * (1 - s), 0.45));
			}
		}
		Glow.Surface front = cloak(g, mid, 0.3, 0.65, 1.3, 0.16, 0);
		for (int i = 0; i < g.sparkles(34); i++) {
			double at = t * 0.22 + hash(i, 1), p = frac(at);
			double[] q = front.at(hash(i, (int) Math.floor(at)) * 1.9 - 0.95, 1 - p * 0.95);
			g.dot(i % 3 == 0 ? Shape.SPARK : Shape.ORB, q[0], q[1], q[2], (i % 3 == 0 ? 0.12 : 0.035) * Math.sin(p * Math.PI), g.c(1 - p, fade(p), 0.5), t);
		}
		clasps(g, mid, 0);
	}

	static void embercape(Glow g, double mid) {
		double t = g.t, length = 1.22;
		Glow.Surface whole = cloak(g, mid, 0.27, 0.52, length, 0, 1);
		// The hem has burned away unevenly.
		Glow.Surface cloth = (u, s) -> whole.at(u, s * (0.93 + 0.05 * Math.sin(u * 9 + 1) + 0.035 * Math.sin(u * 23)));
		g.shine(0, mid - length + 0.25, -0.5, 1.15, g.c(0.6, 0.42));
		g.cloth(28, 30, cloth, (u, s, light) -> {
			// Charred cloth, with fire creeping up through the cracks.
			double x = u * 4.5 + Math.sin(s * 9) * 0.5, y = s * 8 + Math.sin(u * 7) * 0.5;
			double crack = Math.pow(1 - Math.abs(Math.sin(x + Math.sin(y * 1.3) * 1.1) * Math.sin(y + Math.sin(x * 1.7) * 1.2)), 9);
			double heat = Math.clamp((s - 0.72) * 3.4, 0, 1), pulse = 0.55 + 0.45 * Math.sin(t * 2.2 - s * 6 + u * 2), burn = Math.max(crack * (0.2 + s * 0.8) * pulse, heat * heat);
			return g.c(1 - burn * 0.75, 0.98, burn < 0.04 ? -0.86 + (light - 0.6) * 0.3 : lerp(-0.84, 0.35, burn));
		});
		trim(g, whole, 0.03, 0.014, 0);
		g.ribbon(40, false, s -> cloth.at(s * 2 - 1, 1), s -> 0.03, s -> g.c(0, 0.95, 0.5 + 0.3 * Math.sin(t * 8 + s * 30)));
		for (int layer = 0; layer < 2; layer++) for (int i = 0; i < 15; i++) {
			double u = (i + 0.5 * layer + 0.25) / 15 * 2 - 1, tall = (layer == 0 ? 0.34 : 0.22) * (0.75 + 0.25 * Math.sin(t * 8 + i * 2.4 + layer) + 0.15 * hash(i, 3));
			double[] p = cloth.at(u, 1);
			g.along(Shape.FLAME, p[0], p[1] + tall * 0.24, p[2] - 0.02 - layer * 0.03, Math.sin(t * 4 + i) * 0.2, 1, -0.15, tall, tall * 0.62, g.c(layer == 0 ? 0.85 : 0.15, 0.9, layer == 0 ? 0 : 0.35));
		}
		for (int i = 0; i < g.sparkles(36); i++) {
			double at = t * 0.5 + hash(i, 1), p = frac(at);
			double[] q = whole.at(hash(i, (int) Math.floor(at)) * 2 - 1, 0.95);
			g.dot(Shape.ORB, q[0] + Math.sin(t * 2.5 + i) * 0.08 * p, q[1] + p * (0.7 + hash(i, 2) * 0.6), q[2] - 0.06 - p * 0.15, 0.045 * (1 - p * 0.7), g.c(p, fade(p), 0.5 * (1 - p)));
		}
		clasps(g, mid, 0);
	}

	static void voidshroud(Glow g, double mid) {
		double t = g.t;
		g.shine(0, mid - 0.4, -0.5, 2, g.c(0, 0.25));
		// Torn strips of shadow, each moving on its own, under a short mantle.
		for (int layer = 0; layer < 2; layer++) for (int k = 0; k < 8 - layer; k++) {
			double at = (k + 0.5) / (8 - layer) * 2 - 1, length = (layer == 0 ? 1.34 : 1.02) * (0.84 + 0.2 * hash(k, layer));
			Glow.Surface cloth = cloak(g, mid, 0.27, 0.56 + layer * 0.06, length, layer * 0.06, k * 1.7 + layer);
			double half = 1.25 / (8 - layer);
			int nth = k;
			Glow.Surface strip = (u, s) -> cloth.at(at + (u * half * (s < 0.5 ? 1 : Math.pow(Math.max(0, 1 - (s - 0.5) * 2), 0.65)) + Math.sin(s * 8 + t * 1.6 + nth) * 0.05 * s), s);
			g.cloth(4, 18, strip, (u, s, light) -> g.c(Math.pow(s, 3), 0.95 * (1 - Math.pow(s, 6)), -0.93 + (light - 0.5) * 0.25 + Math.pow(s, 2.5) * 0.65 + 0.35 * Math.pow(Math.abs(u), 6)));
			for (int side = -1; side <= 1; side += 2) {
				int n = side;
				g.ribbon(16, false, s -> strip.at(n, s), s -> 0.01, s -> g.c(s, 0.75 * (1 - s * 0.5), 0.1 + 0.5 * glint(s * 5 - t * 2 + nth, 8)));
			}
		}
		Glow.Surface mantle = cloak(g, mid, 0.31, 0.47, 0.42, 0.11, 0);
		g.cloth(18, 7, (u, s) -> mantle.at(u, s * (0.8 + 0.2 * Math.abs(Math.sin(u * Math.PI * 2.5)))), (u, s, light) -> g.c(s * 0.4, 0.98, -0.85 + (light - 0.5) * 0.4 + Math.pow(s, 4) * 0.5));
		g.ribbon(50, false, s -> {
			double u = s * 2 - 1;
			double[] p = mantle.at(u, 0.8 + 0.2 * Math.abs(Math.sin(u * Math.PI * 2.5)));
			return v(p[0], p[1], p[2] - 0.01);
		}, s -> 0.018, s -> g.c(1, 0.95, 0.2 + 0.5 * glint(s * 6 - t * 2, 8)));
		// Eyes opening in the dark, and closing again.
		Glow.Surface front = cloak(g, mid, 0.27, 0.56, 1.3, 0.16, 0);
		for (int i = 0; i < 7; i++) {
			double at = t * 0.22 + i * 0.37, p = frac(at);
			int turn = (int) Math.floor(at);
			double open = Math.clamp(Math.sin(p * Math.PI) * 2.2, 0, 1) * (glint(p * TAU * 2 + i, 60) > 0.5 ? 0.15 : 1), size = 0.075 + hash(i, 5) * 0.045;
			double[] q = front.at(hash(i, turn) * 1.3 - 0.65, 0.36 + hash(turn, i) * 0.4);
			g.shine(q[0], q[1], q[2], size * 4, g.c(1, 0.5 * open));
			g.plane(Shape.EYE, q[0], q[1], q[2] - 0.02, -size, 0, 0, 0, size * open, 0, g.c(1, Math.min(1, open * 1.5), 0.15));
		}
		for (int i = 0; i < g.sparkles(36); i++) {
			double at = t * 0.3 + hash(i, 1), p = frac(at);
			double[] q = front.at(hash(i, (int) Math.floor(at)) * 2.2 - 1.1, 1 - p);
			g.dot(i % 5 == 0 ? Shape.SPARK : Shape.ORB, q[0] + Math.sin(t * 2 + i) * 0.04, q[1], q[2] - hash(i, 4) * 0.15, (i % 5 == 0 ? 0.12 : 0.04) * Math.sin(p * Math.PI), g.c(hash(i, 3), fade(p), 0.2));
		}
		clasps(g, mid, 1);
	}

	// ------------------------------------------------------------------ the cosmos

	/** A flat disk behind the back, its top leaned {@code tilt} from upright toward the wearer and turned a little aside. */
	private static UnaryOperator<double[]> disk(double mid, double depth, double tilt, double aside) {
		double c = Math.cos(tilt), s = -Math.sin(tilt), ca = Math.cos(aside), sa = Math.sin(aside);
		return p -> {
			double y = p[1] * c - p[2] * s, z = p[1] * s + p[2] * c;
			return v(p[0] * ca - y * sa, mid + p[0] * sa + y * ca, -depth - z);
		};
	}

	static void spiral(Glow g, double mid) {
		double t = g.t, spin = -t * 0.22;
		var to = disk(mid + 0.12, 0.72, 0.5, 0.35);
		g.shine(0, mid + 0.12, -0.72, 2.7, g.c(0.4, 0.2));
		// Gas along two great arms and two faint ones.
		for (int i = 0; i < 64; i++) {
			int arm = i % 4;
			double p = Math.sqrt(hash(i, 1)), a = arm * TAU / 4 - p * 4.6 + spin + (hash(i, 2) - 0.5) * 0.32, r = 0.1 + p * 1.05;
			double[] q = to.apply(v(Math.cos(a) * r, Math.sin(a) * r, (hash(i, 3) - 0.5) * 0.08));
			g.dot(Shape.NEBULA, q[0], q[1], q[2], 0.5 - p * 0.1, g.c(p * 1.1 + (hash(i, 4) - 0.5) * 0.5, (arm % 2 == 0 ? 0.68 : 0.26) * (1.15 - p * 0.4), 0.2 - p * 0.2), hash(i, 5) * TAU + spin);
		}
		for (int arm = 0; arm < 4; arm++) {
			double from = arm * TAU / 4, main = arm % 2 == 0 ? 1 : 0.5;
			g.ribbon(42, false, s -> {
				double a = from - s * 4.6 + spin, r = 0.08 + s * 1.06;
				return to.apply(v(Math.cos(a) * r, Math.sin(a) * r, 0));
			}, s -> 0.13 * main * (1 - s * 0.7), s -> g.c(s, main * 0.8 * (1 - s) * Math.min(1, s * 7 + 0.2), 0.45 - s * 0.4));
		}
		for (int i = 0; i < g.pieces(260); i++) {
			double p = Math.pow(hash(i, 6), 0.6), a = (i % 4) * TAU / 4 - p * 4.6 + spin + (hash(i, 7) - 0.5) * (0.35 + 0.6 * hash(i, 8)), r = 0.06 + p * 1.14, tw = 0.5 + 0.5 * Math.sin(t * 2.6 + i * 1.7);
			double[] q = to.apply(v(Math.cos(a) * r, Math.sin(a) * r, (hash(i, 9) - 0.5) * 0.13 * (1.2 - p)));
			if (i % 17 == 0) g.dot(Shape.SPARK, q[0], q[1], q[2], 0.1 + tw * 0.07, g.c(p, 1, 0.65));
			else g.dot(Shape.ORB, q[0], q[1], q[2], 0.016 + hash(i, 10) * 0.024, g.c(p, 0.45 + tw * 0.5, 0.65 - p * 0.35));
		}
		// The old, bright heart.
		double[] h = to.apply(v(0, 0, 0.03));
		g.shine(h[0], h[1], h[2], 1.05, g.c(0, 0.75, 0.35));
		g.dot(Shape.GLOW, h[0], h[1], h[2] - 0.02, 0.55, g.c(0, 1, 0.75));
		g.dot(Shape.GLOW, h[0], h[1], h[2] - 0.03, 0.26, g.c(0, 1, 1));
		g.dot(Shape.SPARK, h[0], h[1], h[2] - 0.04, 0.62 + 0.04 * Math.sin(t * 2), g.c(0, 0.9, 0.9));
		sparklesBehind(g, 14, mid + 0.1, 0.5, 1.35, 0.7, 0.14);
	}

	static void blackhole(Glow g, double mid) {
		double t = g.t, y = mid + 0.12, depth = 0.98, hole = 0.31;
		var to = disk(y, depth, 1.12, 0.3);
		g.shine(0, y, -depth, 2.6, g.c(0.6, 0.3));
		// Matter spiraling in: hot and white near the edge, brighter on the side coming toward you.
		double[] edges = {0.4, 0.46, 0.55, 0.68, 0.84, 1.02, 1.22};
		for (int b = 0; b + 1 < edges.length; b++) {
			int n = b;
			g.sheet(64, s -> to.apply(v(Math.cos(s * TAU) * edges[n], Math.sin(s * TAU) * edges[n], 0)), s -> to.apply(v(Math.cos(s * TAU) * edges[n + 1], Math.sin(s * TAU) * edges[n + 1], 0)),
					s -> matter(g, edges[n], s * TAU, t), s -> matter(g, edges[n + 1], s * TAU, t));
		}
		for (int i = 0; i < 7; i++) {
			double r = 0.42 + i * 0.12, run = -t * (1.9 - i * 0.2) + i * 2.3;
			int n = i;
			g.ribbon(30, false, s -> to.apply(v(Math.cos(run + s * 3) * (r + s * 0.05), Math.sin(run + s * 3) * (r + s * 0.05), 0.012 * (n % 2 == 0 ? 1 : -1))), s -> 0.03 * drop(s), s -> g.c(n / 7.0, 0.85 * (1 - s), 0.6 - n * 0.06));
		}
		// Light bent over and under it: the far side of the disk, seen around the hole.
		for (int k = 0; k < 4; k++) {
			double r = hole * (1.16 + k * 0.13);
			int n = k;
			g.ribbon(64, true, s -> v(Math.cos(s * TAU) * r, y + Math.sin(s * TAU) * r * (1 + 0.05 * n), -depth - 0.02), s -> 0.05 - n * 0.006, s -> g.c(n / 3.0, (0.95 - n * 0.24) * (0.72 + 0.28 * Math.sin(s * TAU + 0.9)), 0.75 - n * 0.24));
		}
		g.near = 0.4;
		double[][] dark = new double[33][];
		for (int i = 0; i < 33; i++) dark[i] = new double[]{Math.sin(Math.PI * i / 32) * hole, -Math.cos(Math.PI * i / 32) * hole, 0, 1};
		g.lathe(48, dark, p -> v(p[0], y + p[1], -depth + p[2]), (a, b) -> g.c(0, 1, -1));
		g.ribbon(64, true, s -> v(Math.cos(s * TAU) * hole * 1.05, y + Math.sin(s * TAU) * hole * 1.05, -depth - 0.05), s -> 0.02, s -> g.c(0, 1, 0.9));
		g.near = 0;
		// Two thin jets, and stars dragged into streaks.
		for (int side = -1; side <= 1; side += 2) {
			double[] end = to.apply(v(0, 0, side * 1.05)), from = to.apply(v(0, 0, side * 0.3));
			g.ribbon(14, false, s -> v(lerp(from[0], end[0], s), lerp(from[1], end[1], s), lerp(from[2], end[2], s)), s -> 0.045 * (1 - s * 0.5) * (1 + 0.2 * Math.sin(s * 20 - t * 9)), s -> g.c(1 - s, 0.75 * Math.pow(1 - s, 1.3), 0.5));
		}
		for (int i = 0; i < g.sparkles(30); i++) {
			double at = t * 0.28 + hash(i, 1), p = frac(at), a0 = hash(i, (int) Math.floor(at)) * TAU, r0 = 1.35 - p * 0.95, a1 = a0 - p * p * 4;
			g.ribbon(9, false, s -> {
				double r = r0 + s * 0.05, a = a1 + s * 0.34 * (0.4 + p);
				return to.apply(v(Math.cos(a) * r, Math.sin(a) * r, 0.03));
			}, s -> 0.016 * drop(s), s -> g.c(1 - p, fade(p) * (1 - s), 0.55));
		}
		sparklesBehind(g, 12, y, 0.7, 1.35, depth, 0.12);
	}

	private static double[][] scaled(double[][] rings, double by) {
		for (double[] r : rings) {
			r[0] *= by;
			r[1] *= by;
		}
		return rings;
	}

	private static int matter(Glow g, double r, double a, double t) {
		double p = (r - 0.4) / 0.82, swirl = 0.6 + 0.25 * Math.sin(a * 3 + r * 13 + t * 2.6) + 0.15 * Math.sin(a * 7 - r * 21 + t * 4), near = 0.72 + 0.38 * Math.cos(a - 0.5);
		return g.c(p * 1.15, Math.pow(1 - p, 0.9) * swirl * 1.35, (0.85 - p * 1.3) * near);
	}

	static void solar(Glow g, double mid) {
		double t = g.t, y = mid + 0.12;
		var to = disk(y, 0.8, 0.95, 0.28);
		g.shine(0, y, -0.8, 1.5, g.c(0, 0.45));
		// The sun, with flares licking off it.
		for (int i = 0; i < 14; i++) {
			double a = TAU * i / 14 + t * 0.15, tall = 0.17 + 0.05 * Math.sin(t * 3 + i * 2.2);
			g.along(Shape.FLAME, Math.cos(a) * 0.21, y + Math.sin(a) * 0.21, -0.8, Math.cos(a), Math.sin(a), 0, tall, 0.13, g.c(0, 0.75, 0.1));
		}
		g.lathe(24, scaled(ball(1, 0, 1), 0.18), p -> v(p[0], y + p[1], -0.8 + p[2]), (a, b) -> g.c(0, 1, 0.35 + 0.25 * Math.sin(a * 5 + t + b * 14) * Math.cos(b * 22 - t)));
		g.dot(Shape.GLOW, 0, y, -1, 0.62, g.c(0, 0.6, 0.5));
		double[] size = {0.032, 0.048, 0.054, 0.042, 0.105, 0.085, 0.062};
		double[] far = {0.31, 0.42, 0.54, 0.65, 0.87, 1.06, 1.22};
		for (int k = 0; k < 7; k++) {
			double r = far[k], a = t * 1.25 / Math.pow(r * 2.2, 1.5) + k * 2.2, mix = k == 2 || k == 5 || k == 6 ? 1 : k == 3 || k == 0 ? 0.15 : 0.45;
			int n = k;
			double turn = a;
			g.ribbon(60, true, s -> to.apply(v(Math.cos(s * TAU) * r, Math.sin(s * TAU) * r, 0)), s -> 0.006, s -> g.c(mix, 0.32 + 0.6 * Math.pow(1 - frac((turn - s * TAU) / TAU), 4), 0.25));
			double[] p = to.apply(v(Math.cos(a) * r, Math.sin(a) * r, 0));
			g.shine(p[0], p[1], p[2], size[k] * 5.5, g.c(mix, 0.38));
			// Banded, with the lit side toward the sun.
			double lx = -p[0], ly = y - p[1], lz = -0.8 - p[2], l = Math.max(1e-6, Math.sqrt(lx * lx + ly * ly + lz * lz));
			g.lathe(16, scaled(ball(1, mix, 1), size[k]), q -> v(p[0] + q[0], p[1] + q[1], p[2] + q[2]), (b, h) -> {
				double flat = Math.sqrt(Math.max(0, 1 - Math.pow(h / size[n], 2))), lit = (Math.cos(b) * flat * lx + h / size[n] * ly + Math.sin(b) * flat * lz) / l;
				return g.c(Math.clamp(mix + 0.22 * Math.sin(h / size[n] * 9 + n), 0, 1), 1, lit * 0.45 - 0.08 + 0.1 * Math.sin(b * 3 + t + n));
			});
			if (k == 5 || k == 4) for (int ring = 0; ring < (k == 5 ? 3 : 1); ring++) {
				double q = size[k] * (1.5 + ring * 0.3);
				g.ribbon(30, true, s -> v(p[0] + Math.cos(s * TAU) * q, p[1] + Math.sin(s * TAU) * q * 0.4 + Math.cos(s * TAU) * q * 0.25, p[2] + Math.sin(s * TAU) * q * 0.85), s -> n == 5 ? 0.018 : 0.006, s -> g.c(n == 5 ? 0.2 : 0.8, 0.85, 0.35));
			}
			if (k == 2) g.dot(Shape.ORB, p[0] + Math.cos(t * 3) * 0.1, p[1] + Math.sin(t * 3) * 0.05, p[2] + Math.sin(t * 3) * 0.1, 0.045, g.c(1, 1, 0.75));
		}
		// The belt between the small worlds and the giants.
		for (int i = 0; i < g.pieces(70); i++) {
			double a = i * 2.39996 + t * 0.32, r = 0.75 + (hash(i, 1) - 0.5) * 0.07;
			double[] p = to.apply(v(Math.cos(a) * r, Math.sin(a) * r, (hash(i, 2) - 0.5) * 0.03));
			g.dot(Shape.ORB, p[0], p[1], p[2], 0.014 + hash(i, 3) * 0.016, g.c(0.3, 0.75, 0.2));
		}
		// A comet on a long way round, its tail always away from the sun.
		double c = t * 0.55, cx = Math.cos(c) * 1.15 + 0.25, cy = Math.sin(c) * 0.62;
		double[] head = to.apply(v(cx, cy, 0.1));
		double ax = head[0], ay = head[1] - y, al = Math.max(0.2, Math.hypot(ax, ay));
		g.ribbon(12, false, s -> v(head[0] + ax / al * s * 0.4, head[1] + ay / al * s * 0.4, head[2]), s -> 0.05 * (1 - s) + 0.01, s -> g.c(1, 0.85 * Math.pow(1 - s, 1.5), 0.6));
		g.dot(Shape.SPARK, head[0], head[1], head[2] - 0.01, 0.17, g.c(1, 1, 0.8));
		sparklesBehind(g, 18, y, 0.3, 1.35, 0.85, 0.1);
	}
}
