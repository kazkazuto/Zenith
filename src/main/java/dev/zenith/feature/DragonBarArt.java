package dev.zenith.feature;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.system.MemoryUtil;

import com.mojang.blaze3d.platform.NativeImage;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

/**
 * Each dragon's own boss bar: its colors, what moves along the bar and the animated piece at either end. Everything is
 * drawn a GUI pixel at a time over the vanilla bar's width, with the lost part draining away pale.
 * <p>
 * A bar is thousands of little rectangles. Handing those to the game one by one costs frames, so each is painted into a
 * small picture of its own about thirty times a second, and the game draws that once.
 */
final class DragonBarArt {
	static final int WIDTH = 182;
	private static final int END_W = 20, END_H = 17;

	enum Dragon {
		PROTECTOR(0x99978B, 0x99978B, 0xc9c6b8),
		OLD(0xd9c98a, 0x7a6a42, 0xfff3c4),
		UNSTABLE(0xb212e3, 0x3c0752, 0xf0a0ff),
		STRONG(0xff9a3c, 0x2e0c10, 0xffd060),
		WISE(0x35a8ff, 0x08264f, 0x8fd8ff),
		YOUNG(0xdde4f0, 0x59677e, 0xffffff),
		SUPERIOR(0xf2df11, 0x5a4a00, 0xffffc0),
		GOLDEN(0xffd23a, 0x5a2e00, 0xfff6c8),
		ARCANE(0x8f7bff, 0x160c48, 0xffffff),
		CHAOTIC(0x7346d2, 0x1c0a3c, 0xff60e0),
		BERSERK(0xb81026, 0x22010a, 0xff8080);

		/** The name's color, the empty part of the bar and the highlight. */
		final int color, empty, light;

		Dragon(int color, int empty, int light) {
			this.color = color;
			this.empty = empty;
			this.light = light;
		}

		private int fill() {
			return this == PROTECTOR ? 0x99978B : this == GOLDEN ? 0xffb400 : color;
		}

		static Dragon of(String name) {
			for (Dragon d : values()) {
				String n = d.name().charAt(0) + d.name().substring(1).toLowerCase(java.util.Locale.ROOT) + " Dragon";
				if (name.contains(n)) return d;
			}
			return null;
		}
	}

	/** The picture's size, and where the bar's corner is in it: room around for the ends and sparks. */
	private static final int PICTURE_W = 230, PICTURE_H = 40, LEFT = 24, TOP = 14;
	/** How long a picture is kept before it's painted again. */
	private static final long FRAME_NANOS = 33_000_000;

	/** One dragon's picture. */
	private static final class Picture {
		final Identifier id;
		final DynamicTexture texture;
		long at;

		Picture(Dragon dragon) {
			id = Identifier.fromNamespaceAndPath("zenith", "dragon_bar/" + dragon.name().toLowerCase(java.util.Locale.ROOT));
			texture = new DynamicTexture(() -> "Zenith dragon bar", PICTURE_W, PICTURE_H, true);
			Minecraft.getInstance().getTextureManager().register(id, texture);
		}
	}

	private static final Map<Dragon, Picture> PICTURES = new EnumMap<>(Dragon.class);

	// The picture being painted; everything runs on the render thread.
	/** Its pixels as 0xAARRGGBB. */
	private static final int[] CANVAS = new int[PICTURE_W * PICTURE_H];
	private static final int x = LEFT, y = TOP;
	private static int w;
	private static double t;

	private DragonBarArt() {
	}

	/** Draws the bar with its top-left at {@code left, top}; {@code shown} and {@code trail} are its eased lengths. */
	static void draw(GuiGraphicsExtractor g, int left, int top, Dragon dragon, float shown, float trail) {
		Picture picture = PICTURES.computeIfAbsent(dragon, Picture::new);
		long now = System.nanoTime();
		if (picture.at == 0 || now - picture.at >= FRAME_NANOS) {
			picture.at = now;
			paint(dragon, now / 1e9, shown, trail);
			upload(picture);
		}
		g.blit(RenderPipelines.GUI_TEXTURED, picture.id, left - LEFT, top + 1 - TOP, 0f, 0f, PICTURE_W, PICTURE_H, PICTURE_W, PICTURE_H);
	}

	private static void upload(Picture picture) {
		NativeImage image = picture.texture.getPixels();
		if (image == null) return;
		var out = MemoryUtil.memIntBuffer(image.getPointer(), CANVAS.length);
		// The texture wants red and blue the other way round.
		for (int i = 0; i < CANVAS.length; i++) {
			int c = CANVAS[i];
			out.put(i, c & 0xFF00FF00 | (c >> 16 & 0xFF) | (c & 0xFF) << 16);
		}
		picture.texture.upload();
	}

	private static void paint(Dragon dragon, double time, float shown, float trail) {
		Arrays.fill(CANVAS, 0);
		t = time;
		w = Math.round(WIDTH * shown);
		int tw = Math.round(WIDTH * trail);
		r(x - 1, y - 1, WIDTH + 2, 9, 0x050508, 1);
		r(x, y, WIDTH, 7, dragon.empty, 0.7);
		if (tw > w) {
			r(x + w, y, tw - w, 7, dragon.fill(), 1);
			r(x + w, y + 1, tw - w, 5, 0xffffff, 0.6);
		}
		r(x, y, w, 7, dragon.fill(), 1);
		r(x, y + 1, w, 1, 0xffffff, 0.32);
		r(x, y + 5, w, 2, 0x000000, 0.25);
		effects(dragon);
		if (w > 1 && w < WIDTH) r(x + w - 1, y, 1, 7, 0xffffff, 0.8);
		ends(dragon);
	}

	private static void r(double a, double b, double width, double height, int color, double alpha) {
		int al = (int) Math.round(Math.max(0, Math.min(1, alpha)) * 255);
		if (al == 0 || width <= 0 || height <= 0) return;
		int i = (int) Math.round(a), j = (int) Math.round(b);
		int right = Math.min(PICTURE_W, i + (int) Math.round(width)), bottom = Math.min(PICTURE_H, j + (int) Math.round(height));
		for (int row = Math.max(0, j); row < bottom; row++) {
			for (int col = Math.max(0, i); col < right; col++) blend(row * PICTURE_W + col, color, al);
		}
	}

	/** Lays one color over what the pixel already has. */
	private static void blend(int at, int color, int al) {
		int under = CANVAS[at], below = under >>> 24;
		if (al == 255 || below == 0) {
			CANVAS[at] = al << 24 | color;
			return;
		}
		int kept = below * (255 - al) / 255, alpha = al + kept;
		int red = ((color >> 16 & 0xFF) * al + (under >> 16 & 0xFF) * kept) / alpha;
		int green = ((color >> 8 & 0xFF) * al + (under >> 8 & 0xFF) * kept) / alpha;
		int blue = ((color & 0xFF) * al + (under & 0xFF) * kept) / alpha;
		CANVAS[at] = alpha << 24 | red << 16 | green << 8 | blue;
	}

	/** A rectangle measured from the bar's corner, cut off where the health ends. */
	private static void p(double u, double v, double width, double height, int color, double alpha) {
		double s = Math.max(0, u), e = Math.min(w, u + width);
		if (e > s) r(x + s, y + v, e - s, height, color, alpha);
	}

	/** A soft slanted band of light. */
	private static void band(double at, int half, double alpha, int color) {
		for (int i = -half; i < half; i++) {
			for (int row = 0; row < 7; row++) p(Math.round(at + i + (6 - row) / 2.0), row, 1, 1, color, alpha * (1 - Math.abs(i) / (double) half));
		}
	}

	private static double wave(double q) {
		return 0.5 + 0.5 * Math.sin(q * 6.283);
	}

	/** A made-up number from 0 to 1 that stays the same for the same seed. */
	private static double n(double seed) {
		double v = Math.sin(seed * 127.1) * 43758.5;
		return v - Math.floor(v);
	}

	private static int floor(double v) {
		return (int) Math.floor(v);
	}

	private static void effects(Dragon dragon) {
		switch (dragon) {
			case PROTECTOR -> {
				for (int i = 0; i < 14; i++) {
					p(i * 13, 0, 1, 3, 0x000000, 0.45);
					p(i * 13 + 6, 4, 1, 3, 0x000000, 0.45);
					p(i * 13 + 2 + floor(n(i) * 8), 1 + floor(n(i + 9) * 4), 2, 1, 0x000000, 0.3);
				}
				p(0, 3, WIDTH, 1, 0x000000, 0.35);
				band(t * 0.4 % 1 * 230 - 24, 14, 0.5, 0xffffff);
			}
			case OLD -> {
				for (int i = 0; i < 20; i++) {
					p(floor((n(i) + t * 0.03) % 1 * WIDTH), floor(n(i + 40) * 5 + wave(t * 0.4 + n(i)) * 1.5), 1, 1,
							i % 3 != 0 ? 0xfff8dc : 0x3d5a2a, 0.5 + 0.5 * wave(t + n(i)));
				}
				for (int i = 0; i < 6; i++) {
					int u = floor(n(i + 5) * WIDTH);
					p(u, 0, 1, 3, 0x4a3b1c, 0.7);
					p(u + 1, 2, 1, 3, 0x4a3b1c, 0.7);
				}
			}
			case UNSTABLE -> {
				for (int b = 0; b < 3; b++) {
					int q = floor(t * 11) * 7 + b * 31;
					if (n(q) < 0.3) continue;
					int u = floor(n(q + 1) * w), v = 3;
					for (int i = 0; i < 9 && u <= w; i++, u += 2) {
						int next = (int) Math.max(-3, Math.min(9, v + Math.round((n(q + 2 + i) - 0.5) * 7)));
						r(x + u, y + Math.min(v, next), 1, Math.abs(next - v) + 1, 0xfff0ff, 1);
						r(x + u - 1, y + next, 3, 1, 0xf080ff, 0.45);
						v = next;
					}
				}
				band(t * 0.9 % 1 * 200, 10, 0.35, dragon.light);
			}
			case STRONG -> strong();
			case WISE -> {
				for (int u = 0; u < w; u++) p(u, Math.round(wave(u / 40.0 - t * 0.45) * 4) + 1, 1, 2, 0x8fd8ff, 0.65);
				for (int i = 0; i < 18; i++) {
					p(floor((n(i) + t * 0.14) % 1 * WIDTH), floor(n(i + 9) * 6), 1, 1, 0xffffff, wave(t + n(i)));
				}
				for (int i = 0; i < 8; i++) {
					double q = (t * 0.45 + n(i)) % 1;
					int u = floor(n(i + 20) * WIDTH);
					if (u < w) r(x + u, y + Math.round(1 - q * 7), 1, 1, 0x8fd8ff, 1 - q);
				}
			}
			case YOUNG -> {
				for (int i = 0; i < 18; i++) {
					double speed = 0.8 + i % 3 * 0.4;
					int u = floor((n(i) + t * speed) % 1 * (WIDTH + 40)) - 20, v = i * 3 % 7, length = 9 + i % 3 * 8;
					int color = i % 3 == 0 ? 0x8ee88a : i % 3 == 1 ? 0xc8ffc0 : 0xffffff;
					for (int j = 0; j < length; j++) p(u + j, v, 1, 1, color, j / (double) length);
				}
			}
			case SUPERIOR -> {
				double at = t * 0.55 % 1 * 260 - 40;
				band(at, 12, 0.95, 0xffffff);
				int[] prism = {0xff9a9a, 0x9ad0ff, 0xc0ff9a};
				for (int i = 0; i < 3; i++) band(at - 16 - i * 7, 5, 0.75, prism[i]);
				for (int i = 0; i < 12; i++) {
					double s = wave(t * 1.3 + n(i + 11));
					int u = floor(n(i) * WIDTH), v = floor(n(i + 5) * 7);
					if (s > 0.75 && u < w) {
						r(x + u - 2, y + v, 5, 1, 0xffffff, (s - 0.75) * 4);
						r(x + u, y + v - 2, 1, 5, 0xffffff, (s - 0.75) * 4);
					}
				}
			}
			case GOLDEN -> {
				p(0, 0, WIDTH, 1, 0xfff2a0, 0.95);
				p(0, 1, WIDTH, 1, 0xffd84a, 0.9);
				p(0, 4, WIDTH, 1, 0xc87800, 0.8);
				p(0, 5, WIDTH, 2, 0x8a4a00, 0.85);
				for (int i = 0; i < WIDTH; i += 9) p(i + 4, 2, 3, 2, 0xffe680, 0.5);
				band(t * 0.45 % 1 * 250 - 30, 18, 0.9, 0xfffbe6);
				band(t * 0.45 % 1 * 250 - 55, 4, 0.7, 0xffffff);
				for (int i = 0; i < 30; i++) {
					double q = (t * 0.5 + n(i)) % 1;
					int u = floor(n(i + 3) * WIDTH);
					if (u < w) r(x + u, y + Math.round(q * 16 - 6), 1, n(i) > 0.5 ? 2 : 1, q < 0.5 ? 0xfff6c8 : 0xffc21a, wave(q));
				}
			}
			case ARCANE -> arcane();
			case CHAOTIC -> {
				int[] colors = {0xff40e0, 0x40e0ff, 0xffe040, 0x60ff80, 0xffffff};
				int frame = floor(t * 7);
				for (int i = 0; i < 34; i++) {
					int q = frame * 37 + i;
					p(floor(n(q) * WIDTH), floor(n(q + 1) * 6), 1 + floor(n(q + 2) * 5), 2, colors[floor(n(q + 3) * 5)], 0.85);
				}
			}
			case BERSERK -> berserk();
		}
	}

	private static void strong() {
		double beat = t * 0.8 % 1;
		int[][] stops = {{142, 24, 48}, {200, 52, 44}, {222, 108, 34}, {236, 166, 48}, {222, 108, 34}, {200, 52, 44}, {142, 24, 48}};
		for (int u = 0; u < w; u++) {
			double q = ((u / (double) WIDTH + 0.06 * Math.sin(t * 1.7 + u / 22.0)) % 1 + 1) % 1 * 6;
			int i = Math.min(5, floor(q));
			double f = q - i;
			int[] c = new int[3];
			for (int j = 0; j < 3; j++) c[j] = (int) Math.round(stops[i][j] + (stops[i + 1][j] - stops[i][j]) * f);
			p(u, 0, 1, 1, shade(c, 1.45), 1);
			p(u, 1, 1, 4, shade(c, 1), 1);
			p(u, 5, 1, 2, shade(c, 0.62), 1);
		}
		// Chevrons of power pushing in from both sides.
		for (int i = 0; i < 12; i++) {
			double m = (i * 9 + t * 26) % 100;
			for (int side = 0; side < 2; side++) {
				double u = side == 0 ? m : WIDTH - 1 - m;
				for (int row = 0; row < 7; row++) {
					int o = 3 - Math.abs(row - 3);
					p(Math.round(u + (side == 0 ? o : -o)), row, 2, 1, 0xffe0a0, 0.22 + 0.25 * (m / 100));
				}
			}
		}
		// The shockwave and the cracks from each strike.
		int reach = floor(beat * 125);
		if (beat < 0.75) {
			double fade = 1 - beat / 0.75;
			for (int u : new int[]{reach - 4, WIDTH - reach}) {
				p(u, 0, 4, 7, 0xffffff, 0.85 * fade);
				p(u + 1, -1, 2, 9, 0xffd060, 0.7 * fade);
			}
		}
		for (int c = 0; c < 2; c++) {
			int v = 3;
			for (int i = 0; i < 22; i++) {
				int u = c == 0 ? i : WIDTH - 1 - i;
				double al = Math.max(0, 1 - beat * 1.6) * (1 - i / 24.0);
				p(u, v, 1, 1, 0xfff6c0, al);
				p(u, v + 1, 1, 1, 0xff8a20, al * 0.7);
				v = (int) Math.max(0, Math.min(5, v + Math.round((n(i + c * 31 + floor(t * 0.8) * 7) - 0.5) * 3)));
			}
		}
		if (beat < 0.1) p(0, 0, WIDTH, 7, 0xffffff, 0.35 * (1 - beat / 0.1));
		for (int i = 0; i < 22; i++) {
			double q = (t * (0.5 + n(i) * 0.5) + n(i + 40)) % 1;
			int u = floor(n(i + 7) * WIDTH);
			if (u < w) r(x + u + Math.round(wave(q + n(i)) * 3), y + Math.round(4 - q * 11), 1, 1, q < 0.35 ? 0xfff0b0 : q < 0.65 ? 0xff9a30 : 0xd0301c, 1 - q);
		}
		if (w > 2) r(x + w - 2, y - 1, 2, 9, 0xffd060, 0.6 + 0.4 * wave(t * 2));
	}

	private static int shade(int[] c, double by) {
		int out = 0;
		for (int v : c) out = out << 8 | (int) Math.max(0, Math.min(255, Math.round(v * by)));
		return out;
	}

	private static final int[][][] RUNES = {
			{{1, 0, 1, 5}, {0, 1, 3, 1}},
			{{0, 0, 3, 1}, {1, 1, 1, 3}, {0, 4, 3, 1}},
			{{0, 0, 1, 3}, {2, 2, 1, 3}, {1, 2, 1, 1}},
			{{1, 0, 1, 1}, {0, 1, 1, 3}, {2, 1, 1, 3}, {1, 4, 1, 1}}};

	private static void arcane() {
		for (int u = 0; u < w; u++) {
			p(u, Math.round(wave(u / 46.0 - t * 0.55) * 4), 1, 3, 0x4fb8ff, 0.55);
			p(u, Math.round(wave(u / 28.0 + t * 0.4) * 5), 1, 2, 0xc48cff, 0.55);
			p(u, Math.round(wave(u / 17.0 - t * 0.9) * 6), 1, 1, 0xffffff, 0.7);
		}
		for (int i = 0; i < 9; i++) {
			int u = floor((i / 9.0 + t * 0.07) % 1 * (WIDTH + 10)) - 5;
			for (int[] part : RUNES[i % 4]) {
				if (u + part[0] >= 0 && u + part[0] + part[2] <= w) {
					r(x + u + part[0], y + 1 + part[1], part[2], part[3], 0xffffff, 0.45 + 0.55 * wave(t * 0.8 + i * 0.23));
				}
			}
		}
		int at = floor(t * 0.6 % 1 * (WIDTH + 60)) - 30;
		for (int j = -10; j < 10; j++) p(at + j, 0, 1, 7, 0xffffff, 0.75 * (1 - Math.abs(j) / 10.0));
		for (int i = 0; i < 14; i++) {
			double q = (t * 0.55 + n(i)) % 1;
			int u = floor(n(i + 30) * WIDTH);
			if (u >= w) continue;
			long yy = y + Math.round(2 - q * 9);
			r(x + u, yy, 1, 1, i % 2 != 0 ? 0x7ad8ff : 0xd9a8ff, 1 - q);
			if (q < 0.4) r(x + u - 1, yy, 3, 1, 0xffffff, 0.6);
		}
		if (w > 3) {
			r(x + w - 3, y - 1, 3, 9, 0x7ad8ff, 0.55);
			r(x + w - 1, y - 2, 1, 11, 0xffffff, 1);
		}
	}

	private static void berserk() {
		double beat = t * 1.3 % 1;
		double s = Math.max(Math.max(0, 1 - beat * 5), 0.8 * Math.max(0, 1 - Math.abs(beat - 0.28) * 7));
		for (int i = 0; i < WIDTH; i += 13) {
			p(i, 0, 2, 7, 0x000000, 0.45);
			p(i + 2, 0, 1, 7, 0xff5060, 0.5);
			p(i, 0, 2, 1, 0xd8dbe2, 0.9);
			p(i, 6, 2, 1, 0xd8dbe2, 0.9);
		}
		for (int i = 0; i < 11; i++) {
			int u = i * 17 + floor(n(i) * 8), v = floor(n(i + 3) * 5) + 1;
			for (int j = 0; j < 7; j++) {
				p(u + j, v, 1, 1, 0xff9060, 0.35 + 0.65 * s);
				v = Math.max(0, Math.min(6, v + (n(i * 9 + j) > 0.5 ? 1 : -1)));
			}
		}
		double cycle = t * 0.9 % 1;
		int at = floor(n(floor(t * 0.9)) * Math.max(10, w - 24));
		if (cycle < 0.45) {
			for (int claw = 0; claw < 3; claw++) {
				for (int j = 0; j < 7 && j <= cycle * 30; j++) {
					double al = 1 - cycle / 0.45;
					p(at + claw * 7 + j, j, 2, 1, 0xffffff, al);
					p(at + claw * 7 + j + 2, j, 1, 1, 0xff3040, al);
				}
			}
		}
		int reach = floor(beat * 91);
		p(91 - reach - 5, 0, 5, 7, 0xff8090, 0.9 * (1 - beat));
		p(91 + reach, 0, 5, 7, 0xff8090, 0.9 * (1 - beat));
		p(0, 0, WIDTH, 7, 0xff2030, 0.55 * s);
		for (int i = 0; i < 16; i++) {
			int u = floor(((n(i) + t * 0.5 * (i % 2 != 0 ? 1 : -1)) % 1 * WIDTH + WIDTH) % WIDTH);
			p(u, floor(n(i + 7) * 6), 1, 2, 0xffd0a0, wave(t * 3 + n(i)));
		}
		if (w > 2) r(x + w - 2, y - 1, 2, 9, 0xffffff, 0.5 + 0.5 * s);
	}

	// ------------------------------------------------------------------ the ends

	/** The end piece being built, -1 where it's see-through; drawn on the left and mirrored on the right. */
	private static final int[] GRID = new int[END_W * END_H];
	/** Loose sparks over the end piece: column, row, color, alpha. */
	private static final double[][] SPARKS = new double[32][4];
	private static int sparks, outline;

	private static void set(double i, double j, int color) {
		int a = (int) Math.round(i), b = (int) Math.round(j);
		if (a >= 0 && a < END_W && b >= 0 && b < END_H) GRID[b * END_W + a] = color;
	}

	private static int at(int i, int j) {
		return i >= 0 && i < END_W && j >= 0 && j < END_H ? GRID[j * END_W + i] : -1;
	}

	private static void box(int i, int j, int width, int height, int color) {
		for (int a = 0; a < width; a++) for (int b = 0; b < height; b++) set(i + a, j + b, color);
	}

	private static void line(int a, int b, int c, int d, int color, int thick) {
		int steps = Math.max(Math.max(Math.abs(c - a), Math.abs(d - b)), 1);
		for (int i = 0; i <= steps; i++) {
			box((int) Math.round(a + (c - a) * i / (double) steps), (int) Math.round(b + (d - b) * i / (double) steps), thick, thick, color);
		}
	}

	/** Paints a picture given as rows of letters; {@code keys} name the colors in order, other letters are skipped. */
	private static void art(int left, int top, String[] rows, String keys, int... colors) {
		for (int j = 0; j < rows.length; j++) {
			for (int i = 0; i < rows[j].length(); i++) {
				int k = keys.indexOf(rows[j].charAt(i));
				if (k >= 0) set(left + i, top + j, colors[k]);
			}
		}
	}

	private static void spark(double i, double j, int color, double alpha) {
		if (sparks == SPARKS.length) return;
		double[] s = SPARKS[sparks++];
		s[0] = i;
		s[1] = j;
		s[2] = color;
		s[3] = alpha;
	}

	private static void ends(Dragon dragon) {
		Arrays.fill(GRID, -1);
		sparks = 0;
		outline = 0x0a0a10;
		switch (dragon) {
			case PROTECTOR -> shield();
			case OLD -> hourglass();
			case UNSTABLE -> crystals();
			case STRONG -> hammer();
			case WISE -> orb();
			case YOUNG -> wing();
			case SUPERIOR -> prism();
			case GOLDEN -> head();
			case ARCANE -> focus();
			case CHAOTIC -> glitch();
			case BERSERK -> spikes();
		}
		// The golden heads face outwards.
		boolean flip = dragon == Dragon.GOLDEN;
		for (int j = -1; j <= END_H; j++) {
			for (int i = -1; i <= END_W; i++) {
				if (at(i, j) >= 0) continue;
				if (at(i + 1, j) >= 0 || at(i - 1, j) >= 0 || at(i, j + 1) >= 0 || at(i, j - 1) >= 0) put(i, j, outline, 1, flip);
			}
		}
		for (int j = 0; j < END_H; j++) {
			for (int i = 0; i < END_W; i++) {
				if (at(i, j) >= 0) put(i, j, at(i, j), 1, flip);
			}
		}
		for (int k = 0; k < sparks; k++) {
			double[] s = SPARKS[k];
			put((int) Math.round(s[0]), (int) Math.round(s[1]), (int) s[2], s[3], flip);
		}
	}

	private static void put(int i, int j, int color, double alpha, boolean flip) {
		if (flip) i = END_W - 1 - i;
		r(x - END_W + i, y - 5 + j, 1, 1, color, alpha);
		r(x + WIDTH + END_W - 1 - i, y - 5 + j, 1, 1, color, alpha);
	}

	private static final String[] SHIELD = {
			"mmmmmmmmmmmmm", "mllllllllllmm", "mlsssssssssdm", "mlsssssssssdm", "mlssssgssssdm", "mlsssgGgsssdm", "mlssgGWGgssdm",
			"mlsssgGgsssdm", "mlssssgssssdm", "mlsssssssssdm", "mllsssssssddm", " mlsssssssdm ", " mmlsssssdmm ", "  mmlsssdmm  ",
			"   mmlsdmm   ", "    mmdmm    ", "     mmm     "};

	private static void shield() {
		art(4, 0, SHIELD, "mlsdgGW", 0xc9c6b8, 0xb4b1a4, 0x8a877c, 0x605d54, 0x8a4fd0, wave(t * 0.6) > 0.5 ? 0xc080ff : 0xa868ee, 0xffffff);
		set(5, 1, 0xf4f2e8);
		set(15, 1, 0xf4f2e8);
		set(5, 9, 0xf4f2e8);
		set(15, 9, 0xf4f2e8);
		double sweep = t * 0.5 % 1 * 40 - 8;
		for (int j = 1; j < 14; j++) {
			for (int k = 0; k < 2; k++) {
				int i = (int) Math.round(sweep - j * 0.6) + k;
				if (i >= 5 && i <= 15 && at(i, j) >= 0) set(i, j, 0xefece0);
			}
		}
		box(1, 4, 2, 9, 0x77746a);
		box(2, 3, 2, 11, 0x8a877c);
		set(2, 8, 0xc080ff);
	}

	private static void hourglass() {
		box(5, 0, 11, 2, 0x8a6a3a);
		box(5, 15, 11, 2, 0x8a6a3a);
		box(6, 0, 9, 1, 0xc09a58);
		box(6, 15, 9, 1, 0xc09a58);
		box(6, 2, 1, 13, 0x6a4e28);
		box(14, 2, 1, 13, 0x6a4e28);
		int[] glass = {7, 7, 6, 5, 4, 2, 1, 2, 4, 5, 6, 7, 7};
		for (int k = 0; k < glass.length; k++) {
			int a = 10 - glass[k] / 2;
			box(a, 2 + k, glass[k], 1, 0xcfe4e8);
			set(a, 2 + k, 0xf4ffff);
		}
		double q = t * 0.22 % 1;
		int top = (int) Math.round(4 * (1 - q));
		for (int j = 6 - top; j <= 7; j++) {
			int width = glass[j - 2] - 2;
			if (width > 0) box(10 - width / 2, j, width, 1, 0xe6c05a);
		}
		set(10, 8, 0xe6c05a);
		set(10, floor(t * 10) % 2 != 0 ? 10 : 9, 0xe6c05a);
		int pile = 1 + (int) Math.round(3 * q);
		for (int k = 0; k < pile; k++) {
			int j = 14 - k, width = Math.max(1, glass[j - 2] - 2 - k);
			box(10 - width / 2, j, width, 1, 0xe6c05a);
		}
		line(1, 3, 4, 1, 0xe8e0c4, 1);
		line(1, 3, 1, 13, 0xe8e0c4, 2);
		line(1, 13, 4, 15, 0xe8e0c4, 1);
		for (int i = 0; i < 3; i++) {
			double rise = (t * 0.3 + i / 3.0) % 1;
			spark(2 + n(i) * 14, 16 - rise * 18, 0xd9c98a, 1 - rise);
		}
	}

	private static void shard(int cx, int top, int bottom, int width, int jitter) {
		for (int row = top; row <= bottom; row++) {
			double f = row < top + 4 ? (row - top + 1) / 4.0 : row > bottom - 4 ? (bottom - row + 1) / 4.0 : 1;
			int half = (int) Math.max(0, Math.round(width * f / 2));
			box(cx - half + jitter, row, half * 2 + 1, 1, 0x9a10c8);
			box(cx - half + jitter, row, Math.max(1, half), 1, 0xd24cf0);
			set(cx + jitter, row, 0xf4b8ff);
		}
	}

	private static int jitter(int k) {
		return n(floor(t * 12) + k) > 0.75 ? 1 : 0;
	}

	private static void crystals() {
		shard(12, 0, 16, 7, jitter(1));
		shard(6, 3, 12, 5, jitter(5));
		shard(2, 6, 11, 3, jitter(9));
		shard(16, 4, 13, 3, jitter(13));
		int q = floor(t * 14);
		for (int a = 0; a < 2; a++) {
			int i = 2 + floor(n(q + a) * 3), j = 2 + floor(n(q + a + 7) * 12);
			for (int k = 0; k < 8; k++) {
				set(i, j, 0xffffff);
				i += 2;
				j = (int) Math.max(0, Math.min(16, j + Math.round((n(q + k + a * 31) - 0.5) * 6)));
				set(i - 1, j, 0xff9cff);
			}
		}
	}

	private static void hammer() {
		double beat = t * 0.8 % 1;
		int push = beat < 0.1 ? 3 : beat < 0.22 ? 2 : beat < 0.4 ? 0 : beat > 0.85 ? -1 : 0;
		box(0, 7, 9 + push, 3, 0x5a3418);
		for (int i = 1; i < 8 + push; i += 2) box(i, 7, 1, 3, 0x8a5428);
		box(0, 6, 2, 5, 0xd9a62a);
		set(0, 7, 0xfff0a0);
		int head = 9 + push;
		box(head, 1, 7, 15, 0x5c5660);
		box(head, 1, 7, 1, 0x9a93a0);
		box(head, 1, 1, 15, 0x837c88);
		box(head, 15, 7, 1, 0x38333c);
		box(head + 7, 0, 3, 17, 0x8a838f);
		box(head + 7, 0, 3, 1, 0xd8d2dc);
		box(head + 9, 0, 1, 17, 0xc4bdc9);
		box(head + 7, 16, 3, 1, 0x453f4a);
		box(head, 3, 7, 2, 0xd9a62a);
		box(head, 3, 7, 1, 0xffd860);
		box(head, 12, 7, 2, 0xd9a62a);
		box(head, 12, 7, 1, 0xffd860);
		int glow = beat < 0.3 ? 0xfff2b0 : wave(t * 1.6) > 0.5 ? 0xff9a2a : 0xe0521c;
		art(head + 1, 6, new String[]{"..g..", ".ggg.", "ggwgg", ".ggg.", "..g.."}, "gw", glow, 0xffffff);
		box(head - 2, 5, 2, 7, 0xa01830);
		set(head - 2, 5, 0xe0486a);
		if (beat < 0.3) {
			outline = 0x7a2a08;
			for (int i = 0; i < 12; i++) {
				double a = (n(i) - 0.5) * 3.6, d = 2 + beat * (18 + n(i + 2) * 14);
				spark(head + 9 + Math.cos(a) * d * 0.5, 8 + Math.sin(a) * d, i % 3 != 0 ? 0xffd060 : 0xffffff, 1 - beat * 3.3);
			}
		}
		for (int i = 0; i < 4; i++) {
			double rise = (t * 0.7 + n(i)) % 1;
			spark(head + n(i + 6) * 9, 1 - rise * 6, rise < 0.5 ? 0xffb040 : 0xd0401c, 1 - rise);
		}
	}

	private static void orb() {
		for (int j = 0; j < END_H; j++) {
			for (int i = 0; i < END_W; i++) {
				double dx = i - 10, dy = j - 8, d = Math.sqrt(dx * dx + dy * dy);
				if (d > 5.6) continue;
				double swirl = Math.sin(Math.atan2(dy, dx) * 2 + d * 0.9 - t * 4);
				set(i, j, d > 4.7 ? 0x1456b0 : swirl > 0.5 ? 0x8fd8ff : swirl > -0.3 ? 0x35a8ff : 0x1d6fd0);
			}
		}
		box(8, 5, 2, 2, 0xffffff);
		set(7, 7, 0xe0f6ff);
		line(5, 3, 9, 0, 0xc4c9d4, 2);
		line(9, 0, 14, 1, 0xc4c9d4, 1);
		line(5, 13, 9, 15, 0xc4c9d4, 2);
		line(9, 16, 14, 15, 0xc4c9d4, 1);
		box(2, 6, 3, 5, 0x8a8f9c);
		box(2, 7, 2, 3, 0xc4c9d4);
		set(3, 8, 0x8fd8ff);
		line(4, 6, 5, 3, 0xc4c9d4, 1);
		line(4, 10, 5, 13, 0xc4c9d4, 1);
		for (int i = 0; i < 4; i++) {
			double a = (t * 0.45 + i / 4.0) * 6.283;
			spark(10 + Math.cos(a) * 9, 8 + Math.sin(a) * 9, i % 2 != 0 ? 0xc8ecff : 0x8fd8ff, 0.95);
		}
	}

	private static void feather(int ex, int ey, int color, int tip) {
		line(18, 8, ex, ey, color, 2);
		line((int) Math.round((18 + ex * 2) / 3.0), (int) Math.round((8 + ey * 2) / 3.0), ex, ey, tip, 2);
	}

	private static void wing() {
		int lift = (int) Math.round(Math.sin(t * 9) * 2.4);
		feather(1, 2 - lift, 0xffffff, 0xb8f5b0);
		feather(1, 5 - (int) Math.round(lift * 0.7), 0xeef2fa, 0x8ee88a);
		feather(3, 9 - (int) Math.round(lift * 0.3), 0xffffff, 0xb8f5b0);
		feather(5, 13, 0xdde4f0, 0x8ee88a);
		feather(10, 15, 0xeef2fa, 0xb8f5b0);
		line(18, 8, 7, 3 - (int) Math.round(lift * 0.6), 0xffffff, 2);
		box(16, 6, 4, 5, 0xc8d4e8);
		box(17, 7, 2, 3, 0x8ee88a);
		set(17, 7, 0xffffff);
		for (int i = 0; i < 3; i++) {
			double drift = (t * 0.9 + i / 3.0) % 1;
			spark(8 - drift * 11, 3 + n(i) * 12 + drift * 3, 0xc8ffc0, 1 - drift);
		}
	}

	private static void prism() {
		int[] hues = {0xff6a6a, 0xffb04a, 0xfff04a, 0x7aff8a, 0x5ad8ff, 0xb08aff};
		int turn = floor(t * 5), cx = 10, cy = 8;
		for (int i = 0; i < 8; i++) {
			double a = i * 0.785 + t * 0.9, length = i % 2 != 0 ? 7 : 9.5;
			for (int d = 6; d <= length; d++) set(cx + Math.cos(a) * d, cy + Math.sin(a) * d, d > length - 1.5 ? 0xffffff : 0xf2df11);
		}
		for (int j = 0; j < END_H; j++) {
			for (int i = 0; i < END_W; i++) {
				int dx = Math.abs(i - cx), dy = Math.abs(j - cy);
				double d = dx + dy * 0.85;
				if (d > 6.6) continue;
				if (d > 5.4) set(i, j, 0xc89a00);
				else if (d > 4.4) set(i, j, 0xffe640);
				else set(i, j, hues[((i < cx ? 0 : 1) + (j < cy ? 0 : 2) + (d < 2 ? 4 : 0) + turn) % 6]);
			}
		}
		box(9, 6, 2, 2, 0xffffff);
		set(8, 8, 0xffffff);
		for (int i = 0; i < 5; i++) {
			double s = wave(t * 0.9 + n(i));
			if (s <= 0.7) continue;
			double u = 1 + n(i + 4) * 18, v = n(i + 8) * 16, al = (s - 0.7) * 3.3;
			spark(u, v, 0xffffff, al);
			spark(u - 1, v, 0xffffff, al);
			spark(u + 1, v, 0xffffff, al);
			spark(u, v - 1, 0xffffff, al);
			spark(u, v + 1, 0xffffff, al);
		}
	}

	private static final String HEAD_KEYS = "gldkwhjme";
	private static final int[] HEAD_COLORS = {0xffc21a, 0xffe680, 0xc88400, 0x5a3000, 0xffffff, 0xfff3c0, 0xd9a640, 0x5a1400, 0xff2a2a};
	private static final String[] SKULL = {"hh", "jhhh", "  jhhhh", "    jhhhhh", "  h   jhhhgggg", "  jhh  gggllllgg",
			"   jhhggglkkklllg", "  d  gggggwekllllggg", "  ddgggggggggggllllkg"};
	private static final String[] UPPER_JAW = {"ddgdggggggggggggggg", "  ddggdgggmwmwmwmwm"};
	private static final String[] LOWER_JAW = {"ddgdgggkmmmmmmmm", "  ddggdggwmwmwmw", " ddgddgggggggg", "  dd   ddddd"};

	private static void head() {
		int open = wave(t * 0.7) > 0.65 ? 1 : 0;
		art(0, 0, SKULL, HEAD_KEYS, HEAD_COLORS);
		art(0, 9, UPPER_JAW, HEAD_KEYS, HEAD_COLORS);
		if (open == 1) box(8, 11, 11, 1, 0x5a1400);
		art(0, 11 + open, LOWER_JAW, HEAD_KEYS, HEAD_COLORS);
		if (wave(t * 1.3) > 0.8) set(10, 7, 0xffffff);
		double sweep = t * 0.45 % 1 * 44 - 12;
		for (int j = 0; j < END_H; j++) {
			for (int k = 0; k < 2; k++) {
				int i = (int) Math.round(sweep - j * 0.5) + k;
				int under = at(i, j);
				if (under >= 0 && under != 0x5a1400 && under != 0x5a3000) set(i, j, 0xfffbe6);
			}
		}
		for (int i = 0; i < 5; i++) {
			double rise = (t * 0.55 + n(i)) % 1;
			spark(n(i + 3) * 19, 18 - rise * 20, rise < 0.5 ? 0xfff6c8 : 0xffc21a, wave(rise));
		}
	}

	private static void focus() {
		box(8, 1, 7, 15, 0x3b23a8);
		box(9, 0, 5, 17, 0x3b23a8);
		box(9, 3, 5, 11, 0x7ad8ff);
		box(10, 5, 3, 7, wave(t) > 0.5 ? 0xffffff : 0xd8f4ff);
		box(6, 6, 2, 5, 0xc9b8ff);
		box(15, 6, 2, 5, 0xc9b8ff);
		for (int i = 0; i < 6; i++) {
			double a = (t * 0.7 + i / 6.0) * 6.283;
			box((int) Math.round(11 + Math.cos(a) * 9), (int) Math.round(8 + Math.sin(a) * 8), 2, 2, i % 2 != 0 ? 0x7ad8ff : 0xd9a8ff);
		}
	}

	private static void glitch() {
		int[] colors = {0xff40e0, 0x40e0ff, 0xffe040, 0x60ff80, 0xffffff};
		int frame = floor(t * 8);
		box(8, 4, 9, 9, 0x4a22a8);
		box(10, 2, 5, 13, 0x4a22a8);
		box(10, 6, 5, 5, 0x1c0a3c);
		box(11, 7, 3, 3, colors[frame % 5]);
		set(12, 8, 0xffffff);
		for (int i = 0; i < 14; i++) {
			int q = frame * 13 + i;
			box(floor(n(q) * 17), floor(n(q + 1) * 15), 2, 2, colors[i % 4]);
		}
	}

	private static void spikes() {
		int pulse = wave(t * 2) > 0.75 ? 1 : 0;
		box(16 - pulse, 2 - pulse, 4, 13 + 2 * pulse, 0x4a0410);
		box(8, 3, 8, 11, 0x8a8f9c);
		box(8, 3, 8, 1, 0xc4c9d4);
		box(10, 5, 5, 2, 0x41454f);
		box(10, 8, 5, 2, 0x41454f);
		box(10, 11, 5, 1, 0x41454f);
		box(8, 1, 2, 2, 0xd8dbe2);
		box(12, 1, 2, 2, 0xd8dbe2);
		box(8, 14, 2, 2, 0xd8dbe2);
		box(12, 14, 2, 2, 0xd8dbe2);
		set(8, 0, 0xffffff);
		set(12, 0, 0xffffff);
		set(8, 16, 0xffffff);
		set(12, 16, 0xffffff);
		line(3, 4, 7, 5, 0xd8dbe2, 2);
		line(2, 11, 7, 11, 0xd8dbe2, 2);
		box(5, 7, 3, 3, wave(t * 4) > 0.4 ? 0xff2a2a : 0xff9090);
		set(6, 8, 0xffffff);
	}
}
