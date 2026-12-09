package dev.zenith.mixin;

import dev.zenith.Config;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.conditional.HasComponent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Glint counts as enchanted: resource packs (enchantment outlines and the like) ask whether an item has enchantments,
 * and SkyBlock servers give items the shine without any. With this on, an item that shines counts as enchanted.
 */
@Mixin(HasComponent.class)
abstract class EnchantOutlineMixin {
	@Shadow
	@Final
	private net.minecraft.core.component.DataComponentType<?> componentType;

	@Inject(method = "get", at = @At("HEAD"), cancellable = true)
	private void zenith$glintCounts(ItemStack stack, ClientLevel level, LivingEntity entity, int seed, ItemDisplayContext context, CallbackInfoReturnable<Boolean> cir) {
		if (componentType == DataComponents.ENCHANTMENTS && Config.get().glintCountsEnchanted && stack.hasFoil()) cir.setReturnValue(true);
	}
}
