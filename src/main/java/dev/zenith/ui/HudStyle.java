package dev.zenith.ui;

import dev.zenith.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The look of Zenith's HUD panels. */
public final class HudStyle {
	private HudStyle() {
	}

	private static Config.MenuTheme theme() {
		return Config.MenuTheme.DEFAULT;
	}

	/** The theme's highlight at a place. */
	public static int accent(int x, int y) {
		Config.MenuTheme t = theme();
		if (dev.zenith.feature.RgbEverything.accents()) return dev.zenith.feature.RgbEverything.color(x, y);
		return t == Config.MenuTheme.CUSTOM ? Theme.sample(t)[0] : Theme.accentFor(t, x, y);
	}

	public static int text() {
		int own = Hud.look().text;
		return own != 0 ? own | 0xFF000000 : Theme.colorsFor(theme())[8];
	}

	/** A line's text: with your own color picked, without the color codes that would override it. */
	public static String plain(String text) {
		return Hud.look().text == 0 ? text : text.replaceAll("§.", "");
	}

	/** A panel: a plain box in the element's color and opacity (see-through black unless changed), with no border. */
	public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Config.HudLook look = Hud.look();
		// On a bar, the bar is the box.
		if (!Hud.boxed() || look.opacity <= 0) return;
		smooth(g, x, y, w, h, Math.min(Config.get().hudCorner, Math.min(w, h) / 2),
				Math.round(Math.min(100, look.opacity) * Hud.drawingOpacity() * 2.55f) << 24 | look.color & 0xFFFFFF);
	}

	/** A thin ring round a panel, following its corners; the color is asked for each stretch, so it can flow. */
	public static void ring(GuiGraphicsExtractor g, int x, int y, int w, int h, java.util.function.IntBinaryOperator color) {
		int radius = Math.max(0, Math.min(Config.get().hudCorner, Math.min(w, h) / 2));
		int k = Math.max(1, Math.round((float) (net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale() * Hud.drawingScale())));
		int r = radius * k, pw = w * k, ph = h * k, step = 2 * k;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(1f / k, 1f / k);
		Quads border = new Quads(w + h + 4 * r + 4);
		for (int px = r; px < pw - r; px += step) {
			int end = Math.min(pw - r, px + step);
			border.add(px, 0, end, k, color.applyAsInt(x + px / k, y));
			border.add(px, ph - k, end, ph, color.applyAsInt(x + px / k, y + h));
		}
		for (int py = Math.max(r, k); py < ph - Math.max(r, k); py += step) {
			int end = Math.min(ph - Math.max(r, k), py + step);
			border.add(0, py, k, end, color.applyAsInt(x, y + py / k));
			border.add(pw - k, py, pw, end, color.applyAsInt(x + w, y + py / k));
		}
		double inner = Math.max(0, r - k);
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5;
			int from = (int) Math.round(r - Math.sqrt(Math.max(0, (double) r * r - dy * dy)));
			int to = dy >= inner ? r : (int) Math.round(r - Math.sqrt(inner * inner - dy * dy));
			to = Math.max(from + 1, to);
			int top = color.applyAsInt(x, y + i / k), bottom = color.applyAsInt(x, y + h - i / k);
			int topRight = color.applyAsInt(x + w, y + i / k), bottomRight = color.applyAsInt(x + w, y + h - i / k);
			border.add(from, i, to, i + 1, top);
			border.add(pw - to, i, pw - from, i + 1, topRight);
			border.add(from, ph - i - 1, to, ph - i, bottom);
			border.add(pw - to, ph - i - 1, pw - from, ph - i, bottomRight);
		}
		border.draw(g);
		pose.popMatrix();
	}

	/**
	 * A box with rounded corners drawn in screen pixels rather than GUI ones, each edge pixel shaded by how much of it
	 * the curve covers, so the corners stay smooth at any GUI scale.
	 */
	private static void smooth(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int color) {
		if (radius <= 0) {
			g.fill(x, y, x + w, y + h, color);
			return;
		}
		int k = Math.max(1, Math.round((float) (net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale() * Hud.drawingScale())));
		int r = radius * k, pw = w * k, ph = h * k;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(1f / k, 1f / k);
		Quads panel = new Quads(1 + 6 * r);
		panel.add(0, r, pw, ph - r, color);
		for (int i = 0; i < r; i++) {
			double dy = r - i - 0.5, inset = r - Math.sqrt(Math.max(0, (double) r * r - dy * dy));
			int full = (int) Math.ceil(inset);
			int edge = Math.round((color >>> 24) * (float) (full - inset)) << 24 | color & 0xFFFFFF;
			for (int side = 0; side < 2; side++) {
				int top = side == 0 ? i : ph - i - 1;
				panel.add(full, top, pw - full, top + 1, color);
				if (full > 0 && edge >>> 24 > 0) {
					panel.add(full - 1, top, full, top + 1, edge);
					panel.add(pw - full, top, pw - full + 1, top + 1, edge);
				}
			}
		}
		panel.draw(g);
		pose.popMatrix();
	}
}
