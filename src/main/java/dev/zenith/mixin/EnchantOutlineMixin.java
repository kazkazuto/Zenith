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
		Config c = Config.get();
		// Outline packs made for Zenith ask this (an item never has it) to pick the rainbow outline over the plain one.
		if (componentType == DataComponents.CREATIVE_SLOT_LOCK) {
			cir.setReturnValue(c.outlineRainbow);
			return;
		}
		if (componentType != DataComponents.ENCHANTMENTS) return;
		// Outlines off: nothing counts as enchanted for the packs.
		if (!c.enchantOutlines) {
			cir.setReturnValue(false);
			return;
		}
		// Items you gave a glint yourself (/z glint) always get their outline, gear or not.
		if (dev.zenith.feature.GlintItems.has(stack)) {
			cir.setReturnValue(true);
			return;
		}
		if (c.outlineGearOnly && !gear(stack)) {
			cir.setReturnValue(false);
			return;
		}
		if (c.glintCountsEnchanted && stack.hasFoil()) cir.setReturnValue(true);
	}

	/** Weapons, bows, drills (prismarine shards on SkyBlock) and armor. */
	private static boolean gear(ItemStack s) {
		var item = s.getItem();
		return s.is(net.minecraft.tags.ItemTags.SWORDS) || s.is(net.minecraft.tags.ItemTags.AXES) || s.is(net.minecraft.tags.ItemTags.HEAD_ARMOR)
				|| s.is(net.minecraft.tags.ItemTags.CHEST_ARMOR) || s.is(net.minecraft.tags.ItemTags.LEG_ARMOR) || s.is(net.minecraft.tags.ItemTags.FOOT_ARMOR)
				|| item == net.minecraft.world.item.Items.BOW || item == net.minecraft.world.item.Items.CROSSBOW || item == net.minecraft.world.item.Items.TRIDENT
				|| item == net.minecraft.world.item.Items.MACE || item == net.minecraft.world.item.Items.PRISMARINE_SHARD;
	}
}
