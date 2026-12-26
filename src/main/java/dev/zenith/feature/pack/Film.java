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
	private boolean busy, ready, closed;

	Film(InputStream from) throws IOException {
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
		busy = true;
		ready = false;
		Util.backgroundExecutor().execute(() -> {
			boolean done = false;
			try {
				int[] now = picture(frames[frame]);
				for (int i = 0, y = 0; y < height; y++) for (int x = 0; x < width; x++, i++)
					page.setPixel(x, y, moves[i] ? still[i] & 0xFF000000 | now[i] & 0xFFFFFF : still[i]);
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

	@Override
	public synchronized void close() {
		if (closed) return;
		closed = true;
		// One still being written is closed by its own thread.
		if (!busy) page.close();
	}
}
