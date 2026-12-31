package dev.zenith.core;

import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.regex.Pattern;

/** String helpers for reading server text. */
public final class Text {
	private Text() {
	}

	/** Plain text with colour codes removed and whitespace trimmed. */
	public static String plain(String s) {
		return s == null ? "" : strip(s).trim();
	}

	/** Color codes removed. Done by hand: this runs for every name on screen, many times a second. */
	private static String strip(String s) {
		int at = s.indexOf('§');
		if (at < 0) return s;
		StringBuilder out = new StringBuilder(s.length());
		int from = 0, length = s.length();
		while (at >= 0 && at + 1 < length) {
			out.append(s, from, at);
			from = at + 2;
			at = s.indexOf('§', from);
		}
		return out.append(s, from, length).toString();
	}

	public static String plain(Component c) {
		return c == null ? "" : plain(c.getString());
	}

	private static final Pattern STARS = Pattern.compile("[✪➊➋➌➍➎]+");

	/** Catalog and NPC price keys ignore upgrade stars. Most names have none. */
	public static String itemKey(String name) {
		String key = lower(name);
		for (int i = 0; i < key.length(); i++) {
			if (key.charAt(i) >= '✪') return STARS.matcher(key).replaceAll("").trim();
		}
		return key;
	}

	public static String lower(String s) {
		return plain(s).toLowerCase(Locale.ROOT);
	}

	/** Parses "1,234", "12.5k", "3m" style numbers; returns -1 when it isn't one. */
	public static double number(String s) {
		String t = s.trim().replace(",", "").toLowerCase(Locale.ROOT);
		if (t.isEmpty()) return -1;
		double mul = 1;
		char last = t.charAt(t.length() - 1);
		if (last == 'k') mul = 1e3;
		else if (last == 'm') mul = 1e6;
		else if (last == 'b') mul = 1e9;
		else if (last == 't') mul = 1e12;
		if (mul != 1) t = t.substring(0, t.length() - 1);
		try {
			return Double.parseDouble(t) * mul;
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** 1234567 -> "1.23M", and so on up to T for trillions and Q for quadrillions. */
	public static String compact(double n) {
		double a = Math.abs(n);
		// What would round to 1000 of one goes on to the next.
		if (a >= 999.995e12) return trim(n / 1e15) + "Q";
		if (a >= 999.995e9) return trim(n / 1e12) + "T";
		if (a >= 999.995e6) return trim(n / 1e9) + "B";
		if (a >= 999.995e3) return trim(n / 1e6) + "M";
		if (a >= 999.5) return trim(n / 1e3) + "k";
		return String.valueOf(Math.round(n));
	}

	private static String trim(double v) {
		String s = String.format(Locale.ROOT, "%.2f", v);
		return s.replaceAll("\\.?0+$", "");
	}

	/** 125 -> "2:05". */
	public static String clock(long seconds) {
		if (seconds < 0) seconds = 0;
		long h = seconds / 3600, m = seconds / 60 % 60, s = seconds % 60;
		return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
	}
}
