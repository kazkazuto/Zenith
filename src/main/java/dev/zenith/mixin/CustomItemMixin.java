package dev.zenith.mixin;

import dev.zenith.feature.custom.ItemCustomizer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Item Customizer: the styled copy is what gets drawn, in slots, in hand and on the ground. */
@Mixin(ItemModelResolver.class)
abstract class CustomItemMixin {
	/** The outline to draw over the swapped texture of the item being resolved, if any. */
	@org.spongepowered.asm.mixin.Unique
	private ItemStack zenith$outline;

	@ModifyVariable(method = "updateForTopItem", at = @At("HEAD"), argsOnly = true, require = 0)
	private ItemStack zenith$styled(ItemStack stack) {
		zenith$outline = ItemCustomizer.outlineOf(stack);
		return ItemCustomizer.forRender(stack);
	}

	@org.spongepowered.asm.mixin.injection.Inject(method = "updateForTopItem", at = @At("TAIL"), require = 0)
	private void zenith$outlineOver(net.minecraft.client.renderer.item.ItemStackRenderState state, ItemStack stack, net.minecraft.world.item.ItemDisplayContext context,
			net.minecraft.world.level.Level level, net.minecraft.world.entity.ItemOwner owner, int seed, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
		ItemCustomizer.bareIcon(state, stack);
		ItemStack outline = zenith$outline;
		zenith$outline = null;
		if (outline != null) ((ItemModelResolver) (Object) this).appendItemLayers(state, outline, context, level, owner, seed);
	}
}
