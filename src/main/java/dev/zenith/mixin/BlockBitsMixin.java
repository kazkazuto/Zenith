package dev.zenith.mixin;

import dev.zenith.feature.world.HideBlockBits;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The bits from a block breaking, and from it being hit. */
@Mixin(ClientLevel.class)
abstract class BlockBitsMixin {
	@Inject(method = "addDestroyBlockEffect", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$broken(BlockPos pos, BlockState state, CallbackInfo ci) {
		if (HideBlockBits.hides()) ci.cancel();
	}

	@Inject(method = "addBreakingBlockEffect", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$hit(BlockPos pos, Direction side, CallbackInfo ci) {
		if (HideBlockBits.hides()) ci.cancel();
	}
}
