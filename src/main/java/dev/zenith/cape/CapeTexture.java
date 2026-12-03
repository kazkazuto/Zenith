package dev.zenith.cape;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.system.MemoryUtil;

/**
 * The picture the cape model reads: one cape's current frame laid out for a {@link ZenithCapeModel} shape, and
 * re-made whenever the frame (or how much of the cape shows) changes. Frames are 200 across, so it's 20 pixels to a unit.
 */
final class CapeTexture {
	private static final int K = 20;
	private static int counter;

	final Identifier id;
	private final DynamicTexture texture;
	private final int segments, segHeight, w, h;
	private int lastFrame = -1, lastVisible = -1;
	private CapeSource lastSource;
	long lastUsed;

	CapeTexture(boolean longShape, int segments, int segHeight) {
		this.segments = segments;
		this.segHeight = segHeight;
		w = ZenithCapeModel.COLUMN_W * K;
		h = segments * (1 + segHeight) * K;
		id = Identifier.fromNamespaceAndPath("zenith", "cape/" + (longShape ? "long" : "classic") + (counter++));
		texture = new DynamicTexture(() -> "Zenith cape", w, h, true);
		Minecraft.getInstance().getTextureManager().register(id, texture);
	}

	void close() {
		Minecraft.getInstance().getTextureManager().release(id);
	}

	/** Brings the picture up to date for {@code source} at the current time, with {@code visible} segments showing. */
	void update(CapeSource source, boolean longShape, int visible) {
		lastUsed = Util.getMillis();
		int frame = source.frameAt(Util.getMillis());
		if (frame == lastFrame && visible == lastVisible && source == lastSource) return;
		lastFrame = frame;
		lastVisible = visible;
		lastSource = source;
		paint(source.frame(longShape, frame), CapeSource.WIDTH, CapeSource.height(longShape), visible);
	}

	private void paint(int[] src, int sw, int sh, int visible) {
		int[] out = new int[w * h];
		int segPx = segHeight * K, visiblePx = Math.max(1, visible) * segPx;
		for (int i = 0; i < segments; i++) {
			int v0 = i * (1 + segHeight) * K;
			boolean shown = i < visible;
			for (int r = 0; r < segPx; r++) {
				int sy = shown ? Math.min(sh - 1, (i * segPx + r) * sh / visiblePx) : 0;
				int y = v0 + K + r;
				int rowBase = sy * sw;
				for (int x = 0; x < 10 * K; x++) {
					int p = src[rowBase + Math.min(sw - 1, x * sw / (10 * K))];
					out[y * w + K + x] = p;
					out[y * w + 12 * K + x] = shade(p, 0.72f);
				}
				int left = shade(src[rowBase], 0.8f), right = shade(src[rowBase + sw - 1], 0.8f);
				for (int x = 0; x < K; x++) {
					out[y * w + x] = left;
					out[y * w + 11 * K + x] = right;
				}
			}
			// The thin top and bottom faces: the edge colour of the rows next to them.
			for (int r = 0; r < K; r++) {
				for (int x = 0; x < 10 * K; x++) {
					out[(v0 + r) * w + K + x] = out[(v0 + K) * w + K + x];
					out[(v0 + r) * w + 11 * K + x] = out[(v0 + K + segPx - 1) * w + K + x];
				}
			}
		}
		NativeImage image = texture.getPixels();
		if (image == null) return;
		MemoryUtil.memIntBuffer(image.getPointer(), w * h).put(out);
		texture.upload();
	}

	private static int shade(int abgr, float f) {
		int r = (int) ((abgr & 255) * f), g = (int) (((abgr >> 8) & 255) * f), b = (int) (((abgr >> 16) & 255) * f);
		return 0xFF000000 | b << 16 | g << 8 | r;
	}
}
