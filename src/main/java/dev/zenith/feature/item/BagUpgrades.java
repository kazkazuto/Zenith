package dev.zenith.feature.item;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.zenith.profile.Catalog;
import dev.zenith.profile.ItemData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Actual bag slots only. Inferred lower tiers in Thaumaturgy are not additional items. */
final class BagUpgrades {
	private static final Pattern MAGIC = Pattern.compile(
			"(?i)^[^\\p{L}\\d]*Magic Find\\s*:?\\s*\\+?(\\d+(?:\\.\\d+)?)(?![\\d.])(?:\\s*\\(\\+([12])(?:\\.0+)?\\))?");
	record Mark(ItemStack stack, boolean recombed, int bonus) {}
	record Counts(int total, int recombed, int normal, int divine) {
		int enriched() { return normal + divine; }
		Counts plus(Counts other) {
			return new Counts(total + other.total, recombed + other.recombed, normal + other.normal, divine + other.divine);
		}
	}
	private static final Counts EMPTY = new Counts(0, 0, 0, 0);
	private final Map<Slot, Mark> slots = new IdentityHashMap<>();
	private final Map<Integer, Counts> pages = new HashMap<>();
	Counts counts = EMPTY;

	void clear() {
		pages.clear();
		slots.clear();
		counts = EMPTY;
	}

	void clearSlots() { slots.clear(); }
	int scanned() { return pages.size(); }

	Mark mark(Slot slot) {
		Mark mark = slots.get(slot);
		return mark != null && mark.stack == slot.getItem() && !mark.stack.isEmpty() ? mark : null;
	}

	void read(Slot slot, String id) {
		ItemStack stack = slot.getItem();
		var data = ItemData.data(stack);
		JsonObject mods = data.get("item_modifiers") instanceof JsonObject o ? o : null;
		boolean recombed = ItemData.recombobulated(mods);
		String enrichment = mods != null && mods.get("enrichment") instanceof JsonPrimitive e
				? e.getAsString().toLowerCase(Locale.ROOT).replace("_", "").replace(" ", "") : "";
		slots.put(slot, new Mark(stack, recombed, bonus(stack, id, enrichment, recombed)));
	}

	private static int bonus(ItemStack stack, String id, String enrichment, boolean recombed) {
		boolean tagged = enrichment.contains("magicfind");
		if (tagged && enrichment.contains("divine")) return 2;
		for (String line : ItemData.lore(stack)) {
			var match = MAGIC.matcher(line);
			if (!match.find()) continue;
			// A server breakdown such as "+6 (+1)" already isolates the added stat.
			if (match.group(2) != null) return Integer.parseInt(match.group(2));
			double base = Catalog.baseMagicFind(id);
			if (Double.isNaN(base)) base = offlineBase(id);
			double added = Double.parseDouble(match.group(1)) - base;
			String rarity = ItemData.rarity(stack);
			if (added == 2 && (rarity.equals("DIVINE") || recombed && rarity.equals("MYTHIC") || rarity.isEmpty())) return 2;
			if (added == 1 && (rarity.isEmpty() || rarity.equals("DIVINE") || rarity.equals("MYTHIC")
					|| rarity.equals("LEGENDARY") || recombed && rarity.equals("EPIC"))) return 1;
		}
		return tagged ? 1 : 0;
	}

	// Nonzero bases from the catalog and the two additional Trailfinder recipe items.
	private static int offlineBase(String id) {
		return switch (id) {
			case "draconic_talisman" -> 1;
			case "trailfinder_talisman" -> 2;
			case "draconic_ring", "sirius_legacy", "bottled_wisp", "trailfinder_ring" -> 3;
			case "seraphs_halo" -> 4;
			case "draconic_artifact", "divine_golden_eye", "syndicate_seal", "eye_of_the_livid" -> 5;
			default -> 0;
		};
	}

	void finish(int page, int pageCount) {
		int recombed = 0, normal = 0, divine = 0;
		for (Mark mark : slots.values()) {
			if (mark.recombed) recombed++;
			if (mark.bonus == 2) divine++;
			else if (mark.bonus == 1) normal++;
		}
		pages.keySet().removeIf(i -> i > pageCount);
		pages.put(page, new Counts(slots.size(), recombed, normal, divine));
		counts = EMPTY;
		for (Counts part : pages.values()) counts = counts.plus(part);
	}
}
