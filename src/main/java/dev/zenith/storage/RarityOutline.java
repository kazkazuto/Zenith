package dev.zenith.storage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** A faint square in an item's rarity color behind it, when that's switched on for the storage views. */
final class RarityOutline {
	private RarityOutline() {
	}

	/** The color the item's name is written in, which on DragSim is its rarity's color. */
	private static Integer nameColor(ItemStack stack) {
		return stack.getHoverName().visit((style, part) -> part.isBlank() || style.getColor() == null ? java.util.Optional.empty()
				: java.util.Optional.of(style.getColor().getValue() | 0xFF000000), net.minecraft.network.chat.Style.EMPTY).orElse(null);
	}

	static void behindHotbar(GuiGraphicsExtractor g, int x, int y, ItemStack stack) {
		if (!dev.zenith.Config.get().storageRarity || stack.isEmpty()) return;
		Integer c = nameColor(stack);
		if (c == null || (c & 0xFFFFFF) == 0xFFFFFF || (c & 0xFFFFFF) == 0xAAAAAA) return;
		g.fill(x, y, x + 16, y + 16, Draw.alpha(c, .28f));
	}
}
