package dev.zenith.mixin;

import dev.zenith.storage.StorageOverview;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The storage view brings its own backdrop (its opacity setting, clear at zero), so the game's blur and dim are skipped. */
@Mixin(Screen.class)
abstract class StorageBackdropMixin {
	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void zenith$storageBackdrop(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		if (StorageOverview.active((Screen) (Object) this)) ci.cancel();
	}
}
