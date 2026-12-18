package dev.zenith.feature.price;

import dev.zenith.core.Chat;
import dev.zenith.core.Drops;
import dev.zenith.core.LootLines;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Dragon fights you help with: kills, their drops and the profit after your Summoning Eyes and Golden Eyes. */
public final class DragonProfit extends BossProfit {
	private static final Pattern PLACED = Pattern.compile("^» You placed an? (Summoning Eye|Golden Eye)\\b");
	private static final String DRAGON_DOWN = "^\\W*[A-Z]+ DRAGON DOWN!";
	private static final Pattern DOWN = Pattern.compile(DRAGON_DOWN);
	private static final Pattern GOLDEN_DOWN = Pattern.compile("^\\W*GOLDEN DRAGON DOWN!");
	private static final Pattern OBTAINED = Pattern.compile("^(?:\\[[^]]+]\\s+)*(\\w{1,16})(?:\\s+♲)? has obtained (.+)!$");
	private static final String SUMMARY = "Here is your loot from the last dragon:";
	private static final long GOLDEN_LOOT_WINDOW = 60_000;
	private static final String EYE = "Summoning Eye";
	private static final String GOLDEN_EYE = "Golden Eye";
	private final Map<String, Integer> goldenRewards = new HashMap<>();
	private boolean golden, readingSummary, awaitingDamage;
	private int eyesThisDragon;
	private long goldenLootUntil;

	public DragonProfit() {
		super("dragonProfit", "Dragon Profit", "Your dragon kills, what they dropped and the profit after your Summoning Eyes and Golden Eyes, by session and all time.",
				"dragon-profit.json", DRAGON_DOWN, DropTable.of(mob -> mob.endsWith(" Dragon")));
	}

	@Override
	void line(String line, long now) {
		var placed = PLACED.matcher(line);
		if (placed.find()) {
			touch(now);
			eyesThisDragon++;
			count(placed.group(1).equals(GOLDEN_EYE) ? "goldenEyes" : "eyes", 1);
			save();
			return;
		}
		if (DOWN.matcher(line).find()) {
			golden = GOLDEN_DOWN.matcher(line).find();
			awaitingDamage = true;
			goldenLootUntil = 0;
			goldenRewards.clear();
			readingSummary = false;
		}
		if (now < goldenLootUntil) {
			if (line.equals(SUMMARY)) {
				readingSummary = true;
				return;
			}
			if (readingSummary && line.startsWith("- ")) {
				Drops.Drop item = Drops.item(line.substring(2), Drops.Source.SUMMARY);
				if (item != null) reward(item.item(), item.count(), now);
				return;
			}
			readingSummary = false;
			var obtained = OBTAINED.matcher(line);
			if (obtained.matches() && personalReward(obtained.group(1))) {
				Drops.Drop item = Drops.item(obtained.group(2));
				if (item != null) reward(item.item(), item.count(), now);
				return;
			}
			LootLines.Roll roll = LootLines.read(line);
			if (roll != null && !roll.miss() && !roll.mob() && tracksGolden(roll.item())) {
				reward(roll.item(), 1, now);
				return;
			}
		}
		if (Chat.speaker(line) != null) return;
		super.line(line, now);
		if (awaitingDamage && line.startsWith("Your Damage:") || line.contains("Dragon Egg has respawned") || line.contains("The Egg has Spawned")) {
			awaitingDamage = false;
			eyesThisDragon = 0;
		}
	}

	private static boolean tracksGolden(String item) {
		return DropTable.all().get("Bosses|Golden Dragon").stream().map(Tracker::canonical).anyMatch(canonical(item)::equalsIgnoreCase);
	}

	boolean personalReward(String name) {
		var player = Minecraft.getInstance().player;
		return player != null && name.equalsIgnoreCase(player.getGameProfile().name());
	}

	@Override
	void arrived(String item, int count, long now) {
		if (now < goldenLootUntil) {
			if (tracksGolden(item) && counted(canonical(item))) reward(item, count, now);
		} else {
			super.arrived(item, count, now);
		}
	}

	@Override
	boolean qualifies(String damage) {
		return super.qualifies(damage) || golden && eyesThisDragon > 0;
	}

	@Override
	void completed(long now) {
		super.completed(now);
		if (golden) {
			count("goldenKills", 1);
			goldenLootUntil = now + GOLDEN_LOOT_WINDOW;
		}
	}

	@Override
	void reward(String item, int count, long now) {
		if (!golden || now >= goldenLootUntil) {
			super.reward(item, count, now);
			return;
		}
		if (!tracksGolden(item)) return;
		String key = canonical(item).toLowerCase(java.util.Locale.ROOT);
		int previous = goldenRewards.getOrDefault(key, 0);
		if (count <= previous) return;
		goldenRewards.put(key, count);
		super.reward(item, count - previous, now);
	}

	@Override
	List<Row> rows() {
		Stats s = shown();
		double earned = worth(s.drops);
		double spent = price(EYE) * s.count("eyes");
		double goldenSpent = s.count("goldenEyes") == 0 ? 0 : price(GOLDEN_EYE) * s.count("goldenEyes");
		double profit = earned - spent - goldenSpent;
		List<Row> out = new ArrayList<>();
		out.add(new Row("Kills", Integer.toString(s.count("kills")), WHITE));
		addActivityRate(out, "Kills per hour", s.count("kills"), s.activeMs);
		if (s.count("goldenKills") > 0) out.add(new Row("Golden Dragon kills", Integer.toString(s.count("goldenKills")), WHITE));
		out.addAll(dropRows(s.drops));
		out.add(Row.divider());
		out.add(new Row("Eyes placed (" + s.count("eyes") + ")", signed(-spent), RED));
		if (s.count("goldenEyes") > 0) out.add(new Row("Golden Eyes placed (" + s.count("goldenEyes") + ")", signed(-goldenSpent), RED));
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
