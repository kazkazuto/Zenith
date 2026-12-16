package dev.zenith.mixin;

import dev.zenith.feature.chat.ChatTabs;
import dev.zenith.feature.chat.ChatWindows;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps lines the open tab or a chat window has taken from being laid out. The message itself is kept. */
@Mixin(ChatComponent.class)
public class ChatFilterMixin {
	@Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"), cancellable = true, require = 0)
	private void zenith$filter(GuiMessage message, CallbackInfo ci) {
		if (ChatTabs.hides(message.content()) || ChatWindows.hides(message.content())) ci.cancel();
	}
}
