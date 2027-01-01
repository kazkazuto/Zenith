package dev.zenith.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.zenith.feature.AutoSprint;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Auto Sprint: the sprint key reads as held. It is the last of the keys read here. */
@Mixin(KeyboardInput.class)
abstract class AutoSprintMixin {
	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z", ordinal = 6), require = 0)
	private boolean zenith$sprint(boolean held) {
		return held || AutoSprint.holds();
	}
}
