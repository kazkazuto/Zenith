package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.ui.Quads;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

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

	private static final Pattern RARITY = Pattern.compile("\\b(VERY SPECIAL|SPECIAL|SUPREME|DIVINE|MYTHIC|LEGENDARY|EPIC|RARE|UNCOMMON|COMMON)\\b");
	private static final int NONE = 0;
	private static final Map<ItemStack, Integer> COLOURS = new WeakHashMap<>();
	private static final float[] GLOW = {0.30f, 0.20f, 0.13f, 0.08f, 0.04f, 0.02f};

	private RarityMarks() {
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
		if (stack == null || stack.isEmpty() || !on(where)) return;
		int rgb = colour(stack);
		if (rgb == NONE) return;
		Config c = Config.get();
		Quads q = new Quads();
		if (c.rarityBackground) {
			float a = c.rarityBackgroundOpacity / 100f;
			for (int i = 0; i < 16; i++) q.add(x, y + i, x + 16, y + i + 1, alpha(shade(rgb, 0.40f + 0.45f * i / 15f), a));
			int edge = alpha(shade(rgb, 1f), a);
			q.add(x, y, x + 16, y + 1, edge).add(x, y + 15, x + 16, y + 16, edge).add(x, y + 1, x + 1, y + 15, edge).add(x + 15, y + 1, x + 16, y + 15, edge);
		}
		if (c.rarityGradient) for (int i = 0; i < 16; i++) q.add(x, y + i, x + 16, y + i + 1, alpha(rgb, 0.04f + 0.66f * i * i / 225f));
		if (c.rarityFill) q.add(x, y, x + 16, y + 16, alpha(rgb, c.rarityFillOpacity / 100f));
		if (c.rarityGlow) for (int i = 0; i < GLOW.length; i++) q.add(x + 1, y + 15 - i, x + 15, y + 16 - i, alpha(rgb, GLOW[i]));
		q.draw(g);
	}

	/** What goes over an item at (x, y): the line and the box. */
	public static void front(GuiGraphicsExtractor g, ItemStack stack, int x, int y, Where where) {
		if (stack == null || stack.isEmpty() || !on(where)) return;
		int rgb = colour(stack);
		if (rgb == NONE) return;
		Config c = Config.get();
		Quads q = new Quads();
		if (c.rarityBox) {
			int a = alpha(rgb, c.rarityBoxOpacity / 100f);
			q.add(x, y, x + 16, y + 1, a).add(x, y + 15, x + 16, y + 16, a).add(x, y + 1, x + 1, y + 15, a).add(x + 15, y + 1, x + 16, y + 15, a);
		}
		if (c.rarityLine) {
			q.add(x + 5, y + 15, x + 11, y + 16, alpha(rgb, 0.95f)).add(x + 4, y + 15, x + 5, y + 16, alpha(rgb, 0.45f)).add(x + 11, y + 15, x + 12, y + 16, alpha(rgb, 0.45f));
		}
		q.draw(g);
	}

	private static int shade(int rgb, float by) {
		return (int) ((rgb >> 16 & 255) * by) << 16 | (int) ((rgb >> 8 & 255) * by) << 8 | (int) ((rgb & 255) * by);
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
			int rgb = badge(lore.lines());
			if (rgb != NONE) return rgb;
		}
		// No rarity line: the color the item's name is written in, if it's one of the rarity colors.
		Component name = stack.getHoverName();
		Integer c = name.visit((style, part) -> part.isBlank() || style.getColor() == null ? java.util.Optional.empty()
				: java.util.Optional.of(style.getColor().getValue() & 0xFFFFFF), net.minecraft.network.chat.Style.EMPTY).orElse(null);
		if (c == null) return NONE;
		return switch (c) {
			case 0xAA0000, 0x55FF55, 0x5555FF, 0xAA00AA, 0xFFAA00, 0xFF55FF, 0x55FFFF, 0xFF5555 -> c;
			default -> NONE;
		};
	}

	/** Use the color at the first letter of the rarity, ignoring borders, stars and other badge glyphs. */
	public static int badge(java.util.List<Component> lines) {
		for (int i = lines.size() - 1; i >= 0; i--) {
			// A recombobulated item's rarity sits between scrambled characters: they aren't part of what it says.
			var line = net.minecraft.network.chat.Component.empty();
			lines.get(i).visit((style, part) -> {
				if (!style.isObfuscated()) line.append(Component.literal(part).withStyle(style));
				return java.util.Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
			String raw = line.getString();
			Matcher match = RARITY.matcher(raw);
			if (!match.find() || raw.substring(0, match.start()).codePoints().anyMatch(Character::isLetterOrDigit)) continue;
			// Skip announcements and descriptions that happen to start with a rarity.
			if (raw.substring(match.end()).codePoints().anyMatch(c -> Character.isLowerCase(c) || c == '!' || c == ':')) continue;
			int[] at = {match.start()};
			return line.visit((style, part) -> {
				at[0] -= part.length();
				if (at[0] >= 0) return java.util.Optional.<Integer>empty();
				return java.util.Optional.of(style.getColor() == null ? tier(match.group(1)) : style.getColor().getValue() & 0xFFFFFF);
			}, net.minecraft.network.chat.Style.EMPTY).orElse(NONE);
		}
		return NONE;
	}

	private static int tier(String rarity) {
		return switch (rarity) {
			case "COMMON" -> 0xFFFFFF;
			case "UNCOMMON" -> 0x55FF55;
			case "RARE" -> 0x5555FF;
			case "EPIC" -> 0xAA00AA;
			case "LEGENDARY" -> 0xFFAA00;
			case "MYTHIC" -> 0xFF55FF;
			case "SUPREME" -> 0xAA0000;
			case "DIVINE" -> 0x55FFFF;
			case "SPECIAL", "VERY SPECIAL" -> 0xFF5555;
			default -> NONE;
		};
	}
}
