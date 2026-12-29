package dev.zenith.feature.clip;

import com.mojang.blaze3d.platform.NativeImage;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;

/** The pictures drawn onto clips, and the small note on screen that never ends up in one. Not for the game thread. */
final class ClipArt {
	private ClipArt() {
	}

	private static Graphics2D pen(BufferedImage on) {
		Graphics2D g = on.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
		return g;
	}

	private static BufferedImage icon() {
		try (var in = ClipArt.class.getResourceAsStream("/assets/zenith/icon.png")) {
			return in == null ? null : javax.imageio.ImageIO.read(in);
		} catch (IOException e) {
			return null;
		}
	}

	/** Lines in the bottom left corner and the Zenith mark in the bottom right, on a clear picture the size of the video. */
	static BufferedImage caption(List<String> lines, boolean mark, int width, int height) {
		BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = pen(out);
		int unit = Math.max(8, height / 36), pad = unit;
		if (!lines.isEmpty()) {
			Font big = new Font(Font.SANS_SERIF, Font.BOLD, unit), small = new Font(Font.SANS_SERIF, Font.PLAIN, unit * 3 / 4);
			int w = 0, h = unit / 2;
			for (int i = 0; i < lines.size(); i++) {
				var m = g.getFontMetrics(i == 0 ? big : small);
				w = Math.max(w, m.stringWidth(lines.get(i)));
				h += m.getHeight();
			}
			w = Math.min(w + unit * 3 / 2, width - pad * 2);
			h += unit / 2;
			int y = height - pad - h;
			g.setColor(new Color(0xB0080B16, true));
			g.fillRoundRect(pad, y, w, h, unit, unit);
			g.setClip(pad, y, w, h);
			y += unit / 2;
			for (int i = 0; i < lines.size(); i++) {
				g.setFont(i == 0 ? big : small);
				g.setColor(new Color(i == 0 ? 0xFFFFFF : 0xC3CBE2));
				y += g.getFontMetrics().getHeight();
				g.drawString(lines.get(i), pad + unit * 3 / 4, y - g.getFontMetrics().getDescent());
			}
			g.setClip(null);
		}
		if (mark) {
			BufferedImage icon = icon();
			int size = unit * 3 / 2;
			g.setComposite(AlphaComposite.SrcOver.derive(.7f));
			g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, unit * 3 / 4));
			int text = g.getFontMetrics().stringWidth("Zenith"), x = width - pad - text, y = height - pad;
			g.setColor(Color.WHITE);
			g.drawString("Zenith", x, y - size / 3);
			if (icon != null) g.drawImage(icon, x - size - unit / 4, y - size, size, size, null);
		}
		g.dispose();
		return out;
	}

	/** The note in the corner, at this GUI scale. */
	static NativeImage toast(String title, String line, int accent, int scale) {
		Font big = new Font(Font.SANS_SERIF, Font.BOLD, 9 * scale), small = new Font(Font.SANS_SERIF, Font.PLAIN, 8 * scale);
		Graphics2D measure = pen(new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB));
		int widest = 190 * scale;
		while (!line.isEmpty() && measure.getFontMetrics(small).stringWidth(line) > widest) line = line.substring(0, line.length() - 2).strip() + "…";
		int w = Math.max(measure.getFontMetrics(big).stringWidth(title), measure.getFontMetrics(small).stringWidth(line)) + 28 * scale, h = (line.isEmpty() ? 20 : 31) * scale;
		measure.dispose();
		BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = pen(out);
		g.setColor(new Color(0xE60C1020, true));
		g.fillRoundRect(0, 0, w, h, 12 * scale, 12 * scale);
		g.setColor(new Color(0x30FFFFFF, true));
		g.drawRoundRect(0, 0, w - 1, h - 1, 12 * scale, 12 * scale);
		g.setColor(new Color(accent & 0xFFFFFF));
		g.fillOval(8 * scale, h / 2 - 4 * scale, 8 * scale, 8 * scale);
		g.setFont(big);
		g.setColor(new Color(0xF4F6FF));
		g.drawString(title, 21 * scale, 13 * scale);
		g.setFont(small);
		g.setColor(new Color(0xA9B1C9));
		g.drawString(line, 21 * scale, 24 * scale);
		g.dispose();
		NativeImage image = new NativeImage(w, h, false);
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) image.setPixel(x, y, out.getRGB(x, y));
		return image;
	}
}
