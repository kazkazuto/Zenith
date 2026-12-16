package dev.zenith.mixin;

import dev.zenith.core.World;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.gizmos.Gizmos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the shapes that have to move smoothly: added for each frame just before the game draws its own. */
@Mixin(LevelRenderer.class)
abstract class FrameGizmoMixin {
	@Shadow
	public abstract Gizmos.TemporaryCollection collectPerFrameGizmos();

	@Inject(method = "finalizeGizmoCollection", at = @At("HEAD"), require = 0)
	private void zenith$frame(CallbackInfo ci) {
		try (Gizmos.TemporaryCollection ignored = collectPerFrameGizmos()) {
			World.frame();
		}
	}
}
