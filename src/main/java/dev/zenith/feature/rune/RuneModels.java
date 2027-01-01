package dev.zenith.feature.rune;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** The runes' real models: flowers that grow and wither, and the gold that falls off an arrow. Adapted from Eclipse, with its developer's permission. */
final class RuneModels {
	private static final int MOST_FLOWERS = 104, MOST_ITEMS = 40, LIGHT = 0xF000F0;
	/** How long an item falls, in ticks. */
	static final int FALL = 15;

	private record Flower(Rune of, BlockState state, Vec3 at, float size, float yaw, int life, long born, boolean floats) {
	}

	private record Falling(ItemStackRenderState state, Vec3 at, Vec3 velocity, long born) {
	}

	private final List<Flower> flowers = new ArrayList<>();
	private final List<Falling> falling = new ArrayList<>();
	private final Map<BlockState, BlockModelRenderState> models = new IdentityHashMap<>();
	private Object modelsOf;
	private long now;

	void tick() {
		now++;
		flowers.removeIf(f -> now - f.born >= f.life);
		falling.removeIf(f -> now - f.born >= FALL);
	}

	/** One that doesn't float is put on the ground under it, if there is any. */
	void flower(Minecraft mc, Rune of, BlockState state, Vec3 at, float size, float yaw, int life) {
		if (flowers.size() >= MOST_FLOWERS) return;
		boolean floats = of.on == Rune.On.CHESTPLATE;
		if (!floats) {
			var ground = mc.level.clip(new ClipContext(at.add(0, 0.59, 0), at.add(0, -0.78, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
			if (ground.getType() != HitResult.Type.BLOCK || ground.isInside()) return;
			at = new Vec3(at.x, ground.getLocation().y + 0.012, at.z);
		}
		flowers.add(new Flower(of, state, at, size, yaw, life, now, floats));
	}

	void item(Minecraft mc, ItemStack item, Vec3 at, Vec3 velocity) {
		if (falling.size() >= MOST_ITEMS) return;
		ItemStackRenderState state = new ItemStackRenderState();
		mc.getItemModelResolver().updateForTopItem(state, item, ItemDisplayContext.GROUND, mc.level, null, 0);
		falling.add(new Falling(state, at, velocity, now));
	}

	void draw(LevelRenderContext context) {
		if (flowers.isEmpty() && falling.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		Vec3 eye = mc.gameRenderer.getMainCamera().position();
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		if (modelsOf != mc.getModelManager().getBlockModelSet()) {
			models.clear();
			modelsOf = mc.getModelManager().getBlockModelSet();
		}
		PoseStack pose = context.poseStack();
		for (Flower f : flowers) {
			float age = now - f.born + partial, size = f.size * grown(age, f.life);
			if (size <= 0 || f.at.distanceToSqr(eye) > 24 * 24) continue;
			BlockModelRenderState model = models.computeIfAbsent(f.state, s -> {
				var m = new BlockModelRenderState();
				mc.blockModelResolver.update(m, s, BlockDisplayContext.create());
				return m;
			});
			pose.pushPose();
			pose.translate(f.at.x - eye.x, f.at.y - eye.y + rise(age, f.floats), f.at.z - eye.z);
			pose.mulPose(Axis.YP.rotationDegrees(turn(f.yaw, age, f.floats)));
			pose.scale(size, size, size);
			pose.translate(-0.5f, 0, -0.5f);
			model.submit(pose, context.submitNodeCollector(), LIGHT, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		for (Falling f : falling) {
			float age = now - f.born + partial, size = 0.61f * fade(age);
			Vec3 at = f.at.add(fallen(f.velocity, age)).subtract(eye);
			if (size <= 0 || at.lengthSqr() > 48 * 48) continue;
			pose.pushPose();
			pose.translate(at.x, at.y, at.z);
			pose.mulPose(Axis.YP.rotationDegrees(age * 21));
			pose.mulPose(Axis.ZP.rotationDegrees(age * 14));
			pose.scale(size, size, size);
			f.state.submit(pose, context.submitNodeCollector(), LIGHT, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
	}

	/** How much of its full size a flower has: it pops up quickly and withers over its last moments. */
	static float grown(double age, int life) {
		return (float) (Math.clamp((age + 1) / 3, 0.3, 1) * Math.clamp((life - age) / 7, 0, 1));
	}

	static double rise(double age, boolean floats) {
		return floats ? 0.014 * age : 0;
	}

	static float turn(float yaw, double age, boolean floats) {
		return yaw + (floats ? (float) (2.5 * age) : 0);
	}

	static float fade(double age) {
		return (float) Math.clamp((FALL - age) * 0.4, 0, 1);
	}

	static Vec3 fallen(Vec3 velocity, double age) {
		return velocity.scale(age).add(0, -0.0075 * age * Math.max(0, age - 1), 0);
	}

	/** Takes away one rune's flowers. */
	void clear(Rune of) {
		flowers.removeIf(f -> f.of == of);
	}

	void clear() {
		flowers.clear();
		falling.clear();
	}

	int count() {
		return flowers.size() + falling.size();
	}
}
