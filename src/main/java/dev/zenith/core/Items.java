package dev.zenith.core;

import net.minecraft.world.item.ItemStack;

/** Reading Dragsim item names as plain text. */
public final class Items {
	private Items() {
	}

	public static String name(ItemStack stack) {
		return stack == null || stack.isEmpty() ? "" : Text.plain(stack.getHoverName());
	}
}
