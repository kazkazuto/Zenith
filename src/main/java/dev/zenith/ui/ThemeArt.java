package dev.zenith.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * The themes' painted scenery: pixel-art pictures drawn at the menu's size (600x390, one picture pixel per menu
 * pixel) and the sprites that move over them. A whole scene is one picture, so a detailed backdrop costs the same as a
 * plain one.
 */
public final class ThemeArt {
	public static final int W = 600, H = 390;

	private ThemeArt() {
	}

	private static Identifier id(String name) {
		return Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "textures/theme/" + name + ".png");
	}

	private static int white(float alpha) {
		return Math.round(Math.max(0f, Math.min(1f, alpha * Draw.alpha)) * 255) << 24 | 0xFFFFFF;
	}

	/** A scene picture covering the box (cut to the box's shape from its middle). */
	public static void scene(GuiGraphicsExtractor g, String name, int x, int y, int w, int h) {
		scene(g, name, x, y, w, h, 1f);
	}

	public static void scene(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, float alpha) {
		float box = w / (float) h, pic = W / (float) H;
		int rw = W, rh = H;
		if (box > pic) rh = Math.round(W / box);
		else rw = Math.round(H * box);
		// Keep the bottom (the ground) and the right (where the scenery leans) when cutting.
		int u = (W - rw) / 2, v = H - rh;
		g.blit(RenderPipelines.GUI_TEXTURED, id(name), x, y, (float) u, (float) v, w, h, rw, rh, W, H, white(alpha));
	}

	/**
	 * Part of a sprite sheet: the piece at (u, v) of size (uw, vh) on a sheet (sw, sh), drawn at (x, y) at a whole
	 * multiple or fraction of its size.
	 */
	public static void sprite(GuiGraphicsExtractor g, String sheet, int sw, int sh, int u, int v, int uw, int vh, float x, float y, float scale, float alpha) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(scale, scale);
		g.blit(RenderPipelines.GUI_TEXTURED, id(sheet), 0, 0, (float) u, (float) v, uw, vh, uw, vh, sw, sh, white(alpha));
		pose.popMatrix();
	}

	/** As {@link #sprite}, turned by {@code angle} radians about its middle. */
	public static void spriteTurned(GuiGraphicsExtractor g, String sheet, int sw, int sh, int u, int v, int uw, int vh, float cx, float cy, float scale, float angle, float alpha) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cx, cy);
		pose.rotate(angle);
		pose.scale(scale, scale);
		g.blit(RenderPipelines.GUI_TEXTURED, id(sheet), -uw / 2, -vh / 2, (float) u, (float) v, uw, vh, uw, vh, sw, sh, white(alpha));
		pose.popMatrix();
	}

	/**
	 * Map the picture's own pixels onto the box the way {@link #scene} cuts it, so sprites can be placed in picture
	 * coordinates (0..600, 0..390). Pair with {@link #exit}.
	 */
	public static void enter(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		float box = w / (float) h, pic = W / (float) H;
		int rw = W, rh = H;
		if (box > pic) rh = Math.round(W / box);
		else rw = Math.round(H * box);
		int u = (W - rw) / 2, v = H - rh;
		float s = w / (float) rw;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x - u * s, y - v * s);
		pose.scale(s, s);
	}

	public static void exit(GuiGraphicsExtractor g) {
		g.pose().popMatrix();
	}

	/** A scene picture's own size; for the pictures that aren't the menu's size (the galaxy, the aurora band). */
	public static void picture(GuiGraphicsExtractor g, String name, int pw, int ph, float x, float y, float w, float h, float alpha) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(w / pw, h / ph);
		g.blit(RenderPipelines.GUI_TEXTURED, id(name), 0, 0, 0f, 0f, pw, ph, pw, ph, pw, ph, white(alpha));
		pose.popMatrix();
	}
}
