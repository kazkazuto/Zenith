package dev.zenith.mixin;

import dev.zenith.feature.StaffFollow;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Noclip while following (staff): every tick the game decides whether you pass through blocks (only spectators do);
 * right after, while you're following with noclip on, you do too, so nothing catches or pushes you.
 */
@Mixin(Player.class)
abstract class FollowNoclipMixin {
	@Inject(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;noPhysics:Z", opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void zenith$noclip(CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer self && StaffFollow.noclipping()) self.noPhysics = true;
	}
}
