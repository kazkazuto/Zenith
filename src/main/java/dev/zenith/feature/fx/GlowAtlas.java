package dev.zenith.feature.fx;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import dev.zenith.Zenith;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

import java.util.stream.IntStream;

/**
 * The one picture every particle cosmetic is drawn from. The shapes are worked out from formulas the first time one is
 * needed, large and with smaller copies for the distance, so edges stay smooth at any size. All white: the wearer's
 * colors are put on when drawn.
 */
public final class GlowAtlas extends AbstractTexture {
	public enum Shape {
		/** Plain white, for solid faces. */
		SOLID,
		/** Across a line: bright in the middle, soft at both sides. */
		LINE,
		/** Across a line: only the soft light around it. */
		HAZE,
		GLOW, ORB, SPARK, STAR, HEART, NOTE, NOTES, SNOW, FLAME, GEM, RUNE1, RUNE2, RUNE3, RUNE4, RUNE5, RUNE6, PUFF, DISC, RING,
		PETAL, LEAF, BUBBLE, SKULL, EYE, NEBULA,
		/** One of a dragon's scales, its tip upward. */
		SCALE, PLANET, CLOUDS, WINK, LED_STAR, STAR_FRAME, DIAL, DIAMOND_FRAME
	}

	static final Identifier ID = Identifier.fromNamespaceAndPath(Zenith.ID, "glow_atlas");
	private static final int CELL = 128, ACROSS = 8, DOWN = (Shape.values().length + ACROSS - 1) / ACROSS, LEVELS = 5;
	private static GlowAtlas instance;

	private GlowAtlas() {
		int across = CELL * ACROSS;
		int[] sheet = new int[across * CELL * DOWN];
		Shape[] shapes = Shape.values();
		IntStream.range(0, shapes.length * CELL).parallel().forEach(row -> {
			int s = row / CELL, py = row % CELL;
			int ox = s % ACROSS * CELL, oy = s / ACROSS * CELL;
			double[] out = new double[2];
			for (int px = 0; px < CELL; px++) {
				double light = 0, alpha = 0;
				for (int k = 0; k < 4; k++) {
					double x = (px + 0.25 + (k & 1) * 0.5) / CELL * 2 - 1, y = 1 - (py + 0.25 + (k >> 1) * 0.5) / CELL * 2;
					shape(shapes[s], x, y, out);
					double a = Math.clamp(out[1], 0, 1);
					alpha += a;
					light += Math.clamp(out[0], 0, 1) * a;
				}
				int v = alpha <= 0 ? 255 : (int) Math.round(light / alpha * 255);
				sheet[(oy + py) * across + ox + px] = (int) Math.round(alpha / 4 * 255) << 24 | v << 16 | v << 8 | v;
			}
		});
		int w = across, h = CELL * DOWN;
		int[] full = sheet;
		var device = RenderSystem.getDevice();
		texture = device.createTexture(() -> "Zenith particle cosmetics", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, w, h, 1, LEVELS);
		textureView = device.createTextureView(texture);
		sampler = smooth();
		for (int level = 0; level < LEVELS; level++) {
			try (NativeImage image = new NativeImage(w, h, false)) {
				for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) image.setPixel(x, y, full[y * w + x]);
				device.createCommandEncoder().writeToTexture(texture, image, level, 0, 0, 0, w, h, 0, 0);
			}
			full = half(full, w, h);
			w /= 2;
			h /= 2;
		}
	}

	static GpuSampler smooth() {
		return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR, true);
	}

	/** The picture, made and registered on first use. */
	static GlowAtlas get() {
		if (instance == null) {
			instance = new GlowAtlas();
			Minecraft.getInstance().getTextureManager().register(ID, instance);
		}
		return instance;
	}

	static float u(Shape s, double across) {
		return (float) ((s.ordinal() % ACROSS + 0.5 + across * 0.5 * (CELL - 2) / CELL) / ACROSS);
	}

	static float v(Shape s, double up) {
		return (float) ((s.ordinal() / ACROSS + 0.5 - up * 0.5 * (CELL - 2) / CELL) / DOWN);
	}

	private static int[] half(int[] from, int w, int h) {
		int[] to = new int[w / 2 * (h / 2)];
		for (int y = 0; y < h / 2; y++) for (int x = 0; x < w / 2; x++) {
			int alpha = 0, light = 0;
			for (int k = 0; k < 4; k++) {
				int p = from[(y * 2 + (k >> 1)) * w + x * 2 + (k & 1)];
				alpha += p >>> 24;
				light += (p >>> 24) * (p & 255);
			}
			int v = alpha == 0 ? 255 : light / alpha;
			to[y * (w / 2) + x] = alpha / 4 << 24 | v << 16 | v << 8 | v;
		}
		return to;
	}

	// ------------------------------------------------------------------ the shapes: distance below 0 is inside

	private static double soft(double distance) {
		return Math.clamp(0.5 - distance * 32, 0, 1);
	}

	private static double glow(double distance, double reach) {
		double d = Math.max(0, distance) / reach;
		return Math.exp(-d * d * 3.2);
	}

	private static double segment(double x, double y, double ax, double ay, double bx, double by, double r) {
		double dx = bx - ax, dy = by - ay, t = Math.clamp(((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy), 0, 1);
		return Math.hypot(x - ax - dx * t, y - ay - dy * t) - r;
	}

	private static double ellipse(double x, double y, double cx, double cy, double rx, double ry, double turn) {
		double c = Math.cos(turn), s = Math.sin(turn), px = (x - cx) * c + (y - cy) * s, py = -(x - cx) * s + (y - cy) * c;
		return (Math.hypot(px / rx, py / ry) - 1) * Math.min(rx, ry);
	}

	private static double heart(double x, double y) {
		x = Math.abs(x) / 0.66;
		y = (y + 0.62) / 0.66;
		if (x + y > 1) return (Math.hypot(x - 0.25, y - 0.75) - Math.sqrt(2) / 4) * 0.66;
		double m = Math.max(x + y, 0) * 0.5;
		return Math.min(Math.hypot(x, y - 1), Math.hypot(x - m, y - m)) * Math.signum(x - y) * 0.66;
	}

	private static double polygon(double x, double y, int sides, double r, double turn) {
		double a = Math.atan2(y, x) - turn, step = Math.PI * 2 / sides;
		return Math.cos(Math.floor(0.5 + a / step) * step - a) * Math.hypot(x, y) - r * Math.cos(Math.PI / sides);
	}

	private static double noise(double x, double y) {
		double sum = 0, size = 0.5;
		for (int octave = 0; octave < 5; octave++) {
			int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
			double fx = x - ix, fy = y - iy;
			fx = fx * fx * (3 - 2 * fx);
			fy = fy * fy * (3 - 2 * fy);
			double low = spot(ix, iy) * (1 - fx) + spot(ix + 1, iy) * fx, high = spot(ix, iy + 1) * (1 - fx) + spot(ix + 1, iy + 1) * fx;
			sum += (low * (1 - fy) + high * fy) * size;
			size /= 2;
			x = x * 2 + 17.3;
			y = y * 2 + 9.1;
		}
		return sum;
	}

	private static double spot(int x, int y) {
		double v = Math.sin(x * 127.1 + y * 311.7) * 43758.5453;
		return v - Math.floor(v);
	}

	private static void shape(Shape s, double x, double y, double[] out) {
		double r = Math.hypot(x, y), light = 1, alpha;
		double rim = Math.clamp((1 - r) * 5, 0, 1);
		switch (s) {
			case SOLID -> alpha = 1;
			case LINE -> alpha = Math.clamp((0.62 - Math.abs(x)) * 4, 0, 1) + 0.25 * Math.max(0, 1 - Math.abs(x));
			case HAZE -> alpha = Math.pow(Math.cos(Math.min(1, Math.abs(x)) * Math.PI / 2), 2.4);
			case GLOW -> alpha = glow(r, 0.95) * rim;
			case PLANET, CLOUDS -> {
				double z = Math.sqrt(Math.max(0, .81 - r*r));
				double bands = s==Shape.PLANET ? Math.sin(16*y + 2*z) : Math.sin(11*x+4*Math.sin(y*8))*Math.cos(10*y-z);
				light = .32 + .24*z + .15*y - .09*x + .11*bands + .57*Math.pow(Math.min(1,r/.9),8);
				alpha = soft(r - .9);
			}
			case ORB -> {
				// A small ball of light: solid middle with a highlight, and its own glow.
				double ball = soft(r - 0.42);
				light = 0.82 + 0.3 * glow(Math.hypot(x + 0.14, y - 0.16), 0.3);
				alpha = Math.max(ball, glow(r - 0.36, 0.55) * 0.55 * rim);
			}
			case SPARK -> {
				double ax = Math.abs(x), ay = Math.abs(y);
				double points = Math.pow(ax, 0.52) + Math.pow(ay, 0.52) - 0.93;
				alpha = Math.max(Math.clamp(-points * 7, 0, 1), glow(r, 0.42) * 0.55 * rim);
			}
			case WINK -> {
				double eye = Math.hypot((x+.46)*1.35,y-.23)-.15;
				double lid = segment(x,Math.abs(y-.25),.2,0,.63,.17,.05);
				double mouth = Math.max(Math.hypot(x,y+.25)-.31,y+.16);
				double d = Math.min(Math.min(eye,lid),mouth);
				light = Math.max(.78+.18*Math.cos(134*y),soft(-d-.027));
				alpha = Math.max(soft(d),.55*glow(d,.075));
			}
			case DIAL -> {
				double a = Math.atan2(x,y);
				double tick = Math.abs(Math.sin(32*a));
				alpha = soft(Math.abs(r-.89)-.025)*soft((tick-.57)*.14);
			}
			case DIAMOND_FRAME -> {
				double d = Math.abs(x)+Math.abs(y);
				alpha = Math.max(soft(Math.abs(d-.83)-.026),.65*soft(Math.abs(d-.65)-.018));
			}
			case STAR, LED_STAR, STAR_FRAME -> {
				double a = Math.atan2(x, y), step = Math.PI * 2 / 5, k = Math.abs(a - Math.round(a / step) * step) / (step / 2);
				// A straight edge from each tip to the notch beside it.
				double tip = 0.8, notch = 0.36, half = Math.PI / 5;
				double edge = tip * notch * Math.sin(half) / (tip * Math.sin(k * half) + notch * Math.sin(half - k * half));
				double side = a - Math.round(a / step) * step;
				light = (side > 0 ? 0.8 : 1) - 0.1 * r;
				double d = (r - edge) * 0.8;
				if (s==Shape.LED_STAR) {
					double pixel = Math.hypot(Math.IEEEremainder(x,.071),Math.IEEEremainder(y,.071));
					alpha = soft(d)*soft(pixel-.026);
					light = 1;
				} else if (s==Shape.STAR_FRAME) {
					alpha = Math.max(soft(Math.abs(d)-.064),.42*glow(d,.18)*rim);
				} else alpha = Math.max(soft(d - 0.02), glow(d, 0.24) * 0.4 * rim);
			}
			case HEART -> {
				double d = heart(x, y);
				double shine = glow(ellipse(x, y, -0.3, 0.3, 0.17, 0.09, 0.7), 0.09);
				light = 0.72 + 0.16 * (y + 0.3) + Math.clamp(-d * 0.5, 0, 0.16) + shine * 0.4;
				alpha = Math.max(soft(d), glow(d, 0.24) * 0.35 * rim);
			}
			case NOTE, NOTES -> {
				double d;
				if (s == Shape.NOTE) {
					d = Math.min(ellipse(x, y, -0.16, -0.52, 0.29, 0.21, 0.35), segment(x, y, 0.09, -0.48, 0.09, 0.66, 0.05));
					// The flag, swinging out and back in.
					double f = Math.clamp((0.66 - y) / 0.72, 0, 1), fx = 0.09 + 0.4 * Math.sin(f * 2.5) * (1 - f * 0.25);
					if (y < 0.7 && y > -0.08) d = Math.min(d, Math.abs(x - fx + 0.04) * 0.75 - 0.095 * (1 - f * 0.75));
				} else {
					d = Math.min(ellipse(x, y, -0.45, -0.5, 0.25, 0.18, 0.35), ellipse(x, y, 0.37, -0.36, 0.25, 0.18, 0.35));
					d = Math.min(d, Math.min(segment(x, y, -0.235, -0.46, -0.235, 0.46, 0.045), segment(x, y, 0.585, -0.32, 0.585, 0.6, 0.045)));
					d = Math.min(d, Math.min(segment(x, y, -0.22, 0.44, 0.57, 0.58, 0.085), segment(x, y, -0.22, 0.2, 0.57, 0.34, 0.05)));
				}
				light = 0.92 + 0.08 * y;
				alpha = Math.max(soft(d), glow(d, 0.2) * 0.4 * rim);
			}
			case SNOW -> {
				double a = Math.atan2(y, x), step = Math.PI / 3;
				a = Math.abs(a - Math.round(a / step) * step);
				double px = r * Math.cos(a), py = r * Math.sin(a);
				double d = segment(px, py, 0, 0, 0.78, 0, 0.032);
				d = Math.min(d, segment(px, py, 0.5, 0, 0.68, 0.19, 0.026));
				d = Math.min(d, segment(px, py, 0.29, 0, 0.42, 0.14, 0.026));
				d = Math.min(d, Math.abs(polygon(x, y, 6, 0.2, 0)) - 0.022);
				alpha = Math.max(soft(d), glow(d, 0.16) * 0.35 * rim);
			}
			case FLAME -> {
				double h = Math.clamp((y + 0.72) / 1.5, 0, 1), wide = 0.42 * Math.sqrt(h * 4) * Math.pow(1 - h, 0.85);
				double d = (Math.abs(x) - wide) * 0.7;
				if (y < -0.72) d = Math.max(d, Math.hypot(x, y + 0.72));
				light = 0.7 + 0.5 * glow(Math.hypot(x * 1.7, y + 0.3), 0.6);
				alpha = Math.max(Math.clamp(-d * 9, 0, 1), glow(Math.hypot(x * 1.25, (y + 0.2) * 0.85), 0.75) * 0.4 * rim);
			}
			case GEM -> {
				double d = polygon(x, y, 8, 0.62, Math.PI / 8), table = polygon(x, y, 8, 0.34, Math.PI / 8);
				int facet = (int) Math.floor((Math.atan2(y, x) + Math.PI) / (Math.PI / 4));
				light = table < 0 ? 0.92 + 0.08 * (y - x) : 0.62 + 0.36 * Math.abs(Math.sin(facet * 1.9 + 0.6));
				if (Math.abs(table) < 0.014) light = 1;
				alpha = Math.max(soft(d), glow(d, 0.24) * 0.4 * rim);
			}
			case RUNE1, RUNE2, RUNE3, RUNE4, RUNE5, RUNE6 -> {
				double[][] strokes = switch (s) {
					case RUNE1 -> new double[][]{{-0.25, -0.6, -0.25, 0.6}, {-0.25, 0.6, 0.3, 0.25}, {0.3, 0.25, -0.25, -0.05}, {-0.25, -0.05, 0.32, -0.6}};
					case RUNE2 -> new double[][]{{0, -0.62, 0, 0.62}, {0, 0.62, -0.36, 0.25}, {0, 0.62, 0.36, 0.25}, {-0.3, -0.35, 0.3, -0.05}};
					case RUNE3 -> new double[][]{{-0.32, -0.6, -0.32, 0.6}, {0.32, -0.6, 0.32, 0.6}, {-0.32, 0.6, 0.32, 0.05}, {0.32, 0.6, -0.32, 0.05}};
					case RUNE4 -> new double[][]{{0, 0.62, -0.38, 0.12}, {0, 0.62, 0.38, 0.12}, {-0.38, 0.12, 0.38, -0.6}, {0.38, 0.12, -0.38, -0.6}};
					case RUNE5 -> new double[][]{{-0.1, -0.62, -0.1, 0.62}, {-0.1, 0.4, 0.34, 0.12}, {-0.1, 0.08, 0.34, -0.2}, {-0.34, -0.3, 0.12, -0.55}};
					default -> new double[][]{{0, 0.62, 0.36, 0}, {0.36, 0, 0, -0.62}, {0, -0.62, -0.36, 0}, {-0.36, 0, 0, 0.62}, {0, 0.2, 0, -0.2}};
				};
				double d = 9;
				for (double[] k : strokes) d = Math.min(d, segment(x, y, k[0], k[1], k[2], k[3], 0.062));
				alpha = Math.max(soft(d), glow(d, 0.22) * 0.5 * rim);
			}
			case PUFF -> {
				double d = Math.min(Math.hypot(x + 0.3, y + 0.05) - 0.42, Math.min(Math.hypot(x - 0.32, y + 0.08) - 0.4, Math.hypot(x, y - 0.2) - 0.48));
				light = 0.8 + 0.24 * y;
				alpha = Math.clamp(0.5 - d * 3.4, 0, 1) * rim;
			}
			case DISC -> {
				light = 1 - 0.2 * r;
				alpha = soft(r - 0.9);
			}
			case PETAL -> {
				// A cherry petal: narrow foot, round shoulders and a notch at the tip.
				double h = Math.clamp((y + 0.85) / 1.65, 0, 1), wide = 0.6 * Math.pow(Math.sin(Math.PI * Math.pow(h, 1.25)), 0.62);
				double d = Math.max((Math.abs(x) - wide) * 0.8, Math.abs(y) - 0.85);
				d = Math.max(d, y - 0.8 + 0.3 * Math.max(0, 1 - Math.abs(x) / 0.2));
				light = 0.7 + 0.3 * h + 0.12 * Math.cos(x * 22) * (1 - h);
				alpha = Math.max(soft(d), glow(d, 0.16) * 0.25 * rim);
			}
			case LEAF -> {
				double h = Math.clamp((y + 0.88) / 1.76, 0, 1), wide = 0.36 * Math.pow(Math.sin(Math.PI * Math.pow(h, 0.8)), 0.9);
				double d = (Math.abs(x) - wide) * 0.85;
				if (Math.abs(y) > 0.88) d = Math.max(d, Math.abs(y) - 0.88);
				double rib = Math.min(Math.abs(x), Math.abs(Math.sin((y - Math.abs(x) * 0.9) * 11)) * 0.12 + 0.02);
				light = (x > 0 ? 0.72 : 0.86) + 0.24 * glow(rib, 0.05);
				alpha = Math.max(soft(d), glow(d, 0.14) * 0.25 * rim);
			}
			case BUBBLE -> {
				double edge = glow(Math.abs(r - 0.78), 0.1), shine = glow(ellipse(x, y, -0.34, 0.4, 0.2, 0.1, 0.75), 0.07), small = glow(Math.hypot(x - 0.36, y + 0.42) - 0.05, 0.07);
				alpha = r > 0.86 ? edge * 0.7 : Math.max(0.1 + 0.32 * r * r * r, Math.max(edge * 0.85, Math.max(shine, small * 0.7)));
			}
			case SKULL -> {
				double head = Math.min(Math.hypot(x * 0.95, y - 0.16) - 0.56, ellipse(x, y, 0, -0.42, 0.33, 0.26, 0));
				double holes = Math.min(ellipse(Math.abs(x), y, 0.23, 0.06, 0.155, 0.185, -0.25), ellipse(Math.abs(x), y, 0.045, -0.2, 0.045, 0.085, 0.3));
				double teeth = y < -0.42 ? Math.abs(Math.abs(Math.abs(x) - 0.1) - 0.09) - 0.012 : 1;
				double dark = Math.max(soft(holes), y > -0.64 ? soft(teeth) : 0);
				light = (0.78 + 0.2 * y + 0.2 * glow(Math.hypot(x + 0.2, y - 0.42), 0.4)) * (1 - 0.93 * dark);
				alpha = Math.max(soft(head), glow(head, 0.28) * 0.4 * rim);
			}
			case EYE -> {
				double ball = r - 0.62, slit = ellipse(x, y, 0, 0, 0.1, 0.42, 0), iris = r - 0.44;
				double streaks = 0.5 + 0.5 * Math.sin(Math.atan2(y, x) * 22);
				light = iris < 0 ? 0.62 + 0.3 * (1 - r / 0.44) + 0.12 * streaks : 0.42 - 0.2 * (r - 0.44) / 0.18;
				light = light * (1 - soft(slit)) + glow(Math.hypot(x + 0.2, y - 0.24) - 0.03, 0.07);
				alpha = Math.max(soft(ball), glow(ball, 0.3) * 0.5 * rim);
			}
			case SCALE -> {
				// Straight sides coming to a rounded point, a ridge down the middle and a pale lip round the edge.
				double wide = y > 0 ? 0.86 * Math.sqrt(Math.max(0, 1 - Math.pow(y / 0.95, 2))) : 0.86, d = Math.max((Math.abs(x) - wide) * 0.8, Math.max(-0.96 - y, y - 0.95));
				double lip = Math.clamp(1 + d * 6.5, 0, 1), ridge = glow(Math.abs(x), 0.13) * Math.clamp(0.75 - y, 0, 1);
				light = 0.44 + 0.2 * (y + 1) / 2 + 0.4 * Math.pow(lip, 3) + 0.24 * ridge - (d > -0.035 ? 0.55 : 0) - 0.12 * Math.max(0, x);
				alpha = soft(d) * Math.clamp((y + 0.98) * 3, 0, 1);
			}
			case NEBULA -> {
				double n = noise(x * 2.2 + 8 + 0.9 * noise(x * 2 + 3, y * 2 + 5), y * 2.2 + 4 + 0.9 * noise(x * 2 + 11, y * 2 + 1));
				light = 0.55 + 0.9 * (n - 0.3);
				alpha = Math.pow(Math.clamp((n - 0.24) * 2.1, 0, 1), 1.3) * Math.pow(Math.max(0, 1 - r * r), 1.4);
			}
			default -> alpha = Math.max(soft(Math.abs(r - 0.72) - 0.045), glow(Math.abs(r - 0.72), 0.24) * 0.5 * rim);
		}
		out[0] = light;
		out[1] = alpha;
	}
}
