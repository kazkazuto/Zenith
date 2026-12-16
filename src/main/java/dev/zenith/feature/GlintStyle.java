package dev.zenith.feature;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Config;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * The enchantment glint's look: its color (any color, or matching your enchantment outline, rainbow included), how
 * bright it is and how fast it sweeps. The glint picture from your resource pack keeps its shape; only its color
 * changes. Brightness and speed are the game's own glint strength and speed settings, set from here.
 */
public final class GlintStyle {
	private static final Identifier[] GLINTS = {Identifier.withDefaultNamespace("textures/misc/enchanted_glint_item.png"),
			Identifier.withDefaultNamespace("textures/misc/enchanted_glint_armor.png")};
	private static final int SIZE = 128;
	/** The pack's own glint, as brightness only, per texture. */
	private static final float[][] base = new float[GLINTS.length][];
	private static final DynamicTexture[] ours = new DynamicTexture[GLINTS.length];
	private static int shown = 0;
	private static long lastRainbow;

	private GlintStyle() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(GlintStyle::tick);
	}

	/** The color the glint should be now, or 0 for the pack's own. */
	private static int wanted() {
		Config c = Config.get();
		if (!c.glintTint) return 0;
		if (c.glintMatchOutline) {
			if (c.outlineRainbow) {
				float hue = (Util.getMillis() % 6_000) / 6_000f;
				return 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.7f, 1f) & 0xFFFFFF;
			}
			return 0xFF000000 | c.outlineColor & 0xFFFFFF;
		}
		return 0xFF000000 | c.glintColor & 0xFFFFFF;
	}

	private static void tick(Minecraft mc) {
		Config c = Config.get();
		// Brightness and speed: the game's own settings.
		double strength = c.glintStrength / 100.0, speed = c.glintSpeed / 100.0;
		if (Math.abs(mc.options.glintStrength().get() - strength) > 0.001) mc.options.glintStrength().set(strength);
		if (Math.abs(mc.options.glintSpeed().get() - speed) > 0.001) mc.options.glintSpeed().set(speed);
		int want = wanted();
		boolean rainbow = c.glintTint && c.glintMatchOutline && c.outlineRainbow;
		var tm = mc.getTextureManager();
		for (int i = 0; i < GLINTS.length; i++) {
			// A resource reload puts the pack's glint back: ours has to go on again.
			boolean replaced = ours[i] != null && tm.getTexture(GLINTS[i]) != ours[i];
			if (replaced) {
				ours[i] = null;
				base[i] = null;
				shown = 0;
			}
		}
		if (want == 0) {
			if (shown != 0) restore(mc);
			return;
		}
		if (want == shown && !(rainbow && Util.getMillis() - lastRainbow > 100)) return;
		lastRainbow = Util.getMillis();
		for (int i = 0; i < GLINTS.length; i++) paint(mc, i, want);
		shown = want;
	}

	private static void paint(Minecraft mc, int i, int color) {
		if (base[i] == null) base[i] = read(mc, GLINTS[i]);
		if (base[i] == null) return;
		if (ours[i] == null) {
			ours[i] = new DynamicTexture(() -> "Zenith glint", SIZE, SIZE, false);
			mc.getTextureManager().register(GLINTS[i], ours[i]);
		}
		NativeImage img = ours[i].getPixels();
		float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
		float[] l = base[i];
		for (int y = 0; y < SIZE; y++)
			for (int x = 0; x < SIZE; x++) {
				float v = l[y * SIZE + x];
				img.setPixel(x, y, 0xFF000000 | (int) (r * v * 255) << 16 | (int) (g * v * 255) << 8 | (int) (b * v * 255));
			}
		ours[i].upload();
	}

	/** The pack's glint, shrunk to a small square of brightness (the glint is blended by adding, so brightness is all that shows). */
	private static float[] read(Minecraft mc, Identifier id) {
		try (var in = mc.getResourceManager().getResource(id).orElseThrow().open(); NativeImage src = NativeImage.read(in)) {
			float[] out = new float[SIZE * SIZE];
			for (int y = 0; y < SIZE; y++)
				for (int x = 0; x < SIZE; x++) {
					int p = src.getPixel(x * src.getWidth() / SIZE, y * src.getHeight() / SIZE);
					int a = p >>> 24, r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
					out[y * SIZE + x] = Math.max(r, Math.max(g, b)) / 255f * (a / 255f);
				}
			return out;
		} catch (Exception e) {
			return null;
		}
	}

	/** Back to the pack's own glint. */
	private static void restore(Minecraft mc) {
		shown = 0;
		for (int i = 0; i < GLINTS.length; i++) {
			if (ours[i] == null) continue;
			ours[i] = null;
			base[i] = null;
		}
		// Load the pack's picture again there and then. A full resource reload leaves the glint without a texture for
		// a few frames, and drawing anything enchanted in one of them crashed the game.
		for (Identifier glint : GLINTS) mc.getTextureManager().registerAndLoad(glint, new SimpleTexture(glint));
	}
}
