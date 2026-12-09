package dev.zenith.mixin;

import dev.zenith.Config;
import net.minecraft.client.renderer.fog.environment.MobEffectFogEnvironment;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Anti-debuff: the blindness and darkness fogs (and darkness's dimming) never apply. */
@Mixin(MobEffectFogEnvironment.class)
abstract class AntiDebuffFogMixin {
	@Shadow
	public abstract net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> getMobEffect();

	@Inject(method = "isApplicable", at = @At("HEAD"), cancellable = true)
	private void zenith$antiDebuff(FogType type, Entity entity, CallbackInfoReturnable<Boolean> cir) {
		Config c = Config.get();
		if (!c.antiDebuff || !dev.zenith.core.Staff.is()) return;
		var effect = getMobEffect();
		if (c.noBlindness && effect.is(MobEffects.BLINDNESS) || c.noDarkness && effect.is(MobEffects.DARKNESS)) cir.setReturnValue(false);
	}
}
