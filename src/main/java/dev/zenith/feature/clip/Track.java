package dev.zenith.feature.clip;

import java.io.*;
import java.nio.file.*;

/**
 * The last stretch of sound, filed by the time it was heard. Gaps become silence and a slow drift is taken up a sample at
 * a time, so it stays with the picture however long it runs.
 */
final class Track {
	static final int RATE = 48_000;
	final int channels;
	private final short[] ring;
	private final int frames;
	private long epoch = -1, end;
	private double drift;
	private volatile float peak;

	Track(int channels, int seconds) {
		this.channels = channels;
		frames = seconds * RATE;
		ring = new short[frames * channels];
	}

	/** Adds sound whose last sample was heard at {@code time}. */
	synchronized void add(short[] data, int count, long time) {
		if (count <= 0) return;
		if (epoch < 0) epoch = time - count * 1_000_000_000L / RATE;
		long due = at(time), late = due - count - end;
		if (Math.abs(late) > RATE / 10) {
			// It really stopped for a while, or the clock jumped.
			if (late > 0) silence(late);
			else end = Math.max(0, end + late);
			drift = 0;
			late = 0;
		}
		drift += (late - drift) * .02;
		int skip = 0;
		if (drift > RATE / 200d) {
			put(data, 0);
			drift -= 1;
		} else if (drift < -RATE / 200d) {
			skip = 1;
			drift += 1;
		}
		int high = 0;
		for (int i = skip; i < count; i++) put(data, i);
		for (int i = 0; i < count * channels; i++) high = Math.max(high, Math.abs(data[i]));
		peak = Math.max(high / 32768f, peak * .9f);
	}

	private void put(short[] data, int i) {
		int to = (int) (end++ % frames) * channels;
		System.arraycopy(data, i * channels, ring, to, channels);
	}

	private void silence(long count) {
		for (long i = Math.min(count, frames), skip = count - i; i > 0; i--) {
			end += skip;
			skip = 0;
			int to = (int) (end++ % frames) * channels;
			for (int c = 0; c < channels; c++) ring[to + c] = 0;
		}
	}

	private long at(long time) {
		return Math.round((time - epoch) * (RATE / 1e9));
	}

	float peak() {
		return peak;
	}

	/** When the newest sound was heard. */
	synchronized long newest() {
		return epoch < 0 ? 0 : epoch + end * 1_000_000_000L / RATE;
	}

	/** Writes exactly this stretch as plain samples, silent where nothing was heard; false when it holds nothing at all. */
	boolean write(long from, long to, Path file) throws IOException {
		int count = (int) ((to - from) * RATE / 1_000_000_000L);
		byte[] out = new byte[count * channels * 2];
		boolean any = false;
		synchronized (this) {
			if (epoch < 0) return false;
			long first = at(from), oldest = Math.max(0, end - frames);
			for (int i = 0; i < count; i++) {
				long n = first + i;
				if (n < oldest || n >= end) continue;
				int at = (int) (n % frames) * channels;
				for (int c = 0; c < channels; c++) {
					short s = ring[at + c];
					any |= s > 4 || s < -4;
					int o = (i * channels + c) * 2;
					out[o] = (byte) s;
					out[o + 1] = (byte) (s >> 8);
				}
			}
		}
		if (any) Files.write(file, out);
		return any;
	}
}
