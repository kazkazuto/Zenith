package dev.zenith.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.zenith.feature.HandCustomizer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Hand and item animations: your own place, size and movement for what you hold in first person. */
@Mixin(ItemInHandRenderer.class)
abstract class HandCustomizerMixin {
	@Unique private final HandCustomizer.Clock zenith$clock = new HandCustomizer.Clock();
	/** The arm being drawn, or null outside of it. */
	@Unique private HumanoidArm zenith$arm;
	@Unique private boolean zenith$main;

	@WrapOperation(method = "renderHandsWithItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;getAttackAnim(F)F"), require = 0)
	private float zenith$progress(LocalPlayer player, float partialTick, Operation<Float> original) {
		return zenith$clock.progress(player, partialTick, original.call(player, partialTick), ((SwingDurationAccess) player).zenith$swingDuration());
	}

	@ModifyConstant(method = "renderHandsWithItems", constant = @Constant(floatValue = 0.1f), require = 0)
	private float zenith$sway(float lag) {
		return lag * HandCustomizer.sway();
	}

	@WrapMethod(method = "renderArmWithItem", require = 0)
	private void zenith$hand(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand side, float swing, ItemStack stack, float equip, PoseStack poses,
			SubmitNodeCollector collector, int light, Operation<Void> original) {
		if (!HandCustomizer.on()) {
			original.call(player, partialTick, pitch, side, swing, stack, equip, poses, collector, light);
			return;
		}
		zenith$main = side == InteractionHand.MAIN_HAND;
		zenith$arm = zenith$main ? player.getMainArm() : player.getMainArm().getOpposite();
		poses.pushPose();
		try {
			HandCustomizer.place(poses, zenith$main, zenith$arm);
			original.call(player, partialTick, pitch, side, HandCustomizer.still() ? 0f : swing, stack, HandCustomizer.dip(equip), poses, collector, light);
		} finally {
			poses.popPose();
			zenith$arm = null;
		}
	}

	@WrapMethod(method = "swingArm", require = 0)
	private void zenith$swing(float swing, PoseStack poses, int sign, HumanoidArm arm, Operation<Void> original) {
		if (HandCustomizer.ownSwing()) HandCustomizer.swing(poses, arm, swing);
		else original.call(swing, poses, sign, arm);
	}

	@WrapMethod(method = "renderItem", require = 0)
	private void zenith$item(LivingEntity entity, ItemStack stack, ItemDisplayContext context, PoseStack poses, SubmitNodeCollector collector, int light, Operation<Void> original) {
		if (zenith$arm == null || !context.firstPerson()) {
			original.call(entity, stack, context, poses, collector, light);
			return;
		}
		poses.pushPose();
		try {
			HandCustomizer.shape(poses, zenith$main, zenith$arm);
			original.call(entity, stack, context, poses, collector, light);
		} finally {
			poses.popPose();
		}
	}
}
