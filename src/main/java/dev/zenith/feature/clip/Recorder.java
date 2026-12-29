package dev.zenith.feature.clip;

import dev.zenith.Zenith;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** One running encode: frames go in as they come, and each one's picture is filed in the footage under its own time. */
final class Recorder implements FrameTap.Sink {
	final int width, height, fps;
	final long bits;
	final Ffmpeg.Encoder encoder;
	final Footage footage;
	private final Process process;
	private final BlockingQueue<FrameTap.Frame> waiting = new ArrayBlockingQueue<>(3);
	private final ConcurrentLinkedQueue<Long> times = new ConcurrentLinkedQueue<>();
	final AtomicInteger taken = new AtomicInteger(), dropped = new AtomicInteger(), filed = new AtomicInteger();
	private volatile boolean closed;
	private volatile String failure;
	private final StringBuilder said = new StringBuilder();
	private final Thread writer;

	Recorder(Ffmpeg.Encoder encoder, int width, int height, int fps, long bits, Footage footage) throws IOException {
		this.encoder = encoder;
		this.width = width;
		this.height = height;
		this.fps = fps;
		this.bits = bits;
		this.footage = footage;
		List<String> args = new ArrayList<>(List.of("-avioflags", "direct", "-probesize", "32", "-fflags", "nobuffer", "-f", "rawvideo", "-pixel_format", "nv12", "-video_size", width + "x" + height,
				"-framerate", "" + fps, "-color_range", "tv", "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", "-i", "pipe:0", "-an", "-fps_mode", "passthrough"));
		args.addAll(encoder.options(bits, fps));
		args.addAll(List.of("-color_range", "tv", "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709",
				"-bsf:v", "h264_metadata=aud=insert", "-flush_packets", "1", "-f", "h264", "pipe:1"));
		process = Ffmpeg.command(args).start();
		Ffmpeg.lower(process);
		writer = Thread.ofPlatform().daemon().name("Zenith clip writer").start(this::write);
		Thread.ofPlatform().daemon().name("Zenith clip reader").start(this::read);
		Thread.ofVirtual().start(() -> {
			try (var in = new BufferedReader(new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
				for (String line; (line = in.readLine()) != null; ) synchronized (said) {
					if (said.length() < 1500) said.append(line).append('\n');
				}
			} catch (IOException ignored) {
			}
		});
	}

	@Override
	public int width() {
		return width;
	}

	@Override
	public int height() {
		return height;
	}

	@Override
	public int fps() {
		return fps;
	}

	@Override
	public boolean take(FrameTap.Frame frame) {
		if (closed || failure != null || !waiting.offer(frame)) return false;
		taken.incrementAndGet();
		return true;
	}

	@Override
	public void skipped() {
		dropped.incrementAndGet();
	}

	/** Why it stopped by itself, or null while all is well. */
	String failure() {
		return failure;
	}

	private void fail(String why) {
		if (closed || failure != null) return;
		synchronized (said) {
			failure = said.isEmpty() ? why : said.toString().strip();
		}
	}

	private void write() {
		// Small pieces straight from the mapped copy. Moving whole pictures around pushes the game's own data out of the
		// processor's cache, which cost several times more frames than everything else here together.
		byte[] piece = new byte[65536];
		int size = width * height * 3 / 2;
		try (OutputStream out = process.getOutputStream()) {
			while (!closed) {
				FrameTap.Frame frame = waiting.poll(100, TimeUnit.MILLISECONDS);
				if (frame == null) {
					if (!process.isAlive()) throw new IOException("FFmpeg stopped");
					continue;
				}
				times.add(frame.time);
				ByteBuffer data = frame.view.data();
				try {
					for (int i = 0; i < size; i += piece.length) {
						int n = Math.min(piece.length, size - i);
						data.get(i, piece, 0, n);
						out.write(piece, 0, n);
					}
					out.flush();
				} finally {
					frame.done();
				}
			}
		} catch (IOException e) {
			fail(String.valueOf(e.getMessage()));
		} catch (InterruptedException ignored) {
		} finally {
			for (FrameTap.Frame f; (f = waiting.poll()) != null; ) f.done();
		}
	}

	/** Splits what comes back at the marker before every picture. */
	private void read() {
		byte[] data = new byte[1 << 20];
		int have = 0, scan = 0;
		try (InputStream in = process.getInputStream()) {
			while (true) {
				if (have == data.length) data = java.util.Arrays.copyOf(data, have * 2);
				int n = in.read(data, have, data.length - have);
				if (n < 0) break;
				have += n;
				int cut = 0;
				for (int i = Math.max(4, scan); i + 4 < have; i++) {
					// 00 00 00 01 09: the next picture begins, so the one before it is whole.
					if (data[i + 4] != 9 || data[i + 3] != 1 || data[i + 2] != 0 || data[i + 1] != 0 || data[i] != 0) continue;
					if (i > cut) file(data, cut, i - cut);
					cut = i;
				}
				if (cut > 0) System.arraycopy(data, cut, data, 0, have -= cut);
				scan = Math.max(0, have - 4);
			}
			if (have > 5 && closed) file(data, 0, have);
			if (!closed) {
				process.waitFor(500, TimeUnit.MILLISECONDS);
				fail("FFmpeg stopped");
			}
		} catch (IOException e) {
			fail(String.valueOf(e.getMessage()));
		} catch (InterruptedException ignored) {
		}
	}

	private void file(byte[] data, int from, int length) throws IOException {
		Long time = times.poll();
		if (time == null) return;
		boolean key = false;
		for (int i = from; i + 3 < from + length && i < from + 4096; i++) {
			if (data[i] == 0 && data[i + 1] == 0 && data[i + 2] == 1 && (data[i + 3] & 31) == 5) {
				key = true;
				break;
			}
		}
		ByteBuffer direct = org.lwjgl.system.MemoryUtil.memAlloc(length);
		try {
			footage.add(direct.put(data, from, length).flip(), time, key);
		} finally {
			org.lwjgl.system.MemoryUtil.memFree(direct);
		}
		filed.incrementAndGet();
	}

	/** Pretends the encoder died, for the owner's test. */
	void crash() {
		process.destroyForcibly();
	}

	/** Ends it. What was recorded stays in the footage. */
	void close() {
		if (closed) return;
		closed = true;
		Thread.ofVirtual().start(() -> {
			try {
				writer.join(1500);
				if (!process.waitFor(1500, TimeUnit.MILLISECONDS)) process.destroyForcibly();
			} catch (InterruptedException e) {
				process.destroyForcibly();
			}
		});
	}
}
