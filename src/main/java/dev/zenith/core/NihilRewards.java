package dev.zenith.core;

import dev.zenith.feature.price.DropTable;
import java.util.*;
import java.util.regex.Pattern;

/** Some Nihil kills only report debug hits. Those hits have no reliable stack size or announcement tier,
 * so use them for presentation only, never as extra profit or inventory records. */
final class NihilRewards {
	private static final Pattern DEFEAT = Pattern.compile("(?i)^(?:NIHIL,? THE ECLIPSED ONE|VOIDBOUND DRAGON) HAS BEEN DEFEATED!$");
	private static final long WINDOW = 3500, WAIT = 300;
	private final Map<String,Long> pending = new LinkedHashMap<>();
	private final Set<String> delivered = new HashSet<>();
	private long until;

	void clear() {
		until = 0;
		pending.clear();
		delivered.clear();
	}

	void kill(long now) {
		if (now > until) clear();
		until = now + WINDOW;
	}

	void chat(String line, long now) {
		if (DEFEAT.matcher(line).matches()) {
			kill(now);
			return;
		}
		if (now > until || !(line.startsWith("[Debug]") || !line.isEmpty() && Character.isDigit(line.charAt(0)) && line.contains("→"))) return;
		var roll = LootLines.read(line);
		if (roll == null || roll.miss() || roll.mob()) return;
		String item = match(roll.item().replaceFirst("(?i)^bonus\\s+", ""));
		if (item != null && !delivered.contains(item)) pending.putIfAbsent(item, now);
	}

	private static String match(String label) {
		for (String name : DropTable.nihilDrops()) if (name.equalsIgnoreCase(label)) return name;
		return null;
	}

	LootFeed.Loot confirm(LootFeed.Loot loot) {
		boolean nihil = DropTable.nihil(loot.mob());
		if (nihil && loot.at() > until) kill(loot.at());
		if (loot.at() > until || !nihil && loot.mob() != null) return loot;
		String item = match(loot.drop().item());
		if (item == null) return loot;
		pending.remove(item);
		if (!delivered.add(item)) return null;
		return new LootFeed.Loot(loot.drop(), "nihil", loot.at(), loot.tier());
	}

	List<LootFeed.Loot> due(long now) {
		if (pending.isEmpty()) return List.of();
		List<LootFeed.Loot> out = new ArrayList<>();
		pending.entrySet().removeIf(entry -> {
			if (now-entry.getValue() < WAIT) return false;
			String name = entry.getKey();
			if (delivered.add(name))
				out.add(new LootFeed.Loot(new Drops.Drop(name,1), "nihil", entry.getValue(), LootFeed.ORDINARY));
			return true;
		});
		return out;
	}
}
