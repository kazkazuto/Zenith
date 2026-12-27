package dev.zenith.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import dev.zenith.feature.item.GlassInventory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InventoryScreen.class)
abstract class GlassInventoryMixin {
	@Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$hideCraftingLabel(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) {
		if (dev.zenith.feature.item.InventoryButtons.active()) ci.cancel();
	}

	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"), require = 0)
	private void zenith$glass(GuiGraphicsExtractor g, RenderPipeline pipeline, Identifier texture, int x, int y, float u, float v, int w, int h, int tw, int th, Operation<Void> original) {
		if (!GlassInventory.on()) original.call(g, pipeline, texture, x, y, u, v, w, h, tw, th);
		else GlassInventory.background(g, (AbstractContainerScreen<?>) (Object) this, w, h);
	}
}
