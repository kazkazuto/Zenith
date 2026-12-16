package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.Zenith;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;

/**
 * Freelook (the 360 perspective): while its key is held (or toggled on), the mouse swings the camera around you
 * instead of turning you, so you can look behind or around yourself while still walking where you were facing. The
 * view goes to third person while it's on, unless set to stay in first person, and goes back to how it was after.
 */
public final class Freelook {
	private static boolean active;
	private static float yaw, pitch;
	private static CameraType before;
	private static boolean wasDown;

	private Freelook() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			Config c = Config.get();
			boolean down = c.freelook && mc.player != null && mc.screen == null && Zenith.FREELOOK_KEY.isDown();
			if (c.freelookHold) {
				if (down && !active) start(mc);
				else if (!down && active && mc.screen == null) stop(mc);
			} else if (down && !wasDown) {
				if (active) stop(mc);
				else start(mc);
			}
			wasDown = down;
			if (active && (mc.player == null || !c.freelook || dev.zenith.api.Ext.freecam())) stop(mc);
		});
	}

	private static void start(Minecraft mc) {
		if (mc.player == null || dev.zenith.api.Ext.freecam()) return;
		active = true;
		yaw = mc.player.getYRot();
		pitch = mc.player.getXRot();
		before = mc.options.getCameraType();
		if (Config.get().freelookThirdPerson && before.isFirstPerson()) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
	}

	private static void stop(Minecraft mc) {
		active = false;
		if (before != null) mc.options.setCameraType(before);
		before = null;
	}

	public static boolean active() {
		return active;
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}

	/** The mouse moved: swing the camera, not you. Same feel as turning normally. */
	public static void turn(double yRot, double xRot) {
		yaw += (float) yRot * 0.15f;
		pitch = Mth.clamp(pitch + (float) xRot * 0.15f, -90f, 90f);
	}
}
