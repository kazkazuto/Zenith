package dev.zenith.feature.price;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Corrects what dragsim.co says a player's items are worth. It pays full price for things that sold once for far too
 * much, guesses cosmetics from their gem cost, leaves out the ones it has no guess for, and prices wither blades
 * without the Necron's Handle in them.
 */
public final class NetWorth {
	/** One or two sales this far above the NPC price aren't a price. */
	static final double ODD = 1000;

	private NetWorth() {
	}

	/** Every id whose DSM price can matter here. */
	public static Set<String> ids(JsonArray rows) {
		Set<String> out = new HashSet<>();
		for (JsonElement e : rows) {
			if (!(e instanceof JsonObject row)) continue;
			JsonObject said = object(row, "valuation");
			String id = id(row);
			if (!id.isEmpty() && (cosmetic(id, said) || number(row, "value") <= 0)) out.add(id);
			for (JsonElement c : array(said, "components")) if (c instanceof JsonObject o && cosmetic(text(o, "id"), o)) out.add(text(o, "id"));
			for (JsonElement c : array(said, "missing_components")) if (c instanceof JsonPrimitive p) out.add(p.getAsString());
		}
		return out;
	}

	/** What a row is worth, all of its items together. */
	public static double of(JsonObject row, double npc, ToDoubleFunction<String> worth, ToDoubleFunction<String> blade) {
		JsonObject said = object(row, "valuation");
		String id = id(row);
		double count = Math.max(1, number(row, "quantity")), value = Math.max(0, number(row, "value"));
		if (!id.isEmpty() && (cosmetic(id, said) || value <= 0)) {
			double known = worth.applyAsDouble(id);
			if (known > 0) return Math.max(known, npc) * count;
		}
		if (value <= 0) return CraftPrice.blade(id) ? blade.applyAsDouble(id) * count : npc * count;
		if (odd(value / count, npc) && number(said, "samples") < 3 && text(said, "source").equals("AH matched sold median")) return npc * count;
		for (JsonElement c : array(said, "components")) {
			if (!(c instanceof JsonObject o) || !cosmetic(text(o, "id"), o)) continue;
			double known = worth.applyAsDouble(text(o, "id"));
			if (known > 0) value += (known - number(o, "unit_price")) * number(o, "count") * count;
		}
		for (JsonElement c : array(said, "missing_components")) if (c instanceof JsonPrimitive p) value += Math.max(0, worth.applyAsDouble(p.getAsString())) * count;
		if (!CraftPrice.blade(id)) return value;
		// Its upgrades stay; only what the site says the clean blade costs is replaced.
		double clean = blade.applyAsDouble(id) * count, base = number(said, "base_price") * count;
		return base > 0 ? Math.max(clean, value - base + clean) : Math.max(clean, value);
	}

	static boolean odd(double price, double npc) {
		return npc > 0 && price > npc * ODD;
	}

	private static boolean cosmetic(String id, JsonObject said) {
		return CosmeticPrices.known(id) || text(said, "source").startsWith("Gem cost");
	}

	private static String id(JsonObject row) {
		return text(object(row, "item"), "entry").toLowerCase(Locale.ROOT);
	}

	private static JsonObject object(JsonObject o, String key) {
		return o.get(key) instanceof JsonObject x ? x : new JsonObject();
	}

	private static JsonArray array(JsonObject o, String key) {
		return o.get(key) instanceof JsonArray x ? x : new JsonArray();
	}

	private static String text(JsonObject o, String key) {
		return o.get(key) instanceof JsonPrimitive p ? p.getAsString() : "";
	}

	private static double number(JsonObject o, String key) {
		return o.get(key) instanceof JsonPrimitive p && p.isNumber() ? p.getAsDouble() : 0;
	}
}
