package dev.zenith.arcade;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Shared bits for the arcade: rainbow colours, big text, particles, floating numbers, screen shake and sounds. */
public final class Fx {
	public static final Random RANDOM = new Random();

	private Fx() {
	}

	public static float time() {
		return (Util.getMillis() % 10_000_000L) / 1000f;
	}

	/** The rainbow at an offset (0-1 around the wheel), moving with time. */
	public static int rgb(float offset) {
		return Theme.hsv(time() * 0.25f + offset, 0.75f, 1f);
	}

	public static int rgb(float offset, float sat, float val) {
		return Theme.hsv(time() * 0.25f + offset, sat, val);
	}

	public static Font font() {
		return Minecraft.getInstance().font;
	}

	/** Text at a scale; {@code align} -1 left, 0 centre, 1 right. With {@code shadow} a dark copy sits under it. */
	public static void text(GuiGraphicsExtractor g, String s, float x, float y, float scale, int color, int align, boolean shadow) {
		Font f = font();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		int w = f.width(s), ox = align == 0 ? -w / 2 : align > 0 ? -w : 0;
		if (shadow) g.text(f, s, ox + 1, 1, ((color >>> 24) * 3 / 5) << 24 | 0x101018, false);
		g.text(f, s, ox, 0, color, false);
		pose.popMatrix();
	}

	/** Text with each letter its own rainbow colour, bobbing in a wave. */
	public static void rainbowText(GuiGraphicsExtractor g, String s, float cx, float y, float scale, boolean wave) {
		Font f = font();
		float w = f.width(s) * scale, x = cx - w / 2;
		for (int i = 0; i < s.length(); i++) {
			String ch = s.substring(i, i + 1);
			float yy = y + (wave ? (float) Math.sin(time() * 4 - i * 0.5) * scale * 1.5f : 0);
			text(g, ch, x, yy, scale, rgb(i * 0.06f), -1, true);
			x += f.width(ch) * scale;
		}
	}

	/** An item icon at a scale (16 px times scale). */
	public static void item(GuiGraphicsExtractor g, ItemStack stack, float x, float y, float scale) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		g.item(stack, 0, 0);
		pose.popMatrix();
	}

	/** A box with an animated rainbow border. */
	public static void rgbBox(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, float phase, int thick) {
		Draw.rect(g, x, y, w, h, fill);
		int seg = 6;
		for (int i = 0; i < w; i += seg) {
			int c = rgb(phase + i / (float) (w + h) * 0.8f);
			Draw.rect(g, x + i, y, Math.min(seg, w - i), thick, c);
			Draw.rect(g, x + w - i - Math.min(seg, w - i), y + h - thick, Math.min(seg, w - i), thick, rgb(phase + 0.4f + i / (float) (w + h) * 0.8f));
		}
		for (int i = 0; i < h; i += seg) {
			Draw.rect(g, x + w - thick, y + i, thick, Math.min(seg, h - i), rgb(phase + 0.2f + i / (float) (w + h) * 0.8f));
			Draw.rect(g, x, y + h - i - Math.min(seg, h - i), thick, Math.min(seg, h - i), rgb(phase + 0.6f + i / (float) (w + h) * 0.8f));
		}
	}

	public static void sound(SoundEvent s, float pitch, float volume) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
	}

	/** Big numbers made short: 1,234 / 12.3K / 4.56M / 7.89B ... */
	public static String num(double v) {
		if (v < 1000) return v == Math.floor(v) ? String.valueOf((long) v) : String.format("%.1f", v);
		String[] u = {"K", "M", "B", "T", "Qa", "Qi", "Sx", "Sp", "Oc", "No", "Dc"};
		int k = -1;
		while (v >= 1000 && k < u.length - 1) {
			v /= 1000;
			k++;
		}
		return (v >= 100 ? String.format("%.0f", v) : v >= 10 ? String.format("%.1f", v) : String.format("%.2f", v)) + u[k];
	}

	// ------------------------------------------------------------------ particles

	public static final class Particle {
		float x, y, vx, vy, life, max, size, gravity;
		int color;
		String text;
		boolean rainbow;
	}

	public static final class Particles {
		private final List<Particle> list = new ArrayList<>();

		public void burst(float x, float y, int n, int color, float speed, float size) {
			for (int i = 0; i < n; i++) {
				Particle p = new Particle();
				double a = RANDOM.nextDouble() * Math.PI * 2;
				float s = speed * (0.3f + RANDOM.nextFloat());
				p.x = x;
				p.y = y;
				p.vx = (float) Math.cos(a) * s;
				p.vy = (float) Math.sin(a) * s - speed * 0.3f;
				p.max = p.life = 0.5f + RANDOM.nextFloat() * 0.6f;
				p.size = size * (0.6f + RANDOM.nextFloat() * 0.8f);
				p.gravity = speed * 1.6f;
				p.color = color;
				p.rainbow = color == 0;
				list.add(p);
			}
		}

		public void text(float x, float y, String text, int color) {
			Particle p = new Particle();
			p.x = x + RANDOM.nextFloat() * 10 - 5;
			p.y = y;
			p.vy = -38;
			p.max = p.life = 1.0f;
			p.text = text;
			p.color = color;
			p.rainbow = color == 0;
			list.add(p);
		}

		public void draw(GuiGraphicsExtractor g, float dt) {
			for (Iterator<Particle> it = list.iterator(); it.hasNext(); ) {
				Particle p = it.next();
				p.life -= dt;
				if (p.life <= 0) {
					it.remove();
					continue;
				}
				p.x += p.vx * dt;
				p.y += p.vy * dt;
				p.vy += p.gravity * dt;
				float a = Math.min(1f, p.life / p.max * 1.5f);
				int c = p.rainbow ? rgb(p.x / 300f + p.y / 400f) : p.color;
				if (p.text != null) Fx.text(g, p.text, p.x, p.y, 1f, Anim.withAlpha(c, a), 0, true);
				else {
					int s = Math.max(1, Math.round(p.size));
					Draw.rect(g, Math.round(p.x - s / 2f), Math.round(p.y - s / 2f), s, s, Anim.withAlpha(c, a));
				}
			}
		}

		public void clear() {
			list.clear();
		}
	}

	/** Screen shake: call kick() for a jolt, offset() each frame. */
	public static final class Shake {
		private float amount;

		public void kick(float a) {
			amount = Math.max(amount, a);
		}

		public float[] offset(float dt) {
			amount = Math.max(0, amount - dt * 30);
			return new float[]{(RANDOM.nextFloat() - 0.5f) * amount, (RANDOM.nextFloat() - 0.5f) * amount};
		}
	}
}
