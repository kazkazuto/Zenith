package dev.zenith.mixin;

import dev.zenith.feature.RgbEverything;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** RGB Everything: says when a tooltip is being drawn, so item lore can keep its own colors. */
@Mixin(GuiGraphicsExtractor.class)
abstract class RgbTooltipMixin {
	@Unique
	private RgbEverything.Area zenith$before;

	@Inject(method = "tooltip", at = @At("HEAD"), require = 0)
	private void zenith$in(CallbackInfo ci) {
		zenith$before = RgbEverything.area;
		RgbEverything.area = RgbEverything.Area.TOOLTIP;
	}

	@Inject(method = "tooltip", at = @At("RETURN"), require = 0)
	private void zenith$out(CallbackInfo ci) {
		RgbEverything.area = zenith$before;
	}
}
