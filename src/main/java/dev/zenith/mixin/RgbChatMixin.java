package dev.zenith.mixin;

import dev.zenith.feature.RgbEverything;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** RGB Everything: chat, in game and with the chat box open. */
@Mixin(ChatComponent.class)
abstract class RgbChatMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("HEAD"), require = 0)
	private void zenith$chatIn(CallbackInfo ci) {
		RgbEverything.area = RgbEverything.Area.CHAT;
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("RETURN"), require = 0)
	private void zenith$chatOut(CallbackInfo ci) {
		RgbEverything.area = null;
	}
}
