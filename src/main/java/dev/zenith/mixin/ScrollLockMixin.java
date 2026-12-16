package dev.zenith.mixin;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ScrollWheelHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hotbar scroll lock: scrolling past the last slot stays on it instead of wrapping to the first, and the other way round. */
@Mixin(ScrollWheelHandler.class)
abstract class ScrollLockMixin {
	@Inject(method = "getNextScrollWheelSelection(DII)I", at = @At("HEAD"), cancellable = true)
	private static void zenith$noWrap(double yOffset, int selected, int count, CallbackInfoReturnable<Integer> cir) {
		if (!Config.get().hotbarScrollLock || count != 9) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.screen != null) return;
		// Scrolling up moves to a lower slot and down to a higher one; it stops at either end instead of wrapping round.
		cir.setReturnValue(Math.clamp(selected - (int) Math.signum(yOffset), 0, count - 1));
	}
}
