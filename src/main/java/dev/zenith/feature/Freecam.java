package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.Keys;
import dev.zenith.ui.Toasts;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * A camera that leaves your body behind and flies on its own, through walls, while you stay put.
 *
 * Nothing you do reaches the world while it's on: movement keys are held up for the player (see
 * KeyMappingMixin), the mouse turns the camera rather than your head (EntityMixin), and every click,
 * use, pick, drop and hand swap is thrown away before the game reads it. The view is drawn as a third
 * person view so your own body shows, or as first person when Show Main Hand is on so your hand and held item
 * show instead; either way the camera is moved and turned to the freecam's spot (CameraMixin).
 */
public final class Freecam {
	private static boolean active;
	private static CameraType before = CameraType.FIRST_PERSON;

	private static Vec3 pos = Vec3.ZERO, prevPos = Vec3.ZERO, velocity = Vec3.ZERO;
	private static float yaw, pitch;

	private Freecam() {
	}

	public static boolean active() {
		return active;
	}

	public static void toggle() {
		if (active) disable();
		else enable();
	}

	public static void enable() {
		Minecraft mc = Minecraft.getInstance();
		if (active || mc.player == null || mc.level == null || !dev.zenith.core.Staff.is()) return;
		active = true;
		pos = prevPos = mc.player.getEyePosition();
		velocity = Vec3.ZERO;
		yaw = mc.player.getYRot();
		pitch = mc.player.getXRot();
		before = mc.options.getCameraType();
		mc.options.setCameraType(view());
		releaseHeldKeys(mc.options);
		Toasts.show("Freecam on", true);
	}

	public static void disable() {
		if (!active) return;
		active = false;
		Minecraft mc = Minecraft.getInstance();
		mc.options.setCameraType(before);
		Toasts.show("Freecam off", false);
	}

	/** Before the game handles this tick's keys: drop every click so none of them acts on the world. */
	public static void startTick(Minecraft mc) {
		if (!active) return;
		if (mc.player == null || mc.level == null) {
			disable();
			return;
		}
		Options o = mc.options;
		for (KeyMapping k : new KeyMapping[]{o.keyAttack, o.keyUse, o.keyPickItem, o.keyDrop, o.keySwapOffhand}) {
			while (k.consumeClick()) {
				// thrown away
			}
		}
	}

	/** Moves the camera one tick, from the physical movement keys. */
	public static void endTick(Minecraft mc) {
		if (!active) return;
		// F5 is ignored while flying: third person shows your body, first person your hand (Show Main Hand).
		if (mc.options.getCameraType() != view()) mc.options.setCameraType(view());

		Options o = mc.options;
		boolean keys = mc.screen == null;
		int forward = keys ? (Keys.held(o.keyUp) ? 1 : 0) - (Keys.held(o.keyDown) ? 1 : 0) : 0;
		int strafe = keys ? (Keys.held(o.keyLeft) ? 1 : 0) - (Keys.held(o.keyRight) ? 1 : 0) : 0;
		int vertical = keys ? (Keys.held(o.keyJump) ? 1 : 0) - (Keys.held(o.keyShift) ? 1 : 0) : 0;

		Config c = Config.get();
		double perTick = c.freecamSpeed / 20.0 * (keys && Keys.held(o.keySprint) ? c.freecamBoost : 1);

		double rad = Math.toRadians(yaw);
		double sin = Math.sin(rad), cos = Math.cos(rad);
		// Minecraft's yaw: 0 faces +Z (south), and forward is (-sin, cos); left is (cos, sin).
		Vec3 flat = new Vec3(-sin * forward + cos * strafe, 0, cos * forward + sin * strafe);
		if (flat.lengthSqr() > 0) flat = flat.normalize();
		Vec3 wanted = new Vec3(flat.x, vertical, flat.z).scale(perTick);

		velocity = c.freecamSmooth ? velocity.lerp(wanted, 0.45) : wanted;
		if (velocity.lengthSqr() < 1e-6) velocity = Vec3.ZERO;
		prevPos = pos;
		pos = pos.add(velocity);
	}

	/** The view freecam draws with: first person shows your hand and held item, third person your body. */
	private static CameraType view() {
		return Config.get().freecamShowHand ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
	}

	/** Mouse movement, the way the game turns the player: 0.15 degrees per unit, pitch kept to straight up or down. */
	public static void turn(double dYaw, double dPitch) {
		yaw += (float) dYaw * 0.15f;
		pitch = Mth.clamp(pitch + (float) dPitch * 0.15f, -90f, 90f);
	}

	public static Vec3 position(float partialTick) {
		return prevPos.lerp(pos, partialTick);
	}

	public static float yaw() {
		return yaw;
	}

	public static float pitch() {
		return pitch;
	}

	/** Keys held for the player while freecam is on. */
	public static boolean blocks(KeyMapping k) {
		if (!active) return false;
		Options o = Minecraft.getInstance().options;
		return k == o.keyUp || k == o.keyDown || k == o.keyLeft || k == o.keyRight || k == o.keyJump
				|| k == o.keyShift || k == o.keySprint || k == o.keyAttack || k == o.keyUse || k == o.keyPickItem;
	}

	/** So a key held as freecam starts (walking forward, say) doesn't keep the player walking. */
	private static void releaseHeldKeys(Options o) {
		for (KeyMapping k : new KeyMapping[]{o.keyUp, o.keyDown, o.keyLeft, o.keyRight, o.keyJump, o.keyShift, o.keySprint, o.keyAttack, o.keyUse}) {
			k.setDown(false);
		}
	}
}
