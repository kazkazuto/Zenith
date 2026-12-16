package dev.zenith.feature.item;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import dev.zenith.mixin.ContainerScreenAccess;

/** See-through inventory and chest backgrounds in place of the gray window. */
public final class GlassInventory extends Feature {
	private static GlassInventory instance;

	private final IntSetting darkness = add(new IntSetting("darkness", "Darkness", "How dark the panel is; 0 is clear.", 55, 0, 90, "%"));
	private final ColorSetting tint = add(new ColorSetting("tint", "Tint", "The panel's color.", 0xFF101018));
	private final BoolSetting ring = add(new BoolSetting("ring", "Outline", "A ring round the panel. Off leaves just the glass.", true));
	private final ColorSetting outline = add(new ColorSetting("outline", "Outline color", "The ring round the panel.", 0xFF8C7BFF));
	private final BoolSetting rgb = add(new BoolSetting("rgb", "RGB outline", "A flowing rainbow ring instead of that color.", false));
	private final BoolSetting slots = add(new BoolSetting("slots", "Show slots", "A faint square behind each slot.", true));

	public GlassInventory() {
		super("glassInventory", "Glass Inventory", "See-through inventory and chest backgrounds.", Category.INVENTORY, false);
		instance = this;
	}

	@Override
	public void init() {
	}

	public static boolean on() {
		return instance != null && instance.enabled();
	}

	/** Draws the window in glass in place of the game's texture. */
	public static void background(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen, int width, int height) {
		GlassInventory f = instance;
		ContainerScreenAccess a = (ContainerScreenAccess) screen;
		int x = a.zenith$leftPos(), y = a.zenith$topPos();
		int alpha = Math.round(f.darkness.get() * 2.55f);
		// Drawn in screen pixels, so the corners are smooth curves rather than steps the size of a GUI pixel.
		int scale = (int) net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
		var pose = g.pose();
		pose.pushMatrix();
		pose.scale(1f / scale, 1f / scale);
		int left = x * scale, top = y * scale, w = width * scale, h = height * scale, r = 8 * scale;
		Draw.round(g, left, top, w, h, r, alpha << 24 | f.tint.argb() & 0xFFFFFF);
		if (f.ring.on()) {
			long now = System.currentTimeMillis();
			java.util.function.IntBinaryOperator color = (px, py) -> f.rgb.on()
					? java.awt.Color.HSBtoRGB(((px + py) / (300f * scale) + now % 4000 / 4000f) % 1f, 0.7f, 1f)
					: f.outline.argb() | 0xFF000000;
			for (int i = 0; i < scale; i++) Draw.outline(g, left + i, top + i, w - i * 2, h - i * 2, r - i, color);
		}
		// Each slot on its own tile, with a gap between it and the next.
		if (f.slots.on()) for (var s : screen.getMenu().slots) {
			if (!s.isActive()) continue;
			int sx = (x + s.x) * scale, sy = (y + s.y) * scale, side = 16 * scale;
			Draw.round(g, sx, sy, side, side, 3 * scale, 0x2AFFFFFF);
			Draw.roundOutline(g, sx, sy, side, side, 3 * scale, 0x30FFFFFF);
		}
		pose.popMatrix();
	}
}
