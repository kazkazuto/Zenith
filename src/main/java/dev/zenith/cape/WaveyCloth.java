package dev.zenith.cape;

import dev.zenith.Config;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * How the cape cloth moves. It hangs with a slight sway while you stand, lifts into the wind as you walk, lifts further
 * and ripples faster as you sprint, and settles back onto you when you stop or swim. The shape is built as a line down
 * the cloth in the body's own frame, so it follows your back when you crouch, and it is kept out of your back and legs.
 */
public final class WaveyCloth {
	/** What's remembered of a player between ticks: how much wind the cape has, and where its wave is. */
	private static final class Sway {
		float wind, lastWind, phase, lastPhase, fall, lastFall, crouch, lastCrouch;
		long rendered, ticked;
	}

	private static final Map<Integer, Sway> SWAYS = new HashMap<>();

	private WaveyCloth() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(WaveyCloth::tick);
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null) {
			SWAYS.clear();
			return;
		}
		long now = Util.getMillis();
		SWAYS.entrySet().removeIf(e -> now - e.getValue().rendered > 3000);
		for (Map.Entry<Integer, Sway> e : SWAYS.entrySet()) {
			Entity entity = mc.level.getEntity(e.getKey());
			if (entity instanceof Player p) step(e.getValue(), p, now);
		}
	}

	private static void step(Sway s, Player p, long now) {
		boolean swimming = p.isSwimming() || p.isVisuallySwimming() || p.isUnderWater();
		double moved = Math.hypot(p.getX() - p.xo, p.getZ() - p.zo);
		// How much wind is in it: none standing or swimming, most of the way walking, all of it sprinting.
		float wind = swimming || moved < 0.02 ? 0f : p.isCrouching() ? 0.3f : p.isSprinting() ? 1f : 0.68f;
		float fall = swimming || p.onGround() ? 0f : Mth.clamp((float) (p.yo - p.getY()) * 1.6f, 0f, 1f);
		s.lastWind = s.wind;
		s.lastPhase = s.phase;
		s.lastFall = s.fall;
		s.lastCrouch = s.crouch;
		// It catches the wind quicker than it drops out of it.
		s.wind += (wind - s.wind) * (wind > s.wind ? 0.18f : 0.12f);
		s.fall += (fall - s.fall) * 0.2f;
		s.crouch += ((p.isCrouching() ? 1f : 0f) - s.crouch) * 0.35f;
		// Radians a tick: a slow breeze standing still, a flap while walking, quicker sprinting.
		s.phase += 0.09f + 0.27f * Math.min(1f, s.wind / 0.68f) + 0.16f * Math.max(0f, s.wind - 0.68f) / 0.32f;
		s.ticked = now;
	}

	/** A straight-hanging center line, tipped back a little, for the still preview. */
	static float[][] previewStill(int points) {
		float[][] out = new float[points][3];
		double a = Math.toRadians(8);
		for (int i = 1; i < points; i++) {
			out[i][1] = i * (float) Math.cos(a);
			out[i][2] = -i * (float) Math.sin(a);
		}
		return out;
	}

	/** The idle sway, for the menu's preview, which has no real player to follow. */
	static float[][] previewChain(int points, float time) {
		return line(points, 0f, time * 1.8f, 0f, 0f, 0f);
	}

	/**
	 * The cape's center line for this player in cape model pixels ({@code points} of them, 1 pixel apart), or null when
	 * there's no player to follow (a preview).
	 */
	static float[][] chain(int id, int points) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !(mc.level.getEntity(id) instanceof Player p)) return null;
		long now = Util.getMillis();
		Sway s = SWAYS.computeIfAbsent(id, k -> new Sway());
		s.rendered = now;
		if (s.ticked == 0) step(s, p, now);
		// Between ticks: blend from the last step to this one.
		float delta = Mth.clamp((now - s.ticked) / 50f, 0f, 1f);
		float legs = p.isPassenger() || p.isCrouching() ? 0f : Math.min(1f, p.walkAnimation.speed(delta)) * 1.1f;
		return line(points, Mth.lerp(delta, s.lastWind, s.wind), Mth.lerp(delta, s.lastPhase, s.phase),
				Mth.lerp(delta, s.lastFall, s.fall), Mth.lerp(delta, s.lastCrouch, s.crouch), legs);
	}

	/**
	 * @param wind   0 standing to 1 sprinting
	 * @param phase  where the wave running down the cloth is
	 * @param fall   0 to 1, falling lifts it
	 * @param crouch 0 to 1
	 * @param legs   how far back the legs swing, in radians
	 */
	private static float[][] line(int points, float wind, float phase, float fall, float crouch, float legs) {
		float waviness = 0.4f + 0.6f * Math.min(2.5f, Config.get().capeWave / 40f);
		float lift = 4f + 58f * wind + 40f * fall + 5f * crouch;
		float ripple = (3f + 10f * wind) * waviness;
		float[][] out = new float[points][3];
		float down = 0, back = 0;
		for (int i = 1; i < points; i++) {
			float t = i / (float) (points - 1);
			// Curving further out toward the hem, with the wave growing as it travels down.
			float angle = lift * (0.72f + 0.4f * t) + ripple * (float) Math.pow(t, 0.8) * Mth.sin(phase - t * 4.6f)
					+ ripple * 0.35f * t * Mth.sin(phase * 1.7f - t * 8.5f + 1.3f);
			// Never forward of straight down: that would be inside the body.
			angle = Math.clamp(angle, 0f, 105f) * Mth.DEG_TO_RAD;
			down += Mth.cos(angle);
			back += Mth.sin(angle);
			// Below the hips (12 pixels down) the swinging legs reach back too.
			if (down > 12f) back = Math.max(back, (down - 12f) * Mth.sin(legs));
			out[i][1] = down;
			out[i][2] = -back;
		}
		return out;
	}
}
