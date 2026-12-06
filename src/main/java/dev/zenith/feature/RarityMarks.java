package dev.zenith.feature;

import dev.zenith.Config;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Item rarity shown on slots, in the color of the rarity in the item's lore ("EPIC SWORD"): Lazarus's line (a short
 * accent with a soft glow), a box around the slot, a fill behind the item, or a glow rising from the bottom. Each can be
 * on or off, for the hotbar, open inventories, the storage view and the inventory preview.
 */
public final class RarityMarks {
	public enum Where {HOTBAR, SCREENS, STORAGE, PREVIEW}

	private static final Pattern RARITY = Pattern.compile("\\b(VERY SPECIAL|SPECIAL|DIVINE|MYTHIC|LEGENDARY|EPIC|RARE|UNCOMMON|COMMON)\\b");
	private static final int NONE = 0;
	private static final Map<ItemStack, Integer> COLOURS = new WeakHashMap<>();
	private static final float[] GLOW = {0.30f, 0.20f, 0.13f, 0.08f, 0.04f, 0.02f};

	private RarityMarks() {
	}

	public static void init() {
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "rarity_hotbar"), (g, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			Config c = Config.get();
			if (!c.rarityMarks || !c.rarityHotbar || mc.player == null || mc.player.isSpectator() || mc.options.hideGui) return;
			int x = g.guiWidth() / 2 - 90, y = g.guiHeight() - 19;
			for (int i = 0; i < 9; i++) front(g, mc.player.getInventory().getItem(i), x + 2 + i * 20, y, Where.HOTBAR);
		});
	}

	private static boolean on(Where w) {
		Config c = Config.get();
		if (!c.rarityMarks) return false;
		return switch (w) {
			case HOTBAR -> c.rarityHotbar;
			case SCREENS -> c.rarityScreens;
			case STORAGE -> c.rarityStorage;
			case PREVIEW -> c.rarityPreview;
		};
	}

	/** What goes behind an item at (x, y): the fill and the glow. */
	public static void behind(GuiGraphicsExtractor g, ItemStack stack, int x, int y, Where where) {
		if (stack == null || stack.isEmpty() || !on(where) || where == Where.HOTBAR) return;
		int rgb = colour(stack);
		if (rgb == NONE) return;
		Config c = Config.get();
		if (c.rarityFill) g.fill(x, y, x + 16, y + 16, alpha(rgb, c.rarityFillOpacity / 100f));
		if (c.rarityGlow) for (int i = 0; i < GLOW.length; i++) g.fill(x + 1, y + 15 - i, x + 15, y + 16 - i, alpha(rgb, GLOW[i]));
	}

	/** What goes over an item at (x, y): the line and the box. */
	public static void front(GuiGraphicsExtractor g, ItemStack stack, int x, int y, Where where) {
		if (stack == null || stack.isEmpty() || !on(where)) return;
		int rgb = colour(stack);
		if (rgb == NONE) return;
		Config c = Config.get();
		if (where == Where.HOTBAR && c.rarityGlow) for (int i = 0; i < GLOW.length; i++) g.fill(x + 1, y + 15 - i, x + 15, y + 16 - i, alpha(rgb, GLOW[i]));
		if (c.rarityBox) {
			int a = alpha(rgb, c.rarityBoxOpacity / 100f);
			g.fill(x, y, x + 16, y + 1, a);
			g.fill(x, y + 15, x + 16, y + 16, a);
			g.fill(x, y + 1, x + 1, y + 15, a);
			g.fill(x + 15, y + 1, x + 16, y + 15, a);
		}
		if (c.rarityLine) {
			g.fill(x + 5, y + 15, x + 11, y + 16, alpha(rgb, 0.95f));
			g.fill(x + 4, y + 15, x + 5, y + 16, alpha(rgb, 0.45f));
			g.fill(x + 11, y + 15, x + 12, y + 16, alpha(rgb, 0.45f));
		}
	}

	private static int alpha(int rgb, float a) {
		return ((int) (Math.max(0f, Math.min(1f, a)) * 255) << 24) | (rgb & 0xFFFFFF);
	}

	/** The rarity color for a stack, worked out once per stack; 0 for none. */
	public static int colour(ItemStack stack) {
		return COLOURS.computeIfAbsent(stack, RarityMarks::read);
	}

	private static int read(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			var lines = lore.lines();
			for (int i = lines.size() - 1; i >= 0; i--) {
				String line = lines.get(i).getString().trim();
				if (!line.equals(line.toUpperCase(Locale.ROOT))) continue;
				Matcher m = RARITY.matcher(line);
				if (m.find()) return tier(m.group(1));
			}
		}
		// No rarity line: the color the item's name is written in, if it's one of the rarity colors.
		Component name = stack.getHoverName();
		Integer c = name.visit((style, part) -> part.isBlank() || style.getColor() == null ? java.util.Optional.empty()
				: java.util.Optional.of(style.getColor().getValue() & 0xFFFFFF), net.minecraft.network.chat.Style.EMPTY).orElse(null);
		if (c == null) return NONE;
		return switch (c) {
			case 0x55FF55, 0x5555FF, 0xAA00AA, 0xFFAA00, 0xFF55FF, 0x55FFFF, 0xFF5555 -> c;
			default -> NONE;
		};
	}

	private static int tier(String rarity) {
		return switch (rarity) {
			case "COMMON" -> 0xFFFFFF;
			case "UNCOMMON" -> 0x55FF55;
			case "RARE" -> 0x5555FF;
			case "EPIC" -> 0xAA00AA;
			case "LEGENDARY" -> 0xFFAA00;
			case "MYTHIC" -> 0xFF55FF;
			case "DIVINE" -> 0x55FFFF;
			case "SPECIAL", "VERY SPECIAL" -> 0xFF5555;
			default -> NONE;
		};
	}
}
