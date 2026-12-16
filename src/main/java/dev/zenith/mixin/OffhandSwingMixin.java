package dev.zenith.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * With off-hand blocking on, your off hand never swings on your screen. The player has one swing at a time, so an
 * off-hand swing (from a right click the main hand didn't use) also cut off the main hand's attack swing. Animation
 * mods that read the swing (Punchy and the like) see none either. Other players still see it as before.
 */
@Mixin(LivingEntity.class)
public class OffhandSwingMixin {
	@Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Z)V", at = @At("HEAD"), cancellable = true)
	private void zenith$noOffhandSwing(InteractionHand hand, boolean updateSelf, CallbackInfo ci) {
		if (hand == InteractionHand.OFF_HAND && dev.zenith.Config.get().offhandBlock && (Object) this == Minecraft.getInstance().player) ci.cancel();
	}
}
