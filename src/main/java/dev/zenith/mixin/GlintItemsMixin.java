package dev.zenith.mixin;

import dev.zenith.feature.GlintItems;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Items you gave a glint with /z glint shine. */
@Mixin(ItemStack.class)
abstract class GlintItemsMixin {
	@Inject(method = "hasFoil", at = @At("HEAD"), cancellable = true)
	private void zenith$glint(CallbackInfoReturnable<Boolean> cir) {
		if (GlintItems.has((ItemStack) (Object) this)) cir.setReturnValue(true);
	}
}
