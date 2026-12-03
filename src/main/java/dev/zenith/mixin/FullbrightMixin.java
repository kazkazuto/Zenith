package dev.zenith.mixin;

import dev.zenith.feature.Fullbright;
import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fullbright: the brightness setting reads higher, but only to the lighting, so the saved setting never changes. */
@Mixin(OptionInstance.class)
abstract class FullbrightMixin {
	@Inject(method = "get", at = @At("HEAD"), cancellable = true)
	private void zenith$fullbright(CallbackInfoReturnable<Object> cir) {
		Double bright = Fullbright.gamma((OptionInstance<?>) (Object) this);
		if (bright != null) cir.setReturnValue(bright);
	}
}
