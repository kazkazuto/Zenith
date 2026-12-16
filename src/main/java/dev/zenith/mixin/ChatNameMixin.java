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
		return dev.zenith.feature.GradientNames.animate(CustomNames.animate(original));
	}
}
