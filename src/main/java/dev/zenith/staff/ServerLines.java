package dev.zenith.staff;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** A server command's answer as the staff tools show it: its lines less the decoration (rules of "▬", blank lines). */
public final class ServerLines {
	/** A line with no letters or digits at all: a rule, a divider, a blank. */
	private static final Pattern DECORATION = Pattern.compile("^[^\\p{L}\\p{N}]*$");

	private ServerLines() {
	}

	public static List<String> rows(List<String> raw) {
		List<String> out = new ArrayList<>();
		for (String text : raw) {
			for (String line : text.split("\\R")) {
				String l = line.strip();
				if (l.isEmpty() || DECORATION.matcher(Colours.plain(l)).matches() || l.equalsIgnoreCase("[Back to staff commands]")) continue;
				out.add(l);
			}
		}
		return List.copyOf(out);
	}
}
