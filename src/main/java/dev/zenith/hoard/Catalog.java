package dev.zenith.hoard;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class Catalog
{
	private static final Pattern NUMBER = Pattern.compile("\\{([x#]?)([0-9.]+)(?:<([0-9.]+))?}");

	static class Thing
	{
		String id = "";
		String name = "";
		String text = "";
	}

	static final class Symbol extends Thing
	{
		double value;
	}

	static final class Shape extends Thing
	{
		double pays;
	}

	static final class Talisman extends Thing
	{
		int tier;
		int from;
		String family = "";
		boolean levels;
		private transient String raw;

		String text(double power)
		{
			boolean[] one = {false};
			String out = NUMBER.matcher(raw).replaceAll(found -> {
				double value = Double.parseDouble(found.group(2));
				boolean times = found.group(1).equals("x");
				value = times ? 1 + (value - 1) * power : value * power;
				if (found.group(1).equals("#")) value = Math.floor(value + 1e-9);
				if (found.group(3) != null) value = Math.min(value, Double.parseDouble(found.group(3)));
				one[0] = value == 1;
				return (times ? "x" : "") + Paint.number(value >= 20 ? Math.round(value) : value >= 10 ? Math.round(value * 10) / 10.0 : value);
			});
			return out.replace("(s)", one[0] ? "" : "s");
		}
	}

	static final class Host extends Thing
	{
		String shard;
		List<String> hello, paid, fell, big;
	}

	static final class Game extends Thing
	{
		int from;
	}

	static final class Stage extends Thing
	{
		String rule, ticket, toy;
		int nights;
	}

	static final class Weapon extends Thing
	{
		String ability, aim;
		int from;
	}

	static final class Pet extends Thing
	{
		int from;
	}

	static final class Node extends Thing
	{
		int max, cost, col, row;
		String needs;

		int price(int level)
		{
			return cost * (level + 1) * (level + 2) / 2;
		}
	}

	static final class Picture extends Thing
	{
		String icon;
		int weight;
	}

	static final class Feat extends Thing
	{
		String key;
		long goal;
		int scales;
	}

	static final class Ticket extends Thing
	{
		int from, cells;
		boolean choices, stop;
	}

	List<Symbol> symbols;
	List<Shape> patterns;
	List<String> tiers;
	List<Talisman> talismans;
	List<Host> hosts;
	List<Stage> stages;
	List<Weapon> weapons;
	List<Pet> pets;
	List<Node> tree;
	List<Picture> boons, events, wheel;
	List<Feat> feats;
	List<Ticket> tickets;
	List<Game> tables;
	List<String> racers;
	long[] collection, mastery;
	double[] scarce;
	int notches, tokenEvery, tokenCap, cold, sparePulls, candlePays, debtPays, maxLevel;
	double climb, base, familyPays, symbolMore, jackpotPays;
	int bagHolds, doubles, waxPulls, rushPulls, jackpotsPerDebt;
	int[] prices;
	long notchMs;
	private transient Map<String, Thing> byId;

	Catalog index()
	{
		byId = new HashMap<>();
		for (Talisman talisman : talismans)
		{
			talisman.raw = talisman.text;
			talisman.text = talisman.text(1);
		}
		for (List<? extends Thing> things : List.of(talismans, hosts, weapons, pets)) for (Thing thing : things) byId.put(thing.id, thing);
		for (Ticket ticket : tickets) byId.put("ticket:" + ticket.id, ticket);
		for (Game table : tables) byId.put("table:" + table.id, table);
		for (Node node : tree) byId.put("tree:" + node.id, node);
		for (Picture boon : boons) byId.put("boon:" + boon.id, boon);
		for (Picture event : events) byId.put("event:" + event.id, event);
		for (Feat feat : feats) byId.put("feat:" + feat.id, feat);
		return this;
	}

	Talisman talisman(String id)
	{
		return byId.get(id) instanceof Talisman talisman ? talisman : null;
	}

	Host host(String id)
	{
		return byId.get(id) instanceof Host host ? host : null;
	}

	Weapon weapon(String id)
	{
		return byId.get(id) instanceof Weapon weapon ? weapon : null;
	}

	Pet pet(String id)
	{
		return byId.get(id) instanceof Pet pet ? pet : null;
	}

	Ticket ticket(String id)
	{
		return (Ticket) byId.get("ticket:" + id);
	}

	Game table(String id)
	{
		return (Game) byId.get("table:" + id);
	}

	Node node(String id)
	{
		return (Node) byId.get("tree:" + id);
	}

	Picture boon(String id)
	{
		return (Picture) byId.get("boon:" + id);
	}

	Picture event(String id)
	{
		return (Picture) byId.get("event:" + id);
	}

	Feat feat(String id)
	{
		return (Feat) byId.get("feat:" + id);
	}

	Stage stage(int stage)
	{
		return stages.get(Math.clamp(stage, 1, 10) - 1);
	}

	int collected(int symbol, long lines)
	{
		return level(collection, Math.round(lines / scarce[symbol]));
	}

	static int level(long[] table, long value)
	{
		int level = 0;
		while (level < table.length && value >= table[level]) level++;
		return level;
	}
}
