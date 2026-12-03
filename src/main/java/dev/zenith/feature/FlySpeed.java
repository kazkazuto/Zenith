package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.Keys;
import dev.zenith.core.Staff;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.phys.Vec3;

/**
 * Staff only: faster flight while flying normally (creative, or /fly), separate from freecam's own speed.
 * <p>
 * While boosted, your speed is set straight from the keys you hold at the start of every tick, so it's the same
 * speed from the first tick to the last (no slow build-up, no overshoot), and the moment the boost ends you stop
 * dead instead of drifting on. The game's own flying acceleration is turned off meanwhile so it can't add to it.
 * Hold: while the sprint key is held. Toggle: the sprint key switches it on and off. Always: whenever you fly.
 */
public final class FlySpeed {
	public enum Mode {HOLD, TOGGLE, ALWAYS}

	private static final float VANILLA = 0.05f;
	/** Normal creative flying speed, in blocks a tick: about 10.9 blocks a second. */
	private static final double BASE = 0.546;

	private static boolean boosted;
	/** The speed the server gave, to put back afterwards. */
	private static float normal = VANILLA;
	private static boolean toggledOn, sprintWas;

	private FlySpeed() {
	}

	public static boolean boosted() {
		return boosted;
	}

	/** Runs at the start of each client tick, before the player moves. */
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
			boosted = true;
			abilities.setFlyingSpeed(0f);
			player.setDeltaMovement(velocity(mc, player));
		} else if (boosted) {
			boosted = false;
			abilities.setFlyingSpeed(normal);
			// Stop dead: no gliding on once the boost is let go of or switched off.
			player.setDeltaMovement(Vec3.ZERO);
		}
	}

	/** The velocity the held keys ask for, at the boosted speed. */
	private static Vec3 velocity(Minecraft mc, LocalPlayer player) {
		double forward = (held(mc.options.keyUp) ? 1 : 0) - (held(mc.options.keyDown) ? 1 : 0);
		double strafe = (held(mc.options.keyLeft) ? 1 : 0) - (held(mc.options.keyRight) ? 1 : 0);
		double up = (held(mc.options.keyJump) ? 1 : 0) - (held(mc.options.keyShift) ? 1 : 0);
		double len = Math.sqrt(forward * forward + strafe * strafe);
		if (len > 1) {
			forward /= len;
			strafe /= len;
		}
		double speed = BASE * multiplier();
		double rad = Math.toRadians(player.getYRot());
		double sin = Math.sin(rad), cos = Math.cos(rad);
		double x = (strafe * cos - forward * sin) * speed;
		double z = (forward * cos + strafe * sin) * speed;
		return new Vec3(x, up * speed * 0.6, z);
	}

	private static boolean held(net.minecraft.client.KeyMapping key) {
		return Minecraft.getInstance().screen == null && Keys.held(key);
	}

	/** The multiplier set in tenths: 10 is normal speed, 200 is 20 times. */
	public static float multiplier() {
		return Math.clamp(Config.get().flySpeedTenths, 10, 200) / 10f;
	}
}
