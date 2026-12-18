package dev.zenith.feature.price;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.zenith.profile.Http;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DragSim's public market data, fetched off the game thread and kept in memory: the bazaar's orders and the auction
 * listings in one go, and an item's sales when it is first looked at. Only the item's id is sent.
 */
public final class Market {
	/** What an item has had done to it, which changes what it sells for. */
	record Upgrades(boolean recombobulated, boolean artOfWar, int stars, int potatoBooks, int goldenPotatoBooks) {
		static final Upgrades NONE = new Upgrades(false, false, 0, 0, 0);

		static Upgrades of(JsonObject item) {
			if (!(item.get("item_modifiers") instanceof JsonObject m)) return NONE;
			return new Upgrades(number(m, "recombobulated") > 0, number(m, "art_of_war") > 0, (int) number(m, "star_level"),
					(int) number(m, "hot_potato_books"), (int) number(m, "golden_hot_potato_books"));
		}
	}

	record Sold(PriceMath.Sale sale, Upgrades upgrades) {
	}

	/** An item's sales over {@code days}; {@code fetched} is when this was asked for. */
	record History(List<Sold> sales, int days, long fetched, double weeklyMedian) {
		List<PriceMath.Sale> with(Upgrades u) {
			return sales.stream().filter(s -> s.upgrades.equals(u)).map(Sold::sale).toList();
		}
	}

	/** What one sells for to a buy order, and costs from a sell offer; 0 where there's none. */
	public record Orders(double sell, double buy) {
	}

	private static final long SNAPSHOT_EVERY = 3 * 60_000, HISTORY_EVERY = 10 * 60_000;
	private static final Map<String, History> HISTORY = new ConcurrentHashMap<>();
	private static final Set<String> FETCHING = ConcurrentHashMap.newKeySet();
	/** Head textures by item id, from the sales that carry one. */
	private static final Map<String, String> HEADS = new ConcurrentHashMap<>();
	private static volatile Map<String, Orders> bazaar = Map.of();
	/** The cheapest plain copy of each item on buy-it-now. */
	private static volatile Map<String, Long> listed = Map.of();
	private static volatile long snapshotAt;
	private static volatile boolean ready;
	private static volatile List<String> names = List.of();

	private Market() {
	}

	public static Orders bazaar(String id) {
		if (IronmanPrices.on()) return null;
		refresh();
		return bazaar.get(id);
	}

	/** The lowest buy-it-now for a plain one right now, each; null when nobody is selling one. */
	public static Long listed(String id) {
		if (IronmanPrices.on()) return null;
		refresh();
		return listed.get(id);
	}

	/** The item's head texture as a sale showed it, or null; known once {@link #history} has arrived. */
	static String head(String id) {
		return HEADS.get(id);
	}

	/** Whether the listings have arrived, so "none on sale" can be told from "not looked yet". */
	static boolean ready() {
		return ready;
	}

	/** Every item the market knows, by name, for the auction search's suggestions. */
	static List<String> names() {
		refresh();
		return names;
	}

	/** An id the site gave no name for: ASPECT_OF_THE_END reads Aspect of the End. */
	private static String readable(String id) {
		StringBuilder name = new StringBuilder();
		for (String word : id.toLowerCase(java.util.Locale.ROOT).split("[_ :]+")) {
			if (word.isEmpty()) continue;
			boolean small = !name.isEmpty() && (word.equals("of") || word.equals("the"));
			if (!name.isEmpty()) name.append(' ');
			name.append(small ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1));
		}
		return name.toString();
	}

	/** The market's item ids, named as its listings and sales name them. */
	private static List<String> named(JsonObject all, Set<String> traded) {
		Map<String, String> known = new java.util.HashMap<>();
		for (String list : new String[]{"auctions", "sales"})
			if (all.get(list) instanceof com.google.gson.JsonArray entries)
				for (JsonElement e : entries) {
					if (!(e.getAsJsonObject().get("item") instanceof JsonObject item) || !(item.get("item_data") instanceof JsonObject data)) continue;
					// A reforged or starred copy's name isn't what you search for.
					if (data.has("item_name") && Upgrades.of(item).equals(Upgrades.NONE)
							&& (!data.has("reforge") || data.get("reforge").getAsString().isEmpty()))
						known.put(item.get("entry").getAsString(), data.get("item_name").getAsString().replaceAll("§.", ""));
				}
		Set<String> ids = new java.util.HashSet<>(traded);
		if (all.get("items") instanceof com.google.gson.JsonArray items) for (JsonElement e : items) ids.add(e.getAsString());
		return ids.stream().map(id -> known.getOrDefault(id, readable(id))).distinct().sorted().toList();
	}

	/** The item's sales if they're here yet, asking for them when they're missing or old. */
	static History history(String id) {
		if (IronmanPrices.on()) return null;
		History h = HISTORY.get(id);
		if (h == null || System.currentTimeMillis() - h.fetched > HISTORY_EVERY) fetch(id, 7);
		return h;
	}

	/** The market site's seven-day auction median per item, or zero until a current median is available. */
	public static double auctionMedian(String id) {
		if (id == null || id.isBlank()) return 0;
		History h = history(id);
		return h != null && System.currentTimeMillis() - h.fetched <= HISTORY_EVERY ? h.weeklyMedian : 0;
	}

	private static void refresh() {
		if (IronmanPrices.on()) return;
		long now = System.currentTimeMillis();
		if (now - snapshotAt < SNAPSHOT_EVERY) return;
		snapshotAt = now;
		Http.json("/api/market").thenAccept(json -> {
			JsonObject all = json.getAsJsonObject();
			Map<String, Orders> orders = new ConcurrentHashMap<>();
			for (JsonElement e : all.getAsJsonArray("products")) {
				JsonObject p = e.getAsJsonObject();
				orders.put(p.get("id").getAsString(), new Orders(number(p, "best_bid"), number(p, "best_ask")));
			}
			Map<String, Long> cheapest = new ConcurrentHashMap<>();
			for (JsonElement e : all.getAsJsonArray("auctions")) {
				JsonObject a = e.getAsJsonObject();
				if (number(a, "bin") <= 0 || !(a.get("item") instanceof JsonObject item) || !Upgrades.of(item).equals(Upgrades.NONE)) continue;
				long price = (long) (number(a, "price") / Math.max(1, number(item, "count")));
				if (price > 0) cheapest.merge(item.get("entry").getAsString(), price, Math::min);
			}
			bazaar = orders;
			listed = cheapest;
			ready = true;
			Set<String> traded = new java.util.HashSet<>(cheapest.keySet());
			traded.addAll(orders.keySet());
			names = named(all, traded);
		}).exceptionally(e -> {
			dev.zenith.Zenith.LOG.debug("Market fetch failed: {}", e.getMessage());
			return null;
		});
	}

	private static void fetch(String id, int days) {
		if (IronmanPrices.on()) return;
		if (!FETCHING.add(id)) return;
		Http.json("/api/market/item/" + Http.encode(id) + "?days=" + days).whenComplete((json, error) -> {
			List<Sold> sales = new ArrayList<>();
			try {
				if (error == null) for (JsonElement e : json.getAsJsonObject().getAsJsonArray("sales")) {
					JsonObject s = e.getAsJsonObject();
					if (!(s.get("item") instanceof JsonObject item)) continue;
					if (item.get("item_skin") instanceof JsonObject skin && skin.get("value") instanceof com.google.gson.JsonPrimitive value)
						HEADS.put(id, value.getAsString());
					double price = number(s, "unit_price");
					if (price > 0) sales.add(new Sold(new PriceMath.Sale(price, (long) number(s, "sold_at")), Upgrades.of(item)));
				}
			} catch (RuntimeException e) {
				dev.zenith.Zenith.LOG.debug("Unreadable market history for {}: {}", id, e.getMessage());
			}
			// An item the site doesn't know is remembered as having no sales, so it isn't asked for every frame.
			// The longer sales list is for low-volume tooltip estimates. Keep the same seven-day
			// market statistic for scene labels regardless of whether that second request finishes.
			History previous = HISTORY.get(id);
			double median = days == 30 && previous != null ? previous.weeklyMedian : 0;
			if (days == 7 && error == null && json instanceof JsonObject data && data.get("stats") instanceof JsonObject stats) {
				double value = number(stats, "median");
				if (Double.isFinite(value) && value > 0) median = value;
			}
			History h = new History(sales, days, System.currentTimeMillis(), median);
			HISTORY.put(id, h);
			FETCHING.remove(id);
			// Rarely sold: look back a month.
			if (error == null && days < 30 && h.with(Upgrades.NONE).size() < PriceMath.ENOUGH) fetch(id, 30);
		});
	}

	private static double number(JsonObject o, String key) {
		if (!(o.get(key) instanceof com.google.gson.JsonPrimitive p)) return 0;
		if (p.isBoolean()) return p.getAsBoolean() ? 1 : 0;
		return p.isNumber() ? p.getAsDouble() : 0;
	}
}
