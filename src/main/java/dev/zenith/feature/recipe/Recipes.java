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

/** DragSim's crafting and forge recipes, shipped with Zenith (the recipe lists come from Endsight). */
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
	private static final Map<String, List<Recipe>> MAKING = new java.util.HashMap<>(), USING = new java.util.HashMap<>();
	/** Every item a recipe makes or takes, by its key, in name order. */
	private static final Map<String, String> NAMES = new TreeMap<>();

	private Recipes() {
	}

	/** What a name is looked up by: chat, menus and the recipe lists don't agree on case, pet levels or the ™. */
	static String key(String name) {
		return name.replaceAll("§.", "").replaceFirst("^\\s*\\[Lvl \\d+]\\s*", "").replace("™", "").strip().toLowerCase(Locale.ROOT);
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
			add(new Recipe(new Part(p[0], Integer.parseInt(p[1])), cells, null, null, ""));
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

	private static Part part(String cell) {
		Matcher m = PART.matcher(cell.strip());
		return m.matches() ? new Part(m.group(2), Integer.parseInt(m.group(1))) : null;
	}

	private static void add(Recipe r) {
		all.add(r);
		MAKING.computeIfAbsent(key(r.result().name()), k -> new ArrayList<>()).add(r);
		NAMES.putIfAbsent(key(r.result().name()), r.result().name());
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
