package dev.zenith.feature.world;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;

/** Clears the fog, so the Rift can be seen across. */
public final class NoFog extends Feature {
	private static NoFog instance;

	private final BoolSetting riftOnly = add(new BoolSetting("riftOnly", "Only in the Rift", "Off clears the fog everywhere.", true));

	public NoFog() {
		super("noFog", "No Fog", "Removes the fog in the Rift, or everywhere.", Category.RIFT, false);
		instance = this;
	}

	@Override
	public void init() {
	}

	public static boolean active() {
		return instance != null && instance.enabled() && (!instance.riftOnly.on() || Area.place() == Area.Place.RIFT);
	}
}
