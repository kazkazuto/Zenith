package dev.zenith.mixin;

import dev.zenith.feature.NametagPopout;
import net.minecraft.client.renderer.entity.DisplayRenderer;
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pop-out labels use solid depth-writing text, placed ahead of occluding mobs. */
@Mixin(DisplayRenderer.TextDisplayRenderer.class)
abstract class TextTagPopMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$pop(Display.TextDisplay tag, TextDisplayEntityRenderState state, float partialTick, CallbackInfo ci) {
		Display.TextDisplay.TextRenderState text = state.textRenderState;
		if (text == null || !NametagPopout.popsText(tag, partialTick)) return;
		var mc = net.minecraft.client.Minecraft.getInstance();
		var eye = mc.gameRenderer.getMainCamera().position();
		var position = new net.minecraft.world.phys.Vec3(state.x, state.y, state.z);
		double distance = eye.distanceTo(position);
		if (distance > 0.2 && state.renderState != null) {
			// A ravager's head, horns and other overhanging parts extend beyond its collision box.
			// Once the block ray has passed, project into a narrow foreground band in distance order.
			// Scale the display's local offsets as well so the text stays at the original screen position.
			float ratio = (float) (.16 / distance + .004);
			if (ratio < 1) {
				var shifted = eye.add(position.subtract(eye).scale(ratio));
				state.x = shifted.x;
				state.y = shifted.y;
				state.z = shifted.z;
				var render = state.renderState;
				state.renderState = new Display.RenderState(progress -> new com.mojang.math.Transformation(
						new org.joml.Matrix4f().scaling(ratio).mul(render.transformation().get(progress).getMatrix())),
						render.billboardConstraints(), render.brightnessOverride(), render.shadowRadius(), render.shadowStrength(), render.glowColorOverride());
			}
		}
		state.textRenderState = new Display.TextDisplay.TextRenderState(text.text(), text.lineWidth(), Display.IntInterpolator.constant(255), text.backgroundColor(), (byte) (text.flags() & ~2));
	}
}
