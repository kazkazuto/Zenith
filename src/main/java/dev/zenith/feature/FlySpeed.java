package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.Keys;
import dev.zenith.core.Staff;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;

/**
 * Staff only: faster flight while flying normally (creative, or /fly), separate from freecam's own speed.
 * <p>
 * This is the Flyspeed mod's controller, carried over as it was written (its author asked for it to live on
 * here): the boost multiplies the game's own flying speed and nothing else. Your velocity is never set by hand,
 * so acceleration, drag and gliding to a stop are all the game's own.
 * Hold: while the sprint key is held. Toggle: the sprint key switches it on and off. Always: whenever you fly.
 */
public final class FlySpeed {
	public enum Mode {HOLD, TOGGLE, ALWAYS}

	private static final float DEFAULT_FLY_SPEED = 0.05f;
	private static final float MAX_FLY_SPEED = 2.0f;
	private static final float MIN_MULTIPLIER = 1.0f;

	private static float normalFlySpeed = DEFAULT_FLY_SPEED;
	private static boolean boosted, sprintWasDown, toggleActive, restoreSprintState;

	private FlySpeed() {
	}

	public static boolean boosted() {
		return boosted;
	}

	/** Runs at the end of each client tick, as the mod's own does. */
	public static void tick(Minecraft mc) {
		boolean sprintDown = Keys.held(mc.options.keySprint);
		LocalPlayer player = mc.player;
		if (player == null) {
			boosted = false;
			normalFlySpeed = DEFAULT_FLY_SPEED;
			sprintWasDown = sprintDown;
			toggleActive = false;
			restoreSprintState = false;
			return;
		}
		Config c = Config.get();
		Abilities abilities = player.getAbilities();
		boolean canBoost = c.flySpeedEnabled && Staff.is() && abilities.flying && !Freecam.active();
		float multiplier = multiplier();
		switch (c.flySpeedMode) {
			case HOLD -> toggleActive = false;
			case TOGGLE -> {
				if (canBoost && mc.screen == null && sprintDown && !sprintWasDown) toggleActive = !toggleActive;
			}
			default -> {
			}
		}
		if (!canBoost) toggleActive = false;

		boolean requested = switch (c.flySpeedMode) {
			case HOLD -> sprintDown;
			case TOGGLE -> toggleActive;
			case ALWAYS -> true;
		};
		boolean shouldBoost = canBoost && requested && multiplier > MIN_MULTIPLIER;

		if (!shouldBoost) {
			if (boosted) {
				abilities.setFlyingSpeed(normalFlySpeed);
				boosted = false;
				if (restoreSprintState && !player.isSprinting()) player.setSprinting(true);
				restoreSprintState = false;
			} else {
				normalFlySpeed = abilities.getFlyingSpeed();
			}
			sprintWasDown = sprintDown;
			return;
		}

		if (!boosted) {
			normalFlySpeed = abilities.getFlyingSpeed();
			restoreSprintState = player.isSprinting();
		}
		float boostedSpeed = Math.min(MAX_FLY_SPEED, normalFlySpeed * multiplier);
		if (Math.abs(abilities.getFlyingSpeed() - boostedSpeed) > 0.0001f) abilities.setFlyingSpeed(boostedSpeed);
		boosted = true;
		if (restoreSprintState && !player.isSprinting()) player.setSprinting(true);
		sprintWasDown = sprintDown;
	}

	/** The multiplier set in tenths: 10 is normal speed, 200 is 20 times. */
	public static float multiplier() {
		return Math.clamp(Config.get().flySpeedTenths, 10, 200) / 10f;
	}
}
