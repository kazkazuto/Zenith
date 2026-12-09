package dev.zenith.mixin;

import dev.zenith.feature.dungeon.FunnyMap;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Funny Map edit mode: middle-click picks the block to place instead of the game's pick block. */
@Mixin(Minecraft.class)
abstract class FunnyMapMixin {
	@Inject(method = "pickBlockOrEntity", at = @At("HEAD"), cancellable = true)
	private void zenith$funnyPick(CallbackInfo ci) {
		if (FunnyMap.pick()) ci.cancel();
	}
}
