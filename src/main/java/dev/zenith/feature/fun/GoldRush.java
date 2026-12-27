package dev.zenith.feature.fun;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Quads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Style;

import java.util.Random;

/**
 * The gold rush around a pirate token find: the whole screen glows gold, gold edges and a shimmering frame close in,
 * confetti cannons fire from both corners, gold coins rain, fireworks burst, and banners scroll along the top and
 * bottom, all around the token in the middle so it's never hidden. Everything is worked out from the time alone, so
 * any moment of it can be drawn exactly (for previews and recordings).
 */
final class GoldRush {
	private static final int[] GOLD = {0xFFFFD700, 0xFFFFC107, 0xFFFFF3B0, 0xFFFFA000, 0xFFFFFFFF, 0xFFE6B422, 0xFFFFE680};
	private static final int CONFETTI = 260, COINS = 46, BURSTS = 10, STARS = 36;

	private GoldRush() {
	}

	/** How far the screen shakes now: {x, y}. */
	static float[] shake(long t, long boom) {
		long d = t - boom;
		if (d < 0 || d > 550) return new float[]{0, 0};
		float k = 1 - d / 550f;
		return new float[]{(float) Math.sin(d / 18.0) * 6 * k * k, (float) Math.cos(d / 23.0) * 5 * k * k};
	}

	/** Draws the rush {@code t} ms in, for a find whose big moment is {@code boom} and which lasts {@code len}. */
	static void draw(GuiGraphicsExtractor g, long t, long boom, long len, int odds) {
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		int w = g.guiWidth(), h = g.guiHeight();
		float out = t > len - 900 ? Math.max(0, (len - t) / 900f) : 1f;
		float build = clamp((float) t / boom);
		float after = clamp((t - boom) / 300f);
		float level = (0.35f * build + 0.65f * after) * out;

		// Thousands of tiny fills otherwise each trigger Minecraft's layer intersection search.
		// Keep the strips in paint order and submit together up to each texture or pose change.
		int reach = Math.max(w, h);
		Quads layer = new Quads(65 + 3 * STARS + (after > 0 ? 2 * reach + 540 : 0));
		// The whole screen washes gold, pulsing with the music.
		float pulse = 0.5f + 0.5f * (float) Math.sin(t / 160.0);
		Draw.rect(layer, 0, 0, w, h, Anim.withAlpha(0xFFFFB300, (0.07f + 0.07f * pulse * after) * level));
		// Gold glowing in from every edge.
		for (int i = 0; i < 16; i++) {
			float k = 1 - i / 16f;
			int c = Anim.withAlpha(Anim.lerpColor(0xFFFF8F00, 0xFFFFE07A, i / 16f), 0.075f * k * level);
			int s = i * Math.max(2, Math.min(w, h) / 70);
			int th = Math.max(2, Math.min(w, h) / 70);
			Draw.rect(layer, 0, s, w, th, c);
			Draw.rect(layer, 0, h - s - th, w, th, c);
			Draw.rect(layer, s, 0, th, h, c);
			Draw.rect(layer, w - s - th, 0, th, h, c);
		}

		// Light sweeping down from the top corners.
		if (after > 0) for (int side = 0; side < 2; side++) {
			double base = side == 0 ? Math.PI * 0.25 : Math.PI * 0.75;
			for (int r = 0; r < 5; r++) {
				double a = base + Math.sin(t / 900.0 + r * 1.3 + side) * 0.35;
				double dx = Math.cos(a), dy = Math.sin(a);
				for (int d = 0; d < reach; d += 5) {
					int x = side == 0 ? (int) (dx * d) : w + (int) (dx * d);
					int y = (int) (dy * d);
					float fall = 1 - d / (float) reach;
					int s = 2 + (int) (d / 40f);
					Draw.rect(layer, x - s / 2, y - s / 2, s, s, Anim.withAlpha(0xFFFFF1B8, 0.05f * fall * level));
				}
			}
		}

		// Twinkling stars dotted around the edges of the screen (kept clear of the middle).
		Random sr = new Random(7);
		for (int i = 0; i < STARS; i++) {
			float fx = sr.nextFloat(), fy = sr.nextFloat();
			if (Math.abs(fx - 0.5f) < 0.22f && Math.abs(fy - 0.42f) < 0.3f) fx = fx < 0.5f ? fx * 0.5f : 0.75f + fx * 0.25f;
			float tw = (float) Math.abs(Math.sin(t / (140.0 + i * 7) + i));
			int x = Math.round(fx * w), y = Math.round(fy * h), s = 1 + Math.round(tw * 3);
			int c = Anim.withAlpha(tw > 0.75f ? 0xFFFFFFFF : 0xFFFFD34D, level * (0.3f + 0.7f * tw));
			Draw.rect(layer, x - s * 2, y, s * 4 + 1, 1, c);
			Draw.rect(layer, x, y - s * 2, 1, s * 4 + 1, c);
			Draw.rect(layer, x - 1, y - 1, 3, 3, c);
		}

		// Fireworks: bursts of gold sparks high on both sides.
		Random fr = new Random(11);
		for (int b = 0; b < BURSTS; b++) {
			long at = boom + 120 + b * 420L + fr.nextInt(150);
			float bx = (fr.nextBoolean() ? 0.08f + fr.nextFloat() * 0.25f : 0.67f + fr.nextFloat() * 0.25f) * w;
			float by = (0.12f + fr.nextFloat() * 0.35f) * h;
			int color = GOLD[fr.nextInt(GOLD.length)];
			long d = t - at;
			if (d < 0 || d > 1400) continue;
			float life = d / 1400f;
			for (int s = 0; s < 34; s++) {
				double ang = s * Math.PI * 2 / 34 + b;
				float sp = 1.0f + (s % 3) * 0.25f;
				float dist = (float) (1 - Math.pow(1 - Math.min(1, d / 700f), 3)) * 46 * sp * (Math.min(w, h) / 270f);
				float x = bx + (float) Math.cos(ang) * dist, y = by + (float) Math.sin(ang) * dist + life * life * 30;
				float a = (1 - life) * out;
				int sz = life < 0.3f ? 3 : 2;
				Draw.rect(layer, Math.round(x), Math.round(y), sz, sz, Anim.withAlpha(s % 4 == 0 ? 0xFFFFFFFF : color, a));
				// A short trail behind each spark.
				float tx = bx + (float) Math.cos(ang) * dist * 0.8f, ty = by + (float) Math.sin(ang) * dist * 0.8f + life * life * 24;
				Draw.rect(layer, Math.round(tx), Math.round(ty), 1, 1, Anim.withAlpha(color, a * 0.5f));
			}
			if (d < 140) {
				layer.draw(g);
				Draw.circle(g, Math.round(bx), Math.round(by), 6 + (int) (d / 14), Anim.withAlpha(0xFFFFFFFF, (1 - d / 140f) * 0.6f));
				layer = new Quads(640);
			}
		}

		// Gold coins raining from the top, spinning as they fall.
		Random cr = new Random(23);
		for (int i = 0; i < COINS; i++) {
			long start = boom - 300 + cr.nextInt(5200);
			float x0 = cr.nextFloat() * w, speed = (0.10f + cr.nextFloat() * 0.10f) * h / 1000f * 2.2f;
			int r = 3 + cr.nextInt(4);
			float spin = 0.004f + cr.nextFloat() * 0.01f, ph = cr.nextFloat() * 6;
			long d = t - start;
			if (d < 0) continue;
			float y = -10 + d * speed;
			if (y > h + 10) continue;
			float x = x0 + (float) Math.sin(d / 500.0 + ph) * 8;
			float face = (float) Math.abs(Math.cos(d * spin + ph));
			coin(layer, Math.round(x), Math.round(y), r, face, out);
		}

		layer.draw(g);

		// Confetti: two cannons from the bottom corners at the big moment, again a little later, then a steady fall from the top.
		Random kr = new Random(31);
		for (int i = 0; i < CONFETTI; i++) {
			int kind = i < 90 ? 0 : i < 150 ? 1 : 2;
			long start;
			float x, y;
			int color = GOLD[kr.nextInt(GOLD.length)];
			float vx, vy, rot0 = kr.nextFloat() * 6, rotSp = (kr.nextFloat() - 0.5f) * 0.03f;
			int pw = 2 + kr.nextInt(3), ph = 3 + kr.nextInt(4);
			if (kind < 2) {
				start = boom + (kind == 1 ? 2100 : 0) + kr.nextInt(160);
				boolean left = (i & 1) == 0;
				x = left ? -4 : w + 4;
				y = h + 4;
				float ang = (float) Math.toRadians(left ? -55 - kr.nextFloat() * 25 : -125 + kr.nextFloat() * 25);
				float sp = (0.55f + kr.nextFloat() * 0.6f) * h / 1000f * 1.9f;
				vx = (float) Math.cos(ang) * sp;
				vy = (float) Math.sin(ang) * sp;
			} else {
				start = boom + 200 + kr.nextInt((int) Math.max(1, len - boom - 1600));
				x = kr.nextFloat() * w;
				y = -8;
				vx = (kr.nextFloat() - 0.5f) * 0.02f;
				vy = (0.05f + kr.nextFloat() * 0.05f) * h / 1000f;
			}
			long d = t - start;
			if (d < 0 || d > 5200) continue;
			// Fired fast, slowed by the air, then drifting down and fluttering.
			float drag = (float) (1 - Math.exp(-d / 650.0)) * 650;
			float px = x + vx * drag + (float) Math.sin(d / 260.0 + i) * 5;
			float py = y + vy * drag + (kind < 2 ? (float) (d * d) * 0.000045f * h / 270f : vy * (d - drag) * 0.0f);
			if (kind == 2) py = y + vy * d;
			if (py > h + 10 || px < -20 || px > w + 20) continue;
			float flip = (float) Math.cos(d / 110.0 + i);
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(px, py);
			pose.rotate(rot0 + d * rotSp);
			int hh = Math.max(1, Math.round(ph * Math.abs(flip)));
			Draw.rect(g, -pw / 2, -hh / 2, pw, hh, Anim.withAlpha(flip > 0 ? color : Anim.lerpColor(color, 0xFF7A4A00, 0.35f), out));
			pose.popMatrix();
		}

		// A shimmering gold frame with diamond corners.
		if (after > 0) {
			Quads frame = new Quads((w + h) / 2 + 80);
			int inset = 5, th = 2;
			float a = after * out;
			for (int x = inset; x < w - inset; x += 4) {
				float wave = (float) Math.sin(t / 120.0 - x / 18.0) * 0.5f + 0.5f;
				int c = Anim.withAlpha(Anim.lerpColor(0xFFC88A00, 0xFFFFF6C8, wave), a);
				Draw.rect(frame, x, inset, 4, th, c);
				Draw.rect(frame, x, h - inset - th, 4, th, c);
			}
			for (int y = inset; y < h - inset; y += 4) {
				float wave = (float) Math.sin(t / 120.0 - y / 18.0) * 0.5f + 0.5f;
				int c = Anim.withAlpha(Anim.lerpColor(0xFFC88A00, 0xFFFFF6C8, wave), a);
				Draw.rect(frame, inset, y, th, 4, c);
				Draw.rect(frame, w - inset - th, y, th, 4, c);
			}
			int ds = 7 + Math.round(2 * pulse);
			diamond(frame, inset + 1, inset + 1, ds, a);
			diamond(frame, w - inset - 1, inset + 1, ds, a);
			diamond(frame, inset + 1, h - inset - 1, ds, a);
			diamond(frame, w - inset - 1, h - inset - 1, ds, a);
			frame.draw(g);
		}

		// Banners scrolling across the top and bottom.
		if (after > 0) {
			String text = "  ✦ PIRATE TOKEN ✦ JACKPOT ✦ 1 IN " + String.format("%,d", odds) + " ✦ TREASURE FOUND";
			float a = after * out;
			int[] offsets = new int[text.length() + 1];
			for (int i = 0; i < text.length(); i++) {
				offsets[i + 1] = offsets[i] + font.width(text.substring(i, i + 1));
			}
			banner(g, font, text, offsets, 14, w, t, a, false);
			banner(g, font, text, offsets, h - 74, w, t, a, true);
		}

		// The big flash.
		long d = t - boom;
		if (d >= 0 && d < 450) {
			float f = 1 - d / 450f;
			Draw.rect(g, 0, 0, w, h, Anim.withAlpha(0xFFFFF4CC, 0.75f * f * f));
		}
	}

	private static void banner(GuiGraphicsExtractor g, Font font, String text, int[] offsets, int y, int w, long t, float a, boolean reverse) {
		Draw.rect(g, 0, y, w, 13, Anim.withAlpha(0xFF2A1600, 0.55f * a));
		Draw.rect(g, 0, y, w, 1, Anim.withAlpha(0xFFFFD34D, a));
		Draw.rect(g, 0, y + 12, w, 1, Anim.withAlpha(0xFFFFD34D, a));
		int tw = offsets[text.length()];
		if (tw <= 0) return;
		int off = (int) ((t / 14) % tw);
		if (reverse) off = tw - off;
		// Submit one colored run per repeat, keeping the wave continuous across repeats.
		for (int x = -off; x < w; x += tw) {
			int start = x;
			Draw.text(g, font, sink -> {
				for (int i = 0; i < text.length(); i++) {
					int cx = start + offsets[i];
					float wave = (float) Math.sin(t / 150.0 - cx / 25.0) * 0.5f + 0.5f;
					int rgb = Anim.lerpColor(0xFFFFB300, 0xFFFFF6C8, wave) & 0xFFFFFF;
					if (!sink.accept(i, Style.EMPTY.withColor(rgb), text.charAt(i))) return false;
				}
				return true;
			}, x, y + 3, Anim.withAlpha(0xFFFFFFFF, a));
		}
	}

	private static void diamond(Quads g, int cx, int cy, int r, float a) {
		for (int i = -r; i <= r; i++) {
			int half = r - Math.abs(i);
			Draw.rect(g, cx - half, cy + i, half * 2 + 1, 1, Anim.withAlpha(Math.abs(i) < r / 3 ? 0xFFFFFFFF : 0xFFFFC107, a));
		}
	}

	private static void coin(Quads g, int cx, int cy, int r, float face, float a) {
		int wr = Math.max(1, Math.round(r * Math.max(0.15f, face)));
		for (int y = -r; y <= r; y++) {
			int half = (int) Math.round(Math.sqrt(r * r - y * y) * wr / (double) r);
			int c = y < -r / 3 ? 0xFFFFF0A0 : y > r / 3 ? 0xFFC78A00 : 0xFFFFC21A;
			Draw.rect(g, cx - half, cy + y, half * 2 + 1, 1, Anim.withAlpha(c, a));
		}
		if (face > 0.5f) Draw.rect(g, cx - wr / 3, cy - r / 2, Math.max(1, wr / 3), 1, Anim.withAlpha(0xFFFFFFFF, a));
	}

	private static float clamp(float v) {
		return Math.max(0, Math.min(1, v));
	}
}
