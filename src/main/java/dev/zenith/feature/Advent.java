package dev.zenith.feature;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.channel.ZenithLine;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.Meow;
import dev.zenith.core.Text;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudEditorScreen;
import dev.zenith.ui.HudStyle;
import dev.zenith.ui.Theme;
import dev.zenith.ui.Toasts;
import dev.zenith.ui.ZenithScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterTick;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

public final class Advent {
   private static final Pattern PROGRESS = Pattern.compile("^(.*?[A-Za-z)])[^A-Za-z0-9]*?\\s*([\\d,]+)\\s*/\\s*([\\d,]+)\\s*$");
   private static final Pattern BAR = Pattern.compile("^([\\d,]+)\\s*/\\s*([\\d,]+)[^A-Za-z0-9]*?\\s*\\d{1,3}%$");
   private static final Pattern CLAIM_BY = Pattern.compile("(?:Claim|Open your present) through ([A-Z][a-z]+ \\d{1,2})");
   private static final Pattern DAY = Pattern.compile("Day (\\d{1,2})");
   private static final Pattern DAYS = Pattern.compile("(\\d{1,3})\\s*/\\s*(\\d{1,3})");
   private static final Pattern DOWN = Pattern.compile("(?:THE )?([A-Z][A-Z ]+?) DOWN!");
   private static String pendingBoss;
   private static long pendingAt;
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static Map<String, Advent.Present> presents = new LinkedHashMap<>();
   private static boolean dirty;
   private static long savedAt;
   private static long syncAskedAt = -1L;
   private static long lastSync;
   private static long killSince = -1L;
   private static int syncWindow = -1;
   private static long lastScreenAt;
   private static long lastSignAt;
   private static ClientLevel syncLevel;
   private static long swappedAt;
   private static boolean swapCheck;
   private static final long SETTLE_AFTER_SWAP = 3000L;
   private static final long ASK_AGAIN_AFTER_SWAP = 12000L;
   private static long askAgainAt;
   private static List<ItemStack> syncItems;
   private static int syncTop;
   private static long syncReadAt;
   private static final long FILL_WAIT = 700L;
   private static final long ANSWER_WAIT = 6000L;
   private static long todayAskedAt;
   private static boolean killedSince;
   private static final long MINING_EVERY = 8000L;
   private static final long MINING_LINGERS = 12000L;
   private static long minedAt = -12000L;
   private static long syncClosedAt = -1L;
   private static final Pattern SLAYER_SLAIN = Pattern.compile("(?i)NICE!\\s*SLAYER BOSS SLAIN!");
   private static final Pattern QUEST_DONE = Pattern.compile(
      "(?i)^[^\\p{L}\\p{N}\\[\\]:]*Advent quest complete[d!]*:?\\s*(.+?)(?:\\s*\\(Day (\\d{1,2})\\))?\\s*$"
   );

   static LocalDate due(Advent.Present p) {
      if (!p.claimed && p.claimBy != null && !p.claimBy.isEmpty()) {
         try {
            LocalDate today = LocalDate.now();
            String[] parts = p.claimBy.split(" ");
            LocalDate date = LocalDate.of(today.getYear(), Month.valueOf(parts[0].toUpperCase(Locale.ROOT)), Integer.parseInt(parts[1]));
            if (date.isBefore(today.minusMonths(6L))) {
               return date.plusYears(1L);
            } else {
               return date.isAfter(today.plusMonths(6L)) ? date.minusYears(1L) : date;
            }
         } catch (RuntimeException var4) {
            return null;
         }
      } else {
         return null;
      }
   }

   static String dueLabel(Advent.Present p) {
      LocalDate date = due(p);
      if (date == null) {
         return "";
      } else {
         long left = ChronoUnit.DAYS.between(LocalDate.now(), date);
         if (left < 0L) {
            return "§8gift expired";
         } else if (left == 0L) {
            long minutes = (Duration.between(LocalDateTime.now(), date.plusDays(1L).atStartOfDay()).getSeconds() + 59L) / 60L;
            return "§cdue in " + (minutes >= 60L ? minutes / 60L + "h " + minutes % 60L + "m" : Math.max(1L, minutes) + "m");
         } else {
            String when = date.getMonth().getDisplayName(TextStyle.SHORT, Locale.US) + " " + date.getDayOfMonth();
            return (left == 1L ? "§6" : (left <= 3L ? "§e" : "§a")) + "due " + when;
         }
      }
   }

   private Advent() {
   }

   private static Path file() {
      return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("advent.json");
   }

   public static void init() {
      load();
      ScreenEvents.AFTER_INIT.register((AfterInit)(mc, screen, w, h) -> {
         if (screen instanceof AbstractContainerScreen<?> container) {
            if (Text.plain(screen.getTitle()).toLowerCase(Locale.ROOT).contains("advent calendar")) {
               int[] ticks = new int[]{0};
               ScreenEvents.afterTick(screen).register((AfterTick)s -> {
                  if (ticks[0]++ % 10 == 0) {
                     read(container);
                  }
               });
            }
         }
      });
      ZenithChannel.listen("kill", kill -> {
         if (!TestMode.running()) {
            killed(kill);
         }
      });
      ZenithChannel.listen("advent", Advent::today);
      ClientTickEvents.END_CLIENT_TICK.register(Advent::tick);
      Chat.listen(l -> {
         String t = l.text().replaceAll("§.", "").trim();
         if (!Chat.fromPlayer(t) && (t.startsWith("Warping to ") || t.startsWith("Sending you to "))) {
            swapped(Util.getMillis());
         }
      });
      Chat.listen(line -> {
         if (!TestMode.running()) {
            chat(line.text());
         }
      });
      Hud.register(new Advent.AdventHud());
   }

   public static Map<String, Advent.Present> presents() {
      return presents;
   }

   public static void clear() {
      presents = new LinkedHashMap<>();
      dirty = true;
   }

   private static List<String> lore(ItemStack stack) {
      List<String> out = new ArrayList<>();
      ItemLore lore = (ItemLore)stack.get(DataComponents.LORE);
      if (lore != null) {
         for (Component c : lore.lines()) {
            out.add(Text.plain(c).trim());
         }
      }

      return out;
   }

   private static void read(AbstractContainerScreen<?> screen) {
      List<ItemStack> items = new ArrayList<>();

      for (Slot sl : screen.getMenu().slots) {
         items.add(sl.getItem());
      }

      read(items);
   }

   private static void read(List<ItemStack> slots) {
      int own = slots.size() - 36;
      boolean any = false;

      for (int i = 0; i < own; i++) {
         ItemStack stack = slots.get(i);
         if (!stack.isEmpty()) {
            String name = Text.plain(stack.getHoverName()).trim();
            List<String> lore = lore(stack);
            Advent.Present p = parse(name, lore);
            if (p != null) {
               Advent.Present was = presents.get(p.key);
               if (was != null && !p.claimed) {
                  for (Advent.Quest q : p.quests) {
                     if (q.done()) {
                        for (Advent.Quest o : was.quests) {
                           if (o.name.equals(q.name) && !o.done()) {
                              completed(p.day, q.name);
                           }
                        }
                     }
                  }
               }

               presents.put(p.key, p);
               any = true;
            }
         }
      }

      if (any) {
         sort();
         dirty = true;
      }
   }

   public static Advent.Present parse(String name, List<String> lore) {
      String lowerName = name.toLowerCase(Locale.ROOT);
      boolean today = lowerName.startsWith("next day in");
      if (!today && !lowerName.contains("present")) {
         return null;
      } else {
         Advent.Present p = new Advent.Present();
         p.readAt = System.currentTimeMillis();
         if (today) {
            p.key = "today";
            p.title = "Today";
            p.day = 0;
         } else {
            Matcher d = DAY.matcher(name);
            boolean hasDay = d.find();
            p.day = hasDay ? Integer.parseInt(d.group(1)) : 99;
            p.key = hasDay ? "day" + p.day : name.toLowerCase(Locale.ROOT);
            p.title = name;
         }

         String heading = "";

         for (String line : lore) {
            String l = line.toLowerCase(Locale.ROOT);
            Matcher by = CLAIM_BY.matcher(line);
            if (by.find()) {
               p.claimBy = by.group(1);
            }

            if (l.contains("medium reward pool")) {
               p.type = "medium";
            } else if (l.contains("special reward pool")) {
               p.type = "special";
            }

            if (l.endsWith("present") && (l.startsWith("daily") || l.startsWith("medium") || l.startsWith("special"))) {
               p.type = line.substring(0, line.indexOf(32)).toLowerCase(Locale.ROOT);
            }

            if ((l.startsWith("complete all") || l.startsWith("finish all")) && l.contains(" by ")) {
               p.deadline = line.substring(l.indexOf(" by ") + 4).replace(".", "").trim();
            }

            if (l.contains("quests completed") || l.contains("reward expired")) {
               p.claimed = true;
            }

            if (l.contains("claimed") && !l.startsWith("presents claimed")
               || l.contains("already opened")
               || l.contains("you opened")
               || l.contains("present opened")
               || l.contains("already yours")) {
               p.claimed = true;
            }

            if (l.startsWith("presents claimed")) {
               Matcher days = DAYS.matcher(l);
               if (days.find()) {
                  p.daysDone = Integer.parseInt(days.group(1));
                  p.daysTotal = Integer.parseInt(days.group(2));
               }
            } else {
               Matcher bar = BAR.matcher(line);
               if (bar.matches()) {
                  int cur = (int)Text.number(bar.group(1));
                  int target = (int)Text.number(bar.group(2));
                  if (target > 0 && !heading.isEmpty()) {
                     p.quests.add(new Advent.Quest(heading, cur, target));
                  }

                  heading = "";
               } else {
                  Matcher m = PROGRESS.matcher(line);
                  if (!m.matches()) {
                     if (!line.isEmpty() && !line.endsWith(".")) {
                        heading = line;
                     }
                  } else {
                     String qn = m.group(1).trim();
                     int cur = (int)Text.number(m.group(2));
                     int target = (int)Text.number(m.group(3));
                     if (target > 0 && !qn.isEmpty()) {
                        p.quests.add(new Advent.Quest(qn, cur, target));
                     }
                  }
               }
            }
         }

         if (p.type.isEmpty()) {
            if (lowerName.contains("medium")) {
               p.type = "medium";
            } else if (lowerName.contains("special")) {
               p.type = "special";
            } else if (!today) {
               p.type = "daily";
            }
         }

         return p.quests.isEmpty() && !p.claimed && p.daysTotal == 0 ? null : p;
      }
   }

   private static void sort() {
      List<Advent.Present> list = new ArrayList<>(presents.values());
      list.sort((a, b) -> a.day != b.day ? Integer.compare(a.day, b.day) : a.key.compareTo(b.key));
      Map<String, Advent.Present> m = new LinkedHashMap<>();

      for (Advent.Present p : list) {
         m.put(p.key, p);
      }

      presents = m;
   }

   private static boolean active() {
      if (!Config.get().adventTracker) {
         return false;
      } else {
         for (Advent.Present p : presents.values()) {
            if (!p.done()) {
               return true;
            }
         }

         return false;
      }
   }

   private static void swapped(long now) {
      swappedAt = now;
      askAgainAt = now + 12000L;
      swapCheck = !presents.isEmpty() && Config.get().adventTracker;
   }

   private static void syncTick(Minecraft mc, long now) {
      Config c = Config.get();
      if (syncAskedAt > 0L && syncWindow < 0 && now - syncAskedAt > 6000L) {
         syncAskedAt = -1L;
      }

      if (mc.screen != null) {
         lastScreenAt = now;
      }

      if (mc.screen instanceof AbstractSignEditScreen) {
         lastSignAt = now;
      }

      if (now - lastSignAt >= 5000L && now - lastScreenAt >= 2500L) {
         if (!swapCheck || now - swappedAt >= 3000L) {
            if (ZenithChannel.on() && !otherDaysOpen()) {
               swapCheck = false;
            } else if (c.adventSync
               && !Afk.active()
               && syncAskedAt <= 0L
               && mc.screen == null
               && mc.getConnection() != null
               && (Area.server() != null || swapCheck && now - swappedAt > 8000L)) {
               long every = now - minedAt < 12000L && miningQuest() ? 8000L : Math.max(15, c.adventSyncSecs) * 1000L;
               boolean afterKills = killSince > 0L && now - killSince > 6000L && now - lastSync > 15000L;
               if (swapCheck || afterKills || now - lastSync >= every) {
                  swapCheck = false;
                  lastSync = now;
                  killSince = -1L;
                  syncAskedAt = now;
                  mc.getConnection().sendCommand("advent");
               }
            }
         }
      }
   }

   private static LocalDate serverDay() {
      return LocalDate.now(ZoneId.of("America/Chicago"));
   }

   private static boolean otherDaysOpen() {
      int today = serverDay().getDayOfMonth();
      return presents.values().stream().anyMatch(p -> !p.key.equals("today") && p.day < today && !p.done());
   }

   private static void askToday(long now) {
      Config c = Config.get();
      if (c.adventTracker && c.adventSync && serverDay().getMonth() == Month.DECEMBER) {
         boolean soon = killedSince || now - minedAt < 12000L && miningQuest();
         if (now - todayAskedAt >= (soon ? 10000L : Math.max(15, c.adventSyncSecs) * 1000L) && ZenithChannel.request("advent")) {
            todayAskedAt = now;
            killedSince = false;
         }
      }
   }

   static void today(ZenithLine line) {
      if (Config.get().adventTracker && line.data().get("quests") instanceof JsonArray quests && !quests.isEmpty()) {
         int day = LocalDate.parse(line.text("day")).getDayOfMonth();
         Advent.Present p = presents.computeIfAbsent("day" + day, key -> {
            Advent.Present fresh = new Advent.Present();
            fresh.key = key;
            fresh.title = "Day " + day + " Present";
            fresh.type = "daily";
            fresh.day = day;
            return fresh;
         });
         p.readAt = System.currentTimeMillis();

         for (JsonElement each : quests) {
            if (each.isJsonObject()) {
               ZenithLine quest = new ZenithLine("quest", each.getAsJsonObject());
               String name = quest.text("name");
               Advent.Quest known = p.quests.stream().filter(q -> sameQuest(q.name, name)).findFirst().orElse(null);
               if (known == null) {
                  p.quests.add(new Advent.Quest(name, quest.count("progress"), quest.count("goal")));
               } else {
                  boolean was = known.done();
                  known.cur = quest.count("progress");
                  known.target = quest.count("goal");
                  if (!was && known.done()) {
                     completed(day, known.name);
                  }
               }
            }
         }

         sort();
         dirty = true;
      }
   }

   private static void noteMining(Minecraft mc, long now) {
      if (mc.level != null && mc.screen == null && mc.options.keyAttack.isDown() && mc.hitResult instanceof BlockHitResult hit) {
         BlockState state = mc.level.getBlockState(hit.getBlockPos());
         if (state.is(Blocks.END_STONE) || state.is(Blocks.OBSIDIAN)) {
            minedAt = now;
         }
      }
   }

   private static boolean miningQuest() {
      for (Advent.Present p : presents.values()) {
         if (!p.claimed) {
            for (Advent.Quest q : p.quests) {
               String name = q.name.toLowerCase(Locale.ROOT);
               if (!q.done() && (name.contains("excavator") || name.contains("node") || name.startsWith("mine"))) {
                  return true;
               }
            }
         }
      }

      return false;
   }

   public static boolean checking() {
      return syncAskedAt > 0L && (syncWindow >= 0 || Util.getMillis() - syncAskedAt < 6000L);
   }

   public static boolean syncOpen(int containerId, Component title, int slots) {
      if (syncWindow >= 0 && !Text.plain(title).toLowerCase(Locale.ROOT).contains("advent")) {
         syncFinish(false);
         return false;
      } else if (syncAskedAt < 0L || Util.getMillis() - syncAskedAt > 6000L) {
         return false;
      } else if (Minecraft.getInstance().screen instanceof AbstractSignEditScreen) {
         return false;
      } else if (!Text.plain(title).toLowerCase(Locale.ROOT).contains("advent")) {
         return false;
      } else {
         syncWindow = containerId;
         syncTop = slots;
         return true;
      }
   }

   public static boolean syncContent(int containerId, List<ItemStack> items) {
      if (containerId == syncWindow && syncWindow >= 0) {
         syncItems = new ArrayList<>(Collections.nCopies(syncTop + 36, ItemStack.EMPTY));

         for (int i = 0; i < Math.min(items.size(), syncTop); i++) {
            syncItems.set(i, items.get(i));
         }

         syncReadAt = Util.getMillis() + 700L;
         return true;
      } else {
         return false;
      }
   }

   private static void syncFinish(boolean close) {
      if (syncItems != null) {
         read(syncItems);
      }

      Minecraft mc = Minecraft.getInstance();
      if (close && syncWindow >= 0 && mc.getConnection() != null) {
         mc.getConnection().send(new ServerboundContainerClosePacket(syncWindow));
      }

      syncItems = null;
      syncWindow = -1;
      syncAskedAt = -1L;
      syncClosedAt = Util.getMillis();
   }

   public static boolean syncMuting() {
      long now = Util.getMillis();
      return syncAskedAt > 0L && now - syncAskedAt < 6000L || syncClosedAt > 0L && now - syncClosedAt < 800L;
   }

   public static boolean syncSlot(int containerId, int slot, ItemStack stack) {
      if (syncWindow >= 0 && containerId == syncWindow) {
         if (syncItems != null && slot >= 0 && slot < syncItems.size()) {
            syncItems.set(slot, stack);
            syncReadAt = Util.getMillis() + 700L;
         }

         return true;
      } else {
         return false;
      }
   }

   private static void tick(Minecraft mc) {
      long now = Util.getMillis();
      if (dirty && now - savedAt > 3000L) {
         save();
      }

      if (mc.level != null && mc.player != null) {
         if (mc.level != syncLevel) {
            syncLevel = mc.level;
            swapped(now);
         }

         if (syncWindow >= 0 && now >= syncReadAt) {
            syncFinish(true);
         }

         if (askAgainAt > 0L && now >= askAgainAt && !swapCheck && syncAskedAt < 0L) {
            askAgainAt = 0L;
            swapCheck = !presents.isEmpty() && Config.get().adventTracker;
            swappedAt = now - 3000L;
         }

         noteMining(mc, now);
         askToday(now);
         if (swapCheck || active()) {
            syncTick(mc, now);
         }
      }
   }

   private static void killed(ZenithLine kill) {
      String mob = kill.text("name") + " / " + kill.text("mob").replace('_', ' ');
      if (active() && !isBoss(mob)) {
         event(mob, false);
         killedSince = true;
         if (killSince < 0L) {
            killSince = Util.getMillis();
         }
      }
   }

   private static boolean isBoss(String name) {
      String l = name.toLowerCase(Locale.ROOT);
      return l.contains("endstone protector") || l.contains("dragon") || l.contains("warden");
   }

   private static void chat(String text) {
      String t = text.trim();
      Matcher done = QUEST_DONE.matcher(t);
      if (done.find() && Config.get().adventTracker) {
         String quest = done.group(1).trim();
         int day = done.group(2) == null ? -1 : Integer.parseInt(done.group(2));
         boolean known = false;

         for (Advent.Present p : presents.values()) {
            if (day <= 0 || p.day == day) {
               for (Advent.Quest q : p.quests) {
                  if (sameQuest(q.name, quest)) {
                     known = true;
                     if (!q.done()) {
                        q.cur = q.target;
                        dirty = true;
                        completed(p.day, q.name);
                     }
                  }
               }
            }
         }

         if (!known) {
            completed(day, quest);
         }
      } else if (active()) {
         if (SLAYER_SLAIN.matcher(t).find()) {
            event("slayer boss", true);
         } else {
            Matcher m = DOWN.matcher(t);
            if (m.find()) {
               pendingBoss = title(m.group(1));
               pendingAt = Util.getMillis();
            }

            if (pendingBoss != null && t.contains("Your Damage:")) {
               if (Util.getMillis() - pendingAt < 5000L) {
                  event(pendingBoss, false);
               }

               pendingBoss = null;
            } else if (!m.find(0)) {
               if (t.toLowerCase(Locale.ROOT).contains("dungeon cleared!")) {
                  event("dungeon run", true);
               }
            }
         }
      }
   }

   private static String title(String upper) {
      StringBuilder b = new StringBuilder();

      for (String w : upper.trim().toLowerCase(Locale.ROOT).split(" ")) {
         if (!w.isEmpty()) {
            if (!b.isEmpty()) {
               b.append(' ');
            }

            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
         }
      }

      return b.toString();
   }

   public static String target(String quest) {
      String l = quest.toLowerCase(Locale.ROOT).trim();
      if (l.contains("spawned") && l.contains("special zealot")) {
         return "#special zealot";
      } else if (!l.contains("dungeon") || !l.contains("run") && !l.contains("complet")) {
         if (l.contains("slayer") && l.contains("boss")) {
            return "#slayer boss";
         } else {
            l = l.replaceAll("\\b(slain|kills|killed|defeated|killed by you)\\b", "").trim();
            StringBuilder b = new StringBuilder();

            for (String w : l.split("\\s+")) {
               if (!w.isEmpty()) {
                  if (w.endsWith("s") && !w.endsWith("ss") && w.length() > 3) {
                     w = w.substring(0, w.length() - 1);
                  }

                  if (!b.isEmpty()) {
                     b.append(' ');
                  }

                  b.append(w);
               }
            }

            return b.toString();
         }
      } else {
         return "#dungeon run";
      }
   }

   private static boolean counts(String t, String w) {
      return (" " + w + " ").contains(" " + t + " ") ? true : t.equals("enderman") && (w.contains("zealot") || w.contains("bruiser"));
   }

   private static void event(String what, boolean special) {
      String w = what.toLowerCase(Locale.ROOT);
      boolean hit = false;

      for (Advent.Present p : presents.values()) {
         if (!p.claimed) {
            for (Advent.Quest q : p.quests) {
               if (!q.done()) {
                  String t = target(q.name);
                  boolean matches = special ? t.equals("#" + w) : !t.startsWith("#") && !t.isEmpty() && counts(t, w);
                  if (matches && q.cur + 1 < q.target) {
                     q.cur++;
                     hit = true;
                  }
               }
            }
         }
      }

      if (hit) {
         dirty = true;
      }
   }

   static boolean sameQuest(String calendar, String said) {
      String a = calendar.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim();
      String b = said.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim();
      return !a.isEmpty() && !b.isEmpty() && (a.equals(b) || a.startsWith(b) || b.startsWith(a));
   }

   private static void completed(int day, String quest) {
      Config c = Config.get();
      if (c.adventToasts) {
         Toasts.show("§b❄ §fAdvent quest complete: §a" + quest + (day > 0 ? " §7(Day " + day + ")" : ""), -8530948);
      }

      if (c.adventConfetti) {
         Social.confetti();
         Minecraft mc = Minecraft.getInstance();
         Meow.orPlay(SoundEvents.PLAYER_LEVELUP, 0.7F, 1.6F);
      }
   }

   private static void load() {
      try {
         Path f = file();
         if (!Files.exists(f)) {
            return;
         }

         Map<String, Advent.Present> m = (Map<String, Advent.Present>)GSON.fromJson(
            Files.readString(f), (new TypeToken<LinkedHashMap<String, Advent.Present>>() {}).getType()
         );
         if (m != null) {
            presents = m;
         }
      } catch (Exception var2) {
         Zenith.LOG.warn("Couldn't read advent.json", var2);
      }
   }

   private static void save() {
      dirty = false;
      savedAt = Util.getMillis();

      try {
         Path f = file();
         Files.createDirectories(f.getParent());
         Files.writeString(f, GSON.toJson(presents));
      } catch (Exception var1) {
         Zenith.LOG.warn("Couldn't save advent.json", var1);
      }
   }

   public static List<Advent.Present> shown() {
      Config c = Config.get();
      List<Advent.Present> out = new ArrayList<>();

      for (Advent.Present p : presents.values()) {
         if ((!p.done() || !c.adventHideDone) && !c.adventHidden.contains(p.key) && (!p.key.equals("today") || !sameAsADay(p))) {
            out.add(p);
         }
      }

      if (c.adventSortDue) {
         LocalDate today = LocalDate.now();
         out.sort(Comparator.comparing(px -> {
            LocalDate date = px.key.equals("today") ? today.plusDays(1L) : due(px);
            return date != null && !date.isBefore(today) ? date : LocalDate.MAX;
         }));
      }

      return out;
   }

   private static boolean sameAsADay(Advent.Present today) {
      Set<String> t = new HashSet<>();

      for (Advent.Quest q : today.quests) {
         t.add(q.name.toLowerCase(Locale.ROOT));
      }

      for (Advent.Present p : presents.values()) {
         if (p != today && p.quests.size() == t.size()) {
            Set<String> o = new HashSet<>();

            for (Advent.Quest q : p.quests) {
               o.add(q.name.toLowerCase(Locale.ROOT));
            }

            if (o.equals(t)) {
               return true;
            }
         }
      }

      return false;
   }

   static String label(Advent.Present p) {
      if (p.key.equals("today")) {
         return "Today";
      } else {
         String type = !p.type.isEmpty() && !p.type.equals("daily") ? " §7(" + p.type + ")" : "";
         return (p.day < 99 ? "Day " + p.day : p.title) + type;
      }
   }

   public static String menuLabel(Advent.Present p) {
      String due = dueLabel(p);
      return Text.plain(label(p)) + (p.deadline.isEmpty() ? "" : " · by " + p.deadline) + (due.isEmpty() ? "" : " · " + Text.plain(Component.literal(due)));
   }

   private static final class AdventHud implements Hud.Element {
      @Override
      public boolean switchedOn() {
         return Config.get().adventHud;
      }

      @Override
      public String id() {
         return "advent";
      }

      @Override
      public String name() {
         return "Advent quests";
      }

      @Override
      public float defaultX() {
         return 0.005F;
      }

      @Override
      public float defaultY() {
         return 0.5F;
      }

      private List<Advent.AdventHud.Row> rows(boolean sample) {
         List<Advent.AdventHud.Row> rows = new ArrayList<>();
         if (sample) {
            rows.add(new Advent.AdventHud.Row("§6Day 2", "§edue Dec 7", true));
            rows.add(new Advent.AdventHud.Row("§fEnderman slain", "§e11§7/3,000", false));
            rows.add(new Advent.AdventHud.Row("§aSpecial Zealots spawned", "§a5 ✔", false));
            return rows;
         } else {
            Minecraft mc = Minecraft.getInstance();
            Config c = Config.get();
            if (c.adventTracker
               && c.adventHud
               && !mc.options.hideGui
               && mc.player != null
               && !(mc.screen instanceof ZenithScreen)
               && !(mc.screen instanceof HudEditorScreen)) {
               Advent.Present today = Advent.presents.get("today");
               boolean days = today != null && today.daysTotal > 0 && !Advent.shown().isEmpty();
               if (days) {
                  rows.add(new Advent.AdventHud.Row("§bDays completed", "§e" + today.daysDone + "§7/" + today.daysTotal, true));
               }

               for (Advent.Present p : Advent.shown()) {
                  rows.add(
                     new Advent.AdventHud.Row(
                        (p.done() ? "§a" : (p.type.equals("special") ? "§d" : (p.type.equals("medium") ? "§9" : "§6")))
                           + Advent.label(p)
                           + (p.done() ? " §a✔" : ""),
                        !Advent.dueLabel(p).isEmpty() ? Advent.dueLabel(p) : (p.deadline.isEmpty() ? "" : "§7by " + p.deadline.replace("December ", "Dec ")),
                        true
                     )
                  );
                  if (!p.claimed) {
                     for (Advent.Quest q : p.quests) {
                        if ((!q.done() || !c.adventHideDoneQuests) && (!days || !q.name.equalsIgnoreCase("Quest days completed"))) {
                           rows.add(
                              new Advent.AdventHud.Row(
                                 (q.done() ? "§a" : "§f") + q.name, q.done() ? "§a" + num(q.target) + " ✔" : "§e" + num(q.cur) + "§7/" + num(q.target), false
                              )
                           );
                        }
                     }
                  }
               }

               if (allDone(c)) {
                  if (rows.isEmpty() && today != null && today.daysTotal > 0) {
                     rows.add(new Advent.AdventHud.Row("§bDays completed", "§e" + today.daysDone + "§7/" + today.daysTotal, true));
                  }

                  rows.add(new Advent.AdventHud.Row("§aAll quests completed for now!", "", false));
               }

               return rows;
            } else {
               return rows;
            }
         }
      }

      private static boolean allDone(Config c) {
         return !Advent.presents.isEmpty() && Advent.presents.values().stream().filter(p -> !c.adventHidden.contains(p.key)).allMatch(Advent.Present::done);
      }

      private static String num(int n) {
         return String.format(Locale.ROOT, "%,d", n);
      }

      @Override
      public int[] size(boolean sample) {
         List<Advent.AdventHud.Row> rows = this.rows(sample);
         if (rows.isEmpty()) {
            return null;
         } else {
            Font font = Minecraft.getInstance().font;
            int w = font.width("❄ Advent Calendar");

            for (Advent.AdventHud.Row r : rows) {
               w = Math.max(w, font.width(r.left()) + font.width(r.right()) + 18);
            }

            return new int[]{w + 12, 16 + rows.size() * 10 + 4};
         }
      }

      @Override
      public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
         int[] s = this.size(sample);
         if (s != null) {
            Font font = Minecraft.getInstance().font;
            HudStyle.panel(g, x, y, s[0], s[1]);
            Draw.text(g, font, "❄ Advent Calendar", x + 6, y + 5, HudStyle.accent(x, y));
            int ry = y + 17;

            for (Advent.AdventHud.Row r : this.rows(sample)) {
               Draw.text(g, font, r.left(), x + (r.head() ? 6 : 10), ry, Theme.TEXT);
               Draw.text(g, font, r.right(), x + s[0] - 6 - font.width(r.right()), ry, Theme.TEXT);
               ry += 10;
            }
         }
      }

      private record Row(String left, String right, boolean head) {
      }
   }

   public static final class Present {
      public String key;
      public String title;
      public String type = "";
      public String deadline = "";
      public String claimBy = "";
      public int day;
      public boolean claimed;
      public int daysDone;
      public int daysTotal;
      public List<Advent.Quest> quests = new ArrayList<>();
      public long readAt;

      public boolean done() {
         if (this.claimed) {
            return true;
         } else if (this.quests.isEmpty()) {
            return this.daysTotal > 0;
         } else {
            boolean other = false;

            for (Advent.Quest q : this.quests) {
               if (!q.name.equalsIgnoreCase("Quest days completed")) {
                  other = true;
                  if (!q.done()) {
                     return false;
                  }
               }
            }

            return other || this.daysTotal > 0 || this.quests.stream().allMatch(Advent.Quest::done);
         }
      }
   }

   public static final class Quest {
      public String name;
      public int cur;
      public int target;

      Quest(String name, int cur, int target) {
         this.name = name;
         this.cur = cur;
         this.target = target;
      }

      public boolean done() {
         return this.cur >= this.target;
      }
   }
}
