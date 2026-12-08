package dev.zenith.mixin;

import dev.zenith.feature.CustomNames;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Custom names in the tab list, coloured as they're drawn. */
@Mixin(PlayerTabOverlay.class)
abstract class TabNameMixin {
	@ModifyArg(method = "extractRenderState", at = @At(value = "INVOKE", target =
			"Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"), index = 1)
	private Component zenith$customNames(Component original) {
		return dev.zenith.feature.Badges.badged((java.util.UUID) null, dev.zenith.staff.StaffFeatures.decorate(CustomNames.apply(original, true)));
	}
}
