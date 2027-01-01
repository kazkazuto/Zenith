package dev.zenith.feature.scene;

import dev.zenith.Zenith;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.channel.ZenithLine;
import dev.zenith.core.Text;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Drops;
import dev.zenith.core.Feature;
import dev.zenith.core.GroundLoot;
import dev.zenith.core.LootFeed;
import dev.zenith.core.LootPreferences;
import dev.zenith.core.LootLines;
import dev.zenith.core.Sounds;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.price.DropPrices;
import dev.zenith.feature.price.DropTable;
import dev.zenith.feature.price.Tracker;
import dev.zenith.feature.price.CraftPrice;
import dev.zenith.feature.price.ItemValue;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.setting.TextSetting;
import dev.zenith.ui.Toasts;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class Gamble extends Feature {
   private static final long COLLECT = 600L;
   private static final long SKIP_HOLD = 400L;
   private static final long READ = 1000L;
   private static final long FADE = 320L;
   private static final int ROWS = 3;
   private static final int PRIZES = 9;
   private static final int HUGE = 500;
   private static final Pattern REWARD = Pattern.compile("^\\s*([\\d,]{1,9})× (.+?)\\s*$");
   private static final Set<String> LOUD = Set.of(
      "minecraft:entity.player.levelup",
      "minecraft:ui.toast.challenge_complete",
      "minecraft:entity.ender_dragon.growl",
      "minecraft:entity.experience_orb.pickup",
      "minecraft:block.note_block.pling",
      "minecraft:block.note_block.chime",
      "minecraft:entity.wither.spawn",
      "minecraft:item.totem.use"
   );
   private static Gamble instance;
   private final Map<GambleEvent, ChoiceSetting<Gamble.Style>> styles = new EnumMap<>(GambleEvent.class);
   private final IntSetting seconds;
   private final IntSetting size;
   private final IntSetting volume;
   private final ChoiceSetting<Gamble.Busts> busts;
   private final TextSetting least;
   private final BoolSetting guard;
   private final ChoiceSetting<Gamble.Rarity> rarity;
   private GambleEvent event;
   private String boss = "";
   private String lastDragon = "";
   private long lastDragonAt;
   private Gamble.Style style = Gamble.Style.REEL;
   private GambleSpin[] spins = new GambleSpin[0];
   private List<String> pool = List.of();
   private List<String> prizes = List.of();
   private LootFeed.Loot best;
   private Gamble.Outcome outcome = Gamble.Outcome.BUST;
   private long begun;
   private long spinning;
   private long landed;
   private long held;
   private long before;
   private long seed;
   private long readUntil;
   private boolean preview;
   private boolean scene;
   private boolean revealed;
   private boolean released;
   private boolean readingNext;
   private int opened;
   private int nextOpened;
   private final List<LootFeed.Loot> loot = new ArrayList<>();
   private final List<LootFeed.Loot> late = new ArrayList<>();
   private final List<LootFeed.Loot> next = new ArrayList<>();
   private final List<Component> lines = new ArrayList<>();
   /** A roll line ("5.8 → Warden Core (✯ ... | 1/19)") comes before the gamble starts: held here so it can't give the drop away. */
   // Mayor rolls can precede the kill packet or belong to a second, queued spin.
   private final java.util.ArrayDeque<Early> mayor = new java.util.ArrayDeque<>();
   static boolean mayorRoll(String text) {
      return (text.startsWith("HOARDFALL ") || text.startsWith("[Debug] HOARDFALL "))
         && (text.contains("→") || text.contains("Roll ") || text.contains("»") || text.contains("HIT"));
   }

   static boolean mayorReady(long age,boolean secret) { return age>=3000 && !secret; }

   private final List<Gamble.Early> early = new ArrayList<>();
   /** Any roll line, hit or miss, while a gamble is up: they belong to this kill and wait for the landing too. */
   private static final Pattern ROLL_HIT = Pattern.compile("^[\\d.,]+\\s*→\\s*(.+?)\\s*\\(✯ [^|]*\\|[^)]*\\)(?: \\([x×]?\\d+\\))?$");

   /** While held lines are put back in chat, so they aren't held again. */
   private boolean replaying;

   private record Early(List<Component> lines, long at, String alert) {
   }
   private final List<Component> nextLines = new ArrayList<>();
   private final Set<Integer> hidden = new HashSet<>();
   private final Set<String> shown = new HashSet<>();

   public Gamble() {
      super(
         "gamble",
         "Drop Gamble",
         "Spins for your loot before showing it: a prize wheel, a reel, slots or cards, picked per event. It never hints at the result. Hold Backspace to skip.",
         Category.GENERAL,
         true
      );
      instance = this;

      for (GambleEvent e : GambleEvent.values()) {
         this.styles
            .put(
               e,
               this.add(
                  new ChoiceSetting<>(e.name().toLowerCase(Locale.ROOT), e.title, e.about, e == GambleEvent.WORMHOLE ? Gamble.Style.WHEEL : Gamble.Style.OFF)
               )
            );
      }

      this.add(new ActionSetting("try", "Try it", "Spins with made-up loot. It isn't counted anywhere.", "Try it", this::tryIt));
      this.seconds = this.add(new IntSetting("seconds", "Length", "How long it spins before it lands.", 4, 2, 10, "s"));
      this.busts = this.add(
         new ChoiceSetting<>(
            "busts", "Busts", "When nothing worth it dropped. Full: spins as long as a win. Short: gives up halfway. Skip: no spin at all.", Gamble.Busts.FULL
         )
      );
      this.least = this.add(
         new TextSetting(
            "least", "Worth it from", "A drop worth less than this counts as a bust, like 500k or 5m, however rare or loudly announced it was. Only the top server tier always counts.", "1m", 12
         )
      );
      this.rarity = this.add(
         new ChoiceSetting<>(
            "rarity",
            "Minimum rarity",
            "A drop the server announces below this tier counts as a bust (Rare, Epic, Legendary, RNGesus). Unannounced drops are below Rare. Any turns the filter off.",
            Gamble.Rarity.ANY
         )
      );
      this.guard = this.add(
         new BoolSetting(
            "guard",
            "Ignore inflated prices",
            "A drop whose market price is far above what an NPC pays for it (a manipulated auction, like a Revenant Catalyst at 250m) is valued near its NPC price. Even if the server announces it, it counts as a bust when that isn't worth it.",
            true
         )
      );
      this.size = this.add(new IntSetting("size", "Size", "How big it is on your screen.", 100, 40, 120, "%"));
      this.volume = this.add(new IntSetting("volume", "Volume", "The ticking and the landing. 0% is silent.", 70, 0, 100, "%"));
   }

   @Override
   public void init() {
      ZenithChannel.listen("kill", kill -> {
         GambleEvent killed = GambleEvent.of(kill.text("mob"), kill.text("name"));
         if (killed == GambleEvent.DRAGON) {
            this.lastDragon = kill.text("mob").isEmpty() ? kill.text("name") : kill.text("mob");
            this.lastDragonAt = System.currentTimeMillis();
         }

         if (killed != null && killed != GambleEvent.DRAGON) {
            this.begin(killed, GambleEvent.boss(kill.text("mob"), kill.text("name"), dev.zenith.feature.price.SlayerProfit.questNow()));
         }
      });
      GroundLoot.listen(found -> {
         String own = System.currentTimeMillis() - this.lastDragonAt < 180000L ? this.lastDragon : "";
         if (own.isEmpty()) {
            // No kill line seen: a piece of dragon armor names its dragon.
            java.util.regex.Matcher armor = java.util.regex.Pattern.compile("^(.+? Dragon) (?:Fragment|Helmet|Chestplate|Leggings|Boots)$").matcher(found.drop().item());
            own = armor.matches() ? armor.group(1) : "";
         }

         if (!gambleItem(found.drop().item())) return;
         this.begin(GambleEvent.DRAGON, own);
         if (this.event == GambleEvent.DRAGON && this.landed == 0L) {
            this.hidden.addAll(found.entities());
            if (this.spinning == 0L) {
               this.loot.add(new LootFeed.Loot(found.drop(), null, System.currentTimeMillis(), "NONE"));
            }
         }
      });
      LootFeed.present(drop -> {
         if (!holding() && drop.mob() != null && gambleItem(drop.drop().item())) {
            GambleEvent from = GambleEvent.of(drop.mob(), "");
            if (from != null && from != GambleEvent.DRAGON) {
               this.begin(from, GambleEvent.boss(drop.mob(), "", dev.zenith.feature.price.SlayerProfit.questNow()));
            }
         }

         if (waiting()) {
            (this.spinning == 0L && !this.preview && this.event != GambleEvent.WORMHOLE && !this.event.other(this.boss, drop.mob()) ? this.loot : this.late).add(drop);
         }
      });
      // Reads every line, but only keeps back the ones your chat settings would have shown.
      Chat.hold((line, hidden) -> {
         if (line.text().startsWith("THE DISTURBED DROPPED")) {
            this.begin(GambleEvent.DISTURBED);
         }

         if (this.cores(line, hidden)) {
            return true;
         } else if (hidden) {
            return true;
         } else if (!this.replaying && mayorRoll(line.text()) && (enabled() || dev.zenith.Config.get().dropScenes || hidesHistory())) {
            if (mayor.size() < 128) mayor.addLast(new Early(List.of(line.component()), System.currentTimeMillis(), null));
            return true;
         } else if (this.holdsRoll(line)) {
            return true;
         } else if (holding() && !this.replaying && !ZenithLine.marked(line.text()) && this.shouldHold(line)) {
            this.lines.add(line.component());
            return true;
         } else {
            return false;
         }
      });
      Sounds.register((id, x, y, z) -> holding() && !this.preview && LOUD.contains(id));
      ClientTickEvents.END_CLIENT_TICK.register(this::tick);
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, mc) -> forget());
   }

   public static void paint(GuiGraphicsExtractor g) {
      if (instance != null) {
         instance.draw(g);
      }
   }

   public static boolean hidesHistory() {
      return waiting() || instance != null && (!instance.next.isEmpty() || !instance.early.isEmpty()) || DropScenes.showing();
   }

   public static List<String> coreRewards() { return GambleEvent.WORMHOLE.pool(); }

   public static boolean holding() {
      return instance != null && instance.event != null && instance.landed == 0L;
   }

   public static boolean waiting() {
      return instance != null && instance.event != null && !instance.released;
   }

   public static boolean hides(int entity) {
      return holding() && instance.hidden.contains(entity);
   }

   public static boolean showed(String item) {
      return instance != null && instance.shown.remove(item);
   }

   public static void forget() {
      if (instance != null) {
         instance.clear();
         instance.early.clear();
         instance.mayor.clear();
         instance.shown.clear();
         instance.dropNext();
      }
   }

   public static LootFeed.Loot reward(String line) {
      Matcher m = REWARD.matcher(line);
      return m.matches() ? new LootFeed.Loot(new Drops.Drop(m.group(2), Integer.parseInt(m.group(1).replace(",", ""))), null, 0L, "NONE") : null;
   }

   private boolean cores(Chat.Line line, boolean unwanted) {
      long now = System.currentTimeMillis();
      String text = line.text().strip();
      if (!text.startsWith("WORMHOLE RUN •")) {
         if (now >= this.readUntil) {
            return false;
         }

         if (!text.startsWith("WORMHOLE!")) {
            LootFeed.Loot reward = reward(line.text());
            if (reward == null) {
               return false;
            }

            merge(this.readingNext ? this.next : this.loot, reward);
         }
      } else {
         this.begin(GambleEvent.WORMHOLE);
         this.readingNext = !this.next.isEmpty() || this.event == GambleEvent.WORMHOLE && this.spinning != 0L;
         if (!this.readingNext && this.event != GambleEvent.WORMHOLE || this.preview) {
            return false;
         }

         this.readUntil = now + 1000L;
         if (this.readingNext) {
            this.nextOpened++;
         } else {
            this.opened++;
         }
      }

      if (!unwanted) {
         (this.readingNext ? this.nextLines : this.lines).add(line.component());
      }

      return true;
   }

   static void merge(List<LootFeed.Loot> into, LootFeed.Loot more) {
      for (int i = 0; i < into.size(); i++) {
         Drops.Drop had = into.get(i).drop();
         if (had.item().equals(more.drop().item())) {
            into.set(i, new LootFeed.Loot(new Drops.Drop(had.item(), had.count() + more.drop().count()), null, more.at(), more.tier()));
            return;
         }
      }

      into.add(more);
   }

   public static boolean watchesMostWanted() {
      return holding() || instance != null && instance.enabled() && instance.event == null
         && instance.styles.get(GambleEvent.SLAYER).get() != Style.OFF && !DropScenes.showing();
   }

   /** The mayor's announcement can precede both the kill event and the normal loot feed. */
   public static boolean holdMostWanted(String item, Component header, Component reward, boolean alert) {
      if (!watchesMostWanted() || !gambleItem(item)) return false;
      List<Component> pair = List.of(header, reward);
      if (holding()) instance.lines.addAll(pair);
      else {
         if (!instance.spoils(item)) return false;
         // If no spin follows, restore the usual Most Wanted alert along with its chat.
         instance.early.add(new Early(pair, System.currentTimeMillis(), alert ? item : null));
      }
      return true;
   }

   /**
    * Holds back, for a moment, a roll line that would give away a drop a gamble may be about to spin for. Misses and
    * drops not worth a spin show at once.
    */
   private boolean holdsRoll(Chat.Line line) {
      if (!this.enabled() || holding() || this.replaying || ZenithLine.marked(line.text())) {
         return false;
      }

      String text = line.text().strip();
      Matcher m = ROLL_HIT.matcher(LootLines.plain(text));
      if (!m.matches()) {
         return false;
      }

      boolean any = this.styles.values().stream().anyMatch(s -> s.get() != Gamble.Style.OFF);
      if (!any || !this.spoils(m.group(1))) {
         return false;
      }

      this.early.add(new Early(List.of(line.component()), System.currentTimeMillis(), null));
      return true;
   }

   /** The item a roll line's label names: "Summoning Eye; MF not applied HIT", "bonus Null Atom", "[Lvl 1] Warden". */
   private static String rolled(String label) {
      return label.toLowerCase(Locale.ROOT)
         .replaceFirst(";.*", "")
         .replaceFirst("\\s+hit$", "")
         .replaceFirst("^bonus\\s+", "")
         .replaceFirst("^\\[lvl \\d+]\\s+goop$", "goop pet")
         .replaceFirst("^\\[lvl \\d+]\\s*", "")
         .strip();
   }

   /**
    * Whether this roll could be what a wheel is about to show: a hit, on a drop with its own scene or worth at least
    * "Worth it from". One with no known price is held too, as it can't be told apart.
    */
   private boolean spoils(String label) {
      String item = rolled(label);
      if (label.toLowerCase(Locale.ROOT).matches(".*\\bmiss\\b.*") || item.equals("dragonlootdrop")) {
         return false;
      }

      String name = java.util.Arrays.stream(item.split(" "))
         .map(w -> w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1))
         .collect(java.util.stream.Collectors.joining(" "));
      var choice = LootPreferences.get(item).gambleChoice();
      if (choice != LootPreferences.Choice.DEFAULT)
         return choice == LootPreferences.Choice.SHOW;
      if (DropScenes.has(name)) {
         return true;
      }

      double each = Math.max(0.0, Tracker.each(name));
      if (each <= 0.0) {
         return true;
      }

      if (inflated(name)) {
         each = npcPrice(name);
      }

      return !(each < Math.max(0.0, DropPrices.coins(this.least.get())));
   }

   private boolean shouldHold(Chat.Line line) {
      var roll = LootLines.read(line.text());
      if (roll != null) return !roll.miss() && !roll.item().isEmpty() && spoils(roll.item());
      Drops.Drop drop = Drops.parse(line.text());
      if (drop != null) return gambleItem(drop.item());
      return this.tells(line.text());
   }

   private static boolean gambleItem(String item) {
      return LootPreferences.get(item).gambleChoice() != LootPreferences.Choice.HIDE;
   }

   private void releaseEarly(boolean all) {
      long now = System.currentTimeMillis();
      for (java.util.Iterator<Gamble.Early> it = this.early.iterator(); it.hasNext(); ) {
         Gamble.Early e = it.next();
         if (all || now - e.at() > 1500L) {
            it.remove();
            this.replaying = true;
            try {
               e.lines().forEach(Chat::show);
               if (e.alert() != null) DropAlerts.mostWanted(e.alert());
            } finally {
               this.replaying = false;
            }
         }
      }
   }

   /** Whether a held line is a roll that isn't for anything this gamble gave: a miss, or some other kill's. */
   private boolean otherRoll(Component line) {
      Matcher m = ROLL_HIT.matcher(LootLines.plain(Text.plain(line)));
      if (!m.matches()) {
         return false;
      }

      String label = m.group(1).toLowerCase(Locale.ROOT);
      if (label.matches(".*\\bmiss\\b.*")) {
         return true;
      }

      String item = rolled(label);
      return java.util.stream.Stream.concat(this.loot.stream(), this.late.stream()).noneMatch(l -> l.drop().item().equalsIgnoreCase(item));
   }

   private boolean tells(String text) {
      if (!text.startsWith("THE DISTURBED DROPPED") && !text.startsWith("RNG METER")) {
         String line = text.toLowerCase(Locale.ROOT);
         return this.loot.stream().anyMatch(l -> gambleItem(l.drop().item()) && line.contains(l.drop().item().toLowerCase(Locale.ROOT)));
      } else {
         return true;
      }
   }

   private void begin(GambleEvent from) {
      this.begin(from, "");
   }

   private void begin(GambleEvent from, String boss) {
      if (this.enabled() && this.event == null && this.styles.get(from).get() != Gamble.Style.OFF && !DropScenes.showing()) {
         this.boss = boss == null ? "" : boss;
         // A boss with one possible drop (Revenant Horror I) has nothing to gamble between: it just shows.
         if (from.pool(this.boss).size() < 2) return;
         this.setUp(from, this.styles.get(from).get());
      }
   }

   private void setUp(GambleEvent from, Gamble.Style how) {
      this.clear();
      this.shown.clear();
      GambleStage.forgetLooks();
      this.event = from;
      this.style = how;
      this.begun = this.before = System.currentTimeMillis();
      // The roll that came just before this gamble waits with the rest of its chat until it lands.
      for (java.util.Iterator<Gamble.Early> it = this.early.iterator(); it.hasNext(); ) {
         Gamble.Early e = it.next();
         if (this.begun - e.at() < 3000L) {
            this.lines.addAll(e.lines());
            it.remove();
         }
      }

      this.seed = this.begun;
      this.pool = from.pool(this.boss);

      this.prizes = this.pool
         .stream()
         .distinct()
         .sorted(Comparator.comparingDouble(from::chance).thenComparingInt(item -> -GambleStage.rank(item)).thenComparingDouble(item -> -Tracker.each(item)))
         .limit(9L)
         .toList();
      this.spins = this.spins(this.pool.getFirst(), Gamble.Outcome.BUST, this.seconds.get().intValue() * 1000L);
   }

   private GambleSpin[] spins(String result, Gamble.Outcome how, long length) {
      Random random = new Random(this.seed);
      if (this.style == Gamble.Style.WHEEL) {
         return new GambleSpin[]{GambleSpin.wheel(this.pool, result, length, random)};
      } else if (this.style == Gamble.Style.CARDS) {
         return new GambleSpin[]{GambleSpin.cards(this.pool, result, length, random)};
      } else if (this.style == Gamble.Style.REEL) {
         return new GambleSpin[]{GambleSpin.reel(this.pool, result, length, 0.7, random)};
      } else {
         List<String> line = GambleSpin.line(this.pool, result, how, new Random(this.seed + 1L));
         GambleSpin[] reels = new GambleSpin[3];

         for (int i = 0; i < 3; i++) {
            reels[i] = GambleSpin.reel(this.pool, line.get(i), length * (i + 2) / 4L, 0.0, random);
         }

         return reels;
      }
   }

   private void clear() {
      this.event = null;
      this.spins = new GambleSpin[0];
      this.best = null;
      this.outcome = Gamble.Outcome.BUST;
      this.begun = this.spinning = this.landed = this.held = 0L;
      this.preview = this.scene = this.revealed = this.released = false;
      this.opened = 0;
      this.loot.clear();
      this.late.clear();
      this.hidden.clear();
      this.lines.clear();
   }

   private void dropNext() {
      this.next.clear();
      this.nextLines.clear();
      this.nextOpened = 0;
      this.readUntil = 0L;
   }

   /** How many times the NPC price a market price may be before it is taken for manipulation. */
   private static final double INFLATED = 5.0;
   /** Items an NPC pays less than this for are left alone: their market price is the real one. */
   private static final double NPC_FLOOR = 1.0E6;

   private static double npcPrice(String item) {
      return ItemValue.npc(item);
   }

   /** Whether the market asks far more for this than an NPC pays, so the market price can't be trusted. */
   static boolean inflated(String item) {
      if (instance == null || !instance.guard.get() || CraftPrice.handle(item) || CraftPrice.egg(item)) {
         return false;
      } else {
         double npc = npcPrice(item);
         return npc >= NPC_FLOOR && Tracker.each(item) > npc * INFLATED;
      }
   }

   static double worth(LootFeed.Loot l) {
      String item = l.drop().item();
      double each = Math.max(0.0, Tracker.each(item));
      if (inflated(item)) {
         each = npcPrice(item);
      }

      return each * l.drop().count();
   }

   static LootFeed.Loot best(GambleEvent event, List<LootFeed.Loot> loot) {
      List<LootFeed.Loot> eligible = loot.stream().filter(l -> gambleItem(l.drop().item())).toList();
      List<LootFeed.Loot> real = eligible.stream().filter(l -> !inflated(l.drop().item())
            || LootPreferences.get(l.drop().item()).gambleChoice() == LootPreferences.Choice.SHOW).toList();
      return (real.isEmpty() ? eligible : real).stream()
         .max(
            Comparator.<LootFeed.Loot, Boolean>comparing(l -> LootPreferences.get(l.drop().item()).gambleChoice() == LootPreferences.Choice.SHOW)
               .thenComparingInt(l -> Drops.tierRank(l.tier()))
               .thenComparingDouble(l -> -event.chance(l.drop().item()))
               .thenComparingDouble(Gamble::worth)
         )
         .orElse(null);
   }

   static Gamble.Outcome outcome(GambleEvent event, LootFeed.Loot best, double bar) {
      if (best == null) {
         return Gamble.Outcome.BUST;
      } else if (LootPreferences.get(best.drop().item()).gambleChoice() == LootPreferences.Choice.SHOW) {
         return Gamble.Outcome.JACKPOT;
      } else if (instance != null && !DropScenes.has(best.drop().item()) && Drops.tierRank(best.tier()) < instance.rarity.get().rank) {
         return Gamble.Outcome.BUST;
      } else if (bar > 0.0 && !(worth(best) >= bar) && Drops.tierRank(best.tier()) < Drops.tierRank("RNGESUS")) {
         // Below the minimum is a bust, even if the server announced it or it is a rare roll.
         return Gamble.Outcome.BUST;
      } else {
         double chance = event.chance(best.drop().item());
         double worth = worth(best);
         if (!(chance <= 2.0)
            && Drops.tierRank(best.tier()) < Drops.tierRank("RNGESUS")
            && (event == GambleEvent.WORMHOLE || !(bar > 0.0) || !(worth >= bar * 500.0))) {
            boolean announced = !best.tier().equals("NONE") && !best.tier().isEmpty();
            return !announced && !(chance < 50.0) && !(worth >= bar) ? Gamble.Outcome.BUST : Gamble.Outcome.WIN;
         } else {
            return Gamble.Outcome.JACKPOT;
         }
      }
   }

   private void spin(long now) {
      this.best = best(this.event, this.loot);
      this.outcome = outcome(this.event, this.best, Math.max(0.0, DropPrices.coins(this.least.get())));
      if (this.outcome == Gamble.Outcome.BUST && this.busts.get() == Gamble.Busts.SKIP && !this.preview) {
         this.land(now);
         this.scene = false;
         this.release();
         this.clear();
      } else {
         long length = this.seconds.get().intValue() * 1000L;
         if (this.outcome == Gamble.Outcome.BUST && this.busts.get() == Gamble.Busts.SHORT) {
            length /= 2L;
         }

         this.spins = this.spins(this.best == null ? "Nothing" : this.best.drop().item(), this.outcome, length);
         this.spinning = now;
      }
   }

   private void land(long now) {
      this.landed = now;

      this.replaying = true;
      try {
         for (Component line : this.lines) {
            if (this.otherRoll(line)) {
               continue;
            }

            Chat.show(line);
         }
      } finally {
         this.replaying = false;
      }

      this.lines.clear();
      this.scene = !this.preview && this.loot.stream().anyMatch(l -> DropScenes.has(l.drop().item()));
   }

   private void reveal() {
      if (!this.revealed) {
         this.revealed = true;
         if (!this.preview) {
            if (this.event == GambleEvent.DRAGON) {
               this.loot.forEach(l -> this.shown.add(l.drop().item()));
            }

            // A drop with its own scene waits: the scene plays after the gamble is over, not on top of it.
            this.loot.stream().filter(l -> !DropScenes.has(l.drop().item())).forEach(l -> DropAlerts.replay(l, false));
         }
      }
   }

   private void release() {
      if (!this.released) {
         this.released = true;
         this.loot.sort(Comparator.<LootFeed.Loot>comparingInt(l -> Drops.tierRank(l.tier())).thenComparingDouble(Gamble::worth));
         if (!this.preview) {
            this.loot.stream().filter(l -> !this.revealed || DropScenes.has(l.drop().item())).forEach(l -> DropAlerts.replay(l, !this.revealed));
         }

         this.late.forEach(l -> DropAlerts.replay(l, !showed(l.drop().item())));
         if (this.event == GambleEvent.DRAGON && DropScenes.showing()) {
            DropScenes.beforePickup();
         }
      }
   }

   private long length() {
      return this.scene ? 700L : (this.outcome == Gamble.Outcome.BUST ? 1700L : (this.outcome == Gamble.Outcome.WIN ? 3600L : 4400L));
   }

   private void tick(Minecraft mc) {
      long now = System.currentTimeMillis();
      if (mc.level == null) mayor.clear();
      while (!mayor.isEmpty() && mayorReady(now - mayor.getFirst().at(), hidesHistory()))
         mayor.removeFirst().lines().forEach(Chat::show);
      if (!this.early.isEmpty()) {
         this.releaseEarly(mc.level == null);
      }

      if (mc.level == null) {
         if (this.event != null) {
            this.clear();
         }
      } else if (this.event == null) {
         if (!this.next.isEmpty() && !DropScenes.showing() && now >= this.readUntil) {
            this.startNext();
         }
      } else if (this.spinning == 0L) {
         // Leave room for the staggered Tier V debug hits and their confirmation window.
         long collect = this.event == GambleEvent.SLAYER && DropTable.nihil(this.boss) ? 1250L : COLLECT;
         if (now - this.begun >= collect) {
            this.spin(now);
         }

         this.sounds(now);
         this.before = now;
      } else {
         this.held = Zenith.GAMBLE_SKIP_KEY.isDown() ? (this.held == 0L ? now : this.held) : 0L;
         boolean skipped = this.held != 0L && now - this.held >= 400L;
         if (this.landed == 0L) {
            GambleSpin last = this.spins[this.spins.length - 1];
            if (skipped) {
               this.spinning = now - last.millis();
               this.held = 0L;
            }

            if (last.done(now - this.spinning)) {
               this.land(now);
            }
         } else if (skipped && !this.scene) {
            this.landed = Math.min(this.landed, now - this.length() + 320L);
         }

         this.sounds(now);
         this.before = now;
         if (this.landed != 0L) {
            if (now - this.landed >= 700L && !this.scene && this.outcome != Gamble.Outcome.BUST) {
               this.reveal();
            }

            if (now - this.landed >= this.length() || DropScenes.showing()) {
               this.release();
               this.clear();
            }
         }
      }
   }

   private void startNext() {
      this.begin(GambleEvent.WORMHOLE);
      if (this.event == GambleEvent.WORMHOLE) {
         this.loot.addAll(this.next);
         this.lines.addAll(this.nextLines);
         this.opened = this.nextOpened;
      } else {
         for (Component line : this.nextLines) {
            Chat.show(line);
         }
      }

      this.dropNext();
   }

   private boolean passes(long from, long at, long now) {
      return from != 0L && this.before < from + at && now >= from + at;
   }

   private void sounds(long now) {
      if (this.spinning != 0L) {
         if (this.landed == 0L) {
            this.spinningSounds(now - this.spinning, this.before - this.spinning);
         } else {
            this.landedSounds(now);
         }
      } else if (!this.undecided()) {
         if (this.style == Gamble.Style.WHEEL && this.passes(this.begun, 40L, now)) {
            this.sound(SoundEvents.BEACON_ACTIVATE, 1.3F, 0.6F);
         }

         if (this.style == Gamble.Style.SLOTS && this.passes(this.begun, 480L, now)) {
            this.sound(SoundEvents.LEVER_CLICK, 0.7F, 1.0F);
         }

         if (this.style == Gamble.Style.CARDS) {
            for (int i = 0; i < 5; i++) {
               if (this.passes(this.begun, 60 + i * 70, now)) {
                  this.sound(SoundEvents.BOOK_PAGE_TURN, 1.2F + i * 0.08F, 0.8F);
               }
            }
         }
      }
   }

   private void spinningSounds(long at, long was) {
      if (this.style == Gamble.Style.CARDS) {
         float x = (float)at / (float)this.spins[0].millis();
         float y = Math.max(0.0F, (float)was / (float)this.spins[0].millis());
         if (GambleStage.swap(x) != GambleStage.swap(y)) {
            this.sound(SoundEvents.BOOK_PAGE_TURN, 1.5F, 0.8F);
         }

         int hop = GambleStage.hop(this.spins[0], x);
         if (hop != GambleStage.hop(this.spins[0], y)) {
            this.sound((SoundEvent)SoundEvents.NOTE_BLOCK_HAT.value(), 1.0F + hop * 0.06F, 1.0F);
         }
      } else {
         for (int i = 0; i < this.spins.length; i++) {
            if (!this.spins[i].done(at)) {
               if (Math.floor(this.spins[i].at(at) + 0.5) != Math.floor(this.spins[i].at(Math.max(0L, was)) + 0.5)) {
                  this.sound(
                     this.style == Gamble.Style.WHEEL ? SoundEvents.WOODEN_BUTTON_CLICK_ON : (SoundEvent)SoundEvents.UI_BUTTON_CLICK.value(),
                     this.style == Gamble.Style.WHEEL ? 1.7F : 1.5F,
                     this.style == Gamble.Style.WHEEL ? 0.8F : 0.35F
                  );
               }

               return;
            }

            if (!this.spins[i].done(was)) {
               this.sound(SoundEvents.IRON_TRAPDOOR_CLOSE, 1.1F + i * 0.2F, 0.9F);
            }
         }
      }
   }

   private void landedSounds(long now) {
      if (this.passes(this.landed, 0L, now)) {
         if (this.style == Gamble.Style.SLOTS) {
            this.sound(SoundEvents.IRON_TRAPDOOR_CLOSE, 1.5F, 0.9F);
         }

         if (this.outcome == Gamble.Outcome.BUST) {
            this.sound((SoundEvent)SoundEvents.NOTE_BLOCK_BASS.value(), 0.75F, 1.0F);
         } else {
            this.sound((SoundEvent)SoundEvents.NOTE_BLOCK_BELL.value(), 1.2F, 1.0F);
         }
      }

      if (this.outcome == Gamble.Outcome.BUST) {
         if (this.passes(this.landed, 220L, now)) {
            this.sound((SoundEvent)SoundEvents.NOTE_BLOCK_BASS.value(), 0.56F, 1.0F);
         }

         if (this.passes(this.landed, 260L, now)) {
            this.sound(SoundEvents.BEACON_DEACTIVATE, 1.3F, 0.5F);
         }
      } else {
         if (this.passes(this.landed, 220L, now)) {
            this.sound((SoundEvent)SoundEvents.NOTE_BLOCK_BELL.value(), 1.6F, 1.0F);
         }

         if (!this.scene) {
            if (this.passes(this.landed, 660L, now)) {
               this.sound(
                  this.outcome == Gamble.Outcome.JACKPOT ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP,
                  this.outcome == Gamble.Outcome.JACKPOT ? 1.0F : 1.2F,
                  0.9F
               );
            }

            for (int i = 0; i < 7; i++) {
               if (this.passes(this.landed, 880 + i * 90, now)) {
                  this.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.0F + i * 0.12F, 0.35F);
               }
            }

            if (this.outcome == Gamble.Outcome.JACKPOT && (this.passes(this.landed, 1300L, now) || this.passes(this.landed, 1900L, now))) {
               this.sound(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.1F, 0.7F);
            }
         }
      }
   }

   private void sound(SoundEvent sound, float pitch, float loud) {
      if (this.volume.get() > 0) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, loud * this.volume.get().intValue() / 100.0F));
      }
   }

   public static boolean picked() {
      return instance.enabled() && instance.styles.values().stream().anyMatch(s -> s.get() != Gamble.Style.OFF);
   }

   public static boolean bosses() {
      return instance.styles.entrySet().stream().anyMatch(s -> s.getKey() != GambleEvent.WORMHOLE && s.getValue().get() != Gamble.Style.OFF);
   }

   private void tryIt() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         Toasts.show("§7Join a world to try the gamble", -4809473);
      } else {
         mc.setScreen(null);
         Random random = new Random();
         List<GambleEvent> on = this.styles.keySet().stream().filter(e -> this.styles.get(e).get() != Gamble.Style.OFF).toList();
         GambleEvent from = on.isEmpty() ? GambleEvent.WORMHOLE : on.get(random.nextInt(on.size()));
         this.boss = from.any(random);
         this.setUp(from, on.isEmpty() ? Gamble.Style.WHEEL : this.styles.get(from).get());
         this.preview = true;
         if (random.nextInt(4) > 0) {
            this.loot
               .add(
                  new LootFeed.Loot(
                     new Drops.Drop(this.pool.get(random.nextInt(this.pool.size())), 1),
                     null,
                     0L,
                     from == GambleEvent.WORMHOLE ? "NONE" : (random.nextBoolean() ? "LEGENDARY" : "RARE")
                  )
               );
         }
      }
   }

   /** Whether the gamble is on screen, so every other HUD element (chat and Zenith's included) is hidden, as in F1. */
   public static boolean covering() {
      Gamble g = instance;
      return g != null
         && g.event != null
         && g.spins.length != 0
         && !g.undecided()
         && !DropScenes.showing();
   }

   /** With busts on Skip, nothing is drawn or heard until the spin has begun: a kill with nothing worth it never shows or sounds a wheel at all. */
   private boolean undecided() {
      return this.spinning == 0L && !this.preview && this.busts.get() == Gamble.Busts.SKIP;
   }

   private void draw(GuiGraphicsExtractor g) {
      if (this.event != null && this.spins.length != 0 && !this.undecided() && !DropScenes.showing()) {
         GambleStage.draw(
            g,
            new GambleStage.Show(
               this.event,
               this.style,
               this.spins,
               this.prizes,
               this.loot.stream().filter(l -> gambleItem(l.drop().item())).toList(),
               this.best,
               this.outcome,
               this.scene,
               this.opened,
               this.begun,
               this.spinning,
               this.landed,
               this.length(),
               this.size.get().intValue() / 100.0F
            ),
            System.currentTimeMillis()
         );
      }
   }

   static enum Rarity {
      ANY(-1),
      RARE(0),
      EPIC(1),
      LEGENDARY(2),
      RNGESUS(3);

      final int rank;

      Rarity(int rank) {
         this.rank = rank;
      }
   }

   static enum Busts {
      FULL,
      SHORT,
      SKIP;
   }

   static enum Outcome {
      BUST,
      WIN,
      JACKPOT;
   }

   static enum Style {
      OFF,
      WHEEL,
      REEL,
      SLOTS,
      CARDS;
   }
}
