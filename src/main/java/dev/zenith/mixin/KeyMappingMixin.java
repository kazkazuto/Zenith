package dev.zenith.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Extra keys: a key that should read as held down does. Key combos: one without its modifiers does nothing. */
@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
	@Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
	private void zenith$extraKeys(CallbackInfoReturnable<Boolean> cir) {
		KeyMapping self = (KeyMapping) (Object) this;
		if (dev.zenith.feature.ExtraKeys.holds(self)) cir.setReturnValue(true);
		else if (!dev.zenith.Keys.allows(self)) cir.setReturnValue(false);
	}

	/** A key with modifiers doesn't count a press made without them. */
	@Inject(method = "lambda$click$0", at = @At("HEAD"), cancellable = true, require = 0)
	private static void zenith$comboClick(KeyMapping mapping, CallbackInfo ci) {
		if (!dev.zenith.Keys.allows(mapping)) ci.cancel();
	}
}
