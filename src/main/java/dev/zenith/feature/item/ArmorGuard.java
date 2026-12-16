package dev.zenith.feature.item;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;

/** Right-clicking a piece of armor only swaps it on while you sneak, so an ability click can't undress you. */
public final class ArmorGuard extends Feature {
	private final BoolSetting empty = add(new BoolSetting("empty", "Guard empty slots too", "Also stops a right-click from putting armor on when that slot is empty.", false));

	public ArmorGuard() {
		super("armorGuard", "Armor Swap Guard", "Right-click only swaps armor while you sneak.", Category.INVENTORY, false);
	}

	@Override
	public void init() {
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (!level.isClientSide() || !enabled() || player.isShiftKeyDown()) return InteractionResult.PASS;
			var equip = player.getItemInHand(hand).get(DataComponents.EQUIPPABLE);
			if (equip == null || equip.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR) return InteractionResult.PASS;
			if (!empty.on() && player.getItemBySlot(equip.slot()).isEmpty()) return InteractionResult.PASS;
			player.sendOverlayMessage(Component.literal("§7Sneak to swap armor"));
			return InteractionResult.FAIL;
		});
	}
}
