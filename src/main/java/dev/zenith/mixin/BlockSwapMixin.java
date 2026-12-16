package dev.zenith.mixin;

import dev.zenith.feature.world.BlockSwaps;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BlockStateModelSet.class)
abstract class BlockSwapMixin {
	@ModifyVariable(method = "get", at = @At("HEAD"), argsOnly = true, require = 0)
	private BlockState zenith$swap(BlockState state) {
		return BlockSwaps.swapped(state);
	}
}
