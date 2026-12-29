package dev.zenith.feature.price;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.zenith.Keys;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.profile.Catalog;
import dev.zenith.profile.ItemData;
import dev.zenith.setting.BoolSetting;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public final class ItemPrices extends Feature {
   private static final Map<String, List<String>> STONES = Map.ofEntries(
      Map.entry("arcane", List.of("arcane_blood")),
      Map.entry("withered", List.of("wither_blood")),
      Map.entry("perfect armor", List.of("diamond_atom")),
      Map.entry("undead", List.of("premium_flesh")),
      Map.entry("ridiculous", List.of("red_nose")),
      Map.entry("giant", List.of("giant_tooth")),
      Map.entry("fleet", List.of("pure_obsidian")),
      Map.entry("auspicious", List.of("amethyst_geode")),
      Map.entry("stellar", List.of("void_shard")),
      Map.entry("jaded", List.of("amethyst_jewel")),
      Map.entry("fabled", List.of("dragon_claw")),
      Map.entry("renowned", List.of("dragon_horn")),
      Map.entry("spiked", List.of("dragon_scale")),
      Map.entry("gilded", List.of("midas_jewel")),
      Map.entry("necrotic", List.of("necromancers_brooch")),
      Map.entry("ancient", List.of("precursor_gear")),
      Map.entry("pure", List.of("pure_seeds")),
      Map.entry("rapid", List.of("rapid_cannon", "quickstone")),
      Map.entry("spicy", List.of("spicy_wart")),
      Map.entry("spiritual", List.of("spirit_stone")),
      Map.entry("suspicious", List.of("suspicious_vial")),
      Map.entry("warped", List.of("warped_stone")),
      Map.entry("legendary", List.of("adventurers_stone")),
      Map.entry("sparkling", List.of("lustrous_orb")),
      Map.entry("heroic", List.of("heroic_stone", "ender_monocle")),
      Map.entry("mystical", List.of("magical_scroll")),
      Map.entry("nebulous", List.of("black_hole_fragment")),
      Map.entry("sharpened", List.of("whetstone")),
      Map.entry("perfect", List.of("gleaming_crystal")),
      Map.entry("fierce", List.of("feral_claw")),
      Map.entry("light", List.of("training_weights")),
      Map.entry("precise", List.of("precise_lens")),
      Map.entry("loving", List.of("loving_heart")),
      Map.entry("riftbound", List.of("rift_shard")),
      Map.entry("viscous", List.of("gelatinous_glob")),
      Map.entry("primordial", List.of("primordial_ooze"))
   );
   private final BoolSetting npc = this.add(new BoolSetting("npc", "NPC price", "What a shop pays for one.", true));
   private final BoolSetting upgrades = this.add(
      new BoolSetting("upgrades", "Upgrade breakdown", "Show the total with upgrades. Hold the Show upgrades key for individual prices.", true)
   );

   private final BoolSetting graph = this.add(
      new BoolSetting("graph", "Sales and graph", "What clean ones really sold for lately, and how that moved day by day.", true)
   );
   private final BoolSetting shareNpc = this.add(
      new BoolSetting("shareNpc", "Share NPC prices", "When you sell to an NPC, the item's name and price are sent to Zenith to keep everyone's NPC prices right. Nobody is shown who sent it.", false)
   );
   private final dev.zenith.setting.ActionSetting credit = this.add(
      new dev.zenith.setting.ActionSetting("dsm", "Bazaar trades from DSM", "What bazaar items really trade for comes from dsmnet.xyz. A ~ marks a price with little behind it.", "Open",
         () -> net.minecraft.util.Util.getPlatform().openUri("https://dsmnet.xyz"))
   );

   public static List<String> itemNames() {
      return Market.names();
   }

   private static ItemPrices instance;

   static boolean sharesNpc() {
      return instance != null && instance.shareNpc.on();
   }

   public ItemPrices() {
      super("itemPrices", "Item Prices", "Auction, bazaar and shop prices under an item's lore. Hold Shift for the stack.", Category.ITEMS, true);
   }

   @Override
   public void init() {
      instance = this;
      NpcBook.init();
      ItemTooltipCallback.EVENT.register((ItemTooltipCallback)(stack, context, type, lines) -> {
         if (!this.enabled() && dev.zenith.feature.ItemDesign.on()) return;
         var tags = ItemData.data(stack);
         if (!dev.zenith.feature.ItemDesign.on() && !lines.isEmpty()) {
            if (tags != null && tags.get("item_modifiers") instanceof JsonObject mods && dev.zenith.profile.ItemData.recombobulated(mods))
               lines.add(1, dev.zenith.feature.ItemDesign.recombLabel());
         }
         if (this.enabled()) {
            int first = lines.size();
            this.add(stack, lines, tags);
            shiftHint(stack, lines, first);
         }
      });
   }

   private static void shiftHint(ItemStack stack, List<Component> lines, int first) {
      int count = stack.getCount();
      if (count >= 2 && lines.size() > first && lines.get(first).getString().contains("§6")) {
         String hint = Minecraft.getInstance().hasShiftDown() ? " §8[for all " + count + "]" : " §8[hold Shift for " + count + "]";
         lines.set(first, lines.get(first).copy().append(hint));
      }
   }

   private void add(ItemStack stack, List<Component> lines, JsonObject data) {
      String id = ItemData.stampedId(stack);
      if (!id.isEmpty()) {
         int count = Minecraft.getInstance().hasShiftDown() ? Math.max(1, stack.getCount()) : 1;
         long now = System.currentTimeMillis();
         String name = ItemValue.name(id);
         Market.Price worth = CosmeticPrices.known(id) ? new Market.Price(CosmeticPrices.of(id), "Recent sales", true) : ItemValue.price(name, true);
         double base = worth.value();
         Double crafted = ItemValue.craft(name, true);
         if (!IronmanPrices.on()) {
            Market.Orders orders = Market.bazaar(id);
            if (orders != null) {
               if (orders.sell() > 0.0) {
                  line(lines, "Bazaar sell", orders.sell() * count, "");
               }

               if (orders.buy() > 0.0) {
                  line(lines, "Bazaar buy", orders.buy() * count, "");
               }
            } else {
               this.auction(lines, id, data, count, now);
            }
         }

         if (crafted != null) {
            line(lines, "Raw craft", crafted * count, IronmanPrices.on() ? "NPC ingredients" : CraftPrice.blade(id) ? "cheapest parts" : "raw ingredients");
         }

         if (base > 0.0) {
            lines.add(Component.literal("§7Base item value: §6" + (worth.sure() ? "" : "~") + PriceMath.coins(base * count) + " §8(" + worth.source().toLowerCase(Locale.ROOT).replace("npc", "NPC").replace("bin", "BIN") + ")"));
         } else {
            lines.add(Component.literal("§7Base item value: §8unavailable"));
         }

         if (this.upgrades.on()) {
            breakdown(lines, data, Market.Upgrades.of(data), base, count, now);
         }

         // Tags on items made before the shop prices changed still carry the old number.
         long listed = NpcPrices.of(name);
         long shop = listed > 0L ? listed : ItemData.npcSell(stack) > 0L ? ItemData.npcSell(stack) : Catalog.npcSell(id);
         if (this.npc.on() && shop > 0L) {
            line(lines, "NPC", (double)shop * count, "");
         }
      }
   }

   private void auction(List<Component> lines, String id, JsonObject data, int count, long now) {
      Market.History history = Market.history(id);
      if (history == null) {
         lines.add(Component.literal("§7Price: §8loading..."));
      } else {
         Market.Upgrades mine = Market.Upgrades.of(data);
         String window = history.days() + "d";
         List<PriceMath.Sale> plain = history.with(Market.Upgrades.NONE);
         long value = PriceMath.value(plain, now);
         Long asking = Market.listed(id);
         if (asking != null) {
            line(lines, "Lowest BIN", (double)asking.longValue() * count, "");
         } else if (plain.size() >= 3) {
            line(lines, "Auction", (double)value * count, plain.size() + " sales, " + window);
         } else if (value > 0L) {
            line(lines, "Auction", (double)value * count, "only " + plain.size() + (plain.size() == 1 ? " sale, " : " sales, ") + window);
         }

         if (this.graph.on() && plain.size() >= 3) {
            if (asking != null) line(lines, "Recent sales", (double)value * count, plain.size() + " sales, " + window);
            String bars = PriceMath.graph(plain, now, history.days());
            if (!bars.isEmpty()) lines.add(Component.literal("§7Last " + history.days() + " days: §b" + bars));
         }

         if (!mine.equals(Market.Upgrades.NONE)) {
            List<PriceMath.Sale> same = history.with(mine);
            if (same.size() >= 3) {
               line(lines, "Sold like yours", (double)PriceMath.value(same, now) * count, same.size() + " sales, " + window);
            }
         }
      }
   }

   private static void breakdown(List<Component> lines, JsonObject data, Market.Upgrades mine, double base, int count, long now) {
      List<ItemPrices.Upgrade> found = new ArrayList<>();
      if (mine.recombobulated()) {
         found.add(new ItemPrices.Upgrade("Recombobulator", "recombobulator_3000", 1));
      }

      if (mine.potatoBooks() > 0) {
         found.add(new ItemPrices.Upgrade("Hot Potato Book", "hot_potato_book", mine.potatoBooks()));
      }

      if (mine.goldenPotatoBooks() > 0) {
         found.add(new ItemPrices.Upgrade("Golden Hot Potato Book", "golden_hot_potato_book", mine.goldenPotatoBooks()));
      }

      if (mine.artOfWar()) {
         found.add(new ItemPrices.Upgrade("The Art of War", "art_of_war", 1));
      }

      int starred = Math.clamp((long)mine.stars(), 0, 5);
      if (starred > 0) {
         found.add(new ItemPrices.Upgrade("Stars 1-" + starred + ", Ritual Residue", "ritual_residue", starred * (starred + 1) / 2));
      }

      if (mine.stars() > 5) {
         found.add(new ItemPrices.Upgrade("Dungeon Star", "first_dungeon_star", mine.stars() - 5));
      }

      String reforge = data.get("item_data") instanceof JsonObject d && d.get("reforge") instanceof JsonPrimitive r ? r.getAsString() : "";
      List<String> stones = STONES.get(reforge.toLowerCase(Locale.ROOT));
      if (stones != null) {
         String stone = stones.getFirst();

         for (String other : stones) {
            double c = cost(other, now);
            if (c > 0.0 && (cost(stone, now) <= 0.0 || c < cost(stone, now))) {
               stone = other;
            }
         }

         found.add(new ItemPrices.Upgrade(reforge + " reforge stone", stone, 1));
      }

      for (String cosmetic : CosmeticPrices.on(data)) {
         found.add(new ItemPrices.Upgrade(ItemValue.name(cosmetic), cosmetic, 1));
      }

      if (!found.isEmpty()) {
         var key = Zenith.UPGRADES_KEY;
         boolean ctrl = key.isDefault();
         boolean expanded = key.isUnbound() || Keys.held(key) || (ctrl && Keys.down(org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL));
         String heading = expanded ? "§7Upgrades:" : "§f" + found.size() + (found.size() == 1 ? " §7upgrade" : " §7upgrades")
               + "  §8·  §7Hold §b" + (ctrl ? "Ctrl" : Keys.name(key)) + " §7to expand";
         lines.add(Component.literal(heading));
         double total = 0.0;

         for (ItemPrices.Upgrade u : found) {
            double each = cost(u.id, now);
            total += each * u.amount;
            if (!expanded) continue;
            String label = "§8 - §7" + u.name + (u.amount > 1 ? " ×" + u.amount : "") + ": ";
            lines.add(Component.literal(label + (each > 0.0 ? "§6" + PriceMath.coins(each * u.amount * count) : "§8no price yet")));
         }

         if (base > 0.0 && total > 0.0) {
            line(lines, "Total with upgrades", (base + total) * count, "");
         }
      }
   }

   private static double cost(String id, long now) {
      return CosmeticPrices.known(id) ? CosmeticPrices.of(id) : ItemValue.of(ItemValue.name(id), true);
   }

   private static void line(List<Component> lines, String label, double coins, String note) {
      lines.add(Component.literal("§7" + label + ": §6" + PriceMath.coins(coins) + (note.isEmpty() ? "" : " §8(" + note + ")")));
   }

   private record Upgrade(String name, String id, int amount) {
   }
}
