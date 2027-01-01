package dev.zenith.mixin;

import dev.zenith.core.MobGlow;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Slayer mobs' glow: which mobs have one, and the blocks that can hide it. */
@Mixin(LevelRenderer.class)
abstract class MobGlowMixin {
	@Inject(method = "extractEntity", at = @At("RETURN"), require = 0)
	private void zenith$glow(Entity entity, float partial, CallbackInfoReturnable<EntityRenderState> cir) {
		MobGlow.mark(entity, cir.getReturnValue());
	}

	@Inject(method = "submitEntities", at = @At("HEAD"), require = 0)
	private void zenith$walls(com.mojang.blaze3d.vertex.PoseStack pose, LevelRenderState state, SubmitNodeCollector out, CallbackInfo ci) {
		if (state.haveGlowingEntities) MobGlow.before(state.entityRenderStates, ((LevelRenderer) (Object) this).entityOutlineTarget());
	}
}
