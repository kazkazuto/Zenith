package dev.zenith.mixin;

import dev.zenith.feature.custom.ItemCustomizer;
import dev.zenith.feature.custom.PetSkins;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Customizer: the skin picked for the helmet you wear, or for your pet. After the game has worked out what is on the head and which armor shows. */
@Mixin(HumanoidMobRenderer.class)
abstract class CustomHeadMixin {
	@Inject(method = "extractHumanoidRenderState", at = @At("TAIL"), require = 0)
	private static void zenith$wornSkin(LivingEntity entity, HumanoidRenderState state, float partialTick, ItemModelResolver models, CallbackInfo ci) {
		if (entity instanceof ArmorStand stand) PetSkins.wear(stand, state);
		if (entity instanceof Player player) ItemCustomizer.wearHead(state, player.getItemBySlot(EquipmentSlot.HEAD), models, player);
	}
}
