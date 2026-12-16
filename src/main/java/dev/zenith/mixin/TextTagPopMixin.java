package dev.zenith.mixin;

import dev.zenith.feature.NametagPopout;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A floating mob name that pops out is drawn the see-through way. */
@Mixin(DisplayRenderer.TextDisplayRenderer.class)
abstract class TextTagPopMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$pop(Display.TextDisplay tag, TextDisplayEntityRenderState state, float partialTick, CallbackInfo ci) {
		Display.TextDisplay.TextRenderState text = state.textRenderState;
		if (text == null || (text.flags() & 2) != 0 || !NametagPopout.popsText(tag, partialTick)) return;
		state.textRenderState = new Display.TextDisplay.TextRenderState(text.text(), text.lineWidth(), text.textOpacity(), text.backgroundColor(), (byte) (text.flags() | 2));
	}
}
