package dev.zenith.feature;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Little flat pictures of a pet's face, for the pet menu. */
public final class PetIcons {
	private PetIcons() {
	}

	/** Draws the face of a pet (or the head of a skin) no bigger than size pixels square. */
	public static void draw(GuiGraphicsExtractor g, String key, int x, int y, int size) {
		if (key == null || key.isEmpty()) return;
		if (key.startsWith("skin:") || key.startsWith("bobble:")) {
			Pets.Choice c = Pets.find(key.substring(key.indexOf(':') + 1));
			if (c == null || c.texture == null) return;
			g.blit(RenderPipelines.GUI_TEXTURED, c.texture, x, y, 8f, 8f, size, size, 8, 8, 64, 64);
			g.blit(RenderPipelines.GUI_TEXTURED, c.texture, x, y, 40f, 8f, size, size, 8, 8, 64, 64);
			return;
		}
		if (!VanillaPets.handles(key)) return;
		String base = VanillaPets.base(key);
		Identifier tex = VanillaPets.texture(base.equals("chick") ? "chicken:" + VanillaPets.variantOf(key).replace("_baby", "") : key);
		// u, v, width, height of the face on the texture, and the texture's size.
		int[] r = switch (base) {
			case "cat", "sleepy" -> new int[]{4, 4, 5, 4, 64, 32};
			case "wolf" -> new int[]{4, 4, 6, 6, 64, 32};
			case "fox" -> new int[]{7, 11, 8, 6, 48, 32};
			case "chicken", "chick" -> new int[]{3, 3, 4, 6, 64, 32};
			case "parrot" -> new int[]{4, 4, 2, 3, 32, 32};
			default -> new int[]{128, 46, 16, 16, 256, 256};
		};
		float k = (float) size / Math.max(r[2], r[3]);
		int w = Math.round(r[2] * k), h = Math.round(r[3] * k);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, x + (size - w) / 2, y + (size - h) / 2, (float) r[0], (float) r[1], w, h, r[2], r[3], r[4], r[5]);
	}
}
