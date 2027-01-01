package dev.zenith.feature.price;

import dev.zenith.profile.Catalog;
import java.util.List;
import java.util.Locale;

public final class ItemValue {
   /** Nothing is up and nothing sold lately, so this is what it went for before that. */
   private static final String LAST = "Last sale";

   private static final java.util.regex.Pattern RUNE = java.util.regex.Pattern.compile("(?i)^(.+ Rune)(?: [IV]+)?$");

   private ItemValue() {
   }

   public static String id(String item) {
      String pet = PetRarity.id(item);
      if (pet != null) {
         return pet;
      }

      String name = item.equalsIgnoreCase("Porier's Present") ? "Crypt Cache" : item.equalsIgnoreCase("Necron Aegis") ? "Necron's Aegis" : item;
      String id = Catalog.id(name);
      if (id == null && name.equals("Crypt Cache")) {
         id = Catalog.id("Porier's Present");
      }

      // Respelled by the server on 2027-01-01; the catalog may still have either name.
      if (id == null && name.equalsIgnoreCase("Talos Ichur")) {
         id = Catalog.id("Talos Ichor");
      }

      // A rune's market id leaves out its level: "Howl Rune I" is howl_rune.
      if (id == null && RUNE.matcher(name).matches()) {
         id = Catalog.id("◆ " + name);
         if (id == null) id = guess(RUNE.matcher(name).replaceFirst("$1"));
      }

      return id == null ? null : id.toLowerCase(Locale.ROOT);
   }

   public static String name(String id) {
      Catalog.Item item = Catalog.item(id);
      return item == null ? id.replace('_', ' ') : item.name().replaceAll("§.", "");
   }

   public static double npc(String item) {
      long updated = NpcPrices.of(item);
      if (updated > 0L) {
         return (double)updated;
      } else {
         String id = id(item);
         return id == null ? 0.0 : Math.max(0L, Catalog.npcSell(id));
      }
   }

   public static Double craft(String item, boolean buy) {
      if (!IronmanPrices.on() && CraftPrice.blade(id(item))) {
         return CraftPrice.of(item, part -> direct(part, buy), part -> {
            Market.Price price = found(part, buy);
            return price.source().equals("NPC") || price.source().equals(LAST) ? 0.0 : price.value();
         });
      }

      return CraftPrice.of(item, part -> direct(part, buy));
   }

   public static double of(String item, boolean buy) {
      return price(item, buy).value();
   }

   /** Starts reading the prices a wither blade is made of; true when the market hasn't been read yet. */
   public static boolean warm() {
      boolean cold = !IronmanPrices.on() && !Market.ready();
      for (String id : CraftPrice.blades()) blade(id);
      return cold;
   }

   /** What a clean wither blade is worth, by its id. */
   public static double blade(String id) {
      return CraftPrice.blade(craft(name(id), true));
   }

   /** What one is worth and what says so. */
   public static Market.Price price(String item, boolean buy) {
      Market.Price found = unchecked(item, buy);
      String id = id(item);
      if (IronmanPrices.on() || found.value() <= 0 || found.source().equals("Set price") || found.source().equals("NPC")
            || id != null && (Market.bazaar(id) != null || CosmeticPrices.known(id) || CraftPrice.blade(id))) {
         return found;
      }

      // The catalog misses some items; the market still knows them by name.
      if (id == null) {
         id = guess(item);
         if (id.length() < 3) return found;
      }

      double usual = usual(id);
      if (!PriceMath.inflated(found.value(), usual)) {
         return found;
      }

      double npc = npc(item);
      return npc > 0 ? new Market.Price(npc, "NPC, market price inflated", true) : new Market.Price(usual, "Usual sale, market price inflated", false);
   }

   /** What it has really been selling for: the past month, or all time for what rarely sells. */
   private static double usual(String id) {
      Market.History month = Market.month(id);
      if (month == null) {
         return 0;
      }

      double usual = PriceMath.usual(month.with(Market.Upgrades.NONE));
      if (usual > 0) {
         return usual;
      }

      Market.History ever = Market.everSold(id);
      return ever == null ? 0 : PriceMath.usual(ever.with(Market.Upgrades.NONE));
   }

   private static Market.Price unchecked(String item, boolean buy) {
      if (CraftPrice.handle(item)) {
         return new Market.Price(1.0E11, "Set price", true);
      } else if (!IronmanPrices.on() && CraftPrice.egg(item)) {
         return new Market.Price(2.5E10, "Set price", true);
      } else if ("Summoning Eye".equalsIgnoreCase(item)) {
         // Hardly ever traded, so its auctions ask for billions. Everyone sells or places theirs.
         return new Market.Price(npc(item), "NPC", true);
      } else {
         String blade = id(item);
         if (CraftPrice.blade(blade)) {
            return new Market.Price(blade(blade), "Raw craft", true);
         }

         Market.Price direct = found(item, buy);
         if (!IronmanPrices.on() && direct.value() > npc(item) && !direct.source().equals(LAST)) {
            return direct;
         } else {
            Double craft = craft(item, buy);
            return craft != null ? new Market.Price(craft, "Raw craft", true) : direct;
         }
      }
   }

   private static double direct(String item, boolean buy) {
      return found(item, buy).value();
   }

   private static Market.Price least(double value, double npc, String source, boolean sure) {
      return value > npc ? new Market.Price(value, source, sure) : new Market.Price(npc, "NPC", true);
   }

   private static final java.util.regex.Pattern CODES = java.util.regex.Pattern.compile("§.");
   private static final java.util.regex.Pattern OTHERS = java.util.regex.Pattern.compile("[^a-z0-9]+");
   private static final java.util.regex.Pattern EDGES = java.util.regex.Pattern.compile("^_|_$");

   private static String guess(String item) {
      String lower = CODES.matcher(item).replaceAll("").toLowerCase(Locale.ROOT).replace("'", "");
      return EDGES.matcher(OTHERS.matcher(lower).replaceAll("_")).replaceAll("");
   }

   /** The catalog misses some items, whose ids are simply their names. Only looked up where that costs nothing. */
   private static Market.Price unlisted(String item, double npc, boolean buy) {
      String guess = guess(item);
      if (guess.length() < 3) return npc > 0 ? new Market.Price(npc, "NPC", true) : Market.Price.NONE;
      Market.Price now = Market.trade(guess, buy);
      if (now == null || now.value() <= 0) now = Market.auction(guess);
      if (now != null && now.value() > 0 && !NetWorth.odd(now.value(), npc)) return least(now.value(), npc, now.source(), now.sure());
      double last = Market.last(guess);
      if (last > npc && !NetWorth.odd(last, npc)) return new Market.Price(last, LAST, false);
      return npc > 0 ? new Market.Price(npc, "NPC", true) : Market.Price.NONE;
   }

   private static Market.Price found(String item, boolean buy) {
      if (CraftPrice.handle(item)) {
         return new Market.Price(1.0E11, "Set price", true);
      } else {
         double npc = npc(item);
         if (IronmanPrices.on()) {
            return new Market.Price(npc, "NPC", true);
         } else {
            String id = id(item);
            if (id == null) {
               return unlisted(item, npc, buy);
            } else if (CosmeticPrices.known(id)) {
               return new Market.Price(CosmeticPrices.of(id), "Recent sales", true);
            } else {
               Market.Price trade = Market.trade(id, buy);
               if (trade != null && trade.value() > 0.0) {
                  return least(trade.value(), npc, trade.source(), trade.sure());
               }

               Market.Price auction = Market.auction(id);
               if (auction != null) {
                  if (Market.unsold(id, auction.value(), npc)) {
                     return new Market.Price(npc, "NPC", true);
                  }

                  return least(auction.value(), npc, auction.source(), auction.sure());
               } else {
                  Market.History history = Market.history(id);
                  if (history != null) {
                     List<PriceMath.Sale> sales = history.with(Market.Upgrades.NONE);
                     if (npc > 0.0) {
                        sales = sales.stream().filter(s -> s.price() >= npc && s.price() <= npc * NetWorth.ODD).toList();
                     }

                     long sold = PriceMath.value(sales, System.currentTimeMillis());
                     if (sold > 0L) {
                        return least((double)sold, npc, "Recent sales", sales.size() >= PriceMath.ENOUGH);
                     }

                     double last = Market.last(id);
                     if (last > npc && !NetWorth.odd(last, npc)) return new Market.Price(last, LAST, false);
                  }

                  return new Market.Price(npc, "NPC", true);
               }
            }
         }
      }
   }
}
