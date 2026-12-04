package dev.zenith.feature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Head pets drawn with the game's own animal models, so they look exactly like the real animals. The model parts are
 * baked once and posed by hand each frame.
 */
final class VanillaPets {
	/** What a pet is made of: its model, texture, how much to shrink it and where its feet are (in model pixels). */
	private record Def(ModelLayerLocation layer, String texture, float scale, float feet, float shiftZ) {
	}

	private static final Map<String, Def> DEFS = new HashMap<>();

	static {
		DEFS.put("cat", new Def(ModelLayers.CAT, "textures/entity/cat/cat_tabby.png", 1f, 24f, 0f));
		DEFS.put("sleepy", new Def(ModelLayers.CAT, "textures/entity/cat/cat_calico.png", 1f, 24f, 0f));
		DEFS.put("parrot", new Def(ModelLayers.PARROT, "textures/entity/parrot/parrot_red_blue.png", 1f, 24f, 0f));
		DEFS.put("chicken", new Def(ModelLayers.CHICKEN, "textures/entity/chicken/chicken_temperate.png", 1f, 24f, 0f));
		DEFS.put("chick", new Def(ModelLayers.CHICKEN_BABY, "textures/entity/chicken/chicken_temperate_baby.png", 1.3f, 24f, 0f));
		DEFS.put("fox", new Def(ModelLayers.FOX, "textures/entity/fox/fox.png", 1f, 24f, 0f));
		DEFS.put("wolf", new Def(ModelLayers.WOLF, "textures/entity/wolf/wolf.png", 1f, 24f, 0f));
		DEFS.put("dragon", new Def(ModelLayers.ENDER_DRAGON, "textures/entity/enderdragon/dragon.png", 0.12f, 76f, 54f));
	}

	private static final Map<String, ModelPart> ROOTS = new HashMap<>();
	private static final Map<String, Identifier> TEXTURES = new HashMap<>();
	private static final Map<String, Map<String, float[]>> BASE = new HashMap<>();
	private static final String[] NAMES = {"head", "body", "tail", "tail1", "tail2", "left_wing", "right_wing", "left_leg", "right_leg",
			"left_front_leg", "right_front_leg", "left_hind_leg", "right_hind_leg", "jaw"};

	private VanillaPets() {
	}

	static boolean handles(String kind) {
		return DEFS.containsKey(kind);
	}

	private static ModelPart root(String kind) {
		return ROOTS.computeIfAbsent(kind, k -> Minecraft.getInstance().getEntityModels().bakeLayer(DEFS.get(k).layer()));
	}

	static Identifier texture(String kind) {
		return TEXTURES.computeIfAbsent(kind, k -> {
			Identifier id = Identifier.withDefaultNamespace(DEFS.get(k).texture());
			if (Minecraft.getInstance().getResourceManager().getResource(id).isPresent()) return id;
			org.slf4j.LoggerFactory.getLogger("Zenith").warn("Head pet texture {} not found", id);
			return id;
		});
	}

	/** A part of the model, searched through the children (the dragon's wings and jaw sit inside other parts). */
	private static ModelPart find(ModelPart p, String name) {
		if (p.hasChild(name)) return p.getChild(name);
		for (String holder : new String[]{"body", "head"}) {
			if (p.hasChild(holder) && p.getChild(holder).hasChild(name)) return p.getChild(holder).getChild(name);
		}
		return null;
	}

	/** Puts every part back to how the game baked it (remembered the first time), ready to be posed. */
	private static void reset(String kind, ModelPart root) {
		Map<String, float[]> base = BASE.get(kind);
		if (base == null) {
			base = new HashMap<>();
			for (String n : NAMES) {
				ModelPart c = find(root, n);
				if (c != null) base.put(n, new float[]{c.x, c.y, c.z, c.xRot, c.yRot, c.zRot});
			}
			BASE.put(kind, base);
		}
		for (var e : base.entrySet()) {
			ModelPart c = find(root, e.getKey());
			float[] v = e.getValue();
			c.setPos(v[0], v[1], v[2]);
			c.setRotation(v[3], v[4], v[5]);
		}
	}

	private static float s(float x) {
		return (float) Math.sin(x);
	}

	/** Poses the model for this moment and draws it standing on the origin (the top of the head). */
	static void draw(String kind, PoseStack.Pose pose, VertexConsumer vc, int light, float time, float moving, float idle) {
		Def def = DEFS.get(kind);
		ModelPart root = root(kind);
		reset(kind, root);
		float walk = s(time * 11f) * moving;
		float still = 1f - moving;
		ModelPart head = find(root, "head"), body = find(root, "body"), tail = find(root, "tail"), t1 = find(root, "tail1"), t2 = find(root, "tail2");
		ModelPart lw = find(root, "left_wing"), rw = find(root, "right_wing");
		ModelPart lfl = find(root, "left_front_leg"), rfl = find(root, "right_front_leg"), lhl = find(root, "left_hind_leg"), rhl = find(root, "right_hind_leg");
		ModelPart ll = find(root, "left_leg"), rl = find(root, "right_leg");
		float sink = 0f;
		switch (kind) {
			case "cat", "sleepy" -> {
				// The sleepy one lies down after a few seconds of standing still.
				float lie = kind.equals("sleepy") ? Math.clamp((idle - 2.5f) / 1.5f, 0f, 1f) : 0f;
				head.yRot = s(time * 0.7f) * 0.45f * still * (1f - lie);
				head.xRot = s(time * 1.3f) * 0.08f + 0.5f * lie;
				if (lie > 0f) {
					head.y += 2f * lie;
					head.z += 1f * lie;
					sink = 3.2f * lie;
					lfl.xRot = -1.35f * lie;
					rfl.xRot = -1.35f * lie;
					lhl.xRot = 1.35f * lie;
					rhl.xRot = 1.35f * lie;
					lfl.y += 3f * lie;
					rfl.y += 3f * lie;
					lhl.y += 3f * lie;
					rhl.y += 3f * lie;
					head.y += s(time * 1.6f) * 0.25f;
				} else {
					lfl.xRot = walk * 0.8f;
					rhl.xRot = walk * 0.8f;
					rfl.xRot = -walk * 0.8f;
					lhl.xRot = -walk * 0.8f;
				}
				t1.xRot += s(time * 2.2f) * 0.12f * (1f - lie * 0.7f);
				t1.yRot = s(time * 1.6f) * 0.25f * (1f - lie) + 0.5f * lie;
				t2.xRot += s(time * 2.2f + 0.8f) * 0.25f;
				t2.yRot = t1.yRot * 1.4f;
			}
			case "fox", "wolf" -> {
				head.yRot = s(time * 0.7f) * 0.4f * still;
				head.xRot = s(time * 1.1f) * 0.06f;
				if (tail != null) tail.yRot = s(time * 3f) * 0.35f;
				lfl.xRot = walk * 0.8f;
				rhl.xRot = walk * 0.8f;
				rfl.xRot = -walk * 0.8f;
				lhl.xRot = -walk * 0.8f;
			}
			case "parrot" -> {
				head.yRot = s(time * 0.9f) * 0.5f * still;
				head.xRot = s(time * 3f) * 0.08f;
				float flap = s(time * 20f) * 0.6f * moving;
				lw.zRot += flap;
				rw.zRot -= flap;
				tail.xRot += s(time * 2f) * 0.1f;
			}
			case "chicken" -> {
				head.xRot = Math.max(0f, s(time * 2.4f)) * 0.7f * still;
				head.yRot = s(time * 0.6f) * 0.4f * still;
				float flap = (1f + s(time * 18f)) * 0.6f * moving;
				lw.zRot = -flap;
				rw.zRot = flap;
				ll.xRot = walk * 0.9f;
				rl.xRot = -walk * 0.9f;
			}
			case "chick" -> {
				float flap = (1f + s(time * 22f)) * 0.5f * Math.max(moving, 0.35f * (0.5f + 0.5f * s(time * 0.8f)));
				if (lw != null) lw.zRot = -flap;
				if (rw != null) rw.zRot = flap;
				if (ll != null) ll.xRot = walk * 0.9f;
				if (rl != null) rl.xRot = -walk * 0.9f;
				if (body != null) body.y += Math.abs(s(time * 3f)) * -0.6f;
			}
			default -> {
				// The dragon: wings beating slowly, faster when moving, head swaying.
				float beat = s(time * (3.2f + 5f * moving)) * (0.45f + 0.2f * moving);
				if (lw != null) lw.zRot = beat;
				if (rw != null) rw.zRot = -beat;
				if (head != null) {
					head.yRot = s(time * 0.8f) * 0.3f * still;
					head.xRot = s(time * 1.4f) * 0.08f;
				}
				ModelPart jaw = find(root, "jaw");
				if (jaw != null) jaw.xRot = Math.max(0f, s(time * 0.9f)) * 0.35f;
			}
		}
		PoseStack ps = new PoseStack();
		ps.last().set(pose);
		var m = ps.last().pose();
		if (def.scale() != 1f) m.scale(def.scale());
		// The model has its feet at about y = feet pixels; put them on the origin (and sink a little when lying down).
		m.translate(0f, (-def.feet() + sink) / 16f, def.shiftZ() / 16f * (def.scale() < 0.5f ? -1f : 0f));
		root.setPos(0f, 0f, 0f);
		root.render(ps, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
	}
}
