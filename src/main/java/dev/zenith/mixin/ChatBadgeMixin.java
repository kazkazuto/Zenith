package dev.zenith.mixin;

import dev.zenith.feature.ChatBadges;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(GuiMessage.class)
abstract class ChatBadgeMixin {
	@ModifyArg(method = "splitLines", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/gui/components/ComponentRenderUtils;wrapComponents(Lnet/minecraft/network/chat/FormattedText;ILnet/minecraft/client/gui/Font;)Ljava/util/List;"),
			index = 0, require = 0)
	private FormattedText zenith$staffMarker(FormattedText content) {
		return content instanceof Component message ? ChatBadges.decorate(message) : content;
	}
}
