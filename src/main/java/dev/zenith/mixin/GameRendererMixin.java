package dev.zenith.mixin;

import dev.zenith.feature.DropAlerts;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
	/** The totem animation, which the server plays for its drop pop-up; Drop Alerts may put its own in that one's place. */
	@Inject(method = "displayItemActivation", at = @At("HEAD"), cancellable = true)
	private void zenith$serverPopUp(ItemStack stack, CallbackInfo ci) {
		if (DropAlerts.itemPopUp(stack)) ci.cancel();
	}

	/** No hand or held item while a drop scene plays, or in freecam (as in spectator mode) unless it asks for them. */
	@Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
	private void zenith$noHandInScene(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		if (dev.zenith.feature.scene.DropScenes.showing() || dev.zenith.api.Ext.freecam() && !dev.zenith.api.Ext.freecamHand()) ci.cancel();
	}
}
