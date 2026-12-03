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
			id = Identifier.fromNamespaceAndPath("zenith", "capethumb/" + (counter++));
			texture = new DynamicTexture(() -> "Zenith cape thumb", TW, TH, true);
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
}
