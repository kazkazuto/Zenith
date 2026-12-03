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
	@Inject(method = "getNextScrollWheelSelection(DII)I", at = @At("RETURN"), cancellable = true)
	private static void zenith$noWrap(double yOffset, int selected, int count, CallbackInfoReturnable<Integer> cir) {
		if (!Config.get().hotbarScrollLock || count != 9) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.screen != null) return;
		int result = cir.getReturnValue();
		// Scrolling up moves to a lower slot and down to a higher one; a result that went the other way wrapped round.
		if (yOffset > 0 && result > selected || yOffset < 0 && result < selected) cir.setReturnValue(selected);
	}
}
