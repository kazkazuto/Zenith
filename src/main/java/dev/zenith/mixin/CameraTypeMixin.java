package dev.zenith.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.zenith.feature.world.CameraOptions;
import net.minecraft.client.CameraType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CameraType.class)
abstract class CameraTypeMixin {
	@ModifyReturnValue(method = "cycle", at = @At("RETURN"), require = 0)
	private CameraType zenith$noFront(CameraType next) {
		return next == CameraType.THIRD_PERSON_FRONT && CameraOptions.skipsFront() ? CameraType.FIRST_PERSON : next;
	}
}
