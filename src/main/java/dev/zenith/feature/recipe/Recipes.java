package dev.zenith.feature.recipe;

import dev.zenith.Zenith;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Crafting grids from DragSim's All Recipes menu and the separate forge list from Endsight. */
public final class Recipes {
	/** So many of an item; a crafting grid's empty cell is null. */
	public record Part(String name, int count) {
	}

	/** One way to make something: nine grid cells, or for the forge a list of ingredients, what it takes and how long. */
	public record Recipe(Part result, List<Part> parts, String process, String time, String requirement) {
		public boolean forge() {
			return process != null && !ingredientsOnly();
		}

		public boolean ingredientsOnly() {
			return "Ingredients".equals(process);
		}
	}

	private static final Pattern PART = Pattern.compile("^(\\d+)\\*(.+)$");
	private static List<Recipe> all;
	private static final java.util.Set<String> ORION = new java.util.HashSet<>();
	private static final Map<String, List<Recipe>> MAKING = new java.util.HashMap<>(), USING = new java.util.HashMap<>();
	/** Every item a recipe makes or takes, by its key, in name order. */
	private static final Map<String, String> NAMES = new TreeMap<>();

	private Recipes() {
	}

	/** What a name is looked up by: chat, menus and the recipe lists don't agree on case, pet levels or the ™. */
	/** Asked for thousands of times a frame by the recipe menu, so each name is only cleaned once. */
	private static final Map<String, String> KEYS = new java.util.concurrent.ConcurrentHashMap<>();

	static String key(String name) {
		String known = KEYS.get(name);
		if (known != null) return known;
		String made = clean(name);
		// Names read off items are endless in principle: start over rather than grow without end.
		if (KEYS.size() > 20_000) KEYS.clear();
		KEYS.put(name, made);
		return made;
	}

	/**
	 * Sacks name items after their ids, which carry no punctuation ("Ariadnes Thread" for Ariadne's Thread),
	 * so it doesn't count when names are matched.
	 */
	private static String clean(String name) {
		return name.replaceAll("§.", "").replaceFirst("^\\s*\\[Lvl \\d+]\\s*", "").replace("™", "").replace("'", "").replace("\u2019", "").replace("(", "").replace(")", "").replace(",", "")
				.replace('-', ' ').strip().toLowerCase(Locale.ROOT)
				// The server respelled it on 2027-01-01; items and sacks from before still say Ichor.
				.replace("talos ichor", "talos ichur");
	}

	/** The name as the recipes spell it, or the name itself when no recipe has it. */
	public static String proper(String name) {
		load();
		return NAMES.getOrDefault(key(name), name);
	}

	private static synchronized void load() {
		if (all != null) return;
		all = new ArrayList<>();
		for (String[] p : lines("/assets/zenith/recipes.txt")) {
			if (p.length < 3) continue;
			List<Part> cells = new ArrayList<>();
			if ("Ingredients".equals(p[2])) {
				for (int i = 3; i < p.length; i++) {
					Part item = part(p[i]);
					if (item != null) cells.add(item);
				}
				add(new Recipe(new Part(p[0], Integer.parseInt(p[1])), cells, p[2], "", "Crafting layout not recorded"));
				continue;
			}
			for (int i = 2; i < 11; i++) cells.add(i < p.length ? part(p[i]) : null);
			String note = p.length > 11 ? p[11] : "";
			add(variant(new Recipe(new Part(p[0], Integer.parseInt(p[1])), cells, null, null, note)));
		}
		for (String[] p : lines("/assets/zenith/forge_recipes.txt")) {
			if (p.length < 4) continue;
			List<Part> parts = new ArrayList<>();
			String requirement = "";
			for (int i = 3; i < p.length; i++) {
				Part part = part(p[i]);
				if (part != null) parts.add(part);
				else if (!p[i].isBlank()) requirement = p[i];
			}
			add(new Recipe(new Part(p[1], 1), parts, p[0], p[2], requirement));
		}
	}

	/**
	 * Pets that are crafted up through the rarities share one name in the menu ("[Lvl 1] Ladon"). Each rarity is its own
	 * item here ("Mythic Ladon"), so it can be listed, and the pet it is made from is the rarity below.
	 */
	private static Recipe variant(Recipe r) {
		String name = r.result().name();
		if (!name.startsWith("[Lvl ")) return r;
		String base = name.substring(name.indexOf(']') + 1).strip();
		Matcher m = UPGRADE.matcher(r.requirement().strip());
		if (!m.matches() || !m.group(3).equalsIgnoreCase(base)) return r;
		String made = rarity(m.group(2), base), from = m.group(1) == null ? null : rarity(m.group(1), base);
		List<String> all = BASES.computeIfAbsent(key(base), k -> new ArrayList<>());
		// The rarity it is made from counts too, even when that one only drops ("Epic Hound").
		for (String one : from == null ? List.of(made) : List.of(from, made)) {
			VARIANTS.put(key(one), base);
			if (!all.contains(one)) all.add(one);
		}
		List<Part> parts = new ArrayList<>(r.parts());
		if (from != null) parts.replaceAll(p -> p != null && key(p.name()).equals(key(base)) ? new Part(from, p.count()) : p);
		return new Recipe(new Part(made, r.result().count()), parts, r.process(), r.time(), r.requirement());
	}

	private static String rarity(String tier, String base) {
		return tier.charAt(0) + tier.substring(1).toLowerCase(Locale.ROOT) + " " + base;
	}

	private static final Pattern UPGRADE = Pattern.compile("^(?:([A-Z]+) \u2192 )?([A-Z]+) (.+)$");
	/** A rarity's own name to the pet it is, and the pet to its rarities, lowest first. */
	private static final Map<String, String> VARIANTS = new java.util.HashMap<>();
	private static final Map<String, List<String>> BASES = new java.util.HashMap<>();

	/** "Ladon" for "Mythic Ladon", or null for an item that comes in one rarity. */
	public static String baseOf(String name) {
		load();
		return VARIANTS.get(key(name));
	}

	/** The rarities a pet is listed under, lowest first; empty for any other item. */
	public static List<String> variants(String name) {
		load();
		return BASES.getOrDefault(key(name), List.of());
	}

	static final List<String> RANKS = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC", "DIVINE", "SUPREME", "SPECIAL");
	private static final Pattern RANK = Pattern.compile("\\b(" + String.join("|", RANKS) + ")\\b");
	private static final Map<String, Integer> RANKED = new java.util.HashMap<>();

	/** How rare the item's own rarity line says it is, from 0; an item nothing is known about counts as common. */
	public static int rank(String name) {
		return RANKED.computeIfAbsent(key(name), k -> {
			int rank = 0;
			for (String line : lore(name)) {
				Matcher m = RANK.matcher(line.replaceAll("\u00a7\\[[^\\]]*]|\u00a7.|[\ue000-\uf8ff]", " "));
				if (m.find()) rank = RANKS.indexOf(m.group(1));
			}
			return rank;
		});
	}

	/** Lowest rarity first, then by name. */
	public static final java.util.Comparator<String> BY_RARITY = java.util.Comparator.<String>comparingInt(Recipes::rank)
			.thenComparing(n -> key(baseOf(n) == null ? n : baseOf(n)));

	private static Part part(String cell) {
		Matcher m = PART.matcher(cell.strip());
		return m.matches() ? new Part(m.group(2), Integer.parseInt(m.group(1))) : null;
	}

	private static void add(Recipe r) {
		all.add(r);
		if (!r.forge()) for (Part part : r.parts()) {
			if (part != null && dev.zenith.feature.price.OrionProfit.ingredient(part.name())) {
				ORION.add(key(part.name()));
				ORION.add(key(r.result().name()));
			}
		}
		MAKING.computeIfAbsent(key(r.result().name()), k -> new ArrayList<>()).add(r);
		NAMES.putIfAbsent(key(r.result().name()), r.result().name());
		// Asked for by the pet's plain name, every rarity's recipe answers.
		String base = VARIANTS.get(key(r.result().name()));
		if (base != null) MAKING.computeIfAbsent(key(base), k -> new ArrayList<>()).add(r);
		r.parts().stream().filter(java.util.Objects::nonNull).map(Part::name).distinct().forEach(name -> {
			USING.computeIfAbsent(key(name), k -> new ArrayList<>()).add(r);
			NAMES.putIfAbsent(key(name), name);
		});
	}

	private static List<String[]> lines(String path) {
		List<String[]> out = new ArrayList<>();
		try (InputStream in = Recipes.class.getResourceAsStream(path)) {
			if (in == null) return out;
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
				// "@" lines are item categories, not recipes.
				if (line.isBlank() || line.startsWith("#") || line.startsWith("@")) continue;
				out.add(line.replace("\r", "").split("\t", -1));
			}
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Couldn't read {}", path, e);
		}
		return out;
	}

	public static List<Recipe> making(String item, boolean forge) {
		load();
		return MAKING.getOrDefault(key(item), List.of()).stream().filter(r -> forge || !r.forge()).toList();
	}

	public static List<Recipe> using(String item, boolean forge) {
		load();
		return USING.getOrDefault(key(item), List.of()).stream().filter(r -> forge || !r.forge()).toList();
	}

	private static Map<String, List<String>> lore;
	private static Map<String, String> titles;
	private static Map<String, List<String>> slayers;

	/** What the recipe scan read off an item: its lore, plain, without the menu's own hints. */
	public static List<String> lore(String name) {
		if (lore == null) {
			lore = new java.util.HashMap<>();
			titles = new java.util.HashMap<>();
			try (InputStream in = Recipes.class.getResourceAsStream("/assets/zenith/recipe_items.json")) {
				if (in != null) {
					var root = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
					for (var e : root.entrySet()) {
						List<String> lines = new ArrayList<>();
						for (var l : e.getValue().getAsJsonObject().getAsJsonArray("lore")) lines.add(l.getAsString());
						lore.put(key(e.getKey()), lines);
						var o = e.getValue().getAsJsonObject();
						if (o.has("name")) titles.put(key(e.getKey()), o.get("name").getAsString());
					}
				}
			} catch (IOException | RuntimeException e) {
				Zenith.LOG.warn("Couldn't read the recipe item notes", e);
			}
		}
		return lore.getOrDefault(key(name), List.of());
	}

	/** The name with its colours, as section-sign codes, or null where the scan didn't keep them. */
	public static String title(String name) {
		lore(name);
		return titles.get(key(name));
	}

	/** Which slayer a drop belongs to, or null when it drops from more than one or from something else. */
	private static String slayerOf(String mob) {
		String m = mob.toLowerCase(Locale.ROOT);
		if (m.contains("revenant") || m.contains("atoned")) return "Revenant Horror";
		if (m.contains("voidgloom") || m.contains("riftborn") || m.contains("seraph")) return "Voidgloom Seraph";
		if (m.contains("sven") || m.contains("fenrir")) return "Sven Packmaster";
		return "Voidbound";
	}

	/**
	 * What each slayer's drops go into: every recipe that takes one of its own drops, then every recipe that takes
	 * what those make, so a piece of armor lands under the slayer its materials come from. Results, by name.
	 */
	public static synchronized Map<String, List<String>> slayers() {
		if (slayers != null) return slayers;
		load();
		slayers = new LinkedHashMap<>();
		// DragSim's own "Slayer Recipes" menus say which gear belongs to which slayer; they were read into slayer_recipes.json.
		try (var in = Recipes.class.getResourceAsStream("/assets/zenith/slayer_recipes.json")) {
			if (in != null) {
				var root = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
				for (var e : root.entrySet()) {
					List<String> names = new ArrayList<>();
					for (var n : e.getValue().getAsJsonArray()) {
						String name = NAMES.get(key(n.getAsString()));
						if (name != null && !names.contains(name)) names.add(name);
					}
					slayers.put(e.getKey(), names);
				}
			}
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Couldn't read slayer_recipes.json", e);
		}
		return slayers;
	}

	/** The folds for what no single dragon owns. */
	static final String EVERY_DRAGON = "Every dragon", EYES = "Summoning Eyes";
	private static Map<String, List<String>> dragons;
	private static final java.util.Set<String> DRAGON = new java.util.HashSet<>();

	/**
	 * Everything to do with dragons, under the dragon it comes from: its armor and fragments, what only it drops, and
	 * what those go into. Slayer gear that takes a dragon's part is there, but not what is made from that gear.
	 */
	public static synchronized Map<String, List<String>> dragons() {
		if (dragons != null) return dragons;
		load();
		List<String> kinds = new ArrayList<>(List.of("Protector", "Old", "Wise", "Unstable", "Young", "Strong", "Superior", "Holy", "Arcane", "Berserk", "Chaotic", "Golden", "Glacial", "Astral"));
		// What each item drops from: one dragon, several, or other mobs too.
		Map<String, java.util.Set<String>> from = new java.util.HashMap<>();
		dev.zenith.feature.price.DropTable.all().keySet().forEach(table -> {
			String mob = table.substring(table.indexOf('|') + 1);
			String kind = mob.endsWith(" Dragon") && !dev.zenith.feature.price.DropTable.nihil(mob) ? mob.substring(0, mob.length() - 7) : "";
			if (!kind.isEmpty() && !kinds.contains(kind)) kinds.add(kind);
			for (String item : dev.zenith.feature.price.DropTable.of(mob::equals)) from.computeIfAbsent(key(item), k -> new java.util.HashSet<>()).add(kind);
		});
		for (String name : NAMES.values()) {
			Matcher m = ARMORED.matcher(name);
			if (m.matches() && !kinds.contains(m.group(1))) kinds.add(m.group(1));
		}
		Map<String, String> group = new java.util.HashMap<>();
		NAMES.forEach((key, name) -> {
			// "Dragon's Tooth" is one of Orion's.
			if (orion(name)) return;
			var mobs = from.getOrDefault(key, java.util.Set.of());
			String own = kinds.stream().filter(k -> name.contains(k + " Dragon")).findFirst().orElse(null);
			if (own != null) group.put(key, own);
			else if (trinket(name, kinds) != null) group.put(key, trinket(name, kinds));
			else if (name.equals("Summoning Eye")) group.put(key, EYES);
			else if (name.contains("Dragon") || name.contains("Draconic")) group.put(key, EVERY_DRAGON);
			else if (!mobs.isEmpty() && !mobs.contains("")) group.put(key, mobs.size() == 1 ? mobs.iterator().next() : EVERY_DRAGON);
		});
		java.util.Set<String> slayer = new java.util.HashSet<>();
		slayers().values().forEach(l -> l.forEach(n -> slayer.add(key(n))));
		for (boolean more = true; more; ) {
			Map<String, String> made = new java.util.HashMap<>();
			for (Recipe r : all) {
				String result = key(r.result().name());
				if (group.containsKey(result)) continue;
				java.util.Set<String> parts = new java.util.TreeSet<>();
				for (Part p : r.parts()) if (p != null && group.containsKey(key(p.name())) && !slayer.contains(key(p.name()))) parts.add(group.get(key(p.name())));
				if (parts.isEmpty()) continue;
				java.util.Set<String> one = new java.util.TreeSet<>(parts);
				one.removeAll(List.of(EVERY_DRAGON, EYES));
				made.putIfAbsent(result, one.stream().filter(k -> r.result().name().contains(k)).findFirst()
						.orElse(one.size() == 1 ? one.iterator().next() : parts.size() == 1 ? parts.iterator().next() : EVERY_DRAGON));
			}
			group.putAll(made);
			more = !made.isEmpty();
		}
		Map<String, List<String>> out = new LinkedHashMap<>();
		out.put(EVERY_DRAGON, new ArrayList<>());
		for (String kind : kinds) out.put(kind, new ArrayList<>());
		out.put(EYES, new ArrayList<>());
		group.forEach((key, kind) -> out.get(kind).add(NAMES.get(key)));
		out.values().removeIf(List::isEmpty);
		DRAGON.addAll(group.keySet());
		return dragons = out;
	}

	/** The dragon an accessory is named after, when its talisman is a dragon's too: "Arcane" for Arcane Relic. */
	private static String trinket(String name, List<String> kinds) {
		Matcher m = TRINKET.matcher(name);
		return m.matches() && kinds.contains(m.group(1)) ? m.group(1) : null;
	}

	private static final Pattern TRINKET = Pattern.compile("^(\\w+) (?:Talisman|Ring|Artifact|Relic)$");
	private static final Pattern ARMORED = Pattern.compile("^(\\w+) Dragon (?:Helmet|Fragment)$");

	static boolean dragon(String name) {
		dragons();
		return DRAGON.contains(key(name));
	}

	static boolean orion(String name) {
		load();
		return ORION.contains(key(name));
	}

	public static Map<String, String> names() {
		load();
		return NAMES;
	}

	/**
	 * The item a name on screen stands for: itself if a recipe knows it, else with reforge words taken off the front
	 * and stars off the end ("Fierce Revenant Chestplate ✪✪" is a Revenant Chestplate); else the name as it is.
	 */
	public static String resolve(String shown) {
		load();
		String name = shown.replaceAll("§.", "").replaceAll("[^\\p{L}\\p{N})\\]™]+$", "").replaceFirst("\\s+x\\d+$", "").strip();
		for (String rest = name; !rest.isEmpty(); ) {
			String found = NAMES.get(key(rest));
			if (found != null) return found;
			var rarities = BASES.get(key(rest));
			if (rarities != null) return rarities.getFirst();
			int space = rest.indexOf(' ');
			rest = space < 0 ? "" : rest.substring(space + 1);
		}
		return name;
	}

	/**
	 * What one craft of this needs once every ingredient that can itself be made is broken down. An item already being
	 * broken down stays as it is, so recipes that lead back to themselves end.
	 */
	public static Map<String, Long> base(Recipe r, boolean forge) {
		Map<String, Long> out = new LinkedHashMap<>();
		for (Part p : r.parts()) if (p != null) expand(p.name(), p.count(), forge, new java.util.HashSet<>(java.util.Set.of(key(r.result().name()))), out);
		return out;
	}

	private static void expand(String name, long count, boolean forge, java.util.Set<String> within, Map<String, Long> out) {
		List<Recipe> ways = making(name, forge);
		if (ways.isEmpty() || within.size() > 16 || !within.add(key(name))) {
			out.merge(name, count, Long::sum);
			return;
		}
		Recipe way = ways.getFirst();
		long each = Math.max(1, way.result().count()), crafts = (count + each - 1) / each;
		for (Part p : way.parts()) if (p != null) expand(p.name(), crafts * p.count(), forge, within, out);
		within.remove(key(name));
	}
}
