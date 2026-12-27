package dev.zenith.mixin;

import dev.zenith.feature.item.InventoryButtons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Run after inventory slots, before either the vanilla or customized tooltip is drawn.
@Mixin(net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class)
abstract class InventoryButtonLayerMixin {
	@Inject(method = "extractContents", at = @At("TAIL"), require = 0)
	private void zenith$buttons(net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my, float tick, CallbackInfo ci) {
		if ((Object)this instanceof InventoryScreen inv) InventoryButtons.draw(inv,g,mx,my);
	}
}

@Mixin(AbstractRecipeBookScreen.class)
abstract class InventoryRecipeButtonMixin {
	@Inject(method = "initButton", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$shortcutSpace(CallbackInfo ci) {
		if ((Object)this instanceof InventoryScreen && InventoryButtons.active()) ci.cancel();
	}
}

@Mixin(RecipeBookComponent.class)
abstract class InventoryRecipeBookMixin {
	// A previously open recipe book would move the inventory. Leave the real book preference alone.
	@Inject(method = "isVisibleAccordingToBookData", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$hideBook(CallbackInfoReturnable<Boolean> cir) {
		if (Minecraft.getInstance().screen instanceof InventoryScreen && InventoryButtons.active()) cir.setReturnValue(false);
	}
}

@Mixin(EffectsInInventory.class)
abstract class InventoryEffectsMixin {
	@ModifyConstant(method = {"canSeeEffects", "extractRenderState"}, constant = @Constant(intValue = 2, ordinal = 0), require = 0)
	private int zenith$makeRoom(int gap) {
		return Minecraft.getInstance().screen instanceof InventoryScreen && InventoryButtons.hasSide(true) ? gap + 22 : gap;
	}
}
