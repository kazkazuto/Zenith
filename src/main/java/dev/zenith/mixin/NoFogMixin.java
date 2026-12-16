package dev.zenith.mixin;

import dev.zenith.feature.world.NoFog;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AtmosphericFogEnvironment.class)
abstract class NoFogMixin {
	@Inject(method = "setupFog", at = @At("TAIL"), require = 0)
	private void zenith$noFog(FogData data, Camera camera, ClientLevel level, float renderDistance, DeltaTracker delta, CallbackInfo ci) {
		if (!NoFog.active()) return;
		data.environmentalStart = Float.MAX_VALUE;
		data.environmentalEnd = Float.MAX_VALUE;
	}
}
