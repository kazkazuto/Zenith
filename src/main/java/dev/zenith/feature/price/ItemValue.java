package dev.zenith.feature.price;

import dev.zenith.profile.Catalog;
import java.util.List;
import java.util.Locale;

public final class ItemValue {
   private ItemValue() {
   }

   public static String id(String item) {
      String name = item.equalsIgnoreCase("Porier's Present") ? "Crypt Cache" : item;
      String id = Catalog.id(name);
      if (id == null && name.equals("Crypt Cache")) {
         id = Catalog.id("Porier's Present");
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
      return CraftPrice.of(item, part -> direct(part, buy));
   }

   public static double of(String item, boolean buy) {
      if (CraftPrice.handle(item)) {
         return 1.0E11;
      } else if (!IronmanPrices.on() && CraftPrice.egg(item)) {
         return 2.5E10;
      } else {
         double direct = direct(item, buy);
         if (!IronmanPrices.on() && direct > npc(item)) {
            return direct;
         } else {
            Double craft = craft(item, buy);
            return craft != null ? craft : direct;
         }
      }
   }

   private static double direct(String item, boolean buy) {
      if (CraftPrice.handle(item)) {
         return 1.0E11;
      } else {
         double npc = npc(item);
         if (IronmanPrices.on()) {
            return npc;
         } else {
            String id = id(item);
            if (id == null) {
               return 0.0;
            } else if (CosmeticPrices.known(id)) {
               return CosmeticPrices.of(id);
            } else {
               Market.Orders orders = Market.bazaar(id);
               if (orders != null) {
                  double price = buy ? orders.buy() : orders.sell();
                  if (price > 0.0) {
                     return Math.max(price, npc);
                  }
               }

               Long asking = Market.listed(id);
               if (asking != null && asking > 0L) {
                  return Math.max((double)asking.longValue(), npc);
               } else {
                  Market.History history = Market.history(id);
                  if (history != null) {
                     List<PriceMath.Sale> sales = history.with(Market.Upgrades.NONE);
                     if (npc > 0.0) {
                        sales = sales.stream().filter(s -> s.price() >= npc && s.price() <= npc * 1000.0).toList();
                     }

                     long sold = PriceMath.value(sales, System.currentTimeMillis());
                     if (sold > 0L) {
                        return Math.max((double)sold, npc);
                     }
                  }

                  return npc;
               }
            }
         }
      }
   }
}
