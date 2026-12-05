package dev.zenith.mixin;

import dev.zenith.feature.scene.DropScenes;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a drop scene plays it is the whole screen: the HUD is skipped and the scene drawn instead. */
@Mixin(Gui.class)
abstract class DropSceneHudMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void zenith$sceneOnly(GuiGraphicsExtractor g, DeltaTracker delta, CallbackInfo ci) {
		if (!DropScenes.showing()) return;
		DropScenes.draw(g);
		ci.cancel();
	}
}
