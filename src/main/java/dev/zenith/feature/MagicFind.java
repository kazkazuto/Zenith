package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Your Magic Find as its own piece of the HUD, put anywhere in the HUD editor, instead of on the action bar. */
public final class MagicFind extends Feature implements Hud.Element {
	/** This long without the server saying it and it goes; other messages take its place on the action bar now and then. */
	private static final long STALE = 8_000;

	private static MagicFind instance;
	private String value;
	private long seen;

	public MagicFind() {
		super("magicFind", "Magic Find", "Your Magic Find as text you can move in Edit HUD, taken off the action bar.", Category.DISPLAY, false);
		instance = this;
	}

	@Override
	public void init() {
		Hud.register(this);
	}

	/** Takes what the action bar says; false leaves it there. */
	static boolean take(String value) {
		if (instance == null || !instance.enabled()) return false;
		instance.value = value;
		instance.seen = System.currentTimeMillis();
		return true;
	}

	private String text(boolean sample) {
		if (enabled() && value != null && System.currentTimeMillis() - seen < STALE) return value + "✯ Magic Find";
		return sample ? "180✯ Magic Find" : null;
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
	public boolean centered() {
		return true;
	}

	@Override
	public float defaultX() {
		return .5f;
	}

	@Override
	public float defaultY() {
		// Over the health bar and the mana-used line.
		return 1f - 72f / Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledHeight());
	}

	@Override
	public int[] size(boolean sample) {
		String text = text(sample);
		return text == null ? null : new int[]{Minecraft.getInstance().font.width(text) + 2, 10};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		String text = text(sample);
		if (text != null) Draw.text(g, Minecraft.getInstance().font, text, x + 1, y + 1, 0xFF55FFFF);
	}
}
