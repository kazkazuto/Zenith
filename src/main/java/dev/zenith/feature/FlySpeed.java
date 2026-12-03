package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.Keys;
import dev.zenith.core.Staff;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;

/**
 * Staff only: faster flight while flying normally (creative, or /fly), separate from freecam's own speed. Works
 * like the Fly Speed mod: the game's flying speed is raised on this client while it's active, and put back as it
 * was when it stops. Hold: while the sprint key is held. Toggle: the sprint key switches it on and off mid-flight.
 * Always: whenever you fly.
 */
public final class FlySpeed {
	public enum Mode {HOLD, TOGGLE, ALWAYS}

	private static final float VANILLA = 0.05f;

	private static boolean boosted;
	/** The speed the server gave, to put back afterwards. */
	private static float normal = VANILLA;
	private static boolean toggledOn, sprintWas;

	private FlySpeed() {
	}

	public static boolean boosted() {
		return boosted;
	}

	public static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		boolean sprint = mc.screen == null && Keys.held(mc.options.keySprint);
		if (player == null) {
			boosted = false;
			toggledOn = false;
			sprintWas = sprint;
			return;
		}
		Config c = Config.get();
		Abilities abilities = player.getAbilities();
		boolean can = c.flySpeedEnabled && Staff.is() && abilities.flying && !Freecam.active();
		if (!can) toggledOn = false;
		else if (c.flySpeedMode == Mode.TOGGLE && sprint && !sprintWas) toggledOn = !toggledOn;
		sprintWas = sprint;

		boolean want = can && switch (c.flySpeedMode) {
			case HOLD -> sprint;
			case TOGGLE -> toggledOn;
			case ALWAYS -> true;
		};
		if (want) {
			if (!boosted) normal = abilities.getFlyingSpeed() > 0 ? abilities.getFlyingSpeed() : VANILLA;
			abilities.setFlyingSpeed(Math.min(2f, normal * multiplier()));
			boosted = true;
		} else if (boosted) {
			abilities.setFlyingSpeed(normal);
			boosted = false;
		}
	}

	/** The multiplier set in tenths: 10 is normal speed, 200 is 20 times. */
	public static float multiplier() {
		return Math.clamp(Config.get().flySpeedTenths, 10, 200) / 10f;
	}
}
