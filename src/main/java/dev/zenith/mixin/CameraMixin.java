package dev.zenith.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.zenith.feature.Freecam;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Freecam's view. The camera is placed each frame by alignWithEntity, which reads the angle off the entity it
 * follows: handing it the freecam's angle turns the view, and moving it to the freecam's spot once it's done
 * places it. Wrapped rather than redirected, so other mods touching the same calls still work alongside.
 */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Unique
	private float zenith$partialTick;

	@WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	private float zenith$yaw(Entity e, float partialTick, Operation<Float> original) {
		zenith$partialTick = partialTick;
		return Freecam.active() ? Freecam.yaw() : original.call(e, partialTick);
	}

	@WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	private float zenith$pitch(Entity e, float partialTick, Operation<Float> original) {
		return Freecam.active() ? Freecam.pitch() : original.call(e, partialTick);
	}

	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void zenith$place(CallbackInfo ci) {
		if (Freecam.active()) setPosition(Freecam.position(zenith$partialTick));
	}

	@Shadow
	protected abstract void setPosition(Vec3 position);
}
