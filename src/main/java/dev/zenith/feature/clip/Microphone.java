package dev.zenith.feature.clip;

import dev.zenith.Zenith;
import org.lwjgl.openal.*;
import org.lwjgl.system.MemoryUtil;

import java.nio.IntBuffer;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The microphone, through the sound library the game already has. It is open only while something here is listening, and
 * closes the moment the last one stops.
 */
final class Microphone {
	interface Ear {
		/** 48 kHz mono, on the microphone's own thread; keep it short. */
		void heard(short[] data, int count, long time);
	}

	private static final List<Ear> EARS = new CopyOnWriteArrayList<>();
	private static volatile Thread thread;
	private static volatile String device = "", error = "";
	private static volatile float level;
	/** Lets the owner's test see what happens without one. */
	static volatile boolean pretendNone;

	private Microphone() {
	}

	static List<String> devices() {
		try {
			var all = ALUtil.getStringList(0L, ALC11.ALC_CAPTURE_DEVICE_SPECIFIER);
			return all == null ? List.of() : all.stream().distinct().toList();
		} catch (Throwable e) {
			Zenith.LOG.debug("Couldn't list microphones", e);
			return List.of();
		}
	}

	static String error() {
		return error;
	}

	/** How loud it is right now, 0 to 1. */
	static float level() {
		return level;
	}

	static boolean open() {
		return thread != null;
	}

	static synchronized void use(String name) {
		if (name.equals(device)) return;
		device = name;
		restart();
	}

	static synchronized void listen(Ear ear) {
		if (!EARS.contains(ear)) EARS.add(ear);
		if (thread == null) start();
	}

	static synchronized void stop(Ear ear) {
		EARS.remove(ear);
		if (EARS.isEmpty()) end();
	}

	static synchronized void restart() {
		if (thread == null) return;
		end();
		start();
	}

	private static void end() {
		Thread t = thread;
		thread = null;
		level = 0;
		if (t != null) t.interrupt();
	}

	private static void start() {
		error = "";
		thread = Thread.ofPlatform().daemon().name("Zenith microphone").unstarted(Microphone::run);
		thread.start();
	}

	private static void run() {
		short[] data = new short[Track.RATE / 2];
		var direct = MemoryUtil.memAllocShort(data.length);
		IntBuffer ready = MemoryUtil.memAllocInt(1);
		try {
			while (thread == Thread.currentThread()) {
				long mic = pretendNone ? 0 : ALC11.alcCaptureOpenDevice(device.isEmpty() ? null : device, Track.RATE, AL10.AL_FORMAT_MONO16, Track.RATE / 2);
				if (mic == 0) {
					error = "No microphone found";
					Thread.sleep(3000);
					continue;
				}
				error = "";
				ALC11.alcCaptureStart(mic);
				try {
					long quiet = System.nanoTime();
					while (thread == Thread.currentThread() && !pretendNone) {
						ALC10.alcGetIntegerv(mic, ALC11.ALC_CAPTURE_SAMPLES, ready);
						int n = Math.min(ready.get(0), data.length);
						long now = System.nanoTime();
						if (n == 0) {
							// An unplugged one just goes silent, so it is opened again.
							if (now - quiet > 4_000_000_000L) break;
							Thread.sleep(10);
							continue;
						}
						quiet = now;
						direct.clear().limit(n);
						ALC11.alcCaptureSamples(mic, direct, n);
						direct.get(0, data, 0, n);
						int high = 0;
						for (int i = 0; i < n; i++) high = Math.max(high, Math.abs(data[i]));
						level = Math.max(high / 32768f, level * .85f);
						for (Ear e : EARS) e.heard(data, n, now);
						Thread.sleep(10);
					}
				} finally {
					ALC11.alcCaptureStop(mic);
					ALC11.alcCaptureCloseDevice(mic);
				}
			}
		} catch (InterruptedException ignored) {
		} catch (Throwable e) {
			error = "The microphone couldn't be opened";
			Zenith.LOG.warn("Microphone", e);
		} finally {
			MemoryUtil.memFree(direct);
			MemoryUtil.memFree(ready);
		}
	}
}
