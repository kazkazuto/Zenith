package dev.zenith.cape;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.system.MemoryUtil;

import java.util.HashMap;
import java.util.Map;

/** The small moving picture of a cape on its card in the menu. */
public final class CapeThumb {
	private static final Map<String, Thumb> THUMBS = new java.util.LinkedHashMap<>(64, 0.75f, true);
	private static int counter;

	private CapeThumb() {
	}

	private static final class Thumb {
		final Identifier id;
		final DynamicTexture texture;
		int frame = -1;
		CapeSource source;

		Thumb(int tw, int th) {
			id = Identifier.fromNamespaceAndPath("zenith", "capethumb/" + (counter++));
			texture = new DynamicTexture(() -> "Zenith cape thumb", tw, th, true);
			Minecraft.getInstance().getTextureManager().register(id, texture);
		}
	}

	/** Draws the cape's picture in a box {@code w} by {@code h} at (x, y). Draws a plain tile while it loads. */
	public static void draw(GuiGraphicsExtractor g, String capeId, int x, int y, int w, int h) {
		CapeSource src = Capes.source(capeId, null);
		if (src == null) {
			dev.zenith.ui.Draw.round(g, x, y, w, h, 3, 0xFF2A2A33);
			return;
		}
		// Made at the size it is on screen, so nothing is scaled again while drawing: that is what looked grainy.
		int scale = (int) Minecraft.getInstance().getWindow().getGuiScale();
		int tw = Math.max(1, w * scale), th = Math.max(1, h * scale);
		Thumb t = THUMBS.computeIfAbsent(capeId + "@" + tw + "x" + th, k -> new Thumb(tw, th));
		// There are thousands of cloaks to page through: only the latest cards keep their pictures.
		for (var it = THUMBS.values().iterator(); THUMBS.size() > 48 && it.hasNext(); ) {
			Thumb old = it.next();
			if (old == t) continue;
			Minecraft.getInstance().getTextureManager().release(old.id);
			it.remove();
		}
		int f = src.frameAt(Util.getMillis());
		if (f != t.frame || src != t.source) {
			t.frame = f;
			t.source = src;
			int[] px = src.frame(false, f);
			int[] out = shrink(px, src.width(), src.heightOf(false), tw, th);
			NativeImage image = t.texture.getPixels();
			if (image != null) {
				MemoryUtil.memIntBuffer(image.getPointer(), tw * th).put(out);
				t.texture.upload();
			}
		}
		g.blit(RenderPipelines.GUI_TEXTURED, t.id, x, y, 0f, 0f, w, h, tw, th, tw, th);
	}

	private static final Map<String, Thumb> WIDE = new HashMap<>();

	/**
	 * Draws the cape's whole picture, uncut, fitted inside the box (centred, with bars if the shapes differ), for capes
	 * made from a gif. Falls back to the cape's own picture for capes that have no whole picture.
	 */
	public static void drawWhole(GuiGraphicsExtractor g, String capeId, int x, int y, int w, int h) {
		CapeSource src = Capes.source(capeId, null);
		int[] wh = src == null ? null : src.thumbSize();
		if (wh == null) {
			int cw = Math.min(w, h * 10 / 16);
			if (src == null) dev.zenith.ui.Draw.round(g, x, y, w, h, 3, 0xFF2A2A33);
			else draw(g, capeId, x + (w - cw) / 2, y, cw, h);
			return;
		}
		float s = Math.min(w / (float) wh[0], h / (float) wh[1]);
		int dw = Math.max(1, Math.round(wh[0] * s)), dh = Math.max(1, Math.round(wh[1] * s));
		int scale = (int) Minecraft.getInstance().getWindow().getGuiScale();
		int tw = dw * scale, th = dh * scale;
		Thumb t = WIDE.computeIfAbsent(capeId + "@" + tw + "x" + th, k -> new Thumb(tw, th));
		int f = src.frameAt(Util.getMillis());
		if (f != t.frame || src != t.source) {
			t.frame = f;
			t.source = src;
			int[] px = src.thumb(f);
			NativeImage image = t.texture.getPixels();
			if (image != null && px != null) {
				MemoryUtil.memIntBuffer(image.getPointer(), tw * th).put(shrink(px, wh[0], wh[1], tw, th));
				t.texture.upload();
			}
		}
		dev.zenith.ui.Draw.rect(g, x, y, w, h, 0xFF101014);
		g.blit(RenderPipelines.GUI_TEXTURED, t.id, x + (w - dw) / 2, y + (h - dh) / 2, 0f, 0f, dw, dh, tw, th, tw, th);
	}

	/** Averages every source pixel under each target pixel, so a shrunk picture stays smooth instead of jagged. */
	private static int[] shrink(int[] px, int sw, int sh, int tw, int th) {
		int[] out = new int[tw * th];
		for (int j = 0; j < th; j++) {
			int y0 = j * sh / th, y1 = Math.max(y0 + 1, (j + 1) * sh / th);
			for (int i = 0; i < tw; i++) {
				int x0 = i * sw / tw, x1 = Math.max(x0 + 1, (i + 1) * sw / tw);
				long a = 0, b = 0, gg = 0, r = 0;
				int n = 0;
				for (int yy = y0; yy < y1; yy++) {
					for (int xx = x0; xx < x1; xx++) {
						int p = px[yy * sw + xx];
						int al = p >>> 24;
						a += al;
						// Weight colors by alpha so transparent pixels don't darken the edges.
						b += (long) ((p >> 16) & 0xFF) * al;
						gg += (long) ((p >> 8) & 0xFF) * al;
						r += (long) (p & 0xFF) * al;
						n++;
					}
				}
				if (a == 0) {
					out[j * tw + i] = 0;
					continue;
				}
				int alpha = (int) (a / n);
				out[j * tw + i] = alpha << 24 | (int) (b / a) << 16 | (int) (gg / a) << 8 | (int) (r / a);
			}
		}
		return out;
	}

	private static final int BW = 100, BH = 160;
	private static Thumb backdropThumb;
	private static String backdropId;

	/** A big, faint, moving copy of a cape's picture, for behind the menu. {@code alpha} is 0 to 255. Draws nothing until it has loaded. */
	public static void backdrop(GuiGraphicsExtractor g, String capeId, int x, int y, int w, int h, int alpha) {
		CapeSource src = Capes.source(capeId, null);
		if (src == null) return;
		if (backdropThumb == null) backdropThumb = new Thumb(BW, BH);
		Thumb t = backdropThumb;
		int f = src.frameAt(Util.getMillis());
		if (f != t.frame || src != t.source || !capeId.equals(backdropId)) {
			t.frame = f;
			t.source = src;
			backdropId = capeId;
			int[] px = src.frame(false, f);
			int[] out = shrink(px, src.width(), src.heightOf(false), BW, BH);
			NativeImage image = t.texture.getPixels();
			if (image != null) {
				MemoryUtil.memIntBuffer(image.getPointer(), BW * BH).put(out);
				t.texture.upload();
			}
		}
		g.blit(RenderPipelines.GUI_TEXTURED, t.id, x, y, 0f, 0f, w, h, BW, BH, BW, BH, alpha << 24 | 0xFFFFFF);
	}
}
