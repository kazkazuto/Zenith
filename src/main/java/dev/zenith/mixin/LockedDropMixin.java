package dev.zenith.mixin;

import dev.zenith.feature.item.SlotLock;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LocalPlayer.class)
abstract class LockedDropMixin {
	@Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$keepLocked(boolean all, CallbackInfoReturnable<Boolean> cir) {
		if (SlotLock.keeps(((LocalPlayer) (Object) this).getInventory().getSelectedSlot())) cir.setReturnValue(false);
	}
}
