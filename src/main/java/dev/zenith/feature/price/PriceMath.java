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

	/** A price this many times what one has really been selling for is inflated. */
	private static final double INFLATED = 3;

	/** This many of the latest sales agreeing, the dearest at most {@link #AGREE} times the cheapest, is a new going price. */
	private static final int LATEST = 4;
	private static final double AGREE = 2;

	/**
	 * What one has been selling for, or 0 with too few sales to go by: the middle of them all, unless the latest ones
	 * agree with each other. An item that got rarer (or commoner) then counts at what it sells for now.
	 */
	public static double usual(List<Sale> sales) {
		if (sales.size() < ENOUGH) return 0;
		if (sales.size() >= LATEST) {
			double[] latest = sales.stream().sorted(Comparator.comparingLong(Sale::at).reversed()).limit(LATEST).mapToDouble(Sale::price).sorted().toArray();
			if (latest[LATEST - 1] <= latest[0] * AGREE) return middle(latest);
		}
		return middle(sales.stream().mapToDouble(Sale::price).sorted().toArray());
	}

	private static double middle(double[] sorted) {
		return (sorted[(sorted.length - 1) / 2] + sorted[sorted.length / 2]) / 2;
	}

	/** Whether {@code price} is far above what people pay; never without sales to say so. */
	public static boolean inflated(double price, double usual) {
		return usual > 0 && price > usual * INFLATED;
	}

	/** The middle sale of each stretch of days as a row of bars, oldest first; "" when sales fall in one stretch only. */
	public static String graph(List<Sale> sales, long now, int days) {
		int bars = Math.min(days, 10);
		double span = days * 86_400_000d / bars, low = Double.MAX_VALUE, high = 0;
		double[] at = new double[bars];
		int filled = 0;
		double usual = value(sales, now);
		for (int i = 0; i < bars; i++) {
			int bar = i;
			double[] in = sales.stream().filter(s -> s.price >= usual / OUTLIER && s.price <= usual * OUTLIER && bars - 1 - (int) ((now - s.at) / span) == bar)
					.mapToDouble(Sale::price).sorted().toArray();
			if (in.length == 0) continue;
			at[i] = in[in.length / 2];
			low = Math.min(low, at[i]);
			high = Math.max(high, at[i]);
			filled++;
		}
		if (filled < 2) return "";
		StringBuilder out = new StringBuilder();
		for (double v : at) out.append(v == 0 ? '·' : high == low ? '▅' : "▁▂▃▅▆▇".charAt((int) Math.round((v - low) / (high - low) * 5)));
		return out + " §8" + coins(low) + (high == low ? "" : " to " + coins(high));
	}

	/** 1,234 as "1.23K", and so on up to quadrillions. */
	public static String coins(double v) {
		String[] units = {"", "K", "M", "B", "T", "Q"};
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
