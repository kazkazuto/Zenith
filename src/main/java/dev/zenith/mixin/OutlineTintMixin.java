package dev.zenith.mixin;

import dev.zenith.Config;
import net.minecraft.client.color.item.Constant;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Util;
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
 * which Zenith swaps for the color you pick, a rainbow, or nothing (outlines off).
 */
@Mixin(Constant.class)
abstract class OutlineTintMixin {
	private static final int MARKER = 0xFFC77DFE;

	@Shadow
	@Final
	private int value;

	@Inject(method = "calculate", at = @At("HEAD"), cancellable = true)
	private void zenith$outline(ItemStack stack, ClientLevel level, LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
		if (value != MARKER) return;
		Config c = Config.get();
		if (!c.enchantOutlines) {
			cir.setReturnValue(0x00FFFFFF);
			return;
		}
		if (c.outlineRainbow) {
			float hue = (Util.getMillis() % Math.max(500, 6_000 - c.outlineRainbowSpeed * 50L)) / (float) Math.max(500, 6_000 - c.outlineRainbowSpeed * 50L);
			cir.setReturnValue(0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.75f, 1f) & 0xFFFFFF);
		} else cir.setReturnValue(0xFF000000 | c.outlineColor & 0xFFFFFF);
	}
}
