package dev.zenith.core;

import dev.zenith.feature.chat.CloseMisses;
import dev.zenith.feature.chat.DebugMessages;
import dev.zenith.feature.price.DropTable;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Buffers the lines of a non-compact loot roll before deciding whether to display them. */
final class VerboseLoot {
	private static final String PREFIX = "[Debug] ";
	private static final long WAIT_MS = 200;
	private static final int MAX_LINES = 40;
	private static final String WATCHER = "Watcher";
	private static final Pattern REPEATED = Pattern.compile(" \\([x×]\\d+\\)$");
	private static final Pattern NUMBER_FIELD = Pattern.compile("(?i)^(?:Roll|Table|Spawn)\\s+[0-9.]+\\s*/\\s*100$");
	private static final Pattern OTHER_FIELD = Pattern.compile("(?i)^(?:MF|PL|Luck|Chance|Miss Chance|Base|Range|Odds|Meter|Score|Rank|Eyes|Damage|Frags|Armor|Hit|No drop|Pet|Margin|To hit|Pool)(?:\\s|$)");
	private static final Pattern LABEL = Pattern.compile("(?i)^(?:\\[Lvl \\d+]\\s*)?[\\p{L}\\p{N}][\\p{L}\\p{N} '’.,&;()/-]*[™]?$");
	private static final Set<String> SOURCES = DropTable.all().keySet().stream()
			.map(key -> key.substring(key.indexOf('|') + 1).toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
	private final List<Chat.Line> originals = new ArrayList<>();
	private final List<String> fields = new ArrayList<>();
	private boolean rollSeen;
	private boolean resultSeen;
	private boolean distanceSeen;
	private String source;
	private long last;

	boolean accept(Chat.Line line) {
		if (!DebugMessages.active() && !CloseMisses.active() && !LootPreferences.hasRules()) {
			flush();
			return false;
		}
		String text = line.text();
		if (text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0) {
			flush();
			return packet(line);
		}
		return acceptLine(line);
	}

	private boolean acceptLine(Chat.Line line) {
		String text = line.text();
		if (LootLines.followUp(text)) {
			if (originals.isEmpty()) return false;
			originals.add(line);
			flush();
			return true;
		}
		if (!text.startsWith(PREFIX) || text.contains(" · ") || text.contains("»") || text.contains("→")) {
			flush();
			return false;
		}
		String field = REPEATED.matcher(text.substring(PREFIX.length()).strip()).replaceFirst("");
		boolean roll = NUMBER_FIELD.matcher(field).matches();
		boolean stat = OTHER_FIELD.matcher(field).find();
		boolean named = LABEL.matcher(field).matches();
		boolean knownSource = knownSource(field);
		boolean distance = field.startsWith("To hit ") || field.startsWith("Margin ");
		if (!roll && !stat && !named) {
			flush();
			return false;
		}
		if (originals.size() >= MAX_LINES || roll && rollSeen
				|| knownSource && (field.equalsIgnoreCase(source) || WATCHER.equalsIgnoreCase(source) && fields.isEmpty() || rollSeen && (resultSeen || distanceSeen))
				|| !roll && !stat && resultSeen && named) {
			flush();
		}
		if (originals.isEmpty() && !roll && !stat && !knownSource) return false;
		if (fields.isEmpty() && knownSource) source = field;
		else if (!roll && !stat) {
			if (knownSource && (!rollSeen || distanceSeen)) {
				flush();
				source = field;
			} else {
				resultSeen = true;
				fields.add(field);
			}
		} else fields.add(field);
		rollSeen |= roll;
		distanceSeen |= distance;
		originals.add(line);
		last = System.currentTimeMillis();
		return true;
	}

	/** Some presets send the same fields inside one chat component. */
	private boolean packet(Chat.Line line) {
		String[] lines = line.text().split("\\R");
		if (lines.length < 2 || lines.length > MAX_LINES) return false;
		var parts = new ArrayList<String>();
		for (String raw : lines) {
			String section = raw.strip();
			if (LootLines.followUp(section)) continue;
			if (!section.startsWith(PREFIX)) return false;
			parts.add(section.substring(PREFIX.length()));
		}
		if (parts.stream().filter(field -> NUMBER_FIELD.matcher(field).matches()).count() > 1) return false;
		if (!parts.isEmpty() && knownSource(parts.getFirst())) parts.removeFirst();
		var group = new Chat.Line(line.component(), PREFIX + String.join(" · ", parts), true);
		LootFeed.verbose(group.text());
		return Chat.hidden(group);
	}

	private static boolean knownSource(String value) {
		return DropTable.nihil(value) || WATCHER.equalsIgnoreCase(value) || SOURCES.contains(value.toLowerCase(Locale.ROOT));
	}

	void tick() {
		if (!originals.isEmpty() && System.currentTimeMillis() - last >= WAIT_MS) flush();
	}

	private void flush() {
		if (originals.isEmpty()) return;
		if (fields.isEmpty() && WATCHER.equalsIgnoreCase(source)) {
			clear();
			return;
		}
		var component = Component.empty();
		for (Chat.Line original : originals) component.append(original.component()).append("\n");
		var group = new Chat.Line(component, PREFIX + String.join(" · ", fields), true);
		var saved = List.copyOf(originals);
		clear();
		LootFeed.verbose(group.text());
		if (Chat.hidden(group)) return;
		var mc = Minecraft.getInstance();
		if (mc.level != null) for (Chat.Line original : saved) mc.gui.getChat().addClientSystemMessage(original.component());
	}

	void clear() {
		originals.clear();
		fields.clear();
		source = null;
		rollSeen = false;
		resultSeen = false;
		distanceSeen = false;
	}
}
