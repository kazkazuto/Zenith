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
		double value = raw(item, part, new java.util.HashSet<>(), new java.util.HashMap<>());
		return value > 0 ? value : null;
	}

	private static double raw(String item, ToDoubleFunction<String> part, java.util.Set<String> path, Map<String, Double> memo) {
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
				double each = raw(ingredient.name(), part, path, memo);
				if (each <= 0) { complete = false; break; }
				complete = true;
				sum += each * ingredient.count();
			}
			if (complete && sum > 0) best = Math.min(best, sum / Math.max(1, recipe.result().count()));
		}
		path.remove(key);
		return Double.isFinite(best) ? best : 0;
	}
}
