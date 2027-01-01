package dev.zenith.feature.world;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;

/** Hides the bits that fly off a block while it's mined and when it breaks. */
public final class HideBlockBits extends Feature {
	private static HideBlockBits instance;

	public HideBlockBits() {
		super("hideBlockBits", "Hide Block Break Particles", "Hides the bits that fly off blocks while you mine them and when they break. Mining sounds, drops and every other particle stay. From Eclipse by StylerWKeys.", Category.WORLD, false);
		instance = this;
	}

	@Override
	public void init() {
	}

	public static boolean hides() {
		return instance != null && instance.enabled();
	}
}
