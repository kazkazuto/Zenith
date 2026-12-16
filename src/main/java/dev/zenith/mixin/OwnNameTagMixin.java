package dev.zenith.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Own name tag: the game never shows the camera's own name tag; in third person, with the setting on, yours shows. */
@Mixin(AvatarRenderer.class)
abstract class OwnNameTagMixin {
	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/Avatar;D)Z", at = @At("RETURN"), cancellable = true)
	private void zenith$ownNameTag(Avatar entity, double distance, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() || !dev.zenith.Config.get().ownNameTag && dev.zenith.feature.Status.mine() == null) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && entity == mc.player && !mc.options.getCameraType().isFirstPerson() && !mc.options.hideGui) cir.setReturnValue(true);
	}
}
