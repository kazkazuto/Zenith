package dev.zenith.mixin;

import dev.zenith.feature.custom.ItemCustomizer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Customizer: a head skin on the helmet you wear. */
@Mixin(LivingEntityRenderer.class)
abstract class CustomHeadMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"), require = 0)
	private void zenith$wornSkin(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		if (!(entity instanceof Player) || state.wornHeadProfile == null) return;
		ItemStack head = entity.getItemBySlot(EquipmentSlot.HEAD);
		ItemStack styled = ItemCustomizer.forRender(head);
		if (styled != head) state.wornHeadProfile = styled.get(DataComponents.PROFILE);
	}
}
