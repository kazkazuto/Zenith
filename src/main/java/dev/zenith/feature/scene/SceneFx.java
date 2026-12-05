package dev.zenith.feature.scene;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Easing and color helpers the drop scenes use (ported from Endsight's Anim and Draw). */
final class SceneFx {
	private SceneFx() {
	}

	static float outQuint(float t) {
		t = Math.max(0f, Math.min(1f, t));
		float u = 1f - t;
		return 1f - u * u * u * u * u;
	}

	static float outCubic(float t) {
		t = Math.max(0f, Math.min(1f, t));
		float u = 1f - t;
		return 1f - u * u * u;
	}

	static float outBack(float t) {
		t = Math.max(0f, Math.min(1f, t));
		float c = 1.2f, u = t - 1f;
		return 1f + (c + 1f) * u * u * u + c * u * u;
	}

	static int lerp(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
		int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
		return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
	}

	static int alpha(int color, float a) {
		return ((int) (Math.max(0f, Math.min(1f, a)) * 255) << 24) | (color & 0x00FFFFFF);
	}

	static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
		g.text(font, s, x, y, color);
	}
}
