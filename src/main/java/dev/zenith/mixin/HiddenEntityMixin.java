package dev.zenith.mixin;

import dev.zenith.feature.ScytheEffects;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Entity types listed under the scythe effects are not drawn (effects that are display entities, not particles). */
@Mixin(EntityRenderDispatcher.class)
abstract class HiddenEntityMixin {
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
	private <E extends Entity> void zenith$hidden(E entity, Frustum frustum, double x, double y, double z, CallbackInfoReturnable<Boolean> cir) {
		if (ScytheEffects.entityHidden(entity)) cir.setReturnValue(false);
	}
}
