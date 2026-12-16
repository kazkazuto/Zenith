package dev.zenith.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
abstract class EntityMixin {
	/** Free look: the mouse turns the camera, and your head stays where it was. */
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void zenith$freecamTurn(double yRot, double xRot, CallbackInfo ci) {
		if ((Object) this != Minecraft.getInstance().player) return;
		if (dev.zenith.feature.Freelook.active() && !dev.zenith.api.Ext.freecam()) {
			dev.zenith.feature.Freelook.turn(yRot, xRot);
			ci.cancel();
		}
	}
}
