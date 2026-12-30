package dev.zenith.mixin;

import dev.zenith.feature.item.MissingAccessories;
import dev.zenith.feature.item.SlotLock;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Locked slots can't be clicked, bound ones swap on a shift-click, and both are marked. */
@Mixin(AbstractContainerScreen.class)
abstract class SlotClickMixin {
	@Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$lockedSlot(Slot slot, int slotId, int button, ContainerInput input, CallbackInfo ci) {
		dev.zenith.feature.ActivePet.clicked((AbstractContainerScreen<?>) (Object) this, slot);
		if (SlotLock.clicked((AbstractContainerScreen<?>) (Object) this, slot, button, input)) ci.cancel();
	}

	@Inject(method = "extractSlot", at = @At("TAIL"), require = 0)
	private void zenith$lockMark(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		SlotLock.mark(g, slot);
		MissingAccessories.mark((AbstractContainerScreen<?>) (Object) this, g, slot);
	}
}
