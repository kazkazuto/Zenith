package dev.zenith.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Free look and the camera options. The camera is placed each frame by alignWithEntity, which reads the angle off
 * the entity it follows: handing it another angle turns the view. Wrapped rather than redirected, so other mods touching the same calls still work alongside.
 */
@Mixin(Camera.class)
abstract class CameraMixin {
	@WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
	private float zenith$yaw(Entity e, float partialTick, Operation<Float> original) {
		return !dev.zenith.api.Ext.freecam() && dev.zenith.feature.Freelook.active() && e == net.minecraft.client.Minecraft.getInstance().player ? dev.zenith.feature.Freelook.yaw() : original.call(e, partialTick);
	}

	@WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
	private float zenith$pitch(Entity e, float partialTick, Operation<Float> original) {
		return !dev.zenith.api.Ext.freecam() && dev.zenith.feature.Freelook.active() && e == net.minecraft.client.Minecraft.getInstance().player ? dev.zenith.feature.Freelook.pitch() : original.call(e, partialTick);
	}

	@WrapOperation(method = "alignWithEntity", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), require = 0)
	private float zenith$zoom(Camera camera, float wanted, Operation<Float> original) {
		float distance = dev.zenith.feature.world.CameraOptions.distance(wanted);
		return dev.zenith.feature.world.CameraOptions.through() ? distance : original.call(camera, distance);
	}
}
