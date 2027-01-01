package dev.zenith.feature.recipe;

import dev.zenith.channel.ZenithChannel;
import dev.zenith.feature.item.MissingAccessories;
import dev.zenith.feature.price.SackPrices;
import dev.zenith.storage.StoragePreview;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** How much of each item you have: what you carry, the storage and accessory bag pages Zenith has seen, and your sacks. */
final class Holdings {
	private static final Map<String, Long> HELD = new HashMap<>();
	private static long read;
	/** A stored stack never changes what it is, so its name is worked out once. */
	private static final Map<ItemStack, String> NAMES = new java.util.WeakHashMap<>();

	private Holdings() {
	}

	static long of(String item) {
		refresh();
		return HELD.getOrDefault(Recipes.key(item), 0L);
	}

	/** Counting every storage page is too much to do each frame. */
	private static void refresh() {
		long now = System.currentTimeMillis();
		if (now - read < 1000) return;
		read = now;
		HELD.clear();
		var player = Minecraft.getInstance().player;
		if (player != null) {
			var inventory = player.getInventory();
			for (int i = 0; i < inventory.getContainerSize(); i++) count(inventory.getItem(i));
		}
		for (var page : StoragePreview.snapshots().values()) page.items().forEach(Holdings::count);
		for (String name : MissingAccessories.bag()) HELD.merge(Recipes.key(Recipes.resolve(name)), 1L, Long::sum);
		ZenithChannel.request("sacks");
		SackPrices.counts().forEach((name, count) -> HELD.merge(Recipes.key(name), (long) count, Long::sum));
	}

	private static void count(ItemStack stack) {
		if (!stack.isEmpty()) HELD.merge(NAMES.computeIfAbsent(stack, s -> Recipes.key(RecipeViewer.name(s))), (long) stack.getCount(), Long::sum);
	}
}
