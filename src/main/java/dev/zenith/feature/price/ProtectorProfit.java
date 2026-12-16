package dev.zenith.feature.price;

import java.util.List;

/** Endstone Protector kills and their drops, for this session and all time. */
public final class ProtectorProfit extends BossProfit {
	public ProtectorProfit() {
		super("protectorProfit", "Protector Profit", "Your Endstone Protector kills, what they dropped and the profit, by session and all time.",
				"protector-profit.json", "^\\W*ENDSTONE PROTECTOR DOWN!", List.of("Hot Potato Book", "Endstone Rose Bush", "End Stone Rose", "Livid Dagger",
						"Precursor Gear", "Golem", "Tier Boost Core", "Mysterious Handle", "Giant's Core", "Warden Catalyst"));
	}

	@Override
	List<Row> sample() {
		return List.of(new Row("Kills", "24", WHITE), new Row("Giant's Core", "38M", GOLD, "Giant's Core", 1),
				new Row("Hot Potato Book", "2.1M", GOLD, "Hot Potato Book", 14), Row.divider(), new Row("Profit", "+52M", GREEN),
				new Row("Per kill", "+2.2M", GREEN), new Row("Per hour", "+110M", GREEN));
	}
}
