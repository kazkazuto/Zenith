package dev.zenith.feature.price;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pets that drop in more than one rarity under one name. The rarity is only in the colour the server
 * writes the name in (gold for legendary, purple for epic, blue for rare), so it goes into the name a tracker keeps.
 */
public final class PetRarity {
	static final List<String> PETS = List.of("Ender Dragon", "Glacial Whelp", "Hound");
	private static final Pattern NAMED = Pattern.compile("(?i)^(Rare|Epic|Legendary) (" + String.join("|", PETS) + ")$");

	private PetRarity() {
	}

	/** The one of these pets a name stands for, with or without its level in front, or null. */
	static String pet(String item) {
		for (String pet : PETS) if (item.equalsIgnoreCase(pet) || item.startsWith("[") && item.toLowerCase(Locale.ROOT).endsWith("] " + pet.toLowerCase(Locale.ROOT))) return pet;
		return null;
	}

	/** Whether the same name drops in several rarities, so only the line it came on tells which. */
	public static boolean several(String item) {
		return pet(base(item)) != null;
	}

	/** The market's id for "Legendary Ender Dragon" and its like, or null for any other name. */
	static String id(String item) {
		Matcher m = NAMED.matcher(item);
		return m.matches() ? (m.group(2).replace(' ', '_') + "_pet_" + m.group(1)).toLowerCase(Locale.ROOT) : null;
	}

	/** The name without its rarity: what drop tables and filters know it by. */
	static String base(String item) {
		Matcher m = NAMED.matcher(item);
		return m.matches() ? m.group(2) : item;
	}

	/** The name with its rarity, from the colour ("§6") the server wrote it in; unchanged for anything else. */
	static String named(String item, String colour) {
		String pet = pet(item);
		if (pet == null || colour == null) return item;
		return switch (colour) {
			case "§6" -> "Legendary " + pet;
			case "§5" -> "Epic " + pet;
			case "§9" -> "Rare " + pet;
			default -> item;
		};
	}
}
