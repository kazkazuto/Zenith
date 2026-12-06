package dev.zenith.mixin;

import dev.zenith.storage.StorageOverview;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The chest's own background isn't drawn behind the storage view (it showed through as stray chest windows). */
@Mixin(ContainerScreen.class)
abstract class StorageChestBackgroundMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void zenith$noChest(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (StorageOverview.active((ContainerScreen) (Object) this)) ci.cancel();
	}
}
