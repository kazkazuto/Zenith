package dev.zenith.feature.price;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.DropColours;
import dev.zenith.core.Feature;
import dev.zenith.feature.RgbEverything;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.profile.Catalog;
import dev.zenith.profile.ProfileItems;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.Map.Entry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.ClientStopping;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public abstract class Tracker extends Feature implements Hud.PreparedElement {
   static final int WHITE = -1;
   static final int GREEN = -10688932;
   static final int RED = -38037;
   static final int GOLD = -10163;
   private static final long PAUSE_AFTER = 180000L;
   private static final Gson GSON = new Gson();
   final ChoiceSetting<Tracker.View> view = this.add(new ChoiceSetting<>("view", "Show", "This session, or everything tracked.", Tracker.View.SESSION));
   private final ChoiceSetting<Tracker.Look> look = this.add(
      new ChoiceSetting<>("look", "Drops as", "Item names, or their icons from the game to keep the panel small.", Tracker.Look.TEXT)
   );
   private final ColorSetting titleColor = this.add(new ColorSetting("titleColor", "Title color", "The panel's heading.", -11141291));
   private final ColorSetting textColor = this.add(new ColorSetting("textColor", "Text color", "The labels down the left.", -5592406));
   private final BoolSetting rgb = this.add(new BoolSetting("rgb", "RGB text", "Flowing rainbow text instead of the colors above.", false));
   private final BoolSetting outline = this.add(new BoolSetting("outline", "Outline", "A thin ring round the panel, like the music player's.", false));
   private final ColorSetting outlineColor = this.add(new ColorSetting("outlineColor", "Outline color", "The ring's color.", -11141291));
   private final BoolSetting outlineRgb = this.add(new BoolSetting("outlineRgb", "RGB outline", "A flowing rainbow ring instead of that color.", false));
   private final BoolSetting activityRate = this.add(
      new BoolSetting("activityRate", "Kills per hour", "Show kills, fights, or cache opens per hour for the selected tracker view.", false)
   );
   final BoolSetting offer = this.add(new BoolSetting("offer", "Price as sell offers", "Value bazaar items at the sell offer price, not instant sell.", false));
   private final IntSetting listed = this.add(new IntSetting("listed", "Drops listed", "How many of your best drops the panel names.", 6, 0, 12, ""));
   final IntSetting idle = this.add(
      new IntSetting("idle", "Hide when idle", "Minutes without any of this before the panel hides. 0 keeps it up.", 5, 0, 60, "m")
   );
   Tracker.Stats session = new Tracker.Stats();
   Tracker.Stats total = new Tracker.Stats();
   private final Map<String, ItemStack> heads = new HashMap<>();
   long lastEvent;
   private final Path file;
   private boolean dirty;
   private long savedAt;
   private static Tracker any;
   private static final List<Tracker> ALL = new ArrayList<>();
   private static boolean trial;
   private Tracker.Stats realSession;
   private Tracker.Stats realTotal;
   private long realLast;
   private static final long AUTOSAVE_MS = 20000L;

   public static void trial(boolean on) {
      if (trial != on) {
         if (on) {
            ALL.forEach(Tracker::flush);
         }

         dev.zenith.core.LootFeed.clearPending();
         trial = on;
         ALL.forEach(t -> t.swap(on));
      }
   }

   static Map<String,Long> previousDrops() {
      Map<String,Long> counts = new LinkedHashMap<>();
      for (Tracker tracker : ALL) tracker.previous((item, n) -> {
         if (item != null && n != null && n > 0) counts.merge(DropBook.name(item), n.longValue(), Long::sum);
      });
      return counts;
   }

   void previous(java.util.function.BiConsumer<String,Integer> add) {
      total.drops.forEach(add);
   }

   public static boolean trial() {
      return trial;
   }

   void swap(boolean on) {
      if (on) {
         this.realSession = this.session;
         this.realTotal = this.total;
         this.realLast = this.lastEvent;
         this.session = new Tracker.Stats();
         this.total = new Tracker.Stats();
         this.lastEvent = 0L;
      } else {
         this.session = this.realSession;
         this.total = this.realTotal;
         this.lastEvent = this.realLast;
      }
   }

   public static double each(String item) {
      return any != null && item != null ? Math.max(0.0, any.price(item)) : 0.0;
   }

   public static String worth(String item, int count) {
      double each = each(item);
      return each <= 0.0 ? "" : "§a+" + PriceMath.coins(each * Math.max(1, count)) + (count > 1 ? " §7(" + PriceMath.coins(each) + " each)" : "");
   }

   Tracker(String id, String name, String description, String fileName) {
      super(id, name, description, Category.TRACKERS, true);
      any = this;
      ALL.add(this);
      this.file = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve(fileName);
   }

   final void resets(Runnable more) {
      this.add(new ActionSetting("resetSession", "Reset session", "Start this session's count again.", "Reset", () -> {
         this.session = new Tracker.Stats();
         this.lastEvent = 0L;
      }));
      this.add(new ActionSetting("resetAll", "Reset all time", "Forget everything tracked.", "Reset", () -> {
         this.session = new Tracker.Stats();
         this.total = new Tracker.Stats();
         this.lastEvent = 0L;
         more.run();
         this.save();
      }));
   }

   @Override
   public void init() {
      try {
         if (Files.exists(this.file)) {
            Tracker.Stats saved = (Tracker.Stats)GSON.fromJson(readSaved(this.file), Tracker.Stats.class);
            if (saved != null && saved.drops != null && saved.counts != null) {
               this.total = saved;
            }
         }
      } catch (RuntimeException | IOException var2) {
         Zenith.LOG.warn("Could not read {}", this.file, var2);
      }

      Hud.register(this);
      ClientLifecycleEvents.CLIENT_STOPPING.register((ClientStopping)mc -> this.flush());
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, mc) -> this.flush());
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         long now = System.currentTimeMillis();
         if (now - this.savedAt >= 20000L) {
            this.savedAt = now;
            this.flush();
         }
      });
   }

   void flush() {
      if (this.dirty) {
         this.save();
      }
   }

   final void changed() {
      this.dirty = true;
   }

   public static String readSaved(Path file) throws IOException {
      try {
         String text = Files.readString(file);
         JsonParser.parseString(text);
         return text;
      } catch (RuntimeException | IOException var3) {
         Path backup = file.resolveSibling(file.getFileName() + ".bak");
         if (!Files.exists(backup)) {
            throw var3;
         } else {
            Zenith.LOG.warn("{} was unreadable; using the backup", file);
            return Files.readString(backup);
         }
      }
   }

   public static void writeSaved(Path file, String text) throws IOException {
      Files.createDirectories(file.getParent());
      Path temp = file.resolveSibling(file.getFileName() + ".tmp");
      Files.writeString(temp, text);
      if (Files.exists(file)) {
         Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
      }

      try {
         Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (AtomicMoveNotSupportedException var4) {
         Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
      }
   }

   final void addTotals(Map<String, Integer> counts, Map<String, Integer> drops, long activeMs) {
      counts.forEach((k, v) -> this.total.counts.merge(k, v, Integer::sum));
      drops.forEach((k, v) -> this.total.drops.merge(k, v, Integer::sum));
      this.total.activeMs += activeMs;
      this.save();
   }

   void save() {
      if (!trial) {
         try {
            writeSaved(this.file, GSON.toJson(this.total));
            this.dirty = false;
         } catch (IOException var2) {
            Zenith.LOG.warn("Could not save {}", this.file, var2);
         }
      }
   }

   final void touch(long now) {
      if (this.lastEvent > 0L && now - this.lastEvent < 180000L) {
         for (Tracker.Stats s : this.both()) {
            s.activeMs = s.activeMs + (now - this.lastEvent);
         }
      }

      this.lastEvent = now;
      this.dirty = true;
   }

   final List<Tracker.Stats> both() {
      return List.of(this.session, this.total);
   }

   final void count(String key, int by) {
      for (Tracker.Stats s : this.both()) {
         s.counts.merge(key, by, Integer::sum);
      }

      this.dirty = true;
   }

   abstract List<String> known();

   boolean countsUnknown() {
      return false;
   }

   private static final java.util.regex.Pattern PRESENT = java.util.regex.Pattern.compile("(?i)porier['’]?s? present");
   private static final java.util.regex.Pattern LEVEL = java.util.regex.Pattern.compile("(?i)^\\[Lvl\\s+\\d+]\\s*");

   static String canonical(String item) {
      if (item.regionMatches(true, 0, "porier", 0, 6) && PRESENT.matcher(item).matches()) return "Crypt Cache";
      if (item.startsWith("[")) item = LEVEL.matcher(item).replaceFirst("");
      return item.replace("™", "");
   }

   public boolean counted(String group, String item) {
      return this.counted(item);
   }

   public void setCounted(String group, String item, boolean on) {
      this.setCounted(item, on);
   }

   public boolean counted(String item) {
      item = PetRarity.base(item);
      Boolean chosen = Config.get().trackerDrops.getOrDefault(this.id, Map.of()).get(item.toLowerCase(Locale.ROOT));
      return chosen != null ? chosen : this.countsUnknown() || this.listedDrop(item);
   }

   private boolean listedDrop(String item) {
      return this.known().stream().anyMatch(item::equalsIgnoreCase);
   }

   public final void setCounted(String item, boolean on) {
      Config.get().trackerDrops.computeIfAbsent(this.id, k -> new LinkedHashMap<>()).put(item.toLowerCase(Locale.ROOT), on);
   }

   public List<String> choices() {
      List<String> out = new ArrayList<>(this.known());

      for (String item : this.seen()) {
         if (out.stream().noneMatch(item::equalsIgnoreCase)) {
            out.add(item);
         }
      }

      return out;
   }

   public Map<String, List<String>> groups() {
      return Map.of("", this.choices());
   }

   Set<String> seen() {
      Set<String> out = new TreeSet<>(this.total.drops.keySet());
      out.addAll(this.session.drops.keySet());
      return out;
   }

   final void drop(String item, int count, long now) {
      if (!enabled() && !trial) return;
      item = canonical(item);
      this.touch(now);

      for (Tracker.Stats s : this.both()) {
         s.drops.merge(item, count, Integer::sum);
      }

      this.save();
   }

   final Tracker.Stats shown() {
      return this.view.get() == Tracker.View.SESSION ? this.session : this.total;
   }

   final double price(String item) {
      if (IronmanPrices.on()) {
         return this.marketPrice(item);
      } else {
         double mine = DropPrices.of(item);
         return mine >= 0.0 ? mine : this.npcOnly() ? ItemValue.npc(item) : this.marketPrice(item);
      }
   }

   /** Whether drops count for what an NPC pays, leaving the auction house and bazaar out of it. */
   boolean npcOnly() {
      return false;
   }

   public final double marketPrice(String item) {
      return ItemValue.of(item, this.offer.on());
   }

   /** "~" before a price with too few sales behind it. */
   private String rough(String item) {
      return IronmanPrices.on() || this.npcOnly() || DropPrices.of(item) >= 0.0 || ItemValue.price(item, this.offer.on()).sure() ? "" : "~";
   }

   record Valuation(double total, List<Row> rows) {}

   /** Value each included stack once, so the total and ranking use the same prices. */
   final Valuation valueDrops(Map<String, Integer> drops) {
      double sum = 0;
      List<Entry<String, Double>> order = new ArrayList<>();

      for (Entry<String, Integer> d : drops.entrySet()) {
         if (this.counted(d.getKey())) {
            double value = this.price(d.getKey()) * d.getValue();
            sum += value;
            order.add(Map.entry(d.getKey(), value));
         }
      }

      order.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
      List<Tracker.Row> out = new ArrayList<>();

      for (int i = 0; i < Math.min(this.listed.get(), order.size()); i++) {
         String item = order.get(i).getKey();
         double value = order.get(i).getValue();
         out.add(new Tracker.Row(item, value > 0.0 ? this.rough(item) + PriceMath.coins(value) : "?", -10163, item, drops.get(item)));
      }

      return new Valuation(sum, out);
   }

   static String hourly(double amount, long activeMs) {
      return activeMs < 60000L ? "..." : signed(amount * 3600000.0 / activeMs);
   }

   final void addActivityRate(List<Tracker.Row> rows, String label, int count, long activeMs) {
      if (this.activityRate.on()) {
         String value = activeMs < 60000L ? "..." : String.format(Locale.ROOT, "%,d", Math.round(count * 3600000.0 / activeMs));
         rows.add(new Tracker.Row(label, value, -1));
      }
   }

   static String signed(double coins) {
      return Math.abs(coins) < 1.0 ? "0" : (coins < 0.0 ? "-" : "+") + PriceMath.coins(Math.abs(coins));
   }

   static String time(long ms) {
      long s = ms / 1000L;
      return s >= 3600L ? s / 3600L + "h " + s % 3600L / 60L + "m" : (s >= 60L ? s / 60L + "m " + s % 60L + "s" : s + "s");
   }

   final boolean recent() {
      return this.lastEvent > 0L && (this.idle.get() == 0 || System.currentTimeMillis() - this.lastEvent < this.idle.get().intValue() * 60000L);
   }

   abstract boolean active();

   abstract String title();

   abstract List<Tracker.Row> rows();

   abstract List<Tracker.Row> sample();

   boolean empty() {
      return this.session.drops.isEmpty() && this.session.counts.isEmpty();
   }

   private List<Tracker.Row> rows(boolean sample) {
      return sample && this.empty() ? this.sample() : this.rows();
   }

   @Override
   public float defaultX() {
      return 0.76F;
   }

   @Override
   public float defaultY() {
      return 0.5F;
   }

   @Override
   public String name() {
      return this.name;
   }

   @Override
   public String id() {
      return this.id;
   }

   private boolean showing(boolean sample) {
      return sample || this.enabled() && this.active();
   }

   private ItemStack icon(Tracker.Row r) {
      if (r.item != null && this.look.get() == Tracker.Look.ICONS) {
         ItemStack made = this.heads.get(r.item);
         if (made != null) {
            return made;
         } else {
            made = itemFor(r.item);
            if (made != null) {
               this.heads.put(r.item, made);
            }

            return made;
         }
      } else {
         return null;
      }
   }

   public static ItemStack itemFor(String item) {
      if (item.equalsIgnoreCase("Goop")) {
         ItemStack goop = new ItemStack(Items.SLIME_BALL);
         goop.set(DataComponents.CUSTOM_NAME, Component.literal("Goop"));
         return goop;
      } else {
         ItemStack found = ProfileItems.icon(item);
         if (found != null && found.is(Items.PLAYER_HEAD) && !found.has(DataComponents.PROFILE)) {
            String id = Catalog.id(item);
            String texture = id == null ? null : Market.head(id);
            if (texture == null) {
               return null;
            } else {
               ItemStack made = found.copy();
               ProfileItems.skin(made, texture);
               return made;
            }
         } else {
            return found;
         }
      }
   }

   private static String dropLabel(Tracker.Row r) {
      String color = DropColours.of(r.item);
      return (color != null && !color.isEmpty() ? color : "§7") + r.item + " §8x§7" + r.count;
   }

   private int[] measure(List<Tracker.Row> rows) {
      Font font = Minecraft.getInstance().font;
      int w = Math.max(this.look.get() == Tracker.Look.ICONS ? 100 : 130, font.width(this.title()) + 16);
      int h = 22;

      for (Tracker.Row r : rows) {
         if (r.label == null) {
            h += 5;
         } else {
            ItemStack stack = this.icon(r);
            int left = stack != null ? 12 + font.width("x" + r.count) : font.width(r.item != null ? dropLabel(r) : r.label);
            w = Math.max(w, left + font.width(r.value) + 24);
            h += 11;
         }
      }

      return new int[]{w, h};
   }

   @Override
   public Hud.Layout prepare(boolean sample) {
      if (!this.showing(sample) || !sample && Gamble.holding()) return null;
      var rows = this.rows(sample);
      int[] size = this.measure(rows);
      return new Hud.Layout(size, (g, x, y) -> drawRows(g, x, y, rows, size));
   }

   private void write(GuiGraphicsExtractor g, Font font, String s, int x, int y, int color) {
      if (!this.rgb.on()) {
         Draw.text(g, font, s, x, y, color);
      } else {
         for (String letter : s.replaceAll("§.", "").split("")) {
            Draw.text(g, font, letter, x, y, RgbEverything.color(x, y) | 0xFF000000);
            x += font.width(letter);
         }
      }
   }

   private void drawRows(GuiGraphicsExtractor g, int x, int y, List<Row> rows, int[] size) {
      Font font = Minecraft.getInstance().font;
      HudStyle.panel(g, x, y, size[0], size[1]);
      if (this.outline.on()) {
         HudStyle.ring(
            g, x, y, size[0], size[1], (px, py) -> this.outlineRgb.on() ? RgbEverything.color(px, py) | 0xFF000000 : this.outlineColor.argb() | 0xFF000000
         );
      }

      this.write(g, font, this.title(), x + 8, y + 5, this.titleColor.argb());
      if (Hud.boxed()) {
         Draw.rect(g, x + 8, y + 16, size[0] - 16, 1, 1090519039);
      }

      int ry = y + 20;

      for (Tracker.Row r : rows) {
         if (r.label == null) {
            if (Hud.boxed()) {
               Draw.rect(g, x + 8, ry + 1, size[0] - 16, 1, 1090519039);
            }

            ry += 5;
         } else {
            ItemStack stack = this.icon(r);
            if (stack != null) {
               g.pose().pushMatrix();
               g.pose().translate(x + 8, ry - 1);
               g.pose().scale(0.625F, 0.625F);
               g.item(stack, 0, 0);
               g.pose().popMatrix();
               this.write(g, font, "x" + r.count, x + 20, ry, this.textColor.argb());
            } else {
               this.write(g, font, r.item != null ? dropLabel(r) : r.label, x + 8, ry, this.textColor.argb());
            }

            int width = font.width(this.rgb.on() ? r.value.replaceAll("§.", "") : r.value);
            this.write(g, font, r.value, x + size[0] - 8 - width, ry, r.color);
            ry += 11;
         }
      }
   }

   static enum Look {
      TEXT("Text"),
      ICONS("Icons");

      final String label;

      private Look(String label) {
         this.label = label;
      }

      @Override
      public String toString() {
         return this.label;
      }
   }

   record Row(String label, String value, int color, String item, int count) {
      Row(String label, String value, int color) {
         this(label, value, color, null, 0);
      }

      static Tracker.Row divider() {
         return new Tracker.Row(null, "", 0);
      }
   }

   static final class Stats {
      Map<String, Integer> counts = new LinkedHashMap<>();
      Map<String, Integer> drops = new LinkedHashMap<>();
      long activeMs;

      int count(String key) {
         return this.counts.getOrDefault(key, 0);
      }
   }

   static enum View {
      SESSION("This session"),
      TOTAL("All time");

      final String label;

      private View(String label) {
         this.label = label;
      }

      @Override
      public String toString() {
         return this.label;
      }
   }
}
