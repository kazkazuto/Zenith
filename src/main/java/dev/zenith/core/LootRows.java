package dev.zenith.core;

import java.util.ArrayList;
import java.util.List;

/** Reading comma-separated item lists. */
public final class LootRows {
	private LootRows() {
	}

	/** A comma-separated setting as trimmed names, empty ones dropped. */
	public static List<String> names(String commaSeparated) {
		List<String> out = new ArrayList<>();
		for (String r : commaSeparated.split(",")) if (!r.isBlank()) out.add(r.trim());
		return out;
	}
}
