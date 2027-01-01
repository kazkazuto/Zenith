package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.Staff;
import dev.zenith.feature.Afk;
import dev.zenith.feature.AutoClicker;
import dev.zenith.feature.Freelook;
import dev.zenith.feature.RgbEverything;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

public final class ArrayListHud implements Hud.PreparedElement {
   public static final List<ArrayListHud.Module> EXTRA = new ArrayList<>();
   private static final int ROW = 11;
   private static final Map<String, Float> SHOWN = new HashMap<>();
   private static long lastFrame;
   private static final int[] GALAXY = new int[]{-9814552, -5153537, -37177, -10777345};
   private static final int[] OCEAN = new int[]{-16727297, -16718392, -13665281};
   private static final int[] SUNSET = new int[]{-34243, -45683, -5153537, -15283};
   private static final int[] AURORA = new int[]{-11870592, -13773633, -10443270, -5796870};
   private static final int[] SAKURA = new int[]{-18475, -33098, -6928};
   private static final int[] EMBER = new int[]{-49859, -30177, -11170};

   @Override
   public boolean switchedOn() {
      return Config.get().arrayList;
   }

   private static Config moduleConfig;
   private static List<Module> cachedModules;
   private static List<Module> cachedExtra = List.of();
   private static int featureCount;

   public static List<ArrayListHud.Module> modules() {
      Config c = Config.get();
      var features = Features.all();
      if (moduleConfig == c && featureCount == features.size() && cachedExtra.equals(EXTRA)) return cachedModules;
      List<ArrayListHud.Module> out = new ArrayList<>();
      out.add(
         new ArrayListHud.Module(
            "clickleft",
            "Left Clicker",
            false,
            () -> c.clickerEnabled && (AutoClicker.LEFT.running() || AutoClicker.LEFT.toggledOn()),
            () -> AutoClicker.LEFT.cps() + " CPS"
         )
      );
      out.add(
         new ArrayListHud.Module(
            "clickright",
            "Right Clicker",
            false,
            () -> c.clickerEnabled && (AutoClicker.RIGHT.running() || AutoClicker.RIGHT.toggledOn()),
            () -> AutoClicker.RIGHT.cps() + " CPS"
         )
      );
      out.add(new ArrayListHud.Module("topPopups", "Top Pop-ups", false, () -> c.topPopups, () -> ""));
      out.add(new ArrayListHud.Module("offhand", "Off-hand Off", false, () -> c.offhandBlock, () -> ""));
      out.add(new ArrayListHud.Module("autow", "Auto W", false, () -> c.autoWEnabled, () -> c.autoWRandom ? "Random" : ""));
      out.add(new ArrayListHud.Module("chatcmds", "Chat Commands", false, () -> c.chatCommandsEnabled, () -> ""));
      out.add(new ArrayListHud.Module("autoboop", "Auto Boop", false, () -> c.autoBoopBack, () -> ""));
      out.add(new ArrayListHud.Module("highfive", "High Five", false, () -> c.highFive, () -> ""));
      out.add(new ArrayListHud.Module("firesale", "Auto Fire Sale", false, () -> c.firesaleAuto, () -> ""));
      out.add(new ArrayListHud.Module("emojis", "Emojis", false, () -> c.emojiEnabled, () -> ""));
      out.add(new ArrayListHud.Module("names", "Custom Names", false, () -> c.customNamesEnabled, () -> ""));
      out.add(new ArrayListHud.Module("playersize", "Player Size", false, () -> c.playerSize != Config.PlayerSize.OFF, () -> {
         return switch (c.playerSize) {
            case BIG_HEADS -> "Big Heads";
            case TINY -> "Tiny";
            case BOBBLEHEADS -> "Bobbleheads";
            case OFF -> "";
         };
      }));
      out.add(new ArrayListHud.Module("packanim", "Animated Textures", false, () -> c.packAnimations && dev.zenith.feature.pack.AnimatedTextures.count() > 0, () -> String.valueOf(dev.zenith.feature.pack.AnimatedTextures.count())));
      out.add(new ArrayListHud.Module("fullbright", "Fullbright", false, () -> c.fullbright, () -> c.fullbrightLevel + "%"));
      out.add(new ArrayListHud.Module("dopamine", "Dopamine", false, () -> c.dopamine, () -> c.dopamineMax ? "Max" : c.dopamineMix().allSounds ? "All" : ""));
      out.add(new ArrayListHud.Module("meowmere", "Meowmere", false, () -> c.meowmere, () -> c.meowmereStrength + "%"));
      out.add(new ArrayListHud.Module("meowmode", "Meow Mode", false, () -> c.meowMode, () -> ""));
      out.add(new ArrayListHud.Module("hidearmor", "Hide Armor", false, () -> c.hideArmor != Config.ArmorHide.OFF, () -> {
         return switch (c.hideArmor) {
            case ME -> "Me";
            case OTHERS -> "Others";
            case EVERYONE -> "All";
            case OFF -> "";
         };
      }));
      out.add(new ArrayListHud.Module("pirate", "Pirate Token", false, () -> c.pirateToken, () -> ""));
      out.add(new ArrayListHud.Module("jumpscares", "Jumpscares", false, () -> c.jumpscares, () -> "1/" + c.jumpscareOdds));
      out.add(new ArrayListHud.Module("storage", "Storage View", false, () -> c.storagePreview, () -> ""));
      out.add(new ArrayListHud.Module("invpreview", "Inventory Preview", false, () -> c.invPreview, () -> ""));
      out.add(new ArrayListHud.Module("advent", "Advent Tracker", false, () -> c.adventTracker, () -> ""));
      out.add(new ArrayListHud.Module("rarity", "Rarity Marks", false, () -> c.rarityMarks, () -> ""));
      out.add(new ArrayListHud.Module("itemdesign", "Item Design", false, () -> c.itemDesign != Config.ItemDesign.SERVER,
         () -> c.itemDesign == Config.ItemDesign.CARDS ? "Cards" : "Classic"));
      out.add(new ArrayListHud.Module("damage", "Damage Numbers", false, () -> c.damageNumbers, () -> ""));
      out.add(new ArrayListHud.Module("scrolllock", "Scroll Lock", false, () -> c.hotbarScrollLock, () -> ""));
      out.add(new ArrayListHud.Module("zfriends", "Zenith Friends", false, () -> c.zenithFriends, () -> ""));
      out.add(new ArrayListHud.Module("media", "Media Player", false, () -> c.mediaPlayer, () -> ""));
      out.add(new ArrayListHud.Module("dropscenes", "Drop Scenes", false, () -> c.dropScenes, () -> ""));
      out.add(new ArrayListHud.Module("chatfilter", "Chat Filter", false, () -> c.chatFilterOn && !c.chatFilters.isEmpty(), () -> ""));
      out.add(new ArrayListHud.Module("gradnames", "Gradient Names", false, () -> c.gradientNames, () -> ""));
      out.add(new ArrayListHud.Module("rainbowrank", "Rainbow Rank", false, () -> c.rainbowRank, () -> ""));
      out.add(new ArrayListHud.Module("freelook", "Freelook", false, Freelook::active, () -> ""));
      out.add(new ArrayListHud.Module("seethrough", "See Through", false, () -> c.seeThrough, () -> ""));
      out.add(new ArrayListHud.Module("borderless", "Borderless", false, () -> c.borderless, () -> ""));
      out.add(new ArrayListHud.Module("nametag", "Own Name Tag", false, () -> c.ownNameTag, () -> ""));
      out.add(new ArrayListHud.Module("badges", "Badges", false, () -> c.badges, () -> ""));
      out.add(new ArrayListHud.Module("outlines", "Enchant Outlines", false, () -> c.enchantOutlines, () -> ""));
      out.add(new ArrayListHud.Module("scythe", "Scythe Effects", false, () -> c.scytheEffects, () -> ""));
      out.add(new ArrayListHud.Module("withersound", "Wither Sound", false, () -> c.witherSound != 0, () -> ""));
      out.add(new ArrayListHud.Module("killding", "Kill Ding Volume", false, () -> c.killDingVolume < 100, () -> c.killDingVolume + "%"));
      out.add(new ArrayListHud.Module("growlsound", "Growl Sound", false, () -> c.growlSound != 0 || c.growlVolume < 100, () -> ""));
      out.add(new ArrayListHud.Module("portal", "Portal Waypoint", false, () -> c.portalWaypoint, () -> ""));
      out.add(new ArrayListHud.Module("reconnect", "Auto Reconnect", false, () -> c.autoReconnect, () -> ""));
      out.add(new ArrayListHud.Module("afk", "AFK Mode", false, Afk::active, () -> ""));
      out.add(new ArrayListHud.Module("status", "Status", false, () -> c.statusOn, () -> ""));
      out.add(new ArrayListHud.Module("discord", "Discord Activity", false, () -> c.discordPresence, () -> ""));
      out.addAll(EXTRA);

      for (Feature f : features) {
         out.add(new ArrayListHud.Module("f." + f.id, f.name, false, f::enabled, () -> ""));
      }

      moduleConfig = c;
      cachedExtra = List.copyOf(EXTRA);
      featureCount = features.size();
      cachedModules = List.copyOf(out);
      return cachedModules;
   }

   private static String trim(float f) {
      return f == Math.round(f) ? String.valueOf(Math.round(f)) : String.format(Locale.ROOT, "%.1f", f);
   }

   public static boolean shows(String id) {
      Config c = Config.get();
      return c.arrayList && c.arrayModules.contains(id);
   }

   public static int color(Config.ArrayTheme theme, float place, int x, int y) {
      if (RgbEverything.accents()) {
         return RgbEverything.color(x, y);
      } else {
         Config c = Config.get();
         float p = place - (float)Util.getMillis() / 1000.0F * c.arraySpeed * 0.06F;

         return switch (theme) {
            case GALAXY -> along(GALAXY, p);
            case OCEAN -> along(OCEAN, p);
            case SUNSET -> along(SUNSET, p);
            case AURORA -> along(AURORA, p);
            case SAKURA -> along(SAKURA, p);
            case EMBER -> along(EMBER, p);
            case RAINBOW -> Theme.hsv(p, 0.6F, 1.0F);
            case ACCENT -> Theme.accent(x, y);
            case CUSTOM -> along(new int[]{c.arrayColorA, c.arrayColorB}, p);
         };
      }
   }

   private static int along(int[] stops, float p) {
      float f = (p - (float)Math.floor(p)) * stops.length;
      int i = (int)f % stops.length;
      float t = f - (int)f;
      t = t * t * (3.0F - 2.0F * t);
      return Anim.lerpColor(stops[i], stops[(i + 1) % stops.length], t);
   }

   public static String themeName(Config.ArrayTheme t) {
      return switch (t) {
         case GALAXY -> "Galaxy";
         case OCEAN -> "Ocean";
         case SUNSET -> "Sunset";
         case AURORA -> "Aurora";
         case SAKURA -> "Sakura";
         case EMBER -> "Ember";
         case RAINBOW -> "Rainbow";
         case ACCENT -> "Menu accent";
         case CUSTOM -> "Custom";
      };
   }

   public static String themeDescription(Config.ArrayTheme t) {
      return switch (t) {
         case GALAXY -> "Deep purple, violet, pink and blue, drifting like a nebula.";
         case OCEAN -> "Cyan, teal and deep blue, rolling like water.";
         case SUNSET -> "Orange, rose, purple and gold.";
         case AURORA -> "Green, teal, blue and violet, like the northern lights.";
         case SAKURA -> "Soft cherry blossom pinks.";
         case EMBER -> "Red, orange and gold, like glowing coals.";
         case RAINBOW -> "Every color, flowing through the list.";
         case ACCENT -> "Matches the menu's accent color, its rainbow included.";
         case CUSTOM -> "A gradient between the two colors you pick below.";
      };
   }

   @Override
   public String id() {
      return "arraylist";
   }

   @Override
   public String name() {
      return "Array list";
   }

   @Override
   public float defaultX() {
      return 1.0F;
   }

   @Override
   public float defaultY() {
      return 0.0F;
   }

   private static String text(String s) {
      return Config.get().arrayLowercase ? s.toLowerCase(Locale.ROOT) : s;
   }

   private static Row row(String name, String suffix, float shown) {
      Config c = Config.get();
      Font font = Minecraft.getInstance().font;
      String label = text(name);
      String detail = c.arraySuffix ? text(suffix) : "";
      int width = font.width(label) + (detail.isEmpty() ? 0 : 4 + font.width(detail)) + 6 + (c.arrayBar ? 2 : 0);
      return new Row(name, label, detail, shown, width);
   }

   private static List<ArrayListHud.Row> rows(boolean sample) {
      Config c = Config.get();
      List<ArrayListHud.Row> rows = new ArrayList<>();
      if (sample) {
         rows.add(row("Left Clicker", "10 CPS", 1.0F));
         rows.add(row("Chat Commands", "", 1.0F));
         rows.add(row("AFK Mode", "", 1.0F));
         rows.add(row("Auto W", "", 1.0F));
         rows.add(row("ESP", "All", 1.0F));
      } else {
         Minecraft mc = Minecraft.getInstance();
         long now = Util.getMillis();
         float dt = Math.min(0.1F, (float)(now - lastFrame) / 1000.0F);
         lastFrame = now;
         boolean visible = c.arrayList && mc.player != null && !mc.options.hideGui && !(mc.screen instanceof HudEditorScreen);

         for (ArrayListHud.Module m : modules()) {
            if (!m.staffOnly || Staff.is()) {
               boolean on = visible && c.arrayModules.contains(m.id) && m.on.getAsBoolean();
               float s = SHOWN.getOrDefault(m.id, 0.0F);
               s = on ? Math.min(1.0F, s + dt * 5.0F) : Math.max(0.0F, s - dt * 5.0F);
               if (s > 0) SHOWN.put(m.id, s);
               else SHOWN.remove(m.id);
               if (s > 0.001F) {
                  rows.add(row(m.name, m.suffix.get(), s));
               }
            }
         }
      }

      rows.sort(Comparator.comparingInt(Row::width).reversed().thenComparing(Row::name));
      return rows;
   }

   @Override
   public Hud.Layout prepare(boolean sample) {
      if (!sample && !Config.get().arrayList) return null;
      var rows = rows(sample);
      if (rows.isEmpty()) return null;
      int total = rows.getFirst().width;
      float h = 0;
      for (Row r : rows) h += 11.0F * Anim.out(r.shown);
      int[] size = {total, Math.max(1, Math.round(h))};
      return new Hud.Layout(size, (g, x, y) -> drawRows(g, x, y, rows, total));
   }

   private void drawRows(GuiGraphicsExtractor g, int x, int y, List<Row> rows, int total) {
      Config c = Config.get();
      Font font = Minecraft.getInstance().font;
      float[] at = c.hud.get(this.id());
      boolean right = (at != null && at.length >= 2 ? at[0] : this.defaultX()) >= 0.5F;
      float ry = y;

      for (int i = 0; i < rows.size(); i++) {
         ArrayListHud.Row r = rows.get(i);
         float e = Anim.out(r.shown);
         int w = r.width;
         int slide = Math.round((1.0F - e) * (w + 6));
         int rx = right ? x + total - w + slide : x - slide;
         int top = Math.round(ry);
         float alpha = Math.min(1.0F, r.shown * 1.6F);
         float place = i * 0.09F;
         int bar = Anim.withAlpha(color(c.arrayTheme, place, rx, top), alpha);
         if (c.arrayBackground) {
            Draw.rect(g, rx, top, w, 11, Anim.withAlpha(Hud.look().color | 0xFF000000, alpha * Hud.look().opacity / 100.0F));
         }

         if (c.arrayBar) {
            Draw.rect(g, right ? rx + w - 2 : rx, top, 2, 11, bar);
         }

         int tx = rx + 3 + (c.arrayBar && !right ? 2 : 0);
         String name = r.label;
         int cx = tx;

         for (int k = 0; k < name.length(); k++) {
            String ch = name.substring(k, k + 1);
            Draw.text(g, font, ch, cx, top + 2, Anim.withAlpha(color(c.arrayTheme, place + (cx - tx) * 0.004F, cx, top), alpha));
            cx += font.width(ch);
         }

         if (c.arraySuffix && !r.suffix.isEmpty()) {
            Draw.text(g, font, r.suffix, cx + 4, top + 2, Anim.withAlpha(-5590850, alpha));
         }

         ry += 11.0F * e;
      }
   }

   public record Module(String id, String name, boolean staffOnly, BooleanSupplier on, Supplier<String> suffix) {
   }

   private record Row(String name, String label, String suffix, float shown, int width) {
   }
}
