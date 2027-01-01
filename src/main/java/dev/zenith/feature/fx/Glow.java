package dev.zenith.feature.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zenith.Config;
import dev.zenith.feature.fx.GlowAtlas.Shape;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.awt.Color;
import java.util.Arrays;

/**
 * One cosmetic's picture for one frame: solid faces, smooth ribbons of light and glowing sprites, gathered in blocks to
 * the wearer's right, up from their feet and ahead of them. Everything flat turns to face whoever is looking.
 */
public final class Glow {
	/** A place on a path: {@code s} runs from 0 to 1. */
	public interface Path {
		double[] at(double s);
	}

	public interface Tint {
		int at(double s);
	}

	public interface Width {
		double at(double s);
	}

	private static final int STRIDE = 5;
	private static final double LX = 0.35, LY = 0.8, LZ = 0.48;

	private final Config.Fx fx;
	/** Seconds since some moment, at the wearer's chosen speed; and at normal speed, for the rainbow. */
	public final double t;
	private final double real;
	/** Fewer pieces for someone far away. */
	private final double detail;

	private float[] verts = new float[4 * STRIDE * 256];
	private int[] colors = new int[4 * 256];
	private int quads;

	// Who's looking: from a place (in the world) or along a direction (in a menu).
	private final Vector3f right, up, eye;
	private final boolean flat;
	// Size and height settings.
	private double cx, cy, cz, across = 1, tall = 1, lift;

	public Glow(Config.Fx fx, double time, double detail, Vector3f right, Vector3f up, Vector3f eye, boolean flat) {
		this.fx = fx;
		this.real = time;
		this.t = time * fx.speed / 100.0;
		this.detail = detail;
		this.right = right;
		this.up = up;
		this.eye = eye;
		this.flat = flat;
	}

	void scale(double x, double y, double z, double across, double tall, double lift) {
		cx = x;
		cy = y;
		cz = z;
		this.across = across;
		this.tall = tall;
		this.lift = lift;
	}

	/** How far a cape hangs out behind, in degrees, and how far it's swept sideways: more the faster the wearer goes. */
	public double sway = 12, sweep;
	/** Whether the wearer is drawn crouching, their back lower and leaning. */
	public boolean crouched;
	/** The line a wavy cape hangs along, {across, down, ahead} in steps of 1, or null for one that only swings. */
	public float[][] cloth;
	/** How much soft light the lines drawn next have round them, 1 being the usual. */
	public double halo = 1;
	/** Brings what's drawn next this much closer to whoever is looking, which looks the same but lies on top. */
	public double near;

	public interface Surface {
		double[] at(double u, double v);
	}

	/** {@code light} runs from about -1 (turned away from the light) to 1. */
	public interface SurfaceTint {
		int at(double u, double v, double light);
	}

	/** A flowing sheet: {@code u} runs -1 to 1 across it and {@code v} 0 to 1 down it. Lit from behind the wearer, where it's seen. */
	public void cloth(int across, int down, Surface surface, SurfaceTint tint) {
		int nu = pieces(across), nv = pieces(down);
		double[][][] p = new double[nu + 1][nv + 1][];
		int[][] k = new int[nu + 1][nv + 1];
		for (int i = 0; i <= nu; i++) for (int j = 0; j <= nv; j++) p[i][j] = surface.at(i * 2.0 / nu - 1, (double) j / nv);
		for (int i = 0; i <= nu; i++) for (int j = 0; j <= nv; j++) {
			double[] a = p[Math.max(0, i - 1)][j], b = p[Math.min(nu, i + 1)][j], c = p[i][Math.max(0, j - 1)], d = p[i][Math.min(nv, j + 1)];
			double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = d[0] - c[0], vy = d[1] - c[1], vz = d[2] - c[2];
			double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx, l = Math.sqrt(nx * nx + ny * ny + nz * nz);
			double light = l < 1e-9 ? 0 : (nx * 0.45 + ny * 0.5 - nz * 0.74) / l;
			k[i][j] = tint.at(i * 2.0 / nu - 1, (double) j / nv, nz > 0 ? -light : light);
		}
		for (int i = 0; i < nu; i++) for (int j = 0; j < nv; j++)
			face(p[i][j], p[i][j + 1], p[i + 1][j + 1], p[i + 1][j], k[i][j], k[i][j + 1], k[i + 1][j + 1], k[i + 1][j]);
	}

	/** {@code around} is the way round the tube, 0 to 1 from its top; the normal is for {@link #soft}. */
	public interface TubeTint {
		int at(double s, double around, double nx, double ny, double nz);
	}

	/** A solid round tube along a path, as thick as you like along the way: horns, bones, a dragon. */
	public void tube(int n, int sides, Path path, Width radius, TubeTint tint) {
		n = pieces(n);
		sides = Math.max(5, (int) Math.round(sides * Math.max(0.7, detail)));
		double[][] last = null;
		int[] lastColor = null;
		for (int i = 0; i <= n; i++) {
			double s = (double) i / n, e = 0.5 / n;
			double[] p = path.at(s), a = path.at(Math.max(0, s - e)), b = path.at(Math.min(1, s + e));
			double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], l = Math.max(1e-9, Math.sqrt(dx * dx + dy * dy + dz * dz));
			dx /= l;
			dy /= l;
			dz /= l;
			// Its top is wherever is most upward, or ahead where it runs straight up.
			double ux = -dy * dx, uy = 1 - dy * dy, uz = -dy * dz, m = Math.sqrt(ux * ux + uy * uy + uz * uz);
			if (m < 0.2) {
				ux = -dz * dx;
				uy = -dz * dy;
				uz = 1 - dz * dz;
				m = Math.sqrt(ux * ux + uy * uy + uz * uz);
			}
			ux /= m;
			uy /= m;
			uz /= m;
			double rx = uy * dz - uz * dy, ry = uz * dx - ux * dz, rz = ux * dy - uy * dx, r = radius.at(s);
			double[][] ring = new double[sides + 1][];
			int[] color = new int[sides + 1];
			for (int k = 0; k <= sides; k++) {
				double q = Math.PI * 2 * k / sides, c = Math.cos(q), w = Math.sin(q);
				double nx = ux * c + rx * w, ny = uy * c + ry * w, nz = uz * c + rz * w;
				ring[k] = new double[]{p[0] + nx * r, p[1] + ny * r, p[2] + nz * r};
				color[k] = tint.at(s, (double) k / sides, nx, ny, nz);
			}
			if (last != null) for (int k = 0; k < sides; k++) face(last[k], ring[k], ring[k + 1], last[k + 1], lastColor[k], color[k], color[k + 1], lastColor[k + 1]);
			last = ring;
			lastColor = color;
		}
	}

	public int count() {
		return quads;
	}

	public int pieces(int n) {
		return Math.max(3, (int) Math.round(n * detail));
	}

	/** The Size setting, 1 being as it comes. */
	double size() {
		return fx.size / 100.0;
	}

	/** Which way round to stand to face whoever is looking, in radians from the wearer's right. */
	double facing() {
		return Math.atan2(eye.z, eye.x);
	}

	/** On a menu: whether {@link #eye} points at whoever is looking, not away from them. */
	boolean toward;

	/** Where in the rainbow this one starts, 0 to 1. */
	public double hue;

	/** How many loose sparkles to draw, after the Sparkles setting. */
	public int sparkles(int n) {
		return (int) Math.round(n * fx.sparkles / 100.0 * Math.max(0.5, detail));
	}

	// ------------------------------------------------------------------ color

	private int side(boolean second, double phase) {
		if (second ? fx.rainbow2 : fx.rainbow)
			return Color.HSBtoRGB((float) (hue + real * 0.12 + phase * 0.35 + (second ? 0.5 : 0)), 0.72f, 1f) & 0xFFFFFF;
		return second ? fx.color2 : fx.color;
	}

	/** Between the first color (0) and the second (1), with this much light or, below 0, shade. */
	public int c(double mix, double alpha, double white) {
		mix = Math.clamp(mix, 0, 1);
		int a = side(false, mix), b = side(true, mix), out = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			double v = (a >> shift & 255) * (1 - mix) + (b >> shift & 255) * mix;
			v = white >= 0 ? v + (255 - v) * Math.min(1, white) : v * (1 + Math.max(-1, white));
			out |= (int) Math.round(v) << shift;
		}
		return (int) Math.round(Math.clamp(alpha, 0, 1) * fx.opacity / 100.0 * 255) << 24 | out;
	}

	/** A color of its own instead of the wearer's two. */
	public int own(int rgb, double alpha, double white) {
		int out = 0;
		for (int shift = 0; shift <= 16; shift += 8) {
			double v = rgb >> shift & 255;
			v = white >= 0 ? v + (255 - v) * Math.min(1, white) : v * (1 + Math.max(-1, white));
			out |= (int) Math.round(v) << shift;
		}
		return (int) Math.round(Math.clamp(alpha, 0, 1) * fx.opacity / 100.0 * 255) << 24 | out;
	}

	/** Whether something here facing this way has its back to the viewer. */
	public boolean away(double[] p, double nx, double ny, double nz) {
		return flat ? nx * eye.x + ny * eye.y + nz * eye.z < 0 : nx * (eye.x - p[0]) + ny * (eye.y - p[1]) + nz * (eye.z - p[2]) < 0;
	}

	public int c(double mix, double alpha) {
		return c(mix, alpha, 0);
	}

	/** The color of a solid face turned this way: lit from above, with a glint. */
	public int lit(double mix, double alpha, double nx, double ny, double nz) {
		double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (l < 1e-9) return c(mix, alpha);
		double d = Math.abs((nx * LX + ny * LY + nz * LZ) / l);
		return c(mix, alpha, d < 0.55 ? (d - 0.55) * 0.75 : Math.pow((d - 0.55) / 0.45, 2.2) * 0.6);
	}

	static int fade(int argb, double by) {
		return (int) Math.round((argb >>> 24) * Math.clamp(by, 0, 1)) << 24 | argb & 0xFFFFFF;
	}

	private double glow() {
		return fx.glow / 100.0;
	}

	// ------------------------------------------------------------------ drawing

	private double[] set(double x, double y, double z) {
		return new double[]{cx + (x - cx) * across, cy + (y - cy) * tall + lift, cz + (z - cz) * across};
	}

	private void vertex(double x, double y, double z, float u, float v, int color) {
		int i = vertices++ * STRIDE;
		if (i + STRIDE > verts.length) {
			verts = Arrays.copyOf(verts, verts.length * 2);
			colors = Arrays.copyOf(colors, colors.length * 2);
		}
		if (near != 0) {
			double dx = flat ? eye.x : eye.x - x, dy = flat ? eye.y : eye.y - y, dz = flat ? eye.z : eye.z - z, l = Math.max(1e-6, Math.sqrt(dx * dx + dy * dy + dz * dz)), by = flat ? near : Math.min(near, l * 0.3);
			x += dx / l * by;
			y += dy / l * by;
			z += dz / l * by;
		}
		verts[i] = (float) x;
		verts[i + 1] = (float) y;
		verts[i + 2] = (float) z;
		verts[i + 3] = u;
		verts[i + 4] = v;
		colors[vertices - 1] = color;
		quads = vertices / 4;
	}

	private int vertices;

	/** Makes room for about this many faces at once, rather than growing bit by bit. */
	void room(int faces) {
		if (faces * 4 <= colors.length) return;
		int corners = (faces + faces / 16 + 4) * 4;
		verts = new float[corners * STRIDE];
		colors = new int[corners];
	}

	/** A solid four-cornered face, each corner with its own color. */
	public void face(double[] a, double[] b, double[] c, double[] d, int ca, int cb, int cc, int cd) {
		if ((ca | cb | cc | cd) >>> 24 == 0) return;
		float u = GlowAtlas.u(Shape.SOLID, 0), v = GlowAtlas.v(Shape.SOLID, 0);
		double[][] p = {a, b, c, d};
		int[] k = {ca, cb, cc, cd};
		for (int i = 0; i < 4; i++) {
			double[] q = set(p[i][0], p[i][1], p[i][2]);
			vertex(q[0], q[1], q[2], u, v, k[i]);
		}
	}

	/** A face in one color, shaded by which way it points. */
	public void solid(double[] a, double[] b, double[] c, double[] d, double mix, double alpha) {
		double ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2], vx = d[0] - b[0], vy = d[1] - b[1], vz = d[2] - b[2];
		int k = lit(mix, alpha, uy * vz - uz * vy, uz * vx - ux * vz, ux * vy - uy * vx);
		face(a, b, c, d, k, k, k, k);
	}

	/** A sprite facing the viewer, {@code size} blocks across, turned by {@code turn}. */
	public void dot(Shape s, double x, double y, double z, double size, int color, double turn) {
		if (color >>> 24 == 0 || size <= 0) return;
		double[] p = set(x, y, z);
		double h = size * across / 2, c = Math.cos(turn) * h, n = Math.sin(turn) * h;
		double ax = right.x * c + up.x * n, ay = right.y * c + up.y * n, az = right.z * c + up.z * n;
		double bx = up.x * c - right.x * n, by = up.y * c - right.y * n, bz = up.z * c - right.z * n;
		sprite(s, p, ax, ay, az, bx, by, bz, color);
	}

	public void dot(Shape s, double x, double y, double z, double size, int color) {
		dot(s, x, y, z, size, color, 0);
	}

	/** Soft light on its own, which the Glow setting makes stronger or takes away. */
	public void shine(double x, double y, double z, double size, int color) {
		dot(Shape.GLOW, x, y, z, size, fade(color, glow()));
	}

	/** A sprite lying in a plane of its own: the two directions reach from its middle to its right and top edges. */
	public void plane(Shape s, double x, double y, double z, double ax, double ay, double az, double bx, double by, double bz, int color) {
		sprite(s, set(x, y, z), ax * across, ay * across, az * across, bx * across, by * across, bz * across, color);
	}

	/** A sprite standing on a direction (its top points that way), turned about it to face the viewer. */
	public void along(Shape s, double x, double y, double z, double dx, double dy, double dz, double length, double width, int color) {
		double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (l < 1e-9) return;
		double[] p = set(x, y, z), q = side(p, dx / l, dy / l, dz / l);
		double h = length * across / 2 / l, w = width * across / 2;
		sprite(s, p, q[0] * w, q[1] * w, q[2] * w, dx * h, dy * h, dz * h, color);
	}

	private void sprite(Shape s, double[] p, double ax, double ay, double az, double bx, double by, double bz, int color) {
		if (color >>> 24 == 0) return;
		float u0 = GlowAtlas.u(s, -1), u1 = GlowAtlas.u(s, 1), v0 = GlowAtlas.v(s, 1), v1 = GlowAtlas.v(s, -1);
		vertex(p[0] - ax + bx, p[1] - ay + by, p[2] - az + bz, u0, v0, color);
		vertex(p[0] - ax - bx, p[1] - ay - by, p[2] - az - bz, u0, v1, color);
		vertex(p[0] + ax - bx, p[1] + ay - by, p[2] + az - bz, u1, v1, color);
		vertex(p[0] + ax + bx, p[1] + ay + by, p[2] + az + bz, u1, v0, color);
	}

	/** Square to both a direction and the line of sight. */
	private double[] side(double[] p, double dx, double dy, double dz) {
		double ex = flat ? eye.x : p[0] - eye.x, ey = flat ? eye.y : p[1] - eye.y, ez = flat ? eye.z : p[2] - eye.z;
		double x = dy * ez - dz * ey, y = dz * ex - dx * ez, z = dx * ey - dy * ex, l = Math.sqrt(x * x + y * y + z * z);
		return l < 1e-9 ? new double[]{right.x, right.y, right.z} : new double[]{x / l, y / l, z / l};
	}

	/** An unbroken ribbon of light along a path: a crisp line in a soft haze. */
	public void ribbon(int n, boolean closed, Path path, Width width, Tint tint) {
		n = pieces(n);
		double[][] p = new double[n + 1][], q = new double[n + 1][];
		double[] w = new double[n + 1];
		int[] k = new int[n + 1];
		for (int i = 0; i <= n; i++) {
			double s = (double) i / n;
			double[] a = path.at(s);
			p[i] = set(a[0], a[1], a[2]);
			w[i] = width.at(s) * across;
			k[i] = tint.at(s);
		}
		for (int i = 0; i <= n; i++) {
			double[] a = p[i > 0 ? i - 1 : closed ? n - 1 : 0], b = p[i < n ? i + 1 : closed ? 1 : n];
			q[i] = side(p[i], b[0] - a[0], b[1] - a[1], b[2] - a[2]);
			// Kept on the same side all the way, so it never twists through itself.
			if (i > 0 && q[i][0] * q[i - 1][0] + q[i][1] * q[i - 1][1] + q[i][2] * q[i - 1][2] < 0) for (int j = 0; j < 3; j++) q[i][j] = -q[i][j];
		}
		if (glow() * halo > 0) strip(Shape.HAZE, n, p, q, w, k, 5.5, 0.42 * glow() * halo);
		strip(Shape.LINE, n, p, q, w, k, 1, 1);
	}

	/** A painted band lying flat where it is, between its left and right edges, soft along both. */
	public void band(double[][] left, double[][] right, int[] k) {
		float u0 = GlowAtlas.u(Shape.LINE, -0.7), u1 = GlowAtlas.u(Shape.LINE, 0.7), v = GlowAtlas.v(Shape.LINE, 0);
		for (int i = 0; i + 1 < left.length; i++) {
			if ((k[i] | k[i + 1]) >>> 24 == 0) continue;
			double[][] p = {left[i], right[i], right[i + 1], left[i + 1]};
			for (int j = 0; j < 4; j++) {
				double[] q = set(p[j][0], p[j][1], p[j][2]);
				vertex(q[0], q[1], q[2], j == 0 || j == 3 ? u0 : u1, v, k[j < 2 ? i : i + 1]);
			}
		}
	}

	private void strip(Shape s, int n, double[][] p, double[][] q, double[] w, int[] k, double wide, double strength) {
		float u0 = GlowAtlas.u(s, -1), u1 = GlowAtlas.u(s, 1), v = GlowAtlas.v(s, 0);
		for (int i = 0; i < n; i++) {
			int a = fade(k[i], strength), b = fade(k[i + 1], strength);
			if ((a | b) >>> 24 == 0) continue;
			double wa = w[i] * wide / 2, wb = w[i + 1] * wide / 2;
			vertex(p[i][0] - q[i][0] * wa, p[i][1] - q[i][1] * wa, p[i][2] - q[i][2] * wa, u0, v, a);
			vertex(p[i][0] + q[i][0] * wa, p[i][1] + q[i][1] * wa, p[i][2] + q[i][2] * wa, u1, v, a);
			vertex(p[i + 1][0] + q[i + 1][0] * wb, p[i + 1][1] + q[i + 1][1] * wb, p[i + 1][2] + q[i + 1][2] * wb, u1, v, b);
			vertex(p[i + 1][0] - q[i + 1][0] * wb, p[i + 1][1] - q[i + 1][1] * wb, p[i + 1][2] - q[i + 1][2] * wb, u0, v, b);
		}
	}

	public void line(double[] a, double[] b, double width, int from, int to) {
		ribbon(3, false, s -> new double[]{a[0] + (b[0] - a[0]) * s, a[1] + (b[1] - a[1]) * s, a[2] + (b[2] - a[2]) * s}, s -> width, s -> s < 0.5 ? from : to);
	}

	/** A solid sheet between two paths. */
	public void sheet(int n, Path a, Path b, Tint ta, Tint tb) {
		n = pieces(n);
		double[] pa = a.at(0), pb = b.at(0);
		int ka = ta.at(0), kb = tb.at(0);
		for (int i = 1; i <= n; i++) {
			double s = (double) i / n;
			double[] qa = a.at(s), qb = b.at(s);
			int ja = ta.at(s), jb = tb.at(s);
			face(pa, pb, qb, qa, ka, kb, jb, ja);
			pa = qa;
			pb = qb;
			ka = ja;
			kb = jb;
		}
	}

	/** A solid turned on a lathe: rings of {radius, height, mix, alpha} joined up, carried to their place by {@code to}. */
	public void lathe(int n, double[][] rings, java.util.function.UnaryOperator<double[]> to) {
		n = pieces(n);
		for (int r = 0; r + 1 < rings.length; r++) {
			double[] a = rings[r], b = rings[r + 1];
			// Which way the wall faces at either ring, evened out with its neighbors so round things look round.
			double[] na = faces(rings, r), nb = faces(rings, r + 1);
			for (int i = 0; i < n; i++) {
				double p = Math.PI * 2 * i / n, q = Math.PI * 2 * (i + 1) / n;
				double cp = Math.cos(p), sp = Math.sin(p), cq = Math.cos(q), sq = Math.sin(q);
				face(to.apply(new double[]{cp * a[0], a[1], sp * a[0]}), to.apply(new double[]{cp * b[0], b[1], sp * b[0]}),
						to.apply(new double[]{cq * b[0], b[1], sq * b[0]}), to.apply(new double[]{cq * a[0], a[1], sq * a[0]}),
						round(a, cp * na[0], na[1], sp * na[0]), round(b, cp * nb[0], nb[1], sp * nb[0]),
						round(b, cq * nb[0], nb[1], sq * nb[0]), round(a, cq * na[0], na[1], sq * na[0]));
			}
		}
	}

	/** The same shape with a color of your own at each angle and height. */
	public void lathe(int n, double[][] rings, java.util.function.UnaryOperator<double[]> to, java.util.function.DoubleBinaryOperator color) {
		n = pieces(n);
		for (int r = 0; r + 1 < rings.length; r++) for (int i = 0; i < n; i++) {
			double[] a = rings[r], b = rings[r + 1];
			double p = Math.PI * 2 * i / n, q = Math.PI * 2 * (i + 1) / n, cp = Math.cos(p), sp = Math.sin(p), cq = Math.cos(q), sq = Math.sin(q);
			face(to.apply(new double[]{cp * a[0], a[1], sp * a[0]}), to.apply(new double[]{cp * b[0], b[1], sp * b[0]}),
					to.apply(new double[]{cq * b[0], b[1], sq * b[0]}), to.apply(new double[]{cq * a[0], a[1], sq * a[0]}),
					(int) color.applyAsDouble(p, a[1]), (int) color.applyAsDouble(p, b[1]), (int) color.applyAsDouble(q, b[1]), (int) color.applyAsDouble(q, a[1]));
		}
	}

	private static double[] faces(double[][] rings, int at) {
		double out = 0, rise = 0;
		for (int r = Math.max(0, at - 1); r < Math.min(rings.length - 1, at + 1); r++) {
			double o = rings[r + 1][1] - rings[r][1], i = rings[r][0] - rings[r + 1][0], l = Math.max(1e-9, Math.hypot(o, i));
			out += o / l;
			rise += i / l;
		}
		return new double[]{out, rise};
	}

	/** The color of a rounded surface: bright toward the light, falling to shade on the far side. */
	private int round(double[] ring, double nx, double ny, double nz) {
		return soft(ring[2], ring[3], nx, ny, nz);
	}

	/** The same, for any spot on something solid. */
	public int soft(double mix, double alpha, double nx, double ny, double nz) {
		double l = Math.max(1e-9, Math.sqrt(nx * nx + ny * ny + nz * nz)), d = (nx * LX + ny * LY + nz * LZ) / l * 0.5 + 0.5;
		return c(mix, alpha, d < 0.6 ? (d - 0.6) * 0.8 : Math.pow((d - 0.6) / 0.4, 3) * 0.65);
	}

	// ------------------------------------------------------------------ handing it over

	/** The corners as the viewer sees them, worked out once for each drawing. Only the game's drawing thread is ever here. */
	private static float[] placed = new float[0];

	private void place(PoseStack.Pose pose) {
		if (placed.length < vertices * 3) placed = new float[Math.max(vertices * 3, placed.length * 2)];
		Matrix4f m = pose.pose();
		float m00 = m.m00(), m01 = m.m01(), m02 = m.m02(), m10 = m.m10(), m11 = m.m11(), m12 = m.m12(), m20 = m.m20(), m21 = m.m21(), m22 = m.m22(), m30 = m.m30(), m31 = m.m31(), m32 = m.m32();
		for (int i = 0, o = 0, to = 0; i < vertices; i++, o += STRIDE, to += 3) {
			float x = verts[o], y = verts[o + 1], z = verts[o + 2];
			placed[to] = m00 * x + m10 * y + m20 * z + m30;
			placed[to + 1] = m01 * x + m11 * y + m21 * z + m31;
			placed[to + 2] = m02 * x + m12 * y + m22 * z + m32;
		}
	}

	/** Which way a corner's triangle faces someone at the middle of the view: above 0 is toward them, as a share of edge on. */
	private static float facing(int a, int b, int c) {
		float ax = placed[a], ay = placed[a + 1], az = placed[a + 2];
		float ux = placed[b] - ax, uy = placed[b + 1] - ay, uz = placed[b + 2] - az, vx = placed[c] - ax, vy = placed[c + 1] - ay, vz = placed[c + 2] - az;
		float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
		float size = (nx * nx + ny * ny + nz * nz) * (ax * ax + ay * ay + az * az);
		return size < 1e-16f ? 0 : -(nx * ax + ny * ay + nz * az) / (float) Math.sqrt(size);
	}

	/**
	 * Into the world. The game only draws the side of a face that's toward you, so that's the one handed over. One seen
	 * nearly edge on, or bent so both sides show, goes in both ways round.
	 *
	 * @param rest whether the solid faces have been drawn already by {@link #writeSolid}
	 */
	void write(PoseStack.Pose pose, VertexConsumer out, boolean rest) {
		place(pose);
		Vector3f up = pose.transformNormal(0, 1, 0, new Vector3f());
		float u = GlowAtlas.u(Shape.SOLID, 0), v = GlowAtlas.v(Shape.SOLID, 0);
		for (int q = 0; q < quads; q++) {
			int i = q * 4, o = i * 3;
			if (rest && opaque(i, u, v)) continue;
			boolean front = true, back = true;
			if (!flat) {
				float a = facing(o, o + 3, o + 6), b = facing(o + 6, o + 9, o);
				// A corner drawn together with the next leaves one triangle with no side at all.
				if (a == 0) a = b;
				if (b == 0) b = a;
				if (a > EDGE && b > EDGE) back = false;
				else if (a < -EDGE && b < -EDGE) front = false;
			}
			if (front) for (int k = 0; k < 4; k++) put(out, i + k, up);
			if (back) for (int k = 3; k >= 0; k--) put(out, i + k, up);
		}
	}

	private static final float EDGE = .03f;

	/** Whether nothing at all shows through a face. */
	private boolean opaque(int first, float u, float v) {
		for (int k = first; k < first + 4; k++) if (colors[k] >>> 24 != 255 || verts[k * STRIDE + 3] != u || verts[k * STRIDE + 4] != v) return false;
		return true;
	}

	/** Whether a face is as good as solid all over. */
	private boolean solid(int quad) {
		for (int k = 0; k < 4; k++) if (colors[quad * 4 + k] >>> 24 < 215) return false;
		return true;
	}

	boolean solid() {
		for (int q = 0; q < quads; q++) if (solid(q)) return true;
		return false;
	}

	/** Only the solid faces, for the drawing that hides what's behind them. */
	void writeSolid(PoseStack.Pose pose, VertexConsumer out) {
		place(pose);
		Vector3f up = pose.transformNormal(0, 1, 0, new Vector3f());
		for (int q = 0; q < quads; q++) if (solid(q)) for (int k = 0; k < 4; k++) put(out, q * 4 + k, up);
	}

	private void put(VertexConsumer out, int i, Vector3f up) {
		int o = i * STRIDE, p = i * 3;
		out.addVertex(placed[p], placed[p + 1], placed[p + 2], colors[i], verts[o + 3], verts[o + 4], OverlayTexture.NO_OVERLAY, 0xF000F0, up.x, up.y, up.z);
	}

	/** Onto a menu, seen along {@link #eye}: {x, y, u, v} per corner, the farthest faces first. */
	float[] flatten(double left, double top, double scale, int[] outColors) {
		// Depth above, which face it is below, so sorting plain numbers sorts the faces.
		long[] order = new long[quads];
		for (int q = 0; q < quads; q++) {
			double far = 0;
			for (int k = 0; k < 4; k++) {
				int o = (q * 4 + k) * STRIDE;
				far += verts[o] * eye.x + verts[o + 1] * eye.y + verts[o + 2] * eye.z;
			}
			order[q] = Math.round((toward ? far : -far) * 100_000) << 32 | q;
		}
		Arrays.sort(order);
		float[] out = new float[quads * 16];
		for (int n = 0; n < quads; n++) for (int k = 0; k < 4; k++) {
			int first = (int) order[n] * 4, i = first + (turned(first) ? 3 - k : k), o = i * STRIDE, to = (n * 4 + k) * 4;
			out[to] = (float) (left + (verts[o] * right.x + verts[o + 1] * right.y + verts[o + 2] * right.z) * scale);
			out[to + 1] = (float) (top - (verts[o] * up.x + verts[o + 1] * up.y + verts[o + 2] * up.z) * scale);
			out[to + 2] = verts[o + 3];
			out[to + 3] = verts[o + 4];
			outColors[n * 4 + k] = colors[i];
		}
		return out;
	}

	/** Whether a face shows its back, so its corners have to go in the other way round. */
	private boolean turned(int first) {
		double area = 0;
		for (int k = 0; k < 4; k++) {
			int a = (first + k) * STRIDE, b = (first + (k + 1) % 4) * STRIDE;
			double ax = verts[a] * right.x + verts[a + 1] * right.y + verts[a + 2] * right.z, ay = verts[a] * up.x + verts[a + 1] * up.y + verts[a + 2] * up.z;
			double bx = verts[b] * right.x + verts[b + 1] * right.y + verts[b + 2] * right.z, by = verts[b] * up.x + verts[b + 1] * up.y + verts[b + 2] * up.z;
			area += ax * by - bx * ay;
		}
		return area < 0;
	}
}
