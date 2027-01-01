package dev.zenith.feature.price;

import dev.zenith.core.Chat;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Everything that goes into your satchel in wormholes, and how much of it never made it out. */
public final class SatchelLoot extends Tracker {
	private static final Pattern FOUND = Pattern.compile("^(?:[A-Z]+ )*(?:RARE )?DROP! \\((?:([\\d,]{1,9})[x×] )?(.+)\\) ➜ (?:Your )?Satchel\\b.*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern LOST = Pattern.compile("^(?:▸ ([\\d,]{1,9}) items? lost|The curse removed ([\\d,]{1,9}) items? from your satchel\\.)(?: +\\(?x\\d+\\)?)*$");
	private static final List<String> LOOT = List.of("Corrupted Carapace", "Ender Fossil", "Obsidian Shard", "Void Dust", "Dimensional Tear", "Endermite Mandible", "Riftbound Gel",
			"Compressed Voidstone", "Fractured End Crystal", "Dormant Rift Eye", "Corrupted Pearl", "Rift Fragment", "Portal Rune", "Wormhole Residue", "Voidspawn Egg", "Dimensional Core",
			"Void Essence", "Collapsed Portal Fragment", "Unstable Tear", "Unstable Slime Core", "Devour Essence", "Cracked Mining Helmet", "Unstable Dimensional Core", "Abyssal Pearl",
			"Rift Crystal", "Devourer's Heart", "Rift Goo", "Void Ooze", "Distorted Chorus Seed", "Rift-Touched Petal", "Void-Infused Ore", "Abandoned Pickaxe", "Ancient Delver's Note");

	public SatchelLoot() {
		super("satchelLoot", "Satchel Loot", "Everything that goes into your satchel in wormholes and what it's worth, with how many items you lost. Shows while you're finding things. From Eclipse by StylerWKeys.", "satchel.json");
		resets(() -> {});
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> {
			if (!enabled()) return;
			for (String raw : l.text().split("\\R")) line(raw.strip(), System.currentTimeMillis());
		});
	}

	void line(String line, long now) {
		Matcher m = FOUND.matcher(line);
		if (m.matches()) {
			int n = number(m.group(1));
			count("found", n);
			drop(m.group(2).strip(), n, now);
		} else if ((m = LOST.matcher(line)).matches()) {
			int n = number(m.group(1) != null ? m.group(1) : m.group(2));
			if (n == 0) return;
			touch(now);
			count("lost", n);
			save();
		}
	}

	static int number(String digits) {
		String plain = digits == null ? "1" : digits.replace(",", "");
		return plain.isEmpty() ? 1 : Integer.parseInt(plain);
	}

	@Override
	List<String> known() {
		return LOOT;
	}

	@Override
	boolean countsUnknown() {
		return true;
	}

	@Override
	boolean active() {
		return recent();
	}

	@Override
	public float defaultY() {
		return .25f;
	}

	@Override
	String title() {
		return "Satchel §8· §7" + view.get().label;
	}

	@Override
	List<Row> rows() {
		Stats s = shown();
		Valuation value = valueDrops(s.drops);
		List<Row> out = new ArrayList<>();
		out.add(new Row("Items found", String.format("%,d", s.count("found")), WHITE));
		if (s.count("lost") > 0) out.add(new Row("Items lost", String.format("%,d", s.count("lost")), RED));
		out.addAll(value.rows());
		out.add(Row.divider());
		out.add(new Row("Worth", signed(value.total()), GREEN));
		out.add(new Row("Per hour", hourly(value.total(), s.activeMs), GREEN));
		return out;
	}

	@Override
	List<Row> sample() {
		return List.of(new Row("Items found", "260", WHITE), new Row("Items lost", "13", RED), new Row("Corrupted Carapace", "6.6M", GOLD, "Corrupted Carapace", 132), new Row("Dimensional Core", "4M", GOLD, "Dimensional Core", 1),
				Row.divider(), new Row("Worth", "+10.6M", GREEN), new Row("Per hour", "+42M", GREEN));
	}
}
