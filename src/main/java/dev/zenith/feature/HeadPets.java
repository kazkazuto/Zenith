package dev.zenith.feature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zenith.Config;
import dev.zenith.Zenith;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import com.mojang.blaze3d.platform.NativeImage;
import org.joml.Quaternionf;
import org.lwjgl.system.MemoryUtil;

import java.util.HashMap;
import java.util.Map;

/**
 * Pets that sit on a player's head, drawn as part of the player model (so they turn, nod and crouch with the head).
 * The built-in pets are built from a few coloured boxes; a custom skin becomes a tiny sitting copy of that skin.
 * Kinds are named by a key: "cat", "dragon", "bobble" or "skin:<pets.json key>".
 */
public final class HeadPets {
	public static final String[] BUILT_IN = {"cat", "dragon", "sleepy", "parrot", "chick"};

	private HeadPets() {
	}

	// ------------------------------------------------------------------ where the head is

	/** The head's pose as the game worked it out this frame, per player, so the layer can sit on top of it. */
	private static final Map<Integer, float[]> HEADS = new HashMap<>();

	public static void noteHead(Object state, HumanoidModel<?> model) {
		if (!(state instanceof AvatarRenderState s)) return;
		var h = model.head;
		HEADS.put(s.id, new float[]{h.x, h.y, h.z, h.xRot, h.yRot, h.zRot, h.xScale});
	}

	// ------------------------------------------------------------------ the picker

	/** Every key you can pick: none, the built-in pets, then each custom skin. */
	public static java.util.List<String> options() {
		java.util.List<String> out = new java.util.ArrayList<>();
		out.add("");
		for (String k : BUILT_IN) out.add(k);
		for (Pets.Choice c : Pets.choices()) if (c.skin) out.add("bobble:" + c.key);
		for (Pets.Choice c : Pets.choices()) if (c.skin) out.add("skin:" + c.key);
		return out;
	}

	public static String label(String key) {
		if (key == null || key.isEmpty()) return "None";
		if (key.startsWith("bobble:")) {
			Pets.Choice c = Pets.find(key.substring(7));
			return c == null ? "(missing skin)" : "Bobble head: " + c.name;
		}
		if (key.startsWith("skin:")) {
			Pets.Choice c = Pets.find(key.substring(5));
			return c == null ? "(missing skin)" : c.name + " (skin)";
		}
		return switch (key) {
			case "cat" -> "Cat";
			case "dragon" -> "Baby dragon";
			case "sleepy" -> "Sleepy cat (naps when you stand still)";
			case "parrot" -> "Parrot (perched)";
			case "chick" -> "Hatching chick";
			case "bobble" -> "Bobble head";
			default -> key;
		};
	}

	public static void cycle(int step) {
		java.util.List<String> all = options();
		int at = Math.max(0, all.indexOf(Config.get().headPet));
		Config.get().headPet = all.get(Math.floorMod(at + step, all.size()));
		Config.save();
	}

	// ------------------------------------------------------------------ choosing

	/** The head pet for a player, or null. Only your own for now. */
	private static String kindFor(AvatarRenderState state) {
		Minecraft mc = Minecraft.getInstance();
		if (state.id == PREVIEW_ID) return preview;
		if (mc.player == null || mc.level == null) return null;
		if (state.id == mc.player.getId()) {
			String k = Config.get().headPet;
			return k == null || k.isEmpty() ? null : k;
		}
		if (!Config.get().seeOtherHeadPets) return null;
		if (!(mc.level.getEntity(state.id) instanceof net.minecraft.world.entity.player.Player p)) return null;
		return PetSync.of(p.getUUID());
	}

	/** Treats everyone as having just moved (used by the screenshot test). */
	public static void wake() {
		LAST_MOVE.clear();
	}

	/** When each player last moved, so pets can nap when you stand still. */
	private static final Map<Integer, Long> LAST_MOVE = new HashMap<>();

	public static final int PREVIEW_ID = -7771;
	public static String preview;

	// ------------------------------------------------------------------ drawing

	public static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state) {
		if (state.isInvisible) return;
		String kind = kindFor(state);
		if (kind == null) return;
		float[] head = HEADS.get(state.id);
		if (head == null) return;
		RenderType type;
		Pets.Choice skin = null;
		if (kind.startsWith("skin:") || kind.startsWith("bobble:")) {
			skin = Pets.find(kind.substring(kind.indexOf(':') + 1));
			if (skin == null || !skin.skin || skin.texture == null) return;
			type = RenderTypes.entityCutout(skin.texture);
		} else {
			type = RenderTypes.entityCutout(palette());
		}
		final Pets.Choice skinFinal = skin;
		Minecraft mcNow = Minecraft.getInstance();
		boolean own = state.id == PREVIEW_ID || (mcNow.player != null && state.id == mcNow.player.getId());
		float size = (own ? Config.get().headPetSize : 100) / 100f * 0.55f;
		float time = (Util.getMillis() % 1_000_000L) / 1000f + state.id * 0.31f;
		float moving = Math.min(1f, Math.max(Math.abs(state.capeFlap) / 25f, state.walkAnimationSpeed));
		long nowMs = Util.getMillis();
		if (moving > 0.05f) LAST_MOVE.put(state.id, nowMs);
		else LAST_MOVE.putIfAbsent(state.id, nowMs);
		final float idle = (nowMs - LAST_MOVE.get(state.id)) / 1000f;
		pose.pushPose();
		// The same placement the game gives the head part, then up onto the top of it.
		pose.translate(head[0] / 16f, head[1] / 16f, head[2] / 16f);
		pose.mulPose(new Quaternionf().rotationZYX(head[5], head[4], head[3]));
		if (head[6] != 1f) pose.scale(head[6], head[6], head[6]);
		pose.translate(0f, -8f / 16f, 0f);
		pose.scale(size, size, size);
		collector.submitCustomGeometry(pose, type, (p, vc) -> {
			Mesh m = new Mesh(p, vc, light);
			switch (kind) {
				case "cat" -> cat(m, time, moving);
				case "dragon" -> dragon(m, time, moving);
				case "sleepy" -> sleepy(m, time, moving, idle);
				case "parrot" -> parrot(m, time, moving, idle);
				case "chick" -> chick(m, time, moving, idle);
				default -> {
					if (skinFinal != null && kind.startsWith("bobble:")) bobbleSkin(m, skinFinal, time, moving);
					else if (skinFinal != null) mini(m, skinFinal, time, moving);
				}
			}
		});
		pose.popPose();
	}

	// ------------------------------------------------------------------ the palette texture

	private static Identifier paletteId;
	/** Colours the built-in pets use, by number. */
	private static final int[] COLORS = {
			0xFFE8913A, 0xFFF6C27A, 0xFF241A16, 0xFFF28CA8, 0xFFB86A22, 0xFFFFFFFF, // 0-5 cat: orange, cream, dark, pink, stripe, white
			0xFF2B2233, 0xFF7B3FBF, 0xFFE070FF, 0xFF4A3560, 0xFFB894E8, 0xFF161018, // 6-11 dragon: black, purple, glow, dark purple, light, near-black
			0xFFF2C79B, 0xFFE05A5A, 0xFF5B8DEF, 0xFFA8A8B0, 0xFFE8D07A, 0xFF6B4A33, // 12-17 skin, red, blue, grey metal, gold, brown
			0xFFD8322B, 0xFF3FA34D, 0xFFF2C230, 0xFFE88A2E, 0xFFFFE066, 0xFFF4EEDC, // 18-23 parrot red, green, yellow, beak orange; chick yellow, eggshell
			0xFFD9CFB4, 0xFF7FD0F0                                                  // 24-25 shell shade, sleepy "Z" blue
	};

	private static Identifier palette() {
		if (paletteId != null) return paletteId;
		DynamicTexture tex = new DynamicTexture(() -> "Zenith head pets", 32, 32, true);
		NativeImage image = tex.getPixels();
		if (image != null) {
			var buf = MemoryUtil.memIntBuffer(image.getPointer(), 1024);
			for (int i = 0; i < 1024; i++) buf.put(i, 0);
			for (int c = 0; c < COLORS.length; c++) {
				int argb = COLORS[c];
				int abgr = (argb & 0xFF00FF00) | ((argb & 0xFF) << 16) | ((argb >> 16) & 0xFF);
				int cx = c % 8 * 4, cy = c / 8 * 4;
				for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) buf.put((cy + y) * 32 + cx + x, abgr);
			}
			tex.upload();
		}
		paletteId = Identifier.fromNamespaceAndPath(Zenith.ID, "headpets/palette");
		Minecraft.getInstance().getTextureManager().register(paletteId, tex);
		return paletteId;
	}

	// ------------------------------------------------------------------ boxes

	/** Draws boxes (in pixels, y down, front toward -z) with an optional turn about a pivot. */
	private static final class Mesh {
		final PoseStack.Pose pose;
		final VertexConsumer vc;
		final int light;
		// turn applied to what is drawn next: about (px,py,pz), first around X then Y then Z, in radians
		float px, py, pz, rx, ry, rz;

		Mesh(PoseStack.Pose pose, VertexConsumer vc, int light) {
			this.pose = pose;
			this.vc = vc;
			this.light = light;
		}

		void turn(float px, float py, float pz, float rx, float ry, float rz) {
			this.px = px;
			this.py = py;
			this.pz = pz;
			this.rx = rx;
			this.ry = ry;
			this.rz = rz;
		}

		void still() {
			turn(0, 0, 0, 0, 0, 0);
		}

		private float[] t(float x, float y, float z) {
			x -= px;
			y -= py;
			z -= pz;
			if (rx != 0) {
				float c = (float) Math.cos(rx), s = (float) Math.sin(rx), y2 = y * c - z * s, z2 = y * s + z * c;
				y = y2;
				z = z2;
			}
			if (ry != 0) {
				float c = (float) Math.cos(ry), s = (float) Math.sin(ry), x2 = x * c + z * s, z2 = -x * s + z * c;
				x = x2;
				z = z2;
			}
			if (rz != 0) {
				float c = (float) Math.cos(rz), s = (float) Math.sin(rz), x2 = x * c - y * s, y2 = x * s + y * c;
				x = x2;
				y = y2;
			}
			return new float[]{x + px, y + py, z + pz};
		}

		private float[] n(float x, float y, float z) {
			float[] a = t(x + px, y + py, z + pz), b = t(px, py, pz);
			return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
		}

		private void quad(float[] a, float[] b, float[] c, float[] d, float[] uv, float nx, float ny, float nz) {
			float[] nn = n(nx, ny, nz);
			float[][] ps = {t(a[0], a[1], a[2]), t(b[0], b[1], b[2]), t(c[0], c[1], c[2]), t(d[0], d[1], d[2])};
			float[][] uvs = {{uv[0], uv[1]}, {uv[2], uv[1]}, {uv[2], uv[3]}, {uv[0], uv[3]}};
			for (int i = 0; i < 4; i++)
				vc.addVertex(pose, ps[i][0] / 16f, ps[i][1] / 16f, ps[i][2] / 16f).setColor(255, 255, 255, 255).setUv(uvs[i][0], uvs[i][1])
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nn[0], nn[1], nn[2]);
		}

		/** A box with one palette colour on every face. */
		void box(float x0, float y0, float z0, float x1, float y1, float z1, int color) {
			box(x0, y0, z0, x1, y1, z1, color, color, color, color, color, color);
		}

		/** Palette colours: front, back, right, left, top, bottom. */
		void box(float x0, float y0, float z0, float x1, float y1, float z1, int front, int back, int right, int left, int top, int bottom) {
			quad(new float[]{x0, y0, z0}, new float[]{x1, y0, z0}, new float[]{x1, y1, z0}, new float[]{x0, y1, z0}, cell(front), 0, 0, -1);
			quad(new float[]{x1, y0, z1}, new float[]{x0, y0, z1}, new float[]{x0, y1, z1}, new float[]{x1, y1, z1}, cell(back), 0, 0, 1);
			quad(new float[]{x0, y0, z1}, new float[]{x0, y0, z0}, new float[]{x0, y1, z0}, new float[]{x0, y1, z1}, cell(right), -1, 0, 0);
			quad(new float[]{x1, y0, z0}, new float[]{x1, y0, z1}, new float[]{x1, y1, z1}, new float[]{x1, y1, z0}, cell(left), 1, 0, 0);
			quad(new float[]{x0, y0, z1}, new float[]{x1, y0, z1}, new float[]{x1, y0, z0}, new float[]{x0, y0, z0}, cell(top), 0, -1, 0);
			quad(new float[]{x0, y1, z0}, new float[]{x1, y1, z0}, new float[]{x1, y1, z1}, new float[]{x0, y1, z1}, cell(bottom), 0, 1, 0);
		}

		private static float[] cell(int c) {
			float u = (c % 8 * 4 + 2) / 32f, v = (c / 8 * 4 + 2) / 32f;
			return new float[]{u, v, u, v};
		}

		/**
		 * A box using a skin's pixels: (u,v) is the corner of the box's unfolded layout on the 64x64 skin, w/h/d its
		 * size in skin pixels; the box is drawn at the given size, grown by {@code grow} on every side.
		 */
		void skinBox(float x0, float y0, float z0, float x1, float y1, float z1, int u, int v, int w, int h, int d, boolean flipX, float grow, int texH) {
			x0 -= grow;
			y0 -= grow;
			z0 -= grow;
			x1 += grow;
			y1 += grow;
			z1 += grow;
			float k = 1f / 64f, kv = 1f / texH;
			float[] front = rect(u + d, v + d, w, h, k, kv), back = rect(u + d + w + d, v + d, w, h, k, kv), right = rect(u, v + d, d, h, k, kv),
					left = rect(u + d + w, v + d, d, h, k, kv), top = rect(u + d, v, w, d, k, kv), bottom = rect(u + d + w, v, w, d, k, kv);
			if (flipX) {
				front = flip(front);
				back = flip(back);
				top = flip(top);
				bottom = flip(bottom);
				float[] r = right;
				right = flip(left);
				left = flip(r);
			}
			quad(new float[]{x0, y0, z0}, new float[]{x1, y0, z0}, new float[]{x1, y1, z0}, new float[]{x0, y1, z0}, front, 0, 0, -1);
			quad(new float[]{x1, y0, z1}, new float[]{x0, y0, z1}, new float[]{x0, y1, z1}, new float[]{x1, y1, z1}, back, 0, 0, 1);
			quad(new float[]{x0, y0, z1}, new float[]{x0, y0, z0}, new float[]{x0, y1, z0}, new float[]{x0, y1, z1}, right, -1, 0, 0);
			quad(new float[]{x1, y0, z0}, new float[]{x1, y0, z1}, new float[]{x1, y1, z1}, new float[]{x1, y1, z0}, left, 1, 0, 0);
			quad(new float[]{x0, y0, z1}, new float[]{x1, y0, z1}, new float[]{x1, y0, z0}, new float[]{x0, y0, z0}, top, 0, -1, 0);
			quad(new float[]{x0, y1, z0}, new float[]{x1, y1, z0}, new float[]{x1, y1, z1}, new float[]{x0, y1, z1}, bottom, 0, 1, 0);
		}

		private static float[] rect(int u, int v, int w, int h, float k, float kv) {
			return new float[]{u * k, v * kv, (u + w) * k, (v + h) * kv};
		}

		private static float[] flip(float[] r) {
			return new float[]{r[2], r[1], r[0], r[3]};
		}
	}

	private static float wave(float time, float speed, float phase) {
		return (float) Math.sin(time * speed + phase);
	}

	// ------------------------------------------------------------------ the pets
	// Palette numbers: see COLORS. Origin is the middle of the top of the head; -y is up, -z is forward.

	private static void cat(Mesh m, float time, float moving) {
		int O = 0, C = 1, D = 2, P = 3, S = 4;
		float breathe = wave(time, 2f, 0f) * 0.25f;
		// Sitting body, haunches and front paws.
		m.box(-2.6f, -4.2f + breathe * 0.4f, -0.5f, 2.6f, 0f, 4.6f, O);
		m.box(-2.9f, -2.6f, 1.8f, -0.6f, 0f, 4.8f, S);
		m.box(0.6f, -2.6f, 1.8f, 2.9f, 0f, 4.8f, S);
		m.box(-2.4f, -2f, -1.8f, -0.8f, 0f, -0.4f, C);
		m.box(0.8f, -2f, -1.8f, 2.4f, 0f, -0.4f, C);
		m.box(-1.2f, -3.4f, -0.7f, 1.2f, -0.6f, -0.35f, C);
		// Head.
		float tilt = wave(time, 1.3f, 1f) * 0.06f;
		m.turn(0, -4f, 0, 0, 0, tilt);
		m.box(-2.7f, -8.4f, -3.4f, 2.7f, -3.8f, 1.2f, O, O, O, O, O, C);
		m.box(-2.7f, -3.8f, -3.45f, 2.7f, -3.2f, -3.2f, C); // chin
		m.box(-2.7f, -8.4f, -3.45f, 2.7f, -8.1f, -3.2f, S);   // forehead stripe
		m.box(-1.9f, -6.4f, -3.55f, -0.9f, -5.4f, -3.4f, D);  // eyes
		m.box(0.9f, -6.4f, -3.55f, 1.9f, -5.4f, -3.4f, D);
		m.box(-1.7f, -6.3f, -3.6f, -1.3f, -5.9f, -3.5f, 5);
		m.box(1.3f, -6.3f, -3.6f, 1.7f, -5.9f, -3.5f, 5);
		m.box(-0.6f, -5.1f, -3.6f, 0.6f, -4.5f, -3.4f, P);    // nose
		m.box(-1.3f, -4.4f, -3.55f, 1.3f, -3.9f, -3.4f, C);   // muzzle
		// Ears (one twitches now and then).
		float twitch = Math.max(0f, wave(time, 0.7f, 2f) - 0.85f) * 3f;
		m.box(-2.7f, -10.4f, -1.8f, -1.1f, -8.2f, -0.2f, O, O, O, O, O, O);
		m.box(-2.2f, -9.8f, -1.9f, -1.5f, -8.6f, -1.7f, P);
		m.turn(1.9f, -8.2f, -1f, 0, 0, twitch * 0.5f);
		m.box(1.1f, -10.4f, -1.8f, 2.7f, -8.2f, -0.2f, O, O, O, O, O, O);
		m.box(1.5f, -9.8f, -1.9f, 2.2f, -8.6f, -1.7f, P);
		m.still();
		// Tail, swishing.
		float sw = wave(time, 2.4f, 0f) * 0.5f + wave(time, 1.1f, 1f) * 0.2f;
		m.turn(0, -0.8f, 4.4f, 0, sw, 0);
		m.box(-0.7f, -1.6f, 4.4f, 0.7f, -0.2f, 8.6f, S);
		m.box(-0.7f, -1.6f, 7.2f, 0.7f, -0.2f, 8.8f, O);
		m.still();
	}

	private static void dragon(Mesh m, float time, float moving) {
		int K = 6, PU = 7, G = 8, DP = 9, L = 10;
		float bob = wave(time, 2f, 0f) * 0.3f;
		// Body and little feet.
		m.box(-2.4f, -4.6f + bob * 0.3f, -0.8f, 2.4f, -0.2f, 3.6f, K, K, K, K, PU, DP);
		m.box(-2f, -3.8f, -0.85f, 2f, -0.8f, -0.7f, L); // belly plates
		m.box(-2.4f, -1.2f, -0.2f, -0.8f, 0f, 1.4f, DP);
		m.box(0.8f, -1.2f, -0.2f, 2.4f, 0f, 1.4f, DP);
		// Head with snout, horns and glowing eyes.
		m.box(-2.5f, -8.8f, -3.6f, 2.5f, -4.4f, 0.6f, K, K, K, K, PU, DP);
		m.box(-1.6f, -6.2f, -5.2f, 1.6f, -4.4f, -3.5f, K, K, K, K, PU, DP);
		m.box(-1.1f, -5.8f, -5.25f, -0.5f, -5.3f, -5.1f, 11);
		m.box(0.5f, -5.8f, -5.25f, 1.1f, -5.3f, -5.1f, 11);
		m.box(-2.1f, -7.6f, -3.65f, -0.8f, -6.4f, -3.45f, G);
		m.box(0.8f, -7.6f, -3.65f, 2.1f, -6.4f, -3.45f, G);
		m.box(-2.2f, -11.4f, -1.4f, -1.2f, -8.6f, -0.4f, L, L, L, L, L, L);
		m.box(1.2f, -11.4f, -1.4f, 2.2f, -8.6f, -0.4f, L, L, L, L, L, L);
		m.box(-0.5f, -10.4f, -2.2f, 0.5f, -8.6f, -1.6f, PU);
		// Wings flapping.
		float flap = wave(time, 5.5f + moving * 4f, 0f) * (0.45f + 0.3f * moving) - 0.2f;
		m.turn(-2.2f, -3.8f, 1.6f, 0, 0, flap);
		m.box(-8.4f, -4.1f, 1.2f, -2.2f, -3.5f, 2.2f, DP);
		m.box(-8f, -3.7f, 1.3f, -2.4f, -3.4f, 2.1f, PU);
		m.box(-8.4f, -3.5f, 1.4f, -3.2f, -1.4f, 1.9f, PU);
		m.turn(2.2f, -3.8f, 1.6f, 0, 0, -flap);
		m.box(2.2f, -4.1f, 1.2f, 8.4f, -3.5f, 2.2f, DP);
		m.box(2.4f, -3.7f, 1.3f, 8f, -3.4f, 2.1f, PU);
		m.box(3.2f, -3.5f, 1.4f, 8.4f, -1.4f, 1.9f, PU);
		m.still();
		// Tail with spikes.
		float sw = wave(time, 2f, 0.5f) * 0.4f;
		m.turn(0, -1.4f, 3.4f, 0, sw, 0);
		m.box(-1.1f, -2.4f, 3.4f, 1.1f, -0.2f, 6.4f, K, K, K, K, PU, DP);
		m.box(-0.7f, -2f, 6.4f, 0.7f, -0.4f, 8.6f, K, K, K, K, PU, DP);
		m.box(-0.35f, -3.4f, 4.4f, 0.35f, -2.4f, 5f, L);
		m.box(-0.35f, -3f, 6.6f, 0.35f, -2f, 7.2f, L);
		m.still();
	}

	/** A cat that curls up and snores when you stand still, and sits up again when you move. */
	private static void sleepy(Mesh m, float time, float moving, float idle) {
		if (idle < 4f) {
			cat(m, time, moving);
			return;
		}
		int O = 0, C = 1, D = 2, P = 3, S = 4, Z = 25;
		float breathe = wave(time, 1.4f, 0f) * 0.2f;
		// A curled loaf with the head resting on the paws.
		m.box(-3.2f, -3f - breathe, -1.4f, 3.2f, 0f, 4.2f, O, O, O, O, O, C);
		m.box(-3.2f, -3.1f - breathe, -1.4f, 3.2f, -2.6f - breathe, 4.2f, S);
		m.box(-2.6f, -3.8f, -5.2f, 2.6f, 0f, -0.8f, O, O, O, O, O, C);
		m.box(-2.6f, -1.4f, -5.25f, 2.6f, 0f, -5.1f, C);
		m.box(-1.9f, -2.7f, -5.3f, -0.5f, -2.4f, -5.2f, D); // closed eyes
		m.box(0.5f, -2.7f, -5.3f, 1.9f, -2.4f, -5.2f, D);
		m.box(-0.5f, -1.9f, -5.3f, 0.5f, -1.4f, -5.2f, P);
		m.box(-2.6f, -5.2f, -2.8f, -1.2f, -3.7f, -1.6f, O); // ears
		m.box(1.2f, -5.2f, -2.8f, 2.6f, -3.7f, -1.6f, O);
		m.box(-3.6f, -1.8f, -2.2f, -3.2f, 0f, 4.6f, S);     // tail curled round
		m.box(-3.6f, -1.8f, 4.2f, 1.6f, 0f, 4.8f, S);
		// Snores floating up.
		for (int i = 0; i < 3; i++) {
			float ph = (time * 0.45f + i / 3f) % 1f, sz = 0.7f + ph * 0.9f;
			float zx = 2.4f + ph * 2.2f, zy = -4.5f - ph * 5.5f;
			m.box(zx, zy, -2f, zx + sz, zy + sz * 0.3f, -2f + 0.3f, Z);
			m.box(zx, zy + sz * 0.7f, -2f, zx + sz, zy + sz, -2f + 0.3f, Z);
			m.box(zx + sz * 0.6f, zy, -2f, zx + sz, zy + sz, -2f + 0.3f, Z);
		}
	}

	/** A parrot perched on the edge of your head. It flaps when you move and tilts its head when you stand still. */
	private static void parrot(Mesh m, float time, float moving, float idle) {
		int R = 18, G = 19, Y = 20, BK = 21, B = 14, W = 5, D = 2;
		m.pose.pose().translate(2.2f / 16f, 0f, 0f);
		float bob = moving > 0.1f ? wave(time, 9f, 0f) * 0.35f : wave(time, 1.6f, 0f) * 0.12f;
		// Feet.
		m.box(-1f, -0.8f, -0.4f, -0.2f, 0f, 0.6f, BK);
		m.box(0.2f, -0.8f, -0.4f, 1f, 0f, 0.6f, BK);
		// Body, leaning back a little.
		m.turn(0f, 0f, 0f, 0.18f, 0f, 0f);
		m.box(-1.5f, -5.4f + bob, -1.1f, 1.5f, -0.8f, 1.5f, R, R, R, R, R, R);
		m.box(-1.2f, -4.6f + bob, -1.15f, 1.2f, -2.2f, -1.1f, Y);
		// Head, tilting side to side while idle.
		float tilt = idle > 2f ? wave(time, 1.1f, 0f) * 0.25f : wave(time, 5f, 0f) * 0.06f;
		m.turn(0f, -5.4f + bob, 0f, 0f, 0f, tilt);
		m.box(-1.5f, -8.6f + bob, -1.6f, 1.5f, -5.2f + bob, 1.2f, R, R, R, R, R, R);
		m.box(-1.2f, -7.2f + bob, -1.7f, -0.4f, -6.4f + bob, -1.6f, W); // eyes
		m.box(0.4f, -7.2f + bob, -1.7f, 1.2f, -6.4f + bob, -1.6f, W);
		m.box(-0.9f, -7f + bob, -1.75f, -0.6f, -6.6f + bob, -1.7f, D);
		m.box(0.6f, -7f + bob, -1.75f, 0.9f, -6.6f + bob, -1.7f, D);
		m.box(-0.7f, -6.4f + bob, -2.8f, 0.7f, -5.2f + bob, -1.6f, W);   // beak
		m.box(-0.5f, -5.6f + bob, -3.2f, 0.5f, -4.6f + bob, -2.6f, BK);
		m.box(-0.5f, -9.4f + bob, -0.2f, 0.5f, -8.6f + bob, 0.8f, Y);    // crest
		m.still();
		// Wings: folded, flapping hard while you move.
		float flap = moving > 0.1f ? wave(time, 14f, 0f) * 0.9f + 0.4f : (idle > 5f && wave(time, 0.6f, 0f) > 0.9f ? wave(time, 12f, 0f) * 0.5f : 0f);
		m.turn(-1.5f, -4.8f + bob, 0.2f, 0f, 0f, flap);
		m.box(-2.1f, -4.8f + bob, -0.4f, -1.5f, -1.2f + bob, 1.4f, B);
		m.turn(1.5f, -4.8f + bob, 0.2f, 0f, 0f, -flap);
		m.box(1.5f, -4.8f + bob, -0.4f, 2.1f, -1.2f + bob, 1.4f, B);
		m.still();
		// Long tail feathers.
		float sw = wave(time, 2f, 0.4f) * 0.15f;
		m.turn(0f, -1.6f, 1.4f, 0f, sw, 0f);
		m.box(-0.9f, -1.8f, 1.4f, -0.1f, -0.8f, 6.4f, R);
		m.box(0.1f, -1.8f, 1.4f, 0.9f, -0.8f, 6.2f, B);
		m.box(-0.4f, -1.6f, 1.4f, 0.4f, -0.8f, 6.8f, G);
		m.still();
	}

	/** A chick in half an egg shell: it sinks down to nap when you stand still and pops up and flaps when you move. */
	private static void chick(Mesh m, float time, float moving, float idle) {
		int Yl = 22, Sh = 23, Sd = 24, BK = 21, D = 2;
		float up = idle < 3f ? 1f : Math.max(0f, 1f - (idle - 3f) / 1.2f);
		float sink = (1f - up) * 2.6f;
		float peck = idle > 1.5f && idle < 3f ? Math.max(0f, wave(time, 6f, 0f)) * 0.5f : 0f;
		// The chick.
		m.turn(0f, -3.2f + sink, 0f, peck, 0f, 0f);
		m.box(-2.4f, -8.6f + sink, -2.4f, 2.4f, -2.6f + sink, 2.4f, Yl, Yl, Yl, Yl, Yl, Yl);
		m.box(-1.5f, -6.8f + sink, -2.5f, -0.7f, -6f + sink, -2.45f, D); // eyes
		m.box(0.7f, -6.8f + sink, -2.5f, 1.5f, -6f + sink, -2.45f, D);
		m.box(-0.7f, -5.9f + sink, -3.4f, 0.7f, -5f + sink, -2.4f, BK);   // beak
		m.box(-0.4f, -9.8f + sink, -0.2f, 0.4f, -8.6f + sink, 0.6f, Yl);   // tuft
		m.still();
		if (up > 0.5f) {
			float flap = moving > 0.1f ? wave(time, 12f, 0f) * 0.8f + 0.3f : wave(time, 1.5f, 0f) * 0.1f;
			m.turn(-2.4f, -6f, 0f, 0f, 0f, flap);
			m.box(-3.4f, -6f, -1.2f, -2.4f, -3.6f, 1.2f, Yl);
			m.turn(2.4f, -6f, 0f, 0f, 0f, -flap);
			m.box(2.4f, -6f, -1.2f, 3.4f, -3.6f, 1.2f, Yl);
			m.still();
		}
		// The shell, with a zigzag top edge.
		m.box(-3.2f, -3.2f, -3.2f, 3.2f, 0f, 3.2f, Sh, Sh, Sh, Sh, Sd, Sd);
		for (int i = 0; i < 4; i++) {
			float x0 = -3.2f + i * 1.6f;
			if (i % 2 == 0) {
				m.box(x0, -4.4f, -3.2f, x0 + 1.6f, -3.2f, -2.4f, Sh);
				m.box(x0, -4.4f, 2.4f, x0 + 1.6f, -3.2f, 3.2f, Sh);
			} else {
				m.box(x0, -3.9f, -3.2f, x0 + 1.6f, -3.2f, -2.4f, Sh);
				m.box(x0, -3.9f, 2.4f, x0 + 1.6f, -3.2f, 3.2f, Sh);
			}
		}
	}

	/** A bobble head: a small body and a big head, both taken from the skin, on a springy neck. */
	private static void bobbleSkin(Mesh m, Pets.Choice skin, float time, float moving) {
		int texH = skin.height;
		boolean modern = texH == 64;
		// Little body sitting on the head, legs out in front.
		m.skinBox(-3f, -6f, -1.5f, 3f, 0f, 1.5f, 16, 16, 8, 12, 4, false, 0f, texH);
		if (modern) m.skinBox(-3f, -6f, -1.5f, 3f, 0f, 1.5f, 16, 32, 8, 12, 4, false, 0.2f, texH);
		for (int side = 0; side < 2; side++) {
			float x0 = side == 0 ? -3f : 0f;
			m.turn(x0 + 1.5f, 0f, 0f, -1.45f, 0f, 0f);
			m.skinBox(x0, 0f, -1.5f, x0 + 3f, 4.5f, 1.5f, 0, 16, 4, 12, 4, false, 0f, texH);
			m.still();
		}
		m.skinBox(-5f, -5.6f, -1.2f, -3f, -1.2f, 1.2f, 40, 16, 4, 12, 4, false, 0f, texH);
		m.skinBox(3f, -5.6f, -1.2f, 5f, -1.2f, 1.2f, modern ? 32 : 40, modern ? 48 : 16, 4, 12, 4, !modern, 0f, texH);
		// The springy neck: thin rings that lean with the bobbing.
		float nod = wave(time, 3.1f, 0f) * (0.16f + 0.18f * moving), roll = wave(time, 2.3f, 1.4f) * (0.12f + 0.1f * moving);
		for (int i = 0; i < 4; i++) {
			float y = -6f - i * 0.9f;
			m.turn(0f, -6f, 0f, nod * (i + 1) / 4f, 0f, roll * (i + 1) / 4f);
			m.skinBox(-1.3f, y - 0.5f, -1.3f, 1.3f, y, 1.3f, 20, 20, 2, 1, 2, false, 0f, texH);
		}
		// The big head swinging on top.
		m.turn(0f, -6f, 0f, nod, 0f, roll);
		float hy = -9.8f;
		m.skinBox(-4.5f, hy - 9f, -4.5f, 4.5f, hy, 4.5f, 0, 0, 8, 8, 8, false, 0f, texH);
		m.skinBox(-4.5f, hy - 9f, -4.5f, 4.5f, hy, 4.5f, 32, 0, 8, 8, 8, false, 0.6f, texH);
		m.still();
	}

	/** A tiny copy of the skin, sitting on the head with its legs out front and waving now and then. */
	private static void mini(Mesh m, Pets.Choice skin, float time, float moving) {
		int texH = skin.height;
		boolean modern = texH == 64, slim = skin.slim;
		float s = 0.42f; // size of the whole figure
		float bob = wave(time, 2f, 0f) * 0.2f;
		float aw = slim ? 3f : 4f;
		// Everything is built in the figure's own pixels then shrunk: pose to sit with the hips at the top of the head.
		float hip = 0f;
		scaleBegin(m, s);
		// Body.
		m.skinBox(-4f, hip - 12f, -2f, 4f, hip, 2f, 16, 16, 8, 12, 4, false, 0f, texH);
		if (modern) m.skinBox(-4f, hip - 12f, -2f, 4f, hip, 2f, 16, 32, 8, 12, 4, false, 0.25f, texH);
		// Head.
		float tilt = wave(time, 1.1f, 0.6f) * 0.08f;
		m.turn(0, hip - 12f, 0, 0, 0, tilt);
		m.skinBox(-4f, hip - 20f + bob, -4f, 4f, hip - 12f + bob, 4f, 0, 0, 8, 8, 8, false, 0f, texH);
		m.skinBox(-4f, hip - 20f + bob, -4f, 4f, hip - 12f + bob, 4f, 32, 0, 8, 8, 8, false, 0.5f, texH);
		m.still();
		// Arms: the right one waves.
		float wv = Math.max(0f, wave(time, 1.4f, 0f)) ;
		m.turn(-4f, hip - 11f, 0, 0, 0, wv > 0.3f ? -2.3f - 0.0f + wave(time, 7f, 0f) * 0.3f : -0.15f);
		m.skinBox(-4f - aw, hip - 12f, -2f, -4f, hip, 2f, 40, 16, (int) aw, 12, 4, false, 0f, texH);
		if (modern) m.skinBox(-4f - aw, hip - 12f, -2f, -4f, hip, 2f, 40, 32, (int) aw, 12, 4, false, 0.25f, texH);
		m.turn(4f, hip - 11f, 0, 0, 0, 0.15f);
		if (modern) {
			m.skinBox(4f, hip - 12f, -2f, 4f + aw, hip, 2f, 32, 48, (int) aw, 12, 4, false, 0f, texH);
			m.skinBox(4f, hip - 12f, -2f, 4f + aw, hip, 2f, 48, 48, (int) aw, 12, 4, false, 0.25f, texH);
		} else {
			m.skinBox(4f, hip - 12f, -2f, 4f + aw, hip, 2f, 40, 16, (int) aw, 12, 4, true, 0f, texH);
		}
		m.still();
		// Legs stuck out in front, swinging a little.
		for (int side = 0; side < 2; side++) {
			float x0 = side == 0 ? -4f : 0f, swing = wave(time, 3f, (float) (side * Math.PI)) * 0.12f;
			m.turn(x0 + 2f, hip, 0, -1.45f + swing, 0, 0);
			if (side == 0) {
				m.skinBox(x0, hip, -2f, x0 + 4f, hip + 12f, 2f, 0, 16, 4, 12, 4, false, 0f, texH);
				if (modern) m.skinBox(x0, hip, -2f, x0 + 4f, hip + 12f, 2f, 0, 32, 4, 12, 4, false, 0.25f, texH);
			} else if (modern) {
				m.skinBox(x0, hip, -2f, x0 + 4f, hip + 12f, 2f, 16, 48, 4, 12, 4, false, 0f, texH);
				m.skinBox(x0, hip, -2f, x0 + 4f, hip + 12f, 2f, 0, 48, 4, 12, 4, false, 0.25f, texH);
			} else {
				m.skinBox(x0, hip, -2f, x0 + 4f, hip + 12f, 2f, 0, 16, 4, 12, 4, true, 0f, texH);
			}
			m.still();
		}
		scaleEnd(m);
	}

	private static void scaleBegin(Mesh m, float s) {
		m.pose.pose().scale(s);
	}

	private static void scaleEnd(Mesh m) {
		// The mesh's pose is only used inside this one geometry callback, so nothing needs undoing.
	}
}
