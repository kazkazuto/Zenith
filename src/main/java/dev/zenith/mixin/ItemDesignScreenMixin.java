package dev.zenith.mixin;

import dev.zenith.feature.ItemDesign;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Item Design: the tooltip of the hovered slot in inventories and chests. */
@Mixin(AbstractContainerScreen.class)
abstract class ItemDesignScreenMixin {
	@Shadow
	protected Slot hoveredSlot;

	@Shadow
	@Final
	protected AbstractContainerMenu menu;

	@Shadow
	protected abstract List<Component> getTooltipFromContainerItem(ItemStack stack);

	@Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$design(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
		if (!ItemDesign.on() || hoveredSlot == null || !hoveredSlot.hasItem() || !menu.getCarried().isEmpty()) return;
		ItemStack stack = hoveredSlot.getItem();
		if (ItemDesign.show(g, Minecraft.getInstance().font, stack, getTooltipFromContainerItem(stack), mouseX, mouseY)) ci.cancel();
	}
}
