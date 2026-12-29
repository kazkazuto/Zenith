package dev.zenith.feature.item;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Zenith;
import dev.zenith.core.Text;
import dev.zenith.feature.price.DropTable;
import dev.zenith.feature.price.Market;
import dev.zenith.feature.recipe.Recipes;
import dev.zenith.feature.recipe.Recipes.Part;
import dev.zenith.feature.recipe.Recipes.Recipe;
import dev.zenith.profile.Catalog;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

/** The catalog is incomplete. Keep NPC discoveries separate from bag ownership. */
final class AccessoryBook {
	static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("zenith");
	static final Path NOTES = DIR.resolve("accessory-sources.tsv");
	private static final Path SCAN = DIR.resolve("accessory-scan.json");
	private static final Pattern STARS = Pattern.compile("[✪➊➋➌➍➎]+");
	private static final Pattern FEE = Pattern.compile("([0-9,]+) coins", Pattern.CASE_INSENSITIVE);
	private static final List<String> TIERS = List.of("talisman", "ring", "artifact", "relic");
	private final Map<String, String> names = new TreeMap<>(), ids = new HashMap<>(), sources = new HashMap<>();
	private final Map<String, String> directions = new HashMap<>();
	private final Set<String> dungeon = new HashSet<>();
	static final String DUNGEON_NOTE = "Dungeons are closed. Only existing copies are available through player trades or the Auction House.";
	private final Map<String, Recipe> recipes = new HashMap<>();
	private record Found(String name, String id, String source, Recipe recipe) {}
	private final Map<String, Found> seen = new LinkedHashMap<>();
	private final Map<String, Map<String, Long>> raw = new HashMap<>();
	private List<String> catalog;
	int revision;

	static String key(String name) {
		return STARS.matcher(name.replace('’', '\'').replace("™", "")).replaceAll("").strip().toLowerCase(Locale.ROOT);
	}

	void load() {
		try (var in = AccessoryBook.class.getResourceAsStream("/assets/zenith/accessories.tsv")) {
			if (in != null) for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
				if (line.isBlank() || line.startsWith("#")) continue;
				String[] p = line.split("\t");
				register(p[0], p.length > 1 ? p[1] : "");
				if (p.length > 2) directions.put(key(p[0]), p[2]);
				if (p.length > 3 && p[3].equals("Dungeon")) dungeon.add(key(p[0]));
			}
		} catch (IOException e) { Zenith.LOG.warn("Could not read the accessory list", e); }
		Map<String, Set<String>> mobs = new HashMap<>();
		DropTable.all().forEach((path, items) -> {
			for (String item : items) mobs.computeIfAbsent(key(item), k -> new LinkedHashSet<>()).add(path.substring(path.lastIndexOf('|') + 1));
		});
		mobs.forEach((k, list) -> sources.putIfAbsent(k, "Drops from " + String.join(", ", list)));
		try {
			if (Files.exists(SCAN)) {
				List<Found> saved = new Gson().fromJson(Files.readString(SCAN), new TypeToken<List<Found>>() {}.getType());
				if (saved != null) for (Found f : saved) remember(f.name, f.id, f.source, f.recipe);
			}
		} catch (IOException | RuntimeException e) { Zenith.LOG.warn("Could not read the accessory scan", e); }
		readOverrides();
		sync();
	}

	private void register(String name, String id) {
		String k = key(name);
		if (names.putIfAbsent(k, name) == null) {
			raw.clear();
			var ways = Recipes.making(name, true);
			if (!ways.isEmpty()) recipes.put(k, ways.getFirst());
			revision++;
		}
		if (!id.isBlank()) ids.put(k, id);
	}

	void sync() {
		var current = Catalog.accessories();
		if (catalog == current) return;
		catalog = current;
		for (String id : current) {
			var item = Catalog.item(id);
			if (item != null && !item.name().isBlank()) register(item.name(), id);
		}
		revision++;
	}

	boolean remember(String name, String id, String source, Recipe recipe) {
		String k = key(name);
		if (k.isBlank() || k.length() > 90) return false;
		Found old = seen.get(k);
		if (old != null) {
			if (id.isBlank()) id = old.id;
			if (source.isBlank()) source = old.source;
			if (recipe == null) recipe = old.recipe;
		}
		Found f = new Found(name, id, source, recipe);
		if (f.equals(old)) return false;
		seen.put(k, f);
		register(name, id);
		if (!source.isBlank()) sources.put(k, source);
		if (recipe != null) {
			recipes.put(k, recipe);
			raw.clear();
		}
		revision++;
		return true;
	}

	void saveScan() {
		try {
			Files.createDirectories(DIR);
			Files.writeString(SCAN, new Gson().toJson(seen.values()));
		} catch (IOException e) { Zenith.LOG.warn("Could not save the accessory scan", e); }
	}

	// Honor existing local overrides without creating a worksheet or prompting in the GUI.
	private void readOverrides() {
		if (!Files.exists(NOTES)) return;
		try {
			for (String line : Files.readAllLines(NOTES)) {
				String[] parts = line.split("\t",2);
				if (!line.startsWith("#") && parts.length == 2 && !parts[1].isBlank()
						&& !parts[1].strip().matches("(?i)other|unknown|n/a"))
					directions.put(key(parts[0]),parts[1].strip());
			}
		} catch (IOException e) { Zenith.LOG.warn("Could not read accessory overrides",e); }
	}

	String name(String shown) {
		String k = key(shown);
		while (!k.isEmpty()) {
			String name = names.get(k);
			if (name != null) return name;
			int space = k.indexOf(' ');
			if (space < 0) break;
			k = k.substring(space + 1);
		}
		return null;
	}

	boolean dungeon(String name) { return dungeon.contains(key(name)); }
	String source(String name) { return directions.getOrDefault(key(name), sources.getOrDefault(key(name), "")); }
	private final Set<String> checked = new HashSet<>();
	Recipe recipe(String name) {
		String k = key(name);
		if (!recipes.containsKey(k) && checked.add(k)) {
			var ways = Recipes.making(name, true);
			if (!ways.isEmpty()) recipes.put(k,ways.getFirst());
		}
		return recipes.get(k);
	}
	String id(String name) {
		String k = key(name), id = ids.get(k);
		if (id == null) {
			id = Catalog.id(name);
			if (id == null || Catalog.item(id) == null || !key(Catalog.item(id).name()).equals(k)) id = k.replace("'", "").replaceAll("[^a-z0-9]+", "_");
		}
		return id.startsWith("~") ? id.substring(1) : id;
	}

	static Map<String, Long> needs(Recipe recipe) {
		Map<String, Long> result = new LinkedHashMap<>();
		for (Part part : recipe.parts()) if (part != null) result.merge(part.name(), (long)part.count(), Long::sum);
		return result;
	}

	/** Include previous tiers even if the catalog omitted the intermediate upgrade recipe. */
	private Set<String> parents(String name) {
		Set<String> parents = new HashSet<>();
		var r = recipe(name);
		if (r != null) for (String part : needs(r).keySet()) {
			String parent = names.get(key(part));
			if (parent != null && !parent.equals(name)) parents.add(parent);
		}
		String k = key(name);
		int split = k.lastIndexOf(' ') + 1;
		int tier = TIERS.indexOf(k.substring(split));
		for (int i = tier - 1; i >= 0; i--) {
			String lower = names.get(k.substring(0, split) + TIERS.get(i));
			if (lower != null) { parents.add(lower); break; }
		}
		return parents;
	}

	List<String> missing(Set<String> have, boolean next, boolean includeOther, Set<String> scannedMissing) {
		Set<String> owned = new HashSet<>();
		for (String shown : have) {
			String name = name(shown);
			if (name != null) owned.add(name);
		}
		Deque<String> queue = new ArrayDeque<>(owned);
		while (!queue.isEmpty()) for (String part : parents(queue.pop())) if (owned.add(part)) queue.add(part);
		List<String> out = new ArrayList<>();
		for (String name : names.values()) {
			if (scannedMissing != null && !scannedMissing.contains(name)) continue;
			if (owned.contains(name) || !includeOther && recipe(name) == null) continue;
			if (next && parents(name).stream().anyMatch(p -> !owned.contains(p) && (scannedMissing == null || scannedMissing.contains(p)) && (includeOther || recipe(p) != null))) continue;
			out.add(name);
		}
		return out;
	}

	// One complete craft from raw materials, including the cost of intermediate forge steps.
	Map<String, Long> materials(String name) {
		return raw.computeIfAbsent(key(name), k -> {
			Map<String, Long> out = new LinkedHashMap<>();
			expand(recipe(name), 1, new HashSet<>(), out);
			return out;
		});
	}

	private void expand(Recipe recipe, long crafts, Set<String> path, Map<String, Long> out) {
		String self = key(recipe.result().name());
		path.add(self);
		var fee = FEE.matcher(recipe.requirement());
		if (fee.find()) out.merge("Forge fee", Long.parseLong(fee.group(1).replace(",", "")) * crafts, Long::sum);
		for (var entry : needs(recipe).entrySet()) {
			String name = entry.getKey();
			long count = entry.getValue() * crafts;
			Recipe nested = recipe(name);
			if (nested == null || path.size() >= 16 || path.contains(key(name))) out.merge(name, count, Long::sum);
			else expand(nested, (count - 1) / nested.result().count() + 1, path, out);
		}
		path.remove(self);
	}

	record Quote(double cost, int unknown, Long bin, boolean listed) {}
	/** @param sold nobody sells one right now, so this is what it last went for */
	record Offer(String market, double each, boolean listed, boolean sold) {
		String price(long count) {
			if (each <= 0) return listed ? "AH · Bids only" : "No known price";
			return (sold ? "Sold" : market) + " " + Text.compact(each*count);
		}
	}

	Offer offer(String name) {
		if (name.equals("Forge fee")) return new Offer("Fee",1,false,false);
		String id = id(name);
		var bz = Market.bazaar(id);
		Long bin = Market.lowestBin(id);
		boolean listed = bin != null || Market.onAuction(id);
		if (bz != null && bz.buy() > 0 && (bin == null || bz.buy() <= bin)) return new Offer("BZ",bz.buy(),listed,false);
		if (bin != null) return new Offer("AH",bin,listed,false);
		double last = Market.last(id);
		return new Offer("AH",last,listed,last > 0);
	}

	Quote quote(String name) {
		String id = id(name);
		double cost = 0;
		int unknown = 0;
		if (recipe(name) != null) for (var part : materials(name).entrySet()) {
			double unit = offer(part.getKey()).each();
			if (unit <= 0) unknown++;
			else cost += unit * part.getValue();
		}
		return new Quote(cost, unknown, Market.lowestBin(id), Market.onAuction(id));
	}
}
