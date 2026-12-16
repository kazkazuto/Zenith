package dev.zenith.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rarity marks drawn with each slot (behind the item and under tooltips). */
@Mixin(AbstractContainerScreen.class)
abstract class SlotMarkMixin {
	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void zenith$rarityBehind(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		dev.zenith.feature.RarityMarks.behind(g, slot.getItem(), slot.x, slot.y, dev.zenith.feature.RarityMarks.Where.SCREENS);
	}

	@Inject(method = "extractSlot", require = 0, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;itemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"))
	private void zenith$rarityFront(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		dev.zenith.feature.RarityMarks.front(g, slot.getItem(), slot.x, slot.y, dev.zenith.feature.RarityMarks.Where.SCREENS);
	}
}
