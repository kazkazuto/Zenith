package dev.zenith.mixin;

import dev.zenith.feature.Afk;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * AFK performance mode: the frame is told not to draw the world, the same way it is while the game is still loading, so
 * neither the world nor the HUD is worked out or drawn, and the open menu still is.
 */
@Mixin(GameRenderer.class)
abstract class AfkQuietMixin {
	@ModifyVariable(method = {"update", "extract", "render"}, at = @At("HEAD"), argsOnly = true, require = 0)
	private boolean zenith$noWorld(boolean world) {
		return world && !Afk.quiet();
	}
}
