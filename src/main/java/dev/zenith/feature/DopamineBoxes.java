package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Quads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

import java.awt.Color;
import java.util.concurrent.ThreadLocalRandom;

/** Analytic reflections and trails. All boxes, sparks and edge bars share one HUD batch. */
final class DopamineBoxes {
	private static final int[] COLORS = {0xFF8A00C9, 0xFFB000A0, 0xFF5A00D0, 0xFFC80020, 0xFFE05A00, 0xFF00A0C8, 0xFF20B030, 0xFFD0B000, 0xFF0050E0};
	private static final Box[] boxes = new Box[Config.MAX_DVD_BOXES];
	private static final Burst[] bursts = new Burst[32];
	private static final float[] history = new float[32];
	private static long lastFrame, lastHit = -1000, lastSample;
	private static int burstIndex, sampleIndex;
	private static boolean bounced;

	private DopamineBoxes() {}

	static void hit(long now) { lastHit = now; }

	static boolean takeBounce() {
		boolean result = bounced;
		bounced = false;
		return result;
	}

	// A phase of 0..1 crosses the viewport, 1..2 returns. Retain overshoot even at low FPS.
	private static int position(double phase, int span) {
		return (int)Math.round((1 - Math.abs(phase - 1)) * span);
	}

	private static final class Box {
		double x = Math.random() * 2, y = Math.random() * 2;
		int tint, left, top, color;

		Box(int index) { tint = index % COLORS.length; }

		void move(double dx, double dy, int w, int h, int base, int size, int rainbow, float pulse, long now, boolean sparks) {
			double nx = x + dx, ny = y + dy;
			boolean wallX = (int)nx != (int)x, wallY = (int)ny != (int)y;
			x = nx % 2;
			y = ny % 2;
			left = Math.clamp(position(x, w - base) - (size-base)/2, 0, w-size);
			top = Math.clamp(position(y, h - base) - (size-base)/2, 0, h-size);
			if (wallX || wallY) {
				bounced = true;
				tint = (tint + ThreadLocalRandom.current().nextInt(1, COLORS.length)) % COLORS.length;
				if (sparks && (bursts[burstIndex] == null || now - bursts[burstIndex].start >= 280)) {
					// Locate the last crossing in this frame, even if the box has already moved away.
					double backX = wallX ? (nx % 1) / dx : Double.POSITIVE_INFINITY;
					double backY = wallY ? (ny % 1) / dy : Double.POSITIVE_INFINITY;
					double back = Math.min(backX, backY);
					int sx = backX <= backY ? (x < 1 ? 0 : w) : position((nx - dx * back) % 2, w);
					int sy = backY <= backX ? (y < 1 ? 0 : h) : position((ny - dy * back) % 2, h);
					Burst b = bursts[burstIndex];
					if (b == null) bursts[burstIndex] = b = new Burst();
					burstIndex = (burstIndex + 1) % bursts.length;
					b.start = now;
					b.vertical = backX <= backY;
					b.x = sx;
					b.y = sy;
					b.color = rainbow != 0 ? rainbow : COLORS[tint];
				}
			}
			color = rainbow != 0 ? rainbow : COLORS[tint];
			if (pulse > 0) color = Anim.lerpColor(color, 0xffffffff, .32f * Math.min(1, pulse));
		}

		void trail(Quads q, int w, int h, int base, double step, int length, int opacity) {
			for (int i = length; i > 0; i--) {
				int side = Math.max(2, base - base * i / (length * 2));
				int tx = position((x + 2 - (i * step / Math.max(1, w - base)) % 2) % 2, w - base) + (base-side)/2;
				int ty = position((y + 2 - (i * step / Math.max(1, h - base)) % 2) % 2, h - base) + (base-side)/2;
				q.add(tx, ty, tx + side, ty + side, alpha(color, opacity * 120 * (length+1-i) / (100 * (length+1))));
			}
		}
	}

	private static final class Burst {
		long start;
		boolean vertical;
		int x, y, color;

		void draw(Quads q, long now, int height, int count) {
			float t = (now - start) / 280f;
			if (t >= 1) return;
			int r = Math.round(height * .09f * t * (2 - t));
			int s = Math.max(1, Math.round(height * .007f * (1 - t)));
			int c = alpha(color, (int)(230 * (1 - t)));
			for (int i = 0; i < count; i++) {
				float offset = count == 1 ? 0 : i * 2f / (count - 1) - 1;
				int normal = Math.round(r * (1 - Math.abs(offset) / 3)), tangent = Math.round(r * offset);
				int px = x + (vertical ? (x == 0 ? normal : -normal) : tangent);
				int py = y + (vertical ? tangent : (y == 0 ? normal : -normal));
				q.add(px, py, px+s, py+s, c);
			}
		}
	}

	private static int alpha(int rgb, int a) { return rgb & 0xffffff | a << 24; }

	// Send each hit and playback peak out from the center along both edges.
	private static void waves(Quads q, long now, float phase, float level, int w, int h, int width) {
		if (now - lastSample >= 25) {
			sampleIndex = (sampleIndex + 1) % history.length;
			history[sampleIndex] = 0;
			lastSample = now;
		}
		history[sampleIndex] = Math.max(history[sampleIndex], level);
		for (int i = 0; i < history.length; i++) {
			float peak = history[Math.floorMod(sampleIndex - i, history.length)];
			int length = 2 + (int)(w * .00055f * width * peak * (1 - i / 36f));
			int y0 = i * h / 64, y1 = Math.max(y0+1, (i+1)*h/64 - 1);
			int color = alpha(Color.HSBtoRGB(phase + i / 48f, .76f, 1), 135 + (int)(100 * peak));
			for (int side = -1; side <= 1; side += 2) {
				int y = h / 2 + (side < 0 ? -y1 : y0);
				q.add(0, y, length, y+y1-y0, color);
				q.add(w-length, y, w, y+y1-y0, color);
			}
		}
	}

	static void draw(GuiGraphicsExtractor g) {
		Config c = Config.get();
		Minecraft mc = Minecraft.getInstance();
		var m = c.dopamineMix();
		if (!c.dopamine || !(m.dvd || m.waves) || mc.options.hideGui) {
			lastFrame = 0;
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		long now = Util.getMillis();
		if (lastFrame == 0 || now - lastFrame > 1000) {
			java.util.Arrays.fill(history, 0);
			lastFrame = now;
		}
		double dt = Math.clamp(now - lastFrame, 0, 100) / 1000.0;
		lastFrame = now;
		int count = m.dvd ? m.dvdCount : 0;
		float pulse = m.bass ? DopamineBass.level(m) * m.pulse / 100f : 0;
		if (m.clickPulse) pulse = Math.max(pulse, 1 - (now - lastHit) / 240f);
		int base = Math.min(Math.min(w, h), Math.max(4, Math.round(Math.max(24, h * .14f) * m.boxSize / 100f)));
		int size = Math.min(Math.min(w, h), Math.round(base * (1 + (m.pulseSize ? .45f * pulse : 0))));
		double velocity = h * .32 * m.dvdSpeed / 100 * (1 + (m.pulseSpeed ? (c.dopamineMax ? .4 : 1.5) * pulse : 0));
		double dx = velocity * dt / Math.max(1, w-base), dy = velocity * dt / Math.max(1, h-base);
		float hue = (now % 420000L) * m.rainbowSpeed % 420000L / 420000f;
		boolean trails = m.trails, sparks = m.dvd && m.sparks, waves = m.waves;
		boolean compact = count > 32 || base < 24;
		Quads q = new Quads(count * ((compact ? 5 : 1) + (trails ? m.trailLength : 0)) + (sparks ? bursts.length * m.sparkCount : 0) + (waves ? 128 : 0));
		for (int i = 0; i < count; i++) {
			Box b = boxes[i];
			if (b == null) boxes[i] = b = new Box(i);
			int rgb = m.rainbow ? Color.HSBtoRGB(hue + i * .618034f, .85f, 1) : 0;
			b.move(dx, dy, w, h, base, size, rgb, m.pulseBrightness ? pulse : 0, now, sparks);
			if (trails) b.trail(q, w, h, base, Math.min(base * .38, velocity * .028), m.trailLength, m.opacity);
		}
		if (sparks) for (Burst b : bursts) if (b != null) b.draw(q, now, h, m.sparkCount);
		for (int i = 0; i < count; i++) {
			Box b = boxes[i];
			int x = b.left, y = b.top;
			q.add(x, y, x+size, y+size, alpha(b.color, (compact ? 210 : 255) * m.opacity / 100));
			if (compact) {
				int t = Math.max(1, size / 14), cx = x+size/2, cy = y+size/2;
				q.add(x, y, x+size, y+t, alpha(0xffffff, 0x66 * m.opacity / 100));
				q.add(cx-t, y+size/6, cx+t, y+size-size/6, alpha(0xffffff, 0xcf * m.opacity / 100));
				q.add(x+size/5, cy-t, x+size-size/5, cy+t, alpha(0xffffff, 0xcf * m.opacity / 100));
				q.add(cx-2*t, cy-2*t, cx+2*t, cy+2*t, alpha(0xffffff, 0xaa * m.opacity / 100));
				q.add(cx+2*t, cy-4*t, cx+3*t, cy-3*t, alpha(0xffffff, 0xee * m.opacity / 100));
			}
		}
		if (waves) waves(q, now, hue, Math.min(1, pulse), w, h, m.waveWidth);
		q.draw(g);
		if (compact) return;
		int textWidth = mc.font.width("Dopamine");
		float scale = (size - 6) / (float)textWidth;
		var pose = g.pose();
		for (int i = 0; i < count; i++) {
			Box b = boxes[i];
			pose.pushMatrix();
			pose.translate(b.left + size / 2f, b.top + size / 2f - 4 * scale);
			pose.scale(scale, scale);
			Draw.text(g, mc.font, "Dopamine", -textWidth / 2, 0, alpha(0x1A1A1A, 255 * m.opacity / 100));
			pose.popMatrix();
		}
	}
}
