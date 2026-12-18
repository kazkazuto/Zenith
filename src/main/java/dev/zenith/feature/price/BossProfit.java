package dev.zenith.feature.price;

import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.Drops;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An End boss you help kill: the kills you did damage in and what they dropped. A kill is read off the boss's summary
 * ("... DOWN!" with "Your Damage:"), and only the boss's own drops arriving around it are counted, so the zealots you
 * kill the rest of the time never add to it.
 */
public abstract class BossProfit extends Tracker {
	private static final Pattern DAMAGE = Pattern.compile("^Your Damage: ([\\d,.]+)[KMB]?\\b");
	/** A drop can be told a moment before the summary, and up to this long after it. */
	private static final long BEFORE = 3_000, AFTER = 8_000;

	private record Early(String item, int count, long at) {
	}

	private final Pattern down;
	private final List<String> loot;
	private final List<Early> early = new ArrayList<>();
	/** When the summary's title was read, while its damage line is still to come; and until when drops are the kill's. */
	private long titled, open;

	BossProfit(String id, String name, String description, String fileName, String down, List<String> loot) {
		super(id, name, description, fileName);
		this.down = Pattern.compile(down);
		this.loot = loot;
		resets(() -> {
		});
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> {
			if (!enabled()) return;
			for (String raw : l.component().getString().replaceAll("§.", "").split("\\R")) line(raw.strip(), System.currentTimeMillis());
		});
	}

	void line(String line, long now) {
		if (down.matcher(line).find()) {
			titled = now;
			return;
		}
		Matcher m = DAMAGE.matcher(line);
		if (m.find()) {
			// Every boss prints this line: it's this one's only straight after its title, and a zero is no kill of yours.
			if (titled != 0 && now - titled < 2_000 && qualifies(m.group(1))) {
				open = now + AFTER;
				touch(now);
				expect(now, AFTER);
				completed(now);
				save();
				for (Early e : early) if (now - e.at < BEFORE) reward(e.item, e.count, now);
				early.clear();
			}
			titled = 0;
			return;
		}
		Drops.Drop d = Drops.parse(line);
		if (d == null || !tracks(d.item())) return;
		if (now < open) reward(d.item(), d.count(), now);
		else {
			early.removeIf(e -> now - e.at >= BEFORE);
			early.add(new Early(d.item(), d.count(), now));
		}
	}

	boolean tracks(String item) {
		return loot.stream().anyMatch(canonical(item)::equalsIgnoreCase);
	}

	boolean qualifies(String damage) {
		return !damage.matches("[0.,]+");
	}

	void completed(long now) {
		count("kills", 1);
	}

	void reward(String item, int count, long now) {
		drop(item, count, now);
	}

	@Override
	List<String> known() {
		return loot;
	}

	/** Only what the boss is known to drop is listed. */
	@Override
	java.util.Set<String> seen() {
		return java.util.Set.of();
	}

	@Override
	boolean active() {
		return Area.inEnd() && recent();
	}

	@Override
	String title() {
		return name() + " §8· §7" + view.get().label;
	}

	@Override
	List<Row> rows() {
		Stats s = shown();
		double profit = worth(s.drops);
		List<Row> out = new ArrayList<>();
		out.add(new Row("Kills", Integer.toString(s.count("kills")), WHITE));
		addActivityRate(out, "Kills per hour", s.count("kills"), s.activeMs);
		out.addAll(dropRows(s.drops));
		out.add(Row.divider());
		out.add(new Row("Profit", signed(profit), GREEN));
		out.add(new Row("Per kill", s.count("kills") == 0 ? "..." : signed(profit / s.count("kills")), GREEN));
		out.add(new Row("Per hour", hourly(profit, s.activeMs), GREEN));
		return out;
	}

	@Override
	public float defaultX() {
		return .57f;
	}
}
