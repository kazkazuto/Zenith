package dev.zenith.ui;

import dev.zenith.Config.MenuTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** The little picture beside "Zenith" at the top of the menu: it changes with the theme, and most of them move. 14 by 14 pixels. */
final class MenuLogo {
	static final int SIZE = 14;
	private static final Identifier LOGO = Identifier.fromNamespaceAndPath("zenith", "textures/gui/logo.png");

	private MenuLogo() {
	}

	static void draw(GuiGraphicsExtractor g, MenuTheme theme, int x, int y) {
		float t = (Util.getMillis() % 100000L) / 1000f;
		switch (theme) {
			case CHRISTMAS -> tree(g, x, y, t);
			case HALLOWEEN -> pumpkin(g, x, y, t);
			case VALENTINES -> hearts(g, x, y, t);
			case SUMMER -> sun(g, x, y, t);
			case EASTER -> egg(g, x, y, t);
			case NEW_YEAR -> firework(g, x, y, t);
			case GALAXY -> planet(g, x, y, t);
			case OCEAN -> wave(g, x, y, t);
			case SUNSET -> sunset(g, x, y, t);
			case AURORA -> aurora(g, x, y, t);
			case SAKURA -> blossom(g, x, y, t);
			case EMBER -> flame(g, x, y, t, false);
			case FIRESTARTER -> flame(g, x, y, t, true);
			case ELYSIA -> crystalHeart(g, x, y, t);
			case RAINBOW -> rainbow(g, x, y, t);
			default -> zenith(g, x, y, t);
		}
	}

	private static void px(GuiGraphicsExtractor g, int x, int y, int color) {
		Draw.rect(g, x, y, 1, 1, color);
	}

	private static void bitmap(GuiGraphicsExtractor g, int x, int y, String[] rows, char[] keys, int[] colours) {
		for (int r = 0; r < rows.length; r++) {
			for (int c = 0; c < rows[r].length(); c++) {
				char ch = rows[r].charAt(c);
				for (int k = 0; k < keys.length; k++) if (keys[k] == ch) px(g, x + c, y + r, colours[k]);
			}
		}
	}

	// ------------------------------------------------------------------ the logos

	/** The Zenith star over its night sky, with a slow glint. */
	private static void zenith(GuiGraphicsExtractor g, int x, int y, float t) {
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, x, y, 0f, 0f, SIZE, SIZE, 28, 28, 28, 28);
		float glint = (float) (Math.sin(t * 2.2) * 0.5 + 0.5);
		int a = (int) (60 + 150 * glint);
		int col = a << 24 | 0xFFFFFF;
		px(g, x + 7, y + 4, col);
		px(g, x + 7, y + 10, col);
		px(g, x + 4, y + 7, col);
		px(g, x + 10, y + 7, col);
	}

	private static void heart(GuiGraphicsExtractor g, int x, int y, int main, int light) {
		bitmap(g, x, y, new String[]{".##.##.", "#######", "#######", ".#####.", "..###..", "...#..."}, new char[]{'#'}, new int[]{main});
		px(g, x + 1, y + 1, light);
		px(g, x + 1, y + 2, light);
	}

	/** Elysia: a faceted crystal heart, pink to lavender, with a glint running across it. */
	private static void crystalHeart(GuiGraphicsExtractor g, int x, int y, float t) {
		int bob = Math.round((float) Math.sin(t * 2.4) * 1);
		bitmap(g, x, y + 1 + bob, new String[]{
				"..aab..bba...", ".aAAbb.bBBaa.", "aAAWbbbBBBBBa", "aAWAbbbBBBBba", "aAAAbbbBBBbba", ".aAAAbbBBbba.",
				"..aAAbbBbba..", "...aAbbbba...", "....aAbba....", ".....abb.....", "......b......"},
				new char[]{'a', 'A', 'b', 'B', 'W'}, new int[]{0xFFB0498C, 0xFFFF9ED2, 0xFF8E5CC8, 0xFFE2B4FF, 0xFFFFFFFF});
		int glint = (int) ((t * 6) % 18);
		if (glint < 12) px(g, x + glint, y + 2 + bob + Math.abs(6 - glint) / 3, 0xC0FFFFFF);
		float tw = (float) (Math.sin(t * 3.1) * 0.5 + 0.5);
		px(g, x + 12, y + bob, (int) (80 + 170 * tw) << 24 | 0xFFE6A0);
	}

	private static void hearts(GuiGraphicsExtractor g, int x, int y, float t) {
		int bob = Math.round((float) Math.sin(t * 3.0) * 1);
		heart(g, x + 6, y + 1 - bob, 0xFFFF8FB5, 0xFFFFD0E0);
		heart(g, x, y + 6 + bob, 0xFFE0334C, 0xFFFF9CA8);
	}

	private static void pumpkin(GuiGraphicsExtractor g, int x, int y, float t) {
		bitmap(g, x + 1, y + 1, new String[]{
				".....s......", "....ss......", "..oooooooo..", ".oooooooooo.", "oooooooooooo", "oo##oooo##oo",
				"oo###oo###oo", "oooooooooooo", "oo#o####o#oo", ".o#o####o#o.", "..oooooooo.."},
				new char[]{'o', '#', 's'}, new int[]{0xFFFF8A1F, 0xFF2A1208, 0xFF4E9A3A});
		float glow = (float) (Math.sin(t * 5.0) * 0.5 + 0.5);
		int eye = (int) (120 + 135 * glow) << 24 | 0xFFD24A;
		px(g, x + 4, y + 6, eye);
		px(g, x + 9, y + 6, eye);
		px(g, x + 5, y + 7, eye);
		px(g, x + 8, y + 7, eye);
	}

	private static void tree(GuiGraphicsExtractor g, int x, int y, float t) {
		bitmap(g, x + 1, y, new String[]{
				"......y.....", ".....ggg....", "....ggggg...", ".....ggg....", "....ggggg...", "...ggggggg..",
				"....ggggg...", "...ggggggg..", "..ggggggggg.", ".ggggggggggg", "......bb....", "......bb...."},
				new char[]{'g', 'b', 'y'}, new int[]{0xFF2F9E4F, 0xFF7A4A2A, 0xFFFFD24A});
		int[] cols = {0xFFFF4A4A, 0xFFFFD24A, 0xFF5BB8FF};
		int[][] spots = {{5, 4}, {8, 8}, {4, 9}, {10, 10}, {7, 6}};
		for (int i = 0; i < spots.length; i++) {
			boolean on = ((int) (t * 2.5) + i) % 3 != 0;
			px(g, x + 1 + spots[i][0], y + spots[i][1], on ? cols[i % 3] : 0xFF1B5A30);
		}
		if (((int) (t * 4)) % 2 == 0) {
			px(g, x + 6, y, 0xFFFFFFFF);
		}
	}

	private static void sun(GuiGraphicsExtractor g, int x, int y, float t) {
		boolean diag = ((int) (t * 2.5)) % 2 == 0;
		int ray = 0xFFFFC53D;
		int[][] cardinal = {{6, 0}, {7, 0}, {6, 13}, {7, 13}, {0, 6}, {0, 7}, {13, 6}, {13, 7}};
		int[][] diagonal = {{2, 2}, {11, 2}, {2, 11}, {11, 11}, {1, 1}, {12, 1}, {1, 12}, {12, 12}};
		for (int[] p : diag ? diagonal : cardinal) px(g, x + p[0], y + p[1], ray);
		for (int[] p : diag ? cardinal : diagonal) px(g, x + p[0], y + p[1], 0x66FFC53D);
		Draw.circle(g, x + 7, y + 7, 5, 0xFFFFD84A);
		// Sunglasses: two dark lenses and a bridge, with a glint.
		Draw.rect(g, x + 3, y + 6, 4, 3, 0xFF14151C);
		Draw.rect(g, x + 8, y + 6, 4, 3, 0xFF14151C);
		Draw.rect(g, x + 7, y + 6, 1, 1, 0xFF14151C);
		Draw.rect(g, x + 3, y + 5, 9, 1, 0xFF14151C);
		if (((int) (t * 1.5)) % 3 == 0) {
			px(g, x + 4, y + 6, 0xFFFFFFFF);
			px(g, x + 9, y + 6, 0xFFFFFFFF);
		}
		Draw.rect(g, x + 6, y + 10, 3, 1, 0xFFB5651D);
	}

	private static void egg(GuiGraphicsExtractor g, int x, int y, float t) {
		int[] bands = {0xFFFFB7D0, 0xFFFFE08A, 0xFF9AD8FF, 0xFFC7A6F0, 0xFFFFB7D0, 0xFF9BE3A1};
		int wob = Math.round((float) Math.sin(t * 2.5) * 1);
		for (int r = 0; r < 13; r++) {
			double v = (r - 6.5) / 6.5;
			double half = 5.2 * Math.sqrt(Math.max(0, 1 - v * v)) * (r < 6 ? 0.86 + 0.14 * (r / 6.0) : 1.0);
			int w = (int) Math.round(half * 2);
			int col = bands[(r / 2) % bands.length];
			Draw.rect(g, x + 7 - w / 2 + wob / 2, y + 1 + r, Math.max(1, w), 1, r % 4 == 1 ? 0xFFFFFFFF : col);
		}
		px(g, x + 4 + wob / 2, y + 4, 0xAAFFFFFF);
	}

	private static void firework(GuiGraphicsExtractor g, int x, int y, float t) {
		float k = (t * 0.9f) % 1f;
		float r = 1.5f + k * 5.5f;
		int[] cols = {0xFFFF5A5A, 0xFFFFD24A, 0xFF5BB8FF, 0xFFB57BFF};
		int col = cols[((int) (t * 0.9f)) % cols.length];
		int a = (int) (255 * (1 - k * k));
		for (int i = 0; i < 10; i++) {
			double ang = i * Math.PI / 5;
			px(g, x + 7 + (int) Math.round(Math.cos(ang) * r), y + 7 + (int) Math.round(Math.sin(ang) * r), a << 24 | (col & 0xFFFFFF));
			if (k > 0.3f) px(g, x + 7 + (int) Math.round(Math.cos(ang) * r * 0.55), y + 7 + (int) Math.round(Math.sin(ang) * r * 0.55), (a / 2) << 24 | 0xFFFFFF);
		}
		if (k < 0.25f) Draw.circle(g, x + 7, y + 7, 2, 0xFFFFFFFF);
		Draw.rect(g, x + 6, y + 11, 2, 3, 0x55FFFFFF);
	}

	private static void planet(GuiGraphicsExtractor g, int x, int y, float t) {
		for (int i = 0; i < 5; i++) {
			int sx = (i * 5 + 1) % 14, sy = (i * 3 + 2) % 14;
			float tw = (float) (Math.sin(t * 2 + i * 1.9) * 0.5 + 0.5);
			px(g, x + sx, y + sy, (int) (70 + 160 * tw) << 24 | 0xFFFFFF);
		}
		for (int i = 0; i < 40; i++) {
			double a = Math.PI + i * Math.PI / 39;
			px(g, x + 7 + (int) Math.round(Math.cos(a) * 7), y + 7 + (int) Math.round(Math.sin(a) * 2.2 * 0.6 - 0.5), 0xFFB99CF5);
		}
		Draw.circle(g, x + 7, y + 7, 4, 0xFF6F4FD8);
		Draw.circle(g, x + 6, y + 6, 2, 0xFF8F70F0);
		for (int i = 0; i < 40; i++) {
			double a = i * Math.PI / 39;
			px(g, x + 7 + (int) Math.round(Math.cos(a) * 7), y + 7 + (int) Math.round(Math.sin(a) * 2.2 * 0.6 + 1), 0xFFE0D2FF);
		}
	}

	private static void wave(GuiGraphicsExtractor g, int x, int y, float t) {
		for (int c = 0; c < SIZE; c++) {
			double top = 6 + 2.4 * Math.sin(c * 0.65 + t * 3.0) + 0.8 * Math.sin(c * 1.4 - t * 2.0);
			int ty = (int) Math.round(top);
			for (int r = Math.max(0, ty); r < SIZE; r++) px(g, x + c, y + r, r - ty < 1 ? 0xFFE8FBFF : r - ty < 3 ? 0xFF4FB8E8 : 0xFF2A6FC9);
		}
	}

	private static void sunset(GuiGraphicsExtractor g, int x, int y, float t) {
		int bob = Math.round((float) Math.sin(t * 1.5) * 0.9f);
		for (int r = 0; r < 9; r++) {
			double v = (8 - r) / 6.0;
			int half = (int) Math.round(6 * Math.sqrt(Math.max(0, 1 - v * v)));
			Draw.rect(g, x + 7 - half, y + 3 + r + bob, half * 2, 1, r < 4 ? 0xFFFFD45E : r < 7 ? 0xFFFF9A3D : 0xFFFF5A5A);
		}
		Draw.rect(g, x, y + 10, SIZE, 1, 0xFF3A1B4F);
		Draw.rect(g, x + 2, y + 11, SIZE - 4, 1, 0xFFFF7A5A);
		Draw.rect(g, x + 4, y + 12, SIZE - 8, 1, 0xFF3A1B4F);
		Draw.rect(g, x + 1, y + 13, SIZE - 2, 1, 0xFF8A3A6A);
	}

	private static void aurora(GuiGraphicsExtractor g, int x, int y, float t) {
		for (int c = 0; c < SIZE; c++) {
			double h = 6 + 3 * Math.sin(c * 0.5 + t * 1.6) + 1.5 * Math.sin(c * 1.1 - t * 2.2);
			int hi = (int) Math.round(h);
			for (int r = 0; r < hi; r++) {
				float f = r / (float) Math.max(1, hi);
				int col = c < 5 ? 0xFF3DDC97 : c < 10 ? 0xFF36C9E0 : 0xFFA070F0;
				int a = (int) (60 + 195 * f);
				px(g, x + c, y + 12 - r, a << 24 | (col & 0xFFFFFF));
			}
			px(g, x + c, y + 13, 0xFF10141C);
		}
		px(g, x + 2, y + 2, 0xCCFFFFFF);
		px(g, x + 11, y + 4, 0x99FFFFFF);
	}

	private static void blossom(GuiGraphicsExtractor g, int x, int y, float t) {
		double spin = t * 0.7;
		for (int i = 0; i < 5; i++) {
			double a = spin + i * Math.PI * 2 / 5;
			int cx = x + 7 + (int) Math.round(Math.cos(a) * 3.3), cy = y + 7 + (int) Math.round(Math.sin(a) * 3.3);
			Draw.circle(g, cx, cy, 3, i % 2 == 0 ? 0xFFFF9FC0 : 0xFFFFB7D0);
		}
		Draw.circle(g, x + 7, y + 7, 2, 0xFFFFE08A);
		px(g, x + 7, y + 7, 0xFFFFFFFF);
	}

	private static void rainbow(GuiGraphicsExtractor g, int x, int y, float t) {
		int[] bands = {0xFFFF4A4A, 0xFFFFA23D, 0xFFFFE04A, 0xFF4ADE80, 0xFF4AA8FF, 0xFF9B6BFF};
		int shift = (int) (t * 4) % bands.length;
		for (int b = 0; b < bands.length; b++) {
			int rad = 7 - b;
			for (int c = -rad; c <= rad; c++) {
				int dy = (int) Math.round(Math.sqrt(Math.max(0, rad * rad - c * c)));
				px(g, x + 7 + c, y + 12 - dy, bands[(b + shift) % bands.length]);
				if (Math.abs(c) == rad) Draw.rect(g, x + 7 + c, y + 12 - dy, 1, dy + 1, bands[(b + shift) % bands.length]);
			}
		}
		Draw.rect(g, x, y + 12, 3, 2, 0xFFFFFFFF);
		Draw.rect(g, x + 11, y + 12, 3, 2, 0xFFFFFFFF);
	}

	/** A flame that flickers and leans, with sparks rising; the Firestarter one is bigger and brighter. */
	private static void flame(GuiGraphicsExtractor g, int x, int y, float t, boolean fierce) {
		int[] outer = fierce ? new int[]{0xFFE0261D, 0xFFFF5A1A} : new int[]{0xFFE8561D, 0xFFFF7A1A};
		for (int r = 0; r < 14; r++) {
			float v = r / 13f;
			double body = Math.sin(Math.min(1.0, v * 1.15) * Math.PI * 0.62) * (fierce ? 6.2 : 5.4);
			double flick = 1 + 0.16 * Math.sin(t * 11 + r * 0.8);
			double sway = Math.sin(t * 7 + r * 0.45) * (1 - v) * 1.7;
			int half = (int) Math.round(body * flick);
			int c = x + 7 + (int) Math.round(sway);
			if (half <= 0) continue;
			Draw.rect(g, c - half, y + r, half * 2, 1, v < 0.45 ? outer[1] : outer[0]);
			int mid = (int) Math.round(half * 0.62);
			if (mid > 0 && r > 3) Draw.rect(g, c - mid, y + r, mid * 2, 1, 0xFFFFA928);
			int inner = (int) Math.round(half * 0.3);
			if (inner > 0 && r > 6) Draw.rect(g, c - inner, y + r, inner * 2, 1, 0xFFFFE27A);
		}
		for (int i = 0; i < (fierce ? 3 : 2); i++) {
			float k = (t * 0.9f + i * 0.37f) % 1f;
			int sx = x + 3 + (i * 5 + (int) (t * 3)) % 9;
			int sy = y + 8 - Math.round(k * 9);
			if (sy >= y - 1) px(g, sx, sy, (int) (230 * (1 - k)) << 24 | 0xFFC95A);
		}
	}
}
