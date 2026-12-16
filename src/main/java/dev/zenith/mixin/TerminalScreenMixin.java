package dev.zenith.mixin;

import dev.zenith.feature.dungeon.Terminals;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Terminal solvers: wrong clicks stopped, and the custom terminal menu drawn and clicked in place of the window. */
@Mixin(AbstractContainerScreen.class)
abstract class TerminalScreenMixin {
	@Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
	private void zenith$terminalClick(Slot slot, int slotId, int button, ContainerInput input, CallbackInfo ci) {
		var screen = (AbstractContainerScreen<?>) (Object) this;
		// Switching profile (Profile Management → Switch to Profile): storage pages are the other profile's now.
		if (slot != null && dev.zenith.core.Text.plain(slot.getItem().getHoverName()).trim().equals("Switch to Profile"))
			dev.zenith.storage.AutoCheck.profileSwitched();
		if (Terminals.INSTANCE == null) return;
		// The drop key (held, it repeats fast) counts as a left click, so you can sweep the mouse over a terminal.
		if (input == ContainerInput.THROW) button = 0;
		else if (input != ContainerInput.PICKUP) return;
		if (Terminals.INSTANCE.intercept(screen, slot, button)) ci.cancel();
	}

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true, order = 900)
	private void zenith$terminalMenu(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		var screen = (AbstractContainerScreen<?>) (Object) this;
		if (Terminals.INSTANCE == null || !Terminals.INSTANCE.takesOver(screen)) return;
		Terminals.INSTANCE.drawCustom(g, Terminals.view(screen), screen.width, screen.height, mouseX, mouseY);
		ci.cancel();
	}

	@Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, order = 900)
	private void zenith$terminalMenuClick(MouseButtonEvent event, boolean doubleClick, CallbackInfoReturnable<Boolean> cir) {
		var screen = (AbstractContainerScreen<?>) (Object) this;
		if (Terminals.INSTANCE == null || !Terminals.INSTANCE.takesOver(screen)) return;
		Terminals.INSTANCE.clickCustom(Terminals.view(screen), screen.width, screen.height, event.x(), event.y(), event.button());
		cir.setReturnValue(true);
	}

	@Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true, order = 900)
	private void zenith$terminalMenuDrop(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
		var screen = (AbstractContainerScreen<?>) (Object) this;
		if (Terminals.INSTANCE == null || !Terminals.INSTANCE.takesOver(screen)) return;
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (!mc.options.keyDrop.matches(event)) return;
		double mx = mc.mouseHandler.getScaledXPos(mc.getWindow()), my = mc.mouseHandler.getScaledYPos(mc.getWindow());
		Terminals.INSTANCE.clickCustom(Terminals.view(screen), screen.width, screen.height, mx, my, 0);
		cir.setReturnValue(true);
	}
}
