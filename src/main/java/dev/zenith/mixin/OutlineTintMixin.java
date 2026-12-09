package dev.zenith.mixin;

import dev.zenith.Config;
import net.minecraft.client.color.item.Constant;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Enchantment outline color: outline packs made for Zenith tint their outline with one marker color (0xFFC77DFE),
 * which Zenith swaps for the color you pick; a second, animated rainbow outline shows only with Rainbow on.
 */
@Mixin(Constant.class)
abstract class OutlineTintMixin {
	/** The plain outline (tinted the color you pick) and the animated rainbow one (shown only with Rainbow on). */
	private static final int MARKER = 0xFFC77DFE, RAINBOW = 0x00FFFFFE;

	@Shadow
	@Final
	private int value;

	@Inject(method = "calculate", at = @At("HEAD"), cancellable = true)
	private void zenith$outline(ItemStack stack, ClientLevel level, LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
		if (value != MARKER && value != RAINBOW) return;
		Config c = Config.get();
		boolean rainbow = value == RAINBOW;
		if (!c.enchantOutlines || c.outlineRainbow != rainbow) {
			cir.setReturnValue(0x00FFFFFF);
			return;
		}
		cir.setReturnValue(rainbow ? 0xFFFFFFFF : 0xFF000000 | c.outlineColor & 0xFFFFFF);
	}
}
