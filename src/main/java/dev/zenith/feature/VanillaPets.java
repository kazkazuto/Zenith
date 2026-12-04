package dev.zenith.feature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Head pets drawn with the game's own animal models (cat, parrot, chicken), so they look exactly like the real animals.
 * The model parts are baked once and posed by hand each frame.
 */
final class VanillaPets {
	private static final Map<String, ModelPart> ROOTS = new HashMap<>();
	private static final Map<String, Identifier> TEXTURES = new HashMap<>();

	private VanillaPets() {
	}

	static boolean handles(String kind) {
		return kind.equals("cat") || kind.equals("parrot") || kind.equals("chick");
	}

	private static ModelPart root(String kind) {
		return ROOTS.computeIfAbsent(kind, k -> {
			var set = Minecraft.getInstance().getEntityModels();
			return switch (k) {
				case "cat" -> set.bakeLayer(ModelLayers.CAT);
				case "parrot" -> set.bakeLayer(ModelLayers.PARROT);
				default -> set.bakeLayer(ModelLayers.CHICKEN);
			};
		});
	}

	private static boolean exists(Identifier id) {
		return Minecraft.getInstance().getResourceManager().getResource(id).isPresent();
	}

	static Identifier texture(String kind) {
		return TEXTURES.computeIfAbsent(kind, k -> {
			java.util.List<String> tries = new java.util.ArrayList<>();
			switch (k) {
				case "cat" -> {
					try {
						var f = CatRenderState.class.getDeclaredField("DEFAULT_TEXTURE");
						f.setAccessible(true);
						return (Identifier) f.get(null);
					} catch (Throwable e) {
						tries.add("textures/entity/cat/tabby.png");
					}
				}
				case "parrot" -> {
					tries.add("textures/entity/parrot/parrot_red_blue.png");
					tries.add("textures/entity/parrot/red_blue.png");
				}
				default -> {
					tries.add("textures/entity/chicken/chicken_temperate.png");
					tries.add("textures/entity/chicken/chicken.png");
					tries.add("textures/entity/chicken.png");
				}
			}
			for (String t : tries) {
				Identifier id = Identifier.withDefaultNamespace(t);
				if (exists(id)) return id;
			}
			if (k.equals("chick")) {
				var found = Minecraft.getInstance().getResourceManager().listResources("textures/entity/chicken", i -> i.getPath().endsWith(".png"));
				org.slf4j.LoggerFactory.getLogger("Zenith").info("Chicken textures: {}", found.keySet());
				Identifier best = null;
				for (Identifier id : found.keySet()) {
					String path = id.getPath();
					if (path.contains("baby") || path.contains("cold") || path.contains("warm")) continue;
					if (best == null || path.contains("temperate")) best = id;
				}
				if (best != null) return best;
			}
			org.slf4j.LoggerFactory.getLogger("Zenith").warn("No texture found for head pet {}", k);
			return Identifier.withDefaultNamespace(tries.get(0));
		});
	}

	private static final String[] NAMES = {"head", "body", "tail", "tail1", "tail2", "left_wing", "right_wing", "left_leg", "right_leg",
			"left_front_leg", "right_front_leg", "left_hind_leg", "right_hind_leg"};
	private static final Map<String, Map<String, float[]>> BASE = new HashMap<>();

	/** Puts every part back to how the game baked it (remembered the first time), ready to be posed. */
	private static void reset(String kind, ModelPart root) {
		Map<String, float[]> base = BASE.get(kind);
		if (base == null) {
			base = new HashMap<>();
			for (String n : NAMES) {
				if (!root.hasChild(n)) continue;
				ModelPart c = root.getChild(n);
				base.put(n, new float[]{c.x, c.y, c.z, c.xRot, c.yRot, c.zRot});
			}
			BASE.put(kind, base);
		}
		for (var e : base.entrySet()) {
			ModelPart c = root.getChild(e.getKey());
			float[] v = e.getValue();
			c.setPos(v[0], v[1], v[2]);
			c.setRotation(v[3], v[4], v[5]);
		}
	}

	/** Poses the model for this moment and draws it standing on the origin (the top of the head). */
	static void draw(String kind, PoseStack.Pose pose, VertexConsumer vc, int light, float time, float moving, float idle) {
		ModelPart root = root(kind);
		reset(kind, root);
		float walk = (float) Math.sin(time * 11f) * moving;
		switch (kind) {
			case "cat" -> {
				ModelPart head = root.getChild("head");
				head.yRot = (float) Math.sin(time * 0.7f) * 0.45f * (1f - moving);
				head.xRot = (float) Math.sin(time * 1.3f) * 0.08f;
				ModelPart t1 = root.getChild("tail1"), t2 = root.getChild("tail2");
				t1.xRot += (float) Math.sin(time * 2.2f) * 0.12f;
				t1.yRot = (float) Math.sin(time * 1.6f) * 0.25f;
				t2.xRot += (float) Math.sin(time * 2.2f + 0.8f) * 0.25f;
				t2.yRot = t1.yRot * 1.4f;
				root.getChild("left_front_leg").xRot = walk * 0.8f;
				root.getChild("right_hind_leg").xRot = walk * 0.8f;
				root.getChild("right_front_leg").xRot = -walk * 0.8f;
				root.getChild("left_hind_leg").xRot = -walk * 0.8f;
			}
			case "parrot" -> {
				ModelPart head = root.getChild("head");
				head.yRot = (float) Math.sin(time * 0.9f) * 0.5f * (1f - moving);
				head.xRot = (float) Math.sin(time * 3f) * 0.08f;
				float flap = (float) Math.sin(time * 20f) * 0.6f * moving;
				root.getChild("left_wing").zRot += flap;
				root.getChild("right_wing").zRot -= flap;
				root.getChild("tail").xRot += (float) Math.sin(time * 2f) * 0.1f;
			}
			default -> {
				ModelPart head = root.getChild("head");
				float peck = Math.max(0f, (float) Math.sin(time * 2.4f)) * 0.7f * (1f - moving);
				head.xRot = peck;
				head.yRot = (float) Math.sin(time * 0.6f) * 0.4f * (1f - moving);
				float flap = (1f + (float) Math.sin(time * 18f)) * 0.5f * moving * 1.2f;
				root.getChild("left_wing").zRot = -flap;
				root.getChild("right_wing").zRot = flap;
				root.getChild("left_leg").xRot = walk * 0.9f;
				root.getChild("right_leg").xRot = -walk * 0.9f;
			}
		}
		// Model space has the feet at y = 24 pixels; put them on the origin.
		root.setPos(0f, 0f, 0f);
		pose.pose().translate(0f, -24f / 16f, 0f);
		PoseStack ps = new PoseStack();
		ps.last().set(pose);
		root.render(ps, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
	}
}
