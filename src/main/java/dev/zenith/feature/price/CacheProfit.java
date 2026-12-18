package dev.zenith.feature.price;

import dev.zenith.core.Area;
import dev.zenith.core.Chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Crypt Caches, called Porier's Presents for now: how many you've opened and what came out. */
public final class CacheProfit extends Tracker {
	/** The line over a reward; the items follow it, indented. */
	private static final Pattern OPENED = Pattern.compile("^[✦☠]\\s*(?:Porier's Present|Crypt Cache)(?: \\(x\\d+\\))?$");
	private static final Pattern SET_DOWN = Pattern.compile("^[✦☠]\\s*You set down (?:a Crypt Cache|Porier's Present)\\b");
	private static final Pattern REWARD = Pattern.compile("^ {2,}(.+?)(?: \\(x\\d+\\))?$");
	private boolean reading;
	private final dev.zenith.setting.DecimalSetting cacheCost = add(new dev.zenith.setting.DecimalSetting("cacheCost", "Average cache cost (coins)",
			"What you paid per Crypt Cache or Porier's Present. Zero uses the current buy price. Costs apply to opened caches in both session and all-time profit.", 0, 0, 1_000_000_000_000d));

	public CacheProfit() {
		super("cacheTracker", "Cache Profit", "Crypt Caches (Porier's Presents for now) opened, everything they gave and what it's worth. Shows while you're opening them.", "caches.json");
		resets(() -> {
		});
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> {
			if (!enabled()) return;
			for (String raw : l.component().getString().replaceAll("§.", "").split("\\R")) line(raw, System.currentTimeMillis());
		});
	}

	/** Caches opened and what they gave, from Dragsim Utils' totals. */
	public void importTotals(int opened, Map<String, Integer> drops) {
		addTotals(Map.of("opened", opened), drops, 0);
	}

	void line(String raw, long now) {
		String line = raw.strip();
		Matcher reward = REWARD.matcher(raw.stripTrailing());
		if (reading && reward.matches()) {
			Loot.add(this, reward.group(1), now);
			return;
		}
		reading = false;
		if (OPENED.matcher(line).matches()) {
			reading = true;
			touch(now);
			expect(now, 4_000);
			count("opened", 1);
			save();
		} else if (SET_DOWN.matcher(line).find()) {
			touch(now);
		}
	}

	/** The Revenant and Voidgloom drops a cache can give. */
	private static final List<String> SLAYER_LOOT = List.of("Revenant Flesh", "Revenant Viscera", "Undead Catalyst", "Revenant Catalyst",
			"Zombie Talisman", "Beheaded Horror", "Rose of Lies", "Crypt Cache", "Flesh Fang", "Shard of the Shredded", "Scythe Blade", "Warden Heart",
			"Voidgloom Fragment", "Null Ovoid", "Summoning Eye", "Null Atom", "Twilight Arrow Poison",
			"Void Talisman", "Golden Eye", "Seraph Plating", "Etherwarp Conduit", "Etherwarp Merger", "Transmission Tuner", "Whetstone",
			"Riftstring", "Streak Anchor", "Soulflow Pile", "Void Fang", "High Class Archfiend Dice", "Seraph's Tally", "Ender Artifact",
			"Void Upgrade Stone", "Seraph's Halo", "Black Hole Fragment", "Magical Scroll", "Shadow Warp Scroll", "Seraph Quill", "The Art of War", "Judgement Core");

	/**
	 * What a cache can give besides the Revenant and Voidgloom drops: every dragon drop but the armor and the dragons' own fragments, from the DragSim
	 * wiki, and a few more seen coming out of them.
	 */
	private static final List<String> LOOT = List.of(
			"Frozen Fragment", "Frozen Core", "Crystal Fragment", "Ender Dragon", "Tiger", "Sheep", "Enderman", "Black Cat",
			"Dragon Scale", "Dragon Claw", "Aspect of the Dragons", "Mysterious Handle", "Mythic Carrot", "Hot Potato Book", "Draconic Talisman",
			"Ancestral Scale", "Maxor's Wand", "Storm's Wand", "Dwarf Turtle Shelmet", "Jolly Pink Rock", "Pure Seeds", "Hardened Scales",
			"Fierce Feather", "Suspicious Vial", "Travel Scroll to Dragon Nest", "Spirit Stone", "Optical Lens", "Rapid Cannon", "Necron's Aegis",
			"Iron Claws", "Sharpened Claws", "Heroic Stone", "Textbook", "Crown of Greed", "Necromancer's Brooch", "Golden Gun", "Lucky Clover",
			"Dragon Horn", "Golden Egg", "Golden Droplet", "Midas Jewel", "Recombobulator 3000", "Golden Hot Potato Book", "Arcane Heart",
			"Chaotic Stinger", "Berserk Fang", "Enderman Cortex Rewriter", "Magical Wool Coat", "Canned Cat Food", "Swallowed Pickaxe");

	@Override
	List<String> known() {
		// Another cache is among the slayer drops: one can come out of a cache.
		return java.util.stream.Stream.concat(SLAYER_LOOT.stream(), LOOT.stream()).filter(item -> !item.endsWith("Dragon Fragment")).distinct().toList();
	}

	/** No odds to go by here, so the dearest come first. */
	@Override
	public List<String> choices() {
		List<String> out = new java.util.ArrayList<>(super.choices());
		// Prices arrive while this sorts, so each is read once first: a price changing halfway through crashes the sort.
		var prices = new java.util.HashMap<String, Double>();
		for (String item : out) prices.put(item, (double) price(item));
		out.sort(java.util.Comparator.comparingDouble((String item) -> prices.get(item)).reversed());
		return out;
	}

	@Override
	boolean countsUnknown() {
		return true;
	}

	@Override
	boolean active() {
		return !Area.inDungeon() && recent();
	}

	@Override
	String title() {
		return "Caches §8· §7" + view.get().label;
	}

	@Override
	List<Row> rows() {
		Stats s = shown();
		double earned = worth(s.drops);
		int opened = s.count("opened");
		double each = cacheCost.get() > 0 ? cacheCost.get() : ItemValue.of("Crypt Cache", true);
		double spent = each * opened;
		double value = earned - spent;
		int color = value < 0 ? RED : GREEN;
		List<Row> out = new ArrayList<>();
		out.add(new Row("Opened", Integer.toString(opened), WHITE));
		addActivityRate(out, "Opens per hour", opened, s.activeMs);
		out.addAll(dropRows(s.drops));
		out.add(Row.divider());
		out.add(new Row("Cache costs", each > 0 ? signed(-spent) : "Unknown", RED));
		out.add(new Row("Profit", each > 0 ? signed(value) : "Cost unknown", color));
		out.add(new Row("Per cache", opened == 0 || each <= 0 ? "..." : signed(value / opened), color));
		out.add(new Row("Per hour", each > 0 ? hourly(value, s.activeMs) : "...", color));
		return out;
	}

	@Override
	List<Row> sample() {
		return List.of(new Row("Opened", "64", WHITE), new Row("Dragon Claw", "21M", GOLD, "Dragon Claw", 9),
				new Row("Summoning Eye", "8.4M", GOLD, "Summoning Eye", 7), Row.divider(),
				new Row("Cache costs", "-32M", RED), new Row("Profit", "-2.6M", RED), new Row("Per cache", "-40.6k", RED), new Row("Per hour", "-10.4M", RED));
	}
}
