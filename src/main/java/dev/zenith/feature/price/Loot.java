package dev.zenith.feature.price;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads "3x Item", "Item x3" and "[Lvl 1] Pet" off a reward line into a tracker. */
final class Loot {
	private static final Pattern FIRST = Pattern.compile("^([\\d,]+)x?\\s+(.+)$");
	private static final Pattern LAST = Pattern.compile("^(.+?)\\s+x([\\d,]+)$");

	private Loot() {
	}

	static void add(Tracker to, String reward, long now) {
		String item = reward.strip();
		int count = 1;
		Matcher m = LAST.matcher(item);
		if (m.matches()) {
			item = m.group(1);
			count = number(m.group(2));
		} else if ((m = FIRST.matcher(item)).matches()) {
			count = number(m.group(1));
			item = m.group(2);
		}
		DropHistory.fallback(to instanceof CacheProfit ? "Crypt Cache" : "The Disturbed", item, count, now);
		to.drop(item.replaceFirst("^\\[Lvl \\d+]\\s*", ""), count, now);
	}

	private static int number(String s) {
		try {
			return Integer.parseInt(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 1;
		}
	}
}
