package dev.zenith.mixin;

import dev.zenith.feature.StaffFollow;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Noclip while following: the game doesn't push you out of the blocks you're passing through. */
@Mixin(LocalPlayer.class)
abstract class FollowNoclipPushMixin {
	@Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$noPush(double x, double z, CallbackInfo ci) {
		if (StaffFollow.noclipping()) ci.cancel();
	}
}
