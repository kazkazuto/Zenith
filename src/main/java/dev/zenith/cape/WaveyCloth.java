package dev.zenith.cape;

import dev.zenith.Config;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.ClientAvatarEntity;
import net.minecraft.client.entity.ClientAvatarState;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.Map;

/**
 * Cape cloth that moves like the Wavey Capes mod: a chain of 1-pixel links simulated each game tick in the player's
 * own frame (back and down only, no sideways sway), dragged by the player's movement and pulled by gravity. It has no
 * momentum, so it trails and settles smoothly instead of bouncing, and it limits how sharply links can bend so it never
 * folds over itself.
 * <p>
 * The simulation is adapted from Wavey Capes (StickSimulation / CapeSimulation and CapeHolder.simulate), itself a port
 * of Sebastian Lague's rope simulation.
 * <pre>
 * Wavey Capes - Copyright (c) tr7zw, 2021 - tr7zw Protective License.
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software (in source or binary
 * form) and associated documentation files (the "Software"), to use, modify and compile the Software, subject to the
 * following conditions: The Software may not be used to get a) a commercial advantage, or b) monetary compensation.
 * The above copyright notice and this permission notice shall be included in all copies or substantial portions of
 * the Software. THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND.
 * </pre>
 */
public final class WaveyCloth {
	private static final float MAX_BEND = 5;
	private static final int ITERATIONS = 3;

	private static final class Sim {
		float[] x = new float[0], y = new float[0], px = new float[0], py = new float[0];
		boolean sneaking, dirty = true;
		long rendered, ticked;
		double lastY;
		boolean hasLastY;

		boolean init(int parts) {
			if (x.length == parts) return false;
			x = new float[parts];
			y = new float[parts];
			px = new float[parts];
			py = new float[parts];
			for (int i = 0; i < parts; i++) y[i] = py[i] = -i;
			return true;
		}

		void move(float dx, float dy) {
			px[0] = x[0];
			py[0] = y[0];
			x[0] += dx;
			y[0] += dy;
		}

		void simulate(float gravity) {
			// gravity, at the game's fixed tick rate
			float fall = gravity * (50f / 1000f);
			for (int i = 1; i < x.length; i++) {
				px[i] = x[i];
				py[i] = y[i];
				y[i] -= fall;
			}
			// never into the body
			for (int i = 1; i < x.length; i++) if (x[i] - x[0] > 0) x[i] = x[0];
			preventHardBends();
			for (int it = 0; it < ITERATIONS; it++) {
				for (int a = x.length - 2; a >= 0; a--) separate(a, a + 1);
			}
			// fixed link length: no stretching like a spring
			for (int a = 0; a < x.length - 1; a++) {
				float[] d = dir(a, a + 1);
				x[a + 1] = x[a] - d[0];
				y[a + 1] = y[a] - d[1];
			}
		}

		private void preventHardBends() {
			for (int i = x.length - 2; i >= 1; i--) {
				double angle = Math.atan2(y[i + 1] - y[i], x[i + 1] - x[i]) - Math.atan2(y[i - 1] - y[i], x[i - 1] - x[i]);
				angle *= 57.2958;
				if (angle > 360) angle -= 360;
				if (angle < -360) angle += 360;
				double abs = Math.abs(angle);
				if (abs < 180 - MAX_BEND) replace(i, angle, 180 - MAX_BEND + 1);
				if (abs > 180 + MAX_BEND) replace(i, angle, 180 + MAX_BEND - 1);
			}
		}

		private void replace(int i, double angle, double target) {
			double theta = target / 57.2958;
			float bx = x[i - 1] - x[i], by = y[i - 1] - y[i];
			if (angle < 0) theta *= -1;
			double cs = Math.cos(theta), sn = Math.sin(theta);
			x[i + 1] = (float) (bx * cs - by * sn + x[i]);
			y[i + 1] = (float) (bx * sn + by * cs + y[i]);
		}

		private float[] dir(int a, int b) {
			float dx = x[a] - x[b], dy = y[a] - y[b];
			float f = Mth.sqrt(dx * dx + dy * dy);
			return f < 1e-4f ? new float[]{0, 0} : new float[]{dx / f, dy / f};
		}

		private void separate(int a, int b) {
			float[] d = dir(a, b);
			float cx = (x[a] + x[b]) / 2, cy = (y[a] + y[b]) / 2;
			if (a != 0) {
				x[a] = cx + d[0] / 2;
				y[a] = cy + d[1] / 2;
			}
			x[b] = cx - d[0] / 2;
			y[b] = cy - d[1] / 2;
		}
	}

	private static final Map<Integer, Sim> SIMS = new HashMap<>();

	private WaveyCloth() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(WaveyCloth::tick);
	}

	/** Gravity from the Waviness setting: lower is floatier and wavier (Wavey Capes' default is 25). */
	private static float gravity() {
		return 34f - 19f * Config.get().capeWave / 100f;
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null) {
			SIMS.clear();
			return;
		}
		long now = Util.getMillis();
		SIMS.entrySet().removeIf(e -> now - e.getValue().rendered > 3000);
		for (Map.Entry<Integer, Sim> e : SIMS.entrySet()) {
			Entity ent = mc.level.getEntity(e.getKey());
			if (!(ent instanceof Player p) || !(ent instanceof ClientAvatarEntity av)) continue;
			Sim s = e.getValue();
			if (s.dirty) {
				s.dirty = false;
				s.move(1f, 1f);
				for (int i = 0; i < 5; i++) step(s, p, av.avatarState());
			}
			step(s, p, av.avatarState());
			s.ticked = now;
		}
	}

	private static void step(Sim s, Player p, ClientAvatarState st) {
		double d = st.getInterpolatedCloakX(1f) - p.getX();
		double m = st.getInterpolatedCloakZ(1f) - p.getZ();
		float n = p.yBodyRot;
		double o = Mth.sin(n * 0.017453292f), q = -Mth.cos(n * 0.017453292f);
		float heightMul = 6;
		if (p.isUnderWater()) heightMul *= 2;
		double fallHack = Mth.clamp((p.yo - p.getY()) * 10, 0, 1);
		boolean crouch = p.isCrouching();
		double changeX = d * o + m * q + fallHack + (crouch && !s.sneaking ? 3 : 0);
		double changeY = (p.getY() - p.yo) * heightMul + (crouch && !s.sneaking ? 1 : 0);
		s.sneaking = crouch;
		s.move((float) changeX, (float) changeY);
		s.simulate(p.isUnderWater() ? gravity() / 10f : gravity());
	}

	/**
	 * A calm made-up center line for the menu's preview, which has no real player to simulate: the cape hangs a little
	 * back and a slow, smooth wave runs down it, so you see how the cloth moves without any jitter.
	 */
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

	static float[][] previewChain(int points, float time) {
		float[][] out = new float[points][3];
		float y = 0, z = 0;
		float wave = Config.get().capeWave / 100f;
		for (int i = 1; i < points; i++) {
			float t = i / (float) (points - 1);
			double angle = Math.toRadians(10 + 4 * Math.sin(time * 1.1))
					+ Math.toRadians(6 + 10 * wave) * t * Math.sin(time * 2.0 - t * 3.2);
			angle = Math.max(0, angle);
			y += (float) Math.cos(angle);
			z -= (float) Math.sin(angle);
			out[i][1] = y;
			out[i][2] = z;
		}
		return out;
	}

	/**
	 * The cape's center line for this player in cape model pixels ({@code points} of them, 1 pixel apart), or null when
	 * there's no player to simulate (a preview).
	 */
	static float[][] chain(int id, int points) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !(mc.level.getEntity(id) instanceof ClientAvatarEntity)) return null;
		long now = Util.getMillis();
		Sim s = SIMS.computeIfAbsent(id, k -> new Sim());
		s.rendered = now;
		if (s.init(points)) s.dirty = true;
		// between ticks: blend from the last step to this one
		float delta = Mth.clamp((now - s.ticked) / 50f, 0f, 1f);
		float fx = Mth.lerp(delta, s.px[0], s.x[0]), fy = Mth.lerp(delta, s.py[0], s.y[0]);
		float[][] out = new float[points][3];
		for (int i = 0; i < points; i++) {
			float cx = Mth.lerp(delta, s.px[i], s.x[i]) - fx;
			float cy = Mth.lerp(delta, s.py[i], s.y[i]) - fy;
			if (cx > 0) cx = 0;
			// sim x is toward the front (minus = behind); the cape's model -z is the outside (behind)
			out[i][0] = 0;
			out[i][1] = -cy;
			out[i][2] = cx;
		}
		return out;
	}
}
