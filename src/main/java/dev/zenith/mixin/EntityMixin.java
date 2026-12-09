package dev.zenith.mixin;

import dev.zenith.feature.Freecam;
import dev.zenith.feature.PlayerEsp;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMixin {
	/** Freecam: the mouse turns the camera, and your head stays where it was. */
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void zenith$freecamTurn(double yRot, double xRot, CallbackInfo ci) {
		if ((Object) this != Minecraft.getInstance().player) return;
		if (dev.zenith.feature.Freelook.active() && !Freecam.active()) {
			dev.zenith.feature.Freelook.turn(yRot, xRot);
			ci.cancel();
			return;
		}
		if (!Freecam.active()) return;
		Freecam.turn(yRot, xRot);
		ci.cancel();
	}

	/** Player ESP: the outline's colour. */
	@Inject(method = "getTeamColor", at = @At("HEAD"), cancellable = true)
	private void zenith$espColor(CallbackInfoReturnable<Integer> cir) {
		if (PlayerEsp.targets((Entity) (Object) this)) cir.setReturnValue(PlayerEsp.color());
	}
}
