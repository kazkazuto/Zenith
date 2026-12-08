package dev.zenith.staff;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

/**
 * The staff tools' look: dark cards with a hairline border, red for punishments, Zenith's purple for the rest.
 * Colours and sizes live here so the punish menu, its card, the alt check and the inbox look like one thing.
 */
public final class StaffUi {
	public static final int BG = 0xF4070709, CARD = 0xFF111114, BORDER = 0xFF27272A, BORDER_SOFT = 0xFF1F1F23, FIELD = 0xFF18181B, INSET = 0xFF0B0B0E;
	public static final int TEXT = 0xFFFAFAFA, SUB = 0xFFD4D4D8, MUTED = 0xFFA1A1AA, FAINT = 0xFF71717A;
	public static final int RED = 0xFFB91C1C, RED_HOT = 0xFFDC2626, RED_EDGE = 0xFF7F1D1D, RED_BG = 0xFF1F0F10, RED_TEXT = 0xFFFCA5A5, RED_SOFT = 0xFFFECACA;
	public static final int GREEN = 0xFF4ADE80, GREY = 0xFFA1A1AA, BANNED = 0xFFF87171, GOLD = 0xFFFBBF24;
	public static final int VIOLET_BG = 0xFF2A1D42, VIOLET_EDGE = 0xFF5B45A0, VIOLET_TEXT = 0xFFE9D5FF;
	/** A button's and a field's height. */
	public static final int BTN_H = 14;
	public static final int R = 3;

	/** How a button looks. */
	public enum Kind {
		/** The one destructive action: solid red. */
		DANGER,
		/** A lesser punishment: red outline. */
		DANGER_OUTLINE,
		/** Most things. */
		PLAIN,
		/** Rarely used: a dashed outline, quiet text. */
		DASHED,
		/** Going somewhere, or confirming: Zenith's purple. */
		ACCENT,
		/** A second way of going somewhere: purple outline. */
		ACCENT_OUTLINE
	}

	private StaffUi() {
	}

	public static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		Draw.round(g, x, y, w, h, R, color);
	}

	public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		Draw.roundOutline(g, x, y, w, h, R, color);
	}

	public static int tint(int color, float a) {
		return Anim.withAlpha(color, (color >>> 24) / 255f * Math.max(0f, Math.min(1f, a)));
	}

	/** How far an animation started at {@code at} has come over {@code ms}, eased, 0 to 1. */
	public static float since(long at, long ms) {
		return Anim.out(Anim.clamp01((Util.getMillis() - at) / (float) ms));
	}

	public static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int edge) {
		round(g, x, y, w, h, fill);
		outline(g, x, y, w, h, edge);
	}

	public static void button(GuiGraphicsExtractor g, Font font, int x, int y, int w, String label, String hint, Kind kind, float h, boolean enabled) {
		float before = Draw.alpha;
		if (!enabled) Draw.alpha *= 0.4f;
		int text;
		switch (kind) {
			case DANGER -> {
				round(g, x, y, w, BTN_H, Anim.lerpColor(RED, RED_HOT, h));
				text = 0xFFFFFFFF;
			}
			case DANGER_OUTLINE -> {
				round(g, x, y, w, BTN_H, Anim.lerpColor(RED_BG, 0xFF2A1214, h));
				outline(g, x, y, w, BTN_H, RED_EDGE);
				text = RED_SOFT;
			}
			case ACCENT -> {
				round(g, x, y, w, BTN_H, Anim.lerpColor(Anim.lerpColor(VIOLET_BG, Theme.ACCENT, 0.35f), Theme.ACCENT, h * 0.6f));
				text = 0xFFFFFFFF;
			}
			case ACCENT_OUTLINE -> {
				round(g, x, y, w, BTN_H, tint(VIOLET_BG, 0.5f * h));
				outline(g, x, y, w, BTN_H, VIOLET_EDGE);
				text = VIOLET_TEXT;
			}
			case DASHED -> {
				if (h > 0) round(g, x, y, w, BTN_H, tint(0xFFFFFFFF, 0.04f * h));
				dashed(g, x, y, w, BTN_H, 0xFF3F3F46);
				text = Anim.lerpColor(MUTED, TEXT, h);
			}
			default -> {
				round(g, x, y, w, BTN_H, Anim.lerpColor(FIELD, 0xFF232328, h));
				outline(g, x, y, w, BTN_H, BORDER);
				text = TEXT;
			}
		}
		if (hint.isEmpty()) textCentered(g, font, label, x + w / 2, y + 3, text);
		else {
			text(g, font, label, x + 6, y + 3, text);
			text(g, font, hint, x + w - 6 - width(font, hint), y + 3, FAINT);
		}
		Draw.alpha = before;
	}

	public static void dashed(GuiGraphicsExtractor g, int x, int y, int w, int h, int colour) {
		for (int i = 1; i < w - 1; i += 4) {
			Draw.rect(g, x + i, y, Math.min(2, w - 1 - i), 1, colour);
			Draw.rect(g, x + i, y + h - 1, Math.min(2, w - 1 - i), 1, colour);
		}
		for (int i = 1; i < h - 1; i += 4) {
			Draw.rect(g, x, y + i, 1, Math.min(2, h - 1 - i), colour);
			Draw.rect(g, x + w - 1, y + i, 1, Math.min(2, h - 1 - i), colour);
		}
	}

	public static String fit(Font font, String text, int w) {
		if (width(font, text) <= w) return text;
		String t = text;
		while (t.length() > 1 && width(font, t + "…") > w) t = t.substring(0, t.length() - 1);
		return t + "…";
	}

	public static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int colour) {
		Draw.text(g, font, s, x, y, colour);
	}

	public static void textCentered(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int colour) {
		text(g, font, s, cx - width(font, s) / 2, y, colour);
	}

	public static int width(Font font, String s) {
		return font.width(s);
	}
}
