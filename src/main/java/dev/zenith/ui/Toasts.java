package dev.zenith.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/** A short pill at the top of the screen when something is switched on or off. */
public final class Toasts {
	private static final long SHOW_MS = 1600, IN_MS = 180, OUT_MS = 260;
	private static String text;
	private static int dot = Theme.GOOD;
	private static long shownAt;

	private Toasts() {
	}

	public static void show(String message, boolean positive) {
		show(message, positive ? Theme.GOOD : Theme.FAINT);
	}

	/** A toast with its dot in {@code color}; the message may hold § colour codes. */
	public static void show(String message, int color) {
		text = message;
		dot = color | 0xFF000000;
		shownAt = Util.getMillis();
	}

	public static void draw(GuiGraphicsExtractor g) {
		if (text == null) return;
		long age = Util.getMillis() - shownAt;
		if (age > SHOW_MS + OUT_MS) {
			text = null;
			return;
		}
		float t = age < IN_MS ? Anim.out(age / (float) IN_MS) : age > SHOW_MS ? 1f - (age - SHOW_MS) / (float) OUT_MS : 1f;
		Font font = Minecraft.getInstance().font;
		int w = font.width(text) + 22, h = 16;
		int x = (g.guiWidth() - w) / 2, y = Math.round(6 - (1f - t) * 10);
		float before = Draw.alpha;
		Draw.alpha = t;
		Draw.round(g, x, y, w, h, 8, 0xE6111319);
		Draw.roundOutline(g, x, y, w, h, 8, 0x40FFFFFF);
		Draw.circle(g, x + 9, y + 8, 3, dot);
		Draw.text(g, font, text, x + 16, y + 4, Theme.TEXT);
		Draw.alpha = before;
	}
}
