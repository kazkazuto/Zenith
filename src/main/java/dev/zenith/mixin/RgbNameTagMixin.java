package dev.zenith.mixin;

import dev.zenith.feature.RgbEverything;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** RGB Everything: name tags in the world. */
@Mixin(EntityRenderer.class)
abstract class RgbNameTagMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$rgbName(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		if (state.nameTag != null) state.nameTag = RgbEverything.nameTag(state.nameTag);
	}
}
