package dev.zenith.storage;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Drawing helpers for the storage views, on top of Zenith's own (this stands in for Endsight's Draw). */
final class Draw {
	private Draw() {
	}

	static void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w <= 0 || h <= 0) return;
		g.fill(x, y, x + w, y + h, color);
	}

	static void roundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
		if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
		dev.zenith.ui.Draw.round(g, x, y, w, h, Math.min(radius, Math.min(w, h) / 2), color);
	}

	static void roundedRing(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
		if (w <= 1 || h <= 1 || (color >>> 24) == 0) return;
		dev.zenith.ui.Draw.roundOutline(g, x, y, w, h, Math.min(radius, Math.min(w, h) / 2), color);
	}

	static void roundedOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int border, int fill) {
		if ((fill >>> 24) != 0) roundedRect(g, x + 1, y + 1, w - 2, h - 2, Math.max(0, radius - 1), fill);
		roundedRing(g, x, y, w, h, radius, border);
	}

	static int lerp(int a, int b, float t) {
		return dev.zenith.ui.Anim.lerpColor(a, b, Math.max(0f, Math.min(1f, t)));
	}

	static int alpha(int color, float a) {
		return ((int) (Math.max(0f, Math.min(1f, a)) * 255) << 24) | (color & 0x00FFFFFF);
	}

	static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
		g.text(font, s, x, y, color);
	}

	static void textRight(GuiGraphicsExtractor g, Font font, String s, int right, int y, int color) {
		g.text(font, s, right - font.width(s), y, color);
	}

	static void textCentered(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int color) {
		g.text(font, s, cx - font.width(s) / 2, y, color);
	}
}
