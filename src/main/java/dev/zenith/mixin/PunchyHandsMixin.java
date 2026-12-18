package dev.zenith.mixin;

import dev.zenith.feature.PunchyHands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "punchy.config.PunchyConfig", remap = false)
abstract class PunchyHandsMixin {
	@Inject(method = "isModEnabled", at = @At("HEAD"), cancellable = true, require = 0, remap = false)
	private static void zenith$useZenithHands(CallbackInfoReturnable<Boolean> result) {
		if (PunchyHands.suppressLegacyPunchy()) result.setReturnValue(false);
	}
}
