package dev.zenith.mixin;

import dev.zenith.feature.RgbEverything;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** RGB Everything: leaves the command popup alone, so you can see which entry is picked. */
@Mixin(targets = "net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList")
abstract class RgbSuggestionsMixin {
	@Unique
	private RgbEverything.Area zenith$before;

	@Inject(method = "extractRenderState", at = @At("HEAD"), require = 0)
	private void zenith$in(CallbackInfo ci) {
		zenith$before = RgbEverything.area;
		RgbEverything.area = RgbEverything.Area.SUGGESTIONS;
	}

	@Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
	private void zenith$out(CallbackInfo ci) {
		RgbEverything.area = zenith$before;
	}
}
