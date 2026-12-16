package dev.zenith.cape;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerCapeModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Util;

/**
 * The cape Zenith draws: one smooth, continuous sheet of cloth instead of the game's stiff box, so there are no
 * seams anywhere. The game's own cape model still decides where the cape hangs from and how far it leans (so
 * crouching, armour and flying all behave); this bends the sheet down from there, ripples it, and billows it.
 * <p>
 * Classic is the vanilla size (10 wide, 16 tall). Long is 24 tall and flares wider toward the hem, like a
 * flowing cloak. The picture covers the whole sheet, top to bottom, left to right.
 */
public final class ZenithCapeModel {
	private static final float CLASSIC_LEN = 16f, LONG_LEN = 24f;
	private static final int COLS = 12;

	private final PlayerCapeModel model;
	private final ModelPart root, body, cape;

	private ZenithCapeModel() {
		root = PlayerCapeModel.createCapeLayer().bakeRoot();
		model = new PlayerCapeModel(root);
		body = root.getChild("body");
		cape = body.getChild("cape");
	}

	private static ZenithCapeModel instance;

	public static ZenithCapeModel get() {
		return instance != null ? instance : (instance = new ZenithCapeModel());
	}

	/** Submits the cape for this player: {@code length} is the fraction of full length (0.25 to 1). */
	public void submit(PoseStack pose, SubmitNodeCollector collector, AvatarRenderState state, RenderType type, int light,
					   boolean longShape, float length, boolean physics, boolean flip) {
		model.setupAnim(state);
		boolean sim = physics;
		if (sim) {
			// The cloth simulation swings the cape itself, so the game's stiff lean is taken off.
			cape.xRot = 0f;
			cape.yRot = (float) Math.PI;
			cape.zRot = 0f;
		}
		pose.pushPose();
		root.translateAndRotate(pose);
		body.translateAndRotate(pose);
		cape.translateAndRotate(pose);
		float time = (Capes.now(state.id) % 1_000_000L) / 1000f + state.id * 0.37f;
		float flap = state.capeFlap * (float) (Math.PI / 180);
		float moving = Math.min(1f, Math.abs(state.capeFlap) / 25f);
		float len = (longShape ? LONG_LEN : CLASSIC_LEN) * length;
		float[][] chain = !sim ? null : state.id == Capes.PREVIEW_ID
				? (dev.zenith.Config.get().capePreviewStill ? null : WaveyCloth.previewChain(Math.max(6, Math.round(len)) + 1, time))
				: WaveyCloth.chain(state.id, Math.max(6, Math.round(len)) + 1);
		if (sim && chain == null && state.id == Capes.PREVIEW_ID) {
			// Still preview: hang it straight down, no cloth movement at all.
			final float[][] still = WaveyCloth.previewStill(Math.max(6, Math.round(len)) + 1);
			collector.submitCustomGeometry(pose, type, (p, vc) -> build(p, vc, light, longShape, length, false, time, 0f, 0f, still, flip));
			pose.popPose();
			return;
		}
		if (sim && chain == null) {
			// Not in the world (the inventory or a preview): hang it the old way.
			pose.popPose();
			model.setupAnim(state);
			pose.pushPose();
			root.translateAndRotate(pose);
			body.translateAndRotate(pose);
			cape.translateAndRotate(pose);
		}
		final float[][] c = chain;
		collector.submitCustomGeometry(pose, type, (p, vc) -> build(p, vc, light, longShape, length, physics, time, flap, moving, c, flip));
		pose.popPose();
	}

	private static float smooth(float t) {
		return t * t * (3 - 2 * t);
	}

	private static void build(PoseStack.Pose pose, VertexConsumer vc, int light, boolean longShape, float length, boolean physics, float time, float flap, float moving, float[][] chain, boolean flip) {
		float len = (longShape ? LONG_LEN : CLASSIC_LEN) * length;
		int rows = chain != null ? chain.length - 1 : Math.max(8, Math.round((longShape ? 26 : 18) * length));
		int cols = COLS;
		float flare = longShape ? 0.32f : 0f;
		// How the sheet bends: a little more down the cloth, plus travelling ripples. Cloth off keeps it dead straight.
		// Waviness: 40 is the old look, 100 ripples and flutters like real cloth, 0 only swings.
		float k = dev.zenith.Config.get().capeWave / 40f;
		float bend = physics ? flap * (longShape ? 0.55f : 0.40f) * (1f + 0.15f * Math.max(0f, k - 1f)) : 0f;
		float rippleAmp = physics ? (0.05f + 0.09f * moving) * (longShape ? 1.3f : 1f) * k : 0f;
		float billow = physics ? (0.25f + 0.9f * moving) * (longShape ? 1.5f : 1f) * (0.4f + 0.6f * k) : 0f;
		float swayAmp = physics ? (0.02f + 0.035f * moving) * k : 0f;
		// Flutter: quick small waves that run down the cloth faster the faster you move.
		float flutter = physics ? 0.045f * moving * Math.max(0f, k - 0.5f) * (longShape ? 1.2f : 1f) : 0f;
		float speed = 1f + 1.6f * moving * Math.min(k, 2.5f) / 2.5f;

		float[][][] pos = new float[rows + 1][cols + 1][3];
		float[][][] outer = new float[rows + 1][cols + 1][3];
		float px = 0, py = 0, pz = 0;
		float step = len / rows;
		float prevPhi = 0;
		for (int i = 0; i <= rows; i++) {
			float t = i / (float) rows;
			if (chain != null) {
				// The simulated cloth: a center line from the simulation, the sheet laid across it.
				float[] cp = chain[i], ca = chain[Math.max(0, i - 1)], cb = chain[Math.min(rows, i + 1)];
				float tx = cb[0] - ca[0], ty = cb[1] - ca[1], tz = cb[2] - ca[2];
				float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
				if (tl < 1e-5f) { tx = 0; ty = 1; tz = 0; tl = 1; }
				tx /= tl; ty /= tl; tz /= tl;
				// across the sheet: the body's side axis, kept square to the cloth
				float ax = 1f - tx * tx, ay = -tx * ty, az = -tx * tz;
				float al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
				ax /= al; ay /= al; az /= al;
				// the sheet's normal (pointing into the back, +z when hanging straight)
				float nx = ay * tz - az * ty, ny = az * tx - ax * tz, nz = ax * ty - ay * tx;
				float hw = 5f * (1f + flare * (float) Math.pow(t, 1.35));
				for (int j = 0; j <= cols; j++) {
					float sx = j / (float) cols * 2f - 1f;
					float lift = billow * 0.2f * t * (1f - sx * sx);
					float bx = cp[0] + ax * sx * hw - nx * lift, by = cp[1] + ay * sx * hw - ny * lift, bz = cp[2] + az * sx * hw - nz * lift;
					pos[i][j] = new float[]{bx, by, bz};
					outer[i][j] = new float[]{bx - nx, by - ny, bz - nz};
				}
				continue;
			}
			float phi = bend * (float) Math.pow(t, 1.15) + rippleAmp * t * (float) Math.sin(time * 2.3f * speed - t * 5.2f)
					+ rippleAmp * 0.45f * t * (float) Math.sin(time * 3.7f * speed - t * 9.5f + 1.3f)
					+ flutter * t * (float) Math.sin(time * 9f * speed - t * 15f + 0.7f);
			if (i > 0) {
				float mid = (phi + prevPhi) * 0.5f;
				py += step * (float) Math.cos(mid);
				pz += step * (float) Math.sin(mid);
			}
			prevPhi = phi;
			float hw = 5f * (1f + flare * (float) Math.pow(t, 1.35));
			float roll = swayAmp * t * (float) Math.sin(time * 1.6f - t * 4.2f);
			float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
			float cphi = (float) Math.cos(phi), sphi = (float) Math.sin(phi);
			// across the sheet (rolled a touch), and the sheet's normal (pointing out of the back)
			float rx = cr, ry = sr * cphi, rz = sr * sphi;
			float nx = 0, ny = -sphi, nz = cphi;
			for (int j = 0; j <= cols; j++) {
				float s = j / (float) cols * 2f - 1f;
				float lift = billow * t * (1f - s * s) * (float) (0.6 + 0.4 * Math.sin(time * 1.9f * speed - t * 3f))
						+ flutter * 9f * t * (float) Math.sin(time * 6.5f * speed - t * 8f + s * 2.6f);
				float bx = px + rx * s * hw, by = py + ry * s * hw, bz = pz + rz * s * hw;
				bx += nx * -lift; by += ny * -lift; bz += nz * -lift;
				pos[i][j] = new float[]{bx, by, bz};
				// the outside of the cape is the -z side of the sheet, one unit out
				outer[i][j] = new float[]{bx - nx, by - ny, bz - nz};
			}
		}
		for (int i = 0; i < rows; i++) {
			for (int j = 0; j < cols; j++) {
				float u0 = 1f - j / (float) cols, u1 = 1f - (j + 1) / (float) cols;
				if (flip) {
					u0 = 1f - u0;
					u1 = 1f - u1;
				}
				float v0 = i / (float) rows, v1 = (i + 1) / (float) rows;
				quad(pose, vc, light, outer, i, j, u0, u1, v0, v1, rows, cols, true);
				quad(pose, vc, light, pos, i, j, 1f - u0, 1f - u1, v0, v1, rows, cols, false);
			}
		}
		// the thin edges: both sides and the hem
		for (int i = 0; i < rows; i++) {
			float v0 = i / (float) rows, v1 = (i + 1) / (float) rows;
			edge(pose, vc, light, outer[i][0], outer[i + 1][0], pos[i + 1][0], pos[i][0], 1f, v0, 1f, v1, 1f, 0f, 0f);
			edge(pose, vc, light, pos[i][cols], pos[i + 1][cols], outer[i + 1][cols], outer[i][cols], 0f, v0, 0f, v1, -1f, 0f, 0f);
		}
		for (int j = 0; j < cols; j++) {
			float u0 = 1f - j / (float) cols, u1 = 1f - (j + 1) / (float) cols;
			edge(pose, vc, light, outer[rows][j], outer[rows][j + 1], pos[rows][j + 1], pos[rows][j], u0, 1f, u1, 1f, 0f, 1f, 0f);
		}
	}

	private static void v(PoseStack.Pose pose, VertexConsumer vc, int light, float[] p, float u, float v, float nx, float ny, float nz, float shade) {
		int c = Math.round(255 * shade);
		vc.addVertex(pose, p[0] / 16f, p[1] / 16f, p[2] / 16f).setColor(c, c, c, 255).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(light).setNormal(pose, nx, ny, nz);
	}

	/** One cell of a face; the normal comes from the cell's own corners so the shading follows the folds. */
	private static void quad(PoseStack.Pose pose, VertexConsumer vc, int light, float[][][] g, int i, int j, float u0, float u1, float v0, float v1,
							 int rows, int cols, boolean outside) {
		float[] a = g[i][j], b = g[i][j + 1], c = g[i + 1][j + 1], d = g[i + 1][j];
		float ex = c[0] - a[0], ey = c[1] - a[1], ez = c[2] - a[2], fx = d[0] - b[0], fy = d[1] - b[1], fz = d[2] - b[2];
		float nx = ey * fz - ez * fy, ny = ez * fx - ex * fz, nz = ex * fy - ey * fx;
		float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (l < 1e-6f) l = 1f;
		nx /= l; ny /= l; nz /= l;
		// face the normal away from the cloth's middle: the outside side faces -z, the inside +z
		if (outside ? nz > 0 : nz < 0) {
			nx = -nx; ny = -ny; nz = -nz;
		}
		float shade = outside ? 1f : 0.78f;
		v(pose, vc, light, a, u0, v0, nx, ny, nz, shade);
		v(pose, vc, light, b, u1, v0, nx, ny, nz, shade);
		v(pose, vc, light, c, u1, v1, nx, ny, nz, shade);
		v(pose, vc, light, d, u0, v1, nx, ny, nz, shade);
	}

	private static void edge(PoseStack.Pose pose, VertexConsumer vc, int light, float[] a, float[] b, float[] c, float[] d, float ua, float va, float ub, float vb,
							 float nx, float ny, float nz) {
		v(pose, vc, light, a, ua, va, nx, ny, nz, 0.7f);
		v(pose, vc, light, b, ub, vb, nx, ny, nz, 0.7f);
		v(pose, vc, light, c, ub, vb, nx, ny, nz, 0.7f);
		v(pose, vc, light, d, ua, va, nx, ny, nz, 0.7f);
	}
}
