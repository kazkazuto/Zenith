package dev.zenith.mixin;

import dev.zenith.feature.rift.AntiRift;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rift mobs the server has shrunk or blown up are drawn at their normal size. */
@Mixin(LivingEntityRenderer.class)
abstract class RiftScaleMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$normalSize(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		if (AntiRift.resized(entity) && entity.getScale() > 0) {
			// An upside-down mob is lifted by its displayed height.
			state.boundingBoxWidth /= entity.getScale();
			state.boundingBoxHeight /= entity.getScale();
			state.scale = 1f;
			state.ageScale = 1f;
			state.isBaby = false;
		}
		dev.zenith.feature.ModelScale.scaleModel(entity, state);
	}
}
