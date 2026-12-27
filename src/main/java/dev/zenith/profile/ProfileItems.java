package dev.zenith.profile;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.serialization.JsonOps;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;

public final class ProfileItems {
   static final int PAGE = 54;
   private static final String[] PIECES = new String[]{"helmet", "chestplate", "leggings", "boots"};
   private static final List<String> RARITIES = List.of("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC");
   private static final Set<String> PET_SHOWN = Set.of(
      "name",
      "type",
      "pet",
      "id",
      "tier",
      "rarity",
      "level",
      "lvl",
      "totalxp",
      "total_xp",
      "exp",
      "xp",
      "xpcurve",
      "xp_curve",
      "candiesused",
      "candies_used",
      "active",
      "equipped",
      "equippeditem",
      "equipped_item",
      "helditem",
      "held_item",
      "skinoverride",
      "skin_override"
   );
   private static final Map<String, ItemStack> ICONS = new HashMap<>();
   static final Map<ItemStack, String> KEYS = Collections.synchronizedMap(new IdentityHashMap<>());
   private static final Map<String, ProfileItems.StatStyle> STATS = Map.ofEntries(
      Map.entry("health", new ProfileItems.StatStyle("❤", "§c", false)),
      Map.entry("defense", new ProfileItems.StatStyle("❈", "§a", false)),
      Map.entry("true_defense", new ProfileItems.StatStyle("❂", "§f", false)),
      Map.entry("strength", new ProfileItems.StatStyle("❁", "§c", false)),
      Map.entry("damage", new ProfileItems.StatStyle("❁", "§c", false)),
      Map.entry("intelligence", new ProfileItems.StatStyle("✎", "§b", false)),
      Map.entry("speed", new ProfileItems.StatStyle("✦", "§f", false)),
      Map.entry("crit_chance", new ProfileItems.StatStyle("☣", "§9", true)),
      Map.entry("crit_damage", new ProfileItems.StatStyle("☠", "§9", true)),
      Map.entry("attack_speed", new ProfileItems.StatStyle("⚔", "§e", true)),
      Map.entry("bonus_attack_speed", new ProfileItems.StatStyle("⚔", "§e", true)),
      Map.entry("ability_damage", new ProfileItems.StatStyle("๑", "§c", true)),
      Map.entry("ferocity", new ProfileItems.StatStyle("⫽", "§c", false)),
      Map.entry("magic_find", new ProfileItems.StatStyle("✯", "§b", false)),
      Map.entry("pet_luck", new ProfileItems.StatStyle("♣", "§d", false)),
      Map.entry("sea_creature_chance", new ProfileItems.StatStyle("α", "§3", true)),
      Map.entry("health_regen", new ProfileItems.StatStyle("❣", "§c", false)),
      Map.entry("vitality", new ProfileItems.StatStyle("♨", "§4", false)),
      Map.entry("mending", new ProfileItems.StatStyle("☄", "§a", false))
   );
   private static final Set<String> ARMOUR = Set.of("HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS");
   private static final Set<String> DUNGEON_BOOSTED = Set.of(
      "health",
      "defense",
      "true_defense",
      "intelligence",
      "strength",
      "damage",
      "crit_chance",
      "crit_damage",
      "ferocity",
      "health_regen",
      "vitality",
      "mending"
   );
   private static final double DUNGEON_BOOST = 1.6;
   private static Map<String, Integer> worn = Map.of();

   private ProfileItems() {
   }

   static ProfileItems.Container storage(JsonElement e) {
      Map<Integer, ItemStack> items = new TreeMap<>();
      List<String> titles = new ArrayList<>();

      for (String wrapper : new String[]{"pages", "backpacks", "storage"}) {
         if (e != null && e.isJsonObject() && e.getAsJsonObject().has(wrapper)) {
            e = e.getAsJsonObject().get(wrapper);
         }
      }

      Map<Integer, JsonElement> pages = new TreeMap<>();
      if (e != null && e.isJsonArray()) {
         int i = 0;

         for (JsonElement page : e.getAsJsonArray()) {
            pages.put(i++, page);
         }
      } else if (e != null && e.isJsonObject()) {
         for (Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
            try {
               pages.put(Integer.parseInt(en.getKey()), en.getValue());
            } catch (NumberFormatException var9) {
            }
         }
      }

      for (Entry<Integer, JsonElement> en : pages.entrySet()) {
         Map<Integer, ItemStack> page = slots(en.getValue());
         if (!page.isEmpty()) {
            int base = titles.size() * 54;
            page.forEach((slot, stack) -> {
               if (slot < 54) {
                  items.put(base + slot, stack);
               }
            });
            String name = en.getValue().isJsonObject() ? Text.plain(first(en.getValue().getAsJsonObject(), "name", "title")) : "";
            titles.add(name.isEmpty() ? "Storage " + (en.getKey() + 1) : name);
         }
      }

      return new ProfileItems.Container(items, titles);
   }

   static Map<Integer, ItemStack> wardrobe(JsonElement e, JsonElement inventory) {
      if (e != null && e.isJsonObject() && e.getAsJsonObject().has("slots")) {
         JsonObject w = e.getAsJsonObject();
         JsonObject sets = obj(w, "slots");
         Map<Integer, ItemStack> worn = slots(inventory);
         int equipped = -1;

         try {
            if (w.has("equipped") && w.get("equipped").isJsonPrimitive()) {
               equipped = w.get("equipped").getAsInt();
            }
         } catch (RuntimeException var16) {
         }

         TreeSet<Integer> keys = new TreeSet<>();

         for (String k : sets.keySet()) {
            try {
               keys.add(Integer.parseInt(k));
            } catch (NumberFormatException var15) {
            }
         }

         if (equipped >= 0) {
            keys.add(equipped);
         }

         Map<Integer, ItemStack> out = new TreeMap<>();

         for (int set : keys) {
            JsonObject pieces = obj(sets, Integer.toString(set));

            for (int i = 0; i < PIECES.length; i++) {
               JsonElement piece = pieces.get(PIECES[i]);
               ItemStack s = piece != null && piece.isJsonObject() ? stack(piece.getAsJsonObject()) : ItemStack.EMPTY;
               if (s.isEmpty() && set == equipped) {
                  s = worn.getOrDefault(41 + i, ItemStack.EMPTY).copy();
               }

               if (!s.isEmpty()) {
                  if (set == equipped) {
                     List<Component> lore = new ArrayList<>(((ItemLore)s.getOrDefault(DataComponents.LORE, ItemLore.EMPTY)).lines());
                     lore.add(line(""));
                     lore.add(line("§a✔ Equipped set"));
                     s.set(DataComponents.LORE, new ItemLore(lore));
                  }

                  out.put(set / 9 * 36 + i * 9 + set % 9, s);
               }
            }
         }

         return out;
      } else {
         return slots(e);
      }
   }

   static Map<Integer, ItemStack> slots(JsonElement e) {
      Map<Integer, ItemStack> out = new TreeMap<>();
      if (e != null && !e.isJsonNull()) {
         if (e.isJsonObject()) {
            for (String inner : new String[]{"slots", "items", "contents"}) {
               if (e.getAsJsonObject().has(inner)) {
                  return slots(e.getAsJsonObject().get(inner));
               }
            }
         }

         if (e.isJsonObject()) {
            for (Entry<String, JsonElement> s : e.getAsJsonObject().entrySet()) {
               try {
                  int slot = Integer.parseInt(s.getKey());
                  addAll(out, slot, s.getValue());
               } catch (NumberFormatException var7) {
               }
            }
         } else if (e.isJsonArray()) {
            int i = 0;

            for (JsonElement item : e.getAsJsonArray()) {
               if (item.isJsonArray()) {
                  for (JsonElement piece : item.getAsJsonArray()) {
                     addAll(out, i++, piece);
                  }

                  i = (i + 8) / 9 * 9;
               } else {
                  addAll(out, i++, item);
               }
            }
         }

         return out;
      } else {
         return out;
      }
   }

   private static void addAll(Map<Integer, ItemStack> out, int slot, JsonElement e) {
      if (e != null && e.isJsonObject()) {
         ItemStack s = stack(e.getAsJsonObject());
         if (!s.isEmpty()) {
            out.put(slot, s);
         }
      }
   }

   static Map<Integer, ItemStack> pets(JsonElement e) {
      Map<Integer, ItemStack> out = new TreeMap<>();
      if (e != null && e.isJsonArray()) {
         int i = 0;

         for (JsonElement p : e.getAsJsonArray()) {
            if (p.isJsonObject()) {
               JsonObject o = p.getAsJsonObject();
               String type = first(o, "name", "type", "pet", "id");
               String rarity = first(o, "tier", "rarity");
               Catalog.Pet def = Catalog.pet(first(o, "type", "name", "pet", "id"));
               String level = first(o, "level", "lvl");
               if (level.isEmpty() && o.has("totalXp")) {
                  level = String.valueOf(
                     PetLevel.of(
                        first(o, "type", "name", "pet", "id"),
                        rarity,
                        num(o, "totalXp"),
                        (int)num(o, "xpCurve"),
                        def != null && def.levels(),
                        def == null ? 0 : def.maxLevel()
                     )
                  );
               }

               Catalog.Item override = Catalog.item(first(o, "skinOverride", "skin_override"));
               String skin = override == null ? "" : override.skin();
               if (skin.isEmpty()) skin = bundledSkin(first(o, "skinOverride", "skin_override"));
               boolean skinned = !skin.isEmpty();
               if (!skinned) skin = Catalog.petSkin(first(o, "type", "name", "pet", "id"));
               ItemStack s = new ItemStack(skin.isEmpty() ? Items.BONE : Items.PLAYER_HEAD);
               if (!skin.isEmpty()) {
                  skin(s, skin);
               }

               String name = (level.isEmpty() ? "" : "§7[Lvl " + level + "] ")
                  + colour(rarity)
                  + (def != null && !def.name().isEmpty() ? def.name() : pretty(type));
               s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(st -> st.withItalic(false)));
               s.set(DataComponents.LORE, new ItemLore(petLore(o, rarity, def, level)));
               if (Boolean.parseBoolean(first(o, "active", "equipped"))) {
                  s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
               }

               ItemStack shown = skinned ? s : ItemLooks.pet(s, first(o, "type", "name", "pet", "id"), rarity, level);
               shown.set(DataComponents.CUSTOM_DATA, CustomData.of(petTag(o, def, rarity)));
               out.put(i++, shown);
            }
         }

         return out;
      } else {
         return out;
      }
   }

   static CompoundTag petTag(JsonObject o, Catalog.Pet def, String rarity) {
      CompoundTag tag = new CompoundTag();
      String r = "_pet_" + rarity.toLowerCase(Locale.ROOT);

      for (String name : new String[]{first(o, "type", "name", "pet", "id"), def == null ? "" : Text.plain(def.name())}) {
         String id = Text.lower(name).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "") + r;
         if (!name.isEmpty() && Catalog.item(id) != null) {
            tag.putString("entry", id);
            break;
         }
      }

      CompoundTag pet = new CompoundTag();
      String skin = first(o, "skinOverride", "skin_override");
      if (!skin.isEmpty()) {
         pet.putString("skinOverride", skin);
      }

      String held = first(o, "equippedItem", "equipped_item", "heldItem", "held_item");
      if (!held.isEmpty() && !held.equals("null")) {
         pet.putString("equippedItem", held);
      }

      CompoundTag extra = new CompoundTag();
      extra.put("pet_data", pet);
      tag.put("extra", extra);
      return tag;
   }

   private static List<Component> petLore(JsonObject o, String rarity, Catalog.Pet def, String level) {
      List<Component> lore = new ArrayList<>();
      String category = def != null && !def.category().isEmpty() ? pretty(def.category()) : "";
      lore.add(line("§8" + (category.isEmpty() ? "" : category + " ") + "Pet"));
      int lvl = level.matches("\\d+") ? Integer.parseInt(level) : 0;
      if (def != null && lvl > 0) {
         List<Component> perks = new ArrayList<>();

         for (Catalog.Perk k : def.perks()) {
            perks.add(statLine(k.stat(), k.flat() ? k.perLevel() : k.perLevel() * lvl));
         }

         section(lore, perks);
         int rank = RARITIES.indexOf(rarity.toUpperCase(Locale.ROOT));

         for (String key : def.abilities()) {
            Catalog.PetAbility a = Catalog.petAbility(key);
            if (a != null && rank >= RARITIES.indexOf(a.minRarity().isEmpty() ? "COMMON" : a.minRarity().toUpperCase(Locale.ROOT))) {
               List<String> lines = a.levels().getOrDefault(lvl, List.of());
               section(
                  lore, lines.isEmpty() ? List.of(line("§6" + pretty(key.replaceFirst("^pet_", "")))) : lines.stream().map(ProfileItems::loreLine).toList()
               );
            }
         }
      }

      lore.add(line(""));
      String held = first(o, "equippedItem", "equipped_item", "heldItem", "held_item");
      lore.add(line("§7Held item: " + (!held.isEmpty() && !held.equals("null") ? heldName(held) : "§8None")));
      String xp = first(o, "totalXp", "total_xp", "exp", "xp");
      if (!xp.isEmpty()) {
         try {
            lore.add(line("§7Total XP: §b" + Text.compact(Double.parseDouble(xp))));
         } catch (NumberFormatException var13) {
            lore.add(line("§7Total XP: §b" + xp));
         }
      }

      String candies = first(o, "candiesUsed", "candies_used");
      if (!candies.isEmpty() && !candies.equals("0")) {
         lore.add(line("§7Pet candy used: §d" + candies));
      }

      boolean extra = false;

      for (Entry<String, JsonElement> f : o.entrySet()) {
         if (f.getValue().isJsonPrimitive() && !PET_SHOWN.contains(f.getKey().toLowerCase(Locale.ROOT))) {
            if (!extra) {
               lore.add(line(""));
            }

            extra = true;
            lore.add(line("§8" + label(f.getKey()) + ": " + f.getValue().getAsString()));
         }
      }

      lore.add(line(""));
      if (Boolean.parseBoolean(first(o, "active", "equipped"))) {
         lore.add(line("§a✔ Active pet"));
      }

      if (!rarity.isEmpty()) {
         lore.add(line(colour(rarity) + "§l" + rarity.toUpperCase(Locale.ROOT).replace('_', ' ') + " PET"));
      }

      return lore;
   }

   private static String heldName(String id) {
      Catalog.Item def = Catalog.item(id);
      if (def != null && !def.name().isEmpty()) {
         return colour(def.tier() == null ? "" : def.tier()) + Text.plain(def.name());
      } else {
         String bare = id.toLowerCase(Locale.ROOT).replaceFirst("^pet_item_", "");
         String tier = "";

         for (String t : new String[]{"very_special", "special", "divine", "mythic", "legendary", "epic", "rare", "uncommon", "common"}) {
            if (bare.endsWith("_" + t)) {
               tier = t;
               bare = bare.substring(0, bare.length() - t.length() - 1);
               break;
            }
         }

         return colour(tier) + pretty(bare);
      }
   }

   public static ItemStack icon(String name) {
      ItemStack seen = plainIcon(name);
      if (seen != null) {
         return seen;
      } else {
         ItemStack made = ICONS.get(name);
         if (made != null) return made;
         String id = Catalog.id(name);
         if (id == null || id.isEmpty() || Catalog.item(id) == null) return null;
         made = plain(id);
         ICONS.put(name, made);
         return made;
      }
   }

   public static ItemStack plainIcon(String name) {
      ItemStack scanned = ItemIcons.scannedHead(name);
      if (scanned != null) return scanned;
      ItemStack seen = ItemLooks.named(name);
      return seen != null ? seen : ItemIcons.get(name);
   }

   public static ItemStack iconLike(String search) {
      return ItemIcons.like(search);
   }

   public static String tier(String name) {
      String shipped = ItemIcons.tier(name);
      Catalog.Item known = shipped == null ? Catalog.item(Catalog.id(name)) : null;
      return known == null ? shipped : known.tier();
   }

   public static ItemStack plain(String id) {
      Catalog.Item def = Catalog.item(id);
      JsonObject o = new JsonObject();
      o.addProperty("entry", id);
      JsonObject data = new JsonObject();
      if (def != null) {
         data.addProperty("item_name", def.name());
         data.addProperty("rarity", def.tier());
      }

      o.add("item_data", data);
      return stack(o);
   }

   public static ItemStack plain(String id, String name, String rarity, String material, String colour, String skin) {
      JsonObject o = new JsonObject();
      o.addProperty("entry", id);
      o.addProperty("material", material);
      JsonObject data = new JsonObject();
      data.addProperty("item_name", name);
      data.addProperty("rarity", rarity);
      if (!colour.isEmpty()) {
         data.addProperty("color", colour);
      }

      o.add("item_data", data);
      ItemStack s = stack(o);
      if (!skin.isEmpty() && s.is(Items.PLAYER_HEAD)) {
         skin(s, skin);
      }

      return s;
   }

   static String key(JsonObject o) {
      return (o.has("entry") ? o.get("entry").getAsString().toLowerCase(Locale.ROOT) : "") + "#" + o;
   }

   static ItemStack stack(JsonObject o) {
      ItemStack s = stack0(o);
      KEYS.put(s, key(o));
      return s;
   }

   private static ItemStack stack0(JsonObject o) {
      String entry0 = o.has("entry") ? o.get("entry").getAsString() : "";
      Catalog.Item def = Catalog.item(entry0);
      JsonObject extra = obj(o, "extra");
      String skin = appliedSkin(o, extra, def);
      Item item = material(o.has("material") && o.get("material").isJsonPrimitive() ? o.get("material").getAsString() : (def != null ? def.material() : ""));
      if (!skin.isEmpty() && item != Items.PLAYER_HEAD && isHelmetSkin(o, extra)) {
         item = Items.PLAYER_HEAD;
      }

      if (skin.isBlank() && (item == Items.PLAYER_HEAD || item == Items.PAPER || item == Items.AIR)) {
         ItemStack scanned = ItemIcons.scannedHead(entry0);
         if (scanned == null) scanned = ItemIcons.scannedHead(first(obj(o, "item_data"), "item_name"));
         if (scanned != null) {
            item = Items.PLAYER_HEAD;
            skin = scanned.get(DataComponents.PROFILE).partialProfile().properties().get("textures").iterator().next().value();
         }
      }
      if (item == Items.PLAYER_HEAD && skin.isBlank()) {
         skin = bundledSkin(entry0);
         if (skin.isEmpty()) skin = bundledSkin(first(obj(o, "item_data"), "item_name"));
      }
      int count = o.has("count") ? Math.max(1, o.get("count").getAsInt()) : 1;
      ItemStack s = new ItemStack(item, Math.min(count, 99));
      JsonObject data = obj(o, "item_data");
      Catalog.learn(
         entry0,
         data.has("item_name") ? data.get("item_name").getAsString() : "",
         data.has("rarity") ? data.get("rarity").getAsString() : "",
         data.get("npc_sell_price") instanceof JsonPrimitive npc && npc.isNumber() ? npc.getAsLong() : -1L
      );
      if (!skin.isEmpty()) {
         skin(s, skin);
      }

      int rgb = rgb(dye(data, extra, def));
      if (rgb < 0 && BuiltInRegistries.ITEM.getKey(item).getPath().startsWith("leather_")) {
         ItemStack icon = ItemIcons.get(entry0);
         if (icon != null && icon.has(DataComponents.DYED_COLOR)) rgb = icon.get(DataComponents.DYED_COLOR).rgb();
      }
      if (rgb >= 0) {
         s.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
      }

      String name = data.has("item_name") ? data.get("item_name").getAsString() : "";
      if (name.isEmpty() || name.equalsIgnoreCase(entry0)) {
         name = Catalog.item(entry0) != null ? Catalog.item(entry0).name() : pretty(entry0);
      }

      String rarity = data.has("rarity") ? data.get("rarity").getAsString() : "";
      String reforge = data.has("reforge") && !data.get("reforge").isJsonNull() ? data.get("reforge").getAsString() : "";
      JsonObject mods = obj(o, "item_modifiers");
      int stars = mods.has("star_level") ? mods.get("star_level").getAsInt() : 0;
      String shown = (reforge.isEmpty() ? "" : pretty(reforge) + " ")
         + (name.contains("§") ? name : Text.plain(name))
         + (stars > 0 ? " §6" + "✪".repeat(Math.min(stars, 5)) : "");
      s.set(DataComponents.CUSTOM_NAME, Component.literal(colour(rarity) + shown).withStyle(st -> st.withItalic(false)));
      List<Component> lore = new ArrayList<>();
      boolean recomb = ItemData.recombobulated(mods);
      String type = itemType(data, item);
      boolean dungeon = stars > 0 || extra.has("dungeon_quality") || extra.has("dungeon_upgrade");
      lore.addAll(statLines(obj(obj(o, "item_stats"), "base"), obj(obj(data, "reforge_stats"), "base"), mods, stars, type, dungeon));
      section(lore, modifierLines(mods, reforge));
      if (def != null) {
         section(lore, def.description().stream().map(ProfileItems::loreLine).toList());
         Catalog.SetBonus set = def.setBonus();
         if (set != null) {
            List<Component> b = new ArrayList<>();
            if (!set.name().isEmpty()) {
               b.add(line("§6Full Set Bonus: " + set.name()));
            }

            set.lines().forEach(l -> b.add(loreLine(l)));
            section(lore, b);
         }

         for (String key : abilityKeys(o, def)) {
            Catalog.Ability a = def.abilities().stream().filter(x -> x.key().equalsIgnoreCase(key)).findFirst().orElse(null);
            if (a == null) {
               section(lore, List.of(line("§6Ability: " + pretty(key))));
            } else if (!a.hidden()) {
               section(lore, abilityLines(a));
            }
         }
      }

      section(lore, Catalog.reforge(reforge).stream().map(ProfileItems::loreLine).toList());
      section(lore, appliedLines(mods, extra));
      if (!rarity.isEmpty()) {
         if (!lore.isEmpty()) {
            lore.add(line(""));
         }

         String c = colour(rarity);
         String footer = rarity.toUpperCase(Locale.ROOT).replace('_', ' ') + (dungeon ? " DUNGEON" : "") + (type.isEmpty() ? "" : " " + type);
         lore.add(line(recomb ? c + "§l§kK§r " + c + "§l" + footer + " " + c + "§l§kK" : c + "§l" + footer));
      }

      s.set(DataComponents.LORE, new ItemLore(lore));
      if (recomb) {
         s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
      }

      CompoundTag tag = new CompoundTag();
      if (!entry0.isEmpty()) {
         tag.putString("entry", entry0);
      }

      for (String keyx : new String[]{"item_data", "item_modifiers", "extra"}) {
         if (o.get(keyx) instanceof JsonObject part && !part.isEmpty()) {
            tag.put(keyx, (Tag)JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, part));
         }
      }

      String uuid = first(o, "uuid", "item_uuid");
      if (uuid.isEmpty()) {
         uuid = first(data, "uuid", "item_uuid");
      }

      if (!uuid.isEmpty()) {
         tag.putString("uuid", uuid);
      }

      if (!tag.isEmpty()) {
         s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
      }

      return s;
   }

   private static List<Component> statLines(JsonObject base, JsonObject reforge, JsonObject mods, int stars, String type, boolean dungeon) {
      Map<String, Double> values = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : base.entrySet()) {
         if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
            values.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().getAsDouble());
         }
      }

      int books = (int)(num(mods, "hot_potato_books") + num(mods, "golden_hot_potato_books"));
      Map<String, Double> bookBonus = new HashMap<>();
      if (books > 0 && ARMOUR.contains(type)) {
         bookBonus.put("health", 4.0 * books);
         bookBonus.put("defense", 2.0 * books);
      } else if (books > 0 && !type.isEmpty()) {
         bookBonus.put("damage", 2.0 * books);
         bookBonus.put("strength", 2.0 * books);
      }

      bookBonus.keySet().forEach(k -> values.putIfAbsent(k, 0.0));
      List<Component> out = new ArrayList<>();

      for (Entry<String, Double> ex : values.entrySet()) {
         String key = ex.getKey();
         double fromReforge = num(reforge, key);
         double hpb = bookBonus.getOrDefault(key, 0.0);
         double fromStars = (ex.getValue() - fromReforge) * 0.025 * Math.min(stars, 5);
         double total = ex.getValue() + hpb + fromStars;
         if (!(Math.abs(total) < 1.0E-9)) {
            ProfileItems.StatStyle st = STATS.getOrDefault(key, new ProfileItems.StatStyle("", "§a", false));
            String pct = st.percent() ? "%" : "";
            StringBuilder b = new StringBuilder();
            if (!st.icon().isEmpty()) {
               b.append(st.colour()).append(st.icon()).append(' ');
            }

            b.append("§7").append(label(key)).append(": ").append(st.colour()).append(signed(total)).append(pct);
            if (fromReforge != 0.0) {
               b.append(" §9(").append(signed(fromReforge)).append(pct).append(')');
            }

            if (hpb != 0.0) {
               b.append(" §e(").append(signed(hpb)).append(pct).append(')');
            }

            if (Math.abs(fromStars) > 1.0E-9) {
               b.append(" §6(").append(signed(fromStars)).append(pct).append(')');
            }

            if (dungeon) {
               b.append(" §8(").append(signed(DUNGEON_BOOSTED.contains(key) ? total * 1.6 : total)).append(pct).append(')');
            }

            out.add(line(b.toString()));
         }
      }

      return out;
   }

   static long[] networth(JsonObject profile, Map<String, long[]> parts) {
      long[] out = new long[]{Math.round(num(profile, "coins") + num(profile, "bank") + num(profile, "bank_balance")), 0L, 0L};

      for (String key : new String[]{"inventory", "ender_chest", "storage", "accessory_bag", "wardrobe"}) {
         worth(profile.get(key), out, parts);
      }

      return out;
   }

   private static void worth(JsonElement e, long[] out, Map<String, long[]> parts) {
      if (e != null && !e.isJsonNull() && !e.isJsonPrimitive()) {
         if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) {
               worth(x, out, parts);
            }
         } else {
            JsonObject o = e.getAsJsonObject();
            String id = o.has("entry") ? str(o, "entry") : "";
            if (!id.isEmpty()) {
               out[2]++;
               long each = Catalog.npcSell(id);
               if (each > 0L) {
                  long count = Math.max(1L, (long)num(o, "count"));
                  out[1]++;
                  out[0] += each * count;
                  long[] part = parts.computeIfAbsent(id.toLowerCase(Locale.ROOT), k -> new long[2]);
                  part[0] += count;
                  part[1] += each * count;
               }
            } else {
               for (Entry<String, JsonElement> x : o.entrySet()) {
                  worth(x.getValue(), out, parts);
               }
            }
         }
      }
   }

   static List<String> topWorth(Map<String, long[]> parts, int limit) {
      return parts.entrySet()
         .stream()
         .sorted((a, b) -> Long.compare(b.getValue()[1], a.getValue()[1]))
         .limit(limit)
         .map(
            e -> "§f"
               + appliedName(e.getKey())
               + (((long[])e.getValue())[0] > 1L ? " §8×" + ((long[])e.getValue())[0] : "")
               + "  §6"
               + Text.compact(e.getValue()[1])
         )
         .toList();
   }

   private static void section(List<Component> lore, List<Component> lines) {
      if (!lines.isEmpty()) {
         if (!lore.isEmpty()) {
            lore.add(line(""));
         }

         lore.addAll(lines);
      }
   }

   private static List<String> abilityKeys(JsonObject o, Catalog.Item def) {
      return o.get("abilities") instanceof JsonArray own && !own.isEmpty()
         ? own.asList().stream().filter(JsonElement::isJsonPrimitive).<String>map(JsonElement::getAsString).toList()
         : def.defaultAbilities();
   }

   private static List<Component> modifierLines(JsonObject mods, String reforge) {
      List<Component> out = new ArrayList<>();
      int hpb = (int)num(mods, "hot_potato_books");
      int golden = (int)num(mods, "golden_hot_potato_books");
      int sync = (int)num(mods, "final_synchronizers");
      if (hpb > 0) {
         out.add(line("§8" + hpb + " Hot Potato Book" + (hpb == 1 ? "" : "s")));
      }

      if (golden > 0) {
         out.add(line("§8" + golden + " Golden Hot Potato Book" + (golden == 1 ? "" : "s")));
      }

      if (sync > 0) {
         out.add(line("§8" + sync + " Final Synchronizer" + (sync == 1 ? "" : "s")));
      }

      if (bool(mods, "art_of_war")) {
         out.add(line("§8The Art of War"));
      }

      if (!reforge.isEmpty()) {
         out.add(line("§8" + pretty(reforge) + " Reforge"));
      }

      String enrichment = first(mods, "enrichment");
      if (!enrichment.isEmpty() && !enrichment.equals("null")) {
         out.add(line("§8" + pretty(enrichment) + " Enrichment"));
      }

      return out;
   }

   private static Component statLine(String key, double value) {
      ProfileItems.StatStyle st = STATS.getOrDefault(key, new ProfileItems.StatStyle("", "§a", false));
      return line(
         (st.icon().isEmpty() ? "" : st.colour() + st.icon() + " ") + "§7" + label(key) + ": " + st.colour() + signed(value) + (st.percent() ? "%" : "")
      );
   }

   static void wearing(JsonElement inventory) {
      Map<String, Integer> out = new HashMap<>();

      for (int slot = 41; slot <= 44; slot++) {
         if ((
               inventory instanceof JsonObject inv
                  ? inv.get(String.valueOf(slot))
                  : (inventory instanceof JsonArray list && slot < list.size() ? list.get(slot) : null)
            ) instanceof JsonObject piece
            && piece.has("entry")) {
            Catalog.Item def = Catalog.item(str(piece, "entry"));
            if (def != null) {
               for (String key : abilityKeys(piece, def)) {
                  out.merge(key.toLowerCase(Locale.ROOT), 1, Integer::sum);
               }
            }
         }
      }

      worn = out;
   }

   private static List<Component> abilityLines(Catalog.Ability a) {
      List<Component> out = new ArrayList<>();
      String trigger = a.trigger().toUpperCase(Locale.ROOT).replace('_', ' ');
      if (a.fullSet()) {
         int pieces = worn.getOrDefault(a.key().toLowerCase(Locale.ROOT), 0);
         out.add(line("§6Full Set Bonus: " + a.name() + (a.maxCount() > 0 ? " §8(" + pieces + "/" + a.maxCount() + ")" : "")));
      } else if (!a.name().isEmpty()) {
         out.add(line("§6Ability: " + a.name() + (trigger.isEmpty() ? "" : "  §e§l" + trigger)));
      }

      a.lines().forEach(l -> out.add(loreLine(l)));
      if (a.cost() > 0.0) {
         out.add(line("§8" + (a.costType().isEmpty() ? "Mana" : label(a.costType())) + " Cost: §3" + String.format(Locale.ROOT, "%,.0f", a.cost())));
      }

      if (a.cooldown() > 0.0) {
         out.add(line("§8Cooldown: §a" + signed(a.cooldown()).substring(1) + "s"));
      }

      return out;
   }

   private static Component loreLine(String s) {
      return line("§7" + s.replaceAll("&([0-9a-fk-orA-FK-OR])", "§$1"));
   }

   private static List<Component> appliedLines(JsonObject mods, JsonObject extra) {
      List<Component> out = new ArrayList<>();
      if (num(mods, "kills") > 0.0) {
         out.add(line("§7Kills: §f" + Text.compact(num(mods, "kills"))));
      }

      String skin = first(obj(extra, "item_skin_applied"), "skinId");
      if (skin.isEmpty()) {
         skin = first(obj(extra, "item_skin"), "skinId");
      }

      if (!skin.isEmpty()) {
         out.add(line("§7Skin: §d" + appliedName(skin)));
      }

      String dye = first(obj(extra, "item_dye"), "dyeId");
      if (!dye.isEmpty()) {
         Catalog.Item d = Catalog.item(dye);
         int rgb = d != null && rgb(d.color()) >= 0 ? Recolour.readable(rgb(d.color())) : -1;
         String swatch = rgb >= 0 ? "" : "§d";
         Component c = Component.literal("§7Dye: ")
            .append(rgb >= 0 ? Component.literal(appliedName(dye)).withStyle(st -> st.withColor(rgb)) : Component.literal(swatch + appliedName(dye)))
            .withStyle(st -> st.withItalic(false));
         out.add(c);
      }

      return out;
   }

   private static String appliedName(String id) {
      Catalog.Item def = Catalog.item(id);
      return def != null && !def.name().isEmpty() ? Text.plain(def.name()) : pretty(id);
   }

   private static String itemType(JsonObject data, Item item) {
      String t = first(data, "item_type", "type", "category");
      if (!t.isEmpty()) {
         return t.toUpperCase(Locale.ROOT).replace('_', ' ');
      } else {
         String id = BuiltInRegistries.ITEM.getKey(item).getPath();

         for (String a : ARMOUR) {
            if (id.endsWith("_" + a.toLowerCase(Locale.ROOT))) {
               return a;
            }
         }

         if (id.endsWith("_sword")) {
            return "SWORD";
         } else {
            return !id.equals("bow") && !id.equals("crossbow") ? "" : "BOW";
         }
      }
   }

   private static double num(JsonObject o, String key) {
      JsonElement e = o.get(key);

      try {
         return e != null && e.isJsonPrimitive() ? e.getAsDouble() : 0.0;
      } catch (NumberFormatException var4) {
         return 0.0;
      }
   }

   private static boolean bool(JsonObject o, String key) {
      JsonElement e = o.get(key);
      return e != null && e.isJsonPrimitive() && (e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : num(o, key) > 0.0);
   }

   private static String signed(double v) {
      String n = new BigDecimal(v).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
      return (v >= 0.0 ? "+" : "") + n;
   }

   private static Item material(String material) {
      String m = material.toLowerCase(Locale.ROOT).replace("minecraft:", "").trim();
      if (m.equals("skull_item") || m.equals("skull")) {
         m = "player_head";
      }

      Identifier id = m.isEmpty() ? null : Identifier.tryParse("minecraft:" + m);
      Item found = id == null ? Items.AIR : (Item)BuiltInRegistries.ITEM.getValue(id);
      return found == Items.AIR ? Items.BARRIER : found;
   }

   private static String bundledSkin(String id) {
      if (id.isBlank()) return "";
      ItemStack seen = ItemLooks.cosmetic(id);
      if (seen == null) seen = ItemIcons.get(switch (id.toLowerCase(Locale.ROOT)) {
         case "off_white_warden_skin" -> "Off White Warden Helmet Skin";
         case "final_destination_ender_knight" -> "Ender Knight Skin";
         default -> id;
      });
      if (seen == null || !seen.has(DataComponents.PROFILE)) return "";
      var textures = seen.get(DataComponents.PROFILE).partialProfile().properties().get("textures");
      return textures.isEmpty() ? "" : textures.iterator().next().value();
   }

   private static String appliedSkin(JsonObject o, JsonObject extra, Catalog.Item def) {
      for (String field : List.of("item_skin_applied", "item_skin")) {
         String id = first(obj(extra, field), "skinId", "skin_id");
         if (id.isBlank()) continue;
         Catalog.Item cosmetic = Catalog.item(id);
         if (cosmetic != null && !cosmetic.skin().isEmpty()) return cosmetic.skin();
         String fallback = bundledSkin(id);
         if (!fallback.isEmpty()) return fallback;
      }
      String own = Catalog.texture(o.get("item_skin"));
      if (!own.isBlank()) return own;
      return def != null ? def.skin() : "";
   }

   private static boolean isHelmetSkin(JsonObject o, JsonObject extra) {
      return extra.has("item_skin_applied") || extra.has("item_skin") || o.has("item_skin");
   }

   private static String dye(JsonObject data, JsonObject extra, Catalog.Item def) {
      String id = first(obj(extra, "item_dye"), "dyeId", "dye_id");
      if (!id.isBlank()) {
         Catalog.Item dye = Catalog.item(id);
         if (dye != null && rgb(dye.color()) >= 0) return dye.color();
         ItemStack seen = ItemLooks.cosmetic(id);
         if (seen != null && seen.has(DataComponents.DYED_COLOR)) return Integer.toString(seen.get(DataComponents.DYED_COLOR).rgb());
         // Representative frames from in-game armor for dyes omitted by the catalog.
         switch (id.toLowerCase(Locale.ROOT)) {
            case "dye_bleach": return "#E6EFF3";
            case "pastel_sky_dye": return "#82AFFF";
         }
      }
      String own = first(data, "color");
      return !own.isEmpty() ? own : (def != null ? def.color() : "");
   }

   private static int rgb(String color) {
      try {
         String c = color.trim();
         if (c.startsWith("#")) {
            return Integer.parseInt(c.substring(1), 16) & 16777215;
         }

         if (c.matches("-?[0-9]+")) return Integer.parseInt(c) & 0xFFFFFF;
         if (c.matches("(?i)(?:0x)?[a-f0-9]{6}")) return Integer.parseInt(c.substring(c.length() - 6), 16);
         String[] bits = c.split(",");
         if (bits.length == 3) {
            return Integer.parseInt(bits[0].trim()) << 16 | Integer.parseInt(bits[1].trim()) << 8 | Integer.parseInt(bits[2].trim());
         }
      } catch (NumberFormatException var3) {
      }

      return -1;
   }

   public static void skin(ItemStack s, String texture) {
      PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", texture)));
      GameProfile profile = new GameProfile(UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8)), "Zenith", properties);
      s.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
   }

   private static Component line(String s) {
      return Component.literal(s).withStyle(st -> st.withItalic(false));
   }

   static String colour(String rarity) {
      String var1 = rarity == null ? "" : rarity.toUpperCase(Locale.ROOT);

      return switch (var1) {
         case "UNCOMMON" -> "§a";
         case "RARE" -> "§9";
         case "EPIC" -> "§5";
         case "LEGENDARY" -> "§6";
         case "MYTHIC" -> "§d";
         case "DIVINE" -> "§b";
         case "SPECIAL", "VERY_SPECIAL" -> "§c";
         default -> "§f";
      };
   }

   static String label(String key) {
      String s = key.replace('_', ' ').trim();
      return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }

   static String pretty(String id) {
      StringBuilder b = new StringBuilder();

      for (String w : id.split("[_ ]+")) {
         if (!w.isEmpty()) {
            if (!b.isEmpty()) {
               b.append(' ');
            }

            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(Locale.ROOT));
         }
      }

      return b.toString();
   }

   static String first(JsonObject o, String... keys) {
      for (String k : keys) {
         if (o.has(k) && o.get(k).isJsonPrimitive()) {
            return o.get(k).getAsString();
         }
      }

      return "";
   }

   static String str(JsonObject o, String key) {
      return o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
   }

   static JsonObject obj(JsonObject parent, String key) {
      JsonElement e = parent.get(key);
      return e != null && e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
   }

   record Container(Map<Integer, ItemStack> items, List<String> pageTitles) {
   }

   private record StatStyle(String icon, String colour, boolean percent) {
   }
}
