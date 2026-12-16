package dev.zenith.feature.price;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** What a set of sales says one of an item is worth. No game classes, so it can be checked on its own. */
public final class PriceMath {
	/** Fewer sales than this say too little on their own. */
	public static final int ENOUGH = 3;
	/** A sale this old counts half as much as one made just now. */
	private static final double HALF_LIFE_MS = 2 * 86_400_000d;
	/** Sales this many times above or below the middle one are left out: gifts, mistakes and coin transfers. */
	private static final double OUTLIER = 3;

	public record Sale(double price, long at) {
	}

	private PriceMath() {
	}

	/** The median of the sales, newer ones counting for more and wild ones for nothing; -1 with no sales. */
	public static long value(List<Sale> sales, long now) {
		if (sales.isEmpty()) return -1;
		double[] sorted = sales.stream().mapToDouble(Sale::price).sorted().toArray();
		double middle = sorted[sorted.length / 2];
		List<Sale> kept = sales.stream().filter(s -> s.price >= middle / OUTLIER && s.price <= middle * OUTLIER)
				.sorted(Comparator.comparingDouble(Sale::price)).toList();
		if (kept.isEmpty()) return Math.round(middle);
		double[] weight = kept.stream().mapToDouble(s -> Math.pow(.5, Math.max(0, now - s.at) / HALF_LIFE_MS)).toArray();
		double half = Arrays.stream(weight).sum() / 2, seen = 0;
		for (int i = 0; i < weight.length; i++) {
			seen += weight[i];
			if (seen >= half) return Math.round(kept.get(i).price);
		}
		return Math.round(kept.getLast().price);
	}

	/** 1,234 as "1.23K", and so on up to billions. */
	public static String coins(double v) {
		String[] units = {"", "K", "M", "B"};
		int u = 0;
		while (Math.abs(v) >= 999.5 && u < units.length - 1) {
			v /= 1_000;
			u++;
		}
		String s = String.format(java.util.Locale.ROOT, Math.abs(v) >= 100 || u == 0 && v == Math.rint(v) ? "%.0f" : Math.abs(v) >= 10 ? "%.1f" : "%.2f", v);
		if (s.contains(".")) s = s.replaceAll("\\.?0+$", "");
		return s + units[u];
	}
}
