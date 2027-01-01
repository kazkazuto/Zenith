package dev.zenith.feature;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.feature.price.CacheProfit;
import dev.zenith.feature.price.SlayerProfit;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Brings the drop stats of Dragsim Utils (Endsight) over: its saved slayer, boss and cache totals, read from
 * config/dragsimutils (or config/endsight), added to Zenith's trackers once, and kept as a ledger for /z drops.
 */
public final class DsuImport {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Pattern PET = Pattern.compile("^\\[Lvl \\d+] (.+?) \\([A-Za-z ]+\\)$");

	/** One boss in the ledger: kills and each drop's count. */
	public static final class Boss {
		public int kills;
		public Map<String, Integer> drops = new LinkedHashMap<>();
	}

	private DsuImport() {
	}

	private static Path ledgerFile() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("boss-drops.json");
	}

	private static Path folder() {
		Path config = FabricLoader.getInstance().getConfigDir();
		for (String name : new String[]{"dragsimutils", "endsight"}) {
			Path dir = config.resolve(name);
			if (Files.exists(dir.resolve("boss-drops.txt")) || Files.exists(dir.resolve("cache-tracker.json"))) return dir;
		}
		return null;
	}

	/** A hint, once, when there are totals to bring over. */
	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			Config c = Config.get();
			if (c.dsuImported || c.dsuHinted || mc.player == null || mc.screen != null || folder() == null) return;
			c.dsuHinted = true;
			Config.save();
			dev.zenith.core.Say.say("§7Found your Dragsim Utils drop stats. Type §f/z importdrops §7to bring your slayer, boss and cache totals into Zenith.");
		});
	}

	private static String clean(String item) {
		var m = PET.matcher(item);
		return m.matches() ? m.group(1) : item;
	}

	/** Reads the totals and adds them, once. Returns what to tell the player. */
	public static String run() {
		Config c = Config.get();
		if (c.dsuImported) return "§7Your Dragsim Utils totals are already in. Importing again would count them twice.";
		Path dir = folder();
		if (dir == null) return "§cNo Dragsim Utils or Endsight folder with drop stats was found in the config folder.";
		// The totals as they were, in case the import needs undoing.
		for (String name : new String[]{"slayer.json", "caches.json"}) {
			try {
				Path mine = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve(name);
				if (Files.exists(mine)) Files.copy(mine, mine.resolveSibling(name + ".before-import"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
		}
		Map<String, Boss> bosses = new LinkedHashMap<>();
		Map<String, long[]> costs = new LinkedHashMap<>();
		try {
			Path file = dir.resolve("boss-drops.txt");
			if (Files.exists(file)) {
				for (String line : Files.readAllLines(file)) {
					if (line.isBlank() || line.startsWith("#")) continue;
					String[] p = line.split("\t");
					try {
						switch (p[0]) {
							case "kill" -> bosses.computeIfAbsent(p[1], k -> new Boss()).kills += Integer.parseInt(p[2].trim());
							case "drop" -> bosses.computeIfAbsent(p[1], k -> new Boss()).drops.merge(clean(p[2]), Integer.parseInt(p[3].trim()), Integer::sum);
							case "cost" -> {
								long[] cost = costs.computeIfAbsent(p[1], k -> new long[3]);
								cost[0] = Long.parseLong(p[2].trim());
								cost[1] = Long.parseLong(p[3].trim());
							}
							case "time" -> costs.computeIfAbsent(p[1], k -> new long[3])[2] = Long.parseLong(p[2].trim());
							default -> {
							}
						}
					} catch (RuntimeException ignored) {
						// A line in a shape this doesn't know: skip it, keep the rest.
					}
				}
			}
			int slayers = 0;
			SlayerProfit slayer = feature(SlayerProfit.class);
			for (var e : bosses.entrySet()) {
				String name = e.getKey().toLowerCase(Locale.ROOT);
				String target = name.startsWith("revenant") ? "Revenant" : name.startsWith("voidgloom") || name.startsWith("enderman") ? "Voidgloom" : name.startsWith("riftborn") ? "Voidbound" : name.startsWith("sven") || name.startsWith("wolf") ? "Sven" : null;
				if (target == null || slayer == null) continue;
				long[] cost = costs.getOrDefault(e.getKey(), new long[3]);
				slayer.importTotals(target, e.getValue().kills, (int) cost[0], cost[1], cost[2], e.getValue().drops);
				slayers++;
			}
			int caches = 0;
			Path cacheFile = dir.resolve("cache-tracker.json");
			CacheProfit cache = feature(CacheProfit.class);
			if (Files.exists(cacheFile) && cache != null) {
				JsonObject o = GSON.fromJson(Files.readString(cacheFile), JsonObject.class);
				Map<String, Integer> drops = new LinkedHashMap<>();
				if (o.has("drops")) o.getAsJsonObject("drops").entrySet().forEach(d -> drops.merge(clean(d.getKey()), d.getValue().getAsInt(), Integer::sum));
				caches = o.has("opened") ? o.get("opened").getAsInt() : 0;
				cache.importTotals(caches, drops);
			}
			Files.createDirectories(ledgerFile().getParent());
			Files.writeString(ledgerFile(), GSON.toJson(bosses));
			c.dsuImported = true;
			Config.save();
			return "§aBrought over §f" + slayers + " §aslayer totals, §f" + caches + " §acaches and §f" + bosses.size() + " §abosses. Type §f/z drops §ato see them.";
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Could not import the Dragsim Utils totals", e);
			return "§cCouldn't read the Dragsim Utils files: " + e.getMessage();
		}
	}

	@SuppressWarnings("unchecked")
	private static <T extends dev.zenith.core.Feature> T feature(Class<T> type) {
		for (var f : dev.zenith.core.Features.all()) if (type.isInstance(f)) return (T) f;
		return null;
	}

	private static Map<String, Boss> ledger() {
		try {
			if (!Files.exists(ledgerFile())) return Map.of();
			Map<String, Boss> out = new LinkedHashMap<>();
			GSON.fromJson(Files.readString(ledgerFile()), JsonObject.class).entrySet().forEach(e -> out.put(e.getKey(), GSON.fromJson(e.getValue(), Boss.class)));
			return out;
		} catch (IOException | RuntimeException e) {
			return Map.of();
		}
	}

	public static java.util.List<String> bossNames() {
		return new java.util.ArrayList<>(ledger().keySet());
	}

	/** /z drops: every boss with its kills; /z drops <boss>: its drops with counts and odds. */
	public static void show(String which) {
		Map<String, Boss> all = ledger();
		if (all.isEmpty()) {
			dev.zenith.core.Say.say("§7No drop stats yet. §f/z importdrops §7brings in your Dragsim Utils totals.");
			return;
		}
		if (which == null || which.isBlank()) {
			dev.zenith.core.Say.say("§7Drop stats, all time. §f/z drops <boss> §7shows one:");
			all.forEach((name, b) -> {
				if (b.kills > 0 || !b.drops.isEmpty()) dev.zenith.core.Say.say("§f" + name + " §8· §7" + b.kills + " kills §8· §7" + b.drops.size() + " drops");
			});
			return;
		}
		Map.Entry<String, Boss> hit = null;
		for (var e : all.entrySet()) if (e.getKey().equalsIgnoreCase(which.trim())) hit = e;
		if (hit == null) for (var e : all.entrySet()) if (e.getKey().toLowerCase(Locale.ROOT).startsWith(which.trim().toLowerCase(Locale.ROOT))) hit = e;
		if (hit == null) {
			dev.zenith.core.Say.say("§cNo boss called §f" + which.trim() + "§c. §7Try §f/z drops §7for the list.");
			return;
		}
		Boss b = hit.getValue();
		dev.zenith.core.Say.say("§d" + hit.getKey() + " §8· §f" + b.kills + " §7kills");
		b.drops.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).forEach(d ->
				dev.zenith.core.Say.say("§7" + d.getKey() + " §8· §f" + d.getValue() + (b.kills > 0 && d.getValue() > 0 ? " §8· §71 in " + Math.max(1, Math.round(b.kills / (double) d.getValue())) : "")));
	}
}
