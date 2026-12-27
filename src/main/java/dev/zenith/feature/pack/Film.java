package dev.zenith.feature.pack;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.util.Util;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * A long animation kept small: the frames stay packed, and only the next one is ever unpacked, on another thread. A full
 * size inventory would take a few hundred MB as a plain strip. Made by tools/inventory_pack.py.
 */
final class Film implements AutoCloseable {
	final int width, height, count;
	private final byte[][] frames;
	private final int[] still;
	private final boolean[] moves;
	private final NativeImage page;
	private final boolean inventory;
	private int[] scratch;
	private byte[] regions;
	private boolean busy, ready, closed;

	Film(InputStream from, boolean inventory) throws IOException {
		this.inventory = inventory;
		DataInputStream in = new DataInputStream(from);
		if (in.readInt() != 0x5A46524D) throw new IOException("it isn't a frames file");
		width = in.readInt();
		height = in.readInt();
		count = in.readInt();
		if (width < 1 || height < 1 || width > 4096 || height > 4096 || count < 1 || count > 10_000) throw new IOException("its size makes no sense");
		still = picture(blob(in));
		int[] mask = picture(blob(in));
		moves = new boolean[mask.length];
		for (int i = 0; i < mask.length; i++) moves[i] = (mask[i] & 255) > 127;
		frames = new byte[count][];
		for (int i = 0; i < count; i++) frames[i] = blob(in);
		page = new NativeImage(width, height, false);
	}

	private static byte[] blob(DataInputStream in) throws IOException {
		int size = in.readInt();
		if (size < 0 || size > 50_000_000) throw new IOException("it's damaged");
		byte[] out = in.readNBytes(size);
		if (out.length != size) throw new IOException("it's cut short");
		return out;
	}

	private int[] picture(byte[] data) throws IOException {
		// Reading closes it.
		BufferedImage image = ImageIO.read(new MemoryCacheImageInputStream(new ByteArrayInputStream(data)));
		if (image == null || image.getWidth() != width || image.getHeight() != height) throw new IOException("a frame can't be read");
		return image.getRGB(0, 0, width, height, null, 0, width);
	}

	/** The frame that finished unpacking, if it hasn't been used yet. */
	synchronized NativeImage ready() {
		return ready && !closed ? page : null;
	}

	/** Starts unpacking a frame. Whatever {@link #ready} gave must be done with. */
	synchronized void next(int frame) {
		if (busy || closed) return;
		int dim = inventory ? AnimatedInventory.dimming() : 0;
		int frost = inventory ? AnimatedInventory.frost() : 0;
		busy = true;
		ready = false;
		Util.backgroundExecutor().execute(() -> {
			boolean done = false;
			try {
				int[] now = picture(frames[frame]);
				boolean filter = dim > 0 || frost > 0;
				if (filter) finish(now, dim, frost);
				for (int i = 0, y = 0; y < height; y++) for (int x = 0; x < width; x++, i++)
					page.setPixel(x, y, filter || moves[i] ? still[i] & 0xFF000000 | now[i] & 0xFFFFFF : still[i]);
				done = true;
			} catch (IOException | RuntimeException e) {
				dev.zenith.Zenith.LOG.warn("Couldn't unpack frame {}", frame, e);
			}
			synchronized (this) {
				busy = false;
				ready = done;
				if (closed) page.close();
			}
		});
	}

	// The slot highlights are baked into the artwork. Blur up to their edges, never across them.
	// Coordinates are in the inventory texture's original 176 x 166 units.
	private byte[] regions() {
		byte[] result = new byte[still.length];
		for (int i = 0; i < result.length; i++) {
			int x = (i % width) * 176 / width, y = (i / width) * 176 / width;
			if (x < 3 || x >= 173 || y < 3 || y >= 163 || still[i] >>> 24 == 0) continue;
			boolean slot = grid(x - 8, y - 84, 9, 3) || grid(x - 8, y - 142, 9, 1)
					|| grid(x - 8, y - 8, 1, 4) || grid(x - 77, y - 62, 1, 1)
					|| grid(x - 98, y - 18, 2, 2) || grid(x - 154, y - 28, 1, 1);
			result[i] = (byte) (slot ? 2 : 1);
		}
		return result;
	}

	private static boolean grid(int x, int y, int columns, int rows) {
		return x >= 0 && x < columns * 18 && x % 18 < 16 && y >= 0 && y < rows * 18 && y % 18 < 16;
	}

	// The static layer also holds all the parts of the picture that happen not to move.
	// Reassemble it before filtering, on the same background thread as the decoder.
	private void finish(int[] rgb, int dim, int frost) {
		if (regions == null) regions = regions();
		for (int i = 0; i < rgb.length; i++) if (!moves[i]) rgb[i] = still[i];
		if (frost > 0) {
			if (scratch == null) scratch = new int[rgb.length];
			int radius = Math.clamp(Math.round(width * frost / 3500f), 1, 48);
			blur(rgb, scratch, height, width, width, 1, radius);
			blur(scratch, rgb, width, height, 1, width, radius);
		}
		// A light glass veil, then dim the result. The still image supplies the original alpha.
		int[] channel = new int[256];
		for (int c = 0; c < channel.length; c++)
			channel[c] = Math.round((c + (255 - c) * frost / 800f) * (100 - dim) / 100f);
		for (int i = 0; i < rgb.length; i++) if (regions[i] != 0) {
			int v = rgb[i];
			rgb[i] = channel[v >> 16 & 255] << 16 | channel[v >> 8 & 255] << 8 | channel[v & 255];
		}
	}

	// Sliding window keeps work per pixel constant even at full intensity.
	private void blur(int[] src, int[] dst, int lines, int length, int lineStep, int stride, int radius) {
		for (int line = 0; line < lines; line++) {
			int base = line * lineStep;
			for (int start = 0, end; start < length; start = end) {
				byte region = regions[base + start * stride];
				end = start + 1;
				while (end < length && regions[base + end * stride] == region) end++;
				if (region == 0) continue;
				int r = 0, g = 0, b = 0, n = 0;
				for (int x = start - radius; x < end; x++) {
					if (x + radius < end) {
						int c = src[base + (x + radius) * stride];
						r += c >> 16 & 255;
						g += c >> 8 & 255;
						b += c & 255;
						n++;
					}
					if (x - radius > start) {
						int c = src[base + (x - radius - 1) * stride];
						r -= c >> 16 & 255;
						g -= c >> 8 & 255;
						b -= c & 255;
						n--;
					}
					if (x >= start) dst[base + x * stride] = (r / n << 16) | (g / n << 8) | b / n;
				}
			}
		}
	}

	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;
		// One still being written is closed by its own thread.
		if (!busy) page.close();
	}
}
