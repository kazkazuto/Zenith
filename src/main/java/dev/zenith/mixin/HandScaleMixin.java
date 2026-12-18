package dev.zenith.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zenith.feature.HandMotion;
import dev.zenith.feature.ModelScale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemInHandRenderer.class)
abstract class HandScaleMixin {
	@Shadow
	private void renderPlayerArm(PoseStack poses, SubmitNodeCollector collector, int light, float equip, float swing, HumanoidArm arm) {
		throw new AssertionError();
	}

	@Shadow
	public abstract void renderItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
			PoseStack poses, SubmitNodeCollector collector, int light);

	@Unique private PoseStack zenith$heldArmPose;
	@Unique private float zenith$equip;
	@Unique private float zenith$armSwing;
	@Unique private ModelScale.Hand zenith$hand;
	@Unique private LocalPlayer zenith$player;
	@Unique private long zenith$start = -1;
	@Unique private final ModelScale.SwingClock zenith$swingClock = new ModelScale.SwingClock();

	@WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/player/LocalPlayer;getAttackAnim(F)F"), require = 0)
	private float zenith$swingProgress(LocalPlayer player, float partialTick, Operation<Float> original) {
		if (zenith$player != player || !ModelScale.customSwing()) {
			zenith$player = player;
			zenith$start = -1;
			zenith$swingClock.reset();
		}
		float vanilla = original.call(player, partialTick);
		if (!ModelScale.customSwing()) return ModelScale.progress(player, partialTick, vanilla, 6, -1);
		int duration = ((SwingDurationAccess) player).zenith$swingDuration();
		if (ModelScale.finishSwing()) {
			long trigger = player.swinging ? (long) player.tickCount - player.swingTime : -1;
			return zenith$swingClock.advance((double) player.tickCount + partialTick, trigger, ModelScale.swingDuration(duration));
		}
		zenith$swingClock.reset();
		if (player.swinging) zenith$start = player.tickCount - Math.max(0, player.swingTime);
		return ModelScale.progress(player, partialTick, vanilla, duration, zenith$start);
	}

	@WrapMethod(method = "renderArmWithItem", require = 0)
	private void zenith$arm(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand side,
			float swing, ItemStack stack, float equip, PoseStack poses, SubmitNodeCollector collector, int light,
			Operation<Void> original) {
		ModelScale.Hand hand = ModelScale.hand(side);
		if (hand == null) {
			original.call(player, partialTick, pitch, side, swing, stack, equip, poses, collector, light);
			return;
		}
		HumanoidArm physicalArm = side == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
		if (ModelScale.bowDraw() && player.isUsingItem() && player.getUseItem().is(Items.BOW)) {
			if (side == player.getUsedItemHand()) {
				zenith$bow(player, partialTick, side, hand, physicalArm, player.getUseItem(), hand.equip(equip), true,
						poses, collector, light);
			}
			return;
		}
		if (ModelScale.extendedArms() && !player.isUsingItem() && !player.isScoping()
				&& !stack.has(DataComponents.MAP_ID) && !stack.is(Items.CROSSBOW)
				&& !player.getMainHandItem().has(DataComponents.MAP_ID)) {
			if (ModelScale.bowDraw() && stack.is(Items.BOW)) {
				zenith$bow(player, partialTick, side, hand, physicalArm, stack, hand.equip(equip), false, poses, collector, light);
			} else if (!stack.isEmpty() || side == InteractionHand.MAIN_HAND && !player.isInvisible()) {
				zenith$extendedHand(player, partialTick, hand, physicalArm, stack, equip, swing, poses, collector, light);
			}
			return;
		}
		ModelScale.Hand previous = zenith$hand;
		PoseStack previousArmPose = zenith$heldArmPose;
		float previousEquip = zenith$equip;
		float previousSwing = zenith$armSwing;
		zenith$hand = hand;
		poses.pushPose();
		try {
			hand.moveArm(poses, stack.isEmpty(), physicalArm);
			zenith$heldArmPose = null;
			zenith$equip = hand.equip(equip);
			zenith$armSwing = swing;
			if (!ModelScale.extendedArms() && hand.showHoldingArm() && !stack.isEmpty() && !player.isInvisible()) {
				zenith$heldArmPose = new PoseStack();
				zenith$heldArmPose.last().set(poses.last());
			}
			original.call(player, partialTick, pitch, side, swing, stack, zenith$equip, poses, collector, light);
		} finally {
			poses.popPose();
			zenith$hand = previous;
			zenith$heldArmPose = previousArmPose;
			zenith$equip = previousEquip;
			zenith$armSwing = previousSwing;
		}
	}

	@Unique
	private void zenith$extendedHand(AbstractClientPlayer player, float partialTick, ModelScale.Hand hand,
			HumanoidArm arm, ItemStack stack, float equip, float swing, PoseStack poses, SubmitNodeCollector collector, int light) {
		boolean right = arm == HumanoidArm.RIGHT;
		int sign = right ? 1 : -1;
		HandMotion motion = HandMotion.of(stack);
		boolean tool = motion != HandMotion.GENERIC;
		float stride = player.walkAnimation.position(partialTick);
		float walk = player.walkAnimation.speed(partialTick);
		float sway = Mth.sin(stride) * walk;
		poses.pushPose();
		try {
			hand.moveArm(poses, stack.isEmpty(), arm);
			poses.translate(sign * .57f + sway * .025f, -.55f - hand.equip(equip) * .5f + Math.abs(sway) * .025f, -.93f);
			if (tool && ModelScale.weaponHit()) {
				motion.apply(poses, sign, swing);
			} else if (ModelScale.customSwing()) {
				ModelScale.swingDrift(poses, arm, swing);
				ModelScale.swingArc(poses, arm, swing);
			} else {
				float bob = Mth.sin(swing * Mth.PI);
				poses.mulPose(Axis.XP.rotationDegrees(-15f * bob));
				poses.mulPose(Axis.YP.rotationDegrees(14f * sign * bob));
			}
			// Locate the grip at the wrist end of the arm in camera space.
			Vector3f reach = new Vector3f(-sign * .15f, .19f, -.32f);
			poses.translate(reach.x, reach.y, reach.z);
			if (!player.isInvisible() && (stack.isEmpty() || hand.showHoldingArm())) {
				zenith$skinArm(player, right, reach, poses, collector, light);
			}
			if (!stack.isEmpty()) {
				hand.transformItem(poses);
				poses.mulPose(Axis.YP.rotationDegrees(sign * (tool ? -13f : -18f)));
				poses.mulPose(Axis.XP.rotationDegrees(tool ? -9f : 22f));
				poses.mulPose(Axis.ZP.rotationDegrees(tool ? 42f : sign * 14f));
				// Generated tool sprites run diagonally from the handle to the tip.
				poses.translate(tool ? .145f : 0f, tool ? .145f : .105f, -.018f);
				float size = tool ? .54f : .42f;
				poses.scale(size, size, size);
				renderItem(player, stack, ItemDisplayContext.NONE, poses, collector, light);
			}
		} finally {
			poses.popPose();
		}
	}

	@Unique
	private void zenith$skinArm(AbstractClientPlayer player, boolean right, Vector3f reach, PoseStack poses,
			SubmitNodeCollector collector, int light) {
		int sign = right ? 1 : -1;
		var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getPlayerRenderer(player);
		var skin = player.getSkin().body().texturePath();
		poses.pushPose();
		try {
			poses.mulPose(new Quaternionf().rotationTo(new Vector3f(0f, 1f, 0f), reach));
			float length = reach.length() / .75f;
			poses.scale(.75f, length, .75f);
			// Match the wrist of the vanilla first-person arm, including its built-in roll.
			poses.translate(sign * .43f, -.74f, 0f);
			if (right) renderer.renderRightHand(poses, collector, light, skin, player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
			else renderer.renderLeftHand(poses, collector, light, skin, player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
		} finally {
			poses.popPose();
		}
	}

	@Unique
	private void zenith$bow(AbstractClientPlayer player, float partialTick, InteractionHand side, ModelScale.Hand hand,
			HumanoidArm physicalArm, ItemStack stack, float equip, boolean drawing, PoseStack poses,
			SubmitNodeCollector collector, int light) {
		boolean right = physicalArm == HumanoidArm.RIGHT;
		int sign = right ? 1 : -1;
		float time = drawing ? Mth.clamp(player.getTicksUsingItem(partialTick) / 20f, 0f, 1f) : 0f;
		float draw = time * (time + 2f) / 3f;
		float gripX = sign * (.42f - .29f * draw);
		float gripY = -.36f + .28f * draw;
		float gripZ = -1.25f - .16f * draw;
		float size = .57f + .16f * draw;
		Quaternionf bowAngle = new Quaternionf().rotateY((-90f + sign * (64f - 50f * draw)) * Mth.DEG_TO_RAD)
				.rotateZ(45f * Mth.DEG_TO_RAD);
		poses.pushPose();
		try {
			hand.moveArm(poses, false, physicalArm);
			poses.translate(gripX, gripY - equip * .5f, gripZ);
			if (!player.isInvisible() && hand.showHoldingArm()) {
				zenith$skinArm(player, right, new Vector3f(gripX - sign * .57f, gripY + .55f, gripZ + .93f),
						poses, collector, light);
			}
			hand.transformItem(poses);
			poses.mulPose(bowAngle);
			poses.scale(size, size, size);
			// The grip and string sit at opposite ends of the arrow on the bow sprite.
			poses.translate(.19f, -.19f, 0f);
			renderItem(player, stack, ItemDisplayContext.NONE, poses, collector, light);
		} finally {
			poses.popPose();
		}

		if (!drawing) return;
		InteractionHand otherSide = side == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		ModelScale.Hand support = ModelScale.hand(otherSide);
		if (player.isInvisible() || !support.showHoldingArm()) return;
		float stringDepth = .24f + .15f * draw;
		Vector3f nock = bowAngle.transform(new Vector3f(stringDepth, -stringDepth, 0f).mul(size));
		float reach = Math.min(1f, 4f * time);
		float stringX = Mth.lerp(reach, -sign * .46f, gripX + nock.x);
		float stringY = Mth.lerp(reach, -.40f, gripY + nock.y);
		float stringZ = Mth.lerp(reach, -1.18f, gripZ + nock.z);
		poses.pushPose();
		try {
			support.moveArm(poses, false, physicalArm.getOpposite());
			poses.translate(stringX, stringY, stringZ);
			zenith$skinArm(player, !right, new Vector3f(stringX + sign * .57f, stringY + .55f, stringZ + .93f),
					poses, collector, light);
		} finally {
			poses.popPose();
		}
	}

	@WrapMethod(method = "renderItem", require = 0)
	private void zenith$item(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
			PoseStack poses, SubmitNodeCollector collector, int light, Operation<Void> original) {
		if (zenith$hand == null || !context.firstPerson()) {
			original.call(entity, stack, context, poses, collector, light);
			return;
		}
		PoseStack armPose = zenith$heldArmPose;
		if (armPose != null) {
			zenith$heldArmPose = null;
			boolean right = context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
			armPose.translate(right ? .05f : -.05f, .02f, 0f);
			renderPlayerArm(armPose, collector, light, zenith$equip, zenith$armSwing, right ? HumanoidArm.RIGHT : HumanoidArm.LEFT);
		}
		poses.pushPose();
		try {
			zenith$hand.transformItem(poses);
			original.call(entity, stack, context, poses, collector, light);
		} finally {
			poses.popPose();
		}
	}

	@WrapMethod(method = "renderMap", require = 0)
	private void zenith$map(PoseStack poses, SubmitNodeCollector collector, int light, ItemStack stack, Operation<Void> original) {
		if (zenith$hand == null) {
			original.call(poses, collector, light, stack);
			return;
		}
		poses.pushPose();
		try {
			zenith$hand.transformItem(poses);
			original.call(poses, collector, light, stack);
		} finally {
			poses.popPose();
		}
	}

	@WrapMethod(method = "renderPlayerArm", require = 0)
	private void zenith$emptyArm(PoseStack poses, SubmitNodeCollector collector, int light, float equip,
			float swing, HumanoidArm arm, Operation<Void> original) {
		if (!ModelScale.customSwing() || swing == 0) {
			original.call(poses, collector, light, equip, swing, arm);
			return;
		}
		poses.pushPose();
		try {
			ModelScale.swingDrift(poses, arm, swing);
			ModelScale.swingArc(poses, arm, swing);
			original.call(poses, collector, light, equip, 0f, arm);
		} finally {
			poses.popPose();
		}
	}

	@WrapMethod(method = "swingArm", require = 0)
	private void zenith$arc(float swing, PoseStack poses, int sign, HumanoidArm arm, Operation<Void> original) {
		if (!ModelScale.customSwing()) {
			original.call(swing, poses, sign, arm);
			return;
		}
		ModelScale.swingDrift(poses, arm, swing);
		ModelScale.swingArc(poses, arm, swing);
	}
}
