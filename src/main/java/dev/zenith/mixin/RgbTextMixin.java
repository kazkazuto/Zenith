package dev.zenith.mixin;

import dev.zenith.feature.RgbEverything;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix3x2fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** RGB Everything: text drawn straight onto the screen. */
@Mixin(GuiGraphicsExtractor.class)
abstract class RgbTextMixin {
	@ModifyArg(method = "text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;IIIZ)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/state/gui/GuiTextRenderState;<init>(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;Lorg/joml/Matrix3x2fc;IIIIZZLnet/minecraft/client/gui/navigation/ScreenRectangle;)V"),
			index = 1, require = 0)
	private FormattedCharSequence zenith$rgb(Font font, FormattedCharSequence text, Matrix3x2fc pose, int x, int y, int color, int background, boolean shadow, boolean empty, ScreenRectangle scissor) {
		return RgbEverything.recolor(text, pose.m00() * x + pose.m20(), pose.m11() * y + pose.m21(), color);
	}
}
