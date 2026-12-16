package dev.zenith.mixin;

import dev.zenith.ui.MenuBlur;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers the frame's shader settings, which hold the blur strength. */
@Mixin(GlobalSettingsUniform.class)
abstract class BlurUniformMixin {
	@Inject(method = "update", at = @At("HEAD"), require = 0)
	private void zenith$remember(int width, int height, double glint, long time, DeltaTracker delta, int blur, Vec3 camera, boolean rgss, CallbackInfo ci) {
		MenuBlur.remember(width, height, glint, time, delta, camera, rgss);
	}
}
