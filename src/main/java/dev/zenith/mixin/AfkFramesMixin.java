package dev.zenith.mixin;

import com.mojang.blaze3d.platform.FramerateLimitTracker;
import dev.zenith.feature.Afk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AFK performance mode needs few frames: there's only a menu to look at. */
@Mixin(FramerateLimitTracker.class)
abstract class AfkFramesMixin {
	@Inject(method = "getFramerateLimit", at = @At("RETURN"), cancellable = true, require = 0)
	private void zenith$fewer(CallbackInfoReturnable<Integer> cir) {
		if (cir.getReturnValueI() > Afk.QUIET_FPS && Afk.quiet()) cir.setReturnValue(Afk.QUIET_FPS);
	}
}
