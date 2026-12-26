package dev.zenith.mixin;

import dev.zenith.feature.ItemDesign;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Design: tooltips asked for by stack (the storage view, the recipe viewer, profiles). */
@Mixin(GuiGraphicsExtractor.class)
abstract class ItemDesignMixin {
	@Inject(method = "setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$design(Font font, ItemStack stack, int x, int y, CallbackInfo ci) {
		if (ItemDesign.show((GuiGraphicsExtractor) (Object) this, font, stack, x, y)) ci.cancel();
	}
}
