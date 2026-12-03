package dev.zenith.mixin;

import dev.zenith.feature.Freecam;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Freecam: movement, attack and use keys read as released for the player, so your body stays still and
 * touches nothing. Freecam itself reads those keys straight off the keyboard (Keys.held), past this.
 */
@Mixin(KeyMapping.class)
abstract class KeyMappingMixin {
	@Inject(method = "isDown", at = @At("HEAD"), cancellable = true)
	private void zenith$freecam(CallbackInfoReturnable<Boolean> cir) {
		KeyMapping self = (KeyMapping) (Object) this;
		if (Freecam.blocks(self)) cir.setReturnValue(false);
		else if (dev.zenith.feature.ExtraKeys.holds(self)) cir.setReturnValue(true);
	}
}
