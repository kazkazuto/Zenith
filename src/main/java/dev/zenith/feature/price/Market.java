package dev.zenith.feature.price;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.zenith.Zenith;
import dev.zenith.profile.Http;
import dev.zenith.profile.ItemData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Market {
   private static final long SNAPSHOT_EVERY = 180000L;
   private static final long HISTORY_EVERY = 600000L;
   private static final Map<String, Market.History> HISTORY = new ConcurrentHashMap<>();
   private static final String EVER = "#ever";
   private static final String MONTH = "#month";
   private static final Set<String> FETCHING = ConcurrentHashMap.newKeySet();
   private static final Map<String, String> HEADS = new ConcurrentHashMap<>();
   private static volatile Map<String, Market.Orders> bazaar = Map.of();
   private static volatile Map<String, Long> listed = Map.of();
   /** What bazaar items really changed hands for in the last day, from DSM (dsmnet.xyz). Empty when it can't be reached. */
   private static volatile Map<String, Market.Trades> trades = Map.of();
   private static volatile long tradesAt;
   /** The order book without the orders too small to say anything. */
   private static volatile Map<String, Market.Orders> solid = Map.of();
   private static volatile Map<String, Market.Listing> cheapest = Map.of();
   private static final Map<String, Market.Judged> JUDGED = new ConcurrentHashMap<>();
   private static final long HOUR = 3_600_000L;

   /** What one is worth, where that came from, and whether there is enough behind it to trust. */
   public record Price(double value, String source, boolean sure) {
      public static final Price NONE = new Price(0, "", false);
   }

   record Trades(double bought, double boughtCount, double sold, double soldCount, double last) {
   }

   record Listing(long price, long at, int count) {
   }

   private record Judged(long at, Price price) {
   }

   /** What a bazaar item trades for: sold to buy orders, or bought from sell offers. Null when the bazaar doesn't have it. */
   public static Price trade(String id, boolean buy) {
      Orders best = bazaar(id);
      if (best == null) return null;
      boolean fresh = System.currentTimeMillis() - tradesAt < 30 * 60_000L;
      return trade(solid.getOrDefault(id, best), fresh ? trades.get(id) : null, buy);
   }

   static Price trade(Orders book, Trades t, boolean buy) {
      if (!buy) return t != null && t.soldCount >= 3 ? new Price(t.sold, "Bazaar trades", true) : new Price(book.sell, "Bazaar", t == null);
      double ask = book.buy > 0 ? book.buy : Double.MAX_VALUE;
      if (t != null && t.boughtCount >= 3) return new Price(Math.min(t.bought, ask), "Bazaar trades", true);
      if (t == null) return new Price(book.buy, "Bazaar", true);
      // Nobody has paid what is being asked, so the asking price says nothing.
      return new Price(t.last > 0 ? Math.min(t.last, ask) : book.sell, "Bazaar", false);
   }

   /** What a clean one goes for on the auction house: the cheapest BIN, unless real sales show nobody pays that. Null when none is up. */
   public static Price auction(String id) {
      if (IronmanPrices.on()) return null;
      refresh();
      Listing l = cheapest.get(id);
      if (l == null) return null;
      long now = System.currentTimeMillis();
      Judged before = JUDGED.get(id);
      if (before != null && now - before.at < 5_000L) return before.price;
      History h = null;
      if (l.count == 1 || now - l.at > 24 * HOUR) {
         h = HISTORY.get(id);
         if ((h == null || now - h.fetched > HISTORY_EVERY) && FETCHING.size() < 4) fetch(id, 7);
      }
      Price price = judge(l, h == null ? List.of() : h.with(Upgrades.NONE), now);
      JUDGED.put(id, new Judged(now, price));
      return price;
   }

   /** What one last sold for, for when none is up for sale. 0 when nobody knows, or not yet. */
   public static double last(String id) {
      return id == null || IronmanPrices.on() ? 0 : Dsm.last(id);
   }

   /** Someone asks a thousand times the NPC price, and DSM hasn't seen it sell. */
   static boolean unsold(String id, double price, double npc) {
      if (!NetWorth.odd(price, npc)) return false;
      Dsm.ask(List.of(id));
      Dsm.Price dsm = Dsm.of(id);
      return dsm != null && dsm.volume() <= 0;
   }

   static Price judge(Listing l, List<PriceMath.Sale> sales, long now) {
      if (sales.size() >= PriceMath.ENOUGH) {
         long sold = PriceMath.value(sales, now);
         if (l.price > sold * 1.5 && now - l.at > 24 * HOUR || l.count == 1 && l.price > sold * 2.0) return new Price(sold, "Recent sales", true);
      }
      return new Price(l.price, "Lowest BIN", true);
   }

   /** The best price left once the first {@code skip} items on that side are gone. */
   static double past(JsonElement side, double skip, double best) {
      if (side instanceof JsonArray orders) {
         double seen = 0;
         for (JsonElement e : orders) {
            if (!(e instanceof JsonObject o)) continue;
            seen += number(o, "amount");
            if (seen >= skip && number(o, "price") > 0) return number(o, "price");
         }
      }
      return best;
   }

   private static void readTrades() {
      Http.get("https://dsmnet.xyz/api/v1/bazaar").thenAccept(json -> {
         Map<String, Trades> found = new HashMap<>();
         for (JsonElement e : json.getAsJsonObject().getAsJsonArray("products")) {
            JsonObject p = e.getAsJsonObject();
            JsonObject b = p.get("bought") instanceof JsonObject o ? o : new JsonObject(), s = p.get("sold") instanceof JsonObject o ? o : new JsonObject();
            found.put(p.get("entry").getAsString(), new Trades(number(b, "average"), number(b, "amount"), number(s, "average"), number(s, "amount"), number(p, "price")));
         }
         trades = found;
         tradesAt = System.currentTimeMillis();
      }).exceptionally(e -> {
         Zenith.LOG.debug("Bazaar trades fetch failed: {}", e.getMessage());
         return null;
      });
   }
   private static volatile Map<String, Long> anyBin = Map.of();
   private static volatile Set<String> activeAuctions = Set.of();
   private static volatile long snapshotAt;

   /** Include upgraded copies when looking for an accessory to buy, without changing clean item valuations. */
   public static Long lowestBin(String id) {
      if (IronmanPrices.on()) return null;
      refresh();
      return anyBin.get(id);
   }

   public static boolean onAuction(String id) {
      if (IronmanPrices.on()) return false;
      refresh();
      return activeAuctions.contains(id);
   }

   private static volatile boolean ready;
   private static volatile List<String> names = List.of();

   private Market() {
   }

   public static Market.Orders bazaar(String id) {
      if (IronmanPrices.on()) {
         return null;
      } else {
         refresh();
         return bazaar.get(id);
      }
   }

   public static Long listed(String id) {
      if (IronmanPrices.on()) {
         return null;
      } else {
         refresh();
         return listed.get(id);
      }
   }

   static String head(String id) {
      return HEADS.get(id);
   }

   static boolean ready() {
      return ready;
   }

   static List<String> names() {
      refresh();
      return names;
   }

   private static String readable(String id) {
      StringBuilder name = new StringBuilder();

      for (String word : id.toLowerCase(Locale.ROOT).split("[_ :]+")) {
         if (!word.isEmpty()) {
            boolean small = !name.isEmpty() && (word.equals("of") || word.equals("the"));
            if (!name.isEmpty()) {
               name.append(' ');
            }

            name.append(small ? word : Character.toUpperCase(word.charAt(0)) + word.substring(1));
         }
      }

      return name.toString();
   }

   private static List<String> named(JsonObject all, Set<String> traded) {
      Map<String, String> known = new HashMap<>();

      for (String list : new String[]{"auctions", "sales"}) {
         JsonElement var8 = all.get(list);
         if (var8 instanceof JsonArray) {
            for (JsonElement e : (JsonArray)var8) {
               if (e.getAsJsonObject().get("item") instanceof JsonObject item
                  && item.get("item_data") instanceof JsonObject data
                  && data.has("item_name")
                  && Market.Upgrades.of(item).equals(Market.Upgrades.NONE)
                  && (!data.has("reforge") || data.get("reforge").getAsString().isEmpty())) {
                  known.put(item.get("entry").getAsString(), data.get("item_name").getAsString().replaceAll("§.", ""));
               }
            }
         }
      }

      Set<String> ids = new HashSet<>(traded);
      JsonElement var15 = all.get("items");
      if (var15 instanceof JsonArray) {
         for (JsonElement ex : (JsonArray)var15) {
            ids.add(ex.getAsString());
         }
      }

      return ids.stream().map(id -> known.getOrDefault(id, readable(id))).distinct().sorted().toList();
   }

   static Market.History history(String id) {
      if (IronmanPrices.on()) {
         return null;
      } else {
         Market.History h = HISTORY.get(id);
         if (h == null || System.currentTimeMillis() - h.fetched > 600000L) {
            fetch(id, 7);
         }

         return h;
      }
   }

   /** A month of sales, the measure of an inflated price. Null until it has arrived. */
   static Market.History month(String id) {
      if (IronmanPrices.on()) {
         return null;
      }

      Market.History h = HISTORY.get(id + MONTH);
      if ((h == null || System.currentTimeMillis() - h.fetched > HISTORY_EVERY) && FETCHING.size() < 4) {
         fetch(id, -30);
      }

      return h;
   }

   static Market.History everSold(String id) {
      if (IronmanPrices.on()) {
         return null;
      } else {
         Market.History h = HISTORY.get(id + "#ever");
         if (h == null || System.currentTimeMillis() - h.fetched > 600000L) {
            fetch(id, 0);
         }

         return h;
      }
   }

   static double soldFor(String id) {
      if (IronmanPrices.on()) {
         return 0.0;
      } else {
         Market.History h = HISTORY.get(id);
         if ((h == null || System.currentTimeMillis() - h.fetched > 600000L) && FETCHING.size() < 4) {
            fetch(id, 7);
         }

         return h == null ? 0.0 : h.weeklyMedian;
      }
   }

   public static double auctionMedian(String id) {
      if (id != null && !id.isBlank()) {
         Market.History h = history(id);
         return h != null && System.currentTimeMillis() - h.fetched <= 600000L ? h.weeklyMedian : 0.0;
      } else {
         return 0.0;
      }
   }

   private static void refresh() {
      if (!IronmanPrices.on()) {
         long now = System.currentTimeMillis();
         if (now - snapshotAt >= 180000L) {
            snapshotAt = now;
            readTrades();
            Http.json("/api/market").thenAccept(json -> {
               JsonObject all = json.getAsJsonObject();
               Map<String, Market.Orders> orders = new ConcurrentHashMap<>(), deep = new HashMap<>();

               for (JsonElement e : all.getAsJsonArray("products")) {
                  JsonObject p = e.getAsJsonObject();
                  orders.put(p.get("id").getAsString(), new Market.Orders(number(p, "best_bid"), number(p, "best_ask")));
                  double skip = Math.clamp(number(p, "traded") / 200, 1, 10);
                  deep.put(p.get("id").getAsString(), new Market.Orders(past(p.get("buys"), skip, number(p, "best_bid")), past(p.get("sells"), skip, number(p, "best_ask"))));
               }

               Map<String, Long> cheapest = new java.util.HashMap<>();
               Map<String, Market.Listing> low = new HashMap<>();
               Map<String, Long> bins = new java.util.HashMap<>();
               Set<String> active = new HashSet<>();
               for (JsonElement e : all.getAsJsonArray("auctions")) {
                  JsonObject a = e.getAsJsonObject();
                  if (!(a.get("item") instanceof JsonObject item) || !(item.get("entry") instanceof JsonPrimitive entry)) continue;
                  String id = entry.getAsString();
                  active.add(id);
                  if (number(a, "bin") <= 0) continue;
                  long price = (long)(number(a, "price") / Math.max(1.0, number(item, "count")));
                  if (price <= 0) continue;
                  bins.merge(id, price, Math::min);
                  if (Upgrades.of(item).equals(Market.Upgrades.NONE)) {
                     cheapest.merge(id, price, Math::min);
                     low.merge(id, new Listing(price, (long)number(a, "created_at"), 1),
                        (x, y) -> new Listing(Math.min(x.price, y.price), y.price < x.price ? y.at : x.at, x.count + 1));
                  }
               }

               activeAuctions = active;
               anyBin = bins;
               Market.cheapest = low;
               solid = deep;
               JUDGED.clear();
               bazaar = orders;
               listed = cheapest;
               ready = true;
               Set<String> traded = new HashSet<>(cheapest.keySet());
               traded.addAll(orders.keySet());
               names = named(all, traded);
            }).exceptionally(e -> {
               Zenith.LOG.debug("Market fetch failed: {}", e.getMessage());
               return null;
            });
         }
      }
   }

   private static void fetch(String id, int days) {
      if (!IronmanPrices.on()) {
         // Below zero: that many days, kept apart from the short history.
         String key = days < 0 ? id + MONTH : days == 0 ? id + "#ever" : id;
         int asked = Math.abs(days);
         if (FETCHING.add(key)) {
            Http.json("/api/market/item/" + Http.encode(id) + "?days=" + asked).whenComplete((json, error) -> {
               List<Market.Sold> sales = new ArrayList<>();

               try {
                  if (error == null) {
                     for (JsonElement e : json.getAsJsonObject().getAsJsonArray("sales")) {
                        JsonObject s = e.getAsJsonObject();
                        if (s.get("item") instanceof JsonObject item) {
                           if (item.get("item_skin") instanceof JsonObject skin && skin.get("value") instanceof JsonPrimitive value) {
                              HEADS.put(id, value.getAsString());
                           }

                           double price = number(s, "unit_price");
                           if (price > 0.0) {
                              sales.add(new Market.Sold(new PriceMath.Sale(price, (long)number(s, "sold_at")), Market.Upgrades.of(item)));
                           }
                        }
                     }
                  }
               } catch (RuntimeException var13) {
                  Zenith.LOG.debug("Unreadable market history for {}: {}", id, var13.getMessage());
               }

               Market.History previous = HISTORY.get(key);
               double median = days == 30 && previous != null ? previous.weeklyMedian : 0.0;
               if (days == 7 && error == null && json instanceof JsonObject data && data.get("stats") instanceof JsonObject stats) {
                  double value = number(stats, "median");
                  if (Double.isFinite(value) && value > 0.0) {
                     median = value;
                  }
               }

               Market.History h = new Market.History(sales, days, System.currentTimeMillis(), median);
               HISTORY.put(key, h);
               FETCHING.remove(key);
               if (error == null && days > 0 && days < 30 && h.with(Market.Upgrades.NONE).size() < 3) {
                  fetch(id, 30);
               }
            });
         }
      }
   }

   private static double number(JsonObject o, String key) {
      if (o.get(key) instanceof JsonPrimitive p) {
         if (p.isBoolean()) {
            return p.getAsBoolean() ? 1.0 : 0.0;
         } else {
            return p.isNumber() ? p.getAsDouble() : 0.0;
         }
      } else {
         return 0.0;
      }
   }

   record History(List<Market.Sold> sales, int days, long fetched, double weeklyMedian) {
      List<PriceMath.Sale> with(Market.Upgrades u) {
         return this.sales.stream().filter(s -> s.upgrades.equals(u)).map(Market.Sold::sale).toList();
      }
   }

   public record Orders(double sell, double buy) {
   }

   record Sold(PriceMath.Sale sale, Market.Upgrades upgrades) {
   }

   record Upgrades(boolean recombobulated, boolean artOfWar, int stars, int potatoBooks, int goldenPotatoBooks) {
      static final Market.Upgrades NONE = new Market.Upgrades(false, false, 0, 0, 0);

      static Market.Upgrades of(JsonObject item) {
         return item.get("item_modifiers") instanceof JsonObject m
            ? new Market.Upgrades(
               ItemData.recombobulated(m),
               Market.number(m, "art_of_war") > 0.0,
               (int)Market.number(m, "star_level"),
               (int)Market.number(m, "hot_potato_books"),
               (int)Market.number(m, "golden_hot_potato_books")
            )
            : NONE;
      }
   }
}
