package dev.zenith.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.zenith.feature.fx.ParticleCosmetics;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.renderer.state.gui.pip.GuiEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the particle cosmetics when a player is drawn on a menu instead of in the world, where they'd face another way. */
@Mixin(GuiEntityRenderer.class)
abstract class GuiFigureMixin {
	@Inject(method = "renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("HEAD"), require = 0)
	private void zenith$menuFigure(GuiEntityRenderState state, PoseStack pose, CallbackInfo ci) {
		ParticleCosmetics.onMenu = true;
	}

	@Inject(method = "renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V", at = @At("RETURN"), require = 0)
	private void zenith$menuFigureDone(GuiEntityRenderState state, PoseStack pose, CallbackInfo ci) {
		ParticleCosmetics.onMenu = false;
	}
}
