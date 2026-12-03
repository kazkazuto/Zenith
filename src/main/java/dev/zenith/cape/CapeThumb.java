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
	private static final int TW = 40, TH = 64;
	private static final Map<String, Thumb> THUMBS = new HashMap<>();
	private static int counter;

	private CapeThumb() {
	}

	private static final class Thumb {
		final Identifier id;
		final DynamicTexture texture;
		int frame = -1;
		CapeSource source;

		Thumb() {
			this(TW, TH);
		}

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
		Thumb t = THUMBS.computeIfAbsent(capeId, k -> new Thumb());
		int f = src.frameAt(Util.getMillis());
		if (f != t.frame || src != t.source) {
			t.frame = f;
			t.source = src;
			int[] px = src.frame(false, f);
			int[] out = new int[TW * TH];
			int sh = CapeSource.height(false);
			for (int j = 0; j < TH; j++) {
				int sy = j * sh / TH;
				for (int i = 0; i < TW; i++) out[j * TW + i] = px[sy * CapeSource.WIDTH + i * CapeSource.WIDTH / TW];
			}
			NativeImage image = t.texture.getPixels();
			if (image != null) {
				MemoryUtil.memIntBuffer(image.getPointer(), TW * TH).put(out);
				t.texture.upload();
			}
		}
		g.blit(RenderPipelines.GUI_TEXTURED, t.id, x, y, 0, 0, w, h, TW, TH);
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
			int[] out = new int[BW * BH];
			int sh = CapeSource.height(false);
			for (int j = 0; j < BH; j++) {
				int sy = j * sh / BH;
				for (int i = 0; i < BW; i++) out[j * BW + i] = px[sy * CapeSource.WIDTH + i * CapeSource.WIDTH / BW];
			}
			NativeImage image = t.texture.getPixels();
			if (image != null) {
				MemoryUtil.memIntBuffer(image.getPointer(), BW * BH).put(out);
				t.texture.upload();
			}
		}
		g.blit(RenderPipelines.GUI_TEXTURED, t.id, x, y, 0f, 0f, w, h, BW, BH, BW, BH, alpha << 24 | 0xFFFFFF);
	}
}
