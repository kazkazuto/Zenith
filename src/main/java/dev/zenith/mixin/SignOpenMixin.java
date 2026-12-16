package dev.zenith.mixin;

import dev.zenith.feature.auction.AuctionSearch;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the auction search take over its sign before the sign editor opens. */
@Mixin(LocalPlayer.class)
public abstract class SignOpenMixin {
	@Inject(method = "openTextEdit", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$auctionSign(SignBlockEntity sign, boolean front, CallbackInfo ci) {
		if (AuctionSearch.signOpening(sign, front)) ci.cancel();
	}
}
