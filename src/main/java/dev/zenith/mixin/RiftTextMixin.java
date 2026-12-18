package dev.zenith.mixin;

import dev.zenith.feature.rift.AntiRift;
import dev.zenith.feature.rift.RiftNames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisplayRenderer.TextDisplayRenderer.class)
abstract class RiftTextMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$normalText(Display.TextDisplay entity, TextDisplayEntityRenderState state, float partial, CallbackInfo ci) {
		var text = state.textRenderState;
		if (!AntiRift.normalNames() || text == null) return;
		var normal = RiftNames.restore(text.text());
		if (normal == text.text()) return;
		state.textRenderState = new Display.TextDisplay.TextRenderState(normal, text.lineWidth(), text.textOpacity(), text.backgroundColor(), text.flags());
		var font = Minecraft.getInstance().font;
		var lines = font.split(normal, text.lineWidth()).stream().map(line -> new Display.TextDisplay.CachedLine(line, font.width(line))).toList();
		state.cachedInfo = new Display.TextDisplay.CachedInfo(lines, lines.stream().mapToInt(Display.TextDisplay.CachedLine::width).max().orElse(0));
	}
}
