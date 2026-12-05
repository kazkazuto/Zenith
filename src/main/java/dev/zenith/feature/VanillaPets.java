package dev.zenith.feature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.animal.chicken.AdultChickenModel;
import net.minecraft.client.model.animal.chicken.BabyChickenModel;
import net.minecraft.client.model.animal.feline.AdultCatModel;
import net.minecraft.client.model.animal.fox.AdultFoxModel;
import net.minecraft.client.model.animal.parrot.ParrotModel;
import net.minecraft.client.model.animal.wolf.AdultWolfModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.entity.state.ChickenRenderState;
import net.minecraft.client.renderer.entity.state.FoxRenderState;
import net.minecraft.client.renderer.entity.state.ParrotRenderState;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Head pets drawn with the game's own animal models and animation code, so they look and move like the real animals.
 * Each pet blends between a few real poses (standing, sitting, resting) so changes ease instead of snapping.
 */
final class VanillaPets {
	/** What a pet is made of: its model layer, default texture, and the texture folder its color variants live in. */
	private record Def(ModelLayerLocation layer, String texture, String dir, float scale, float feet, float shiftZ) {
	}

	private static final Map<String, Def> DEFS = new HashMap<>();

	static {
		DEFS.put("cat", new Def(ModelLayers.CAT, "cat/cat_tabby", "cat", 1f, 24f, 0f));
		DEFS.put("sleepy", new Def(ModelLayers.CAT, "cat/cat_calico", "cat", 1f, 24f, 0f));
		DEFS.put("parrot", new Def(ModelLayers.PARROT, "parrot/parrot_red_blue", "parrot", 1f, 24f, 0f));
		DEFS.put("chicken", new Def(ModelLayers.CHICKEN, "chicken/chicken_temperate", "chicken", 1f, 24f, 0f));
		DEFS.put("chick", new Def(ModelLayers.CHICKEN_BABY, "chicken/chicken_temperate_baby", "chicken", 1.3f, 24f, 0f));
		DEFS.put("fox", new Def(ModelLayers.FOX, "fox/fox", "fox", 1f, 24f, 0f));
		DEFS.put("wolf", new Def(ModelLayers.WOLF, "wolf/wolf", "wolf", 1f, 24f, 0f));
		DEFS.put("dragon", new Def(ModelLayers.ENDER_DRAGON, "enderdragon/dragon", "enderdragon", 0.12f, 22f, 54f));
	}

	private VanillaPets() {
	}

	static String base(String kind) {
		int i = kind.indexOf(':');
		return i < 0 ? kind : kind.substring(0, i);
	}

	static boolean handles(String kind) {
		return DEFS.containsKey(base(kind));
	}

	/** True for pets that have several colors to choose from. */
	static boolean hasVariants(String kind) {
		return !variants(base(kind)).isEmpty();
	}

	private static final Map<String, List<String>> VARIANTS = new HashMap<>();
	private static final String[] SKIP = {"baby", "collar", "sleep", "tame", "angry", "armor", "crack", "saddle", "eyes", "_e", "overlay"};

	/** The color variants the game has for a pet (texture file names without .png), found in the resources. */
	static List<String> variants(String base) {
		Def def = DEFS.get(base);
		if (def == null || base.equals("dragon")) return List.of();
		return VARIANTS.computeIfAbsent(base, b -> {
			List<String> out = new ArrayList<>();
			try {
				var found = Minecraft.getInstance().getResourceManager().listResources("textures/entity/" + def.dir(), id -> id.getPath().endsWith(".png"));
				for (Identifier id : found.keySet()) {
					String path = id.getPath();
					String name = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
					boolean skip = false;
					for (String k : SKIP) if (name.contains(k)) skip = true;
					if (skip || path.indexOf('/', ("textures/entity/" + def.dir() + "/").length()) >= 0) continue;
					out.add(name);
				}
			} catch (RuntimeException e) {
				org.slf4j.LoggerFactory.getLogger("Zenith").warn("Could not list pet colors for {}", b, e);
			}
			java.util.Collections.sort(out);
			return out;
		});
	}

	/** The variant name inside a kind, or the default one. */
	static String variantOf(String kind) {
		int i = kind.indexOf(':');
		if (i >= 0) return kind.substring(i + 1);
		String d = DEFS.get(base(kind)).texture();
		return d.substring(d.indexOf('/') + 1);
	}

	static Identifier texture(String kind) {
		Def def = DEFS.get(base(kind));
		String name = variantOf(kind);
		if (base(kind).equals("chick")) name = name.endsWith("_baby") ? name : name + "_baby";
		Identifier id = Identifier.withDefaultNamespace("textures/entity/" + def.dir() + "/" + name + ".png");
		if (Minecraft.getInstance().getResourceManager().getResource(id).isEmpty()) {
			return Identifier.withDefaultNamespace("textures/entity/" + def.texture() + ".png");
		}
		return id;
	}

	// ------------------------------------------------------------------ rigs: a real model and its render state

	private abstract static class Rig {
		final ModelPart root;
		final List<ModelPart> parts = new ArrayList<>();

		Rig(ModelPart root) {
			this.root = root;
			collect(root);
		}

		@SuppressWarnings("unchecked")
		private void collect(ModelPart p) {
			try {
				var f = ModelPart.class.getDeclaredField("children");
				f.setAccessible(true);
				for (ModelPart c : ((Map<String, ModelPart>) f.get(p)).values()) {
					parts.add(c);
					collect(c);
				}
			} catch (ReflectiveOperationException e) {
				org.slf4j.LoggerFactory.getLogger("Zenith").warn("Could not read model parts", e);
			}
		}

		/** Poses the model: pose 0 stand/fly, 1 sit/stand, 2 rest/sit (per animal). */
		abstract void apply(int pose, float walkPos, float walkSpeed, float age, float look, float nod);
	}

	private static final class CatRig extends Rig {
		final AdultCatModel m;
		final CatRenderState s = new CatRenderState();

		CatRig(ModelPart root) {
			super(root);
			m = new AdultCatModel(root);
		}

		void apply(int pose, float wp, float ws, float age, float look, float nod) {
			s.ageInTicks = age;
			s.walkAnimationPos = wp;
			s.walkAnimationSpeed = ws;
			s.isSitting = pose == 1;
			float lie = pose == 2 ? 1f : 0f;
			s.lieDownAmount = lie;
			s.lieDownAmountTail = lie;
			s.relaxStateOneAmount = lie;
			s.yRot = pose == 2 ? 0f : look;
			s.xRot = pose == 2 ? 0f : nod;
			m.setupAnim(s);
		}
	}

	private static final class FoxRig extends Rig {
		final AdultFoxModel m;
		final FoxRenderState s = new FoxRenderState();

		FoxRig(ModelPart root) {
			super(root);
			m = new AdultFoxModel(root);
		}

		void apply(int pose, float wp, float ws, float age, float look, float nod) {
			s.ageInTicks = age;
			s.walkAnimationPos = wp;
			s.walkAnimationSpeed = ws;
			s.isSitting = pose == 1;
			s.isSleeping = pose == 2;
			s.yRot = pose == 2 ? 0f : look;
			s.xRot = pose == 2 ? 0f : nod;
			m.setupAnim(s);
		}
	}

	private static final class WolfRig extends Rig {
		final AdultWolfModel m;
		final WolfRenderState s = new WolfRenderState();

		WolfRig(ModelPart root) {
			super(root);
			m = new AdultWolfModel(root);
		}

		void apply(int pose, float wp, float ws, float age, float look, float nod) {
			s.ageInTicks = age;
			s.walkAnimationPos = wp;
			s.walkAnimationSpeed = ws;
			s.isSitting = pose == 1;
			s.tailAngle = 0.55f + (float) Math.sin(age * 0.35f) * 0.25f;
			s.yRot = look;
			s.xRot = nod;
			m.setupAnim(s);
		}
	}

	private static final class ParrotRig extends Rig {
		final ParrotModel m;
		final ParrotRenderState s = new ParrotRenderState();

		ParrotRig(ModelPart root) {
			super(root);
			m = new ParrotModel(root);
		}

		void apply(int pose, float wp, float ws, float age, float look, float nod) {
			s.ageInTicks = age;
			s.walkAnimationPos = wp;
			s.walkAnimationSpeed = ws;
			s.pose = pose == 0 ? ParrotModel.Pose.FLYING : pose == 1 ? ParrotModel.Pose.STANDING : ParrotModel.Pose.SITTING;
			s.flapAngle = (float) Math.sin(age * 0.9f) * 0.9f + 0.9f;
			s.yRot = look;
			s.xRot = nod;
			m.setupAnim(s);
		}
	}

	private static final class ChickenRig extends Rig {
		final net.minecraft.client.model.Model<ChickenRenderState> m;
		final ChickenRenderState s = new ChickenRenderState();

		ChickenRig(ModelPart root, boolean baby) {
			super(root);
			m = baby ? new BabyChickenModel(root) : new AdultChickenModel(root);
		}

		void apply(int pose, float wp, float ws, float age, float look, float nod) {
			s.ageInTicks = age;
			s.walkAnimationPos = wp;
			s.walkAnimationSpeed = ws;
			s.flap = age * 0.9f;
			s.flapSpeed = Math.min(1f, ws * 1.2f);
			s.yRot = look;
			s.xRot = nod;
			m.setupAnim(s);
		}
	}

	private static final Map<String, Rig> RIGS = new HashMap<>();

	private static Rig rig(String base) {
		return RIGS.computeIfAbsent(base, b -> {
			ModelPart root = Minecraft.getInstance().getEntityModels().bakeLayer(DEFS.get(b).layer());
			return switch (b) {
				case "cat", "sleepy" -> new CatRig(root);
				case "fox" -> new FoxRig(root);
				case "wolf" -> new WolfRig(root);
				case "parrot" -> new ParrotRig(root);
				case "chick" -> new ChickenRig(root, true);
				default -> new ChickenRig(root, false);
			};
		});
	}

	// ------------------------------------------------------------------ easing between poses

	/** One pet's blend between its poses, kept per player. */
	private static final class Anim {
		final float[] w = new float[3];
		long last;
		boolean fresh = true;
	}

	private static final Map<Integer, Anim> ANIMS = new HashMap<>();

	private static float toward(float v, float target, float step) {
		return v < target ? Math.min(target, v + step) : Math.max(target, v - step);
	}

	private static float[] snapshot(List<ModelPart> parts) {
		float[] out = new float[parts.size() * 9];
		for (int i = 0; i < parts.size(); i++) {
			ModelPart p = parts.get(i);
			int o = i * 9;
			out[o] = p.x;
			out[o + 1] = p.y;
			out[o + 2] = p.z;
			out[o + 3] = p.xRot;
			out[o + 4] = p.yRot;
			out[o + 5] = p.zRot;
			out[o + 6] = p.xScale;
			out[o + 7] = p.yScale;
			out[o + 8] = p.zScale;
		}
		return out;
	}

	/** Where the pet's lowest point sits for each pose, in model pixels. */
	private static float feet(String base, int pose) {
		return switch (base) {
			case "cat", "sleepy" -> pose == 2 ? 23.6f : 24.3f;
			case "fox" -> pose == 2 ? 23.5f : 24.1f;
			case "wolf" -> 20.6f;
			case "chick" -> 23f;
			case "parrot" -> 24f;
			default -> 23.5f;
		};
	}

	static void draw(String kind, int id, PoseStack.Pose pose, VertexConsumer vc, int light, float time, float moving, float idle) {
		String base = base(kind);
		if (base.equals("dragon")) {
			drawDragon(pose, vc, light, time, moving);
			return;
		}
		Def def = DEFS.get(base);
		Rig rig = rig(base);
		boolean sits = base.equals("cat") || base.equals("sleepy") || base.equals("fox") || base.equals("wolf");
		boolean rests = base.equals("sleepy") || base.equals("fox");
		int target;
		if (base.equals("parrot")) target = moving > 0.05f ? 0 : idle > 4f ? 2 : 1;
		else if (sits) target = rests && idle > 5f ? 2 : 1;
		else target = 0;
		Anim a = ANIMS.computeIfAbsent(id, i -> new Anim());
		long now = Util.getMillis();
		float dt = a.fresh ? 0f : Math.min(0.1f, (now - a.last) / 1000f);
		a.last = now;
		if (a.fresh) {
			a.w[target] = 1f;
			a.fresh = false;
		}
		float sum = 0f;
		for (int i = 0; i < 3; i++) {
			a.w[i] = toward(a.w[i], i == target ? 1f : 0f, dt * (target == 2 || a.w[2] > 0.01f ? 0.9f : 1.6f));
			sum += a.w[i];
		}
		float age = time * 20f;
		float look = (float) Math.sin(time * 0.7f) * 28f * (1f - moving);
		float nod = (float) Math.sin(time * 1.1f) * 6f;
		float walkPos = time * 7f, walkSpeed = moving * 0.8f;
		float[] out = null;
		for (int i = 0; i < 3; i++) {
			if (a.w[i] < 0.002f) continue;
			rig.apply(i, walkPos, i == 0 ? walkSpeed : 0f, age, look, nod);
			float[] snap = snapshot(rig.parts);
			if (out == null) out = new float[snap.length];
			for (int k = 0; k < snap.length; k++) out[k] += snap[k] * a.w[i] / sum;
		}
		if (out != null) {
			for (int i = 0; i < rig.parts.size(); i++) {
				ModelPart p = rig.parts.get(i);
				int o = i * 9;
				p.x = out[o];
				p.y = out[o + 1];
				p.z = out[o + 2];
				p.xRot = out[o + 3];
				p.yRot = out[o + 4];
				p.zRot = out[o + 5];
				p.xScale = out[o + 6];
				p.yScale = out[o + 7];
				p.zScale = out[o + 8];
			}
		}
		float feet = 0f;
		for (int i = 0; i < 3; i++) feet += feet(base, i) * a.w[i] / sum;
		PoseStack ps = new PoseStack();
		ps.last().set(pose);
		var m = ps.last().pose();
		if (def.scale() != 1f) m.scale(def.scale());
		float rest = rests ? a.w[2] / sum : 0f;
		// Which way a sleeping pet faces, set in the Pets menu.
		if (rest > 0f) m.rotateY((float) Math.toRadians(dev.zenith.Config.get().headPetRestAngle) * rest);
		float lie = base.equals("sleepy") ? rest : 0f;
		if (lie > 0f) {
			// Lying on its side, the way the game turns a cat that sleeps on a bed or furnace.
			m.translate(-0.4f * lie, -0.15f * lie, 0.1f * lie);
			m.rotateZ((float) Math.toRadians(90f) * lie);
		}
		m.translate(0f, -feet / 16f, 0f);
		rig.root.render(ps, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
	}

	// ------------------------------------------------------------------ the baby ender dragon (posed by hand)

	private static final Map<String, ModelPart> ROOTS = new HashMap<>();
	private static final Map<String, Map<String, float[]>> BASE = new HashMap<>();
	private static final String[] NAMES = {"head", "body", "tail", "tail1", "tail2", "left_wing", "right_wing", "left_leg", "right_leg",
			"left_front_leg", "right_front_leg", "left_hind_leg", "right_hind_leg", "jaw"};

	private static ModelPart root(String kind) {
		return ROOTS.computeIfAbsent(kind, k -> Minecraft.getInstance().getEntityModels().bakeLayer(DEFS.get(k).layer()));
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

	private static void drawDragon(PoseStack.Pose pose, VertexConsumer vc, int light, float time, float moving) {
		Def def = DEFS.get("dragon");
		ModelPart root = root("dragon");
		reset("dragon", root);
		float still = 1f - moving;
		ModelPart head = find(root, "head");
		ModelPart lw = find(root, "left_wing"), rw = find(root, "right_wing");
		float beat = s(time * (3.2f + 5f * moving)) * (0.45f + 0.2f * moving);
		if (lw != null) lw.zRot = beat;
		if (rw != null) rw.zRot = -beat;
		if (head != null) {
			head.yRot = s(time * 0.8f) * 0.3f * still;
			head.xRot = s(time * 1.4f) * 0.08f;
		}
		ModelPart jaw = find(root, "jaw");
		if (jaw != null) jaw.xRot = Math.max(0f, s(time * 0.9f)) * 0.35f;
		PoseStack ps = new PoseStack();
		ps.last().set(pose);
		var m = ps.last().pose();
		m.scale(def.scale());
		m.translate(0f, -def.feet() / 16f, -def.shiftZ() / 16f);
		root.setPos(0f, 0f, 0f);
		root.render(ps, vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
	}
}
