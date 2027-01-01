package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Sounds;
import dev.zenith.setting.BoolSetting;

/** Mutes the sounds wolves make: the server plays each one, so each is dropped as it arrives. */
public final class WolfSounds extends Feature {
	private final BoolSetting hurtOnly = add(new BoolSetting("hurtOnly", "Only hurt and death", "On: growls, barks, howls and steps still play. Off: wolves make no sound at all.", false));

	public WolfSounds() {
		super("wolfSounds", "Mute Wolf Sounds", "Mutes the whimpering when wolves are hit or killed, and everything else they say. For Wolf Slayer in the Ruins.", Category.GENERAL, false);
	}

	@Override
	public void init() {
		Sounds.register((id, x, y, z) -> enabled() && muted(id, hurtOnly.on()));
	}

	/** "minecraft:entity.wolf.hurt", or "minecraft:entity.wolf_puglin.hurt" for a wolf with another voice. */
	public static boolean muted(String id, boolean hurtOnly) {
		if (!id.startsWith("minecraft:entity.wolf.") && !id.startsWith("minecraft:entity.wolf_")) return false;
		return !hurtOnly || id.endsWith(".hurt") || id.endsWith(".death") || id.endsWith(".whine");
	}
}
