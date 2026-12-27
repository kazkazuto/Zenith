package dev.zenith.hoard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

final class Paint
{
	static final int WHITE = 0xFFFFFFFF, INK = 0xFF2A1A10, CREAM = 0xFFF4E3BC, GOLD = 0xFFFFC23A, MUTED = 0xFFB09A7C, RED = 0xFFE5533C, GREEN = 0xFF7BD069, CHIP = 0xFF8FD3FF, MULT = 0xFFFF6A55;
	static final int[] TIER = {0xFFE8E4DA, 0xFF69D85A, 0xFF5B8CFF, 0xFFB65CFF, 0xFFFFAA22, 0xFFFF62D0, 0xFFFF4A3A};
	private static final String[] SCALE = {"", "K", "M", "B", "T", "Qa", "Qi", "Sx", "Sp", "Oc", "No", "Dc", "Ud", "Dd"};
	private static final Map<String, Identifier> TEXTURES = new HashMap<>();
	private static final int LAYER = 28;
	static GuiGraphicsExtractor g;
	static Font font;
	static float unit, left, top, pixels;
	static float fade = 1;
	private static int drawn;

	private Paint()
	{
	}

	static void begin(GuiGraphicsExtractor graphics, Font with, int width, int height)
	{
		g = graphics;
		font = with;
		unit = Math.min(height / 360f, width / 640f);
		left = (width - 640 * unit) / 2;
		top = (height - 360 * unit) / 2;
		pixels = unit * Minecraft.getInstance().getWindow().getGuiScale();
		drawn = 0;
		fade = 1;
		g.pose().pushMatrix();
		g.pose().translate(left, top);
		g.pose().scale(unit, unit);
	}

	static void end()
	{
		g.pose().popMatrix();
	}

	static void layer()
	{
		g.nextStratum();
		drawn = 0;
	}

	private static void count()
	{
		if (++drawn >= LAYER) layer();
	}

	static int tint(int color)
	{
		return fade >= 1 ? color : alpha(color, (color >>> 24) / 255f * fade);
	}

	static int alpha(int color, float a)
	{
		return Math.round(Math.clamp(a, 0, 1) * 255) << 24 | color & 0xFFFFFF;
	}

	static int mix(int a, int b, float t)
	{
		t = Math.clamp(t, 0, 1);
		int out = 0;
		for (int shift = 0; shift < 32; shift += 8) out |= Math.round((a >>> shift & 255) + ((b >>> shift & 255) - (a >>> shift & 255)) * t) << shift;
		return out;
	}

	static Identifier texture(String path)
	{
		return TEXTURES.computeIfAbsent(path, key -> Identifier.fromNamespaceAndPath("zenith", "textures/hoard/" + key + ".png"));
	}

	static void image(String path, float x, float y, int w, int h)
	{
		image(path, x, y, w, h, WHITE);
	}

	static void image(String path, float x, float y, int w, int h, int color)
	{
		part(path, x, y, w, h, 0, 0, w, h, color);
	}

	static void part(String path, float x, float y, int w, int h, int u, int v, int tw, int th, int color)
	{
		color = tint(color);
		if (color >>> 24 == 0 || w <= 0 || h <= 0) return;
		count();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		g.blit(RenderPipelines.GUI_TEXTURED, texture(path), 0, 0, u, v, w, h, w, h, tw, th, color);
		pose.popMatrix();
	}

	static void sprite(String path, float cx, float cy, int w, int h, float sx, float sy, float turn, int color)
	{
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		if (turn != 0) pose.rotate(turn);
		pose.scale(sx, sy);
		image(path, -w / 2f, -h / 2f, w, h, color);
		pose.popMatrix();
	}

	static void icon(String id, float x, float y, float size)
	{
		icon(id, x, y, size, WHITE);
	}

	static void icon(String id, float x, float y, float size, int color)
	{
		int wide = id.startsWith("reel_") ? 38 : 32;
		float fit = size * pixels / wide;
		float scale = (fit < .7f ? .5f : Math.max(1, Math.round(fit - .05f))) / pixels;
		sprite("icon/" + id.toLowerCase(Locale.ROOT), snap(x + size / 2 - wide / 2f * scale) + wide / 2f * scale, snap(y + size / 2 - wide / 2f * scale) + wide / 2f * scale, wide, wide, scale, scale, 0, color);
	}

	static void nine(String path, int size, int edge, float x, float y, int w, int h, int color)
	{
		nine(path, size, size, edge, x, y, w, h, color);
	}

	static void nine(String path, int tw, int th, int edge, float x, float y, int w, int h, int color)
	{
		int inside = tw - edge * 2;
		int down = th - edge * 2;
		for (int py = 0; py < h; )
		{
			boolean topEdge = py < edge;
			boolean bottomEdge = py >= h - edge;
			int ph = topEdge || bottomEdge ? edge : Math.min(down, h - edge - py);
			int v = topEdge ? 0 : bottomEdge ? th - edge : edge;
			for (int px = 0; px < w; )
			{
				boolean leftEdge = px < edge;
				boolean rightEdge = px >= w - edge;
				int pw = leftEdge || rightEdge ? edge : Math.min(inside, w - edge - px);
				part(path, x + px, y + py, pw, ph, leftEdge ? 0 : rightEdge ? tw - edge : edge, v, tw, th, color);
				px += pw;
			}
			py += ph;
		}
	}

	static void rect(float x, float y, float w, float h, int color)
	{
		color = tint(color);
		if (color >>> 24 == 0 || w <= 0 || h <= 0) return;
		count();
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(w, h);
		g.fill(0, 0, 1, 1, color);
		pose.popMatrix();
	}

	static void outline(float x, float y, float w, float h, float thick, int color)
	{
		rect(x, y, w, thick, color);
		rect(x, y + h - thick, w, thick, color);
		rect(x, y + thick, thick, h - thick * 2, color);
		rect(x + w - thick, y + thick, thick, h - thick * 2, color);
	}

	static void line(float x0, float y0, float x1, float y1, float thick, int color)
	{
		float dx = x1 - x0, dy = y1 - y0, length = (float) Math.sqrt(dx * dx + dy * dy);
		if (length < .3f) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x0, y0);
		pose.rotate((float) Math.atan2(dy, dx));
		rect(0, -thick / 2, length, thick, color);
		pose.popMatrix();
	}

	static float crisp(float scale)
	{
		return Math.max(1, Math.round(scale * pixels)) / pixels;
	}

	static float snap(float at)
	{
		return Math.round(at * pixels) / pixels;
	}

	static float width(String text, float scale)
	{
		return font.width(text) * crisp(scale);
	}

	static void text(String text, float x, float y, float scale, int color)
	{
		text(text, x, y, scale, color, 0, true);
	}

	static void center(String text, float x, float y, float scale, int color)
	{
		text(text, x, y, scale, color, .5f, true);
	}

	static void right(String text, float x, float y, float scale, int color)
	{
		text(text, x, y, scale, color, 1, true);
	}

	static void text(String text, float x, float y, float scale, int color, float align, boolean shadow)
	{
		color = tint(color);
		if (color >>> 24 < 8 || text.isEmpty()) return;
		count();
		scale = crisp(scale);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(Math.round((x - font.width(text) * scale * align) * pixels) / pixels, Math.round(y * pixels) / pixels);
		pose.scale(scale, scale);
		g.text(font, text, 0, 0, color, shadow);
		pose.popMatrix();
	}

	static void fit(String text, float x, float y, float most, float scale, int color, float align, boolean shadow)
	{
		text(text, x, y, fitting(text, most, scale), color, align, shadow);
	}

	static float fitting(String text, float most, float scale)
	{
		while (width(text, scale) > most && scale * pixels > 1.5f) scale -= 1 / pixels;
		return scale;
	}

	static float wrap(String text, float x, float y, float most, float scale, int color, float align, boolean shadow)
	{
		scale = crisp(scale);
		float line = 10 * scale;
		for (FormattedText row : font.splitIgnoringLanguage(FormattedText.of(text), Math.max(20, (int) (most / scale))))
		{
			text(row.getString(), x, y, scale, color, align, shadow);
			y += line;
		}
		return y;
	}

	static int rows(String text, float most, float scale)
	{
		return font.splitIgnoringLanguage(FormattedText.of(text), Math.max(20, (int) (most / crisp(scale)))).size();
	}

	static void clip(float x, float y, float w, float h)
	{
		g.enableScissor(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
	}

	static void unclip()
	{
		layer();
		g.disableScissor();
	}

	static String money(double value)
	{
		if (value < 0) return "-" + money(-value);
		int scale = 0;
		while (value >= 999.5 && scale < SCALE.length - 1)
		{
			value /= 1000;
			scale++;
		}
		if (scale == 0) return String.valueOf(Math.round(value));
		String text = String.format(Locale.ROOT, value >= 100 ? "%.0f" : value >= 10 ? "%.1f" : "%.2f", value);
		return (text.contains(".") ? text.replaceAll("\\.?0+$", "") : text) + (scale > 4 ? " " : "") + SCALE[scale];
	}

	static String number(double value)
	{
		if (Math.abs(value) >= 10_000) return money(value);
		String text = String.format(Locale.ROOT, "%.2f", value);
		return text.replaceAll("\\.?0+$", "");
	}

	static float ease(float t)
	{
		t = 1 - Math.clamp(t, 0, 1);
		return 1 - t * t * t;
	}

	static float back(float t)
	{
		t = Math.clamp(t, 0, 1) - 1;
		return 1 + 2.4f * t * t * t + 1.4f * t * t;
	}

	static float part(long now, long from, long length)
	{
		return Math.clamp((now - from) / (float) length, 0, 1);
	}
}
