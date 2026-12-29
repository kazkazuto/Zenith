package dev.zenith.feature.price;

import com.google.gson.*;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.Chat;
import dev.zenith.core.Text;
import dev.zenith.share.Looks;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/**
 * NPC prices seen in play. Every "You sold 3x Beheaded Horror for 150,000,000 coins!" says what one is worth right now.
 * Players who choose to share add theirs to a common list, where a price counts once two different players have seen it.
 */
public final class NpcBook {
	private static final Pattern SOLD = Pattern.compile("^You sold ([\\d,]+)x (.+) for ([\\d,]+) coins!$");
	private static final String SERVER = "https://zenith-party.limmyxo1.workers.dev/npc";
	private static final long EVERY = 30 * 60_000L, AGAIN = 7 * 86_400_000L;
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
	private static final ScheduledExecutorService WORK = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("Zenith NPC prices").factory());

	record Seen(long price, long at) {
	}

	private static final Map<String, Seen> MINE = new ConcurrentHashMap<>();
	private static volatile Map<String, Seen> shared = Map.of();
	/** What was sent, and when, so the same price isn't sent again for a week. Only used on the worker thread. */
	private static final Map<String, Seen> SENT = new HashMap<>();
	private static final Map<String, Long> WAITING = new ConcurrentHashMap<>();
	private static volatile long fetchedAt;
	private static volatile boolean saving;

	private NpcBook() {
	}

	public static void init() {
		WORK.execute(NpcBook::load);
		Chat.listen(line -> {
			var sale = read(line.text());
			if (sale != null) learn(sale.getKey(), sale.getValue(), System.currentTimeMillis());
		});
	}

	/** The item and what one went for, from the server's own line; null for anything else, another player's words included. */
	static Map.Entry<String, Long> read(String line) {
		var m = SOLD.matcher(Text.plain(line).strip());
		if (!m.matches()) return null;
		try {
			long count = Long.parseLong(m.group(1).replace(",", "")), coins = Long.parseLong(m.group(3).replace(",", ""));
			String item = Text.itemKey(m.group(2));
			// A pet's price goes by its level, so one says nothing about the next.
			if (count < 1 || coins < count || coins % count != 0 || item.startsWith("[") || !item.matches("[a-z0-9' .\\-()&:!+]{2,50}")) return null;
			return Map.entry(item, coins / count);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static void learn(String item, long each, long at) {
		MINE.put(item, new Seen(each, at));
		if (!saving) {
			saving = true;
			WORK.schedule(NpcBook::save, 10, TimeUnit.SECONDS);
		}
		if (ItemPrices.sharesNpc()) {
			if (WAITING.isEmpty()) WORK.schedule(NpcBook::send, 20, TimeUnit.SECONDS);
			WAITING.put(item, each);
		} else if (!Config.get().npcShareAsked) {
			Config.get().npcShareAsked = true;
			Config.save();
			Chat.local(Component.literal("§b[Zenith] §7Zenith learns NPC prices when you sell. To help keep them right for everyone, turn on §fShare NPC prices §7in Item Prices."));
		}
	}

	/** The newest price seen since {@code since}: your own sale, or one two other players agree on. -1 without one. */
	static long of(String item, long since) {
		Seen mine = MINE.get(item), all = shared.get(item);
		long now = System.currentTimeMillis();
		if (now - fetchedAt > EVERY) {
			fetchedAt = now;
			WORK.execute(NpcBook::fetch);
		}
		return newest(mine, all, since);
	}

	static long newest(Seen mine, Seen all, long since) {
		Seen best = mine == null || all != null && all.at > mine.at ? all : mine;
		return best == null || best.at < since ? -1 : best.price;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith/npc-prices.json");
	}

	private static Map<String, Seen> parse(JsonObject all) {
		Map<String, Seen> out = new HashMap<>();
		for (var e : all.entrySet()) try {
			JsonObject o = e.getValue().getAsJsonObject();
			long price = o.get("price").getAsLong(), at = o.get("at").getAsLong();
			if (price > 0 && price < 1_000_000_000_000L) out.put(e.getKey(), new Seen(price, Math.min(at, System.currentTimeMillis())));
		} catch (RuntimeException ignored) {
			// One odd entry drops that entry only.
		}
		return out;
	}

	private static void load() {
		try {
			if (Files.isRegularFile(file())) parse(JsonParser.parseString(Files.readString(file())).getAsJsonObject()).forEach(MINE::putIfAbsent);
		} catch (Exception e) {
			Zenith.LOG.warn("Saved NPC prices were damaged, so they start over", e);
		}
	}

	private static void save() {
		saving = false;
		JsonObject all = new JsonObject();
		new TreeMap<>(MINE).forEach((item, seen) -> {
			JsonObject o = new JsonObject();
			o.addProperty("price", seen.price);
			o.addProperty("at", seen.at);
			all.add(item, o);
		});
		try {
			Files.createDirectories(file().getParent());
			Path temp = file().resolveSibling("npc-prices.json.tmp");
			Files.writeString(temp, all.toString());
			Files.move(temp, file(), StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save NPC prices", e);
		}
	}

	private static void fetch() {
		try {
			var got = HTTP.send(HttpRequest.newBuilder(URI.create(SERVER)).timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString());
			if (got.statusCode() == 200) shared = parse(JsonParser.parseString(got.body()).getAsJsonObject());
		} catch (Exception e) {
			Zenith.LOG.debug("No shared NPC prices: {}", e.getMessage());
		}
	}

	private static void send() {
		Map<String, Long> batch = new TreeMap<>(WAITING);
		WAITING.clear();
		long now = System.currentTimeMillis();
		batch.entrySet().removeIf(e -> SENT.get(e.getKey()) != null && SENT.get(e.getKey()).price == e.getValue() && now - SENT.get(e.getKey()).at < AGAIN);
		if (batch.isEmpty() || !ItemPrices.sharesNpc()) return;
		JsonObject prices = new JsonObject(), body = new JsonObject();
		batch.entrySet().stream().limit(40).forEach(e -> prices.addProperty(e.getKey(), e.getValue()));
		body.add("prices", prices);
		try {
			var got = HTTP.send(HttpRequest.newBuilder(URI.create(SERVER)).timeout(Duration.ofSeconds(15)).header("authorization", "Bearer " + Looks.session()).header("content-type", "application/json")
					.POST(HttpRequest.BodyPublishers.ofString(body.toString())).build(), HttpResponse.BodyHandlers.ofString());
			if (got.statusCode() == 401) Looks.expired();
			if (got.statusCode() == 200) batch.forEach((item, each) -> SENT.put(item, new Seen(each, now)));
		} catch (Exception e) {
			Zenith.LOG.debug("NPC prices weren't shared: {}", e.getMessage());
		}
	}
}
