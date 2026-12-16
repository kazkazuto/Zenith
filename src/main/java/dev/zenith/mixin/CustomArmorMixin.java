package dev.zenith.mixin;

import dev.zenith.feature.custom.ItemCustomizer;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Item Customizer: dyes and glint on worn armor. */
@Mixin(EquipmentLayerRenderer.class)
abstract class CustomArmorMixin {
	@ModifyVariable(method = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V",
			at = @At("HEAD"), argsOnly = true, require = 0)
	private ItemStack zenith$styled(ItemStack stack) {
		return ItemCustomizer.forRender(stack);
	}
}
