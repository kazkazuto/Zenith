package dev.zenith.mixin;

import dev.zenith.core.MobGlow;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Slayer mobs' glow is drawn so that walls hide it; every other glowing mob as the game does. */
@Mixin(OutlineBufferSource.class)
abstract class MobGlowBufferMixin {
	@Shadow
	private int outlineColor;

	@ModifyArg(method = "getBuffer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;getBuffer(Lnet/minecraft/client/renderer/rendertype/RenderType;)Lcom/mojang/blaze3d/vertex/VertexConsumer;"), require = 0)
	private RenderType zenith$walls(RenderType type) {
		return MobGlow.marked(outlineColor) ? MobGlow.hiddenByWalls(type) : type;
	}
}
