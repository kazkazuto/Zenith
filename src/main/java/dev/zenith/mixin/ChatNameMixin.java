package dev.zenith.mixin;

import dev.zenith.feature.CustomNames;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Chat lines pass through these two drawing helpers (chat open and closed): custom rainbow names are painted here, every frame. */
@Mixin(targets = {"net.minecraft.client.gui.components.ChatComponent$DrawingFocusedGraphicsAccess",
		"net.minecraft.client.gui.components.ChatComponent$DrawingBackgroundGraphicsAccess"})
abstract class ChatNameMixin {
	@ModifyVariable(method = "handleMessage", at = @At("HEAD"), argsOnly = true)
	private FormattedCharSequence zenith$customNames(FormattedCharSequence original) {
		FormattedCharSequence named = CustomNames.animate(original);
		// The server's big drop-banner fonts belong on screen pop-ups; in chat they draw as huge glowing letters.
		return sink -> named.accept((i, style, cp) -> sink.accept(i,
				style.getFont() instanceof net.minecraft.network.chat.FontDescription.Resource r
						&& dev.zenith.feature.DropAlerts.isDropFont(r.id().toString())
						? style.withFont(net.minecraft.network.chat.FontDescription.DEFAULT) : style, cp));
	}
}
