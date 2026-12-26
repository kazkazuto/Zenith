package dev.zenith.mixin;

import dev.zenith.feature.ItemDesign;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Design: the Cards frame and background in place of the game's. */
@Mixin(TooltipRenderUtil.class)
abstract class TooltipFrameMixin {
	@Inject(method = "extractTooltipBackground", at = @At("HEAD"), cancellable = true, require = 0)
	private static void zenith$frame(GuiGraphicsExtractor g, int x, int y, int width, int height, Identifier style, CallbackInfo ci) {
		if (ItemDesign.frame(g, x, y, width, height, style)) ci.cancel();
	}
}
