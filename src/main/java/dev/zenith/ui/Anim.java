package dev.zenith.ui;

import net.minecraft.util.Util;

import java.util.HashMap;
import java.util.Map;

/** Values that ease toward a target, frame-rate independent, keyed by name so a redrawn widget keeps its state. */
public final class Anim {
	private final Map<String, Float> values = new HashMap<>();
	private long last = Util.getMillis();
	private float dt;

	/** Call once a frame before reading any values. */
	public void frame() {
		long now = Util.getMillis();
		dt = Math.min(0.1f, (now - last) / 1000f);
		last = now;
	}

	/** Eases {@code key} toward {@code target} at {@code speed} (higher is snappier) and returns where it is now. */
	public float to(String key, float target, float speed) {
		Float v = values.get(key);
		if (v == null) {
			values.put(key, target);
			return target;
		}
		float next = v + (target - v) * (1f - (float) Math.exp(-dt * speed));
		if (Math.abs(target - next) < 0.001f) next = target;
		values.put(key, next);
		return next;
	}

	public float to(String key, boolean on) {
		return to(key, on ? 1f : 0f, 16f);
	}

	public void set(String key, float value) {
		values.put(key, value);
	}

	public static float clamp01(float t) {
		return Math.max(0f, Math.min(1f, t));
	}

	/** Ease-out cubic. */
	public static float out(float t) {
		float u = 1f - clamp01(t);
		return 1f - u * u * u;
	}

	public static int lerpColor(int a, int b, float t) {
		t = clamp01(t);
		int aa = a >>> 24, ar = a >> 16 & 255, ag = a >> 8 & 255, ab = a & 255;
		int ba = b >>> 24, br = b >> 16 & 255, bg = b >> 8 & 255, bb = b & 255;
		return Math.round(aa + (ba - aa) * t) << 24 | Math.round(ar + (br - ar) * t) << 16
				| Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
	}

	public static int withAlpha(int color, float alpha) {
		return Math.round((color >>> 24) * clamp01(alpha)) << 24 | color & 0xFFFFFF;
	}
}
