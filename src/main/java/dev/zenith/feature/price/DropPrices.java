package dev.zenith.feature.price;

import dev.zenith.Config;

import java.util.Locale;

/** Prices you set for drops yourself; the profit trackers use yours over the market's. */
public final class DropPrices {
	private DropPrices() {
	}

	/** What you typed for this item ("2.5m"), or an empty string. */
	public static String typed(String item) {
		return Config.get().dropPrices.getOrDefault(item.toLowerCase(Locale.ROOT), "");
	}

	public static void set(String item, String text) {
		if (text.isEmpty()) Config.get().dropPrices.remove(item.toLowerCase(Locale.ROOT));
		else Config.get().dropPrices.put(item.toLowerCase(Locale.ROOT), text);
	}

	/** Your price in coins, or -1 when there is none that reads as a number. */
	public static double of(String item) {
		return coins(typed(item));
	}

	/** "250000", "800k", "2.5m", "1b" or "1t" as coins; -1 for anything else. */
	public static double coins(String text) {
		String t = text.trim().toLowerCase(Locale.ROOT).replace(",", "");
		if (t.isEmpty()) return -1;
		int unit = "kmbt".indexOf(t.charAt(t.length() - 1));
		if (unit >= 0) t = t.substring(0, t.length() - 1);
		if (!t.matches("\\d+(?:\\.\\d+)?")) return -1;
		return Double.parseDouble(t) * Math.pow(1000, unit + 1);
	}
}
