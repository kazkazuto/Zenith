package dev.zenith.mixin;

import dev.zenith.ui.MenuBlur;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The frosted menu blurs its panel and the game behind it by different amounts. */
@Mixin(GameRenderer.class)
abstract class MenuBlurMixin {
	@Inject(method = "processBlurEffect", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$menuBlur(CallbackInfo ci) {
		if (MenuBlur.run((GameRenderer) (Object) this)) ci.cancel();
	}
}
