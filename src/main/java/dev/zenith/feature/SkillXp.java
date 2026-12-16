package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** The "+2,070.88 Combat (100.0%)" line as its own piece of the HUD, put anywhere in the HUD editor. */
public final class SkillXp extends Feature implements Hud.Element {
	/** How long a gain stays up after the server last said it. */
	private static final long SHOWN = 3_000;

	private static SkillXp instance;
	/** A maxed skill says 100% (or MAX) in place of its progress. */
	private static final java.util.regex.Pattern MAXED = java.util.regex.Pattern.compile("\\((?:100(?:\\.0+)?%|MAX(?:ED)?)\\)");
	private final dev.zenith.setting.BoolSetting hideMaxed = add(new dev.zenith.setting.BoolSetting("hideMaxed", "Hide when maxed", "Don't show a gain for a skill that's already maxed.", false));
	private Component said;
	private long seen;

	public SkillXp() {
		super("skillXp", "Skill XP", "The skill XP you're gaining as text you can move in Edit HUD, taken off the action bar.", Category.DISPLAY, false);
		instance = this;
	}

	@Override
	public void init() {
		Hud.register(this);
	}

	/** Takes what the action bar says, in the server's colors; false leaves it there. */
	static boolean take(Component line) {
		if (instance == null || !instance.enabled() || line == null) return false;
		boolean hide = instance.hideMaxed.on() && MAXED.matcher(line.getString()).find();
		instance.said = hide ? null : line;
		instance.seen = System.currentTimeMillis();
		return true;
	}

	private Component text(boolean sample) {
		if (enabled() && said != null && System.currentTimeMillis() - seen < SHOWN) return said;
		return sample ? Component.literal("§3+2,070.88 Combat (100.0%)") : null;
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
		return .5f;
	}

	@Override
	public float defaultY() {
		return 1f - 84f / Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledHeight());
	}

	@Override
	public boolean centered() {
		return true;
	}

	@Override
	public int[] size(boolean sample) {
		Component text = text(sample);
		return text == null ? null : new int[]{Minecraft.getInstance().font.width(text) + 2, 10};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		Component text = text(sample);
		if (text != null) g.text(Minecraft.getInstance().font, text, x + 1, y + 1, 0xFF55FFFF);
	}
}
