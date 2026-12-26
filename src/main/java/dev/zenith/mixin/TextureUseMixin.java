package dev.zenith.mixin;

import dev.zenith.feature.pack.AnimatedTextures;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes which textures are being drawn with, so animated ones only play while they show. */
@Mixin(TextureManager.class)
public class TextureUseMixin {
	@Inject(method = "getTexture", at = @At("HEAD"), require = 0)
	private void zenith$uses(Identifier id, CallbackInfoReturnable<AbstractTexture> cir) {
		AnimatedTextures.uses(id);
	}
}
