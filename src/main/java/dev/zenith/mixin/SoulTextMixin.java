package dev.zenith.mixin;

import dev.zenith.feature.combat.FadedSouls;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DisplayRenderer.TextDisplayRenderer.class)
abstract class SoulTextMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$hideSoulText(Display.TextDisplay entity, TextDisplayEntityRenderState state, float partial, CallbackInfo ci) {
		if (FadedSouls.hideTag(entity)) {
			state.textRenderState = null;
			state.cachedInfo = null;
		}
	}
}
