package dev.zenith.feature.price;

import dev.zenith.core.Area;
import dev.zenith.core.LootFeed;
import dev.zenith.feature.Advent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Zealot farming: kills, how many since a Special Zealot, the drops and what they're worth. */
public final class ZealotProfit extends Tracker {
	/** A drop this soon after a zealot kill is that zealot's. */
	private static final long AFTER_KILL = 5_000;
	private long killedAt;

	public ZealotProfit() {
		super("zealotTracker", "Zealot Profit", "Zealot kills, how long since a special one, your drops and the profit. Shows while you're killing zealots in the End or the Rift.", "zealots.json");
		resets(() -> {
		});
	}

	@Override
	public void init() {
		super.init();
		Advent.watchKills(() -> enabled() && farmland(), name -> {
			String n = name.toLowerCase(Locale.ROOT);
			if (!enabled() || !farmland() || !n.contains("zealot")) return;
			killedAt = System.currentTimeMillis();
			readSacks();
			touch(killedAt);
			expect(killedAt, AFTER_KILL);
			count("kills", 1);
			if (n.contains("special")) since(0);
			else count("since", 1);
		});
		LootFeed.listen(loot -> {
			long now = System.currentTimeMillis();
			if (!enabled() || !farmland()) return;
			// A Goop announced with a "LEGENDARY DROP!" while you farm is yours from farming, whichever mob the roll
			// names. The Disturbed's Goop is listed under its own "THE DISTURBED DROPPED" heading instead, so it
			// never comes this way.
			if (loot.drop().item().equalsIgnoreCase("Goop") && !loot.tier().isEmpty()) {
				if (recent()) {
					drop(loot.drop().item(), loot.drop().count(), now);
					if (checksSacks()) SackCheck.dropped("Goop", SackCheck.RIFT);
				}
				return;
			}
			String mob = loot.mob() == null ? "" : loot.mob().toLowerCase(Locale.ROOT);
			// The roll names the mob when there is one; otherwise a zealot must have just died.
			if (mob.isEmpty() ? now - killedAt > AFTER_KILL : !mob.contains("zealot")) return;
			drop(loot.drop().item(), loot.drop().count(), now);
			if (checksSacks()) SackCheck.dropped(loot.drop().item(), SackCheck.DRAGON);
		});
	}

	/** Where zealots are farmed: the End and the Rift. */
	private static boolean farmland() {
		return Area.inEnd() || Area.place() == Area.Place.RIFT;
	}

	/** Readings of the sacks zealot drops go to, taken as you start farming, to compare later ones with. */
	private void readSacks() {
		if (checksSacks()) SackCheck.reading(SackCheck.DRAGON, SackCheck.RIFT);
	}

	private void since(int kills) {
		for (Stats s : both()) s.counts.put("since", kills);
	}

	@Override
	List<String> known() {
		return List.of("Summoning Eye", "Golden Eye", "Warden Catalyst", "Rift Pass", "Divine Golden Eye", "Lustrous Orb", "Null Ovoid", "Enderman", "Warped Stone", "InfiniEye", "Goop",
				"Spicy Wart", "Wolf", "Crypt Cache");
	}

	/** Only what zealots are known to drop is listed. */
	@Override
	java.util.Set<String> seen() {
		return java.util.Set.of();
	}

	@Override
	boolean active() {
		return farmland() && recent();
	}

	@Override
	String title() {
		return "Zealots §8· §7" + view.get().label;
	}

	@Override
	List<Row> rows() {
		Stats s = shown();
		double profit = worth(s.drops);
		List<Row> out = new ArrayList<>();
		out.add(new Row("Kills", Integer.toString(s.count("kills")), WHITE));
		addActivityRate(out, "Kills per hour", s.count("kills"), s.activeMs);
		out.add(new Row("Since special", Integer.toString(s.count("since")), WHITE));
		out.addAll(dropRows(s.drops));
		out.add(Row.divider());
		out.add(new Row("Profit", signed(profit), GREEN));
		out.add(new Row("Per hour", hourly(profit, s.activeMs), GREEN));
		out.add(new Row("Time farmed", time(s.activeMs), WHITE));
		return out;
	}

	@Override
	List<Row> sample() {
		return List.of(new Row("Kills", "842", WHITE), new Row("Since special", "96", WHITE),
				new Row("Summoning Eye", "8.4M", GOLD, "Summoning Eye", 7), new Row("Golden Eye", "3.1M", GOLD, "Golden Eye", 1), Row.divider(),
				new Row("Profit", "+11.5M", GREEN), new Row("Per hour", "+46M", GREEN), new Row("Time farmed", "15m 0s", WHITE));
	}
}
