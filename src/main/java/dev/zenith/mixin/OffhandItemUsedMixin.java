package dev.zenith.mixin;

import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** With off-hand blocking on, the off hand doesn't dip down and back up when something is used with it either. */
@Mixin(ItemInHandRenderer.class)
public class OffhandItemUsedMixin {
	@Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
	private void zenith$noOffhandDip(InteractionHand hand, CallbackInfo ci) {
		if (hand == InteractionHand.OFF_HAND && dev.zenith.Config.get().offhandBlock) ci.cancel();
	}
}
