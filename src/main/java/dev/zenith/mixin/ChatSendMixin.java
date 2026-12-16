package dev.zenith.mixin;

import dev.zenith.feature.chat.ChatTabs;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Only what's typed into the chat box goes to the open tab; what mods send is left alone. */
@Mixin(ChatScreen.class)
public class ChatSendMixin {
	@ModifyVariable(method = "handleChatInput", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
	private String zenith$toTab(String message) {
		return ChatTabs.send(message);
	}
}
