package dev.zenith.mixin;

import dev.zenith.feature.combat.SoulAlpha;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(LivingEntityRenderState.class)
abstract class SoulStateMixin implements SoulAlpha {
	@Unique
	private float zenith$soulAlpha = -1f;

	@Override
	public float zenith$soulAlpha() {
		return zenith$soulAlpha;
	}

	@Override
	public void zenith$soulAlpha(float alpha) {
		zenith$soulAlpha = alpha;
	}
}
