package dev.zenith.mixin;

import dev.zenith.feature.dungeon.ChestProfit;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerScreen.class)
abstract class ChestProfitMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, require = 0)
    private void zenith$reward(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (ChestProfit.render((AbstractContainerScreen<?>)(Object)this, g, mx, my)) ci.cancel();
    }

    @Inject(method = "extractSlot", at = @At("HEAD"), cancellable = true, require = 0, order = 900)
    private void zenith$hideRun(GuiGraphicsExtractor g, Slot slot, int mx, int my, CallbackInfo ci) {
        if (ChestProfit.hidden((AbstractContainerScreen<?>)(Object)this, slot)) ci.cancel();
    }

    @Inject(method = "isHovering(Lnet/minecraft/world/inventory/Slot;DD)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void zenith$hideRunTooltip(Slot slot, double x, double y, CallbackInfoReturnable<Boolean> cir) {
        if (ChestProfit.hidden((AbstractContainerScreen<?>)(Object)this, slot)) cir.setReturnValue(false);
    }

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true, require = 0, order = 900)
    private void zenith$blockHiddenRun(Slot slot, int id, int button, ContainerInput input, CallbackInfo ci) {
        if (ChestProfit.hidden((AbstractContainerScreen<?>)(Object)this, slot)) ci.cancel();
    }
}
