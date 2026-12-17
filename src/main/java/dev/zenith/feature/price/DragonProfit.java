package dev.zenith.feature.price;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Dragon fights you help with: kills, their drops and the profit after the Summoning Eyes you placed. */
public final class DragonProfit extends BossProfit {
	private static final Pattern PLACED = Pattern.compile("^» You placed a Summoning Eye\\b");
	private static final String EYE = "Summoning Eye";

	public DragonProfit() {
		super("dragonProfit", "Dragon Profit", "Your dragon kills, what they dropped and the profit after your Summoning Eyes, by session and all time.",
				"dragon-profit.json", "^\\W*[A-Z]+ DRAGON DOWN!", DropTable.of(mob -> mob.endsWith(" Dragon")));
	}

	@Override
	void line(String line, long now) {
		if (PLACED.matcher(line).find()) {
			touch(now);
			count("eyes", 1);
			save();
			return;
		}
		super.line(line, now);
	}

	@Override
	List<Row> rows() {
		Stats s = shown();
		double earned = worth(s.drops), spent = price(EYE) * s.count("eyes"), profit = earned - spent;
		List<Row> out = new ArrayList<>();
		out.add(new Row("Kills", Integer.toString(s.count("kills")), WHITE));
		out.addAll(dropRows(s.drops));
		out.add(Row.divider());
		out.add(new Row("Eyes placed (" + s.count("eyes") + ")", signed(-spent), RED));
		out.add(new Row("Profit", signed(profit), profit < 0 ? RED : GREEN));
		out.add(new Row("Per kill", s.count("kills") == 0 ? "..." : signed(profit / s.count("kills")), profit < 0 ? RED : GREEN));
		out.add(new Row("Per hour", hourly(profit, s.activeMs), profit < 0 ? RED : GREEN));
		return out;
	}

	@Override
	List<Row> sample() {
		return List.of(new Row("Kills", "12", WHITE), new Row("Dragon Claw", "18M", GOLD, "Dragon Claw", 1), Row.divider(),
				new Row("Eyes placed (48)", "-48M", RED), new Row("Profit", "+31M", GREEN), new Row("Per kill", "+2.6M", GREEN), new Row("Per hour", "+90M", GREEN));
	}

	@Override
	public float defaultY() {
		return .66f;
	}
}
