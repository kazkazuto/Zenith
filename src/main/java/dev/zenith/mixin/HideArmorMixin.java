package dev.zenith.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.zenith.Config;
import dev.zenith.feature.HideArmor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Armor pieces hidden for the armor layer only: the real items are put back right after, for capes and other layers. */
@Mixin(HumanoidArmorLayer.class)
abstract class HideArmorMixin {
	@Unique
	private ItemStack zenith$head, zenith$chest, zenith$legs, zenith$feet;

	@Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V", at = @At("HEAD"))
	private void zenith$hide(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, float yRot, float xRot, CallbackInfo ci) {
		zenith$head = null;
		if (!HideArmor.applies(state)) return;
		Config c = Config.get();
		zenith$head = state.headEquipment;
		zenith$chest = state.chestEquipment;
		zenith$legs = state.legsEquipment;
		zenith$feet = state.feetEquipment;
		if (c.hideHelmet) state.headEquipment = ItemStack.EMPTY;
		if (c.hideChestplate) state.chestEquipment = ItemStack.EMPTY;
		if (c.hideLeggings) state.legsEquipment = ItemStack.EMPTY;
		if (c.hideBoots) state.feetEquipment = ItemStack.EMPTY;
	}

	@Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V", at = @At("RETURN"))
	private void zenith$restore(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, float yRot, float xRot, CallbackInfo ci) {
		if (zenith$head == null) return;
		state.headEquipment = zenith$head;
		state.chestEquipment = zenith$chest;
		state.legsEquipment = zenith$legs;
		state.feetEquipment = zenith$feet;
		zenith$head = null;
	}
}
