package dev.zenith.feature.price;

import java.util.List;

/** Warden kills and their drops, for this session and all time. */
public final class WardenProfit extends BossProfit {
	public WardenProfit() {
		super("wardenProfit", "Warden Profit", "Your Warden kills, what they dropped and the profit, by session and all time.",
				"warden-profit.json", "^\\W*THE WARDEN DOWN!", List.of("Golem Upgrader", "Lament", "Warden", "Wither Shield Scroll", "Warden Core", "Golem",
						"Giant's Core", "Tier Boost Core", "Mysterious Handle", "Combat XP Boost", "Hot Potato Book", "Endstone Rose Bush", "End Stone Rose",
						"Livid Dagger"));
	}

	@Override
	List<Row> sample() {
		return List.of(new Row("Kills", "8", WHITE), new Row("Warden", "120M", GOLD, "Warden", 1),
				new Row("Lament", "35M", GOLD, "Lament", 1), Row.divider(), new Row("Profit", "+160M", GREEN),
				new Row("Per kill", "+20M", GREEN), new Row("Per hour", "+90M", GREEN));
	}

	@Override
	public float defaultY() {
		return .22f;
	}
}
