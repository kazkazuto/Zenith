package dev.zenith.profile;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.properties.Property;
import dev.zenith.Zenith;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;

final class ItemIcons {
   static final Path EXPORT = Cfg.dir().resolve("scanned-looks.json");
   private static final Pattern PET = Pattern.compile("^\\[Lvl \\d+] (.+)$");
   private static final Map<String, ItemStack> MADE = new HashMap<>();
   private static JsonObject shipped;
   private static final Map<String,JsonObject> scannedHeads = new HashMap<>();

   private static void indexHead(String key, JsonObject look) {
      if (!look.has("item") || !"minecraft:player_head".equals(look.get("item").getAsString())
            || !look.has("skin") || look.get("skin").getAsString().isBlank()) return;
      scannedHeads.put(key, look);
      MADE.remove(key);
   }

   static ItemStack scannedHead(String name) {
      if (shipped == null) shipped = shipped();
      return preferScan(ItemLooks.norm(name)) ? get(name) : null;
   }

   private static JsonElement lookup(String key) {
      return preferScan(key) ? scannedHeads.get(key) : shipped.get(key);
   }

   private static boolean preferScan(String key) {
      if (!scannedHeads.containsKey(key)) return false;
      // A pet or helmet alias can collide with a real base item. Only replace heads and placeholders.
      if (!(shipped.get(key) instanceof JsonObject old) || !old.has("item")) return true;
      return switch (old.get("item").getAsString()) {
         case "minecraft:player_head", "minecraft:paper", "minecraft:gray_dye", "minecraft:light_gray_dye", "minecraft:air" -> true;
         default -> false;
      };
   }

   private ItemIcons() {
   }

   static ItemStack like(String search) {
      if (shipped == null) {
         shipped = shipped();
      }

      String key = ItemLooks.norm(search);
      if (key.length() < 4) {
         return null;
      } else {
         var keys = new TreeSet<>(shipped.keySet());
         keys.addAll(scannedHeads.keySet());
         for (boolean start : new boolean[]{true, false}) {
            for (String name : keys) {
               if (start ? name.startsWith(key) : name.contains(key)) {
                  return get(name);
               }
            }
         }

         return null;
      }
   }

   static ItemStack get(String name) {
      if (shipped == null) {
         shipped = shipped();
      }

      String key = ItemLooks.norm(name);
      ItemStack made = MADE.get(key);
      if (made != null) {
         return made;
      } else if (lookup(key) instanceof JsonObject look) {
         Identifier id = Identifier.tryParse(look.get("item").getAsString());
         Item item = id == null ? Items.AIR : (Item)BuiltInRegistries.ITEM.getValue(id);
         if (item == Items.AIR) {
            return null;
         } else {
            made = new ItemStack(item);
            if (look.has("skin")) {
               ProfileItems.skin(made, look.get("skin").getAsString());
            }

            if (look.has("color")) {
               made.set(DataComponents.DYED_COLOR, new DyedItemColor(look.get("color").getAsInt()));
            }

            if (look.has("glint")) {
               made.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, look.get("glint").getAsBoolean());
            }

            if (look.has("model")) {
               Identifier model = Identifier.tryParse(look.get("model").getAsString());
               if (model != null) {
                  made.set(DataComponents.ITEM_MODEL, model);
               }
            }

            MADE.put(key, made);
            return made;
         }
      } else {
         return null;
      }
   }

   static String tier(String name) {
      if (shipped == null) {
         shipped = shipped();
      }

      return shipped.get(ItemLooks.norm(name)) instanceof JsonObject look && look.has("tier") ? look.get("tier").getAsString() : null;
   }

   private static JsonObject shipped() {
      try {
         if (Files.exists(EXPORT)) {
            for (var e : JsonParser.parseString(Files.readString(EXPORT)).getAsJsonObject().entrySet())
               if (e.getValue().isJsonObject()) indexHead(e.getKey(),e.getValue().getAsJsonObject());
         }
      } catch (RuntimeException | IOException e) {
         Zenith.LOG.warn("Could not load scanned skull textures",e);
      }
      try {
         JsonObject var2;
         try (InputStream in = ItemIcons.class.getResourceAsStream("/assets/zenith/item_looks.json")) {
            if (in == null) {
               return new JsonObject();
            }

            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               var2 = JsonParser.parseReader(reader).getAsJsonObject();
            }
         }

         return var2;
      } catch (RuntimeException | IOException var8) {
         Zenith.LOG.warn("Could not read the shipped item looks", var8);
         return new JsonObject();
      }
   }

   static void add(Map<String, JsonObject> to, ItemStack stack) {
      String name = Text.plain(stack.getHoverName()).trim();
      Matcher pet = PET.matcher(name);
      if (pet.matches()) {
         name = pet.group(1);
      } else {
         String id = ItemData.id(stack);
         if ((id == null || Catalog.item(id) == null) && !(stack.is(Items.PLAYER_HEAD)
               && stack.has(DataComponents.PROFILE) && stack.has(DataComponents.CUSTOM_NAME))) {
            return;
         }
      }

      JsonObject look = new JsonObject();
      look.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
      ResolvableProfile profile = (ResolvableProfile)stack.get(DataComponents.PROFILE);
      if (profile != null) {
         Iterator color = profile.partialProfile().properties().get("textures").iterator();
         if (color.hasNext()) {
            Property property = (Property)color.next();
            look.addProperty("skin", property.value());
         }
      }

      DyedItemColor color = (DyedItemColor)stack.get(DataComponents.DYED_COLOR);
      if (color != null) {
         look.addProperty("color", color.rgb());
      }

      Boolean glint = (Boolean)stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
      if (glint != null) {
         look.addProperty("glint", glint);
      }

      Identifier model = (Identifier)stack.get(DataComponents.ITEM_MODEL);
      if (model != null && !model.equals(stack.getItem().components().get(DataComponents.ITEM_MODEL))) {
         look.addProperty("model", model.toString());
      }

      if (stack.is(Items.PLAYER_HEAD) && !look.has("skin")) return;
      String key = ItemLooks.norm(name);
      if (!look.has("skin") && to.containsKey(key) && to.get(key).has("skin")) return;
      to.put(key, look);
      if (look.has("skin")) {
         String id = ItemData.stampedId(stack);
         if (!id.isBlank()) to.put(ItemLooks.norm(id), look);
      }
   }

   static int export(Map<String, JsonObject> found) {
      Map<String, JsonElement> all = new TreeMap<>();

      try {
         if (Files.exists(EXPORT)) {
            for (Entry<String, JsonElement> e : JsonParser.parseString(Files.readString(EXPORT)).getAsJsonObject().entrySet()) {
               all.put(e.getKey(), e.getValue());
            }
         }
      } catch (RuntimeException | IOException var5) {
         Zenith.LOG.warn("Could not read the earlier item export", var5);
      }

      found.forEach((key,look) -> {
         if (!look.has("skin") && all.get(key) instanceof JsonObject previous && previous.has("skin")) return;
         all.put(key,look);
         indexHead(key,look);
      });
      JsonObject out = new JsonObject();
      all.forEach(out::add);

      try {
         Files.createDirectories(EXPORT.getParent());
         Files.writeString(EXPORT, new GsonBuilder().disableHtmlEscaping().create().toJson(out));
      } catch (IOException var4) {
         Zenith.LOG.warn("Could not write the item export", var4);
      }

      return out.size();
   }
}
