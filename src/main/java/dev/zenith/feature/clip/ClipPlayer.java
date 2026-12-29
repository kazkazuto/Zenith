package dev.zenith.feature.clip;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Zenith;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import org.lwjgl.system.MemoryUtil;

import javax.sound.sampled.*;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

/** Plays part of a clip inside the game. FFmpeg reads the file; the picture follows the sound. */
final class ClipPlayer implements AutoCloseable {
	static final int W = 960, H = 540, FPS = 30;
	private static final AudioFormat FORMAT = new AudioFormat(48_000, 16, 2, true, false);
	private static final int BYTES = W * H * 4;
	private static volatile ClipPlayer last;

	private record Frame(int number, ByteBuffer pixels) {
	}

	private final double from, to;
	private final BlockingQueue<Frame> ready = new LinkedBlockingQueue<>();
	private final BlockingQueue<ByteBuffer> spare = new LinkedBlockingQueue<>();
	private final CountDownLatch picture = new CountDownLatch(1);
	private final List<Process> running = new CopyOnWriteArrayList<>();
	private volatile boolean closed, read, paused;
	private volatile float volume = 1;
	private volatile String error = "";
	private volatile SourceDataLine line;
	/** With no sound left the clock is the time of day: what it said at a moment, and that moment. */
	private double said;
	private long saidAt;
	private boolean started;
	private int shown = -1;
	private Identifier id;
	private NativeImage image;
	private DynamicTexture texture;

	ClipPlayer(Path file, double from, double to) {
		this.from = from;
		this.to = to;
		last = this;
		for (int i = 0; i < 5; i++) spare.add(ByteBuffer.allocateDirect(BYTES));
		Thread.ofPlatform().daemon().name("Zenith clip picture").start(() -> pictures(file));
		Thread.ofPlatform().daemon().name("Zenith clip sound").start(() -> sound(file));
	}

	/** Waits for the last player to let go of its file, so it can be renamed or deleted. Never on the game thread. */
	static void letGo() throws InterruptedException {
		ClipPlayer p = last;
		if (p != null && p.closed) for (Process r : p.running) r.waitFor(3, TimeUnit.SECONDS);
	}

	private static String seconds(double s) {
		return String.format(Locale.ROOT, "%.3f", Math.max(0, s));
	}

	private Process start(List<String> after, Path file) throws IOException {
		List<String> args = new ArrayList<>(List.of("-ss", seconds(from), "-t", seconds(to - from), "-i", file.toString()));
		args.addAll(after);
		Process p = Ffmpeg.command(args).redirectError(ProcessBuilder.Redirect.DISCARD).start();
		running.add(p);
		if (closed) p.destroyForcibly();
		p.getOutputStream().close();
		return p;
	}

	private void pictures(Path file) {
		try {
			Process p = start(List.of("-an", "-vf", "fps=" + FPS + ",scale=" + W + ":" + H + ":force_original_aspect_ratio=decrease,pad=" + W + ":" + H + ":-1:-1:color=0x05070D", "-f", "rawvideo", "-pix_fmt", "rgba", "pipe:1"), file);
			try (var in = Channels.newChannel(p.getInputStream())) {
				for (int n = 0; !closed; n++) {
					ByteBuffer b = null;
					while (b == null && !closed) b = spare.poll(200, TimeUnit.MILLISECONDS);
					if (b == null) return;
					b.clear();
					while (b.hasRemaining()) if (in.read(b) < 0) break;
					if (b.hasRemaining()) {
						if (n == 0 && !closed) error = "Couldn't play the clip";
						return;
					}
					ready.add(new Frame(n, b));
					picture.countDown();
				}
			}
		} catch (IOException e) {
			if (!closed) {
				error = "Couldn't play the clip";
				Zenith.LOG.warn("Couldn't play a clip", e);
			}
		} catch (InterruptedException ignored) {
		} finally {
			read = true;
			picture.countDown();
		}
	}

	private void sound(Path file) {
		SourceDataLine out = null;
		try {
			InputStream in = start(List.of("-vn", "-f", "s16le", "-ar", "48000", "-ac", "2", "pipe:1"), file).getInputStream();
			byte[] b = new byte[4800];
			int n = in.readNBytes(b, 0, b.length);
			if (n < 4) return;
			picture.await();
			if (closed) return;
			out = AudioSystem.getSourceDataLine(FORMAT);
			out.open(FORMAT, 19_200);
			if (!paused) out.start();
			line = out;
			for (; n >= 4 && !closed; n = in.readNBytes(b, 0, b.length)) {
				float v = volume;
				n -= n % 4;
				for (int i = 0; i < n; i += 2) {
					int s = Math.round((short) (b[i] & 255 | b[i + 1] << 8) * v);
					b[i] = (byte) s;
					b[i + 1] = (byte) (s >> 8);
				}
				// Stopped while paused, a line takes nothing, so what is left goes in later.
				for (int at = 0; at < n && !closed; ) {
					at += out.write(b, at, n - at);
					if (at < n) Thread.sleep(10);
				}
			}
			if (!closed) out.drain();
		} catch (LineUnavailableException | IllegalArgumentException | IOException e) {
			// The picture is still worth having.
			Zenith.LOG.debug("No sound for a clip", e);
		} catch (InterruptedException ignored) {
		} finally {
			line = null;
			if (out != null) out.close();
		}
	}

	private double clock() {
		long now = System.nanoTime();
		SourceDataLine l = line;
		double at;
		if (l != null) at = Math.max(said, l.getMicrosecondPosition() / 1e6);
		else at = paused ? said : said + (now - saidAt) / 1e9;
		said = at;
		saidAt = now;
		return at;
	}

	/** Where it is in the clip, in seconds. */
	double at() {
		return Math.min(to, from + said);
	}

	boolean paused() {
		return paused;
	}

	void pause(boolean on) {
		if (paused == on) return;
		clock();
		paused = on;
		SourceDataLine l = line;
		if (l != null) {
			if (on) l.stop();
			else l.start();
		}
	}

	String error() {
		return error;
	}

	/** Every picture has been shown. */
	boolean over() {
		return read && ready.isEmpty();
	}

	int shown() {
		return shown;
	}

	/** Draws the picture that is due; false until there is one. */
	boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (closed) return false;
		var mc = Minecraft.getInstance();
		volume = mc.options.getSoundSourceVolume(SoundSource.MASTER);
		if (!started) {
			if (ready.isEmpty()) return false;
			started = true;
			saidAt = System.nanoTime();
		}
		double now = clock();
		Frame due = null;
		while (ready.peek() != null && (ready.peek().number <= now * FPS || shown < 0 && due == null)) {
			if (due != null) spare.add(due.pixels);
			due = ready.poll();
		}
		if (due != null) {
			if (image == null) {
				image = new NativeImage(W, H, false);
				texture = new DynamicTexture(() -> "zenith clip player", image);
				id = Identifier.fromNamespaceAndPath(Zenith.ID, "clip/player" + System.identityHashCode(this));
				mc.getTextureManager().register(id, texture);
			}
			MemoryUtil.memCopy(MemoryUtil.memAddress(due.pixels, 0), image.getPointer(), BYTES);
			texture.upload();
			shown = due.number;
			spare.add(due.pixels);
		}
		if (id == null) return false;
		float fit = Math.min(w / (float) W, h / (float) H);
		int dw = Math.max(1, Math.round(W * fit)), dh = Math.max(1, Math.round(H * fit));
		g.fill(x, y, x + w, y + h, 0xFF05070D);
		g.blit(RenderPipelines.GUI_TEXTURED, id, x + (w - dw) / 2, y + (h - dh) / 2, 0f, 0f, dw, dh, dw, dh);
		return true;
	}

	@Override
	public void close() {
		if (closed) return;
		closed = true;
		picture.countDown();
		running.forEach(Process::destroyForcibly);
		SourceDataLine l = line;
		if (l != null) {
			l.stop();
			l.flush();
		}
		if (id != null) Minecraft.getInstance().getTextureManager().release(id);
	}
}
