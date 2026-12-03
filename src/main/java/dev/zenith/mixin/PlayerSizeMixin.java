package dev.zenith.mixin;

import dev.zenith.feature.PlayerSize;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tiny players: other players are drawn smaller, on your screen only. */
@Mixin(LivingEntityRenderer.class)
abstract class PlayerSizeMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void zenith$tiny(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		PlayerSize.shrink(entity, state);
	}
}
