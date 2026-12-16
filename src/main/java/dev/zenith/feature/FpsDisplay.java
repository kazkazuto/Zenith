package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.ColorSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Your frame rate as a piece of the HUD, put anywhere in the HUD editor. */
public final class FpsDisplay extends Feature implements Hud.Element {
	private final ColorSetting color = add(new ColorSetting("color", "Color", "The number's color.", 0xFF55FF55));

	public FpsDisplay() {
		super("fps", "FPS Display", "Your frames per second as text you can move in Edit HUD.", Category.DISPLAY, false);
	}

	@Override
	public void init() {
		Hud.register(this);
	}

	private String text(boolean sample) {
		return enabled() || sample ? Minecraft.getInstance().getFps() + " FPS" : null;
	}

	@Override
	public String id() {
		return id;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public float defaultX() {
		return .005f;
	}

	@Override
	public float defaultY() {
		return .08f;
	}

	@Override
	public int[] size(boolean sample) {
		String text = text(sample);
		return text == null ? null : new int[]{Minecraft.getInstance().font.width(text) + 2, 10};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		String text = text(sample);
		if (text != null) Draw.text(g, Minecraft.getInstance().font, text, x + 1, y + 1, color.get() | 0xFF000000);
	}
}
