package dev.zenith.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.zenith.feature.combat.FadedSouls;
import dev.zenith.feature.combat.SoulAlpha;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Faded souls are drawn the way the game draws a teammate's invisible body: see-through. */
@Mixin(LivingEntityRenderer.class)
abstract class SoulRendererMixin {
	private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$markSoul(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo ci) {
		((SoulAlpha) state).zenith$soulAlpha(FadedSouls.alpha(entity));
	}

	@ModifyExpressionValue(method = SUBMIT, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;isBodyVisible(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;)Z"), require = 0)
	private boolean zenith$seeThrough(boolean visible, @Local(argsOnly = true) LivingEntityRenderState state) {
		return visible && ((SoulAlpha) state).zenith$soulAlpha() < 0;
	}

	@ModifyExpressionValue(method = SUBMIT, at = @At(value = "CONSTANT", args = "intValue=654311423"), require = 0)
	private int zenith$soulTint(int teammate, @Local(argsOnly = true) LivingEntityRenderState state) {
		float alpha = ((SoulAlpha) state).zenith$soulAlpha();
		return alpha < 0 ? teammate : Math.round(alpha * 255) << 24 | 0xFFFFFF;
	}
}
