package dev.zenith.ui;

import dev.zenith.feature.Social;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A drop celebration on your own screen: fireworks bursting across the top, then confetti falling. */
public final class Celebration {
	private record Burst(float x, float y, long at, int color, int sparks, float size) {
	}

	private static final List<Burst> BURSTS = new ArrayList<>();
	private static final Random RANDOM = new Random();
	private static final long BURST_MS = 1400;
	/** Sounds still to play: {when, which (0 launch, 1 blast, 2 twinkle)}. */
	private static final List<long[]> SOUNDS = new ArrayList<>();

	private Celebration() {
	}

	public static void start() {
		long now = Util.getMillis();
		int[] colours = {0xFFFF5C8A, 0xFFFFC53D, 0xFF4ADE80, 0xFF5BD3FF, 0xFFB15CFF, 0xFFFF7A3D};
		BURSTS.clear();
		for (int i = 0; i < 7; i++) {
			long at = now + 250L + i * 260L + RANDOM.nextInt(120);
			BURSTS.add(new Burst(0.12f + RANDOM.nextFloat() * 0.76f, 0.12f + RANDOM.nextFloat() * 0.3f, at, colours[RANDOM.nextInt(colours.length)],
					22 + RANDOM.nextInt(12), 0.8f + RANDOM.nextFloat() * 0.6f));
			SOUNDS.add(new long[]{at - 250, 0});
			SOUNDS.add(new long[]{at, 1});
			if (i % 2 == 0) SOUNDS.add(new long[]{at + 500, 2});
		}
		Social.confetti();
	}

	public static void draw(GuiGraphicsExtractor g) {
		long now = Util.getMillis();
		Minecraft mc = Minecraft.getInstance();
		SOUNDS.removeIf(s -> {
			if (now < s[0]) return false;
			if (mc.player != null) {
				switch ((int) s[1]) {
					case 0 -> mc.player.playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH, 0.6f, 1f);
					case 1 -> mc.player.playSound(RANDOM.nextBoolean() ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 0.8f, 1f);
					default -> mc.player.playSound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 0.6f, 1f);
				}
			}
			return true;
		});
		if (BURSTS.isEmpty()) return;
		int w = g.guiWidth(), h = g.guiHeight();
		BURSTS.removeIf(b -> now - b.at > BURST_MS);
		for (Burst b : BURSTS) {
			float t = (now - b.at) / (float) BURST_MS;
			int bx = Math.round(b.x * w), by = Math.round(b.y * h);
			if (t < 0) {
				// The rocket on its way up.
				float up = Math.max(0f, 1f + t * 4f);
				int ry = Math.round(by + (h - by) * (1 - up));
				Draw.rect(g, bx, ry, 1, 4, Anim.withAlpha(0xFFFFF4D6, 0.9f));
				continue;
			}
			float fade = t < 0.6f ? 1f : (1f - t) / 0.4f;
			float reach = (float) (1 - Math.pow(1 - Math.min(1f, t * 1.6f), 3)) * 48 * b.size;
			for (int i = 0; i < b.sparks; i++) {
				double a = i * Math.PI * 2 / b.sparks;
				float sx = bx + (float) Math.cos(a) * reach, sy = by + (float) Math.sin(a) * reach + t * t * 30;
				int c = i % 3 == 0 ? 0xFFFFFFFF : b.color;
				Draw.rect(g, Math.round(sx), Math.round(sy), 2, 2, Anim.withAlpha(c, fade));
			}
		}
	}
}
