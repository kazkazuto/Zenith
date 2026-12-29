package dev.zenith.feature.price;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import dev.zenith.Zenith;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class CosmeticPrices {
   private static final String FILE = "/assets/zenith/cosmetic_prices.json";
   private static final int NEWEST = 5;
   private static final String[][] APPLIED = new String[][]{
      {"item_skin_applied", "skinId"}, {"item_skin", "skinId"}, {"item_dye", "dyeId"}, {"pet_data", "skinOverride"}
   };
   private static final Map<String, Double> KNOWN = read();
   /** Prices that stand whatever the market says. */
   private static final Map<String, Double> SET = Map.of("true_warden", 6.0E10);

   private CosmeticPrices() {
   }

   private static Map<String, Double> read() {
      Map<String, Double> out = new HashMap<>();

      try (InputStream in = CosmeticPrices.class.getResourceAsStream("/assets/zenith/cosmetic_prices.json")) {
         JsonObject prices = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();

         for (String id : prices.keySet()) {
            out.put(id, prices.get(id).getAsDouble());
         }
      } catch (RuntimeException | IOException var7) {
         Zenith.LOG.error("Cosmetic prices could not be read", var7);
      }

      return out;
   }

   public static boolean known(String id) {
      return KNOWN.containsKey(id.toLowerCase(Locale.ROOT));
   }

   public static double of(String id) {
      String key = id.toLowerCase(Locale.ROOT);
      if (KNOWN.containsKey(key) && !IronmanPrices.on()) {
         if (SET.containsKey(key)) return SET.get(key);
         Dsm.ask(KNOWN.keySet());
         Dsm.Price dsm = Dsm.of(key);
         if (dsm != null && dsm.value() > 0) return dsm.value();
         Market.History sold = Market.everSold(key);
         return value(sold == null ? List.of() : sold.sales().stream().map(Market.Sold::sale).toList(), KNOWN.get(key), Market.listed(key));
      } else {
         return 0.0;
      }
   }

   /** Any cosmetic or other item a player's networth needs, once DSM has been asked. */
   public static double any(String id) {
      String key = id.toLowerCase(Locale.ROOT);
      if (SET.containsKey(key)) return SET.get(key);
      Dsm.Price dsm = Dsm.of(key);
      return dsm != null && dsm.value() > 0 ? dsm.value() : KNOWN.getOrDefault(key, 0.0);
   }

   static double value(List<PriceMath.Sale> sales, double recorded, Long asking) {
      double[] newest = sales.stream()
         .sorted(Comparator.comparingLong(PriceMath.Sale::at).reversed())
         .limit(5L)
         .mapToDouble(PriceMath.Sale::price)
         .sorted()
         .toArray();
      int half = newest.length / 2;
      double sold = newest.length == 0 ? recorded : (newest.length % 2 == 1 ? newest[half] : (newest[half - 1] + newest[half]) / 2.0);
      if (asking != null && asking > 0L) {
         return sold > 0.0 ? Math.min(sold, (double)asking.longValue()) : asking.longValue();
      } else {
         return sold;
      }
   }

   static List<String> on(JsonObject item) {
      List<String> out = new ArrayList<>();
      if (item.get("extra") instanceof JsonObject extra) {
         for (String[] place : APPLIED) {
            if (extra.get(place[0]) instanceof JsonObject holder
               && holder.get(place[1]) instanceof JsonPrimitive id
               && known(id.getAsString())
               && !out.contains(id.getAsString())) {
               out.add(id.getAsString());
            }
         }

         return out;
      } else {
         return out;
      }
   }
}
