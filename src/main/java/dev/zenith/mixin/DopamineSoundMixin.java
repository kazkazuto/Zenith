package dev.zenith.mixin;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Dopamine mode's "every sound": each sound the game plays becomes the dopamine ding instead, at its own pitch. */
@Mixin(SoundManager.class)
abstract class DopamineSoundMixin {
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void zenith$dopamine(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		if (dev.zenith.feature.WitherSound.replace(sound) || dev.zenith.feature.Meowmere.replace(sound) || dev.zenith.feature.Dopamine.replace(sound)) cir.setReturnValue(SoundEngine.PlayResult.STARTED);
	}
}
