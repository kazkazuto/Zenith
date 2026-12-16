package dev.zenith.storage;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** Rarity marks in the storage views, drawn by Zenith's Rarity Marks. */
final class RarityOutline {
	private RarityOutline() {
	}

	static void behind(GuiGraphicsExtractor g, int x, int y, ItemStack stack) {
		dev.zenith.feature.RarityMarks.behind(g, stack, x, y, dev.zenith.feature.RarityMarks.Where.STORAGE);
	}

	static void front(GuiGraphicsExtractor g, int x, int y, ItemStack stack) {
		dev.zenith.feature.RarityMarks.front(g, stack, x, y, dev.zenith.feature.RarityMarks.Where.STORAGE);
	}
}
