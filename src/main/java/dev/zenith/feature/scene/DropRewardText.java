package dev.zenith.feature.scene;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.io.IOException;

/** Pixel lettering with a beveled face and a Gaussian bloom from the actual glyph silhouette. */
public enum DropRewardText {
	PRICE(0xFFE887, 0xFFB31D, 0x946006, 0xFFAE20),
	NAME(0xFFC3FF, 0xFF55F5, 0x802477, 0xFF42F1);

	private static final int SCALE = 4, PAD = 17;
	private static final Identifier FONT = Identifier.withDefaultNamespace("textures/font/ascii.png");
	private final int highlight, face, bevel, bloom;
	private final Identifier id;
	private String cached;
	private int width, height;
	private boolean ready;

	DropRewardText(int highlight, int face, int bevel, int bloom) {
		this.highlight = highlight;
		this.face = face;
		this.bevel = bevel;
		this.bloom = bloom;
		id = Identifier.fromNamespaceAndPath("zenith", "egg_reward/" + name().toLowerCase(java.util.Locale.ROOT));
	}

	public void draw(GuiGraphicsExtractor g, Font font, String text, float opacity) {
		if (!text.equals(cached)) {
			cached = text;
			ready = bake(text);
		}
		if (!ready) {
			g.text(font, text, -font.width(text) / 2, 0, SceneFx.alpha(face, opacity), true);
			return;
		}
		var pose = g.pose();
		pose.pushMatrix();
		pose.scale(1f / SCALE, 1f / SCALE);
		CoreScene.blit(g, id, -width / 2, -PAD * SCALE, width, height, width, height, SceneFx.alpha(0xFFFFFF, opacity));
		pose.popMatrix();
	}

	private boolean bake(String text) {
		var mc = Minecraft.getInstance();
		try (var stream = mc.getResourceManager().getResourceOrThrow(FONT).open()) {
			BufferedImage atlas = ImageIO.read(stream);
			if (atlas == null) return false;
			int cellX = atlas.getWidth() / 16, cellY = atlas.getHeight() / 16;
			var glyphs = new Path2D.Float();
			int pen = PAD;
			for (char ch : text.toCharArray()) {
				if (ch == ' ') { pen += 4; continue; }
				if (ch < 32 || ch > 126) return false;
				if (this == PRICE && ch == 'B') {
					// Mirrored bowls, a half-pixel notch and extra space after the last digit.
					int left = ++pen * SCALE;
					int top = PAD * SCALE;
					glyphs.append(new Rectangle2D.Float(left, top, SCALE, 7 * SCALE), false);
					for (int row : new int[]{0, 6}) {
						glyphs.append(new Rectangle2D.Float(left + SCALE, top + row * SCALE, 3 * SCALE, SCALE), false);
					}
					for (int row : new int[]{1, 4}) {
						glyphs.append(new Rectangle2D.Float(left + 4 * SCALE, top + row * SCALE, SCALE, 2 * SCALE), false);
					}
					glyphs.append(new Rectangle2D.Float(left + SCALE, top + 3 * SCALE, 3.5f * SCALE, SCALE), false);
					pen += 6;
					continue;
				}
				int right = -1;
				for (int y = 0; y < 8; y++) {
					for (int x = 0; x < 8; x++) {
						int px = (ch % 16) * cellX + x * cellX / 8;
						int py = (ch / 16) * cellY + y * cellY / 8;
						if ((atlas.getRGB(px, py) >>> 24) < 100) continue;
						glyphs.append(new Rectangle2D.Float((pen + x) * SCALE, (PAD + y) * SCALE, SCALE, SCALE), false);
						right = Math.max(right, x);
					}
				}
				if (right < 0) return false;
				pen += right + 2;
			}
			width = (pen - 1 + PAD) * SCALE;
			height = (2 * PAD + 8) * SCALE;
			BufferedImage mask = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
			Graphics2D ink = mask.createGraphics();
			ink.setColor(Color.WHITE);
			ink.fill(glyphs);
			ink.dispose();
			var near = blur(mask, .95f * SCALE).getRaster();
			var far = blur(mask, 2.65f * SCALE).getRaster();
			BufferedImage art = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < height; y++) {
				for (int x = 0; x < width; x++) {
					int alpha = Math.min(250, Math.round(near.getSample(x, y, 0) * .85f + far.getSample(x, y, 0) * 1.85f));
					art.setRGB(x, y, alpha << 24 | bloom);
				}
			}
			Graphics2D paint = art.createGraphics();
			paint.translate(SCALE * 1.35, SCALE * 1.45);
			paint.setColor(new Color(36, 16, 29, 210));
			paint.fill(glyphs);
			paint.translate(-SCALE * 1.35, -SCALE * 1.45);
			for (int depth = SCALE; depth > 0; depth--) {
				paint.translate(depth, depth);
				paint.setColor(new Color(bevel));
				paint.fill(glyphs);
				paint.translate(-depth, -depth);
			}
			paint.setPaint(new GradientPaint(0, PAD * SCALE, new Color(highlight), 0, (PAD + 6) * SCALE, new Color(face)));
			paint.fill(glyphs);
			paint.dispose();
			NativeImage pixels = new NativeImage(width, height, false);
			for (int y = 0; y < height; y++)
				for (int x = 0; x < width; x++) pixels.setPixel(x, y, art.getRGB(x, y));
			mc.getTextureManager().register(id, new DynamicTexture(() -> "Golden Egg reward lettering", pixels));
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	private static BufferedImage blur(BufferedImage mask, float sigma) {
		int radius = (int) Math.ceil(3 * sigma);
		float[] weights = new float[2 * radius + 1];
		float total = 0;
		for (int i = -radius; i <= radius; i++) {
			float value = (float) Math.exp(-i * i / (2f * sigma * sigma));
			weights[i + radius] = value;
			total += value;
		}
		for (int i = 0; i < weights.length; i++) weights[i] /= total;
		var horizontal = new ConvolveOp(new Kernel(weights.length, 1, weights));
		var vertical = new ConvolveOp(new Kernel(1, weights.length, weights));
		return vertical.filter(horizontal.filter(mask, null), null);
	}
}
