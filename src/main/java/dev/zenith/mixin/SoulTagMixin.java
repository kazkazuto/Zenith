package dev.zenith.mixin;

import dev.zenith.feature.combat.FadedSouls;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class SoulTagMixin {
	/** The fake Livids are left off the screen. */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$hideFakeLivid(Entity entity, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
		if (dev.zenith.feature.dungeon.LividHighlight.hidden(entity)) cir.setReturnValue(false);
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$hideSoulTag(Entity entity, EntityRenderState state, float partial, CallbackInfo ci) {
		if (FadedSouls.hideTag(entity)) state.nameTag = null;
	}
}
