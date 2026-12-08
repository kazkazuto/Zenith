package dev.zenith.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * You closing a menu yourself (Esc, or the inventory key) goes through here; the server closing it (a teleport, a
 * lobby change) doesn't, so AFK mode can tell the two apart.
 */
@Mixin(LocalPlayer.class)
abstract class AfkCloseMixin {
	@Inject(method = "closeContainer", at = @At("HEAD"))
	private void zenith$closedByYou(CallbackInfo ci) {
		dev.zenith.feature.Afk.closedByYou(Minecraft.getInstance().screen);
	}
}
