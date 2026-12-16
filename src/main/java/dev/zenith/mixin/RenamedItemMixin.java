package dev.zenith.mixin;

import dev.zenith.feature.custom.ItemCustomizer;
import net.minecraft.client.gui.Gui;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Item Customizer: your name for an item in the pop-up above the hotbar. Only what is drawn changes. */
@Mixin(Gui.class)
abstract class RenamedItemMixin {
	@Redirect(method = "extractSelectedItemName", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getHoverName()Lnet/minecraft/network/chat/Component;"), require = 0)
	private Component zenith$renamed(ItemStack stack) {
		Component name = ItemCustomizer.renamed(stack);
		return name != null ? name : stack.getHoverName();
	}
}
