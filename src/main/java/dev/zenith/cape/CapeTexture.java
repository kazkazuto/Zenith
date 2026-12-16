package dev.zenith.cape;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.system.MemoryUtil;

/** The picture the cape reads: one cape's current frame, as is, re-uploaded whenever the frame changes. */
final class CapeTexture {
	private static int counter;

	final Identifier id;
	private final DynamicTexture texture;
	private final int w, h;
	private int lastFrame = -1;
	private CapeSource lastSource;
	long lastUsed;

	CapeTexture(boolean longShape, int w, int h) {
		this.w = w;
		this.h = h;
		id = Identifier.fromNamespaceAndPath("zenith", "cape/" + (longShape ? "long" : "classic") + (counter++));
		texture = new DynamicTexture(() -> "Zenith cape", w, h, true);
		Minecraft.getInstance().getTextureManager().register(id, texture);
	}

	void close() {
		Minecraft.getInstance().getTextureManager().release(id);
	}

	void update(CapeSource source, boolean longShape, long clock) {
		lastUsed = Util.getMillis();
		int frame = source.frameAt(clock);
		if (frame == lastFrame && source == lastSource) return;
		lastFrame = frame;
		lastSource = source;
		int[] px = source.frame(longShape, frame);
		NativeImage image = texture.getPixels();
		if (image == null || px.length < w * h) return;
		MemoryUtil.memIntBuffer(image.getPointer(), w * h).put(px, 0, w * h);
		texture.upload();
	}
}
