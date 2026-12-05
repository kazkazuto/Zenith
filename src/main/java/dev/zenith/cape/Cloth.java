package dev.zenith.cape;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/**
 * Cape cloth as a hanging chain of points, simulated in the world: the top follows your back, the rest swings, trails
 * behind when you run, sways when you turn and settles under gravity. Never inside your body.
 */
final class Cloth {
	private static final int N = 16;
	private static final double STEP = 1.0 / 120.0;

	private static final class Chain {
		final double[][] p = new double[N + 1][3], prev = new double[N + 1][3];
		long last;
		double ax, ay, az;
		double acc;
	}

	private static final Map<Integer, Chain> CHAINS = new HashMap<>();

	private Cloth() {
	}

	/**
	 * Steps this player's cloth and returns its center line in cape model pixels (rows + 1 points), or null when the
	 * cape isn't being drawn in the world (the inventory, a preview).
	 */
	static float[][] step(AvatarRenderState state, Matrix4f m, float lenPx) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		Vec3 cam = mc.gameRenderer.getMainCamera().position();
		Vector3f t = m.transformPosition(new Vector3f());
		double axw = cam.x + t.x, ayw = cam.y + t.y, azw = cam.z + t.z;
		// Only in the world: the top of the cape must be on the player.
		double dx0 = axw - state.x, dy0 = ayw - state.y, dz0 = azw - state.z;
		if (dx0 * dx0 + dy0 * dy0 + dz0 * dz0 > 9) return null;
		Vector3f ex = m.transformDirection(new Vector3f(1, 0, 0)), ey = m.transformDirection(new Vector3f(0, 1, 0)), ez = m.transformDirection(new Vector3f(0, 0, 1));
		double sc = ex.length();
		if (sc < 1e-6) return null;
		double seg = lenPx / 16.0 * sc / N;
		long now = Util.getMillis();
		Chain c = CHAINS.get(state.id);
		boolean fresh = c == null || now - c.last > 1000 || dist2(c.ax, c.ay, c.az, axw, ayw, azw) > 16;
		if (fresh) {
			c = new Chain();
			CHAINS.put(state.id, c);
			// hang straight down along the cape's own down axis
			for (int i = 0; i <= N; i++) {
				double[] q = {axw + ey.x * seg / sc * i, ayw + ey.y * seg / sc * i, azw + ey.z * seg / sc * i};
				c.p[i] = q.clone();
				c.prev[i] = q.clone();
			}
			c.last = now;
		}
		float k = Config.get().capeWave / 100f;
		double dt = Math.min(0.1, (now - c.last) / 1000.0);
		c.last = now;
		c.acc += dt;
		double keep = 0.94 + 0.05 * k; // how much speed each step keeps: more waviness, less damping
		double g = 18.0;
		// the cape's local axes as unit world directions
		double[] X = unit(ex), Y = unit(ey), Z = unit(ez);
		double tAnchorX = c.ax, tAnchorY = c.ay, tAnchorZ = c.az;
		int steps = 0;
		while (c.acc >= STEP && steps < 24) {
			c.acc -= STEP;
			steps++;
			double f = steps / (double) Math.max(1, (int) Math.ceil(dt / STEP));
			double sx = fresh ? axw : tAnchorX + (axw - tAnchorX) * Math.min(1, f);
			double sy = fresh ? ayw : tAnchorY + (ayw - tAnchorY) * Math.min(1, f);
			double sz = fresh ? azw : tAnchorZ + (azw - tAnchorZ) * Math.min(1, f);
			double time = now / 1000.0 + state.id;
			for (int i = 1; i <= N; i++) {
				double[] p = c.p[i], q = c.prev[i];
				double vx = (p[0] - q[0]) * keep, vy = (p[1] - q[1]) * keep, vz = (p[2] - q[2]) * keep;
				q[0] = p[0];
				q[1] = p[1];
				q[2] = p[2];
				// a light breeze across the cloth, stronger the wavier it is, so it's never dead still
				double wind = 1.6 * k * Math.sin(time * 2.1 + i * 0.6) * i / N;
				double gust = 1.2 * k * (0.5 + 0.5 * Math.sin(time * 1.3 + i * 0.4)) * i / N;
				p[0] += vx + (X[0] * wind - Z[0] * gust) * STEP * STEP;
				p[1] += vy - g * STEP * STEP;
				p[2] += vz + (X[2] * wind - Z[2] * gust) * STEP * STEP;
			}
			c.p[0][0] = sx;
			c.p[0][1] = sy;
			c.p[0][2] = sz;
			for (int it = 0; it < 6; it++) {
				for (int i = 0; i < N; i++) {
					double[] a = c.p[i], b = c.p[i + 1];
					double ddx = b[0] - a[0], ddy = b[1] - a[1], ddz = b[2] - a[2];
					double d = Math.sqrt(ddx * ddx + ddy * ddy + ddz * ddz);
					if (d < 1e-9) continue;
					double diff = (d - seg) / d;
					if (i == 0) {
						b[0] -= ddx * diff;
						b[1] -= ddy * diff;
						b[2] -= ddz * diff;
					} else {
						a[0] += ddx * diff * 0.5;
						a[1] += ddy * diff * 0.5;
						a[2] += ddz * diff * 0.5;
						b[0] -= ddx * diff * 0.5;
						b[1] -= ddy * diff * 0.5;
						b[2] -= ddz * diff * 0.5;
					}
				}
				// Stiffness: lower waviness keeps the cloth straighter, like heavier fabric.
				double stiff = 0.12 * (1 - k);
				if (stiff > 0) {
					for (int i = 1; i < N; i++) {
						double[] a = c.p[i - 1], b = c.p[i], d = c.p[i + 1];
						double mx = (a[0] + d[0]) / 2 - b[0], my = (a[1] + d[1]) / 2 - b[1], mz = (a[2] + d[2]) / 2 - b[2];
						b[0] += mx * stiff;
						b[1] += my * stiff;
						b[2] += mz * stiff;
					}
				}
				// Never into the body: points stay on the back side (cape -z) of the top.
				for (int i = 1; i <= N; i++) {
					double[] p = c.p[i];
					double rx = p[0] - sx, ry = p[1] - sy, rz = p[2] - sz;
					double lz = rx * Z[0] + ry * Z[1] + rz * Z[2];
					if (lz > 0) {
						p[0] -= Z[0] * lz;
						p[1] -= Z[1] * lz;
						p[2] -= Z[2] * lz;
					}
					// and not up past the shoulders
					double ly = rx * Y[0] + ry * Y[1] + rz * Y[2];
					if (ly < 0) {
						p[0] -= Y[0] * ly;
						p[1] -= Y[1] * ly;
						p[2] -= Y[2] * ly;
					}
				}
			}
		}
		if (c.acc > STEP * 4) c.acc = 0;
		c.ax = axw;
		c.ay = ayw;
		c.az = azw;
		// Back into the cape's model space, in pixels.
		float[][] out = new float[N + 1][3];
		for (int i = 0; i <= N; i++) {
			double rx = c.p[i][0] - axw, ry = c.p[i][1] - ayw, rz = c.p[i][2] - azw;
			out[i][0] = (float) ((rx * X[0] + ry * X[1] + rz * X[2]) / sc * 16);
			out[i][1] = (float) ((rx * Y[0] + ry * Y[1] + rz * Y[2]) / sc * 16);
			out[i][2] = (float) ((rx * Z[0] + ry * Z[1] + rz * Z[2]) / sc * 16);
		}
		out[0] = new float[]{0, 0, 0};
		if (CHAINS.size() > 64) CHAINS.entrySet().removeIf(e -> now - e.getValue().last > 5000);
		return out;
	}

	private static double[] unit(Vector3f v) {
		double l = v.length();
		return new double[]{v.x / l, v.y / l, v.z / l};
	}

	private static double dist2(double ax, double ay, double az, double bx, double by, double bz) {
		return (ax - bx) * (ax - bx) + (ay - by) * (ay - by) + (az - bz) * (az - bz);
	}
}
