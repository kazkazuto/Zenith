package dev.zenith.cape;

/**
 * The capes Zenith draws itself: no files, a loop of {@link #FRAMES} frames worked out from the pixel's place
 * and the time. Each is a function of (x across, y down, phase), so it loops without a seam.
 */
final class Procedural implements CapeSource {
	static final int FRAMES = 24;
	static final String[] IDS = {"aurora", "lava", "prism", "galaxy", "sakura", "ember", "matrix"};

	private final String id;
	private final int[][][] cache = new int[2][FRAMES][];

	Procedural(String id) {
		this.id = id;
	}

	@Override
	public int frames() {
		return FRAMES;
	}

	@Override
	public int durationMs(int frame) {
		return id.equals("matrix") ? 70 : 90;
	}

	@Override
	public synchronized int[] frame(boolean longShape, int f) {
		f = Math.floorMod(f, FRAMES);
		int s = longShape ? 1 : 0;
		if (cache[s][f] == null) cache[s][f] = make(id, WIDTH, CapeSource.height(longShape), f);
		return cache[s][f];
	}

	static int[] make(String id, int w, int h, int f) {
		double p = 2 * Math.PI * f / FRAMES;
		int[] out = new int[w * h];
		switch (id) {
			case "aurora" -> aurora(out, w, h, p);
			case "lava" -> lava(out, w, h, p);
			case "prism" -> prism(out, w, h, p);
			case "galaxy" -> galaxy(out, w, h, p, f);
			case "sakura" -> sakura(out, w, h, p);
			case "ember" -> ember(out, w, h, p, f);
			case "matrix" -> matrix(out, w, h, f);
			default -> java.util.Arrays.fill(out, 0xFF808080);
		}
		return out;
	}

	// ------------------------------------------------------------------ helpers

	static int abgr(double r, double g, double b) {
		int ri = (int) Math.max(0, Math.min(255, r)), gi = (int) Math.max(0, Math.min(255, g)), bi = (int) Math.max(0, Math.min(255, b));
		return 0xFF000000 | bi << 16 | gi << 8 | ri;
	}

	static int hash(int x, int y, int z) {
		int h = x * 374761393 + y * 668265263 + z * 1274126177;
		h = (h ^ (h >>> 13)) * 1274126177;
		return h ^ (h >>> 16);
	}

	static double rnd(int x, int y, int z) {
		return (hash(x, y, z) & 0xFFFFFF) / (double) 0x1000000;
	}

	static int hsv(double hue, double s, double v) {
		hue -= Math.floor(hue);
		double h = hue * 6;
		int i = (int) h;
		double f = h - i, pp = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
		double r, g, b;
		switch (i % 6) {
			case 0 -> { r = v; g = t; b = pp; }
			case 1 -> { r = q; g = v; b = pp; }
			case 2 -> { r = pp; g = v; b = t; }
			case 3 -> { r = pp; g = q; b = v; }
			case 4 -> { r = t; g = pp; b = v; }
			default -> { r = v; g = pp; b = q; }
		}
		return abgr(r * 255, g * 255, b * 255);
	}

	// ------------------------------------------------------------------ designs

	private static void aurora(int[] o, int w, int h, double p) {
		double[][] cols = {{60, 255, 160}, {40, 200, 255}, {170, 100, 255}};
		for (int y = 0; y < h; y++) {
			double v = y / (double) h;
			for (int x = 0; x < w; x++) {
				double u = x / (double) w;
				double r = 8 + 10 * v, g = 14 + 12 * v, b = 38 + 30 * v;
				for (int k = 0; k < 3; k++) {
					double c = 0.5 + 0.28 * Math.sin(2 * Math.PI * (v * 0.8 + k / 3.0) + p * (k % 2 == 0 ? 1 : -1));
					double d = (u - c) / (0.10 + 0.04 * k);
					double a = Math.exp(-d * d) * (0.55 + 0.45 * Math.sin(v * 9 + p * 2 + k * 2)) * (1 - 0.5 * v);
					r += cols[k][0] * a;
					g += cols[k][1] * a;
					b += cols[k][2] * a;
				}
				o[y * w + x] = abgr(r, g, b);
			}
		}
	}

	private static void lava(int[] o, int w, int h, double p) {
		for (int y = 0; y < h; y++) {
			double v = y / (double) h * 6;
			for (int x = 0; x < w; x++) {
				double u = x / (double) w * 6;
				double c = Math.abs(Math.sin(u * 1.6 + Math.sin(v * 1.2 + p) * 1.4) * Math.sin(v * 1.7 + Math.sin(u * 1.1 - p) * 1.2));
				double glow = Math.pow(1 - c, 10) * (0.8 + 0.2 * Math.sin(p * 2 + u));
				double hot = Math.pow(1 - c, 28);
				double r = 30 + 40 * (1 - c) + 225 * glow + 30 * hot;
				double g = 10 + 14 * (1 - c) + 110 * glow + 140 * hot;
				double b = 8 + 4 * glow + 60 * hot;
				o[y * w + x] = abgr(r, g, b);
			}
		}
	}

	private static void prism(int[] o, int w, int h, double p) {
		for (int y = 0; y < h; y++) {
			double v = y / (double) h;
			for (int x = 0; x < w; x++) {
				double u = x / (double) w;
				double hue = u * 0.55 + v * 0.7 + p / (2 * Math.PI);
				double band = 0.88 + 0.12 * Math.sin((u * 3 + v * 5) * Math.PI * 2 + p);
				o[y * w + x] = hsv(hue, 0.72, band);
			}
		}
	}

	private static void galaxy(int[] o, int w, int h, double p, int f) {
		for (int y = 0; y < h; y++) {
			double v = y / (double) h;
			for (int x = 0; x < w; x++) {
				double u = x / (double) w;
				double n = 0.5 + 0.5 * Math.sin(u * 5 + Math.sin(v * 4 + p) * 1.6 + Math.sin(u * 9 - v * 3 - p) * 0.6);
				double m = 0.5 + 0.5 * Math.sin(v * 6 - u * 3 + Math.sin(u * 7 + p) * 1.2);
				double r = 14 + 90 * n * m + 40 * m, g = 8 + 24 * n, b = 44 + 120 * n + 50 * m;
				double star = rnd(x / 2, y / 2, 7);
				if (star > 0.992) {
					double tw = 0.5 + 0.5 * Math.sin(p + star * 400);
					double a = 140 + 115 * tw;
					r += a;
					g += a;
					b += a;
				}
				o[y * w + x] = abgr(r, g, b);
			}
		}
	}

	private static void sakura(int[] o, int w, int h, double p) {
		for (int y = 0; y < h; y++) {
			double v = y / (double) h;
			for (int x = 0; x < w; x++) {
				double u = x / (double) w;
				double sh = 0.5 + 0.5 * Math.sin(u * 4 + v * 3 + p);
				o[y * w + x] = abgr(252 - 14 * v - 6 * sh, 208 - 52 * v - 6 * sh, 222 - 36 * v - 4 * sh);
			}
		}
		for (int k = 0; k < 34; k++) {
			double x0 = rnd(k, 1, 1) * w, speed = 1 + (int) (rnd(k, 2, 1) * 2), ph = rnd(k, 3, 1);
			double py = ((ph + speed * p / (2 * Math.PI)) % 1.0) * (h + 20) - 10;
			double px = x0 + Math.sin(p * speed + k) * 10;
			double ang = p * speed + k, ca = Math.cos(ang), sa = Math.sin(ang);
			double rx = 7 + 3 * rnd(k, 4, 1), ry = 3.5 + 1.5 * rnd(k, 5, 1);
			boolean light = k % 3 != 0;
			for (int dy = -9; dy <= 9; dy++)
				for (int dx = -9; dx <= 9; dx++) {
					double a = dx * ca + dy * sa, b = -dx * sa + dy * ca;
					if ((a * a) / (rx * rx) + (b * b) / (ry * ry) > 1) continue;
					int xx = (int) Math.round(px + dx), yy = (int) Math.round(py + dy);
					if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue;
					o[yy * w + xx] = light ? abgr(255, 236, 242) : abgr(236, 120, 160);
				}
		}
	}

	private static void ember(int[] o, int w, int h, double p, int f) {
		for (int y = 0; y < h; y++) {
			double v = y / (double) h, up = Math.pow(v, 2.2);
			for (int x = 0; x < w; x++) {
				double u = x / (double) w;
				double fl = 0.5 + 0.5 * Math.sin(u * 14 + p * 2 + Math.sin(v * 9 - p * 3) * 2);
				double a = Math.min(1, up * (0.7 + 0.5 * fl));
				o[y * w + x] = abgr(12 + 243 * a, 4 + 110 * a * a, 4 + 18 * a * a * a);
			}
		}
		for (int k = 0; k < 46; k++) {
			double x0 = rnd(k, 1, 2) * w, speed = 1 + (int) (rnd(k, 2, 2) * 2), ph = rnd(k, 3, 2);
			double py = h - ((ph + speed * p / (2 * Math.PI)) % 1.0) * (h + 10);
			double px = x0 + Math.sin(p * speed + k) * 6, life = 1 - Math.max(0, Math.min(1, py / h)) * 0.0;
			int r = 2 + (int) (rnd(k, 4, 2) * 2);
			for (int dy = -r; dy <= r; dy++)
				for (int dx = -r; dx <= r; dx++) {
					double d = Math.sqrt(dx * dx + dy * dy);
					if (d > r) continue;
					int xx = (int) Math.round(px + dx), yy = (int) Math.round(py + dy);
					if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue;
					double a = (1 - d / (r + 0.5)) * 255 * life;
					o[yy * w + xx] = abgr(255, 190 + a * 0.2, 80 + a * 0.3);
				}
		}
	}

	private static void matrix(int[] o, int w, int h, int f) {
		int cell = 10, cols = w / cell, rows = h / cell + 1;
		for (int y = 0; y < h; y++)
			for (int x = 0; x < w; x++) o[y * w + x] = abgr(2, 10, 4);
		for (int c = 0; c < cols; c++) {
			int speed = 1 + (int) (rnd(c, 1, 3) * 2);
			int head = (int) ((rnd(c, 2, 3) * rows + f * speed * rows / (double) FRAMES) % rows);
			int trail = 6 + (int) (rnd(c, 3, 3) * 12);
			for (int t = 0; t < trail; t++) {
				int row = Math.floorMod(head - t, rows);
				double a = 1 - t / (double) trail;
				// a glyph: a few lit strokes in the cell, changing as it falls
				for (int sy = 0; sy < cell; sy++)
					for (int sx = 0; sx < cell - 2; sx++) {
						int z = hash(c, row * 31 + sy / 3, 11 + (f + t) / 3) & 7;
						boolean on = (sx % 3 == 1 || sy % 4 == 2) && z < 5;
						if (!on) continue;
						int x = c * cell + 1 + sx, y = row * cell + sy;
						if (x >= w || y >= h) continue;
						o[y * w + x] = t == 0 ? abgr(210, 255, 220) : abgr(20 + 20 * a, 80 + 175 * a, 40 + 60 * a);
					}
			}
		}
	}
}
