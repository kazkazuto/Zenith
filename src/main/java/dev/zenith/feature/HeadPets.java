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
	public static final String[] BUILT_IN = {"cat", "dragon", "sleepy", "parrot", "chick", "chicken", "fox", "wolf"};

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

	/** The color choices (texture names) a built-in pet has, empty for the others. */
	public static java.util.List<String> variants(String key) {
		return key == null || key.isEmpty() || !VanillaPets.handles(key) ? java.util.List.of() : VanillaPets.variants(VanillaPets.base(key));
	}

	public static String baseOf(String key) {
		return VanillaPets.handles(key) ? VanillaPets.base(key) : key;
	}

	public static String variantOf(String key) {
		return VanillaPets.handles(key) ? VanillaPets.variantOf(key) : "";
	}

	/** A readable name for a texture variant, like "british shorthair" from "cat_british_shorthair". */
	public static String variantLabel(String variant) {
		String v = variant;
		for (String pre : new String[]{"cat_", "fox_", "wolf_", "parrot_", "chicken_"}) if (v.startsWith(pre)) v = v.substring(pre.length());
		v = v.replace('_', ' ');
		return v.isEmpty() ? "Default" : Character.toUpperCase(v.charAt(0)) + v.substring(1);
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
		if (!key.contains("local:") && VanillaPets.handles(key) && key.contains(":")) key = key.substring(0, key.indexOf(':'));
		return switch (key) {
			case "cat" -> "Cat";
			case "dragon" -> "Baby ender dragon";
			case "sleepy" -> "Sleepy cat (naps when you stand still)";
			case "parrot" -> "Parrot (perched)";
			case "chick" -> "Baby chick";
			case "chicken" -> "Chicken";
			case "fox" -> "Fox";
			case "wolf" -> "Wolf";
			case "bobble" -> "Bobble head";
			default -> key;
		};
	}

	/** Which tab a pet belongs to: 0 the built-in ones, 1 bobble heads, 2 skin pets. */
	public static int tabOf(String key) {
		if (key != null && key.startsWith("bobble:")) return 1;
		if (key != null && key.startsWith("skin:")) return 2;
		return 0;
	}

	public static java.util.List<String> options(int tab) {
		java.util.List<String> out = new java.util.ArrayList<>();
		if (tab == 0) {
			out.add("");
			for (String k : BUILT_IN) out.add(k);
		} else {
			for (Pets.Choice c : Pets.choices()) if (c.skin) out.add((tab == 1 ? "bobble:" : "skin:") + c.key);
		}
		return out;
	}

	/** Steps through one tab's pets only. */
	public static void cycleIn(int tab, int step) {
		java.util.List<String> all = options(tab);
		if (all.isEmpty()) return;
		int at = all.indexOf(Config.get().headPet);
		Config.get().headPet = at < 0 ? all.get(step >= 0 ? 0 : all.size() - 1) : all.get(Math.floorMod(at + step, all.size()));
		Config.save();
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
	/** The preview pet naps while this is on (the Nap button, or after turning the sleeping angle). */
	public static boolean previewNap;

	// ------------------------------------------------------------------ drawing

	public static void submit(PoseStack pose, SubmitNodeCollector collector, int light, AvatarRenderState state) {
		if (state.isInvisible) return;
		String kind = kindFor(state);
		if (kind == null || kind.isEmpty()) return;
		float[] head = HEADS.get(state.id);
		if (head == null) return;
		RenderType type;
		Pets.Choice skin = null;
		if (kind.startsWith("skin:") || kind.startsWith("bobble:")) {
			skin = Pets.find(kind.substring(kind.indexOf(':') + 1));
			if (skin == null || !skin.skin || skin.texture == null) return;
			type = RenderTypes.entityCutout(skin.texture);
		} else if (VanillaPets.handles(kind)) {
			type = RenderTypes.entityCutout(VanillaPets.texture(kind));
		} else {
			type = RenderTypes.entityCutout(palette());
		}
		final Pets.Choice skinFinal = skin;
		Minecraft mcNow = Minecraft.getInstance();
		boolean own = state.id == PREVIEW_ID || (mcNow.player != null && state.id == mcNow.player.getId());
		int pct = tabOf(kind) == 1 ? Config.get().headPetSizeBobble : tabOf(kind) == 2 ? Config.get().headPetSizeSkin : Config.get().headPetSize;
		float size = (own ? pct : 100) / 100f * 0.55f;
		float time = (Util.getMillis() % 1_000_000L) / 1000f + state.id * 0.31f;
		float moving = Math.min(1f, Math.max(Math.abs(state.capeFlap) / 25f, state.walkAnimationSpeed));
		long nowMs = Util.getMillis();
		if (moving > 0.05f) LAST_MOVE.put(state.id, nowMs);
		else LAST_MOVE.putIfAbsent(state.id, nowMs);
		final float idle = state.id == PREVIEW_ID ? (previewNap ? 30f : 0f) : (nowMs - LAST_MOVE.get(state.id)) / 1000f;
		pose.pushPose();
		// The same placement the game gives the head part, then up onto the top of it.
		pose.translate(head[0] / 16f, head[1] / 16f, head[2] / 16f);
		pose.mulPose(new Quaternionf().rotationZYX(head[5], head[4], head[3]));
		if (head[6] != 1f) pose.scale(head[6], head[6], head[6]);
		pose.translate(0f, -8f / 16f, 0f);
		pose.scale(size, size, size);
		collector.submitCustomGeometry(pose, type, (p, vc) -> {
			if (VanillaPets.handles(kind)) {
				VanillaPets.draw(kind, state.id, p, vc, light, time, moving, idle);
				return;
			}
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
			0xFFC98F52, 0xFF8A5528, 0xFFEBCB97, 0xFFE89AA2, 0xFFD4707C, 0xFF7CC850, 0xFF1A1410, 0xFFFFFFFF, // 0-7 tabby: fur, stripe, light, pink, nose, green eyes, dark, white
			0xFFAE733A,                                                                                         // 8 tabby shade
			0xFF8E56D6, 0xFF5B3394, 0xFFC9A4F2, 0xFFF0D0F8, 0xFFF3E6C8, 0xFFFFD43B, 0xFFB27AEC, 0xFFFF8A1F,    // 9-16 dragon: purple, dark, light, belly, horn, eye, wing, fire
			0xFFFFD84A, 0xFFEFE8D8,                                                                             // 17-18 fire yellow, claw
			0xFFD8322B, 0xFFF2C230, 0xFF2F6FD6, 0xFF3FA34D, 0xFF2B2622, 0xFFEDE6D6, 0xFF7A6F66,                 // 19-25 parrot: red, yellow, blue, green, beak, face, foot
			0xFFFFE066, 0xFFF2C233, 0xFFE88A2E, 0xFFF4EEDC, 0xFFD9CFB4, 0xFF8A7F68,                             // 26-31 chick: yellow, shade, beak, shell, shell shade, crack
			0xFF7FD0F0, 0xFFFFC857                                                                              // 32-33 snore blue, note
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

	// Colour numbers, in the same order as COLORS.
	private static final int TAB = 0, TAB_D = 1, TAB_L = 2, PINK = 3, NOSE = 4, EYE_G = 5, DARK = 6, WHITE = 7, TAB_M = 8;
	private static final int DR = 9, DR_D = 10, DR_L = 11, DR_BELLY = 12, DR_HORN = 13, DR_EYE = 14, DR_WING = 15, FIRE_O = 16, FIRE_Y = 17, DR_CLAW = 18;
	private static final int PR_RED = 19, PR_YEL = 20, PR_BLUE = 21, PR_GREEN = 22, PR_BEAK = 23, PR_FACE = 24, PR_FOOT = 25;
	private static final int CK = 26, CK_D = 27, CK_BEAK = 28, SHELL = 29, SHELL_D = 30, SHELL_CRACK = 31, ZBLUE = 32, NOTE = 33;

	/** Draws a box and its mirror image on the other side (x written for the negative side). */
	private static void mirror(Mesh m, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
		m.box(x0, y0, z0, x1, y1, z1, c);
		m.box(-x1, y0, z0, -x0, y1, z1, c);
	}

	/** 0 to 1: how shut the eyes are. A quick blink every few seconds. */
	private static float blink(float time, float period, float phase) {
		float t = (time / period + phase) % 1f;
		return t < 0.05f ? (float) Math.sin(Math.PI * t / 0.05f) : 0f;
	}

	/** Slow, occasional looking around: swings one way, pauses, swings back. */
	private static float lookAround(float time, float phase) {
		return wave(time, 0.5f, phase) * Math.max(0f, wave(time, 0.17f, phase * 3f) + 0.15f) * 0.45f;
	}

	/** A Minecraft-style tabby cat sitting up: long tail, striped fur, green eyes, ears that twitch, whiskers. */
	private static void cat(Mesh m, float time, float moving) {
		float br = wave(time, 1.8f, 0f) * 0.14f;
		float yaw = lookAround(time, 0f), tilt = wave(time, 0.9f, 1f) * 0.05f + yaw * 0.15f;
		float nod = wave(time, 1.8f, 0.6f) * 0.03f;
		float bl = blink(time, 3.7f, 0.1f);
		// Body: a tall loaf with stripes across the back and a light chest.
		m.box(-2.2f, -5.2f + br, 0.3f, 2.2f, -0.5f, 4.6f, TAB, TAB_M, TAB, TAB, TAB, TAB_L);
		for (int i = 0; i < 3; i++) m.box(-2.3f, -5.3f + br, 0.9f + i * 1.2f, 2.3f, -4.1f + br, 1.4f + i * 1.2f, TAB_D);
		m.box(-1.4f, -4.7f + br, 0.15f, 1.4f, -1.0f, 0.35f, TAB_L);
		m.box(-0.5f, -4.7f + br, 0.1f, 0.5f, -3.9f, 0.2f, TAB_L); // chest tuft
		// Haunches with stripes, and the back paws sticking out front.
		mirror(m, -3.4f, -3.6f, 1.2f, -2.0f, 0f, 4.8f, TAB_M);
		mirror(m, -3.5f, -3.1f, 1.6f, -3.35f, -2.6f, 4.4f, TAB_D);
		mirror(m, -3.5f, -1.9f, 1.6f, -3.35f, -1.4f, 4.4f, TAB_D);
		mirror(m, -3.2f, -0.7f, 0.1f, -1.9f, 0f, 1.6f, TAB_L);
		// Front legs and paws.
		mirror(m, -1.9f, -4.0f, -0.9f, -0.6f, -0.7f, 0.5f, TAB);
		mirror(m, -1.95f, -0.8f, -1.2f, -0.55f, 0f, 0.55f, TAB_L);
		mirror(m, -1.4f, -0.45f, -1.25f, -1.3f, 0f, -1.15f, TAB_D); // toe lines
		mirror(m, -1.05f, -0.45f, -1.25f, -0.95f, 0f, -1.15f, TAB_D);
		// Tail: curls up behind and swishes, stripes on every other piece.
		float sway = wave(time, 2.2f, 0f) * (0.3f + 0.25f * moving) + wave(time, 0.8f, 1f) * 0.12f;
		float[] tz = {5.3f, 6.7f, 7.8f, 8.4f, 8.5f}, ty = {-1.2f, -1.4f, -2.3f, -3.6f, -4.9f}, tw = {0.7f, 0.65f, 0.6f, 0.55f, 0.5f};
		for (int i = 0; i < 5; i++) {
			m.turn(0f, -1.2f, 4.6f, 0f, sway * (i + 1) / 5f, 0f);
			float h = i < 2 ? 0.7f : 0.75f;
			int col = i == 4 ? TAB_D : (i % 2 == 1 ? TAB_D : TAB);
			m.box(-tw[i], ty[i] - h, tz[i] - 0.8f, tw[i], ty[i] + h, tz[i] + 0.8f, col);
		}
		m.still();
		// Head: pivots at the neck so it can look around.
		m.turn(0f, -5.0f, -1.0f, nod, yaw, tilt);
		m.box(-2.7f, -9.6f, -3.5f, 2.7f, -5.0f, 1.0f, TAB, TAB_M, TAB, TAB, TAB, TAB_L);
		m.box(-0.35f, -9.75f, -3.55f, 0.35f, -8.4f, -3.4f, TAB_D);          // forehead stripes
		m.box(-0.35f, -9.7f, -3.5f, 0.35f, -9.55f, 0.6f, TAB_D);
		mirror(m, -1.7f, -9.7f, -3.55f, -1.2f, -8.7f, -3.4f, TAB_D);
		mirror(m, -1.7f, -9.7f, -3.5f, -1.2f, -9.55f, 0.6f, TAB_D);
		mirror(m, -2.85f, -8.4f, -3.2f, -2.7f, -7.9f, -1.6f, TAB_D);        // cheek stripes
		mirror(m, -2.85f, -7.5f, -3.2f, -2.7f, -7.0f, -1.6f, TAB_D);
		mirror(m, -2.85f, -6.4f, -3.3f, -2.7f, -5.1f, -1.6f, TAB_L);        // cheek tufts
		m.box(-1.6f, -7.0f, -4.3f, 1.6f, -5.2f, -3.45f, TAB_L);             // muzzle
		m.box(-1.0f, -5.3f, -4.1f, 1.0f, -4.9f, -3.5f, TAB_L);              // chin
		m.box(-0.6f, -6.9f, -4.45f, 0.6f, -6.3f, -4.3f, NOSE);              // nose
		m.box(-0.1f, -6.3f, -4.42f, 0.1f, -5.75f, -4.34f, DARK);            // mouth
		mirror(m, -0.95f, -5.85f, -4.4f, -0.1f, -5.7f, -4.33f, DARK);
		// Eyes: green with a slit pupil and a shine; the lid comes down on a blink.
		float slit = 0.4f + 0.12f * wave(time, 0.6f, 0f);
		mirror(m, -2.2f, -8.1f, -3.62f, -0.8f, -6.7f, -3.52f, EYE_G);
		mirror(m, -1.5f - slit / 2f, -7.95f, -3.67f, -1.5f + slit / 2f, -6.85f, -3.6f, DARK);
		mirror(m, -2.0f, -8.0f, -3.7f, -1.75f, -7.7f, -3.66f, WHITE);
		if (bl > 0f) mirror(m, -2.25f, -8.15f, -3.72f, -0.75f, -8.15f + 1.5f * bl, -3.68f, TAB);
		// Ears: each twitches now and then, with pink inside.
		for (int side = 0; side < 2; side++) {
			float tw2 = Math.max(0f, wave(time, 0.7f + side * 0.23f, 2f + side * 1.7f) - 0.82f) * 3f * (side == 0 ? -1f : 1f);
			float x0 = side == 0 ? -2.6f : 1.2f, x1 = side == 0 ? -1.2f : 2.6f;
			m.turn((x0 + x1) / 2f, -9.4f, -1.5f, 0f, 0f, tw2 * 0.45f);
			m.box(x0, -10.5f, -2.3f, x1, -9.4f, -0.9f, TAB);
			m.box(x0 + 0.3f, -11.4f, -2.1f, x1 - 0.3f, -10.5f, -1.2f, TAB_D);
			m.box(x0 + 0.3f, -10.4f, -2.35f, x1 - 0.3f, -9.55f, -2.3f, PINK);
			m.still();
			m.turn(0f, -5.0f, -1.0f, nod, yaw, tilt);
		}
		// Whiskers: three each side with a little twitch.
		float wt = wave(time, 3f, 0f) * 0.04f;
		for (int side = 0; side < 2; side++) {
			float s = side == 0 ? -1f : 1f;
			for (int k = 0; k < 3; k++) {
				float y = -6.5f + k * 0.5f;
				m.turn(s * 1.6f, y, -3.5f, 0f, 0f, s * (wt + (k - 1) * 0.12f));
				m.box(Math.min(s * 1.6f, s * 4.4f), y - 0.06f, -3.55f, Math.max(s * 1.6f, s * 4.4f), y + 0.06f, -3.4f, WHITE);
				m.still();
				m.turn(0f, -5.0f, -1.0f, nod, yaw, tilt);
			}
		}
		m.still();
	}

	/** An Essentials-style baby dragon: big head with horns and big eyes, folded wings that flutter, a spade tail, and a little puff of fire. */
	private static void dragon(Mesh m, float time, float moving) {
		float br = wave(time, 1.7f, 0f) * 0.14f;
		float yaw = lookAround(time, 1.3f), tilt = wave(time, 0.8f, 0.4f) * 0.06f;
		float bl = blink(time, 4.3f, 0.35f);
		// Body, belly plates and back spikes.
		m.box(-2.6f, -5.0f + br, -0.6f, 2.6f, -0.3f, 3.8f, DR, DR_D, DR, DR, DR, DR_L);
		m.box(-1.9f, -4.5f + br, -0.68f, 1.9f, -0.8f, -0.58f, DR_BELLY);
		for (int i = 0; i < 4; i++) m.box(-1.9f, -4.2f + i * 0.9f + br * 0.5f, -0.72f, 1.9f, -3.95f + i * 0.9f + br * 0.5f, -0.62f, DR_L);
		for (int i = 0; i < 4; i++) {
			float z = 0.2f + i * 1.0f, h = 1.0f - i * 0.12f;
			m.box(-0.4f, -5.0f - h + br, z, 0.4f, -4.9f + br, z + 0.7f, DR_D);
			m.box(-0.25f, -5.0f - h - 0.3f + br, z + 0.1f, 0.25f, -5.0f - h + br, z + 0.6f, DR_HORN);
		}
		// Legs: arms with claws in front, chunky back legs.
		mirror(m, -2.5f, -2.6f, -0.5f, -1.0f, 0f, 1.1f, DR_D);
		mirror(m, -2.5f, -0.7f, -1.1f, -1.0f, 0f, -0.45f, DR_BELLY);
		for (int k = 0; k < 3; k++) mirror(m, -2.4f + k * 0.5f, -0.5f, -1.3f, -2.1f + k * 0.5f, 0f, -1.1f, DR_CLAW);
		mirror(m, -3.4f, -3.6f, 1.5f, -1.9f, 0f, 4.0f, DR);
		mirror(m, -3.3f, -0.8f, 0.4f, -1.9f, 0f, 1.6f, DR_D);
		// Neck.
		m.box(-1.5f, -6.2f, -1.7f, 1.5f, -4.2f, 0.6f, DR);
		// Wings: folded back, fluttering gently, flapping hard when you move.
		float flap = moving > 0.1f ? wave(time, 7f, 0f) * 0.6f + 0.15f : wave(time, 1.4f, 0f) * 0.1f + Math.max(0f, wave(time, 0.35f, 0f) - 0.7f) * 1.6f;
		for (int side = 0; side < 2; side++) {
			float s = side == 0 ? 1f : -1f;
			m.turn(s * 2.4f, -4.5f, 1.0f, 0f, s * 0.35f, s * (flap - 0.1f));
			wingBox(m, s, -5.6f, -4.8f, 0.6f, -2.4f, -4.2f, 1.4f, DR_D);
			wingBox(m, s, -8.6f, -5.4f, 0.7f, -5.6f, -4.7f, 1.3f, DR_D);
			wingBox(m, s, -9.0f, -5.5f, 0.6f, -8.5f, -5.0f, 1.4f, DR_HORN);   // wing claw
			wingBox(m, s, -8.6f, -5.0f, 0.9f, -8.1f, -1.8f, 1.2f, DR_D);       // finger bones
			wingBox(m, s, -6.9f, -4.8f, 0.9f, -6.4f, -1.4f, 1.2f, DR_D);
			wingBox(m, s, -5.2f, -4.6f, 0.9f, -4.7f, -1.9f, 1.2f, DR_D);
			wingBox(m, s, -8.1f, -4.9f, 0.95f, -6.9f, -1.9f, 1.05f, DR_WING);  // membrane
			wingBox(m, s, -6.4f, -4.7f, 0.95f, -5.2f, -1.6f, 1.05f, DR_WING);
			wingBox(m, s, -4.7f, -4.5f, 0.95f, -2.6f, -2.0f, 1.05f, DR_WING);
			m.still();
		}
		// Tail: six pieces tapering to a spade, swaying.
		float sway = wave(time, 1.9f, 0.5f) * (0.35f + 0.2f * moving) + wave(time, 0.7f, 2f) * 0.1f;
		for (int i = 0; i < 6; i++) {
			m.turn(0f, -1.4f, 3.6f, 0f, sway * (i + 1) / 6f, 0f);
			float half = 1.2f - i * 0.15f, z0 = 3.6f + i * 1.45f;
			m.box(-half, -1.4f - half * 0.8f - i * 0.05f, z0, half, -1.4f + half * 0.6f, z0 + 1.45f, i % 2 == 0 ? DR : DR_D, DR_D, DR, DR, DR, DR_L);
			if (i < 5) m.box(-0.2f, -1.4f - half * 0.8f - 0.55f - i * 0.05f, z0 + 0.3f, 0.2f, -1.4f - half * 0.8f - i * 0.05f, z0 + 1.1f, DR_HORN);
		}
		m.box(-1.5f, -1.9f, 12.0f, 1.5f, -1.5f, 13.4f, DR_L);   // spade tip
		m.box(-0.5f, -1.9f, 13.4f, 0.5f, -1.5f, 14.2f, DR_L);
		m.still();
		// Head on a pivot: big, with a snout, brow ridges, horns, fins and large eyes.
		m.turn(0f, -5.4f, -1.2f, wave(time, 1.7f, 0.6f) * 0.03f, yaw, tilt);
		m.box(-3.0f, -10.4f, -4.0f, 3.0f, -5.2f, 1.0f, DR, DR_D, DR, DR, DR, DR_L);
		m.box(-1.8f, -7.6f, -6.2f, 1.8f, -5.4f, -3.9f, DR, DR, DR, DR, DR_L, DR_L);
		m.box(-1.4f, -5.6f, -6.0f, 1.4f, -5.2f, -3.9f, DR_BELLY);           // lower jaw
		mirror(m, -1.1f, -7.1f, -6.3f, -0.55f, -6.6f, -6.2f, DR_D);         // nostrils
		m.box(-1.6f, -6.0f, -6.25f, 1.6f, -5.85f, -6.15f, DR_D);            // smile
		mirror(m, -1.3f, -5.9f, -6.3f, -1.0f, -5.5f, -6.2f, WHITE);         // little teeth
		mirror(m, -0.4f, -5.9f, -6.3f, -0.1f, -5.55f, -6.2f, WHITE);
		mirror(m, -2.9f, -9.5f, -4.2f, -0.8f, -9.0f, -3.98f, DR_D);         // brow ridges
		mirror(m, -2.6f, -9.0f, -4.12f, -1.0f, -7.4f, -4.02f, DR_EYE);      // eyes
		mirror(m, -1.95f, -8.9f, -4.18f, -1.55f, -7.5f, -4.12f, DARK);      // slit pupils
		mirror(m, -2.4f, -8.8f, -4.22f, -2.05f, -8.4f, -4.18f, WHITE);      // shine
		if (bl > 0f) mirror(m, -2.65f, -9.05f, -4.25f, -0.95f, -9.05f + 1.7f * bl, -4.2f, DR);
		// Horns curve back, with a crest between them and fins at the cheeks.
		mirror(m, -2.7f, -12.0f, -1.4f, -1.6f, -10.3f, -0.2f, DR_HORN);
		mirror(m, -2.5f, -13.0f, -0.4f, -1.7f, -12.0f, 0.7f, DR_HORN);
		mirror(m, -2.35f, -13.4f, 0.5f, -1.85f, -12.8f, 1.5f, DR_CLAW);
		m.box(-0.4f, -11.2f, -2.4f, 0.4f, -10.4f, -0.4f, DR_D);
		m.box(-0.3f, -11.9f, -1.9f, 0.3f, -11.2f, -0.8f, DR_HORN);
		float fin = wave(time, 2.6f, 0f) * 0.1f;
		for (int side = 0; side < 2; side++) {
			float s = side == 0 ? 1f : -1f;
			m.turn(s * 3.0f, -7f, 0f, 0f, 0f, s * fin);
			m.box(Math.min(s * 3.0f, s * 4.7f), -8.6f, -1.8f, Math.max(s * 3.0f, s * 4.7f), -6.0f, 0.6f, DR_WING);
			m.box(Math.min(s * 3.0f, s * 4.9f), -7.8f, -1.2f, Math.max(s * 3.0f, s * 4.9f), -7.2f, 0.0f, DR_D);
			m.still();
			m.turn(0f, -5.4f, -1.2f, wave(time, 1.7f, 0.6f) * 0.03f, yaw, tilt);
		}
		// Now and then it huffs a little puff of fire.
		float ph = (time % 9f) / 9f;
		if (ph < 0.14f) {
			float t = ph / 0.14f;
			for (int k = 0; k < 6; k++) {
				float d = 0.5f + k * 0.22f, sz = (0.9f + k * 0.15f) * (1f - t * 0.6f) * Math.min(1f, t * 6f + 0.2f) * (1f - Math.max(0f, t - 0.7f) / 0.3f);
				if (sz <= 0.05f) continue;
				float z = -6.5f - t * 5.5f * d, y = -6.4f - t * 1.2f * d + wave(time, 12f, k) * 0.15f, x = wave(time, 9f, k * 2f) * 0.35f * t;
				m.box(x - sz / 2f, y - sz / 2f, z - sz / 2f, x + sz / 2f, y + sz / 2f, z + sz / 2f, k % 2 == 0 ? FIRE_O : FIRE_Y);
			}
		}
		m.still();
	}

	/** A box for the left wing (written with negative x); the right wing is its mirror image. */
	private static void wingBox(Mesh m, float s, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
		if (s > 0f) m.box(-x1, y0, z0, -x0, y1, z1, c);
		else m.box(x0, y0, z0, x1, y1, z1, c);
	}

	/** The tabby from above, curled up asleep when you stand still: head on its paws, tail wrapped round, breathing and snoring. */
	private static void sleepy(Mesh m, float time, float moving, float idle) {
		if (idle < 4f) {
			cat(m, time, moving);
			return;
		}
		float br = wave(time, 1.3f, 0f) * 0.2f;
		float twitch = Math.max(0f, wave(time, 0.6f, 1f) - 0.8f) * 3f;
		// A round loaf with stripes.
		m.box(-3.4f, -3.3f - br, -1.2f, 3.4f, 0f, 4.2f, TAB, TAB_M, TAB, TAB, TAB, TAB_L);
		for (int i = 0; i < 4; i++) m.box(-3.5f, -3.4f - br, -0.6f + i * 1.3f, 3.5f, -2.4f - br, -0.1f + i * 1.3f, TAB_D);
		mirror(m, -3.6f, -2.4f, 0.6f, -3.4f, 0f, 3.6f, TAB_M);
		// Tail wrapped round the front and side, tip flicking.
		m.box(3.4f, -2.2f, -2.8f, 4.5f, 0f, 4.2f, TAB);
		m.box(3.4f, -2.25f, -0.8f, 4.55f, 0f, -0.2f, TAB_D);
		m.box(3.4f, -2.25f, 1.6f, 4.55f, 0f, 2.2f, TAB_D);
		m.turn(3.9f, -1f, -2.8f, 0f, -0.25f + wave(time, 1.1f, 0f) * 0.1f - twitch * 0.2f, 0f);
		m.box(1.2f, -2.2f, -4.0f, 4.5f, 0f, -2.8f, TAB_D);
		m.still();
		// Head tucked down on the front paws.
		m.turn(0f, 0f, -3f, br * 0.05f, 0f, 0f);
		m.box(-2.7f, -4.1f, -6.0f, 2.7f, -0.2f, -1.4f, TAB, TAB_M, TAB, TAB, TAB, TAB_L);
		m.box(-0.35f, -4.2f, -6.05f, 0.35f, -3.2f, -5.9f, TAB_D);
		mirror(m, -1.7f, -4.2f, -6.05f, -1.2f, -3.4f, -5.9f, TAB_D);
		m.box(-1.5f, -2.3f, -6.8f, 1.5f, -0.4f, -5.9f, TAB_L);
		m.box(-0.55f, -2.4f, -6.95f, 0.55f, -1.8f, -6.8f, NOSE);
		m.box(-0.1f, -1.8f, -6.9f, 0.1f, -1.25f, -6.82f, DARK);
		mirror(m, -2.1f, -3.05f, -6.1f, -0.7f, -2.9f, -6.02f, DARK);        // closed eyes
		mirror(m, -2.2f, -2.95f, -6.12f, -1.9f, -2.7f, -6.04f, DARK);
		mirror(m, -2.6f, -4.9f, -3.2f, -1.3f, -4.1f, -1.9f, TAB);           // ears
		m.turn(2f, -4.5f, -2.5f, 0f, 0f, twitch * 0.5f);
		m.box(1.3f, -4.9f, -3.2f, 2.6f, -4.1f, -1.9f, TAB);
		m.still();
		m.turn(0f, 0f, -3f, br * 0.05f, 0f, 0f);
		mirror(m, -2.4f, -1.2f, -7.4f, -0.6f, 0f, -5.4f, TAB_L);            // paws
		mirror(m, -2.3f, -0.6f, -7.5f, -0.7f, 0f, -7.3f, TAB_D);
		m.still();
		// Snores floating up.
		for (int i = 0; i < 3; i++) {
			float ph = (time * 0.4f + i / 3f) % 1f, sz = 0.8f + ph * 1.0f;
			float zx = 2.2f + ph * 2.6f, zy = -4.8f - ph * 6f, zz = -3f;
			m.box(zx, zy, zz, zx + sz, zy + sz * 0.28f, zz + 0.3f, ZBLUE);
			m.box(zx, zy + sz * 0.72f, zz, zx + sz, zy + sz, zz + 0.3f, ZBLUE);
			m.box(zx + sz * 0.62f, zy, zz, zx + sz, zy + sz, zz + 0.3f, ZBLUE);
		}
	}

	/** A scarlet macaw perched on the edge of your head: flaps when you move, preens and whistles when you stand still. */
	private static void parrot(Mesh m, float time, float moving, float idle) {
		m.pose.pose().translate(2.2f / 16f, 0f, 0f);
		float bob = moving > 0.1f ? wave(time, 9f, 0f) * 0.35f : wave(time, 1.6f, 0f) * 0.12f;
		float bl = blink(time, 3.1f, 0.2f);
		float yaw = idle > 1.5f ? wave(time, 0.9f, 0f) * 0.5f : 0f;
		float tilt = idle > 2f ? wave(time, 1.1f, 0f) * 0.25f : wave(time, 5f, 0f) * 0.06f;
		// Claws gripping.
		mirror(m, -1.1f, -0.9f, -0.5f, -0.2f, 0f, 0.7f, PR_FOOT);
		mirror(m, -1.15f, -0.4f, -1.0f, -0.85f, 0f, -0.5f, PR_FOOT);
		mirror(m, -0.65f, -0.4f, -1.0f, -0.35f, 0f, -0.5f, PR_FOOT);
		// Body leaning back a little, with a yellow chest patch.
		m.turn(0f, 0f, 0f, 0.18f, 0f, 0f);
		m.box(-1.6f, -5.6f + bob, -1.2f, 1.6f, -0.9f, 1.6f, PR_RED);
		m.box(-1.2f, -4.8f + bob, -1.25f, 1.2f, -2.4f, -1.18f, PR_YEL);
		m.box(-1.2f, -3.6f + bob, -1.3f, 1.2f, -3.3f, -1.22f, PR_RED);      // feather rows
		m.box(-1.0f, -2.8f + bob, -1.3f, 1.0f, -2.5f, -1.22f, PR_RED);
		// Head turning, with a white face patch, big eyes and a hooked beak.
		m.turn(0f, -5.6f + bob, 0f, 0f, yaw, tilt);
		m.box(-1.6f, -8.8f + bob, -1.7f, 1.6f, -5.3f + bob, 1.3f, PR_RED);
		mirror(m, -1.4f, -7.8f, -1.75f, -0.15f, -6.3f, -1.68f, PR_FACE);
		mirror(m, -1.1f, -7.5f, -1.8f, -0.4f, -6.7f, -1.75f, DARK);
		mirror(m, -0.9f, -7.4f, -1.82f, -0.65f, -7.1f, -1.78f, WHITE);
		if (bl > 0f) mirror(m, -1.15f, -7.55f, -1.84f, -0.35f, -7.55f + 0.9f * bl, -1.8f, PR_FACE);
		m.box(-0.8f, -6.8f + bob, -3.0f, 0.8f, -5.7f + bob, -1.7f, PR_FACE);   // upper beak
		m.box(-0.55f, -6.1f + bob, -3.3f, 0.55f, -5.5f + bob, -2.6f, PR_BEAK);
		m.box(-0.5f, -5.6f + bob, -2.9f, 0.5f, -5.2f + bob, -1.9f, PR_BEAK);   // lower beak
		m.box(-0.5f, -9.8f + bob, -0.4f, 0.5f, -8.8f + bob, 0.9f, PR_YEL);     // crest
		m.box(-0.35f, -10.4f + bob, -0.1f, 0.35f, -9.8f + bob, 0.7f, PR_RED);
		m.still();
		// Wings: coloured stripes, flapping hard while you move, stretching now and then.
		float stretch = idle > 5f ? Math.max(0f, wave(time, 0.5f, 0f) - 0.85f) * 6f : 0f;
		float flap = moving > 0.1f ? wave(time, 14f, 0f) * 0.9f + 0.4f : stretch * 0.5f;
		for (int side = 0; side < 2; side++) {
			float s = side == 0 ? 1f : -1f;
			m.turn(s * 1.6f, -4.8f + bob, 0.2f, 0f, 0f, s * flap);
			float xa = Math.min(s * 1.6f, s * 2.3f), xb = Math.max(s * 1.6f, s * 2.3f);
			m.box(xa, -4.9f + bob, -0.5f, xb, -3.9f + bob, 1.6f, PR_RED);
			m.box(xa, -3.9f + bob, -0.5f, xb, -3.1f + bob, 1.7f, PR_YEL);
			m.box(xa, -3.1f + bob, -0.5f, xb, -1.2f + bob, 1.8f, PR_BLUE);
			m.box(xa, -1.4f + bob, 0.2f, xb, -0.9f + bob, 2.2f, PR_GREEN);
			m.still();
		}
		// Long tail feathers in a fan.
		float sw = wave(time, 2f, 0.4f) * 0.12f;
		for (int k = -2; k <= 2; k++) {
			m.turn(0f, -1.6f, 1.4f, 0f, sw + k * 0.1f, 0f);
			m.box(-0.35f, -1.9f, 1.4f, 0.35f, -0.8f, 6.8f - Math.abs(k) * 0.5f, k == 0 ? PR_BLUE : (k % 2 == 0 ? PR_RED : PR_YEL));
		}
		m.still();
		// A whistled note drifting up now and then.
		float note = idle > 3f ? (time * 0.3f) % 1f : 1f;
		if (note < 0.25f) {
			float t = note / 0.25f;
			float nx = 2.6f + t * 2f, ny = -10f - t * 3f, sz = 1f - t * 0.5f;
			m.box(nx, ny, -0.5f, nx + 0.5f * sz, ny + 1.6f * sz, -0.2f, NOTE);
			m.box(nx - 0.6f * sz, ny + 1.2f * sz, -0.5f, nx + 0.5f * sz, ny + 1.9f * sz, -0.2f, NOTE);
		}
	}

	/** A chick in half an egg shell: it sinks down to nap when you stand still and pops up, flapping, when you move. */
	private static void chick(Mesh m, float time, float moving, float idle) {
		float up = idle < 3f ? 1f : Math.max(0f, 1f - (idle - 3f) / 1.2f);
		float sink = (1f - up) * 2.8f;
		float bl = blink(time, 3.4f, 0.4f);
		float peep = idle > 1f && idle < 3f ? Math.max(0f, wave(time, 5f, 0f)) : 0f;
		float wobble = moving > 0.1f ? wave(time, 7f, 0f) * 0.06f : wave(time, 1.2f, 0f) * 0.015f;
		m.turn(0f, 0f, 0f, 0f, 0f, wobble);
		// The chick: round body with a fluffy tuft, wings, eyes with shine, an open-and-shut beak.
		m.turn(0f, -3.2f + sink, 0f, wave(time, 1.4f, 0f) * 0.03f - peep * 0.25f, 0f, wobble);
		m.box(-2.5f, -8.8f + sink, -2.5f, 2.5f, -2.6f + sink, 2.5f, CK, CK_D, CK, CK, CK, CK_D);
		m.box(-2.55f, -4.2f + sink, -2.4f, 2.55f, -3.9f + sink, 2.4f, CK_D);   // fluff band
		mirror(m, -1.7f, -7.0f, -2.56f, -0.8f, -5.9f, -2.5f, DARK);             // eyes
		mirror(m, -1.5f, -6.9f, -2.6f, -1.1f, -6.5f, -2.56f, WHITE);
		if (bl > 0f) mirror(m, -1.75f, -7.05f, -2.62f, -0.75f, -7.05f + 1.2f * bl, -2.58f, CK);
		mirror(m, -2.65f, -6.2f, -2.3f, -2.5f, -5.4f, -1.5f, PINK);              // blush
		m.box(-0.8f, -6.0f + sink, -3.3f, 0.8f, -5.4f + sink + 0f, -2.5f, CK_BEAK);                // upper beak
		m.box(-0.65f, -5.3f + sink + peep * 0.4f, -3.0f, 0.65f, -4.9f + sink + peep * 0.4f, -2.5f, CK_BEAK);   // lower beak
		m.box(-0.5f, -10.2f + sink, -0.4f, 0.5f, -8.8f + sink, 0.6f, CK);        // tuft
		m.box(-0.3f, -10.9f + sink, -0.1f, 0.3f, -10.2f + sink, 0.4f, CK_D);
		m.still();
		if (up > 0.5f) {
			float flap = moving > 0.1f ? wave(time, 12f, 0f) * 0.8f + 0.3f : wave(time, 1.5f, 0f) * 0.1f;
			for (int side = 0; side < 2; side++) {
				float s = side == 0 ? 1f : -1f;
				m.turn(s * 2.5f, -6f, 0f, 0f, 0f, s * flap);
				float xa = Math.min(s * 2.5f, s * 3.6f), xb = Math.max(s * 2.5f, s * 3.6f);
				m.box(xa, -6.2f, -1.4f, xb, -3.4f, 1.4f, CK_D);
				m.box(xa, -5.8f, -0.8f, xb, -3.0f, 0.8f, CK);
				m.still();
			}
			mirror(m, -1.4f, -2.8f, -0.6f, -0.6f, -2.5f, 0.6f, CK_BEAK);        // feet peeking over the rim
		}
		// The shell: cracked, with a zigzag top edge, rocking a little.
		m.turn(0f, 0f, 0f, 0f, 0f, wobble);
		m.box(-3.3f, -3.2f, -3.3f, 3.3f, 0f, 3.3f, SHELL, SHELL, SHELL, SHELL, SHELL_D, SHELL_D);
		mirror(m, -3.35f, -2.4f, -1.2f, -3.25f, -1.9f, 0.6f, SHELL_CRACK);    // cracks
		mirror(m, -3.35f, -1.6f, 0.2f, -3.25f, -1.1f, 1.8f, SHELL_CRACK);
		m.box(-1.4f, -2.2f, -3.35f, -0.7f, -1.6f, -3.25f, SHELL_CRACK);
		m.box(0.2f, -1.4f, -3.35f, 1.2f, -0.9f, -3.25f, SHELL_CRACK);
		for (int i = 0; i < 4; i++) {
			float x0 = -3.3f + i * 1.65f, hh = i % 2 == 0 ? 1.4f : 0.8f;
			m.box(x0, -3.2f - hh, -3.3f, x0 + 1.65f, -3.2f, -2.4f, SHELL);
			m.box(x0, -3.2f - hh, 2.4f, x0 + 1.65f, -3.2f, 3.3f, SHELL);
		}
		for (int i = 0; i < 3; i++) {
			float z0 = -2.4f + i * 1.6f, hh = i % 2 == 0 ? 0.8f : 1.4f;
			m.box(-3.3f, -3.2f - hh, z0, -2.4f, -3.2f, z0 + 1.6f, SHELL_D);
			m.box(2.4f, -3.2f - hh, z0, 3.3f, -3.2f, z0 + 1.6f, SHELL_D);
		}
		m.still();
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

	/** A tiny copy of the skin, sitting on the head with its legs out front, swaying a little. */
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
		// Arms hang still at the sides.
		m.turn(-4f, hip - 11f, 0, 0, 0, -0.12f);
		m.skinBox(-4f - aw, hip - 12f, -2f, -4f, hip, 2f, 40, 16, (int) aw, 12, 4, false, 0f, texH);
		if (modern) m.skinBox(-4f - aw, hip - 12f, -2f, -4f, hip, 2f, 40, 32, (int) aw, 12, 4, false, 0.25f, texH);
		m.still();
		m.turn(4f, hip - 11f, 0, 0, 0, 0.12f);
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
