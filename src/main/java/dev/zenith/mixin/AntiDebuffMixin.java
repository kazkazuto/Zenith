package dev.zenith.mixin;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Anti-debuff: blindness and darkness fog and the nausea wobble fade in by an effect's blend factor, so reporting it
 * as zero for you removes how they look. The effects themselves stay (the server still applies them).
 */
@Mixin(LivingEntity.class)
abstract class AntiDebuffMixin {
	@Inject(method = "getEffectBlendFactor", at = @At("HEAD"), cancellable = true)
	private void zenith$antiDebuff(Holder<MobEffect> effect, float partialTick, CallbackInfoReturnable<Float> cir) {
		if ((Object) this != Minecraft.getInstance().player) return;
		Config c = Config.get();
		if (!c.antiDebuff || !dev.zenith.core.Staff.is()) return;
		if (c.noBlindness && effect.is(MobEffects.BLINDNESS) || c.noDarkness && effect.is(MobEffects.DARKNESS) || c.noNausea && effect.is(MobEffects.NAUSEA))
			cir.setReturnValue(0f);
	}
}
