package dev.zenith.mixin;

import dev.zenith.feature.rift.AntiRift;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Anti Rift draws a mob at its normal size; its name tag and whatever rides it come down to match. */
@Mixin(EntityRenderer.class)
abstract class RiftRiderMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$rider(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		if (!(entity instanceof net.minecraft.world.entity.player.Player) && state.nameTag != null && AntiRift.normalNames()) {
			state.nameTag = dev.zenith.feature.rift.RiftNames.restore(state.nameTag);
		}
		if (entity instanceof LivingEntity living && AntiRift.resized(living) && living.getScale() > 0 && state.nameTagAttachment != null) {
			state.nameTagAttachment = state.nameTagAttachment.scale(1 / living.getScale());
		}
		if (entity.getVehicle() != null) state.y -= AntiRift.riderDrop(entity);
	}
}
