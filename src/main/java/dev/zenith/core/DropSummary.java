package dev.zenith.core;

import java.util.regex.Pattern;

/** Reads the separate indented rewards following the Disturbed's summary header. */
public final class DropSummary {
	private static final Pattern HEADER = Pattern.compile("^THE DISTURBED DROPPED(?: \\(x\\d+\\))?$");
	private long until;

	public String item(String raw, long now) {
		String text = raw.replaceAll("§.", "");
		if (HEADER.matcher(text.strip()).matches()) {
			until = now + 1500;
			return null;
		}
		if (until == 0 || now > until || !text.startsWith("  ") || text.indexOf(':') >= 0) {
			until = 0;
			return null;
		}
		String name = text.strip().replaceFirst(" \\(x\\d+\\)$", "");
		if (name.startsWith("RNG METER")) return null;
		Drops.Drop drop = Drops.item(name);
		return drop == null ? null : drop.item();
	}
	public void reset() { until = 0; }
}
