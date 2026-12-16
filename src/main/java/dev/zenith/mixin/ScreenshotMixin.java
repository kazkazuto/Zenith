package dev.zenith.mixin;

import dev.zenith.feature.Screenshots;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Consumer;

/** The game reports a saved screenshot through a callback; that's when it can be copied. */
@Mixin(Screenshot.class)
abstract class ScreenshotMixin {
	@ModifyVariable(method = "grab(Ljava/io/File;Ljava/lang/String;Lcom/mojang/blaze3d/pipeline/RenderTarget;ILjava/util/function/Consumer;)V",
			at = @At("HEAD"), argsOnly = true, require = 0)
	private static Consumer<Component> zenith$saved(Consumer<Component> report) {
		return message -> {
			if (!Screenshots.taken(message)) report.accept(message);
		};
	}
}
