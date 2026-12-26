package dev.zenith.cape;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.Random;

/** The bundled Zenith star, with a six-second loop shared by the picker and both cape shapes. */
final class PolarisSource implements CapeSource {
	private static final int FRAMES = 150;
	private final Cloth classic, elongated;

	PolarisSource() throws IOException {
		try (var stream = PolarisSource.class.getResourceAsStream("/assets/zenith/icon.png")) {
			if (stream == null) throw new IOException("Missing Polaris icon");
			var icon = ImageIO.read(stream);
			var tile = new java.awt.image.BufferedImage(WIDTH, WIDTH, java.awt.image.BufferedImage.TYPE_INT_RGB);
			var g = tile.createGraphics();
			try {
				g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
				g.drawImage(icon, 0, 0, WIDTH, WIDTH, null);
			} finally {
				g.dispose();
			}
			int[] pixels = tile.getRGB(0, 0, WIDTH, WIDTH, null, 0, WIDTH);
			for (int i = 0; i < pixels.length; i++) pixels[i] = Integer.reverseBytes(pixels[i]) >>> 8 | 0xff000000;
			classic = new Cloth(CLASSIC_H, pixels);
			elongated = new Cloth(LONG_H, pixels);
		}
	}

	public int frames() { return FRAMES; }
	public int durationMs(int frame) { return 40; }
	public int frameAt(long ms) { return (int) (ms / durationMs(0) % FRAMES); }
	public int[] frame(boolean longShape, int frame) {
		return (longShape ? elongated : classic).draw(frame);
	}

	private static final class Cloth {
		private final int height, top;
		private final int[] sky, pixels;
		private int last = -1;

		Cloth(int height, int[] icon) {
			this.height = height;
			// Preserve the star's proportions. Extend the sky above and the dark planet below.
			top = (height - WIDTH) * 2 / 5;
			sky = new int[height * WIDTH];
			pixels = new int[sky.length];
			System.arraycopy(icon, 0, pixels, top * WIDTH, icon.length);
			for (int y = 0; y < height; y++) {
				int row = y - top;
				if (row >= 0 && row < WIDTH) continue;
				int edge = row < 0 ? 0 : WIDTH - 1;
				double fade = Math.min(1, Math.abs(row - edge) / 35.);
				for (int x = 0; x < WIDTH; x++) {
					int color = icon[edge * WIDTH + x];
					int base = row < 0 ? 0xff19030a : 0xff210511;
					pixels[y * WIDTH + x] = blend(color, base, fade);
				}
			}
			var random = new Random(51);
			for (int i = 0; i < height; i++) {
				int x = random.nextInt(WIDTH), y = random.nextInt(height);
				if (y < top || y >= top + WIDTH) light(x, y, 1 + random.nextDouble(), random.nextDouble() * .7);
			}
			for (int x = 0; x < WIDTH; x++) {
				int y = hem(x);
				light(x, y, 10, .06);
				light(x, y, 1.5, .9);
				light(x, y + 6, 1.3, .38);
			}
			for (int y = top + 170; y < hem(100); y++)
				light(100, y, 1.5, .26);
			int mid = (top + 170 + hem(100)) / 2;
			for (int i = -22; i <= 22; i++) {
				int dx = (22 - Math.abs(i)) / 2;
				light(100 + dx, mid + i, 1.5, .74);
				light(100 - dx, mid + i, 1.5, .74);
			}
			System.arraycopy(pixels, 0, sky, 0, sky.length);
		}

		private int hem(int x) {
			return height - 19 - Math.abs(x - 100) / 3;
		}

		private static int blend(int a, int b, double t) {
			int color = 0xff000000;
			for (int shift = 0; shift < 24; shift += 8)
				color |= (int) ((a >> shift & 255) * (1 - t) + (b >> shift & 255) * t) << shift;
			return color;
		}

		// Reuse one render-thread buffer per shape instead of keeping hundreds of full frames.
		int[] draw(int frame) {
			if (last == frame) return pixels;
			System.arraycopy(sky, 0, pixels, 0, sky.length);
			double t = frame / (double) FRAMES;
			double pulse = .5 - .5 * Math.cos(t * 4 * Math.PI);
			light(100, top + 86, 47, .32 * pulse);
			light(100, top + 169, 35, .38 * (1 - pulse));
			glint(100, (top + 170 + hem(100)) / 2, 8 + 5 * pulse);
			glint(161, top + 26, 2 + pulse * 6);
			glint(48, top + 64, 7 - pulse * 5);
			glint(150, top + 112, 2 + pulse * 4);
			for (int i = 0; i < 42; i++) {
				double p = (t + .618034 * i) % 1;
				int y = (int) ((1 - p) * height);
				int x = (int) (7 + i * 79 % 186 + 5 * Math.sin(2 * Math.PI * p));
				light(x, y, i % 5 == 0 ? 3 : 2, Math.sin(Math.PI * p) * .95);
			}
			for (int i = 0; i < 2; i++) {
				double p = (t + i * .5) % 1 * 4;
				if (p >= 1) continue;
				int x = (int) (204 - 220 * p), y = (int) (8 + 91 * p + i * (top + 76));
				for (int k = 0; k < 44; k++)
					light(x + k, y - (int) (k * .414), 1.8, (1 - k / 44.) * .72);
				glint(x, y, 4);
			}
			int spread = (int) (100 * t);
			double size = 5 * Math.sin(Math.PI * t);
			glint(100 + spread, hem(100 + spread), size);
			glint(100 - spread, hem(100 - spread), size);
			last = frame;
			return pixels;
		}

		private void glint(int x, int y, double radius) {
			if (radius < 1) return;
			light(x, y, radius * 1.7, .54);
			for (int i = (int) -radius; i <= radius; i++) {
				double v = 1 - Math.abs(i) / radius;
				light(x, y + i, 1.5, v);
				light(x + i, y, 1.5, v);
			}
		}

		private void light(int x, int y, double radius, double strength) {
			int r = (int) radius;
			for (int j = Math.max(0, y - r); j <= Math.min(height - 1, y + r); j++) {
				for (int i = Math.max(0, x - r); i <= Math.min(WIDTH - 1, x + r); i++) {
					double d = 1 - ((i - x) * (i - x) + (j - y) * (j - y)) / (radius * radius);
					if (d <= 0) continue;
					double v = strength * d * d;
					int index = j * WIDTH + i, color = pixels[index];
					int red = Math.min(255, (color & 255) + (int) (155 * v));
					int green = Math.min(255, (color >> 8 & 255) + (int) (103 * v));
					int blue = Math.min(255, (color >> 16 & 255) + (int) (255 * v));
					pixels[index] = 0xff000000 | blue << 16 | green << 8 | red;
				}
			}
		}
	}
}
