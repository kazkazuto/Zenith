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
	private static final int PAST = 12;
	/** What a crouching back leans, and a little more so nothing shows through, in degrees. */
	private static final float LEAN = 31f;

	/** What's remembered of a player between ticks: how much wind the cape has, and where its wave is. */
	private static final class Sway {
		float phase, lastPhase, airSpeed;
		boolean crouched;
		/** The last few ticks, newest first: the wind in it, the air under it, how far it still leans, and the swish of crouching. */
		final float[] wind = new float[PAST], air = new float[PAST], crouch = new float[PAST], swish = new float[PAST];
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
		double rise = swimming || p.onGround() || p.isPassenger() ? 0 : p.getY() - p.yo;
		boolean crouching = p.isCrouching();
		for (float[] past : new float[][]{s.wind, s.air, s.crouch, s.swish}) System.arraycopy(past, 0, past, 1, PAST - 1);
		s.lastPhase = s.phase;
		// It catches the wind quicker than it drops out of it.
		s.wind[0] += (wind - s.wind[0]) * (wind > s.wind[0] ? 0.18f : 0.12f);
		// Jumping drags it down and falling fills it, on a loose spring: it swings past, and bounces when you land.
		s.airSpeed = (s.airSpeed + (Mth.clamp((float) rise * -2.3f, -0.7f, 1.15f) - s.air[0]) * 0.24f) * 0.74f;
		s.air[0] = Mth.clamp(s.air[0] + s.airSpeed, -0.8f, 1.35f);
		s.crouch[0] += ((crouching ? 1f : 0f) - s.crouch[0]) * 0.3f;
		s.swish[0] = crouching && !s.crouched ? 1f : s.swish[0] * 0.78f;
		s.crouched = crouching;
		// Radians a tick: a slow breeze standing still, a flap while walking, quicker sprinting or in the air.
		s.phase += 0.09f + 0.27f * Math.min(1f, s.wind[0] / 0.68f) + 0.16f * Math.max(0f, s.wind[0] - 0.68f) / 0.32f + 0.22f * Math.min(1f, Math.abs(s.air[0]));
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
		return line(points, all(points, 0), all(points, 0), time * 1.8f, 0f, Config.get().capeWave, all(points, 0));
	}

	/** A cape made of particles on a menu: a light breeze that comes and goes. */
	public static float[][] breeze(int points, double time, int waviness) {
		return line(points, all(points, 0.24f + 0.1f * (float) Math.sin(time * 0.7)), all(points, 0), (float) (time * 3.1 % (Math.PI * 200)), 0f, waviness, all(points, 0));
	}

	/**
	 * The cape's center line for this player in cape model pixels ({@code points} of them, 1 pixel apart), or null when
	 * there's no player to follow (a preview).
	 */
	static float[][] chain(int id, int points) {
		return chain(id, points, Config.get().capeWave, false, false);
	}

	/**
	 * {@code upright} when it's drawn standing up instead of on the body, which leans as you crouch, and {@code crouched}
	 * whether the body is drawn crouching right now: it snaps over in one frame, so the cloth has to be there with it.
	 */
	public static float[][] chain(int id, int points, int wave, boolean upright, boolean crouched) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !(mc.level.getEntity(id) instanceof Player p)) return null;
		long now = Util.getMillis();
		Sway s = SWAYS.computeIfAbsent(id, k -> new Sway());
		s.rendered = now;
		if (s.ticked == 0) step(s, p, now);
		// Between ticks: blend from the last step to this one.
		float delta = Mth.clamp((now - s.ticked) / 50f, 0f, 1f);
		float legs = p.isPassenger() || p.isCrouching() ? 0f : Math.min(1f, p.walkAnimation.speed(delta)) * 1.1f;
		float[] lean = all(points, 0), swish = trailing(s.swish, points, delta, 4f), left = trailing(s.crouch, points, delta, 3f);
		// On the way down it's on your back at once and only swishes outward; on the way up it falls back onto you.
		for (int i = 0; i < points; i++) lean[i] = (upright ? crouched ? LEAN : LEAN * left[i] : 5f * left[i]) + 13f * swish[i] * i / (points - 1);
		return line(points, trailing(s.wind, points, delta, 3f), trailing(s.air, points, delta, 4.5f), Mth.lerp(delta, s.lastPhase, s.phase), legs, wave, lean);
	}

	/** Each point of the line as it was some ticks ago, later the further down it is, so a change runs down the cloth like a wave. */
	private static float[] trailing(float[] past, int points, float delta, float ticks) {
		float[] out = new float[points];
		for (int i = 0; i < points; i++) {
			float at = Math.min(PAST - 1.001f, ticks * i / (points - 1) + 1 - delta);
			out[i] = Mth.lerp(at - (int) at, past[(int) at], past[(int) at + 1]);
		}
		return out;
	}

	private static float[] all(int points, float value) {
		float[] out = new float[points];
		java.util.Arrays.fill(out, value);
		return out;
	}

	/**
	 * @param wind  at each point, 0 standing to 1 sprinting
	 * @param air   at each point, above 0 where falling lifts it and below 0 where a jump drags it down
	 * @param phase where the wave running down the cloth is
	 * @param legs  how far back the legs swing, in radians
	 * @param wave  the waviness setting, 40 being the usual
	 * @param lean  how far the back it hangs on leans at each point, in degrees
	 */
	private static float[][] line(int points, float[] wind, float[] air, float phase, float legs, int wave, float[] lean) {
		float waviness = 0.4f + 0.6f * Math.min(2.5f, wave / 40f), loose = 0.45f + 0.55f * Math.min(1.6f, wave / 40f);
		float[][] out = new float[points][3];
		float down = 0, back = 0;
		for (int i = 1; i < points; i++) {
			float t = i / (float) (points - 1);
			float ripple = (3f + 10f * wind[i] + 11f * Math.min(1f, Math.abs(air[i]))) * waviness;
			// Curving further out toward the hem, with the wave growing as it travels down.
			float angle = (4f + 58f * wind[i]) * (0.72f + 0.4f * t) + ripple * (float) Math.pow(t, 0.8) * Mth.sin(phase - t * 4.6f)
					+ ripple * 0.35f * t * Mth.sin(phase * 1.7f - t * 8.5f + 1.3f)
					// Air from below fills it, the loose hem most of all.
					+ (air[i] > 0 ? 74f : 58f) * air[i] * loose * (0.35f + 0.85f * t);
			// Never forward of the back it hangs on: that would be inside the body.
			angle = (Math.clamp(angle, 0f, 92f) + lean[i]) * Mth.DEG_TO_RAD;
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
