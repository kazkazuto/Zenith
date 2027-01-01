package dev.zenith.feature.recipe;

import dev.zenith.channel.ZenithChannel;
import dev.zenith.feature.custom.PetSkins;
import dev.zenith.feature.item.MissingAccessories;
import dev.zenith.feature.price.SackPrices;
import dev.zenith.storage.StoragePreview;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * How much of each item you have: what you carry and wear, the storage, Ender Chest, accessory bag and wardrobe pages
 * Zenith has seen, the pets in your pet menu, and your sacks.
 */
final class Holdings {
	private static final Map<String, Long> HELD = new HashMap<>();
	private static long read;
	/** A rarity's color code to its place in {@link Recipes#RANKS}. */
	private static final String RARITY_COLORS = "fa956db";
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
		for (var pet : PetSkins.owned()) pet(pet.name(), pet.color());
		wardrobe();
		ZenithChannel.request("sacks");
		SackPrices.counts().forEach((name, count) -> HELD.merge(Recipes.key(name), (long) count, Long::sum));
	}

	/** A pet counts as its own rarity; one below the rarity a recipe shows doesn't count for it. */
	private static void pet(String name, String color) {
		int rank = color.length() < 2 ? -1 : RARITY_COLORS.indexOf(color.charAt(color.length() - 1));
		var variants = Recipes.variants(name);
		if (!variants.isEmpty()) {
			if (rank >= 0) for (String variant : variants)
				if (variant.toUpperCase(java.util.Locale.ROOT).startsWith(Recipes.RANKS.get(rank) + " ")) HELD.merge(Recipes.key(variant), 1L, Long::sum);
			return;
		}
		if (rank < 0 || rank >= Recipes.rank(name)) HELD.merge(Recipes.key(name), 1L, Long::sum);
	}

	/** The wardrobe's sets. What you wear is in one of them as well, so it isn't counted twice. */
	private static void wardrobe() {
		var sets = WardrobeItems.counts();
		var player = Minecraft.getInstance().player;
		if (player != null) for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
			ItemStack worn = player.getItemBySlot(slot);
			if (!worn.isEmpty()) sets.computeIfPresent(name(worn), (k, n) -> n > 1 ? n - 1 : null);
		}
		sets.forEach((key, n) -> HELD.merge(key, n, Long::sum));
	}

	static String name(ItemStack stack) {
		return NAMES.computeIfAbsent(stack, s -> Recipes.key(RecipeViewer.name(s)));
	}

	/** For the tests: read everything again now. */
	static void forget() {
		read = 0;
	}

	private static void count(ItemStack stack) {
		if (!stack.isEmpty()) HELD.merge(name(stack), (long) stack.getCount(), Long::sum);
	}
}
