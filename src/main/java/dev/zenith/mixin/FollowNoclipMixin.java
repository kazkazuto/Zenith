package dev.zenith.mixin;

import dev.zenith.feature.StaffFollow;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Noclip while following (staff): right before you move, you're set to pass through blocks. */
@Mixin(Entity.class)
abstract class FollowNoclipMixin {
	@Inject(method = "move", at = @At("HEAD"), require = 0)
	private void zenith$noclip(MoverType type, Vec3 delta, CallbackInfo ci) {
		if ((Object) this instanceof LocalPlayer self && StaffFollow.noclipping()) self.noPhysics = true;
	}
}
