package dev.zenith.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Rounded shapes and text on top of the vanilla GUI. Every colour is multiplied by {@link #alpha}, which fades whole screens. */
public final class Draw {
	public static float alpha = 1f;

	private Draw() {
	}

	private static int fade(int color) {
		return alpha >= 1f ? color : Anim.withAlpha(color, (color >>> 24) / 255f * alpha);
	}

	public static void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		if (w > 0 && h > 0) g.fill(x, y, x + w, y + h, fade(color));
	}

	/** Same coordinates and opacity as rect, for a group of shapes on the same layer. */
	public static void rect(Quads batch, int x, int y, int w, int h, int color) {
		if (w > 0 && h > 0) batch.add(x, y, x + w, y + h, fade(color));
	}

	/** A rectangle with corners rounded to {@code r} pixels, drawn as rows inset along a circle. */
	public static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
		if (w <= 0 || h <= 0) return;
		r = Math.min(r, Math.min(w, h) / 2);
		int c = fade(color);
		if (r <= 0) {
			g.fill(x, y, x + w, y + h, c);
			return;
		}
		Quads q = new Quads(1 + 2 * r).add(x, y + r, x + w, y + h - r, c);
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5;
			int inset = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
			q.add(x + inset, y + i, x + w - inset, y + i + 1, c);
			q.add(x + inset, y + h - i - 1, x + w - inset, y + h - i, c);
		}
		q.draw(g);
	}

	/** A one-pixel rounded border. */
	public static void roundOutline(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
		outline(g, x, y, w, h, r, (px, py) -> color);
	}

	/** A one-pixel rounded border whose color is asked for along the way, so it can flow. It follows {@link #round}'s edge exactly. */
	public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, java.util.function.IntBinaryOperator color) {
		if (w <= 0 || h <= 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		Quads q = new Quads(2 * ((w - 2 * r + 2) / 3 + (h - 2 * r + 2) / 3) + 4 * r);
		for (int i = r; i < w - r; i += 3) {
			int end = Math.min(w - r, i + 3);
			q.add(x + i, y, x + end, y + 1, fade(color.applyAsInt(x + i, y)));
			q.add(x + i, y + h - 1, x + end, y + h, fade(color.applyAsInt(x + i, y + h)));
		}
		for (int j = r; j < h - r; j += 3) {
			int end = Math.min(h - r, j + 3);
			q.add(x, y + j, x + 1, y + end, fade(color.applyAsInt(x, y + j)));
			q.add(x + w - 1, y + j, x + w, y + end, fade(color.applyAsInt(x + w, y + j)));
		}
		for (int i = 0; i < r; i++) {
			// Each row of a corner reaches back to where the row outside it began, so no pixel is left out.
			int from = corner(r, i), to = i == 0 ? r : Math.max(from + 1, corner(r, i - 1));
			for (int k = from; k < to; k++) {
				q.add(x + k, y + i, x + k + 1, y + i + 1, fade(color.applyAsInt(x + k, y + i)));
				q.add(x + w - k - 1, y + i, x + w - k, y + i + 1, fade(color.applyAsInt(x + w - k, y + i)));
				q.add(x + k, y + h - i - 1, x + k + 1, y + h - i, fade(color.applyAsInt(x + k, y + h - i)));
				q.add(x + w - k - 1, y + h - i - 1, x + w - k, y + h - i, fade(color.applyAsInt(x + w - k, y + h - i)));
			}
		}
		q.draw(g);
	}

	/** How far in a corner of radius {@code r} starts on its {@code row}th row. */
	public static int corner(int r, int row) {
		double dy = r - row - 0.5;
		return (int) Math.round(r - Math.sqrt(Math.max(0, r * r - dy * dy)));
	}

	public static void circle(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
		// Small circles as rows; big ones (theme glows, planets) as one tinted picture of a disc. Drawn as rows, a big
		// see-through circle is hundreds of overlapping strips, which the game has to sort into layers every frame.
		if (r <= 8) {
			round(g, cx - r, cy - r, r * 2, r * 2, r, color);
			return;
		}
		int c = fade(color);
		if ((c >>> 24) == 0) return;
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, disc(), cx - r, cy - r, 0f, 0f, r * 2, r * 2, DISC, DISC, DISC, DISC, c);
	}

	private static final int DISC = 512;
	private static net.minecraft.resources.Identifier discId;

	/** A white disc filling a 512 square, made once. */
	private static net.minecraft.resources.Identifier disc() {
		if (discId == null) {
			var tex = new net.minecraft.client.renderer.texture.DynamicTexture(() -> "Zenith disc", DISC, DISC, false);
			var img = tex.getPixels();
			if (img != null) {
				int[] px = new int[DISC * DISC];
				double r = DISC / 2.0;
				for (int y = 0; y < DISC; y++)
					for (int x = 0; x < DISC; x++) {
						double dx = x + 0.5 - r, dy = y + 0.5 - r;
						px[y * DISC + x] = dx * dx + dy * dy <= r * r ? 0xFFFFFFFF : 0x00FFFFFF;
					}
				org.lwjgl.system.MemoryUtil.memIntBuffer(img.getPointer(), DISC * DISC).put(px);
				tex.upload();
			}
			discId = net.minecraft.resources.Identifier.fromNamespaceAndPath("zenith", "disc");
			net.minecraft.client.Minecraft.getInstance().getTextureManager().register(discId, tex);
		}
		return discId;
	}

	/** Set while a HUD element with a text shadow is drawn. */
	static boolean shadow;

	public static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
		int c = fade(color);
		if ((c >>> 24) > 6) g.text(font, s, x, y, c, shadow);
	}

	public static void text(GuiGraphicsExtractor g, Font font, net.minecraft.util.FormattedCharSequence s, int x, int y, int color) {
		int c = fade(color);
		if ((c >>> 24) > 6) g.text(font, s, x, y, c, shadow);
	}

	public static void textCentered(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int color) {
		text(g, font, s, cx - font.width(s) / 2, y, color);
	}

	public static void textRight(GuiGraphicsExtractor g, Font font, String s, int right, int y, int color) {
		text(g, font, s, right - font.width(s), y, color);
	}

	/**
	 * Title text with a one-pixel outline and a drop shadow {@code shadow} pixels down and right, both in
	 * {@code outline}; colour codes are kept for the text and dropped underneath.
	 */
	public static void outlined(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color, int outline, int shadow) {
		int o = fade(outline), c = fade(color);
		if ((c >>> 24) <= 6) return;
		String flat = s.replaceAll("§[0-9a-fr]", "");
		for (int d = shadow; d > 0; d--) g.text(font, flat, x + d, y + d, o, false);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dy = -1; dy <= 1; dy++) {
				if (dx != 0 || dy != 0) g.text(font, flat, x + dx, y + dy, o, false);
			}
		}
		g.text(font, s, x, y, c, false);
	}

	public static void outlinedCentered(GuiGraphicsExtractor g, Font font, String s, int cx, int y, int color, int outline, int shadow) {
		outlined(g, font, s, cx - font.width(s) / 2, y, color, outline, shadow);
	}

	/** Text drawn {@code scale} times bigger, its top-left at (x, y). */
	public static void textScaled(GuiGraphicsExtractor g, Font font, String s, float x, float y, float scale, int color) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		text(g, font, s, 0, 0, color);
		pose.popMatrix();
	}

	/** {@code s} cut to fit {@code width}, with an ellipsis. */
	public static String fit(Font font, String s, int width) {
		if (s == null) return "";
		if (font.width(s) <= width) return s;
		while (!s.isEmpty() && font.width(s + "…") > width) s = s.substring(0, s.length() - 1);
		return s + "…";
	}

	/** A pill switch 20 x 10; {@code t} runs from 0 (off) to 1 (on) so the knob slides. */
	public static void toggle(GuiGraphicsExtractor g, int x, int y, float t, float hover) {
		int track = Anim.lerpColor(Anim.lerpColor(Theme.OFF, 0xFF41485A, hover), Theme.accent(x, y), t);
		round(g, x, y, 20, 10, 5, track);
		circle(g, x + 5 + Math.round(10 * t), y + 5, 4, Anim.lerpColor(Theme.KNOB_OFF, 0xFFFFFFFF, t));
	}

	/** {@code s} broken into lines no wider than {@code width}, at spaces where it can. */
	public static java.util.List<String> wrap(Font font, String s, int width) {
		java.util.List<String> lines = new java.util.ArrayList<>();
		if (s == null || s.isEmpty()) return lines;
		StringBuilder line = new StringBuilder();
		for (String word : s.split(" ")) {
			String tryLine = line.isEmpty() ? word : line + " " + word;
			if (font.width(tryLine) <= width) {
				line.setLength(0);
				line.append(tryLine);
				continue;
			}
			if (!line.isEmpty()) lines.add(line.toString());
			// A single word wider than the line is cut to fit.
			line.setLength(0);
			line.append(font.width(word) <= width ? word : fit(font, word, width));
		}
		if (!line.isEmpty()) lines.add(line.toString());
		return lines;
	}

	/** A tooltip box of wrapped text by the mouse, kept on screen. */
	public static void tooltip(GuiGraphicsExtractor g, Font font, String text, int mx, int my, int screenW, int screenH) {
		MenuTooltip.plain(text).draw(g, font, mx, my, screenW, screenH, Theme.CARD, Theme.PANEL, Theme.accent(mx, my), -1, my, my);
	}

	public static boolean inside(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}
}
