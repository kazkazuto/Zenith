package dev.zenith.feature.price;

import dev.zenith.feature.recipe.Recipes;

import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/** Raw recipe valuation, including the fixed crafting value of Necron's Handle. */
public final class CraftPrice {
	/** What Necron's Handle is worth, whatever the market says: it can't be bought, so no sale tells. */
	public static final double HANDLE = 100_000_000_000d;
	/** The Golden Egg is worth 25 billion, whatever the market says. */
	public static final double EGG = 25_000_000_000d;

	/** The wither blades. Each has a Necron's Handle in it, so none is worth less than one. */
	private static final java.util.Set<String> BLADES = java.util.Set.of("necron_blade", "hyperion", "scylla", "valkyrie", "astraea");

	static java.util.Set<String> blades() {
		return BLADES;
	}

	public static boolean blade(String id) {
		return id != null && BLADES.contains(id);
	}

	/** What a clean blade is worth: what its parts cost, as too few sell for a sale to tell. */
	static double blade(Double craft) {
		return Math.max(craft == null ? 0 : craft, HANDLE);
	}

	public static boolean egg(String item) {
		return item != null && item.strip().toLowerCase(Locale.ROOT).equals("golden egg");
	}


	private CraftPrice() {
	}

	/** Whether this is the handle. */
	public static boolean handle(String item) {
		return item != null && item.strip().toLowerCase(Locale.ROOT).replace("’", "'").equals("necron's handle");
	}

	/** Raw ingredient value per output, using the cheapest fully priced recipe. */
	public static Double of(String item, ToDoubleFunction<String> part) {
		if (item == null || Recipes.making(item, true).isEmpty()) return null;
		return of(item, part, name -> 0);
	}

	/** The same, but with every part bought when that's cheaper than making it. {@code bought} is 0 for what nobody sells. */
	static Double of(String item, ToDoubleFunction<String> part, ToDoubleFunction<String> bought) {
		if (item == null || Recipes.making(item, true).isEmpty()) return null;
		double value = raw(item, part, bought, new java.util.HashSet<>(), new java.util.HashMap<>());
		return value > 0 ? value : null;
	}

	private static double raw(String item, ToDoubleFunction<String> part, ToDoubleFunction<String> bought, java.util.Set<String> path, Map<String, Double> memo) {
		if (handle(item)) return HANDLE;
		String key = item.strip().toLowerCase(Locale.ROOT);
		if (key.equals("coins") || key.equals("coin")) return 1;
		if (memo.containsKey(key)) return memo.get(key);
		if (path.size() >= 32 || !path.add(key)) return 0;
		var ways = Recipes.making(item, true);
		if (ways.isEmpty()) {
			path.remove(key);
			double value = part.applyAsDouble(item);
			memo.put(key, value);
			return value;
		}
		double best = Double.POSITIVE_INFINITY;
		for (var recipe : ways) {
			double sum = 0;
			boolean complete = false;
			for (var ingredient : recipe.parts()) {
				if (ingredient == null) continue;
				double each = raw(ingredient.name(), part, bought, path, memo);
				if (each <= 0) { complete = false; break; }
				complete = true;
				sum += each * ingredient.count();
			}
			if (complete && sum > 0) best = Math.min(best, sum / Math.max(1, recipe.result().count()));
		}
		path.remove(key);
		// Not the item asked about itself: that one is wanted made.
		double buy = path.isEmpty() ? 0 : bought.applyAsDouble(item);
		if (buy > 0) best = Math.min(best, buy);
		return Double.isFinite(best) ? best : 0;
	}
}
