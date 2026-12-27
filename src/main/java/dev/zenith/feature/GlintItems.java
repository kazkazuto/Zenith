package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.profile.ItemData;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import com.google.common.collect.MapMaker;

/**
 * Glint on chosen items: /z glint makes the item in your hand shine (and so get an enchantment outline), for items the
 * server sends without one. The item is remembered by the UUID the server stamped on it (or its id and name when it has
 * none), so it keeps shining when the server resends it.
 */
public final class GlintItems {
	// Weak identity keys avoid walking the entire nested custom-data tag on every foil check.
	private static final Map<ItemStack, Key> KEYS = new MapMaker().weakKeys().makeMap();
	private record Key(Object data, Component name, String value) {}

	private GlintItems() {
	}

	/** What identifies an item for this: its server UUID, else its id and name. */
	static String key(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return null;
		Object data = stack.get(DataComponents.CUSTOM_DATA);
		Key cached = KEYS.get(stack);
		if (cached != null && cached.data == data && (cached.name == null || cached.name == stack.getHoverName())) {
			return cached.value;
		}
		String unique = ItemData.unique(stack);
		Component name = unique == null ? stack.getHoverName() : null;
		String key = unique != null ? "uuid:" + unique
				: BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|" + dev.zenith.core.Text.plain(name);
		KEYS.put(stack, new Key(data, name, key));
		return key;
	}

	/** Whether you gave this item a glint. */
	public static boolean has(ItemStack stack) {
		var set = Config.get().glintItems;
		if (set == null || set.isEmpty() || stack.isEmpty()) return false;
		String k = key(stack);
		return k != null && set.contains(k);
	}

	/** /z glint: toggles the glint on the item in your hand. */
	public static void toggleHeld() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		ItemStack held = mc.player.getMainHandItem();
		if (held.isEmpty()) {
			say("§cHold the item you want to shine.");
			return;
		}
		String k = key(held);
		var set = Config.get().glintItems;
		if (set.remove(k)) say("§7Removed the glint from §f" + held.getHoverName().getString() + "§7.");
		else {
			set.add(k);
			say("§aAdded a glint to §f" + held.getHoverName().getString() + "§a. §7/z glint again to take it off.");
		}
		Config.save();
	}

	public static void clear() {
		Config.get().glintItems.clear();
		Config.save();
		say("§7Took the glint off every item you'd added it to.");
	}

	private static void say(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§8[§dZenith§8] §r" + text));
	}
}
