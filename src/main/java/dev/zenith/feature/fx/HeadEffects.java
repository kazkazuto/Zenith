package dev.zenith.feature.fx;

import dev.zenith.feature.fx.GlowAtlas.Shape;

import java.util.function.UnaryOperator;

import static dev.zenith.feature.fx.Effects.*;

/** More pieces for the head. {@code top} is the top of it. */
final class HeadEffects {
	private HeadEffects() {
	}

	static void horns(Glow g, double top) {
		double t = g.t;
		for (int side = -1; side <= 1; side += 2) {
			int k = side;
			// Sweeping out and back from the brow, then hooking up at the tips.
			Glow.Path horn = s -> v(k * (0.17 + 0.25 * Math.sin(s * 2)), top - 0.1 + 0.18 * s + 0.42 * s * s, 0.12 - 0.42 * Math.sin(s * 2.3) + 0.12 * s * s);
			g.tube(64, 10, horn, s -> 0.082 * Math.pow(1 - s, 0.72) * (1 + 0.1 * Math.sin(s * 95)) + 0.002, (s, r, nx, ny, nz) -> {
				double groove = Math.pow(0.5 - 0.5 * Math.sin(s * 95), 7) * 0.8, pulse = 0.5 + 0.5 * Math.sin(t * 2.2 - s * 7);
				double hot = Math.max(groove * (0.25 + 0.75 * pulse) * (1 - s * 0.4), Math.pow(s, 5));
				return hot > 0.14 ? g.c(hot, 1, hot * 0.35 - 0.12) : g.soft(0.08, 1, nx, ny, nz);
			});
			for (int i = 0; i < 6; i++) {
				double[] p = horn.at(0.15 + i * 0.15);
				g.shine(p[0], p[1], p[2], 0.3, g.c(1, 0.16 + 0.12 * Math.sin(t * 2.2 - i)));
			}
			double[] tip = horn.at(1);
			g.shine(tip[0], tip[1], tip[2], 0.34, g.c(1, 0.6));
			g.along(Shape.FLAME, tip[0], tip[1] + 0.06, tip[2], 0, 1, 0, 0.2 + 0.03 * Math.sin(t * 9 + k), 0.13, g.c(1, 0.95, 0.2));
			// A smaller spike behind each.
			g.tube(16, 7, s -> v(k * (0.2 + 0.13 * s), top - 0.16 + 0.12 * s + 0.08 * s * s, -0.08 - 0.2 * s), s -> 0.042 * (1 - s) + 0.001, (s, r, nx, ny, nz) -> s > 0.75 ? g.c(1, 1, 0.1) : g.soft(0.12, 1, nx, ny, nz));
		}
		for (int i = 0; i < g.sparkles(20); i++) {
			double at = t * 0.45 + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			double side = i % 2 == 0 ? 1 : -1;
			g.dot(i % 4 == 0 ? Shape.SPARK : Shape.ORB, side * (0.2 + hash(i, turn) * 0.28) + Math.sin(t * 2 + i) * 0.03, top + hash(turn, i) * 0.3 + p * 0.4, -0.1 + (hash(i, 6) - 0.5) * 0.3, (i % 4 == 0 ? 0.1 : 0.035) * (1 - p * 0.6), g.c(1 - p * 0.4, fade(p), 0.3), t);
		}
	}

	static void thundercloud(Glow g, double top) {
		double t = g.t, y = top + 0.62;
		double at = t * 0.75, age = frac(at);
		int strike = (int) Math.floor(at);
		double flash = age < 0.32 ? (1 - age / 0.32) * (0.65 + 0.35 * Math.sin(age * 100)) : 0;
		// Light inside it first, then heaps of dark cloud, pale on top.
		g.shine(0, y, 0, 1.15, g.c(1, 0.2 + flash * 0.7));
		for (int i = 0; i < 34; i++) {
			double a = i * 2.39996 + t * 0.05, r = Math.sqrt((i + 0.5) / 34) * 0.42, h = (1 - r / 0.46) * 0.24 * hash(i, 3) - 0.03;
			g.dot(i % 3 == 0 ? Shape.NEBULA : Shape.PUFF, Math.cos(a) * r, y + h + Math.sin(t * 0.7 + i) * 0.012, Math.sin(a) * r * 0.8, (i % 3 == 0 ? 0.62 : 0.42) + hash(i, 4) * 0.16,
					g.c(flash * 0.8, 0.92, -0.42 + h * 3.2 + flash * 0.7), (hash(i, 6) - 0.5) * 0.6);
		}
		// One fork of lightning at a time, from the cloud to beside the head.
		if (flash > 0.02) for (int fork = 0; fork < 3; fork++) {
			double from = hash(strike, 1) * TAU + fork * 0.8, size = fork == 0 ? 1 : 0.55;
			double[][] p = new double[8][];
			for (int i = 0; i < 8; i++) {
				double s = i / 7.0, r = 0.12 + s * 0.34;
				p[i] = v(Math.cos(from) * r + (hash(strike * 3 + i, fork) - 0.5) * 0.15, y - 0.06 - s * (fork == 0 ? 1.0 : 0.6), Math.sin(from) * r + (hash(fork, strike * 5 + i) - 0.5) * 0.15);
			}
			g.ribbon(21, false, s -> along(p, s), s -> 0.04 * size * (1.1 - s * 0.6), s -> g.c(1, flash, 0.75));
			if (fork == 0) g.shine(p[7][0], p[7][1], p[7][2], 0.5, g.c(1, flash * 0.8, 0.4));
		}
		for (int i = 0; i < g.pieces(40); i++) {
			double fall = t * (1.5 + hash(i, 8) * 0.5) + hash(i, 1), p = frac(fall);
			int turn = (int) Math.floor(fall);
			double a = hash(i, turn) * TAU, r = Math.sqrt(hash(turn, i)) * 0.45, x = Math.cos(a) * r, z = Math.sin(a) * r * 0.8, low = y - 0.08 - p * 1.15;
			g.ribbon(2, false, s -> v(x, low + s * 0.13, z), s -> 0.009, s -> g.c(1, fade(p) * 0.75 * (1 - s), 0.35));
			if (p > 0.9) g.dot(Shape.RING, x, low, z, 0.1 * (p - 0.88) * 8, g.c(1, 0.4, 0.4));
		}
	}

	static void wizard(Glow g, double top) {
		double t = g.t, y = top - 0.05;
		// The point flops over and sways a little.
		double lean = 0.2 + Math.sin(t * 1.3) * 0.02;
		UnaryOperator<double[]> to = p -> {
			double h = Math.max(0, p[1]), over = Math.pow(h / 0.78, 2.3);
			return v(p[0] + over * lean * 1.1, y + p[1] + p[2] * 0.1 - over * 0.09, p[2] - 0.02 - over * 0.16);
		};
		double[][] cone = new double[17][];
		for (int i = 0; i < 17; i++) {
			double s = i / 16.0;
			cone[i] = new double[]{(0.305 * Math.pow(1 - s, 0.86) + 0.004) * (1 + 0.05 * Math.sin(s * 17) * (1 - s)), s * 0.8, 0.05, 1};
		}
		g.lathe(30, new double[][]{{0.3, -0.01, 0, 1}, {0.44, -0.035, 0, 1}, {0.55, -0.012, 0, 1}, {0.56, 0.0, 0.1, 1}, {0.44, 0.0, 0, 1}, {0.3, 0.02, 0, 1}}, to);
		g.lathe(30, cone, to);
		g.lathe(30, new double[][]{{0.309, 0.015, 1, 1}, {0.311, 0.05, 1, 1}, {0.297, 0.1, 1, 1}}, to);
		g.ribbon(48, true, s -> to.apply(v(Math.cos(s * TAU) * 0.56, -0.006, Math.sin(s * TAU) * 0.56)), s -> 0.02, s -> g.c(1, 0.95, 0.15 + 0.7 * glint(s * TAU - t * 1.4, 18)));
		// The buckle, and stars and moons sewn on.
		double[] buckle = to.apply(v(0, 0.058, 0.318));
		g.plane(Shape.GEM, buckle[0], buckle[1], buckle[2], -0.062, 0, 0, 0, 0.062, 0, g.c(0.7, 1, 0.25));
		for (int i = 0; i < 17; i++) {
			double s = 0.2 + 0.68 * frac(i * 0.618), a = i * 2.39996, r = 0.305 * Math.pow(1 - s, 0.86) + 0.012, tw = 0.5 + 0.5 * Math.sin(t * 2.2 + i * 1.7), size = (i % 3 == 0 ? 0.05 : 0.028) * (1.15 - s * 0.6);
			double[] p = to.apply(v(Math.cos(a) * r, s * 0.8, Math.sin(a) * r));
			g.plane(i % 3 == 0 ? Shape.STAR : Shape.SPARK, p[0], p[1], p[2], -Math.sin(a) * size, 0, Math.cos(a) * size, -Math.cos(a) * size * 0.35, size, -Math.sin(a) * size * 0.35, g.c(1, 0.65 + tw * 0.35, 0.1 + tw * 0.4));
		}
		double[] tip = to.apply(v(0, 0.8, 0));
		double swing = Math.sin(t * 1.9) * 0.05, sx = tip[0] + 0.05 + swing, sy = tip[1] - 0.13;
		g.line(tip, v(sx, sy + 0.05, tip[2]), 0.008, g.c(1, 0.9), g.c(1, 0.9));
		g.shine(sx, sy, tip[2], 0.42, g.c(1, 0.55));
		g.dot(Shape.STAR, sx, sy, tip[2], 0.18, g.c(1, 1, 0.2), swing * 4);
		// Magic spiraling up round it.
		for (int k = 0; k < 2; k++) {
			double from = t * 1.3 + k * Math.PI;
			g.ribbon(34, false, s -> {
				double a = from - s * 5, r = 0.52 - s * 0.32, h = frac(t * 0.1) * 0;
				return v(Math.cos(a) * r + s * s * 0.15, y + 0.05 + s * 0.85 + h, Math.sin(a) * r);
			}, s -> 0.024 * Math.sin(s * Math.PI), s -> g.c(1 - s * 0.4, Math.sin(s * Math.PI) * 0.75, 0.3));
		}
		sparkles(g, 16, 0.35, 0.62, y, y + 0.85, 0.14);
	}

	static void soulfire(Glow g, double top) {
		double t = g.t, y = top - 0.02, r = 0.33;
		g.shine(0, y + 0.15, 0, 1.2, g.c(0.2, 0.32));
		g.ribbon(48, true, ring(r, y, 0), s -> 0.03, s -> g.c(0.6, 0.95, 0.3 + 0.4 * Math.sin(s * TAU * 5 + t * 5)));
		g.ribbon(48, true, ring(r + 0.05, y - 0.015, 0), s -> 0.012, s -> g.c(0, 0.8, 0.1));
		int n = 14;
		for (int layer = 0; layer < 3; layer++) for (int i = 0; i < n; i++) {
			double a = TAU * (i + layer * 0.33) / n + t * 0.25, wave = 0.7 + 0.2 * Math.sin(t * 6.5 + i * 2.6 + layer) + 0.14 * Math.sin(t * 11 + i * 4.1);
			double tall = (i % 2 == 0 ? 0.5 : 0.36) * wave * (1 - layer * 0.27), q = r + 0.012 * layer;
			// Pale and small inside, blue and tall outside.
			g.along(Shape.FLAME, Math.cos(a) * q, y + tall * 0.36, Math.sin(a) * q, Math.sin(t * 3 + i) * 0.12 - Math.cos(a) * 0.12, 1, Math.cos(t * 2.6 + i) * 0.12 - Math.sin(a) * 0.12, tall, tall * 0.55 + 0.03, g.c(layer * 0.5, 0.78, layer * 0.38 - 0.05));
		}
		for (int i = 0; i < 5; i++) {
			// Wisps that break loose and curl upward.
			double p = frac(t * 0.32 + i / 5.0), a0 = i * 2.4 + t * 0.4;
			g.ribbon(14, false, s -> {
				double q = Math.max(0, p - s * 0.25), a = a0 + q * 3.2, b = r - q * 0.18;
				return v(Math.cos(a) * b, y + 0.2 + q * 0.75, Math.sin(a) * b);
			}, s -> 0.045 * drop(s) * (1 - p * 0.5), s -> g.c(0.7 - s * 0.6, fade(p) * (1 - s) * 0.9, 0.45 * (1 - s)));
		}
		for (int i = 0; i < g.sparkles(24); i++) {
			double at = t * 0.65 + hash(i, 1), p = frac(at), a = hash(i, (int) Math.floor(at)) * TAU, q = r * (1 - p * 0.3);
			g.dot(Shape.ORB, Math.cos(a) * q + Math.sin(t * 3 + i) * 0.03, y + 0.1 + p * 0.75, Math.sin(a) * q, 0.04 * (1 - p * 0.7), g.c(1 - p, fade(p), 0.5));
		}
	}

	static void summoning(Glow g, double top) {
		double t = g.t, y = top + 0.52, r = 0.46;
		double[] egg = v(0, y + 0.04 + Math.sin(t * 1.4) * 0.02, 0);
		g.shine(egg[0], egg[1], egg[2], 0.95, g.c(1, 0.5));
		// The egg: nearly black, with light moving in its cracks.
		double[][] shell = new double[11][];
		for (int i = 0; i < 11; i++) {
			double a = Math.PI * i / 10;
			shell[i] = new double[]{Math.sin(a) * 0.125 * (1 + 0.16 * Math.cos(a)), -Math.cos(a) * 0.165, 0, 1};
		}
		double turn = t * 0.8;
		g.lathe(22, shell, p -> v(egg[0] + p[0] * Math.cos(turn) - p[2] * Math.sin(turn), egg[1] + p[1], egg[2] + p[0] * Math.sin(turn) + p[2] * Math.cos(turn)), (a, h) -> {
			double crack = Math.pow(1 - Math.abs(Math.sin(a * 2 + h * 26) * Math.sin(a * 3 - h * 33 + 1)), 10), pulse = 0.55 + 0.45 * Math.sin(t * 2.6);
			double shine = Math.pow(Math.max(0, Math.cos(a + turn - 1.1)), 6) * Math.clamp(0.6 + h * 4, 0, 1);
			return g.c(1, 1, -0.88 + crack * 0.95 * pulse + shine * 0.45);
		});
		// Eight eyes in a frame, waking one after another and feeding the egg.
		for (int i = 0; i < 8; i++) {
			double a = TAU * i / 8 + t * 0.35, x = Math.cos(a) * r, z = Math.sin(a) * r, h = y - 0.14 + Math.sin(t * 1.7 + i * 1.6) * 0.025;
			double awake = Math.clamp(1.3 + 2 * Math.sin(t * 0.8 - i * TAU / 8), 0, 1), seen = glint(t * 0.9 + i * 1.3, 90) > 0.6 ? 0.12 : 1;
			g.shine(x, h, z, 0.36, g.c(0, 0.25 + 0.4 * awake));
			// A small stone frame under each.
			int rim = g.c(0.1, 1, -0.45), stone = g.c(0.1, 1, -0.8);
			for (int k = 0; k < 4; k++) {
				double b = a + Math.PI / 4 + k * Math.PI / 2, c = b + Math.PI / 2;
				g.face(v(x + Math.cos(b) * 0.085, h - 0.075, z + Math.sin(b) * 0.085), v(x + Math.cos(b) * 0.085, h - 0.11, z + Math.sin(b) * 0.085), v(x + Math.cos(c) * 0.085, h - 0.11, z + Math.sin(c) * 0.085), v(x + Math.cos(c) * 0.085, h - 0.075, z + Math.sin(c) * 0.085), rim, stone, stone, rim);
			}
			int lid = g.c(0.1, 1, -0.55);
			g.face(v(x + Math.cos(a + 0.785) * 0.085, h - 0.075, z + Math.sin(a + 0.785) * 0.085), v(x + Math.cos(a + 2.356) * 0.085, h - 0.075, z + Math.sin(a + 2.356) * 0.085), v(x + Math.cos(a + 3.927) * 0.085, h - 0.075, z + Math.sin(a + 3.927) * 0.085), v(x + Math.cos(a + 5.498) * 0.085, h - 0.075, z + Math.sin(a + 5.498) * 0.085), lid, lid, lid, lid);
			g.dot(Shape.EYE, x, h, z, 0.19 * (0.35 + 0.65 * Math.max(seen, 0.6)), g.c(0, 1, awake * 0.2 - 0.12));
			int n = i;
			if (awake > 0.05) g.ribbon(12, false, s -> {
				double q = Math.sin(s * Math.PI);
				return v(lerp(x, egg[0], s) + Math.cos(s * 9 - t * 5 + n) * 0.02 * q, lerp(h, egg[1], s) + 0.07 * q, lerp(z, egg[2], s) + Math.sin(s * 9 - t * 5 + n) * 0.02 * q);
			}, s -> 0.016, s -> g.c(s, awake * (0.35 + 0.65 * glint(s * 4 - t * 3.5 + n, 4)), 0.35));
		}
		g.ribbon(56, true, ring(r, y - 0.2, 0), s -> 0.014, s -> g.c(0, 0.75, 0.4 * glint(s * TAU * 4 - t * 2, 8)));
		for (int i = 0; i < g.sparkles(26); i++) {
			double at = t * 0.5 + hash(i, 1), p = frac(at), a = hash(i, (int) Math.floor(at)) * TAU + p * 2, q = 0.6 * (1 - p) + 0.08;
			g.dot(Shape.ORB, Math.cos(a) * q, y - 0.15 + p * 0.2 + (hash(i, 4) - 0.5) * 0.4 * (1 - p), Math.sin(a) * q, 0.035, g.c(1 - p * 0.3, fade(p), 0.2));
		}
	}

	static void planet(Glow g, double top) {
		double t = g.t, y = top + 0.52 + Math.sin(t * 1.1) * 0.02, r = 0.2;
		double tilt = 0.36, c = Math.cos(tilt), s0 = Math.sin(tilt);
		UnaryOperator<double[]> to = p -> v(p[0] * c - p[1] * s0, y + p[0] * s0 + p[1] * c + p[2] * 0.18, p[2]);
		g.shine(0, y, 0, 1.05, g.c(0.3, 0.42));
		double[][] rings = new double[19][];
		for (int i = 0; i < 19; i++) {
			double a = Math.PI * i / 18;
			rings[i] = new double[]{Math.sin(a) * r, -Math.cos(a) * r, 0, 1};
		}
		// Bands of cloud with a storm in them, lit from one side.
		g.lathe(30, rings, to, (a, h) -> {
			double b = h / r, wave = Math.sin(b * 13 + Math.sin(a * 3 + t * 0.6 + b * 4) * 0.35), flat = Math.sqrt(Math.max(0, 1 - b * b));
			double storm = Math.exp(-(Math.pow((b + 0.32) * 5, 2) + Math.pow(Math.sin((a + t * 0.35) / 2) * 5, 2)));
			double lit = Math.cos(a - 0.7) * flat * 0.7 + b * 0.55;
			return g.c(0.5 + 0.42 * wave - storm * 0.6, 1, lit > 0 ? lit * 0.42 : lit * 0.62);
		});
		// Rings of ice, with gaps, in the planet's shadow behind it.
		double[][] bands = {{0.27, 0.315, 0.75, 0.55}, {0.322, 0.4, 0.3, 0.88}, {0.418, 0.47, 0.9, 0.7}, {0.482, 0.496, 0.4, 0.5}};
		for (double[] b : bands) {
			g.sheet(56, s -> to.apply(ring(b[0], 0, 0).at(s)), s -> to.apply(ring(b[1], 0, 0).at(s)), s -> g.c(b[2], b[3], 0.1 + 0.15 * Math.sin(s * TAU * 5 - t)), s -> g.c(1 - b[2], b[3] * 0.85, 0.25 + 0.4 * glint(s * TAU - t * 0.9, 12)));
			g.ribbon(56, true, s -> to.apply(ring(b[1], 0.001, 0).at(s)), s -> 0.006, s -> g.c(1, 0.85, 0.5));
		}
		for (int i = 0; i < g.pieces(46); i++) {
			double a = i * 2.39996 + t * 0.5, q = 0.28 + hash(i, 1) * 0.23;
			double[] p = to.apply(v(Math.cos(a) * q, (hash(i, 2) - 0.5) * 0.02, Math.sin(a) * q));
			g.dot(Shape.ORB, p[0], p[1], p[2], 0.012 + hash(i, 3) * 0.013, g.c(1, 0.9, 0.6));
		}
		for (int k = 0; k < 2; k++) {
			double a = t * (k == 0 ? 0.8 : -0.55) + k * 2, q = k == 0 ? 0.6 : 0.7, lean = k == 0 ? 0.25 : -0.3;
			int n = k;
			g.ribbon(26, false, s -> v(Math.cos(a - (n == 0 ? s : -s) * 1.5) * q, y + Math.sin(a - (n == 0 ? s : -s) * 1.5) * lean, Math.sin(a - (n == 0 ? s : -s) * 1.5) * q), s -> 0.02 * drop(s), s -> g.c(1, 0.6 * (1 - s), 0.3));
			double[] p = v(Math.cos(a) * q, y + Math.sin(a) * lean, Math.sin(a) * q);
			g.shine(p[0], p[1], p[2], 0.24, g.c(1, 0.4));
			double size = k == 0 ? 0.05 : 0.036;
			g.lathe(14, ball(size, k == 0 ? 1 : 0.2, 1), w -> v(p[0] + w[0], p[1] + w[1], p[2] + w[2]));
		}
		sparkles(g, 14, 0.45, 0.8, y - 0.3, y + 0.35, 0.13);
	}

	/** A flower facing along (nx, ny, nz), five petals round a bright middle. */
	static void flower(Glow g, double x, double y, double z, double nx, double ny, double nz, double size, double turn, double mix, double alpha) {
		double l = Math.max(1e-6, Math.sqrt(nx * nx + ny * ny + nz * nz));
		nx /= l;
		ny /= l;
		nz /= l;
		double ax = nz, ay = 0, az = -nx, m = Math.hypot(ax, az);
		if (m < 1e-3) {
			ax = 1;
			az = 0;
			m = 1;
		}
		ax /= m;
		az /= m;
		double bx = ny * az - nz * ay, by = nz * ax - nx * az, bz = nx * ay - ny * ax;
		for (int i = 0; i < 5; i++) {
			double a = TAU * i / 5 + turn, c = Math.cos(a), s = Math.sin(a), h = size * 0.27, w = size * 0.24, cup = 0.42;
			// Each petal leans up a little, making a cup.
			double dx = ax * c + bx * s + nx * cup, dy = ay * c + by * s + ny * cup, dz = az * c + bz * s + nz * cup;
			double rx = -ax * s + bx * c, ry = -ay * s + by * c, rz = -az * s + bz * c;
			g.plane(Shape.PETAL, x + dx * h, y + dy * h, z + dz * h, rx * w, ry * w, rz * w, dx * h, dy * h, dz * h, g.c(mix, alpha, 0.08 + 0.12 * (i % 2)));
		}
		g.dot(Shape.ORB, x + nx * size * 0.13, y + ny * size * 0.13, z + nz * size * 0.13, size * 0.36, g.c(mix, alpha, 0.72));
	}

	static void blossom(Glow g, double top) {
		double t = g.t, y = top - 0.03, r = 0.345;
		// Two vines twisted into a ring.
		for (int k = 0; k < 2; k++) {
			int n = k;
			g.tube(56, 5, s -> {
				double a = s * TAU, w = a * 9 + n * Math.PI;
				return v(Math.cos(a) * (r + Math.cos(w) * 0.016), y + Math.sin(w) * 0.016, Math.sin(a) * (r + Math.cos(w) * 0.016));
			}, s -> 0.014, (s, q, nx, ny, nz) -> g.soft(1, 1, nx, ny - 0.3, nz));
		}
		for (int i = 0; i < 28; i++) {
			double a = TAU * i / 28 + hash(i, 1) * 0.1, up = i % 3 == 0 ? -0.35 : 0.5, size = 0.055 + hash(i, 2) * 0.025, sway = Math.sin(t * 1.5 + i) * 0.1;
			double dx = Math.cos(a + 0.6 * (i % 2 == 0 ? 1 : -1)), dz = Math.sin(a + 0.6 * (i % 2 == 0 ? 1 : -1));
			g.plane(Shape.LEAF, Math.cos(a) * r + dx * size, y + up * size + sway * 0.02, Math.sin(a) * r + dz * size, -dz * size, 0.02, dx * size, dx * size * 1.25, (up + sway) * size, dz * size * 1.25, g.c(1, 1, -0.12 + 0.2 * hash(i, 3)));
		}
		for (int i = 0; i < 13; i++) {
			double a = TAU * i / 13, big = i % 3 == 0 ? 0.3 : 0.21, open = 0.92 + 0.08 * Math.sin(t * 1.3 + i);
			g.shine(Math.cos(a) * r, y + 0.03, Math.sin(a) * r, big * 1.7, g.c(0, 0.18));
			flower(g, Math.cos(a) * (r + 0.02), y + 0.03 + (i % 2) * 0.012, Math.sin(a) * (r + 0.02), Math.cos(a), 0.85, Math.sin(a), big * open, i, i % 4 == 1 ? 0.12 : 0, 1);
		}
		// Three butterflies looping round it.
		for (int k = 0; k < 3; k++) {
			double a = t * (0.7 + k * 0.12) + k * 2.1, q = 0.52 + Math.sin(t * 1.3 + k) * 0.06, x = Math.cos(a) * q, z = Math.sin(a) * q, h = y + 0.22 + Math.sin(t * 2.1 + k * 2) * 0.1 + k * 0.05;
			double fx = -Math.sin(a), fz = Math.cos(a), flap = 0.25 + 1.05 * Math.abs(Math.sin(t * 8 + k));
			g.shine(x, h, z, 0.26, g.c(k / 2.0, 0.35));
			for (int side = -1; side <= 1; side += 2) for (int half = 0; half < 2; half++) {
				double c = Math.cos(flap) * side, s = Math.sin(flap), size = half == 0 ? 0.075 : 0.052, along = half == 0 ? 0.5 : -0.6;
				double ox = Math.cos(a) * c + fx * along, oy = s, oz = Math.sin(a) * c + fz * along;
				g.plane(Shape.PETAL, x + ox * size, h + oy * size, z + oz * size, fx * size * 0.8, 0, fz * size * 0.8, ox * size, oy * size, oz * size, g.c(k / 2.0, 1, half == 0 ? 0.25 : 0.05));
			}
			g.along(Shape.ORB, x, h, z, fx, 0.1, fz, 0.13, 0.03, g.c(1, 1, -0.7));
		}
		for (int i = 0; i < g.sparkles(14); i++) {
			double at = t * 0.28 + hash(i, 1), p = frac(at);
			int turn = (int) Math.floor(at);
			double a = hash(i, turn) * TAU + p, q = 0.4 + p * 0.22, w = 0.032, tip = t * 2 + i;
			g.plane(Shape.PETAL, Math.cos(a) * q, y - p * 0.85, Math.sin(a) * q, Math.cos(tip) * w, Math.sin(tip * 0.7) * w, Math.sin(tip) * w, -Math.sin(tip) * w, Math.cos(tip * 0.7) * w, Math.cos(tip) * w, g.c(0, fade(p), 0.25));
		}
		sparkles(g, 8, 0.35, 0.6, y, y + 0.35, 0.1);
	}
}
