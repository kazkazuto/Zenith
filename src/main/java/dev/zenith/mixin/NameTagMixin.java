package dev.zenith.mixin;

import dev.zenith.feature.CustomNames;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom names on the name tags over players' heads. */
@Mixin(LivingEntityRenderer.class)
abstract class NameTagMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void zenith$customNames(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		if (entity instanceof Player && state.nameTag != null) state.nameTag = dev.zenith.feature.Badges.badged(entity.getUUID(), dev.zenith.staff.StaffFeatures.decorate(CustomNames.apply(state.nameTag, true)));
	}
}
