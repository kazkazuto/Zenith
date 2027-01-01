package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import net.minecraft.client.Minecraft;

/** Sprints whenever you walk forward, as if the sprint key was held. */
public final class AutoSprint extends Feature {
	private static AutoSprint instance;

	public AutoSprint() {
		super("autoSprint", "Auto Sprint", "Sprints for you whenever you walk forward, without holding the sprint key.", Category.UTILITY, false);
		instance = this;
	}

	@Override
	public void init() {
	}

	/** Whether the game should see the sprint key as held. */
	public static boolean holds() {
		return instance != null && instance.enabled() && Minecraft.getInstance().options.keyUp.isDown();
	}
}
