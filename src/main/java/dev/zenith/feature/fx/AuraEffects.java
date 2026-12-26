package dev.zenith.feature.fx;

import dev.zenith.feature.fx.GlowAtlas.Shape;

import java.util.function.UnaryOperator;

import static dev.zenith.feature.fx.Effects.*;

/** More auras. {@code eye} is how high the wearer's eyes are. */
final class AuraEffects {
	private AuraEffects() {
	}

	/** Which way a path runs at one spot: {place, along it, up, sideways}. */
	private static double[][] frame(Glow.Path path, double s) {
		double[] p = path.at(s), a = path.at(s - 0.004), b = path.at(s + 0.004);
		double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], l = Math.max(1e-9, Math.sqrt(dx * dx + dy * dy + dz * dz));
		dx /= l;
		dy /= l;
		dz /= l;
		double ux = -dy * dx, uy = 1 - dy * dy, uz = -dy * dz, m = Math.max(1e-6, Math.sqrt(ux * ux + uy * uy + uz * uz));
		ux /= m;
		uy /= m;
		uz /= m;
		return new double[][]{p, {dx, dy, dz}, {ux, uy, uz}, {uy * dz - uz * dy, uz * dx - ux * dz, ux * dy - uy * dx}};
	}

	/** From a frame: this far along, up and sideways. */
	private static double[] off(double[][] f, double along, double up, double side) {
		return v(f[0][0] + f[1][0] * along + f[2][0] * up + f[3][0] * side, f[0][1] + f[1][1] * along + f[2][1] * up + f[3][1] * side, f[0][2] + f[1][2] * along + f[2][2] * up + f[3][2] * side);
	}

	static void coil(Glow g, double eye) {
		double t = g.t, turn = t * 0.75;
		// The body winds down from beside the head to the ankles, rippling as it swims.
		Glow.Path body = s -> {
			double a = turn - s * TAU * 1.45, r = 0.84 + 0.05 * Math.sin(s * 12 - t * 2.4);
			return v(Math.cos(a) * r, lerp(eye - 0.02, 0.2, s < 0 ? s : Math.pow(s, 0.92)) + 0.075 * Math.sin(s * 15 - t * 2.8), Math.sin(a) * r);
		};
		Glow.Width thick = s -> 0.016 + 0.1 * Math.pow(Math.sin(Math.PI * Math.pow(Math.clamp(s * 0.93 + 0.07, 0, 1), 0.52)), 0.8) * (1 - s * 0.25);
		// Dark skin above and pale, banded plates below.
		g.tube(150, 12, body, thick, (s, r, nx, ny, nz) -> {
			double belly = Math.clamp((-Math.cos(r * TAU) - 0.35) * 3, 0, 1), plate = Math.pow(0.5 + 0.5 * Math.sin(s * 330), 0.6);
			return shaded(g.soft(belly * 0.85, 1, nx, ny, nz), belly > 0 ? 0.12 * belly - 0.42 * belly * (1 - plate) - 0.3 * (1 - belly) : -0.35);
		});
		for (int i = 0; i < 9; i++) {
			double[] p = body.at(i / 9.0);
			g.shine(p[0], p[1], p[2], 0.46, g.c(0, 0.2));
		}
		// Overlapping scales, row after row, smaller toward the tail. Only the side you can see.
		int rows = g.pieces(92);
		g.near = 0.022;
		for (int i = 0; i < rows; i++) {
			double s = (i + 0.5) / rows, r = thick.at(s), wave = 0.55 * glint(s * 7 - t * 1.8, 20);
			double[][] f = frame(body, s);
			double long1 = 0.031 * (92.0 / rows) * (0.75 + r * 3.2);
			for (int k = 0; k < 9; k++) {
				double q = (k - 4 + (i % 2) * 0.5) * 0.52, c = Math.cos(q), w = Math.sin(q);
				if (Math.abs(q) > 2.1) continue;
				double nx = f[2][0] * c + f[3][0] * w, ny = f[2][1] * c + f[3][1] * w, nz = f[2][2] * c + f[3][2] * w;
				double[] p = v(f[0][0] + nx * r * 1.03, f[0][1] + ny * r * 1.03, f[0][2] + nz * r * 1.03);
				if (g.away(p, nx, ny, nz)) continue;
				double sx = f[3][0] * c - f[2][0] * w, sy = f[3][1] * c - f[2][1] * w, sz = f[3][2] * c - f[2][2] * w, wide = r * 0.31, up = 0.22;
				// Those by the spine and here and there are tipped with the second color.
				double mix = Math.max(0, 0.55 - Math.abs(q)) * 0.8 + (hash(i, k) > 0.86 ? 0.3 : 0);
				g.plane(Shape.SCALE, p[0], p[1], p[2], sx * wide, sy * wide, sz * wide, (f[1][0] + nx * up) * long1, (f[1][1] + ny * up) * long1, (f[1][2] + nz * up) * long1,
						shaded(g.soft(mix, 1, nx, ny, nz), 0.12 + wave));
			}
		}
		g.near = 0;
		// A crest down its back: swept fins, each with a lit edge, standing taller toward the head.
		int fins = g.pieces(62);
		for (int i = 1; i < fins; i++) {
			double s = 0.03 + 0.95 * i / fins, r = thick.at(s), tall = r * (1.05 + 0.35 * (i % 2)) * (1.15 - s * 0.4), sway = Math.sin(s * 26 - t * 3.4) * r * 0.28;
			double[][] f = frame(body, s);
			double[] a = off(f, -0.022, r * 0.9, 0), b = off(f, 0.02, r * 0.9, 0), m = off(f, 0.022, r + tall * 0.55, sway * 0.5), tip = off(f, 0.068, r + tall, sway);
			int root = g.c(0.75, 1, -0.35), high = g.c(1, 1, 0.1), end = g.c(1, 1, 0.55);
			g.face(a, m, tip, b, root, high, end, root);
			g.line(a, m, 0.007, g.c(1, 0.8, 0.2), g.c(1, 1, 0.5));
			g.line(m, tip, 0.006, g.c(1, 1, 0.5), g.c(1, 1, 0.7));
		}
		leg(g, body, thick, 0.17, 0, t);
		leg(g, body, thick, 0.5, 2.2, t);
		dragonHead(g, body, t);
		// The tail ends in long, waving hair.
		double[][] last = frame(body, 0.985);
		for (int i = 0; i < 9; i++) {
			double spread = (i - 4) / 4.0, long1 = 0.34 - Math.abs(spread) * 0.12;
			int n = i;
			g.ribbon(12, false, s -> off(last, s * long1, spread * 0.13 * Math.sin(s * 2.2) + 0.03 * Math.sin(s * 5 - t * 4 + n * 0.5) * s, 0.035 * Math.sin(s * 4 - t * 3 + n) * s), s -> 0.05 * (1 - s) * Math.min(1, s * 6 + 0.4), s -> g.c(1 - s * 0.35 * (n % 2), 0.95 * (1 - s * 0.6), 0.1 + 0.25 * (n % 2)));
		}
		for (int i = 0; i < g.sparkles(26); i++) {
			double p = frac(hash(i, 1) + t * 0.35), s = hash(i, 2);
			double[] q = body.at(s);
			g.dot(i % 3 == 0 ? Shape.SPARK : Shape.ORB, q[0] * (1.05 + p * 0.15), q[1] + p * 0.18, q[2] * (1.05 + p * 0.15), (i % 3 == 0 ? 0.11 : 0.035) * Math.sin(p * Math.PI), g.c(hash(i, 3), fade(p), 0.4), t);
		}
	}

	/** A pair of legs, paddling as it swims, each with four hooked claws and a tuft at the elbow. */
	private static void leg(Glow g, Glow.Path body, Glow.Width thick, double s0, double phase, double t) {
		double[][] f = frame(body, s0);
		double r = thick.at(s0);
		for (int side = -1; side <= 1; side += 2) {
			int k = side;
			double swing = Math.sin(t * 2.6 + phase + side * 0.8) * 0.035;
			double[] hip = off(f, 0, -r * 0.35, k * r * 0.7), knee = off(f, 0.09 + swing, -r * 0.7, k * (r + 0.075)), foot = off(f, -0.045 + swing * 1.8, -r - 0.115, k * (r + 0.06));
			Glow.Path limb = s -> s < 0.5 ? mixed(hip, knee, s * 2) : mixed(knee, foot, s * 2 - 1);
			g.tube(12, 8, limb, s -> 0.047 * (1 - s) + 0.021 + 0.012 * Math.sin(s * Math.PI * 2), (s, q, nx, ny, nz) -> shaded(g.soft(0.05, 1, nx, ny, nz), 0.14 * Math.sin(s * 60 + Math.round(q * 8) % 2 * Math.PI) - 0.08));
			g.tube(5, 7, s -> mixed(foot, off(f, -0.075 + swing * 1.8, -r - 0.125, k * (r + 0.06)), s), s -> 0.03 * Math.sin(Math.PI * (0.25 + s * 0.6)), (s, q, nx, ny, nz) -> g.soft(0.1, 1, nx, ny, nz));
			for (int c = 0; c < 4; c++) {
				double fan = c == 3 ? 0 : (c - 1) * 0.042, ahead = c == 3 ? 0.055 : -0.085;
				g.tube(7, 5, s -> off(f, -0.06 * (ahead < 0 ? 1 : 0.6) + swing * 1.8 + ahead * s, -r - 0.12 - 0.045 * s * s + 0.02 * Math.sin(s * Math.PI), k * (r + 0.06) + fan * (0.4 + s)), s -> 0.014 * (1 - Math.pow(s, 1.6)) + 0.001, (s, q, nx, ny, nz) -> s > 0.5 ? g.soft(1, 1, nx, ny, nz) : g.soft(0.1, 1, nx, ny, nz));
			}
			for (int c = 0; c < 4; c++) {
				int n = c;
				g.ribbon(8, false, s -> v(knee[0] + f[1][0] * 0.14 * s, knee[1] + f[1][1] * 0.14 * s + (n - 1.5) * 0.035 * s + 0.015 * Math.sin(s * 5 - t * 4 + n), knee[2] + f[1][2] * 0.14 * s), s -> 0.028 * (1 - s), s -> g.c(1, 0.9 * (1 - s * 0.6), 0.15));
			}
		}
	}

	private static double[] mixed(double[] a, double[] b, double s) {
		return v(lerp(a[0], b[0], s), lerp(a[1], b[1], s), lerp(a[2], b[2], s));
	}

	/** The upper head from the back of the skull (0) to the tip of the nose (1): half its width, its top and its underside. */
	private static final double[][] MUZZLE = {{0.058, 0.098, -0.02}, {0.082, 0.124, -0.03}, {0.088, 0.125, -0.031}, {0.08, 0.108, -0.026}, {0.063, 0.084, -0.02}, {0.054, 0.07, -0.016}, {0.051, 0.064, -0.015}, {0.055, 0.069, -0.016}, {0.059, 0.073, -0.016}, {0.056, 0.07, -0.013}, {0.05, 0.064, -0.01}};

	/** A spot on it: {@code round} is the way round from the top, in radians, and {@code out} how far out from its middle. */
	private static double[] muzzle(double s, double round, double out) {
		double at = Math.clamp(s, 0, 1) * (MUZZLE.length - 1);
		int i = Math.min(MUZZLE.length - 2, (int) at);
		double q = at - i, side = Math.abs(round);
		double[] a = MUZZLE[Math.max(0, i - 1)], b = MUZZLE[i], c = MUZZLE[i + 1], d = MUZZLE[Math.min(MUZZLE.length - 1, i + 2)], k = new double[3];
		for (int n = 0; n < 3; n++) k[n] = 0.5 * (2 * b[n] + (c[n] - a[n]) * q + (2 * a[n] - 5 * b[n] + 4 * c[n] - d[n]) * q * q + (3 * b[n] - a[n] - 3 * c[n] + d[n]) * q * q * q);
		// Rounded off at the tip, with a swelling over each nostril and a low ridge down the middle.
		double end = s < 0.86 ? 1 : Math.sqrt(Math.max(0, 1 - Math.pow((s - 0.86) / 0.14, 2)));
		double swell = 1 + 0.2 * Math.exp(-Math.pow((s - 0.885) / 0.05, 2) - Math.pow((side - 0.8) / 0.4, 2)) + 0.05 * Math.exp(-Math.pow(side / 0.3, 2)) * Math.sin(Math.PI * s);
		double middle = (k[1] + k[2]) / 2, half = (k[1] - k[2]) / 2, c1 = Math.cos(round), s1 = Math.sin(round);
		// A little squarer than an oval.
		double square = 1 + 0.07 * Math.pow(Math.sin(2 * round), 2), r = end * swell * square * out;
		return v(k[0] * s1 * r, middle + half * c1 * r, -0.07 + s * 0.37);
	}

	private static void skull(Glow g, UnaryOperator<double[]> head) {
		int along = g.pieces(34), tip = g.pieces(10), n = along + tip, around = Math.max(14, g.pieces(28));
		double[][][] p = new double[n + 1][around + 1][];
		int[][] k = new int[n + 1][around + 1];
		double[] at = new double[n + 1];
		// Rows closer together round the nose, so it curves shut smoothly.
		for (int i = 0; i <= n; i++) at[i] = i <= along ? 0.86 * i / along : 0.86 + 0.14 * Math.sin(Math.PI / 2 * (i - along) / tip);
		for (int i = 0; i <= n; i++) for (int j = 0; j <= around; j++) p[i][j] = head.apply(muzzle(at[i], TAU * j / around - Math.PI, 1));
		for (int i = 0; i <= n; i++) for (int j = 0; j <= around; j++) {
			double round = TAU * j / around - Math.PI, side = Math.abs(round), s = at[i];
			double[] a = p[Math.max(0, i - 1)][j], b = p[Math.min(n, i + 1)][j], c = p[Math.min(i, n - 1)][j == 0 ? around - 1 : j - 1], d = p[Math.min(i, n - 1)][j == around ? 1 : j + 1];
			double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], wx = d[0] - c[0], wy = d[1] - c[1], wz = d[2] - c[2];
			double nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
			double[] in = head.apply(v(0, 0.03, -0.07 + Math.min(s, 0.9) * 0.37));
			if (nx * (p[i][j][0] - in[0]) + ny * (p[i][j][1] - in[1]) + nz * (p[i][j][2] - in[2]) < 0) {
				nx = -nx;
				ny = -ny;
				nz = -nz;
			}
			// Scales fading out toward a smooth nose, creases behind it, and dark nostrils.
			double scales = 0.1 * Math.sin(s * 70 + (j % 2) * Math.PI) * Math.clamp((0.72 - s) * 3, 0, 1) * (side < 2 ? 1 : 0);
			double crease = side < 1.5 ? 0.14 * Math.pow(Math.max(0, Math.sin(s * 95)), 4) * Math.exp(-Math.pow((s - 0.7) / 0.08, 2)) : 0;
			double nostril = Math.exp(-Math.pow((s - 0.945) / 0.028, 2) - Math.pow((side - 0.88) / 0.27, 2));
			k[i][j] = shaded(g.soft(0, 1, nx, ny, nz), Math.max(-0.92, scales - crease - 0.04 - 1.1 * nostril));
		}
		for (int i = 0; i < n; i++) for (int j = 0; j < around; j++)
			g.face(p[i][j], p[i + 1][j], p[i + 1][j + 1], p[i][j + 1], k[i][j], k[i + 1][j], k[i + 1][j + 1], k[i][j + 1]);
	}

	/** The head, looking where it's going, with antlers, brows, teeth, whiskers, beard and mane, and the pearl it follows. */
	private static void dragonHead(Glow g, Glow.Path body, double t) {
		double big = 1.32;
		double[] at = body.at(0), behind = body.at(0.02);
		double fx = at[0] - behind[0], fy = (at[1] - behind[1]) * 0.6, fz = at[2] - behind[2], l = Math.sqrt(fx * fx + fy * fy + fz * fz), ax = fx / l, ay = fy / l, az = fz / l;
		double om = Math.max(1e-6, Math.hypot(az, ax)), rx = az / om, rz = -ax / om;
		double ux0 = -rz * ay, uy0 = rz * ax - rx * az, uz0 = rx * ay, flip = uy0 < 0 ? -1 : 1, ux = ux0 * flip, uy = uy0 * flip, uz = uz0 * flip;
		UnaryOperator<double[]> head = p -> v(at[0] + (rx * p[0] + ux * p[1] + ax * p[2]) * big, at[1] + (uy * p[1] + ay * p[2]) * big, at[2] + (rz * p[0] + uz * p[1] + az * p[2]) * big);
		double open = 0.05 + 0.022 * Math.sin(t * 1.7);
		Glow.TubeTint hide = (s, r, nx, ny, nz) -> shaded(g.soft(0, 1, nx, ny, nz), 0.13 * Math.sin(s * 62 + Math.round(r * 12) % 2 * Math.PI) * (1 - s * 0.7) - 0.05);
		Glow.TubeTint gold = (s, r, nx, ny, nz) -> g.soft(1, 1, nx, ny, nz);
		Glow.TubeTint bone = (s, r, nx, ny, nz) -> shaded(g.soft(1, 1, nx, ny, nz), 0.55);
		// Skull, muzzle and a full round nose in one skin, then the lower jaw hanging open with a dark mouth between.
		skull(g, head);
		g.tube(22, 11, s -> head.apply(v(0, -0.03 - open * s, 0.0 + s * 0.272)), s -> big * (0.046 * (1 - s * 0.42) * Math.sqrt(Math.max(0, 1 - Math.pow(Math.max(0, (s - 0.8) / 0.2), 2)))), (s, r, nx, ny, nz) -> g.soft(Math.cos(r * TAU) < 0 ? 0.7 : 0.05, 1, nx, ny, nz));
		int gum = g.c(0, 1, -0.88);
		for (int side = -1; side <= 1; side += 2) {
			int k = side;
			g.face(head.apply(v(k * 0.036, 0.0, 0.03)), head.apply(v(k * 0.036, 0.004, 0.265)), head.apply(v(k * 0.024, -0.02 - open, 0.245)), head.apply(v(k * 0.034, -0.03, 0.03)), gum, gum, gum, gum);
			// Lips and brows.
			g.tube(18, 6, s -> head.apply(muzzle(0.27 + 0.655 * s, k * (1.95 - 0.12 * Math.sin(s * Math.PI)), 1.03)), s -> 0.011 * big * Math.sin(Math.PI * (0.12 + s * 0.78)), gold);
			g.tube(10, 6, s -> head.apply(v(k * (0.052 + 0.026 * Math.sin(s * 2.6)), 0.112 - 0.02 * s, -0.02 + 0.15 * s)), s -> 0.02 * big * Math.sin(Math.PI * (0.12 + s * 0.8)), gold);
			// Teeth: a long fang in front, smaller behind, and a few from below.
			for (int i = 0; i < 5; i++) {
				double z = 0.245 - i * 0.04, long1 = i == 0 ? 0.052 : 0.026 - i * 0.002;
				g.tube(4, 5, s -> {
					double[] root = muzzle((z + 0.07) / 0.37, k * 2.15, 0.94);
					return head.apply(v(root[0], root[1] - long1 * s, root[2] + 0.006 * s));
				}, s -> (long1 > 0.05 ? 0.0105 : 0.008) * big * (1 - s) + 0.0006, bone);
				if (i < 4) g.tube(4, 5, s -> head.apply(v(k * (0.017 + (0.25 - z) * 0.1), -0.016 - open * (z / 0.25) + 0.026 * s, z - 0.02)), s -> 0.007 * big * (1 - s) + 0.0006, bone);
			}
			// Antlers with two tines each.
			Glow.Path antler = s -> head.apply(v(k * (0.042 + 0.075 * s + 0.02 * Math.sin(s * 5)), 0.092 + 0.19 * s, -0.02 - 0.2 * s - 0.05 * Math.sin(s * 3)));
			g.tube(18, 7, antler, s -> 0.018 * big * (1 - s * 0.85) * (1 + 0.1 * Math.sin(s * 50)), gold);
			for (int i = 0; i < 2; i++) {
				double from = 0.36 + i * 0.3;
				int n = i;
				g.tube(8, 5, s -> {
					double[] p = antler.at(from);
					return v(p[0] + (ux * 0.085 + ax * 0.06 * (n == 0 ? 1 : -0.3) + rx * k * 0.03) * s * big, p[1] + (uy * 0.085 + ay * 0.06) * s * big, p[2] + (uz * 0.085 + az * 0.06 * (n == 0 ? 1 : -0.3) + rz * k * 0.03) * s * big);
				}, s -> 0.012 * big * (1 - s) + 0.001, gold);
			}
			// Ears and cheek fins.
			for (int i = 0; i < 4; i++) {
				double up = 0.09 - i * 0.04, reach = 0.075 - i * 0.006, wag = 0.012 * Math.sin(t * 2.3 + i);
				double[] p = head.apply(v(k * (0.085 + reach * 0.45), up + 0.015 - i * 0.012 + wag, -0.05 - reach * 0.55)), root = head.apply(v(k * 0.07, up, -0.03)), high = head.apply(v(k * 0.07, up + 0.03, -0.03));
				g.plane(Shape.LEAF, p[0], p[1], p[2], (high[0] - root[0]) * 1.1, (high[1] - root[1]) * 1.1, (high[2] - root[2]) * 1.1, (p[0] - root[0]) * 1.2, (p[1] - root[1]) * 1.2, (p[2] - root[2]) * 1.2, g.c(i == 0 ? 0.2 : 1, 1, 0.12));
			}
			// Eyes, slit like a cat's, burning under the brow.
			double[] e = head.apply(v(k * 0.083, 0.07, 0.075)), e2 = head.apply(v(k * 0.083, 0.07, 0.103)), e3 = head.apply(v(k * 0.079, 0.094, 0.075));
			if (!g.away(e, rx * k + ax * 0.3, 0, rz * k + az * 0.3)) {
				g.near = 0.03;
				g.shine(e[0], e[1], e[2], 0.24, g.c(1, 0.75));
				g.plane(Shape.EYE, e[0], e[1], e[2], (e2[0] - e[0]) * 1.25, (e2[1] - e[1]) * 1.25, (e2[2] - e[2]) * 1.25, (e3[0] - e[0]) * 1.25, (e3[1] - e[1]) * 1.25, (e3[2] - e[2]) * 1.25, g.c(1, 1, 0.35));
				g.near = 0;
			}
			// Two long whiskers, and a mane in layers.
			g.halo = 0.3;
			for (int i = 0; i < 2; i++) {
				int n = i;
				g.ribbon(24, false, s -> head.apply(v(k * (0.057 + (0.2 - n * 0.06) * Math.sin(s * 1.7)), 0.035 - n * 0.03 + (0.06 + 0.03 * n) * Math.sin(s * 6 - t * 3 + n * 1.4) * s + 0.05 * Math.sin(s * Math.PI), 0.225 + 0.07 * Math.sin(s * 3) - 0.62 * s * s)), s -> 0.02 * (1 - s) + 0.003, s -> g.c(1, 0.98 * (1 - s * 0.5), 0.3));
			}
			g.halo = 1;
			for (int layer = 0; layer < 2; layer++) for (int i = 0; i < 8; i++) {
				int n = i, m = layer;
				double long1 = (0.25 + 0.05 * Math.sin(i * 2.1)) * (layer == 0 ? 1.15 : 0.8);
				g.ribbon(11, false, s -> head.apply(v(k * (0.05 + 0.03 * m + 0.075 * Math.sin(s * 1.9)), 0.1 - n * 0.026 + 0.045 * Math.sin(s * 4.5 - t * 3.4 + n * 0.8) * s, -0.045 - long1 * s)), s -> 0.046 * (1 - s) * Math.min(1, s * 5 + 0.5), s -> g.c(1 - 0.35 * ((n + m) % 2), 0.96 * (1 - s * 0.6), (m == 0 ? -0.15 : 0.2) + 0.15 * (n % 2)));
			}
		}
		for (int i = 0; i < 7; i++) {
			// A crest between the antlers, and a beard under the chin.
			double spread = (i - 3) / 3.0;
			int n = i;
			g.ribbon(10, false, s -> head.apply(v(spread * 0.045 * (1 + s), 0.105 + 0.075 * Math.sin(s * 2.2) + 0.02 * Math.sin(s * 5 - t * 3.6 + n) * s, -0.02 - 0.3 * s)), s -> 0.045 * (1 - s) * Math.min(1, s * 5 + 0.5), s -> g.c(1, 0.96 * (1 - s * 0.6), 0.05 + 0.2 * (n % 2)));
			g.ribbon(9, false, s -> head.apply(v(spread * 0.03 * (1 + s), -0.05 - open * 0.6 - 0.13 * s, 0.13 - 0.12 * s * s + 0.03 * Math.sin(s * 5 - t * 3 + n) * s - Math.abs(spread) * 0.04)), s -> 0.032 * (1 - s), s -> g.c(1, 0.95 * (1 - s * 0.6), 0.1 + 0.2 * (n % 2)));
		}
		g.ribbon(12, false, s -> head.apply(v(0.012 * Math.sin(s * 5 - t * 4), -0.022 - open * 0.7 * s + 0.03 * s * s, 0.06 + 0.27 * s)), s -> 0.026 * (1 - s * 0.7), s -> g.own(0xFF4A5E, 0.95, 0.05));
		// Its pearl, wrapped in slow fire.
		double[] pearl = head.apply(v(0, 0.02 + 0.02 * Math.sin(t * 2), 0.47));
		g.shine(pearl[0], pearl[1], pearl[2], 0.6, g.c(1, 0.65));
		for (int i = 0; i < 6; i++) {
			double a = TAU * i / 6 + t * 1.4, c = Math.cos(a) * 0.07, s = Math.sin(a) * 0.07;
			g.along(Shape.FLAME, pearl[0] + rx * c, pearl[1] + s + 0.02, pearl[2] + rz * c, rx * c, s + 0.05, rz * c, 0.15 + 0.02 * Math.sin(t * 7 + i), 0.09, g.c(1, 0.7, 0.05));
		}
		g.lathe(18, ball(0.062, 1, 1), p -> v(pearl[0] + p[0], pearl[1] + p[1], pearl[2] + p[2]), (a, h) -> g.c(1, 1, 0.45 + 0.35 * Math.sin(a * 2 + h * 40 + t * 2)));
	}

	private static int shaded(int argb, double by) {
		int out = argb & 0xFF000000;
		for (int shift = 0; shift <= 16; shift += 8) {
			double c = argb >> shift & 255;
			out |= (int) Math.clamp(by < 0 ? c * (1 + by) : c + (255 - c) * by, 0, 255) << shift;
		}
		return out;
	}

	/** A tumbling lump of rock, the same lump every time for the same number. */
	private static void rock(Glow g, int which, double x, double y, double z, double size, double turn, double mix, double heat) {
		rock(g, which, x, y, z, size, turn, heat, (nx, ny, nz) -> g.soft(mix, 1, nx, ny, nz));
	}

	/** The same in one plain color. */
	static void stone(Glow g, int which, double x, double y, double z, double size, double turn, int rgb) {
		rock(g, which, x, y, z, size, turn, 0, (nx, ny, nz) -> {
			double l = Math.max(1e-9, Math.sqrt(nx * nx + ny * ny + nz * nz)), d = (nx * 0.35 + ny * 0.8 - nz * 0.48) / l;
			return g.own(rgb, 1, d * 0.42 - 0.12);
		});
	}

	private interface Skin {
		int at(double nx, double ny, double nz);
	}

	private static void rock(Glow g, int which, double x, double y, double z, double size, double turn, double heat, Skin skin) {
		int across = 7, down = 5;
		double ct = Math.cos(turn), st = Math.sin(turn), cp = Math.cos(turn * 0.7 + which), sp = Math.sin(turn * 0.7 + which);
		double[][][] p = new double[down + 1][across][];
		for (int j = 0; j <= down; j++) for (int i = 0; i < across; i++) {
			double b = Math.PI * j / down, a = TAU * (i + (j % 2) * 0.5) / across, r = size * (0.72 + 0.5 * hash(which * 31 + (j == 0 || j == down ? 0 : i), j));
			double px = Math.sin(b) * Math.cos(a) * r * 1.2, py = Math.cos(b) * r, pz = Math.sin(b) * Math.sin(a) * r, qx = px * ct - pz * st, qz = px * st + pz * ct;
			p[j][i] = v(x + qx, y + py * cp - qz * sp, z + py * sp + qz * cp);
		}
		for (int j = 0; j < down; j++) for (int i = 0; i < across; i++) {
			int k = (i + 1) % across;
			double[] a = p[j][i], b = p[j + 1][i], c = p[j + 1][k], d = p[j][k];
			double ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2], wx = d[0] - b[0], wy = d[1] - b[1], wz = d[2] - b[2], nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
			double mx = a[0] + c[0] - 2 * x, my = a[1] + c[1] - 2 * y, mz = a[2] + c[2] - 2 * z;
			if (nx * mx + ny * my + nz * mz < 0) {
				nx = -nx;
				ny = -ny;
				nz = -nz;
			}
			// Some faces glow from within.
			boolean hot = hash(which + i * 7, j + 3) < heat;
			int color = hot ? g.c(1, 1, 0.15 + 0.2 * Math.sin(g.t * 2 + which + i)) : shaded(skin.at(nx, ny, nz), -0.18);
			g.face(a, b, c, d, color, color, color, color);
		}
	}

	static void asteroids(Glow g, double eye) {
		double t = g.t, h = eye * 0.6;
		UnaryOperator<double[]> belt = p -> v(p[0], h + p[1] + p[0] * 0.2 + p[2] * 0.14, p[2]);
		for (int k = 0; k < 4; k++) {
			double r = 0.8 + k * 0.1;
			int n = k;
			g.ribbon(60, true, s -> belt.apply(ring(r, 0, 0).at(s)), s -> 0.006, s -> g.c(n / 3.0, 0.22 + 0.6 * glint(s * TAU - t * (1.4 - n * 0.2) + n, 6), 0.25));
		}
		for (int i = 0; i < 40; i++) {
			double r = 0.8 + hash(i, 1) * 0.32, a = i * 2.39996 + t * 0.62 / r, size = i % 5 == 0 ? 0.085 + hash(i, 2) * 0.03 : 0.034 + hash(i, 2) * 0.036;
			double[] p = belt.apply(v(Math.cos(a) * r, (hash(i, 3) - 0.5) * 0.2, Math.sin(a) * r));
			if (i % 5 == 0) g.shine(p[0], p[1], p[2], size * 4.5, g.c(1, 0.38));
			rock(g, i, p[0], p[1], p[2], size, t * (0.5 + hash(i, 4)) + i, 0, i % 5 == 0 ? 0.24 : 0.05);
		}
		for (int i = 0; i < g.pieces(120); i++) {
			double r = 0.74 + hash(i, 5) * 0.44, a = i * 2.39996 + t * 0.7 / r, tw = 0.5 + 0.5 * Math.sin(t * 2 + i * 1.9);
			double[] p = belt.apply(v(Math.cos(a) * r, (hash(i, 6) - 0.5) * 0.13, Math.sin(a) * r));
			g.dot(Shape.ORB, p[0], p[1], p[2], 0.012 + hash(i, 7) * 0.016, g.c(hash(i, 8), 0.35 + tw * 0.5, 0.3));
		}
		for (int i = 0; i < 12; i++) {
			double a = i * TAU / 12 + t * 0.5;
			double[] p = belt.apply(v(Math.cos(a) * 0.95, 0, Math.sin(a) * 0.95));
			g.dot(Shape.NEBULA, p[0], p[1], p[2], 0.5, g.c(hash(i, 9), 0.3), i * 1.7);
		}
		// Two comets crossing over the belt.
		for (int k = 0; k < 2; k++) {
			double a = t * 1.5 + k * Math.PI, side = k == 0 ? 1 : -1;
			Glow.Path path = s -> v(Math.cos(a - s) * 1.02, h + Math.sin(a - s) * 0.55 * side, Math.sin(a - s) * 1.02);
			g.ribbon(28, false, s -> path.at(s * 1.3), s -> 0.08 * Math.pow(1 - s, 1.5) + 0.003, s -> g.c(1, Math.pow(1 - s, 1.3), 0.6 * (1 - s)));
			double[] p = path.at(0);
			g.shine(p[0], p[1], p[2], 0.5, g.c(1, 0.65));
			rock(g, 90 + k, p[0], p[1], p[2], 0.05, t * 3, 0.3, 0.6);
		}
		sparkles(g, 10, 0.7, 1.1, h - 0.3, h + 0.4, 0.12);
	}

	static void petals(Glow g, double eye) {
		double t = g.t, tall = eye + 0.45;
		// Wind you can see, and the petals it carries.
		for (int k = 0; k < 4; k++) {
			double from = t * 1.15 + k * TAU / 4;
			int n = k;
			g.ribbon(46, false, s -> {
				double a = from + s * 4.4, r = 0.72 + 0.16 * Math.sin(s * 5 + n);
				return v(Math.cos(a) * r, 0.1 + s * tall * 0.95 + 0.05 * Math.sin(s * 9 + n), Math.sin(a) * r);
			}, s -> 0.03 * Math.sin(s * Math.PI), s -> g.c(1, Math.sin(s * Math.PI) * 0.24, 0.35));
		}
		for (int i = 0; i < g.pieces(92); i++) {
			double at = t * (0.09 + hash(i, 1) * 0.06) + hash(i, 2), p = frac(at), a = hash(i, 3) * TAU + t * (0.75 + hash(i, 4) * 0.4), r = 0.6 + hash(i, 5) * 0.48 + 0.06 * Math.sin(t + i);
			double y = 0.05 + (1 - p) * tall + 0.05 * Math.sin(t * 1.7 + i * 2), size = 0.048 + hash(i, 6) * 0.036, roll = t * (1 + hash(i, 7) * 1.6) + i * 2.1, tip = Math.sin(t * 1.4 + i) * 0.9;
			double c = Math.cos(roll), s = Math.sin(roll), ct = Math.cos(tip), st = Math.sin(tip);
			g.plane(Shape.PETAL, Math.cos(a) * r, y, Math.sin(a) * r, c * size, 0, s * size, -s * st * size, ct * size, c * st * size, g.c(hash(i, 8) * 0.9, fade(p), 0.1 * Math.abs(c)));
		}
		for (int i = 0; i < 9; i++) {
			double at = t * 0.07 + i / 9.0, p = frac(at), a = i * 2.4 + t * 0.6, r = 0.84 + 0.1 * Math.sin(t * 0.8 + i), y = 0.15 + (1 - p) * (tall - 0.2);
			g.shine(Math.cos(a) * r, y, Math.sin(a) * r, 0.34, g.c(0, 0.3 * fade(p)));
			HeadEffects.flower(g, Math.cos(a) * r, y, Math.sin(a) * r, Math.cos(a) + Math.sin(t + i) * 0.4, 0.5 + 0.4 * Math.sin(t * 0.9 + i), Math.sin(a), 0.21, t * 0.6 + i, i % 2 * 0.6, fade(p));
		}
		// Petals settled in a drift at the feet.
		for (int i = 0; i < g.pieces(64); i++) {
			double a = i * 2.39996 + t * 0.12, r = 0.55 + 0.5 * Math.sqrt(hash(i, 9)), size = 0.04 + hash(i, 10) * 0.026, b = hash(i, 11) * TAU;
			g.plane(Shape.PETAL, Math.cos(a) * r, 0.025 + hash(i, 12) * 0.02, Math.sin(a) * r, Math.cos(b) * size, 0.004, Math.sin(b) * size, -Math.sin(b) * size, 0.006, Math.cos(b) * size, g.c(hash(i, 13), 0.85, -0.05));
		}
		sparkles(g, 14, 0.6, 1, 0.1, tall, 0.12);
	}

	static void tide(Glow g, double eye) {
		double t = g.t, tall = eye * 0.92;
		for (int k = 0; k < 2; k++) {
			int n = k;
			// A ribbon of water winding up: deep below, clear above, foam along its crest.
			java.util.function.DoubleFunction<Glow.Path> water = h -> s -> {
				double a = s * TAU * 1.15 + t * 1.05 + n * Math.PI, wave = Math.sin(s * 17 - t * 4 + n), r = 0.82 + 0.05 * wave + h * h * 0.03;
				return v(Math.cos(a) * r, 0.1 + s * tall + h * 0.13 * ends(s) + 0.035 * wave, Math.sin(a) * r);
			};
			for (int b = -3; b < 3; b++) {
				double low = b / 3.0, high = (b + 1) / 3.0;
				g.sheet(62, water.apply(low), water.apply(high), s -> deep(g, low, s, t, n), s -> deep(g, high, s, t, n));
			}
			g.ribbon(62, false, water.apply(1.03), s -> 0.028 + 0.012 * Math.sin(s * 40 + t * 3), s -> g.c(1, ends(s) * 0.95, 0.65));
			g.ribbon(62, false, water.apply(-1.0), s -> 0.012, s -> g.c(0.6, ends(s) * 0.8, 0.2));
			for (int i = 0; i < g.pieces(26); i++) {
				double s = frac(hash(i, k) + t * 0.05), p = frac(t * 0.9 + hash(i, k + 5));
				double[] q = water.apply(1).at(s);
				g.dot(Shape.ORB, q[0] * (1 + p * 0.12), q[1] + 0.13 * Math.sin(p * Math.PI) * hash(i, 6) + 0.01, q[2] * (1 + p * 0.12), 0.024 + hash(i, 7) * 0.02, g.c(1, ends(s) * (1 - p), 0.6));
			}
			// Three little fish riding it.
			for (int i = 0; i < 3; i++) {
				double s = frac(i / 3.0 + t * 0.085), on = ends(s), wag = Math.sin(t * 9 + i * 2) * 0.35;
				double[] q = water.apply(0.1).at(s), f = water.apply(0.1).at(Math.min(1, s + 0.012));
				double dx = f[0] - q[0], dy = f[1] - q[1], dz = f[2] - q[2], l = Math.max(1e-6, Math.sqrt(dx * dx + dy * dy + dz * dz));
				dx /= l;
				dy /= l;
				dz /= l;
				double x = q[0] * 1.045, z = q[2] * 1.045;
				g.along(Shape.LEAF, x, q[1], z, dx, dy, dz, 0.2, 0.2, g.c(1, on, 0.35));
				g.along(Shape.PETAL, x - dx * 0.115, q[1] - dy * 0.115, z - dz * 0.115, -dx + dz * wag, -dy, -dz - dx * wag, 0.085, 0.1, g.c(0.8, on, 0.2));
				g.dot(Shape.DISC, x * 1.012 + dx * 0.055, q[1] + 0.012, z * 1.012 + dz * 0.055, 0.017, g.c(0, on, -0.9));
			}
		}
		for (int i = 0; i < g.sparkles(30); i++) {
			double at = t * (0.16 + hash(i, 1) * 0.14) + hash(i, 2), p = frac(at);
			double a = hash(i, (int) Math.floor(at)) * TAU, r = 0.6 + hash(i, 3) * 0.45, size = 0.05 + hash(i, 4) * 0.09;
			g.dot(Shape.BUBBLE, Math.cos(a) * r + Math.sin(t * 2 + i) * 0.03, 0.05 + p * (eye + 0.35), Math.sin(a) * r, size, g.c(0.7, fade(p) * 0.95, 0.4));
		}
		for (int i = 0; i < 3; i++) {
			double p = frac(t * 0.45 + i / 3.0);
			g.ribbon(60, true, s -> v(Math.cos(s * TAU) * (0.55 + p * 0.65), 0.03 + 0.012 * Math.sin(s * TAU * 9 + t * 4), Math.sin(s * TAU) * (0.55 + p * 0.65)), s -> 0.03 * (1 - p), s -> g.c(p, (1 - p) * 0.85, 0.35));
		}
		g.sheet(56, ring(0.45, 0.02, 0), ring(1.05, 0.02, 0), s -> g.c(0, 0.35, 0.15 + 0.2 * Math.sin(s * TAU * 7 + t * 2)), s -> g.c(0.6, 0));
	}

	private static int deep(Glow g, double h, double s, double t, int k) {
		double light = Math.pow(0.5 + 0.5 * Math.sin(s * 34 + h * 5 - t * 3 + Math.sin(s * 13 + h * 7 + t + k) * 2), 4);
		return g.c(0.5 + h * 0.45, ends(s) * (0.58 + 0.12 * h), -0.12 + light * 0.6);
	}

	static void souls(Glow g, double eye) {
		double t = g.t;
		// Mist round the feet.
		g.near = 0.22;
		for (int i = 0; i < 22; i++) {
			double a = i * 2.39996 + t * 0.2, r = 0.5 + hash(i, 1) * 0.55;
			g.dot(Shape.NEBULA, Math.cos(a) * r, 0.16 + 0.05 * Math.sin(t + i), Math.sin(a) * r, 0.4 + hash(i, 2) * 0.2, g.c(hash(i, 3) * 0.5, 0.5), hash(i, 4) * TAU + t * 0.15);
		}
		g.near = 0;
		for (int k = 0; k < 6; k++) {
			double a = t * 0.85 + k * TAU / 6, r = 0.88 + 0.08 * Math.sin(t * 1.3 + k * 2), y = eye * (k % 2 == 0 ? 0.82 : 0.48) + 0.13 * Math.sin(t * 1.6 + k * 1.9);
			int n = k;
			Glow.Path trail = s -> {
				double b = a - s * 1.05, q = r + 0.05 * Math.sin(s * 7 - t * 4 + n) * s;
				return v(Math.cos(b) * q, y - 0.05 + 0.07 * Math.sin(s * 6 - t * 3.2 + n) * s - s * 0.1, Math.sin(b) * q);
			};
			// A ragged shroud streaming away behind a skull.
			for (int layer = 0; layer < 3; layer++) {
				int m = layer;
				double off = (layer - 1) * 0.055;
				g.ribbon(20, false, s -> shiftUp(trail.at(s * (m == 1 ? 1 : 0.76)), off * (1 - s * 0.4) + 0.02 * Math.sin(s * 9 - t * 5 + m * 2)), s -> (m == 1 ? 0.14 : 0.09) * drop(s), s -> g.c(0.5 - s * 0.5, (1 - s) * 0.62, 0.2 * (1 - s)));
			}
			for (int i = 0; i < 4; i++) {
				double[] p = trail.at(0.08 + i * 0.17);
				g.dot(Shape.NEBULA, p[0], p[1], p[2], 0.33 - i * 0.05, g.c(0.2, 0.55 - i * 0.1, 0.1), i + t * 0.4 + k);
			}
			double x = Math.cos(a) * r, z = Math.sin(a) * r, bob = Math.sin(t * 2 + k) * 0.1;
			g.shine(x, y, z, 0.62, g.c(0.2, 0.5));
			g.dot(Shape.SKULL, x, y, z, k % 2 == 0 ? 0.29 : 0.235, g.c(1, 0.95, 0.15), bob);
			// Embers of light in the sockets, brighter now and then.
			double ex = Math.pow(0.5 + 0.5 * Math.sin(t * 1.4 + k * 2.2), 4);
			g.shine(x, y + 0.01, z, 0.24, g.c(0, 0.35 + ex * 0.6, 0.2));
		}
		for (int i = 0; i < 7; i++) {
			// Wisps climbing out of the ground.
			double p = frac(t * 0.24 + i / 7.0), a0 = i * 2.1;
			g.ribbon(16, false, s -> {
				double q = Math.max(0, p - s * 0.22), a = a0 + Math.sin(q * 6 + i0(a0)) * 0.3;
				return v(Math.cos(a) * 0.72, 0.05 + q * (eye + 0.3), Math.sin(a) * 0.72);
			}, s -> 0.045 * drop(s), s -> g.c(1 - s, fade(p) * (1 - s) * 0.8, 0.3));
		}
		for (int i = 0; i < g.sparkles(26); i++) {
			double at = t * 0.3 + hash(i, 1), p = frac(at), a = hash(i, (int) Math.floor(at)) * TAU, r = 0.55 + hash(i, 5) * 0.5;
			g.dot(Shape.ORB, Math.cos(a) * r + Math.sin(t * 1.5 + i) * 0.05, 0.05 + p * eye, Math.sin(a) * r, 0.036 * Math.sin(p * Math.PI), g.c(hash(i, 6), fade(p), 0.5));
		}
	}

	private static double i0(double a) {
		return a * 3;
	}

	private static double[] shiftUp(double[] p, double by) {
		return v(p[0], p[1] + by, p[2]);
	}

	static void runes(Glow g, double eye) {
		double t = g.t;
		// Three bands of writing turning against each other.
		double[][] bands = {{0.42, 0.98, 0.3, 0.17, 0}, {eye * 0.62, 0.86, -0.42, 0.21, 0.5}, {eye + 0.12, 0.74, 0.36, 0.15, 1}};
		for (int k = 0; k < 3; k++) {
			double[] b = bands[k];
			double y = b[0] + 0.03 * Math.sin(t * 1.3 + k * 2), r = b[1], spin = t * b[2], h = b[3] / 2 + 0.02;
			g.sheet(60, ring(r, y - h, 0), ring(r, y + h, 0), s -> g.c(b[4], 0.14 + 0.12 * glint(s * TAU - t * 1.5, 6)), s -> g.c(b[4], 0.05));
			for (int e = -1; e <= 1; e += 2) {
				g.ribbon(60, true, ring(r, y + e * h, 0), s -> 0.02, s -> g.c(b[4], 0.95, 0.2 + 0.6 * glint(s * TAU * 2 + spin * 5, 12)));
				g.ribbon(60, true, ring(r, y + e * (h + 0.025), 0), s -> 0.007, s -> g.c(1 - b[4], 0.75, 0.2));
			}
			int n = 14 - k * 2;
			for (int i = 0; i < n; i++) {
				double a = TAU * i / n + spin, w = b[3] / 2, lit = glint(a * 1 - t * 1.6 + k, 6), x = Math.cos(a), z = Math.sin(a);
				g.plane(RUNES[(i * 5 + k) % 6], x * (r + 0.006), y, z * (r + 0.006), z * w, 0, -x * w, 0, w, 0, g.c(b[4], 0.75 + lit * 0.25, 0.12 + lit * 0.75));
			}
		}
		// Six slim pillars of light holding them up, a rune climbing each.
		for (int i = 0; i < 6; i++) {
			double a = TAU * i / 6 - t * 0.2, x = Math.cos(a) * 1.06, z = Math.sin(a) * 1.06, p = frac(t * 0.24 + i * 0.37), mix = i % 2;
			g.ribbon(12, false, s -> v(x, 0.03 + s * (eye + 0.1), z), s -> 0.028 * (1 - s * 0.6), s -> g.c(mix, 0.75 * Math.pow(1 - s, 1.2), 0.3));
			g.shine(x, 0.06, z, 0.4, g.c(mix, 0.55));
			g.dot(RUNES[i], x, 0.15 + p * (eye - 0.1), z, 0.21, g.c(mix, fade(p), 0.45));
			g.shine(x, 0.15 + p * (eye - 0.1), z, 0.34, g.c(mix, 0.4 * fade(p)));
		}
		double y = 0.03;
		g.sheet(56, ring(0.35, y, 0), ring(1.2, y, 0), s -> g.c(0.5, 0), s -> g.c(1, 0.2));
		for (double[] c : new double[][]{{1.2, 0.028, 0}, {1.14, 0.01, 1}, {0.88, 0.02, 1}, {0.4, 0.014, 0}})
			g.ribbon(64, true, ring(c[0], y + 0.006, 0), s -> c[1], s -> g.c(c[2], 0.95, 0.7 * glint(s * TAU - t * 1.4 + c[0] * 9, 14)));
		// An eight-pointed star of two squares.
		for (int i = 0; i < 8; i++) {
			double a = TAU * i / 8 + t * 0.14, b = a + TAU / 4;
			int c = g.c(i % 2, 0.85, 0.15);
			g.line(on(a, 0.88, y + 0.008), on(b, 0.88, y + 0.008), 0.017, c, c);
			g.dot(Shape.ORB, Math.cos(a) * 0.88, y + 0.03, Math.sin(a) * 0.88, 0.09, g.c(1 - i % 2, 1, 0.4));
		}
		sparkles(g, 18, 0.6, 1.1, 0.1, eye + 0.3, 0.13);
	}

	/** The twelve edges of a cube turned about two ways. */
	private static void frame(Glow g, double x, double y, double z, double size, double turn, double tip, double width, int color) {
		UnaryOperator<double[]> to = cube(x, y, z, turn, tip);
		double[][] p = new double[8][];
		for (int i = 0; i < 8; i++) p[i] = to.apply(v((i & 1) == 0 ? -size : size, (i & 2) == 0 ? -size : size, (i & 4) == 0 ? -size : size));
		int glass = Glow.fade(color, 0.16);
		for (int[] f : new int[][]{{0, 2, 3, 1}, {4, 6, 7, 5}, {0, 4, 6, 2}, {1, 5, 7, 3}, {2, 6, 7, 3}, {0, 4, 5, 1}}) {
			g.face(p[f[0]], p[f[1]], p[f[2]], p[f[3]], glass, glass, glass, glass);
			for (int e = 0; e < 2; e++) g.line(p[f[e]], p[f[e + 1]], width, color, color);
		}
	}

	private static UnaryOperator<double[]> cube(double x, double y, double z, double turn, double tip) {
		double c = Math.cos(turn), s = Math.sin(turn), ct = Math.cos(tip), st = Math.sin(tip);
		return p -> {
			double py = p[1] * ct - p[2] * st, pz = p[1] * st + p[2] * ct;
			return v(x + p[0] * c - pz * s, y + py, z + p[0] * s + pz * c);
		};
	}

	static void endcrystals(Glow g, double eye) {
		double t = g.t;
		double[] heart = v(0, eye + 0.62, 0);
		for (int i = 0; i < 5; i++) {
			double a = TAU * i / 5 + t * 0.22, x = Math.cos(a) * 0.98, z = Math.sin(a) * 0.98, tall = 0.34 + 0.16 * hash(i, 1), y = tall + 0.3 + 0.035 * Math.sin(t * 2 + i * 1.7);
			// An obsidian pillar, a fire on top, and the crystal turning inside its glass.
			for (int k = 0; k < 4; k++) {
				double b = -a + Math.PI / 4 + k * Math.PI / 2, ex = x + Math.cos(b) * 0.117, ez = z + Math.sin(b) * 0.117;
				g.line(v(ex, 0.01, ez), v(ex, tall, ez), 0.01, g.c(1, 0.2), g.c(1, 0.95, 0.3));
			}
			int dark = g.c(1, 1, -0.82);
			double[][] cap = new double[4][], low = new double[4][];
			for (int k = 0; k < 4; k++) {
				double b = -a + Math.PI / 4 + k * Math.PI / 2;
				cap[k] = v(x + Math.cos(b) * 0.1175, tall + 0.002, z + Math.sin(b) * 0.1175);
				low[k] = v(x + Math.cos(b) * 0.1175, 0.01, z + Math.sin(b) * 0.1175);
			}
			g.face(cap[0], cap[1], cap[2], cap[3], dark, dark, dark, dark);
			for (int k = 0; k < 4; k++) g.face(low[k], cap[k], cap[(k + 1) % 4], low[(k + 1) % 4], dark, dark, dark, dark);
			g.along(Shape.FLAME, x, tall + 0.1, z, 0, 1, 0, 0.24 + 0.03 * Math.sin(t * 9 + i), 0.2, g.c(0.4, 0.75, 0.1));
			g.shine(x, y, z, 0.68, g.c(0, 0.5 + 0.1 * Math.sin(t * 3 + i)));
			UnaryOperator<double[]> core = cube(x, y, z, t * 2.2 + i, t * 1.3 + 0.6);
			box(g, core, 0, 0, 0.045, 0.045, 0.045, 0);
			g.dot(Shape.GLOW, x, y, z, 0.2, g.c(0, 0.85, 0.7));
			frame(g, x, y, z, 0.075, -t * 1.6 + i, t + 0.5, 0.01, g.c(0.35, 0.9, 0.35));
			frame(g, x, y, z, 0.108, t * 1.1 + i, -t * 0.8 + 0.9, 0.012, g.c(0.75, 0.85, 0.2));
			// Its beam, twisting up to the heart overhead.
			for (int k = 0; k < 2; k++) {
				int n = k;
				g.ribbon(26, false, s -> {
					double w = s * 16 - t * 6 + n * Math.PI, q = 0.03 * Math.sin(s * Math.PI);
					return v(lerp(x, heart[0], s) + Math.cos(w) * q, lerp(y, heart[1], s) + Math.sin(w) * q * 0.6, lerp(z, heart[2], s) + Math.sin(w) * q);
				}, s -> 0.018, s -> g.c(n == 0 ? s : 1 - s, 0.35 + 0.6 * glint(s * 5 - t * 5 + n, 4), 0.35));
			}
		}
		g.shine(heart[0], heart[1], heart[2], 0.9, g.c(0.5, 0.6));
		shard(g, heart[0], heart[1], heart[2], Math.sin(t) * 0.1, 0.34, 0.17, t * 1.2, 0);
		g.dot(Shape.SPARK, heart[0], heart[1], heart[2], 0.5 + 0.05 * Math.sin(t * 3), g.c(0, 0.75, 0.8), t * 0.5);
		for (int k = 0; k < 2; k++) {
			double r = 0.82 + k * 0.34;
			int n = k;
			g.ribbon(64, true, ring(r, 0.03, 0), s -> 0.02, s -> g.c(n, 0.8, 0.6 * glint(s * TAU * 3 - t * 2 * (n == 0 ? 1 : -1), 10)));
		}
		g.sheet(56, ring(0.82, 0.02, 0), ring(1.16, 0.02, 0), s -> g.c(0, 0.16), s -> g.c(1, 0.16));
		for (int i = 0; i < g.sparkles(32); i++) {
			double at = t * 0.35 + hash(i, 1), p = frac(at), a = hash(i, (int) Math.floor(at)) * TAU, r = 0.7 + hash(i, 2) * 0.45;
			g.dot(i % 4 == 0 ? Shape.SPARK : Shape.ORB, Math.cos(a) * r, 0.05 + p * eye, Math.sin(a) * r, (i % 4 == 0 ? 0.12 : 0.04) * Math.sin(p * Math.PI), g.c(hash(i, 3), fade(p), 0.3), t);
		}
	}
}
