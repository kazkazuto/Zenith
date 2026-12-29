package dev.zenith.feature.fx;

import dev.zenith.Config;
import dev.zenith.feature.fx.GlowAtlas.Shape;

import java.util.List;
import java.util.function.UnaryOperator;

import static dev.zenith.feature.fx.Effects.TAU;
import static dev.zenith.feature.fx.Effects.fade;
import static dev.zenith.feature.fx.Effects.hash;
import static dev.zenith.feature.fx.Effects.lerp;
import static dev.zenith.feature.fx.Effects.v;

/**
 * What can happen where a mob dies, drawn onto a {@link Glow} like the particle cosmetics. Everything depends only on the
 * time since the kill and a number of its own, so nothing is kept between frames and no two kills look quite the same.
 */
public final class KillStyles {
	/** {@code life} is in seconds at normal speed; {@code sound} is the game sound that suits it, at {@code pitch}. */
	public record Style(String id, String name, int color, int color2, double life, String sound, float pitch) {
	}

	public static final Style NOVA = new Style("nova","Supernova",0xAB72FF,0x7AFBFF,1.9,"block.amethyst_block.chime",1.1f);
	public static final String RANDOM = "random";

	public static final List<Style> ALL = List.of(
			new Style("petals", "Petals", 0xFF8FC7, 0xFFE3F0, 2.6, "block.cherry_leaves.break", 0.9f),
			new Style("lightning", "Lightning", 0x6FC8FF, 0xC79BFF, 1.1, "entity.lightning_bolt.impact", 1.3f),
			new Style("coins", "Coins", 0xFFC52E, 0xFFF1B8, 2.1, "block.amethyst_block.chime", 1.6f),
			new Style("pixels", "Pixel burst", 0x55E6FF, 0xC77DFF, 1.8, "entity.item.pickup", 0.6f),
			new Style("shatter", "Shatter", 0x9BE8FF, 0xFFFFFF, 1.6, "block.glass.break", 1.1f),
			new Style("blackhole", "Black hole", 0xFFB347, 0xFF5A2B, 1.9, "entity.enderman.teleport", 0.6f),
			new Style("fireworks", "Fireworks", 0xFFD23F, 0xFF4FD8, 2.4, "entity.firework_rocket.large_blast", 1f),
			new Style("ghost", "Ghost", 0xCFFFF8, 0x59F0E0, 2.6, "entity.allay.ambient_without_item", 0.7f),
			new Style("confetti", "Confetti", 0xFFD23F, 0xFF4D6D, 2.8, "entity.firework_rocket.blast", 1.4f),
			new Style("smoke", "Void smoke", 0x7B2CFF, 0xFF4FE0, 2.4, "entity.illusioner.mirror_move", 0.8f),
			new Style("frost", "Frost burst", 0x7FD4FF, 0xF2FCFF, 2, "block.amethyst_cluster.break", 1.3f),
			new Style("seal", "Rune seal", 0xFFB52E, 0xFF5AD0, 2, "block.enchantment_table.use", 1.2f),
			new Style("hearts", "Hearts", 0xFF4D6D, 0xFFB3C6, 2.1, "entity.player.levelup", 1.8f),
			new Style("inferno", "Inferno", 0xFF5A1E, 0xFFD45E, 1.9, "entity.blaze.shoot", 0.9f));

	private KillStyles() {
	}

	public static Style byId(String id) {
		for (Style s : ALL) if (s.id.equals(id)) return s;
		return null;
	}

	/** A style in the colors it comes in. */
	public static Config.Fx look(Style style) {
		Config.Fx fx = new Config.Fx();
		fx.style = style.id;
		fx.color = style.color;
		fx.color2 = style.color2;
		fx.rainbow = style.id.equals("confetti");
		fx.clean();
		return fx;
	}

	/** Draws it on a mob {@code scale} times a player's size. {@code seed} tells one kill from another; false once it's over. */
	public static boolean draw(Style style, Glow g, double scale, int seed) {
		double p = g.t / style.life;
		if (p < 0 || p >= 1) return false;
		double size = g.size() * scale;
		g.scale(0, 0, 0, size, size, 0);
		switch (style.id) {
			case "nova" -> {
				burst(g,p,1,2);
				sparks(g,28,p,1,2,.13,seed);
				for (int i=0;i<8;i++) {
					double a=TAU*i/8+p, r=(i%2==0?2.1:1.2)*out(p);
					g.shine(r*Math.sin(a),1+Math.sin(p*Math.PI),r*Math.cos(a),.7*(1-p),g.c(i%2,1-p));
				}
			}
			case "petals" -> petals(g, p, seed);
			case "lightning" -> lightning(g, p, seed);
			case "coins" -> coins(g, p, seed);
			case "pixels" -> pixels(g, p, seed);
			case "shatter" -> shatter(g, p, seed);
			case "blackhole" -> blackhole(g, p, seed);
			case "fireworks" -> fireworks(g, p, seed);
			case "ghost" -> ghost(g, p, seed);
			case "confetti" -> confetti(g, p, seed);
			case "smoke" -> smoke(g, p, seed);
			case "frost" -> frost(g, p, seed);
			case "seal" -> seal(g, p, seed);
			case "hearts" -> hearts(g, p, seed);
			case "inferno" -> inferno(g, p, seed);
			default -> {
				return false;
			}
		}
		return true;
	}

	// ------------------------------------------------------------------ helpers

	/** 0 until {@code from}, 1 from {@code to} on, smooth between. */
	private static double step(double from, double to, double x) {
		double k = Math.clamp((x - from) / (to - from), 0, 1);
		return k * k * (3 - 2 * k);
	}

	/** Quick at first, then settling: 0 to 1. */
	private static double out(double p) {
		return 1 - Math.pow(1 - Math.clamp(p, 0, 1), 3);
	}

	/** Gone by the end, full until {@code from}. */
	private static double end(double p, double from) {
		return 1 - step(from, 1, p);
	}

	/** A number from 0 to 1, always the same for the same piece of the same kill. */
	private static double r(int i, int what, int seed) {
		return hash(i * 7 + what, seed % 997 + what * 3);
	}

	/** A flat piece turning over and over as it flies. */
	private static void flake(Glow g, Shape s, double x, double y, double z, double wide, double tall, double a, double b, int color) {
		double ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b);
		g.plane(s, x, y, z, ca * wide / 2, 0, sa * wide / 2, -sa * sb * tall / 2, cb * tall / 2, ca * sb * tall / 2, color);
	}

	/** The flash of the kill itself, and a ring running out along the ground. */
	private static void burst(Glow g, double p, double high, double wide) {
		double quick = Math.clamp(p * 6, 0, 1);
		if (quick < 1) g.shine(0, high, 0, 1.2 + quick * 1.6, g.c(1, (1 - quick) * 0.9, 0.6));
		ground(g, Math.clamp(p * 2.4, 0, 1), wide, 0.05);
	}

	private static void ground(Glow g, double p, double wide, double thick) {
		if (p <= 0 || p >= 1) return;
		double r = 0.2 + out(p) * wide;
		g.ribbon(48, true, Effects.ring(r, 0.04, 0), s -> thick * (1 - p * 0.5), s -> g.c(p, (1 - p) * 0.9, 0.35 * (1 - p)));
	}

	/** Where something thrown lands and hops, never below the ground: {y, whether it has settled}. */
	private static double bounce(double y0, double up, double pull, double t, double floor) {
		for (int hop = 0; hop < 4; hop++) {
			double land = (up + Math.sqrt(up * up + 2 * pull * Math.max(0, y0 - floor))) / pull;
			if (t < land) return y0 + up * t - pull * t * t / 2;
			t -= land;
			up = (pull * land - up) * 0.42;
			y0 = floor;
		}
		return floor;
	}

	/** Bright points thrown outward, slowing and falling, each drawing a short tail. */
	private static void sparks(Glow g, int n, double p, double high, double wide, double size, int seed) {
		int many = g.sparkles(n);
		for (int i = 0; i < many; i++) {
			double a = r(i, 21, seed) * TAU, lift = r(i, 22, seed) * 1.7 - 0.5, far = wide * (0.4 + 0.6 * r(i, 23, seed));
			double q = Math.clamp(p / (0.5 + 0.5 * r(i, 24, seed)), 0, 1);
			if (q >= 1) continue;
			for (int k = 0; k < 3; k++) {
				double at = Math.max(0, q - k * 0.035), o = out(at);
				g.dot(Shape.SPARK, Math.cos(a) * far * o, Math.max(0.05, high + lift * o - at * at * 1.4), Math.sin(a) * far * o, size * (1 - k * 0.28) * (1 - q * 0.6),
						g.c(r(i, 25, seed), (1 - q) * (1 - k * 0.3), 0.5 - k * 0.15), a + q * 3);
			}
		}
	}

	/** A small box turned any way, only the sides that show. */
	private static void cube(Glow g, double x, double y, double z, double size, double a, double b, double mix, double alpha) {
		double ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b), h = size / 2;
		double[][] axes = {{ca, 0, sa}, {-sa * sb, cb, ca * sb}, {-sa * cb, -sb, ca * cb}};
		for (int k = 0; k < 3; k++) for (int side = -1; side <= 1; side += 2) {
			double[] n = axes[k], u = axes[(k + 1) % 3], w = axes[(k + 2) % 3];
			double nx = n[0] * side, ny = n[1] * side, nz = n[2] * side;
			double[] at = {x + nx * h, y + ny * h, z + nz * h};
			if (g.away(at, nx, ny, nz)) continue;
			int c = g.soft(mix, alpha, nx, ny, nz);
			g.face(corner(at, u, w, h, -1, -1), corner(at, u, w, h, 1, -1), corner(at, u, w, h, 1, 1), corner(at, u, w, h, -1, 1), c, c, c, c);
		}
	}

	private static double[] corner(double[] at, double[] u, double[] w, double h, int a, int b) {
		return v(at[0] + (u[0] * a + w[0] * b) * h, at[1] + (u[1] * a + w[1] * b) * h, at[2] + (u[2] * a + w[2] * b) * h);
	}

	/** A spot somewhere in a standing body: legs, middle, arms or head. */
	private static double[] body(int i, int seed) {
		double part = r(i, 31, seed), a = r(i, 32, seed) - 0.5, b = r(i, 33, seed), c = r(i, 34, seed) - 0.5;
		if (part < 0.28) return v((i % 2 == 0 ? 0.13 : -0.13) + a * 0.2, b * 0.75, c * 0.22);
		if (part < 0.62) return v(a * 0.5, 0.75 + b * 0.7, c * 0.26);
		if (part < 0.82) return v((i % 2 == 0 ? 0.36 : -0.36) + a * 0.2, 0.75 + b * 0.7, c * 0.22);
		return v(a * 0.48, 1.45 + b * 0.45, c * 0.48);
	}

	// ------------------------------------------------------------------ the styles

	private static void petals(Glow g, double p, int seed) {
		burst(g, p, 0.95, 1.5);
		double t = g.t, alpha = end(p, 0.7);
		// Two sweeps of wind carrying them round.
		for (int k = 0; k < 2; k++) {
			double from = k * Math.PI + r(k, 1, seed) * 2, reach = 0.75 + k * 0.2;
			g.ribbon(30, false, s -> {
				double a = from + t * 2.6 - s * 2.2, w = 0.35 + out(p) * reach;
				return v(Math.cos(a) * w, 0.35 + p * 1.5 + (1 - s) * 0.35, Math.sin(a) * w);
			}, s -> 0.07 * Effects.drop(s), s -> g.c(1 - s, 0.5 * alpha * (1 - s), 0.4));
		}
		int n = g.sparkles(64);
		for (int i = 0; i < n; i++) {
			double a = r(i, 2, seed) * TAU, far = 0.45 + r(i, 3, seed) * 1.35, o = out(p * 1.5), spin = t * (1.1 + r(i, 4, seed));
			double turn = a + o * 1.3 + p * 0.8, high = 0.4 + r(i, 5, seed) * 1.1 + o * (0.5 + r(i, 6, seed) * 1.1) - Math.pow(p, 1.4) * (1.5 + r(i, 7, seed));
			double size = 0.13 + r(i, 8, seed) * 0.1;
			flake(g, Shape.PETAL, Math.cos(turn) * far * o + Math.sin(t * 2 + i) * 0.06, Math.max(0.04, high), Math.sin(turn) * far * o, size, size * 1.15,
					spin * 2 + i, spin * 2.7 + i * 1.7, g.c(r(i, 9, seed), alpha, 0.12));
		}
	}

	private static void lightning(Glow g, double p, int seed) {
		// Three strikes, each down its own way, the first the brightest.
		double[] at = {0, 0.17, 0.36};
		for (int k = 0; k < 3; k++) {
			double q = (p - at[k]) / (k == 0 ? 0.2 : 0.15);
			if (q < 0 || q >= 1) continue;
			double strong = (1 - q * q) * (k == 0 ? 1 : 0.7);
			int way = seed + k * 131;
			double top = 7.5;
			g.halo = 1.6;
			g.ribbon(44, false, s -> bolt(s, top, way), s -> 0.085 * (1 - q * 0.5) * (1 - s * 0.35), s -> g.c(0.35 * s, strong, 0.75));
			g.halo = 0.9;
			for (int b = 0; b < 5; b++) {
				double from = 0.35 + r(b, 41, way) * 0.55, a = r(b, 42, way) * TAU, len = 0.7 + r(b, 43, way);
				double[] root = bolt(from, top, way);
				int n = b;
				g.ribbon(12, false, s -> v(root[0] + Math.cos(a) * len * s + jag(s, n + 5, way) * 0.12, Math.max(0.05, root[1] - s * len * 0.8 + jag(s, n + 19, way) * 0.1), root[2] + Math.sin(a) * len * s),
						s -> 0.035 * (1 - s), s -> g.c(1, strong * (1 - s * 0.6), 0.5));
			}
			g.halo = 1;
			g.shine(0, 0.5, 0, 3.4, g.c(0.2, strong * 0.8, 0.6));
		}
		ground(g, Math.clamp(p * 2, 0, 1), 1.7, 0.07);
		// What's left crawling over the ground.
		double left = Math.sin(Math.PI * Math.clamp(p * 1.15, 0, 1));
		for (int i = 0; i < 7; i++) {
			int flick = (int) (g.t * 15) + i * 17 + seed;
			double a = r(i, 44, flick) * TAU, len = 0.5 + r(i, 45, flick) * 0.9;
			g.ribbon(9, false, s -> v(Math.cos(a) * len * s + jag(s, 3, flick) * 0.1, 0.05 + Math.abs(jag(s, 7, flick)) * 0.16, Math.sin(a) * len * s + jag(s, 11, flick) * 0.1),
					s -> 0.022, s -> g.c(1 - s, left * (1 - s) * 0.9, 0.5));
		}
		sparks(g, 34, p, 0.3, 2, 0.17, seed);
	}

	private static double[] bolt(double s, double top, int way) {
		// Wide at the sky and dead center at the end.
		double wide = Math.pow(1 - s, 0.7);
		return v(jag(s, 1, way) * 0.75 * wide, top * (1 - s), jag(s, 2, way) * 0.75 * wide);
	}

	/** A crooked line: -1 to 1 along {@code s}, straight between its corners. */
	private static double jag(double s, int which, int seed) {
		double at = s * 11;
		int i = (int) Math.floor(at);
		return lerp(r(i, which, seed), r(i + 1, which, seed), at - i) * 2 - 1;
	}

	private static void coins(Glow g, double p, int seed) {
		burst(g, p, 0.8, 1.2);
		double t = g.t, alpha = end(p, 0.82);
		int n = g.sparkles(38);
		for (int i = 0; i < n; i++) {
			double late = r(i, 1, seed) * 0.28, at = t - late;
			if (at < 0) continue;
			double a = r(i, 2, seed) * TAU, out = 0.35 + r(i, 3, seed) * 0.75, up = 3 + r(i, 4, seed) * 1.9, size = 0.2 + r(i, 5, seed) * 0.05;
			double slow = 1 - Math.exp(-at * 1.5), y = bounce(0.7, up, 9.5, at, size / 2);
			double x = Math.cos(a) * out * slow * 1.35, z = Math.sin(a) * out * slow * 1.35, spin = a + at * (5 + r(i, 6, seed) * 5), lean = Math.sin(at * 4 + i) * 0.35;
			double shine = Math.pow(Math.abs(Math.sin(spin + 0.6)), 14);
			coin(g, x, y, z, size, spin, lean, alpha, shine);
			if (shine > 0.6) g.dot(Shape.SPARK, x, y, z, size * 1.7 * shine, g.c(1, alpha * 0.9, 0.7), 0.4);
		}
		sparks(g, 14, p, 0.9, 1.1, 0.13, seed);
	}

	/** Thick at the edge, a paler face and a square stamped in the middle. */
	private static void coin(Glow g, double x, double y, double z, double size, double spin, double lean, double alpha, double shine) {
		double nx = -Math.sin(spin) * Math.cos(lean), ny = -Math.sin(lean), nz = Math.cos(spin) * Math.cos(lean), thick = size * 0.09;
		for (int side = -1; side <= 1; side += 2)
			flake(g, Shape.DISC, x + nx * thick * side, y + ny * thick * side, z + nz * thick * side, size, size, spin, lean, g.c(0, alpha, -0.22));
		int face = g.away(v(x, y, z), nx, ny, nz) ? -1 : 1;
		double lift = thick * 1.25 * face;
		flake(g, Shape.DISC, x + nx * lift, y + ny * lift, z + nz * lift, size * 0.8, size * 0.8, spin, lean, g.c(0.35, alpha, shine * 0.6));
		lift = thick * 1.6 * face;
		flake(g, Shape.SOLID, x + nx * lift, y + ny * lift, z + nz * lift, size * 0.2, size * 0.36, spin, lean, g.c(0, alpha, -0.3));
	}

	private static void pixels(Glow g, double p, int seed) {
		ground(g, Math.clamp(p * 2.2, 0, 1), 1.4, 0.05);
		double t = g.t, o = out(p * 1.25), hold = step(0, 0.09, p);
		int n = g.sparkles(110);
		for (int i = 0; i < n; i++) {
			double[] at = body(i, seed);
			double a = Math.atan2(at[2], at[0]) + (r(i, 1, seed) - 0.5) * 1.1, far = (0.4 + r(i, 2, seed) * 1.35) * o * hold;
			double up = (r(i, 3, seed) * 1.5 - 0.1) * o * hold, size = (0.07 + r(i, 4, seed) * 0.085) * (1 - step(0.45 + r(i, 5, seed) * 0.35, 1, p));
			if (size < 0.004) continue;
			double y = Math.max(size / 2, at[1] + up - p * p * 2.2 * r(i, 6, seed)), turn = hold * t * (1.5 + r(i, 7, seed) * 3);
			cube(g, at[0] + Math.cos(a) * far, y, at[2] + Math.sin(a) * far, size, turn, turn * 0.8, r(i, 8, seed), 1);
		}
		if (p < 0.16) g.shine(0, 1, 0, 2.6, g.c(0.5, 1 - p / 0.16, 0.7));
		sparks(g, 12, p, 1, 1.5, 0.12, seed);
	}

	private static void shatter(Glow g, double p, int seed) {
		// It stands frozen for a moment, cracks, and comes apart.
		double burst = 0.12, q = Math.clamp((p - burst) / (1 - burst), 0, 1), o = out(q * 1.2), t = g.t;
		double whole = 1 - step(0, 0.05, q);
		if (whole > 0) g.shine(0, 1, 0, 2.8, g.c(1, 0.3 + 0.7 * step(0.6, 1, p / burst), 0.6));
		ground(g, Math.clamp(q * 2, 0, 1), 1.6, 0.05);
		int n = g.sparkles(76);
		double alpha = end(q, 0.6);
		for (int i = 0; i < n; i++) {
			double[] at = body(i, seed);
			double a = Math.atan2(at[2], at[0]) + (r(i, 1, seed) - 0.5), far = (0.35 + r(i, 2, seed) * 1.5) * o;
			double x = at[0] + Math.cos(a) * far, z = at[2] + Math.sin(a) * far, y = Math.max(0.05, at[1] + r(i, 3, seed) * 0.95 * o - q * q * 2.6 * (0.5 + r(i, 4, seed)));
			double size = 0.13 + r(i, 5, seed) * 0.17, spin = r(i, 6, seed) * TAU + q * t * 2.4 * (1 + r(i, 7, seed)), tip = r(i, 8, seed) * 3 + q * t * 2;
			double ca = Math.cos(spin), sa = Math.sin(spin), cb = Math.cos(tip), sb = Math.sin(tip);
			double[][] c = new double[3][];
			for (int k = 0; k < 3; k++) {
				double w = TAU * k / 3 + r(i, 9 + k, seed) * 1.1, len = size * (0.55 + r(i, 12 + k, seed) * 0.6), u = Math.cos(w) * len, h = Math.sin(w) * len;
				c[k] = v(x + ca * u - sa * sb * h, y + cb * h, z + sa * u + ca * sb * h);
			}
			double glint = Math.pow(Math.abs(Math.sin(spin * 1.3 + tip)), 10), mix = r(i, 15, seed);
			int clear = g.c(mix, alpha * 0.42, glint * 0.8), bright = g.c(1, alpha * (0.6 + glint * 0.4), 0.3 + glint * 0.5);
			g.face(c[0], c[1], c[2], c[2], bright, clear, clear, clear);
			for (int k = 0; k < 3; k++) if (g.pieces(8) > 4 || k == 0) {
				double[] from = c[k], to = c[(k + 1) % 3];
				g.halo = 0.35;
				g.line(from, to, 0.013, g.c(1, alpha, 0.35), g.c(mix, alpha * 0.7, 0.2));
				g.halo = 1;
			}
			if (glint > 0.75) g.dot(Shape.SPARK, x, y, z, 0.24 * glint, g.c(1, alpha, 0.8), 0.3);
		}
		sparks(g, 18, q, 1, 1.6, 0.11, seed);
	}

	private static void blackhole(Glow g, double p, int seed) {
		double t = g.t, y = 1.05, open = out(p * 3.2), shut = step(0.7, 0.86, p), hole = 0.36 * open * (1 - shut);
		if (p > 0.8) {
			// Everything it took comes back out as light.
			double q = (p - 0.8) / 0.2;
			g.shine(0, y, 0, 1.2 + q * 3, g.c(0.4, 1 - q, 0.7));
			for (int k = 0; k < 2; k++) {
				double wide = out(q) * (1.9 - k * 0.6), tilt = k * 0.5;
				g.ribbon(54, true, s -> v(Math.cos(s * TAU) * wide, y + Math.sin(s * TAU + 0.6) * wide * tilt, Math.sin(s * TAU) * wide), s -> 0.08 * (1 - q), s -> g.c(q, 1 - q, 0.5));
			}
			sparks(g, 26, q, y, 2.2, 0.16, seed);
		}
		if (hole < 0.004) return;
		double grown = hole / 0.36;
		UnaryOperator<double[]> to = d -> {
			double lean = 0.42;
			return v(d[0], y + d[1] * Math.cos(lean) + d[2] * Math.sin(lean), d[2] * Math.cos(lean) - d[1] * Math.sin(lean));
		};
		g.shine(0, y, 0, 3 * grown, g.c(0.7, 0.4));
		for (int b = 0; b < 4; b++) {
			double in = hole * (1.25 + b * 0.55), wide = hole * (1.25 + (b + 1) * 0.55);
			int n = b;
			g.sheet(48, s -> to.apply(v(Math.cos(s * TAU) * in, 0, Math.sin(s * TAU) * in)), s -> to.apply(v(Math.cos(s * TAU) * wide, 0, Math.sin(s * TAU) * wide)),
					s -> disk(g, n, s, t), s -> disk(g, n + 1, s, t));
		}
		// The mob, drawn out into threads and swallowed.
		int n = g.sparkles(54);
		for (int i = 0; i < n; i++) {
			double at = Math.clamp((p - r(i, 1, seed) * 0.42) / 0.3, 0, 1);
			if (at <= 0 || at >= 1) continue;
			double a0 = r(i, 2, seed) * TAU, far = 0.8 + r(i, 3, seed) * 1.5, high = (r(i, 4, seed) - 0.45) * 2;
			double tail = 0.1 + at * 0.12;
			g.ribbon(9, false, s -> {
				double k = Math.max(0, at - s * tail), d = far * Math.pow(1 - k, 1.4) + 0.03, a = a0 + 5 * k * k;
				return v(Math.cos(a) * d, y + high * Math.pow(1 - k, 1.6), Math.sin(a) * d);
			}, s -> 0.035 * Effects.drop(s) * (0.5 + at), s -> g.c(at, Math.min(1, at * 4) * (1 - s), 0.45));
		}
		g.near = 0.4 * grown;
		double[][] dark = new double[21][];
		for (int i = 0; i < 21; i++) dark[i] = new double[]{Math.sin(Math.PI * i / 20) * hole, -Math.cos(Math.PI * i / 20) * hole, 0, 1};
		g.lathe(30, dark, d -> v(d[0], y + d[1], d[2]), (a, b) -> g.c(0, 1, -1));
		g.dot(Shape.RING, 0, y, 0, hole * 2.86, g.c(0.2, 0.95, 0.7));
		g.near = 0;
	}

	private static int disk(Glow g, int ring, double s, double t) {
		double band = 0.5 + 0.5 * Math.sin(s * TAU * 3 + ring * 1.7 - t * (9 - ring * 1.4)), near = 0.65 + 0.35 * Math.sin(s * TAU + 0.8);
		return g.c(ring / 4.0, Math.max(0, 1 - ring / 4.0) * (0.45 + 0.55 * band) * near, 0.75 - ring * 0.24);
	}

	private static void fireworks(Glow g, double p, int seed) {
		double t = g.t;
		if (p < 0.1) g.shine(0, 0.9, 0, 2.2, g.c(0.5, 1 - p * 10, 0.6));
		for (int k = 0; k < 3; k++) {
			double start = k * 0.26, rise = 0.42, a = r(k, 1, seed) * TAU, lean = 0.35 + r(k, 2, seed) * 0.5, top = 2.1 + r(k, 3, seed) * 1.2 + (k == 1 ? 0.6 : 0);
			double x = Math.cos(a) * lean, z = Math.sin(a) * lean, at = (t - start) / rise;
			double mix = k / 2.0;
			if (at < 0) continue;
			if (at < 1) {
				double head = out(at);
				g.ribbon(14, false, s -> {
					double h = Math.max(0, head - s * 0.35);
					return v(x * h, 0.6 + (top - 0.6) * h, z * h);
				}, s -> 0.045 * (1 - s), s -> g.c(mix, 1 - s, 0.6 * (1 - s)));
				g.dot(Shape.SPARK, x * head, 0.6 + (top - 0.6) * head, z * head, 0.3, g.c(mix, 1, 0.7), t * 9);
				continue;
			}
			double q = (t - start - rise) / (2.4 - 0.52 - rise);
			if (q >= 1) continue;
			g.shine(x, top, z, 1.2 + q * 1.6, g.c(mix, Math.pow(1 - q, 3), 0.6));
			int n = Math.max(8, g.sparkles(44));
			double o = out(q * 1.25), wide = 0.95 + r(k, 4, seed) * 0.35;
			for (int i = 0; i < n; i++) {
				// Even over a ball, whatever the number.
				double up = 1 - (i + 0.5) * 2 / n, flat = Math.sqrt(1 - up * up), turn = i * 2.39996 + k;
				double dx = flat * Math.cos(turn), dz = flat * Math.sin(turn), far = wide * (0.88 + 0.12 * r(i, 5, seed + k));
				double twinkle = q < 0.5 ? 1 : 0.55 + 0.45 * Math.sin(t * 30 + i * 2.1), color = i % 3 == 0 ? 1 - mix : mix;
				double[] a1 = v(x + dx * far * o, top + up * far * o - q * q * 0.9, z + dz * far * o);
				double before = out(Math.max(0, q * 1.25 - 0.2));
				double[] a0 = v(x + dx * far * before, top + up * far * before - Math.pow(Math.max(0, q - 0.16), 2) * 0.9, z + dz * far * before);
				g.halo = 0;
				g.line(a0, a1, 0.026 * (1 - q), g.c(color, 0), g.c(color, end(q, 0.35) * 0.8, 0.2));
				g.halo = 1;
				g.dot(Shape.SPARK, a1[0], a1[1], a1[2], 0.17 * (1 - q * 0.45), g.c(color, end(q, 0.45) * twinkle, 0.45), i);
			}
		}
	}

	private static void ghost(Glow g, double p, int seed) {
		double t = g.t, up = step(0, 1, p) * 1.9 + p * 0.4, alpha = Math.min(1, p * 7) * end(p, 0.55), sway = Math.sin(t * 2.3 + seed) * 0.14 * p * 2, look = g.facing();
		double y = 0.15 + up, cos = Math.cos(look), sin = Math.sin(look);
		ground(g, Math.clamp(p * 2, 0, 1), 1, 0.04);
		// Facing whoever is looking: ahead is its own z.
		UnaryOperator<double[]> to = d -> v(sway + d[2] * cos - d[0] * sin, y + d[1], d[2] * sin + d[0] * cos);
		g.shine(sway, y + 0.75, 0, 2.3, g.c(1, alpha * 0.45));
		int around = g.pieces(28), rings = 12;
		double[][][] at = new double[rings + 1][around + 1][];
		int[][] tint = new int[rings + 1][around + 1];
		for (int i = 0; i <= rings; i++) for (int k = 0; k <= around; k++) {
			double s = (double) i / rings, a = TAU * k / around;
			// A round head and shoulders, then a cloth that frills at the hem.
			double wide = s < 0.4 ? 0.36 * Math.sin(Math.PI / 2 * Math.sqrt(s / 0.4)) : 0.36 + (s - 0.4) * 0.16;
			double frill = Math.pow(Math.max(0, s - 0.45) / 0.55, 1.5), wave = Math.sin(a * 5 + t * 5) * 0.075 * frill;
			at[i][k] = to.apply(v(Math.sin(a) * (wide + wave) + Math.sin(t * 3 - s * 4) * 0.07 * frill, 1.3 - s * 1.15 + Math.sin(a * 5 + 1) * 0.07 * frill, Math.cos(a) * (wide + wave) * 0.85));
			tint[i][k] = g.c(s, alpha * (0.72 - 0.6 * Math.pow(s, 1.6)), 0.25 * (1 - s) * (1 + Math.cos(a)));
		}
		for (int i = 0; i < rings; i++) for (int k = 0; k < around; k++) g.face(at[i][k], at[i + 1][k], at[i + 1][k + 1], at[i][k + 1], tint[i][k], tint[i + 1][k], tint[i + 1][k + 1], tint[i][k + 1]);
		for (int side = -1; side <= 1; side += 2) {
			int n = side;
			g.ribbon(10, false, s -> to.apply(v(n * (0.33 + s * 0.24), 0.86 - s * 0.05 + Math.sin(t * 4 + n) * 0.06 * s, 0.14 + s * 0.16)), s -> 0.15 * (1 - s * 0.65), s -> g.c(s, alpha * 0.55 * (1 - s * 0.6), 0.3));
			double blink = Math.sin(t * 2.1 + 1) > 0.97 ? 0.15 : 1;
			double[] eye = to.apply(v(side * 0.125, 1.02, 0.34));
			g.near = 0.2;
			g.dot(Shape.DISC, eye[0], eye[1], eye[2], 0.125 * (0.3 + 0.7 * blink), g.own(0x0B1020, alpha * 0.95, 0));
			g.dot(Shape.DISC, eye[0], eye[1] + 0.03, eye[2], 0.035 * blink, g.own(0xFFFFFF, alpha, 0));
			g.near = 0;
		}
		double[] mouth = to.apply(v(0, 0.86, 0.35));
		g.near = 0.2;
		g.dot(Shape.DISC, mouth[0], mouth[1], mouth[2], 0.085 + 0.02 * Math.sin(t * 5), g.own(0x0B1020, alpha * 0.85, 0));
		g.near = 0;
		int n = g.sparkles(20);
		for (int i = 0; i < n; i++) {
			double q = Effects.frac(p * 1.6 + r(i, 1, seed)), a = r(i, 2, seed) * TAU + q * 2, w = 0.2 + r(i, 3, seed) * 0.6;
			g.dot(Shape.ORB, Math.cos(a) * w, 0.1 + q * (0.9 + up), Math.sin(a) * w, (0.05 + r(i, 4, seed) * 0.07) * Math.sin(q * Math.PI), g.c(r(i, 5, seed), alpha * 0.8, 0.3));
		}
	}

	private static void confetti(Glow g, double p, int seed) {
		double t = g.t, alpha = end(p, 0.82);
		if (p < 0.12) g.shine(0, 0.9, 0, 2.4, g.c(0.5, 1 - p / 0.12, 0.8));
		int n = g.sparkles(110);
		for (int i = 0; i < n; i++) {
			double a = r(i, 1, seed) * TAU, far = 0.3 + r(i, 2, seed) * 1.5, slow = 1 - Math.exp(-t * 3.2), up = 0.9 + r(i, 3, seed) * 1.9;
			double fall = Math.max(0, t - 0.35 - r(i, 4, seed) * 0.2) * (0.75 + r(i, 5, seed) * 0.5), y = 0.8 + up * slow - fall;
			boolean down = y < 0.03;
			double flutter = down ? 0 : Math.sin(t * 4 + i * 1.3) * 0.09, wide = 0.055 + r(i, 6, seed) * 0.05, spin = down ? i : t * (3 + r(i, 7, seed) * 6) + i;
			int color = i % 7 == 0 ? g.own(0xFFFFFF, alpha, 0) : g.c(r(i, 8, seed), alpha, 0.05 + 0.3 * Math.pow(Math.abs(Math.sin(spin)), 6));
			flake(g, i % 5 == 0 ? Shape.DISC : Shape.SOLID, Math.cos(a) * far * slow + flutter, Math.max(0.03, y), Math.sin(a) * far * slow, wide, i % 5 == 0 ? wide : wide * 1.8, spin * 0.6 + i, down ? Math.PI / 2 : spin, color);
		}
		// A few curling streamers among it.
		for (int k = 0; k < 6; k++) {
			double a = k * TAU / 6 + r(k, 9, seed), slow = 1 - Math.exp(-t * 2.6), far = 0.8 + r(k, 10, seed) * 0.6, y = 1 + (1 + r(k, 11, seed)) * slow - Math.max(0, t - 0.4) * 0.8;
			g.halo = 0;
			g.ribbon(22, false, s -> v(Math.cos(a) * (far * slow - s * 0.4 * slow) + Math.sin(s * 15 + t * 5) * 0.06, Math.max(0.03, y - s * 0.55 * slow), Math.sin(a) * (far * slow - s * 0.4 * slow) + Math.cos(s * 15 + t * 5) * 0.06),
					s -> 0.045, s -> g.c(Effects.frac(a), alpha, 0.1));
			g.halo = 1;
		}
	}

	private static void smoke(Glow g, double p, int seed) {
		double t = g.t, alpha = end(p, 0.45);
		ground(g, Math.clamp(p * 1.7, 0, 1), 1.5, 0.05);
		int n = Math.max(8, g.sparkles(34));
		for (int i = 0; i < n; i++) {
			double late = r(i, 1, seed) * 0.22, q = Math.clamp((p - late) / (1 - late), 0, 1);
			if (q <= 0) continue;
			double a = r(i, 2, seed) * TAU + q * (1.4 + r(i, 3, seed)), far = (0.12 + r(i, 4, seed) * 0.95) * out(q), y = 0.25 + r(i, 5, seed) * 1.1 + q * (0.5 + r(i, 6, seed) * 1.1);
			double size = 0.5 + q * (0.9 + r(i, 7, seed) * 0.7);
			g.dot(i % 3 == 0 ? Shape.PUFF : Shape.NEBULA, Math.cos(a) * far, y, Math.sin(a) * far, size * (i % 3 == 0 ? 0.6 : 1.25), g.c(r(i, 8, seed) * 0.6, Math.min(1, q * 7) * alpha * (i % 3 == 0 ? 0.5 : 0.85), -0.62 + r(i, 9, seed) * 0.4), a + q * 1.6);
		}
		// Light caught inside it, and two eyes that open and are gone.
		g.shine(0, 0.95, 0, 1.7, g.c(1, alpha * 0.5 * Math.sin(Math.PI * Math.min(1, p * 2))));
		double open = Math.sin(Math.PI * Math.clamp((p - 0.16) / 0.42, 0, 1));
		if (open > 0) {
			double look = g.facing(), cos = Math.cos(look), sin = Math.sin(look), y = 1.15 + p * 0.7;
			g.near = 0.9;
			for (int side = -1; side <= 1; side += 2) {
				double x = -side * 0.2 * sin, z = side * 0.2 * cos;
				g.shine(x, y, z, 0.5 * open, g.c(1, 0.8, 0.2));
				g.along(Shape.LEAF, x, y, z, x * 0.8, 0.09, z * 0.8, 0.3, 0.3 * open, g.c(1, 1, 0.65));
			}
			g.near = 0;
		}
		for (int k = 0; k < 4; k++) {
			double from = k * TAU / 4 + r(k, 10, seed);
			g.ribbon(24, false, s -> {
				double a = from + t * 1.8 - s * 2.6, w = 0.3 + out(p) * 0.8 * (1 - s * 0.5);
				return v(Math.cos(a) * w, 0.2 + p * 1.5 + s * 0.7, Math.sin(a) * w);
			}, s -> 0.05 * Effects.drop(s), s -> g.c(s, alpha * 0.6 * (1 - s), 0.1));
		}
		sparks(g, 16, p, 0.8, 1.2, 0.1, seed);
	}

	private static void frost(Glow g, double p, int seed) {
		double grow = out(p * 5.5), melt = step(0.62, 1, p), alpha = 1 - melt;
		burst(g, p, 0.7, 1.7);
		int n = 11;
		for (int i = 0; i < n; i++) {
			double a = TAU * i / n + r(i, 1, seed) * 0.4, inner = i % 2 == 0 ? 0.22 : 0.55, lean = 0.25 + inner * 0.7, tall = (i % 2 == 0 ? 1.15 : 0.7) * (0.75 + r(i, 2, seed) * 0.5) * Math.clamp(grow * 1.3 - r(i, 3, seed) * 0.3, 0, 1);
			double x = Math.cos(a) * inner, z = Math.sin(a) * inner, dx = Math.cos(a) * lean, dz = Math.sin(a) * lean, wide = 0.12 + r(i, 4, seed) * 0.06;
			double sink = melt * 0.35;
			// A six-sided crystal: a stem and a point.
			double[][] low = new double[6][], high = new double[6][];
			double[] tip = v(x + dx * tall, tall - sink, z + dz * tall);
			for (int k = 0; k < 6; k++) {
				double b = TAU * k / 6 + a, c = Math.cos(b) * wide, s = Math.sin(b) * wide;
				low[k] = v(x + c * 0.7, -0.02 - sink, z + s * 0.7);
				high[k] = v(x + dx * tall * 0.62 + c, tall * 0.62 - sink, z + dz * tall * 0.62 + s);
			}
			for (int k = 0; k < 6; k++) {
				int m = (k + 1) % 6;
				double b = TAU * (k + 0.5) / 6 + a, nx = Math.cos(b), nz = Math.sin(b);
				if (g.away(high[k], nx, 0.1, nz)) continue;
				int foot = g.soft(0, alpha * 0.75, nx, 0.15, nz), mid = g.soft(0.5, alpha * 0.9, nx, 0.4, nz), top = g.c(1, alpha, 0.5);
				g.face(low[k], high[k], high[m], low[m], foot, mid, mid, foot);
				g.face(high[k], tip, tip, high[m], mid, top, top, mid);
			}
			double glint = Math.pow(Math.max(0, Math.sin(g.t * 5 + i * 1.9)), 12);
			g.dot(Shape.SPARK, tip[0], tip[1], tip[2], 0.3 * glint * alpha + 0.02, g.c(1, alpha, 0.8));
		}
		int flakes = g.sparkles(34);
		for (int i = 0; i < flakes; i++) {
			double a = r(i, 5, seed) * TAU + p, far = (0.4 + r(i, 6, seed) * 1.5) * out(p * 1.4), y = 0.5 + r(i, 7, seed) * 0.9 + out(p * 1.6) * r(i, 8, seed) * 1.1 - p * p * 0.9;
			g.dot(Shape.SNOW, Math.cos(a) * far, Math.max(0.06, y), Math.sin(a) * far, 0.1 + r(i, 9, seed) * 0.14, g.c(r(i, 10, seed), end(p, 0.6), 0.35), g.t * (r(i, 11, seed) - 0.5) * 4);
		}
		for (int i = 0; i < 6; i++) g.dot(Shape.PUFF, Math.cos(i * TAU / 6) * out(p) * 1.3, 0.22, Math.sin(i * TAU / 6) * out(p) * 1.3, 0.6 + p * 0.7, g.c(1, 0.22 * alpha, 0.5), i);
	}

	private static void seal(Glow g, double p, int seed) {
		double t = g.t, open = out(p * 3), alpha = Math.min(1, p * 8) * end(p, 0.68), wide = 1.15 * open, y = 0.05;
		double[][] rings = {{1, 0.03, 0.5}, {0.86, 0.014, -0.8}, {0.48, 0.022, 1.2}};
		for (double[] k : rings) g.ribbon(60, true, Effects.ring(wide * k[0], y, t * k[2]), s -> k[1], s -> g.c(k[0], alpha, 0.35 + 0.4 * Effects.glint(s * TAU * 2 - t * 5, 6)));
		// Two triangles turning against each other, and runes round the rim.
		for (int k = 0; k < 2; k++) {
			double turn = t * (k == 0 ? 0.8 : -0.8) + k * Math.PI / 3;
			for (int i = 0; i < 3; i++) {
				double a = turn + TAU * i / 3, b = a + TAU / 3, w = wide * 0.86;
				g.line(v(Math.cos(a) * w, y, Math.sin(a) * w), v(Math.cos(b) * w, y, Math.sin(b) * w), 0.018, g.c(k, alpha * 0.85, 0.3), g.c(k, alpha * 0.85, 0.3));
			}
		}
		for (int i = 0; i < 12; i++) {
			double a = TAU * i / 12 - t * 0.5, ca = Math.cos(a), sa = Math.sin(a), h = 0.1;
			g.plane(Effects.RUNES[(i + seed % 6) % 6], ca * wide * 1.14, y, sa * wide * 1.14, -sa * h, 0, ca * h, ca * h, 0, sa * h, g.c(i / 11.0, alpha, 0.4));
		}
		// The light standing on it.
		double tall = 2.7 * out(p * 2.2);
		g.sheet(44, Effects.ring(wide * 0.86, y, 0), Effects.ring(wide * 0.8, tall, 0), s -> g.c(0.2, alpha * (0.34 + 0.2 * Math.sin(s * TAU * 9 + t * 4)), 0.3), s -> g.c(1, 0));
		g.sheet(30, Effects.ring(wide * 0.48, y, 0), Effects.ring(wide * 0.42, tall * 1.15, 0), s -> g.c(0.8, alpha * 0.4, 0.4), s -> g.c(1, 0));
		g.shine(0, 0.6, 0, 2.4, g.c(0.4, alpha * 0.4, 0.4));
		int n = g.sparkles(26);
		for (int i = 0; i < n; i++) {
			double q = Effects.frac(p * 1.5 + r(i, 1, seed)), a = r(i, 2, seed) * TAU + t * 0.6, w = wide * (0.2 + r(i, 3, seed) * 0.6), size = 0.14 + r(i, 4, seed) * 0.1;
			g.dot(i % 3 == 0 ? Shape.SPARK : Effects.RUNES[i % 6], Math.cos(a) * w, 0.1 + q * 2.3, Math.sin(a) * w, size, g.c(q, fade(q) * alpha, 0.4), 0);
		}
	}

	private static void hearts(Glow g, double p, int seed) {
		burst(g, p, 1, 1.3);
		double t = g.t, big = Math.min(1, p * 7) * (1 + 0.2 * Math.max(Effects.glint(t * 6, 10), 0.6 * Effects.glint(t * 6 - 1.2, 10))), gone = step(0.34, 0.5, p);
		if (gone < 1) {
			double y = 1.15 + p * 0.5;
			g.shine(0, y, 0, 1.9 * big, g.c(0.2, 0.6 * (1 - gone), 0.2));
			g.dot(Shape.HEART, 0, y, 0, 1.05 * big * (1 + gone * 0.5), g.c(0, 1 - gone, 0.08 + gone * 0.4), Math.sin(t * 3) * 0.08);
		}
		double q = Math.clamp((p - 0.3) / 0.7, 0, 1);
		int n = g.sparkles(40);
		for (int i = 0; i < n; i++) {
			// Half go straight away; the rest when the big one bursts.
			double k = i % 2 == 0 ? p : q;
			if (k <= 0) continue;
			double a = r(i, 1, seed) * TAU, far = (0.3 + r(i, 2, seed) * 1.05) * out(k * 1.6), y = 0.7 + r(i, 3, seed) * 0.8 + k * (0.7 + r(i, 4, seed) * 1.2);
			g.dot(Shape.HEART, Math.cos(a) * far + Math.sin(t * 2.4 + i) * 0.07, y, Math.sin(a) * far, (0.17 + r(i, 5, seed) * 0.22) * Math.min(1, k * 7), g.c(r(i, 6, seed), end(k, 0.55), 0.12), Math.sin(t * 2.6 + i * 2) * 0.35);
		}
		sparks(g, 14, p, 1, 1.2, 0.12, seed);
	}

	private static void inferno(Glow g, double p, int seed) {
		double t = g.t, alpha = end(p, 0.6), rise = out(p * 2.4);
		burst(g, p, 0.8, 1.5);
		g.shine(0, 0.8, 0, 2.8, g.c(0.2, alpha * 0.55));
		// A twisting column with fire running round its foot.
		int n = Math.max(12, g.sparkles(84));
		for (int i = 0; i < n; i++) {
			double s = r(i, 1, seed), q = Effects.frac(p * 2.2 + s), a = i * 2.4 + t * 4.5 + q * 3, w = 0.46 * (1 - q * 0.65), y = 0.18 + q * 2.1 * rise;
			double size = (0.95 - q * 0.5) * (0.75 + r(i, 2, seed) * 0.5) * Math.min(1, p * 9);
			g.dot(Shape.FLAME, Math.cos(a) * w, y, Math.sin(a) * w, size, g.c(1 - q * 0.85, alpha * (1 - q * 0.55) * 0.85, 0.35 * (1 - q) * (1 - q)), Math.sin(t * 9 + i) * 0.18);
		}
		for (int i = 0; i < 14; i++) {
			double a = TAU * i / 14, w = 0.3 + out(p * 1.6) * 1.05, size = (0.62 + 0.16 * Math.sin(t * 11 + i * 2)) * (1 - step(0.3, 0.75, p));
			g.dot(Shape.FLAME, Math.cos(a) * w, size * 0.4, Math.sin(a) * w, size, g.c(0.5, 0.85, 0.15), Math.sin(t * 8 + i) * 0.15);
		}
		for (int k = 0; k < 3; k++) {
			double from = k * TAU / 3;
			g.ribbon(28, false, s -> {
				double a = from + t * 6 - s * 3.4, h = Math.max(0, rise * 2.4 - s * 1.5);
				return v(Math.cos(a) * (0.62 - h * 0.15), h, Math.sin(a) * (0.62 - h * 0.15));
			}, s -> 0.09 * Effects.drop(s), s -> g.c(1 - s, alpha * (1 - s), 0.4 * (1 - s)));
		}
		int embers = g.sparkles(30);
		for (int i = 0; i < embers; i++) {
			double q = Effects.frac(p * 1.4 + r(i, 3, seed)), a = r(i, 4, seed) * TAU + q * 1.6, w = 0.25 + q * (0.4 + r(i, 5, seed) * 0.8);
			g.dot(Shape.ORB, Math.cos(a) * w, 0.3 + q * 2.8, Math.sin(a) * w, 0.05 + r(i, 6, seed) * 0.05, g.c(r(i, 7, seed), alpha * fade(q), 0.35));
		}
	}
}
