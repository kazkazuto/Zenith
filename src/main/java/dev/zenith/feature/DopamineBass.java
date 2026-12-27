package dev.zenith.feature;

import dev.zenith.Zenith;

import java.util.Locale;

/** Bass energy and attack envelope. Only the pulse level crosses over to the HUD. */
public final class DopamineBass {
	public static final boolean SUPPORTED = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
	private static volatile Thread worker;
	private static volatile float level, kick, body;
	private static volatile boolean connected;
	private static volatile long retryAfter;

	private DopamineBass() {}

	static synchronized void active(boolean wanted) {
		if (!wanted || !SUPPORTED) {
			if (worker != null) {
				Thread old = worker;
				worker = null;
				old.interrupt();
			}
			level = kick = body = 0;
			connected = false;
			retryAfter = 0;
			return;
		}
		if (worker != null || System.nanoTime() < retryAfter) return;
		worker = Thread.ofPlatform().name("Zenith bass").daemon().unstarted(() -> {
			try {
				WindowsPlayback.listen();
			} catch (RuntimeException | LinkageError e) {
				Zenith.LOG.debug("Windows playback unavailable for Dopamine", e);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} finally {
				synchronized (DopamineBass.class) {
					if (worker == Thread.currentThread()) {
						level = kick = body = 0;
						connected = false;
						retryAfter = System.nanoTime() + 5_000_000_000L;
						worker = null;
					}
				}
			}
		});
		worker.start();
	}

	static synchronized void publish(Detector detector) {
		if (worker == Thread.currentThread()) {
			connected = true;
			kick = (float)detector.attack;
			body = (float)detector.sustain;
			level = detector.level();
		}
	}

	static float level() { return level; }
	public static boolean connected() { return connected; }

	public static float level(dev.zenith.Config.DopamineMix m) {
		float raw = m.response == 1 ? kick : m.response == 2 ? body : level;
		return Math.min(1, raw * m.sensitivity / 100f);
	}

	// Filter channels independently. Averaging the samples first loses out-of-phase bass.
	static final class Detector {
		private final Channel[] channels;
		private final double highPass;
		private double energy, wide, fast, average, peak, attack, sustain;

		Detector(int rate) { this(rate, 1); }

		Detector(int rate, int count) {
			highPass = 1 - Math.exp(-2 * Math.PI * 22 / rate);
			channels = new Channel[count];
			for (int i = 0; i < count; i++) channels[i] = new Channel(rate);
		}

		private static final class Channel {
			double dc;
			final LowPass first, second;
			Channel(int rate) {
				first = new LowPass(rate, .541196);
				second = new LowPass(rate, 1.306563);
			}
		}

		// Two biquads give a flat bass band and a steep roll-off above the kick range.
		private static final class LowPass {
			final double b, a1, a2;
			double z1, z2;
			LowPass(int rate, double q) {
				double k = Math.tan(Math.PI * 155 / rate);
				double norm = 1 / (1 + k / q + k*k);
				b = k*k * norm;
				a1 = 2 * (k*k - 1) * norm;
				a2 = (1 - k / q + k*k) * norm;
			}
			double apply(double x) {
				double y = b*x + z1;
				z1 = 2*b*x - a1*y + z2;
				z2 = b*x - a2*y;
				return y;
			}
		}

		void sample(double input) { sample(0, input); }

		void sample(int index, double input) {
			Channel ch = channels[index];
			if (!Double.isFinite(input)) input = 0;
			ch.dc += highPass * (input - ch.dc);
			double low = ch.second.apply(ch.first.apply(input - ch.dc));
			energy += low * low;
			wide += input * input;
		}

		float level() { return (float)Math.min(1, .38 * sustain + .85 * attack); }

		float finish(int frames, double seconds) {
			double n = (double)frames * channels.length;
			double bass = Math.max(0, Math.sqrt(energy / n) - .045 * Math.sqrt(wide / n) - .00008);
			energy = wide = 0;
			// Follow bass energy across packet boundaries, then compare against a slower local
			// baseline. A loud hit should not mask the next, quieter one.
			fast += (bass - fast) * (1 - Math.exp(-seconds / .018));
			peak = Math.max(.00085, Math.max(fast, peak * Math.exp(-seconds / .24)));
			average += (fast - average) * (1 - Math.exp(-seconds / .12));
			double onset = Math.clamp((fast - average * 1.12) * 2.2 / peak, 0, 1);
			attack = Math.max(onset, attack * Math.exp(-seconds / .071));
			sustain += (fast / peak - sustain) * (1 - Math.exp(-seconds / .038));
			return level();
		}
	}
}
