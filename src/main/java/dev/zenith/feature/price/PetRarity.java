package dev.zenith.feature.price;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pets that drop in more than one rarity under one name. The rarity is only in the colour the server
 * writes the name in (gold for legendary, purple for epic), so it goes into the name a tracker keeps.
 */
public final class PetRarity {
	private static final String PET = "Ender Dragon";
	private static final Pattern NAMED = Pattern.compile("(?i)^(Epic|Legendary) (" + PET + ")$");

	private PetRarity() {
	}

	/** The market's id for "Legendary Ender Dragon" and its like, or null for any other name. */
	static String id(String item) {
		Matcher m = NAMED.matcher(item);
		return m.matches() ? "ender_dragon_pet_" + m.group(1).toLowerCase(Locale.ROOT) : null;
	}

	/** The name without its rarity: what drop tables and filters know it by. */
	static String base(String item) {
		Matcher m = NAMED.matcher(item);
		return m.matches() ? m.group(2) : item;
	}

	/** The name with its rarity, from the colour ("§6") the server wrote it in; unchanged for anything else. */
	static String named(String item, String colour) {
		if (!item.equalsIgnoreCase(PET) || colour == null) return item;
		return switch (colour) {
			case "§6" -> "Legendary " + PET;
			case "§5" -> "Epic " + PET;
			default -> item;
		};
	}
}
