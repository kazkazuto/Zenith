package dev.zenith.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Freecam sees caves like spectator mode does. The game skips hidden chunks by tracing outwards from the camera, which
 * fails when the camera floats inside rock: only what's connected to that spot shows. In spectator mode it stops
 * skipping while the camera is inside a block; this tells it the same while freecam is on.
 */
@Mixin(LevelRenderer.class)
public class FreecamCullMixin {
	@ModifyArg(method = "update", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;cullTerrain(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;Z)V"), index = 2)
	private boolean zenith$freecamSeesAll(boolean spectator) {
		return spectator || dev.zenith.feature.Freecam.active();
	}
}
