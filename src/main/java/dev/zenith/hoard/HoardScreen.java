package dev.zenith.hoard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Window;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.LongSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

public final class HoardScreen extends Screen {
   private static final int ESC = 256;
   private static final int ENTER = 257;
   private static final int TAB = 258;
   private static final int SPACE = 32;
   private static final long HOLD = 350L;
   private static final int[][] TRIPLES = triples();
   private static final Deque<HoardScreen.Heard> CHAT = new ArrayDeque<>();
   private static final Random RANDOM = new Random();
   static LongSupplier clock = Util::getMillis;
   private static boolean auto;
   final Catalog catalog;
   final Dust dust;
   final Machine machine;
   final Slips slips;
   final Rooms rooms;
   final Ledger ledger;
   private final Coach coach;
   private final Map<String, Integer> did;
   private final List<HoardScreen.Hit> hits;
   private final List<HoardScreen.Pop> pops;
   private final List<HoardScreen.Toast> toasts;
   private long toastAt;
   private final List<HoardScreen.Later> laters;
   private final Set<String> tipped;
   private final long[] firedAt;
   Snap shown;
   long now;
   float mx;
   float my;
   boolean live;
   HoardScreen.Over over;
   boolean held;
   int swapA;
   int swapB;
   int shotReels;
   private Snap next;
   private long last;
   private long readyAt;
   private long sentAt;
   private long bubbleAt;
   private long flashAt;
   private long flashLife;
   private long shopAt;
   private boolean waiting;
   private Runnable queued;
   private boolean queuedPull;
   private boolean cranking;
   private long crankAt;
   private String bubble;
   private int flashColor;
   private int aim;
   private int picked;
   private int dragging;
   private float dragX;
   private float dragY;
   private double purse;
   private double bank;
   private float cut;
   private boolean spaceDown;
   private String tipTitle;
   private int tipColor;
   private String[] tipText;

   public HoardScreen() {
      super(Component.literal("The Hoard"));
      this.catalog = HoardLink.catalog;
      this.dust = new Dust();
      this.machine = new Machine(this);
      this.slips = new Slips(this);
      this.rooms = new Rooms(this);
      this.ledger = new Ledger(this);
      this.coach = new Coach(this);
      this.did = new HashMap<>();
      this.hits = new ArrayList<>();
      this.pops = new ArrayList<>();
      this.toasts = new ArrayList<>();
      this.laters = new ArrayList<>();
      this.tipped = new HashSet<>();
      this.firedAt = new long[24];
      this.shown = HoardLink.state;
      this.now = clock.getAsLong();
      this.live = true;
      this.over = HoardScreen.Over.NONE;
      this.swapA = -1;
      this.swapB = -1;
      this.bubbleAt = -10000L;
      this.flashAt = -10000L;
      this.flashLife = 1L;
      this.bubble = "";
      this.aim = -1;
      this.picked = -1;
      this.dragging = -1;
      this.reset();
   }

   void reset() {
      this.shown = HoardLink.state;
      if (this.shown != null) {
         this.next = null;
         this.waiting = false;
         this.queued = null;
         this.now = clock.getAsLong();
         this.readyAt = this.now + this.shown.busy;
         this.purse = this.shown.purse;
         this.bank = this.shown.bank;
         this.cranking = false;
         this.cut = this.burnt(this.shown.notch);
         this.aim = this.picked = this.dragging = -1;
         this.machine.show(this.shown);
         this.slips.show(this.shown.slip);
         this.rooms.enter(this.shown);
      }
   }

   static void heard(String text) {
      synchronized (CHAT) {
         CHAT.addLast(new HoardScreen.Heard(text, clock.getAsLong()));

         while (CHAT.size() > 4) {
            CHAT.removeFirst();
         }
      }
   }

   Book book() {
      return HoardLink.book == null ? new Book() : HoardLink.book;
   }

   private float burnt(int notch) {
      return notch * 120.0F / this.catalog.notches;
   }

   void fresh() {
      this.tipped.clear();
      this.did.clear();
   }

   int did(String action) {
      return this.did.getOrDefault(action, 0);
   }

   boolean rushing() {
      return this.cranking && this.now - this.crankAt > 350L || this.minion() || this.queued != null && this.queuedPull;
   }

   private boolean minion() {
      return auto && this.book().tree("minion") > 0;
   }

   boolean settled() {
      return !this.machine.busy() && !this.rooms.busy() && !this.slips.busy();
   }

   void send(String action, Object... pairs) {
      if (!this.waiting || clock.getAsLong() - this.sentAt >= 4000L) {
         this.waiting = true;
         this.sentAt = this.now;
         this.did.merge(action, 1, Integer::sum);
         HoardLink.send(action, pairs);
      }
   }

   boolean sending() {
      return this.waiting && clock.getAsLong() - this.sentAt < 4000L;
   }

   void later(long wait, Runnable run) {
      this.laters.add(new HoardScreen.Later(this.now + wait, run));
   }

   void pop(String text, float x, float y, float scale, int color, long life) {
      if (this.pops.size() > 24) {
         this.pops.removeFirst();
      }

      this.pops.add(new HoardScreen.Pop(text, x, y, scale, color, this.now, life));
   }

   void toast(String icon, String title, String text, int color) {
      if (this.toasts.size() > 9) {
         this.toasts.remove(1);
      }

      this.toasts.add(new HoardScreen.Toast(icon, title, text, color));
   }

   void flash(int color, long life) {
      this.flashColor = color;
      this.flashAt = this.now;
      this.flashLife = life;
   }

   void say(List<String> lines) {
      if (lines != null && !lines.isEmpty()) {
         this.say(lines.get(RANDOM.nextInt(lines.size())));
      }
   }

   void say(String text) {
      this.bubble = text;
      this.bubbleAt = this.now;
   }

   Catalog.Host host() {
      return this.shown.hosts.isEmpty() ? null : this.catalog.host(this.shown.hosts.getFirst());
   }

   void update(JsonObject message, Snap state) {
      this.now = clock.getAsLong();
      long trip = Math.clamp(this.now - this.sentAt, 0, 900);
      this.waiting = false;
      this.next = state;
      this.readyAt = this.now + Math.max(0L, state.busy - trip);
      String action = message.has("a") ? message.get("a").getAsString() : "";
      JsonArray log = message.has("log") ? message.getAsJsonArray("log") : new JsonArray();
      if (message.has("no")) {
         String no = message.get("no").getAsString();
         if (action.equals("pull")) {
            this.machine.cancel();
         }

         if (!no.isEmpty()) {
            Noise.NO.play();
            this.pop(no, 320.0F, 268.0F, 1.0F, -1748164, 2000L);
         } else if (action.equals("pull")) {
            this.queued = this::pull;
            this.queuedPull = true;
         }
      }

      boolean dealt = state.slip != null && !this.slips.holds(state.slip);
      this.slips.update(state.slip, dealt);

      for (JsonElement element : log) {
         this.take(element.getAsJsonObject(), action, state);
      }

      if (action.equals("deposit")) {
         Noise.COIN.play();
      }

      if (action.equals("light")) {
         Noise.LIGHT.play();
         this.cut = 0.0F;
      }
   }

   private void after(Runnable run) {
      this.later(0L, () -> {
         if (this.settled()) {
            run.run();
         } else {
            this.later(60L, () -> this.after(run));
         }
      });
   }

   private void take(JsonObject event, String action, Snap state) {
      String var4 = event.get("e").getAsString();
      switch (var4) {
         case "pull":
         case "aspect_of_the_end":
         case "terminator":
         case "hyperion":
            String kind = event.get("e").getAsString();
            if (kind.equals("aspect_of_the_end")) {
               Noise.BLINK.play();
            }

            if (kind.equals("terminator")) {
               Noise.ARROW.play();
               this.later(90L, () -> Noise.ARROW.play(1.1F));
               this.later(180L, () -> Noise.ARROW.play(1.2F));
            }

            Catalog.Weapon used = this.catalog.weapon(kind);
            if (used != null) {
               this.pop(used.ability, 320.0F, 90.0F, 1.33F, -7550721, 1300L);
            }

            if (kind.equals("hyperion")) {
               Noise.BLAST.play();
               this.flash(-1515265, 260L);
            }

            this.machine.land(event, this.now);
            break;
         case "bone":
            this.machine.bone(event.get("total").getAsDouble(), this.now);
            break;
         case "gild": {
            int symbol = event.get("s").getAsInt();
            if (action.equals("weapon")) {
               this.machine.gild(symbol, this.now);
            } else {
               this.after(() -> this.pop(this.catalog.symbols.get(symbol).name + " is gold", 320.0F, 88.0F, 1.0F, -15814, 1800L));
            }
            break;
         }
         case "pay":
            double paid = event.get("v").getAsDouble();
            this.after(() -> {
               this.pop("+" + Paint.money(paid), 250.0F, 276.0F, 1.0F, -15814, 1100L);
               Noise.COIN.play();
            });
            break;
         case "fragments": {
            int found = event.get("v").getAsInt();
            this.after(() -> {
               this.pop("+" + found, 604.0F, 22.0F, 1.0F, -33941, 1000L);
               Noise.REVEAL.play(1.2F);
            });
            break;
         }
         case "scales":
            this.after(() -> {
               this.toast("scale", event.get("v").getAsInt() + " Golden Scales", "They buy upgrades you keep for good.", -15814);
               Noise.GOOD.play();
            });
            break;
         case "feat":
            Catalog.Feat feat = this.catalog.feat(event.get("id").getAsString());
            if (feat != null) {
               this.after(() -> {
                  this.toast("check", feat.name, feat.text + " +" + feat.scales + (feat.scales == 1 ? " Golden Scale" : " Golden Scales"), -15814);
                  Noise.GOOD.play(1.1F);
               });
            }
            break;
         case "collection": {
            int symbol = event.get("s").getAsInt();
            this.after(
               () -> this.toast(
                  "reel_" + this.catalog.symbols.get(symbol).id,
                  this.catalog.symbols.get(symbol).name + " collection",
                  "It pays 8% more from now on.",
                  Machine.TONE[symbol]
               )
            );
            break;
         }
         case "record":
            double best = event.get("v").getAsDouble();
            if (this.book().count("pulls") > 60L) {
               this.after(() -> this.toast("star", "Biggest win so far", Paint.money(best), -15814));
            }
            break;
         case "bleed":
            this.after(() -> this.pop("-", 250.0F, 276.0F, 2.0F, -1748164, 700L));
            break;
         case "eaten":
            Catalog.Talisman lost = this.catalog.talisman(event.get("id").getAsString());
            if (lost != null) {
               this.after(() -> {
                  this.toast(lost.id, lost.name + " is gone", "It got eaten.", -1748164);
                  Noise.BAD.play();
               });
            }
            break;
         case "gift":
            Catalog.Talisman gift = this.catalog.talisman(event.get("id").getAsString());
            if (gift != null) {
               this.after(() -> {
                  this.toast(gift.id, gift.name, gift.text, Paint.TIER[gift.tier]);
                  Noise.GOOD.play();
               });
            }
            break;
         case "pet":
            this.after(() -> {
               Catalog.Pet pet = this.catalog.pet(state.pet);
               this.toast("pet_" + state.pet, (pet == null ? "Pet" : pet.name) + " is level " + event.get("level").getAsInt(), "Good pet.", -8662935);
            });
            break;
         case "bought":
            Noise.BUY.play();
            break;
         case "ticket":
            Noise.PEN.play();
            this.later(110L, () -> Noise.CARD.play());
            break;
         case "cell":
            this.slips.opened(event.get("i").getAsInt());
            break;
         case "slip":
            this.slips.finish(event);
            break;
         case "event": {
            Catalog.Picture found = this.catalog.event(event.get("id").getAsString());
            if (found != null) {
               this.later(500L, () -> {
                  this.toast(found.icon, found.name, found.text, -9846);
                  Noise.BELL.play();
               });
            }
            break;
         }
         case "out":
            double interest = event.get("interest").getAsDouble();
            this.after(() -> {
               Noise.PUFF.play();
               if (interest > 0.0) {
                  this.pop("+" + Paint.money(interest) + " interest", 394.0F, 276.0F, 1.0F, -8662935, 1800L);
               }
            });
            break;
         case "late":
            double due = event.get("due").getAsDouble();
            this.after(() -> this.toast("bank", "The bank was light", "The debt grew to " + Paint.money(due) + ".", -1748164));
            break;
         default:
            this.rooms.take(event, state);
      }
   }

   void fired(int index, String text, int color) {
      if (index >= 0 && index < this.firedAt.length) {
         this.firedAt[index] = this.now;
         if (!text.isEmpty()) {
            this.pop(text, this.slotX(index) + 18.0F, 306.0F, 1.0F, color, 650L);
         }
      }
   }

   void won(double amount, int lines, boolean blank, boolean quick) {
      if (!blank && (lines <= 0 || !(amount <= 0.0))) {
         double size = amount / Math.max(1.0, this.shown.due);
         if (quick) {
            Noise.LINE.play(Noise.note(Math.min(lines + 1, 14)));
            this.pop("+" + Paint.money(amount), 320.0F, 160.0F, 1.67F, -15814, 420L);
            this.dust.coins(320.0F, 268.0F, 4, 110.0F);
         } else if (size < 0.25) {
            Noise.WIN.play();
            this.pop(Paint.money(amount), 320.0F, 158.0F, 2.0F, -15814, 700L);
            this.dust.coins(320.0F, 268.0F, 4 + (int)(size * 24.0), 120.0F);
         } else {
            boolean huge = size >= 1.0;
            Noise.WIN.play(0.9F);
            (huge ? Noise.BIG : Noise.COIN).play();
            this.pop(Paint.money(amount), 320.0F, 150.0F, huge ? 4.0F : 3.0F, -15814, huge ? 1500L : 1100L);
            if (huge) {
               this.pop(
                  size >= 1.95 ? "That's the debt " + Paint.number(Math.floor(size)) + " times over" : "That's the whole debt",
                  320.0F,
                  190.0F,
                  1.0F,
                  -728132,
                  1500L
               );
            }

            this.dust.coins(320.0F, 268.0F, huge ? 60 : 24, huge ? 300.0F : 210.0F);
            this.machine.shake(this.now, huge ? 7.0F : 3.0F);
            if (huge) {
               this.flash(1728037434, 420L);
            }

            Catalog.Host host = this.host();
            if (huge && host != null && RANDOM.nextInt(3) == 0) {
               this.say(host.big);
            }
         }
      } else {
         this.pop("Nothing", 320.0F, 160.0F, 1.67F, -5203332, 900L);
         Noise.BAD.play();
      }
   }

   String prompt() {
      if (!this.shown.phase.equals("play")) {
         return "The candle is out";
      } else if (this.aim >= 0) {
         return this.aimText();
      } else {
         return this.canPull() && !this.machine.busy() && !this.rushing() ? "Click or hold Space to pull" : "";
      }
   }

   private String aimText() {
      Catalog.Weapon weapon = this.catalog.weapon(this.shown.weapons.get(this.aim));
      if (weapon == null) {
         return "";
      } else {
         int left = 3 - Integer.bitCount(this.shotReels);
         String var3 = weapon.aim;

         return switch (var3) {
            case "swap" -> this.swapA < 0 ? "Click a glowing symbol" : "Now click where it goes";
            case "reels" -> "Click " + left + (left == 3 ? " reels to spin again" : (left == 1 ? " more reel" : " more reels"));
            default -> "Click the symbol to turn gold";
         };
      }
   }

   private boolean atTable() {
      return this.shown.phase.equals("play") || this.shown.phase.equals("out") || this.shown.phase.equals("fell");
   }

   boolean canPull() {
      return this.shown.phase.equals("play") && this.shown.slip == null && !this.slips.active() && this.shown.notch < this.catalog.notches;
   }

   private void hurry() {
      if (this.machine.busy()) {
         this.machine.hurry();
      }

      if (this.next != null && !this.rooms.busy() && !this.slips.busy()) {
         this.settle();
      }
   }

   private boolean ready(Runnable run, boolean pull) {
      if (!this.sending() && (!pull || this.now >= this.readyAt)) {
         this.hurry();
         return true;
      } else {
         this.queued = run;
         this.queuedPull = pull;
         return false;
      }
   }

   private void crank() {
      this.cranking = true;
      this.crankAt = this.now;
      this.pull();
   }

   void pull() {
      this.aim = -1;
      if (this.slips.active()) {
         this.slips.toss();
      } else if (this.ready(this::pull, true) && this.canPull()) {
         this.machine.spin(this.now);
         this.cut = Math.min(this.cut, this.burnt(this.shown.notch));
         this.readyAt = this.now + this.catalog.notchMs;
         this.send("pull");
      }
   }

   void ticket(String id) {
      this.aim = -1;
      if (this.slips.active() && !this.slips.toss()) {
         if (this.slips.finished()) {
            this.later(60L, () -> this.ticket(id));
         }
      } else if (this.ready(() -> this.ticket(id), false) && this.shown.phase.equals("play") && this.shown.slip == null) {
         this.send("ticket", "id", id);
      }
   }

   void weapon(int slot) {
      if (this.aim == slot) {
         this.aim = -1;
      } else if (slot < this.shown.holsters && this.shown.phase.equals("play") && !this.slips.active()) {
         Catalog.Weapon weapon = this.catalog.weapon(this.shown.weapons.get(slot));
         if (weapon != null) {
            this.cranking = false;
            if (this.ready(() -> this.weapon(slot), false) && this.shown.phase.equals("play")) {
               int cost = this.shown.cost.getOrDefault(weapon.id, 0);
               String no = this.shown.mana < cost
                  ? "You need " + (int)Math.ceil(cost - this.shown.mana) + " more mana"
                  : (
                     this.shown.pulls == 0
                        ? "Pull the lever first"
                        : (
                           weapon.id.equals("bonemerang") && this.shown.lastWin <= 0.0
                              ? "Your last pull didn't win anything"
                              : (weapon.aim.equals("swap") && !this.swaps() ? "No swap lines anything up. Pull again" : null)
                        )
                  );
               if (no != null) {
                  this.pop(no, 320.0F, 268.0F, 1.0F, -7550721, 1600L);
                  Noise.NO.play();
               } else if (weapon.aim.equals("none")) {
                  this.send("weapon", "slot", slot);
               } else {
                  this.aim = slot;
                  this.swapA = this.swapB = -1;
                  this.shotReels = 0;
                  Noise.CLICK.play(1.4F);
               }
            }
         }
      }
   }

   private static int[][] triples() {
      int[][] out = new int[20][];
      int at = 0;

      for (int row = 0; row < 15; row += 5) {
         for (int col = 0; col < 3; col++) {
            out[at++] = new int[]{row + col, row + col + 1, row + col + 2};
         }
      }

      for (int col = 0; col < 5; col++) {
         out[at++] = new int[]{col, col + 5, col + 10};
      }

      for (int col = 0; col < 3; col++) {
         out[at++] = new int[]{col, col + 6, col + 12};
         out[at++] = new int[]{col + 10, col + 6, col + 2};
      }

      return out;
   }

   private int face(int symbol) {
      return symbol == this.shown.alias ? this.shown.aliasTo : symbol;
   }

   private boolean swaps(int a, int b) {
      if (Math.abs(a % 5 - b % 5) + Math.abs(a / 5 - b / 5) == 1 && this.face(this.shown.grid[a]) != this.face(this.shown.grid[b])) {
         int[] grid = (int[])this.shown.grid.clone();
         grid[a] = this.shown.grid[b];
         grid[b] = this.shown.grid[a];

         for (int[] cells : TRIPLES) {
            int lead = this.face(grid[cells[0]]);
            boolean moved = false;
            boolean same = lead != 8;

            for (int cell : cells) {
               moved |= cell == a || cell == b;
               same &= this.face(grid[cell]) == lead;
            }

            if (moved && same) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private List<Integer> partners(int cell) {
      List<Integer> out = new ArrayList<>();

      for (int other = 0; other < 15; other++) {
         if (this.swaps(cell, other)) {
            out.add(other);
         }
      }

      return out;
   }

   private boolean swaps() {
      for (int cell = 0; cell < 15; cell++) {
         if (!this.partners(cell).isEmpty()) {
            return true;
         }
      }

      return false;
   }

   private void aimed(int cell) {
      int slot = this.aim;
      Catalog.Weapon weapon = this.catalog.weapon(this.shown.weapons.get(slot));
      if (weapon != null && cell >= 0) {
         if (weapon.aim.equals("swap")) {
            List<Integer> partners = this.partners(cell);
            if (this.swapA >= 0 && partners.contains(this.swapA)) {
               this.swapB = cell;
            } else {
               if (partners.isEmpty()) {
                  Noise.NO.play();
                  return;
               }

               this.swapA = this.swapA == cell ? -1 : cell;
               if (this.swapA < 0 || partners.size() > 1) {
                  Noise.CLICK.play(1.5F);
                  return;
               }

               this.swapB = partners.getFirst();
            }

            this.aim = -1;
            this.send("weapon", "slot", slot, "from", this.swapA, "to", this.swapB);
         } else if (weapon.aim.equals("reels")) {
            this.shotReels ^= 1 << cell % 5;
            Noise.CLICK.play(1.5F);
            if (Integer.bitCount(this.shotReels) >= 3) {
               this.aim = -1;
               this.send("weapon", "slot", slot, "reels", this.shotReels);
            }
         } else {
            int symbol = this.shown.grid[cell];
            if (symbol >= 8) {
               Noise.NO.play();
            } else {
               this.aim = -1;
               this.send("weapon", "slot", slot, "symbol", symbol);
            }
         }
      }
   }

   boolean tip(String id) {
      if (!this.book().tips.contains(id) && this.tipped.add(id)) {
         JsonObject message = HoardLink.message("tip", "id", id);
         message.addProperty("n", 0);
         HoardLink.sender.accept(message);
         return true;
      } else {
         return false;
      }
   }

   boolean unseen(String id) {
      return !this.book().tips.contains(id) && !this.tipped.contains(id);
   }

   private void settle() {
      Snap old = this.shown;
      this.shown = this.next;
      this.next = null;
      if (this.picked >= this.shown.worn.length) {
         this.picked = -1;
      }

      if (!old.phase.equals(this.shown.phase)) {
         this.aim = -1;
         this.picked = -1;
         this.cranking = false;
         if (this.over == HoardScreen.Over.SHOP) {
            this.over = HoardScreen.Over.NONE;
         }

         if (this.shown.phase.equals("play") && !old.phase.equals("play")) {
            this.machine.show(this.shown);
         }

         this.rooms.enter(this.shown);
         this.shopAt = this.now;
      }
   }

   public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      g.fill(0, 0, this.width, this.height, -16382971);
   }

   public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial) {
      if (this.catalog != null && HoardLink.state != null && this.shown != null && !HoardLink.away) {
         try {
            this.paint(g);
         } catch (RuntimeException var6) {
            HoardLink.broke(var6);
         }
      }
   }

   private void paint(GuiGraphicsExtractor g) {
      this.now = clock.getAsLong();
      float dt = Math.min(0.05F, (float)(this.now - this.last) / 1000.0F);
      this.last = this.now;
      Paint.begin(g, this.font, this.width, this.height);
      Window window = this.minecraft.getWindow();
      this.mx = ((float)this.minecraft.mouseHandler.getScaledXPos(window) - Paint.left) / Paint.unit;
      this.my = ((float)this.minecraft.mouseHandler.getScaledYPos(window) - Paint.top) / Paint.unit;
      this.hits.clear();
      this.tipTitle = null;
      this.live = this.over == HoardScreen.Over.NONE;
      this.advance(dt);
      if (this.atTable() && !this.rooms.covers()) {
         this.table(dt);
      } else {
         this.rooms.draw(this.shown);
      }

      if (this.slips.active()) {
         this.hits.clear();
         this.slips.draw(dt);
      }

      this.rooms.cut();
      if (this.over != HoardScreen.Over.NONE) {
         this.hits.clear();
         this.live = true;
         Paint.layer();
         Paint.rect(-200.0F, -100.0F, 1040.0F, 560.0F, -1291517180);
         switch (this.over) {
            case SHOP:
               this.shop(56.0F, true);
               break;
            case BOOK:
               this.ledger.draw();
               break;
            default:
               this.pause();
         }
      }

      Paint.layer();
      this.dust.draw(dt);
      this.drawPops();
      this.drawToasts();
      this.drawChat();
      float flash = 1.0F - Paint.part(this.now, this.flashAt, this.flashLife);
      if (flash > 0.0F) {
         Paint.rect(-200.0F, -100.0F, 1040.0F, 560.0F, Paint.alpha(this.flashColor, (this.flashColor >>> 24) / 255.0F * flash * flash));
      }

      this.drawTip();
      if (this.slips.active() && this.over == HoardScreen.Over.NONE) {
         this.slips.cursor();
      }

      Paint.end();
   }

   private void advance(float dt) {
      for (int i = 0; i < this.laters.size(); i++) {
         if (this.laters.get(i).at <= this.now) {
            HoardScreen.Later due = this.laters.remove(i--);
            due.run.run();
         }
      }

      this.machine.tick(this.now);
      this.rooms.tick();
      if (this.next != null && this.settled()) {
         this.settle();
      }

      if (this.over == HoardScreen.Over.NONE && HoardLink.book != null && this.next == null && !this.rooms.busy() && this.unseen("guide")) {
         this.ledger.read(0);
      }

      if (this.queued == null || this.sending() || this.queuedPull && this.now < this.readyAt) {
         if ((this.cranking || this.minion())
            && this.over == HoardScreen.Over.NONE
            && this.aim < 0
            && !this.sending()
            && this.now >= this.readyAt
            && !this.rooms.busy()
            && (!this.machine.big || !this.machine.busy())
            && (this.next == null || this.next.phase.equals("play"))
            && this.canPull()) {
            this.pull();
         }
      } else {
         Runnable run = this.queued;
         this.queued = null;
         run.run();
      }

      double wantPurse = this.machine.busy() && !this.rushing() ? this.purse : this.shown.purse;
      this.purse = Math.abs(wantPurse - this.purse) < Math.max(1.0, wantPurse * 0.002)
         ? wantPurse
         : this.purse + (wantPurse - this.purse) * Math.min(1.0F, dt * 11.0F);
      this.bank = Math.abs(this.shown.bank - this.bank) < Math.max(1.0, this.shown.bank * 0.002)
         ? this.shown.bank
         : this.bank + (this.shown.bank - this.bank) * Math.min(1.0F, dt * 11.0F);
      int notch = this.next != null && this.next.phase.equals(this.shown.phase)
         ? this.next.notch
         : (this.next != null && this.next.phase.equals("out") ? this.catalog.notches : this.shown.notch);
      this.cut = this.cut + (this.burnt(notch) - this.cut) * Math.min(1.0F, dt * 6.0F);
   }

   boolean over(float x, float y, float w, float h) {
      return this.live && this.mx >= x && this.mx < x + w && this.my >= y && this.my < y + h;
   }

   void hit(float x, float y, float w, float h, Runnable click) {
      if (this.live) {
         this.hits.add(new HoardScreen.Hit(x, y, w, h, click));
      }
   }

   boolean button(String text, float x, float y, int w, boolean on, Runnable click) {
      return this.button(text, null, x, y, w, 20, on, click);
   }

   boolean button(String text, String icon, float x, float y, int w, int h, boolean on, Runnable click) {
      boolean hover = this.over(x, y, w, h);
      boolean down = hover && on && this.held;
      Paint.nine(!on ? "ui/button_off" : (down ? "ui/button_down" : (hover ? "ui/button_hover" : "ui/button")), 48, 20, 6, x, y, w, h, -1);
      float middle = x + w / 2.0F + (icon == null ? 0 : 7);
      float line = y + h / 2.0F - 5.0F + (down ? 1 : 0);
      if (icon != null) {
         Paint.icon(icon, middle - Paint.width(text, 1.0F) / 2.0F - 15.0F, line - 2.5F, 13.0F, on ? -1 : -7700360);
      }

      if (hover && on) {
         Paint.text(text, middle, line, 1.0F, -12968184, 0.5F, false);
      } else {
         Paint.center(text, middle, line, 1.0F, on ? -3886 : -7700360);
      }

      if (on) {
         this.hit(x, y, w, h, click);
      }

      return hover;
   }

   void tooltip(String title, int color, String... text) {
      this.tipTitle = title;
      this.tipColor = color;
      this.tipText = text;
   }

   private void drawTip() {
      if (this.tipTitle != null) {
         Paint.layer();
         float wide = Paint.width(this.tipTitle, 1.0F);
         int rows = 0;

         for (String text : this.tipText) {
            if (text != null && !text.isEmpty()) {
               rows += Paint.rows(text, 150.0F, 0.67F);
               wide = Math.max(wide, Math.min(150.0F, Paint.width(text, 0.67F)));
            }
         }

         int w = Math.round(wide) + 18;
         int h = 24 + Math.round(rows * 10 * Paint.crisp(0.67F)) + (rows > 0 ? 2 : 0);
         float x = Math.clamp(this.mx + 10.0F, 2.0F, (float)(638 - w));
         float y = Math.clamp(this.my - h - 4.0F, 2.0F, (float)(358 - h));
         if (this.mx > x && this.mx < x + w && this.my > y && this.my < y + h) {
            y = Math.min((float)(358 - h), this.my + 12.0F);
         }

         Paint.nine("ui/panel", 48, 8, x, y, w, h, -1);
         Paint.text(this.tipTitle, x + 9.0F, y + 8.0F, 1.0F, this.tipColor);
         float line = y + 20.0F;

         for (String textx : this.tipText) {
            if (textx != null && !textx.isEmpty()) {
               line = Paint.wrap(textx, x + 9.0F, line, 152.0F, 0.67F, -728132, 0.0F, true);
            }
         }
      }
   }

   private void drawPops() {
      for (int i = this.pops.size() - 1; i >= 0; i--) {
         HoardScreen.Pop pop = this.pops.get(i);
         float t = Paint.part(this.now, pop.at, pop.life);
         if (t >= 1.0F) {
            this.pops.remove(i);
         } else {
            float grow = pop.scale * (t < 0.12F ? 0.6F + 0.4F * Paint.back(t / 0.12F) : 1.0F);
            float y = pop.y - 14.0F * Paint.ease(t) - 4.5F * grow;
            Paint.center(pop.text, pop.x, y, grow, Paint.alpha(pop.color, Math.min(1.0F, (1.0F - t) * 3.0F)));
         }
      }
   }

   private void drawToasts() {
      if (!this.toasts.isEmpty() && this.over == HoardScreen.Over.NONE) {
         if (this.toastAt != 0L || !this.rooms.busy() && (this.now - this.bubbleAt >= 3800L || this.bubble.isEmpty())) {
            if (this.toastAt == 0L) {
               this.toastAt = this.now;
            }

            HoardScreen.Toast toast = this.toasts.getFirst();
            long life = this.toasts.size() > 3 ? 1500L : 2800L;
            long age = this.now - this.toastAt;
            float in = Paint.ease((float)age / 200.0F) * Paint.ease((float)(life - age) / 200.0F);
            boolean table = this.atTable() && this.shown.slip == null;
            int w = Math.clamp((long)(38 + Math.round(Math.max(Paint.width(toast.title, 1.0F), Paint.width(toast.text, 0.67F)))), 130, 300);
            float x = table ? 320.0F - w / 2.0F : 4.0F;
            float y = (table ? 34 : 4) - 70.0F * (1.0F - in);
            Paint.nine("ui/panel", 48, 8, x, y, w, 30, -1);
            Paint.icon(toast.icon, x + 7.0F, y + 6.0F, 18.0F);
            Paint.fit(toast.title, x + 30.0F, y + 6.0F, w - 37, 1.0F, toast.color, 0.0F, true);
            Paint.fit(toast.text, x + 30.0F, y + 17.0F, w - 37, 0.67F, -728132, 0.0F, true);
            if (age >= life) {
               this.toasts.removeFirst();
               this.toastAt = 0L;
            }
         }
      }
   }

   private void drawChat() {
      synchronized (CHAT) {
         float y = 296.0F;
         Iterator<HoardScreen.Heard> lines = CHAT.descendingIterator();

         while (lines.hasNext()) {
            HoardScreen.Heard line = lines.next();
            float left = 1.0F - Paint.part(this.now, line.at + 5000L, 1000L);
            if (!(left <= 0.0F)) {
               y -= 8.0F;
               String text = this.font.plainSubstrByWidth(line.text, 230);
               Paint.rect(2.0F, y - 1.0F, Paint.width(text, 0.67F) + 4.0F, 8.0F, Paint.alpha(-16777216, 0.5F * left));
               Paint.text(text, 4.0F, y, 0.67F, Paint.alpha(-1646380, left));
            }
         }
      }
   }

   void backdrop(int stage, float dim) {
      Paint.image("scene/vault_" + stage, -100.0F, 0.0F, 840, 360);
      if (dim > 0.0F) {
         Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16448764, dim));
      }
   }

   void drawHost(Catalog.Host host, float x, float y, boolean talk) {
      if (host != null) {
         boolean open = talk && this.now / 130L % 2L == 0L;
         float breath = (float)Math.sin(this.now / 900.0) * 1.5F;
         String path = "scene/host_" + host.id + (open ? "_1" : "_0");
         Paint.image(path, x, y + breath, 168, 132);
      }
   }

   private void table(float dt) {
      boolean play = this.shown.phase.equals("play");
      boolean fell = this.shown.phase.equals("fell");
      this.backdrop(this.shown.stage, play ? (this.shown.stage == 10 ? 0.4F : 0.12F) : 0.5F);
      boolean talking = this.now - this.bubbleAt < 2600L;
      this.drawHost(this.host(), 20.0F, 14.0F, talking);
      if (this.over(46.0F, 60.0F, 110.0F, 84.0F) && this.host() != null) {
         Catalog.Host second = this.shown.hosts.size() > 1 ? this.catalog.host(this.shown.hosts.get(1)) : null;
         this.tooltip(this.host().name, -15814, "His rule tonight: " + this.host().text, second == null ? "" : second.name + ": " + second.text);
      }

      this.machine.drawSides(this.now);
      this.machine.draw(this.now);
      if (play && this.aim < 0 && !this.slips.active()) {
         this.hit(216.0F, 98.0F, 208.0F, 124.0F, this::crank);
         this.hit(454.0F, 70.0F, 58.0F, 134.0F, this::crank);
         if (this.over(454.0F, 70.0F, 58.0F, 134.0F) && !this.cranking) {
            this.tooltip("The lever", -728132, "Click to pull once. Hold it down, or hold Space, to keep pulling.");
         } else if (!this.machine.busy() && !this.cranking) {
            this.symbol(this.live ? this.machine.cellAt(this.mx, this.my) : -1);
         }
      }

      if (this.aim >= 0) {
         this.drawAim();
      }

      this.candle();
      if (play) {
         this.rack();
      } else if (!this.slips.active() && !this.rooms.busy()) {
         this.between(fell);
      }

      this.sign();
      this.corner();
      this.money();
      this.holsters();
      if (!this.slips.active()) {
         this.now();
      }

      this.buttons();
      this.worn();
      this.bubbleAt(172.0F, 38.0F);
      this.slips.drawGhost();
      if (!this.slips.active() && !this.rooms.busy() && this.over == HoardScreen.Over.NONE) {
         this.coach.table(this.shown);
      }

      if (this.aim >= 0) {
         Paint.icon(this.shown.weapons.get(this.aim), this.mx + 5.0F, this.my + 5.0F, 18.0F);
      }

      if (this.over == HoardScreen.Over.NONE && !this.shown.phase.equals("play") && RANDOM.nextInt(12) == 0) {
         this.dust.embers(-60.0F, 340.0F, 760.0F, 1728032864);
      }
   }

   private void symbol(int cell) {
      if (cell >= 0 && this.shown.dark != cell % 5) {
         int symbol = this.shown.grid[cell];
         if (symbol == 8) {
            this.tooltip(
               "Nihil",
               Machine.TONE[8],
               "Pays nothing. " + (this.shown.stage >= 8 ? "Three in any row eat your purse." : "Three across the middle row eat your purse.")
            );
         } else {
            this.tooltip(
               this.catalog.symbols.get(symbol).name,
               Machine.TONE[symbol],
               "Three in a row pay " + Paint.money(this.shown.worth[symbol] * this.shown.stake) + " coins, before your bonuses."
            );
         }
      }
   }

   private void now() {
      String text = this.todo();
      int rows = Paint.rows(text, 146.0F, 0.67F);
      Paint.nine("ui/plate", 24, 5, 480.0F, 280.0F, 158, 32, -1);
      Paint.wrap(text, 559.0F, rows > 2 ? 285.0F : (rows > 1 ? 289.0F : 293.0F), 146.0F, 0.67F, -7264, 0.5F, true);
   }

   private String todo() {
      double have = this.shown.purse + this.shown.bank;
      int left = 2 - this.shown.candle;
      if (this.shown.phase.equals("fell")) {
         return "Same debt again, a bit smaller. Light the first candle.";
      } else if (!this.shown.phase.equals("play")) {
         return left > 0
            ? "Bank your coins, buy Talismans, then light the next candle."
            : (have >= this.shown.due ? "You made it. Pay the debt." : "You couldn't make it this time.");
      } else if (this.aim >= 0) {
         return this.aimText() + ". Right click to cancel.";
      } else {
         for (int i = 0; i < this.shown.holsters; i++) {
            Catalog.Weapon weapon = this.catalog.weapon(this.shown.weapons.get(i));
            if (weapon != null && this.charged(i) && !weapon.id.equals("bonemerang") && (!weapon.id.equals("midas_staff") || this.shown.midas < 0)) {
               return weapon.name + " is ready. Press " + "QR".charAt(i) + ".";
            }
         }

         if (this.bargain()) {
            return "You can afford a Talisman. Open the shop.";
         } else {
            return have >= this.shown.due
               ? "You can pay the debt. Anything extra goes to the next one."
               : "Make " + Paint.money(this.shown.due - have) + " more coins before " + (left == 0 ? "this candle goes out." : "the last candle goes out.");
         }
      }
   }

   private double mana() {
      return this.next == null ? this.shown.mana : this.next.mana;
   }

   boolean charged(int slot) {
      Catalog.Weapon weapon = this.catalog.weapon(this.shown.weapons.get(slot));
      return slot < this.shown.holsters
         && weapon != null
         && this.shown.phase.equals("play")
         && this.shown.pulls > 0
         && this.mana() >= this.shown.cost.getOrDefault(weapon.id, 0).intValue();
   }

   boolean bargain() {
      if (this.shown.worn.length < this.shown.slots && this.shown.shopOpen()) {
         for (JsonArray offer : this.shown.shop) {
            if (offer.get(1).getAsInt() <= this.shown.fragments) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   void glow(float x, float y, float w, float h) {
      float beat = 0.5F + 0.5F * (float)Math.sin(this.now / 200.0);
      Paint.outline(x - 1.0F - beat, y - 1.0F - beat, w + 2.0F + beat * 2.0F, h + 2.0F + beat * 2.0F, 1.7F, Paint.alpha(-15814, 0.55F + 0.45F * beat));
   }

   private void drawAim() {
      Catalog.Weapon weapon = this.catalog.weapon(this.shown.weapons.get(this.aim));
      if (weapon == null) {
         this.aim = -1;
      } else {
         int cell = this.live ? this.machine.cellAt(this.mx, this.my) : -1;
         float beat = 0.55F + 0.45F * (float)Math.sin(this.now / 170.0);

         for (int i = 0; i < 15; i++) {
            boolean picked = weapon.aim.equals("reels") ? (this.shotReels >> i % 5 & 1) == 1 : i == this.swapA;
            String aimKind = weapon.aim;

            boolean open = switch (aimKind) {
               case "reels" -> true;
               case "swap" -> this.swapA < 0 ? !this.partners(i).isEmpty() : this.swaps(this.swapA, i);
               default -> this.shown.grid[i] < 8;
            };
            boolean here = cell >= 0
               && (weapon.aim.equals("reels") ? i % 5 == cell % 5 : (weapon.aim.equals("symbol") ? this.shown.grid[i] == this.shown.grid[cell] : i == cell));
            float x = Machine.cx(i) - 20.0F;
            float y = Machine.cy(i) - 20.0F;
            if (picked) {
               Paint.outline(x, y, 40.0F, 40.0F, 2.4F, -15814);
            } else if (!open) {
               Paint.rect(x, y, 40.0F, 40.0F, -1728053248);
            } else if (here) {
               Paint.outline(x, y, 40.0F, 40.0F, 2.4F, -3886);
            } else {
               Paint.outline(x, y, 40.0F, 40.0F, 1.7F, Paint.alpha(-9445238, beat));
            }
         }

         this.hit(216.0F, 98.0F, 208.0F, 124.0F, () -> this.aimed(this.machine.cellAt(this.mx, this.my)));
      }
   }

   private void candle() {
      float x = 14.0F;
      float bottom = 284.0F;
      int gone = Math.round(Math.clamp(this.cut, 0.0F, 118.0F));
      boolean lit = this.shown.phase.equals("play") && this.shown.notch < this.catalog.notches;
      if (lit) {
         float glow = 1.0F + 0.06F * (float)Math.sin(this.now / 90.0);
         Paint.sprite("ui/glow", x + 13.0F, bottom - 132.0F + gone, 64, 64, 1.9F * glow, 1.9F * glow, 0.0F, 1728032848);
      }

      Paint.image("scene/candle_holder", x - 11.0F, bottom - 14.0F, 48, 20);
      Paint.part("scene/candle_body", x, bottom - 136.0F + gone, 26, 130 - gone, 0, gone, 26, 130, -1);
      Paint.part("scene/candle_body", x, bottom - 136.0F + gone, 26, 5, 0, 0, 26, 130, -1);
      if (lit) {
         Paint.image("scene/flame_" + this.now / 90L % 6L, x + 5.0F, bottom - 158.0F + gone, 16, 26);
      } else if (this.shown.phase.equals("out")) {
         Paint.image("scene/smoke_" + this.now / 140L % 5L, x + 5.0F, bottom - 162.0F + gone, 16, 30, -1426063361);
      }

      if (this.over(x - 6.0F, 130.0F, 38.0F, 158.0F)) {
         this.tooltip(
            "Candle " + (this.shown.candle + 1) + " of 3",
            -9846,
            lit ? this.pullsLeft() + " pulls left. A ticket uses up " + this.catalog.ticketNotches + "." : "It's out.",
            this.shown.candle == 2 ? "The debt is due when this one goes out." : "When it goes out you get a break. The debt is due after the third one."
         );
      }

      Paint.center(lit ? this.pullsLeft() + " pulls left" : "Out", 33.0F, 292.0F, 0.67F, lit && this.pullsLeft() <= 20 ? -28544 : -728132);
      float heat = (float)(this.shown.heatCap <= 0.0 ? 0.0 : this.shown.heat / this.shown.heatCap);
      Paint.image("ui/gauge", 0.0F, 152.0F, 14, 92);
      int full = Math.round(84.0F * Math.clamp(heat, 0.0F, 1.0F));
      if (full > 0) {
         Paint.part("ui/gauge_fill", 3.0F, 240 - full, 8, full, 0, 84 - full, 8, 84, -1);
      }

      Paint.icon("heat", 0.0F, 243.0F, 14.0F, this.shown.heat > 0.0 ? -1 : -9805736);
      if (this.over(0.0F, 150.0F, 14.0F, 108.0F)) {
         this.tooltip(
            "Heat " + Paint.number(this.shown.heat) + " of " + Paint.number(this.shown.heatCap),
            -26038,
            "Everything pays x" + Paint.number(1.0 + this.shown.heat * this.shown.heatPay) + " right now.",
            "Every win in a row makes it hotter. A losing pull cools it down."
         );
      }

      if (this.shown.heat > 0.0) {
         Paint.fit("x" + Paint.number(1.0 + this.shown.heat * this.shown.heatPay), 11.0F, 258.0F, 20.0F, 0.67F, -20384, 0.5F, true);
      }
   }

   private int pullsLeft() {
      return this.catalog.notches
         - (this.next != null && this.next.phase.equals("play") && this.next.candle == this.shown.candle ? this.next.notch : this.shown.notch);
   }

   private void sign() {
      int left = this.shown.phase.equals("fell") ? 3 : (this.shown.phase.equals("play") ? 3 - this.shown.candle : 2 - this.shown.candle);
      Paint.image("ui/sign", 220.0F, 0.0F, 200, 34);
      Paint.center("You owe " + Paint.money(this.shown.due), 320.0F, 9.0F, 1.33F, -7264);
      Paint.center(
         left <= 0
            ? "Pay up"
            : (this.shown.phase.equals("play") && left == 1 ? "Due when this candle goes out" : (left == 1 ? "1 candle left" : left + " candles left")),
         320.0F,
         21.0F,
         0.67F,
         left <= 1 ? -20342 : -728132
      );
      if (this.over(220.0F, 4.0F, 200.0F, 30.0F)) {
         String late = this.shown.expected > 0.0
            ? "Keep " + Paint.money(this.shown.expected) + " in the bank when this candle goes out, or the debt grows 6%."
            : "";
         this.tooltip(
            "Debt " + (this.shown.debt + 1) + " of 6",
            -7264,
            "Have this much in your purse and bank when the third candle goes out. If you're short you fall, and try the same debt again.",
            late,
            this.shown.fell > 0 ? "You have fallen " + this.shown.fell + (this.shown.fell == 1 ? " time on this one." : " times on this one.") : ""
         );
      }
   }

   private void corner() {
      Paint.nine("ui/plate", 24, 5, 2.0F, 2.0F, 204, 40, -1);
      Catalog.Stage stage = this.catalog.stage(this.shown.stage);
      Paint.fit("Prestige " + this.shown.prestige + ", " + stage.name, 8.0F, 6.0F, 192.0F, 1.0F, -728132, 0.0F, true);
      String night = this.shown.awarded ? "Overtime " + (this.shown.overtime + 1) : "Night " + (this.shown.nights + 1) + " of " + this.shown.nightsNeeded;
      Paint.text(night + ", debt " + (this.shown.debt + 1) + " of 6, candle " + (this.shown.candle + 1) + " of 3", 8.0F, 19.0F, 0.67F, -5203332);

      for (int i = 0; i < 8; i++) {
         Paint.icon("summoning_eye", 8 + i * 10, 29.0F, 9.0F, i < this.shown.eyes ? -1 : 1358954495);
      }

      Paint.text(
         this.shown.awarded
            ? "You already have the hat"
            : 8 - this.shown.eyes + (this.shown.eyes == 7 ? " Eye" : " Eyes") + " to go for Prestige " + (this.shown.prestige + 1),
         92.0F,
         31.0F,
         0.67F,
         -7345976
      );
      if (this.over(2.0F, 2.0F, 204.0F, 40.0F)) {
         this.tooltip(
            "Prestige " + this.shown.prestige + ": " + stage.name,
            -15814,
            stage.rule,
            this.shown.nightsNeeded == 1
               ? "Every Night you finish puts an Eye in the altar. Eight Eyes open the next Prestige."
               : this.shown.nightsNeeded + " Nights put an Eye in the altar. Eight Eyes open the next Prestige.",
            "The guide has the full list of what each Prestige gives you."
         );
      }

      for (int i = 0; i < this.shown.boons.size(); i++) {
         Catalog.Picture boon = this.catalog.boon(this.shown.boons.get(i));
         if (boon != null) {
            float x = 4 + i % 14 * 14;
            float y = 45 + i / 14 * 14;
            Paint.icon(boon.icon, x, y, 12.0F);
            if (this.over(x, y, 13.0F, 13.0F)) {
               this.tooltip(boon.name, -9846, boon.text, "You picked this. It lasts until the Night is over.");
            }
         }
      }

      Paint.nine("ui/plate", 24, 5, 434.0F, 2.0F, 204, 24, -1);
      Paint.icon("scale", 439.0F, 7.0F, 14.0F);
      Paint.text(String.valueOf(this.shown.scales), 456.0F, 6.0F, 1.0F, -15814);
      Paint.text("Golden Scales", 456.0F, 16.0F, 0.67F, -5203332);
      if (this.over(434.0F, 2.0F, 74.0F, 24.0F)) {
         this.tooltip("Golden Scales", -15814, "They buy upgrades you keep forever. You get them for finishing Nights, for feats and for every Prestige.");
      }

      Paint.icon("fragment", 578.0F, 7.0F, 14.0F);
      Paint.text(String.valueOf(this.shown.fragments), 595.0F, 6.0F, 1.0F, -29058);
      Paint.text("Fragments", 595.0F, 16.0F, 0.67F, -5203332);
      if (this.over(574.0F, 2.0F, 64.0F, 24.0F)) {
         this.tooltip("Dragon Fragments", -29058, "They buy Talismans in the shop. Scratch tickets drop them. You lose them when the Night is over.");
      }

      Catalog.Picture event = this.shown.event.isEmpty() ? null : this.catalog.event(this.shown.event);
      if (event != null && this.shown.phase.equals("play")) {
         Paint.icon(event.icon, 510.0F, 7.0F, 13.0F);
         Paint.wrap(event.name, 525.0F, Paint.rows(event.name, 48.0F, 0.67F) > 1 ? 7.0F : 11.0F, 48.0F, 0.67F, -9846, 0.0F, true);
         if (this.over(508.0F, 2.0F, 66.0F, 24.0F)) {
            this.tooltip(event.name, -9846, event.text);
         }
      }
   }

   private void money() {
      Paint.nine("ui/plate", 24, 5, 166.0F, 280.0F, 150, 20, -1);
      Paint.nine("ui/plate", 24, 5, 324.0F, 280.0F, 150, 20, -1);
      Paint.icon("coin", 170.0F, 283.0F, 14.0F);
      Paint.icon("bank", 328.0F, 283.0F, 14.0F);
      Paint.fit(Paint.money(this.purse), 188.0F, 286.0F, 90.0F, 1.0F, -15814, 0.0F, true);
      Paint.right("Purse", 310.0F, 287.0F, 0.67F, -5203332);
      Paint.fit(Paint.money(this.bank), 346.0F, 286.0F, 74.0F, 1.0F, -4200792, 0.0F, true);
      Paint.right("Bank, +" + Paint.number(this.shown.interest * 100.0) + "%", 468.0F, 287.0F, 0.67F, -5203332);
      if (this.over(166.0F, 280.0F, 150.0F, 20.0F)) {
         this.tooltip("Purse", -15814, "The coins you have on you. You buy tickets with them, and they count for the debt. If you fall, they're gone.");
      }

      if (this.over(324.0F, 280.0F, 150.0F, 20.0F)) {
         this.tooltip(
            "Bank",
            -4200792,
            "It grows "
               + Paint.number(this.shown.interest * 100.0)
               + "% every time a candle goes out, and it counts for the debt. You can put coins in between candles, but you can't take them out."
         );
      }

      double due = Math.max(1.0, this.shown.due);
      int banked = (int)Math.round(304.0 * Math.min(1.0, this.bank / due));
      int carried = (int)Math.round(304.0 * Math.min(1.0, (this.bank + this.purse) / due)) - banked;
      Paint.nine("ui/meter", 100, 10, 2, 166.0F, 302.0F, 308, 10, -1);
      Paint.rect(168.0F, 304.0F, banked, 6.0F, -8538527);
      Paint.rect(168 + banked, 304.0F, carried, 6.0F, -1464018);
      Paint.rect(168.0F, 304.0F, banked + carried, 1.7F, 1157627903);
      if (this.shown.expected > 0.0) {
         Paint.rect(168.0F + (float)(304.0 * Math.min(1.0, this.shown.expected / due)), 302.0F, 1.4F, 10.0F, -1748164);
      }

      double done = (this.bank + this.purse) / due;
      Paint.center(done >= 1.0 ? "You can pay the debt" : (int)Math.floor(done * 100.0) + "% of the debt", 320.0F, 304.0F, 0.67F, -1);
      if (this.over(166.0F, 301.0F, 308.0F, 12.0F)) {
         this.tooltip(
            "How much of the debt you have",
            -728132,
            "Green is the bank, gold is the purse.",
            this.shown.expected > 0.0 ? "The bank has to reach the red line before this candle goes out, or the debt grows 6%." : ""
         );
      }
   }

   void wallet(Snap state) {
      Paint.nine("ui/plate", 24, 5, 12.0F, 328.0F, 210, 22, -1);
      Paint.icon("bank", 17.0F, 332.0F, 14.0F);
      Paint.fit(Paint.money(state.bank), 34.0F, 335.0F, 56.0F, 1.0F, -4200792, 0.0F, true);
      Paint.icon("fragment", 96.0F, 332.0F, 14.0F);
      Paint.text(String.valueOf(state.fragments), 113.0F, 335.0F, 1.0F, -29058);
      Paint.icon("scale", 158.0F, 332.0F, 14.0F);
      Paint.text(String.valueOf(state.scales), 175.0F, 335.0F, 1.0F, -15814);
   }

   private void holsters() {
      if (!this.shown.weapons.getFirst().isEmpty()) {
         int mana = (int)Math.round(116.0 * Math.clamp(this.mana() / Math.max(1.0, this.shown.manaCap), 0.0, 1.0));
         Paint.nine("ui/meter", 100, 10, 2, 6.0F, 303.0F, 120, 11, -1);
         Paint.rect(8.0F, 305.0F, mana, 7.0F, -13668416);
         Paint.rect(8.0F, 305.0F, mana, 1.7F, 1442840575);
         Paint.center("Mana " + (int)this.mana() + " of " + (int)this.shown.manaCap, 66.0F, 305.5F, 0.67F, -1);
         if (this.over(6.0F, 303.0F, 120.0F, 11.0F)) {
            this.tooltip("Mana", -7550721, "Every pull gives you some. Your weapon's ability uses it.");
         }

         for (int i = 0; i < 2; i++) {
            float x = 6 + i * 40;
            Catalog.Weapon weapon = this.catalog.weapon(this.shown.weapons.get(i));
            boolean open = i < this.shown.holsters;
            boolean ready = open && this.charged(i);
            Paint.image(this.aim != i && !ready ? "ui/slot" : "ui/slot_hot", x, 318.0F, 36, 36, open ? -1 : -1996488705);
            if (!open) {
               Paint.icon("lock", x + 11.0F, 329.0F, 14.0F, -1711276033);
               if (this.over(x, 318.0F, 36.0F, 36.0F)) {
                  this.tooltip("Second weapon", -5203332, "Get Second Holster in Upgrades, under Heat.");
               }
            } else if (weapon != null) {
               int cost = this.shown.cost.getOrDefault(weapon.id, 0);
               Paint.icon(weapon.id, x + 5.0F, 323.0F, 26.0F);
               float missing = 1.0F - (float)Math.clamp(this.mana() / Math.max(1, cost), 0.0, 1.0);
               Paint.rect(x + 3.0F, 321.0F, 30.0F, 30.0F * missing, -1341783035);
               if (ready && this.aim != i) {
                  this.glow(x + 1.0F, 319.0F, 34.0F, 34.0F);
               }

               Paint.right(String.valueOf(cost), x + 33.0F, 345.0F, 0.67F, ready ? -7550721 : -728132);
               Paint.rect(x + 2.0F, 320.0F, 9.0F, 9.0F, ready ? -15814 : -12964832);
               Paint.text(i == 0 ? "Q" : "R", x + 6.7F, 322.0F, 0.67F, ready ? -14018032 : -728132, 0.5F, false);
               if (this.over(x, 318.0F, 36.0F, 36.0F)) {
                  this.tooltip(
                     weapon.name,
                     -18358,
                     weapon.text,
                     "Uses "
                        + cost
                        + " mana. "
                        + (
                           ready
                              ? "Ready: press " + "QR".charAt(i) + " or click."
                              : (this.mana() < cost ? "You need " + (int)Math.ceil(cost - this.mana()) + " more." : "")
                        )
                  );
               }

               int slot = i;
               this.hit(x, 318.0F, 36.0F, 36.0F, () -> this.weapon(slot));
            }
         }

         Catalog.Pet pet = this.catalog.pet(this.shown.pet);
         if (pet != null) {
            Paint.image("ui/slot", 90.0F, 318.0F, 36, 36);
            Paint.icon("pet_" + pet.id, 95.0F, 323.0F, 26.0F);
            int level = this.book().petLevel(pet.id);
            Paint.right(String.valueOf(level), 124.0F, 346.0F, 0.67F, -8662935);
            if (this.over(90.0F, 318.0F, 36.0F, 36.0F)) {
               this.tooltip(pet.name + ", level " + level, -8662935, this.petText(pet, level), "Your pet. It levels up a little with every pull.");
            }
         }
      }
   }

   String petText(Catalog.Pet pet, int level) {
      String var4 = pet.id;

      String amount = switch (var4) {
         case "WOLF" -> Paint.number(0.08 * level) + "% per point";
         case "SHEEP" -> Paint.number(0.3 * level) + "%";
         case "GOLDEN_DRAGON" -> Paint.number(0.6 * level) + "%";
         default -> Paint.number(0.8 * level) + "%";
      };
      return pet.text.replace("#", amount);
   }

   private void buttons() {
      boolean play = this.shown.phase.equals("play");
      this.button("Shop", "fragment", 490.0F, 316.0F, 72, 20, play && this.shown.shopOpen() && !this.slips.active(), this::openShop);
      if (play && this.bargain() && this.live) {
         this.glow(490.0F, 316.0F, 72.0F, 20.0F);
      }

      this.button("Upgrades", 490.0F, 337.0F, 72, true, () -> this.openBook(0));
      this.button("Guide", "question", 566.0F, 316.0F, 70, 20, true, () -> this.openBook(5));
      this.button("Menu", 566.0F, 337.0F, 70, true, () -> this.over = HoardScreen.Over.PAUSE);
      if (play && this.book().tree("minion") != 0 && !this.slips.active()) {
         if (this.button(auto ? "Auto: on" : "Auto: off", 454.0F, 210.0F, 58, true, () -> {
            auto = !auto;
            Noise.SQUISH.play();
         })) {
            this.tooltip(
               "Goop Minion", -8662935, auto ? "He's pulling for you. Click to stop him." : "Click and he pulls the lever for you until the candle is out."
            );
         }
      }
   }

   private void openShop() {
      this.cranking = false;
      this.over = this.over == HoardScreen.Over.SHOP ? HoardScreen.Over.NONE : HoardScreen.Over.SHOP;
      this.shopAt = this.now;
      Noise.CARD.play();
   }

   void openBook(int tab) {
      this.cranking = false;
      this.over = HoardScreen.Over.BOOK;
      this.ledger.open(tab);
      Noise.CARD.play(0.9F);
   }

   float slotX(int index) {
      int slots = Math.max(this.shown.slots, this.shown.worn.length);
      float pitch = Math.min(38.0F, 336.0F / slots);
      return 318.0F - slots * pitch / 2.0F + index * pitch;
   }

   private void worn() {
      int slots = Math.max(this.shown.slots, this.shown.worn.length);

      for (int i = 0; i < slots; i++) {
         float x = this.slotX(i);
         boolean here = this.over(x, 318.0F, 36.0F, 36.0F);
         Paint.image((!here || this.dragging < 0) && this.picked != i ? "ui/slot" : "ui/slot_hot", x, 318.0F, 36, 36);
         if (i >= this.shown.worn.length && here && this.dragging < 0) {
            this.tooltip("Empty Talisman slot", -5203332, "Buy Talismans in the shop with Dragon Fragments.");
         }

         if (i < this.shown.worn.length && this.dragging != i) {
            String id = this.shown.worn[i].get(0).getAsString();
            Catalog.Talisman talisman = this.catalog.talisman(id);
            if (talisman != null) {
               float jump = this.now - this.firedAt[i] < 260L ? (float)Math.sin((this.now - this.firedAt[i]) / 260.0 * Math.PI) : 0.0F;
               Paint.rect(x + 4.0F, 350.0F, 28.0F, 1.7F, Paint.TIER[talisman.tier]);
               Paint.icon(id, x + 4.0F - jump * 3.0F, 322.0F - jump * 9.0F, 28.0F + jump * 6.0F);
               int charge = this.shown.worn[i].get(1).getAsInt();
               if (charge > 0) {
                  Paint.right(String.valueOf(charge), x + 34.0F, 342.0F, 0.67F, -728132);
               }

               if (here && this.dragging < 0) {
                  this.tooltip(
                     talisman.name,
                     Paint.TIER[talisman.tier],
                     this.catalog.tiers.get(talisman.tier),
                     talisman.text,
                     "Works by itself, from left to right, until the Night is over." + (this.shown.shopOpen() ? " Click to sell it, drag to move it." : "")
                  );
               }
            }
         }
      }

      if (this.dragging >= 0 && this.dragging < this.shown.worn.length) {
         Paint.icon(this.shown.worn[this.dragging].get(0).getAsString(), this.mx - 15.0F, this.my - 15.0F, 30.0F);
      }

      if (this.picked >= 0 && this.picked < this.shown.worn.length && this.shown.shopOpen()) {
         int index = this.picked;
         float xx = Math.clamp(this.slotX(index) - 22.0F, 150.0F, 420.0F);
         if (this.button("Sell for " + this.shown.worn[index].get(2).getAsInt(), "fragment", xx, 296.0F, 82, 20, true, () -> {
            this.picked = -1;
            Noise.COIN.play(0.8F);
            this.send("sell", "i", index);
         })) {
            this.tooltip("Sell it", -728132, "Fragments only. No coins.");
         }
      }
   }

   private void rack() {
      int count = this.shown.tickets.length;
      if (count != 0) {
         boolean list = count <= 5;
         int rows = list ? count : (count + 1) / 2;
         int step = list ? 32 : Math.min(30, 112 / rows);
         boolean free = this.shown.nextFree;
         boolean room = this.shown.notch + this.catalog.ticketNotches <= this.catalog.notches;
         Paint.nine("ui/panel", 48, 8, 526.0F, 28.0F, 112, 22 + step * (rows - 1) + 36, -1);
         Paint.center(
            free ? "Next ticket is free" : (list ? "Scratch tickets" : "Tickets, " + Paint.money(this.shown.tickets[0].get(1).getAsDouble()) + " each"),
            582.0F,
            36.0F,
            0.67F,
            free ? -8662935 : -728132
         );
         int raised = -1;

         for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < count; i++) {
               float x = list ? 534.0F : 536 + i % 2 * 48;
               float y = 45 + (list ? i : i / 2) * step;
               int wide = list ? 98 : 44;
               boolean hover = this.over(x, y, wide, !list && i / 2 != (count - 1) / 2 ? step : 30.0F);
               if (pass == 0 && hover) {
                  raised = i;
               }

               if (pass == 0 != (i == raised)) {
                  String id = this.shown.tickets[i].get(0).getAsString();
                  Catalog.Ticket ticket = this.catalog.ticket(id);
                  double price = this.shown.tickets[i].get(1).getAsDouble();
                  boolean can = (free || this.shown.purse >= price) && room;
                  if (hover) {
                     Paint.outline(x - 1.4F, y - 1.4F, wide + 2.8F, 32.8F, 1.4F, -15814);
                  }

                  Paint.image("ticket/" + id + "_small", x, y, 44, 30, can ? -1 : -8949654);
                  if (list) {
                     float line = Paint.wrap(ticket.name, x + 48.0F, y + 4.0F, 50.0F, 0.67F, can ? -728132 : -5203332, 0.0F, true);
                     Paint.text(free ? "Free" : Paint.money(price), x + 48.0F, line + 1.0F, 1.0F, free ? -8662935 : (can ? -15814 : -3121072));
                  }

                  this.hit(
                     x,
                     y,
                     wide,
                     list ? 30.0F : step,
                     () -> {
                        if (!can && !this.slips.active() && this.next == null) {
                           Noise.NO.play();
                           this.pop(
                              room ? "You need " + Paint.money(price - this.shown.purse) + " more coins in your purse" : "Not enough candle left for a ticket",
                              320.0F,
                              268.0F,
                              1.0F,
                              -28544,
                              1600L
                           );
                        } else {
                           this.ticket(id);
                        }
                     }
                  );
                  if (hover) {
                     int level = Catalog.level(this.catalog.mastery, this.book().count("tickets_" + id));
                     this.tooltip(
                        ticket.name,
                        -9846,
                        ticket.text,
                        free
                           ? "This one is free."
                           : "Costs " + Paint.money(price) + " coins. The price goes up with each one you buy and drops back with the next candle.",
                        "It uses up " + this.catalog.ticketNotches + " pulls of the candle and usually drops a Fragment.",
                        level > 0 ? "Level " + level + ": pays " + level * 5 + "% more, and " + level + "% more of them are gold." : "",
                        "Click it or press " + (i + 1) % 10 + "."
                     );
                  }
               }
            }
         }
      }
   }

   private void between(boolean fell) {
      this.shop(46.0F, false);
      int y = 212;
      Paint.nine("ui/panel", 48, 8, 166.0F, y, 308, 64, -1);
      if (fell) {
         Paint.center("You were short, so you fell", 320.0F, y + 9, 1.0F, -28544);
         Paint.center(
            "The coins you made are gone. Your Talismans are still on, and the debt is down to " + Paint.money(this.shown.due) + ".",
            320.0F,
            y + 22,
            0.67F,
            -728132
         );
         this.button("Try again", "candle", 250.0F, y + 34, 140, 22, true, this::light);
      } else {
         boolean last = this.shown.candle >= 2;
         double all = this.shown.purse + this.shown.bank;
         String have = "You have " + Paint.money(all) + " of " + Paint.money(this.shown.due);
         if (last) {
            boolean enough = all >= this.shown.due;
            Paint.center(have, 320.0F, y + 9, 1.0F, enough ? -728132 : -28544);
            Paint.center(
               enough
                  ? "What's left over goes in your bank for the next debt."
                  : "You're " + Paint.money(this.shown.due - all) + " short. You lose the coins you made and try this debt again.",
               320.0F,
               y + 22,
               0.67F,
               -728132
            );
            this.button(enough ? "Pay " + Paint.money(this.shown.due) : "Take the fall", enough ? "coins" : "skull", 235.0F, y + 34, 170, 22, true, this::light);
         } else {
            Paint.center(have, 320.0F, y + 9, 1.0F, -728132);
            Paint.center(
               "The bank grows " + Paint.number(this.shown.interest * 100.0) + "% when the next candle goes out. Keep some coins for tickets.",
               320.0F,
               y + 22,
               0.67F,
               -728132
            );
            boolean some = this.shown.purse >= 1.0;
            this.button("Bank half", 174.0F, y + 35, 74, some, () -> this.send("deposit", "part", 0.5));
            this.button("Bank all", 252.0F, y + 35, 74, some, () -> this.send("deposit", "part", 1));
            this.button("Light candle " + (this.shown.candle + 2), "candle", 332.0F, y + 34, 134, 22, true, this::light);
         }
      }
   }

   private void light() {
      if (this.ready(this::light, false)) {
         this.send("light");
      }
   }

   private void shop(float y, boolean drawer) {
      int count = this.shown.shop.length;
      int pitch = Math.min(102, 620 / Math.max(1, count + 1));
      float left = 320.0F - (count * pitch + 74) / 2.0F;

      for (int i = 0; i < count; i++) {
         int index = i;
         Catalog.Talisman talisman = this.catalog.talisman(this.shown.shop[i].get(0).getAsString());
         int price = this.shown.shop[i].get(1).getAsInt();
         if (talisman != null) {
            float in = Paint.back(Paint.part(this.now, this.shopAt + i * 55L, 260L));
            float x = left + i * pitch;
            float top = y - (1.0F - in) * 170.0F;
            boolean hover = this.over(x, y + 10.0F, 96.0F, 146.0F);
            if (hover) {
               top -= 3.0F;
            }

            Paint.image("ui/card", x, top, 96, 128);
            Paint.rect(x + 9.0F, top + 107.6F, 78.0F, 14.0F, -3102868);
            Paint.center(
               this.catalog.tiers.get(talisman.tier),
               x + 48.0F,
               top + 111.0F,
               0.67F,
               Paint.mix(Paint.TIER[talisman.tier], -12967920, talisman.tier == 0 ? 0.7F : 0.25F)
            );
            Paint.rect(x + 32.0F, top + 39.0F, 32.0F, 30.0F, 859380744);
            Paint.icon(talisman.id, x + 34.0F, top + 40.0F, 28.0F);
            Paint.fit(talisman.name, x + 48.0F, top + 71.0F, 84.0F, 1.0F, -12969976, 0.5F, false);
            Paint.wrap(talisman.text, x + 48.0F, top + 82.0F, 82.0F, 0.67F, -11916780, 0.5F, false);
            boolean can = this.shown.fragments >= price && this.shown.worn.length < this.shown.slots;
            this.button("Buy: " + price, "fragment", x + 12.0F, top + 130.0F, 72, 20, can, () -> {
               Noise.BUY.play();
               this.send("buy", "i", index);
            });
            if (hover && !can) {
               this.tooltip(
                  talisman.name,
                  Paint.TIER[talisman.tier],
                  this.shown.worn.length >= this.shown.slots
                     ? "No free slot. Sell something first."
                     : "You need " + (price - this.shown.fragments) + " more Fragments. Scratch tickets drop them."
               );
            }
         }
      }

      float xx = left + count * pitch + 2.0F;
      if (count == 0) {
         Paint.center("Sold out", 300.0F, y + 60.0F, 1.33F, -5203332);
      }

      String cost = this.shown.rollPrice == 0 ? "Free" : String.valueOf(this.shown.rollPrice);
      if (this.button(cost, this.shown.rollPrice == 0 ? "wheel" : "fragment", xx, y + 62.0F, 66, 22, this.shown.fragments >= this.shown.rollPrice, () -> {
         this.shopAt = this.now;
         Noise.CARD.play();
         this.send("reroll");
      })) {
         this.tooltip(
            "New stock",
            -728132,
            "Swaps everything on the shelf.",
            this.shown.rollPrice == 0
               ? "This one is free."
               : "Costs " + this.shown.rollPrice + (this.shown.rollPrice == 1 ? " Fragment." : " Fragments.") + " Goes up every time."
         );
      }

      Paint.center("New stock", xx + 33.0F, y + 52.0F, 0.67F, -728132);
      Paint.nine("ui/plate", 24, 5, 180.0F, y + 151.0F, 280, 14, -1);
      Paint.center(
         "You have "
            + this.shown.fragments
            + (this.shown.fragments == 1 ? " Fragment" : " Fragments")
            + ". Talismans work by themselves until the Night is over.",
         320.0F,
         y + 155.0F,
         0.67F,
         -728132
      );
      if (drawer) {
         Paint.center("The candle waits while you shop.", 320.0F, y + 166.0F, 0.67F, -5203332);
         this.worn();
         this.button("Back", 285.0F, 250.0F, 70, true, () -> this.over = HoardScreen.Over.NONE);
      }
   }

   void bubbleAt(float x, float y) {
      float t = Paint.part(this.now, this.bubbleAt, 3800L);
      if (!(t >= 1.0F) && !this.bubble.isEmpty()) {
         this.drawBubble(this.bubble, x, y, Math.min(1.0F, (1.0F - t) * 6.0F) * Paint.ease((float)(this.now - this.bubbleAt) / 140.0F), 126);
      }
   }

   void drawBubble(String text, float x, float y, float alpha, int most) {
      int rows = Paint.rows(text, most, 0.67F);
      int w = rows > 1 ? most + 14 : Math.round(Paint.width(text, 0.67F)) + 14;
      int h = Math.max(20, 11 + rows * 7);
      int color = Paint.alpha(-1, alpha);
      Paint.nine("ui/bubble", 48, 32, 6, x, y, w, h, color);
      Paint.image("ui/bubble_tail", x + 8.0F, y + h - 2.0F, 10, 8, color);
      Paint.wrap(text, x + 7.0F, y + 6.0F, most, 0.67F, Paint.alpha(-14018032, alpha), 0.0F, false);
   }

   private void pause() {
      Paint.nine("ui/panel", 48, 8, 230.0F, 84.0F, 180, 200, -1);
      Paint.center("The Hoard", 320.0F, 96.0F, 1.67F, -15814);
      long hours = this.shown.playedMs / 3600000L;
      Paint.center(hours + "h " + this.shown.playedMs / 60000L % 60L + "m played. It saves as you go.", 320.0F, 116.0F, 0.67F, -5203332);
      this.button("Keep playing", 250.0F, 132.0F, 140, true, () -> this.over = HoardScreen.Over.NONE);
      this.button("How to play", 250.0F, 156.0F, 140, true, () -> this.openBook(5));
      this.button("Upgrades and numbers", 250.0F, 180.0F, 140, true, () -> this.openBook(0));
      this.button("Options", 250.0F, 204.0F, 140, true, () -> this.minecraft.setScreen(new OptionsScreen(this, this.minecraft.options, false)));
      this.button("Other profiles", 250.0F, 228.0F, 140, true, () -> this.command("profiles"));
      this.button("Leave DragSim", 250.0F, 252.0F, 140, true, () -> this.minecraft.disconnectFromWorld(Component.literal("See you later")));
   }

   private void command(String command) {
      this.over = HoardScreen.Over.NONE;
      if (this.minecraft.player != null) {
         this.minecraft.player.connection.sendCommand(command);
      }
   }

   public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
      if (event.button() == 0) {
         this.held = true;
      }

      if (this.shown == null) {
         return true;
      } else if (event.button() == 1) {
         if (this.aim >= 0) {
            this.aim = -1;
         } else if (this.over != HoardScreen.Over.NONE) {
            this.over = HoardScreen.Over.NONE;
         }

         return true;
      } else if (event.button() != 0) {
         return true;
      } else if (this.over == HoardScreen.Over.NONE && this.rooms.click()) {
         return true;
      } else if (this.slips.active() && this.over == HoardScreen.Over.NONE && this.slips.click()) {
         return true;
      } else {
         boolean arrange = this.over == HoardScreen.Over.SHOP || this.over == HoardScreen.Over.NONE && !this.slips.active() && this.atTable();
         if (arrange && this.my >= 318.0F && this.my < 354.0F) {
            for (int i = 0; i < this.shown.worn.length; i++) {
               if (this.mx >= this.slotX(i) && this.mx < this.slotX(i) + 36.0F) {
                  this.dragging = i;
                  this.dragX = this.mx;
                  this.dragY = this.my;
                  return true;
               }
            }
         }

         for (int ix = this.hits.size() - 1; ix >= 0; ix--) {
            HoardScreen.Hit hit = this.hits.get(ix);
            if (!(this.mx < hit.x) && !(this.mx >= hit.x + hit.w) && !(this.my < hit.y) && !(this.my >= hit.y + hit.h)) {
               if (hit.w < 200.0F) {
                  Noise.CLICK.play();
               }

               hit.click.run();
               return true;
            }
         }

         this.picked = -1;
         return true;
      }
   }

   public boolean mouseReleased(MouseButtonEvent event) {
      if (event.button() != 0) {
         return true;
      } else {
         this.held = this.cranking = false;
         if (this.dragging < 0) {
            return true;
         } else {
            int from = this.dragging;
            this.dragging = -1;
            if (Math.abs(this.mx - this.dragX) + Math.abs(this.my - this.dragY) < 5.0F) {
               this.picked = this.picked == from ? -1 : from;
               Noise.CLICK.play();
               return true;
            } else {
               for (int to = 0; to < this.shown.worn.length; to++) {
                  if (this.mx >= this.slotX(to) && this.mx < this.slotX(to) + 36.0F && this.my > 300.0F && to != from) {
                     this.send("move", "from", from, "to", to);
                     Noise.PEN.play();
                     break;
                  }
               }

               return true;
            }
         }
      }
   }

   public boolean mouseScrolled(double x, double y, double sideways, double amount) {
      if (this.over == HoardScreen.Over.BOOK) {
         this.ledger.scroll((float)amount);
      }

      return true;
   }

   public boolean keyPressed(KeyEvent event) {
      if (this.shown == null) {
         return true;
      } else {
         int key = event.key();
         if (key == 256) {
            if (this.aim >= 0) {
               this.aim = -1;
            } else {
               this.over = this.over == HoardScreen.Over.NONE ? HoardScreen.Over.PAUSE : HoardScreen.Over.NONE;
            }

            return true;
         } else if (key == 84 || key == 47) {
            this.cranking = this.spaceDown = this.held = false;
            this.minecraft.setScreen(new ChatScreen(key == 47 ? "/" : "", false));
            return true;
         } else if (key != 258 && key != 66) {
            if (key == 71) {
               if (this.over == HoardScreen.Over.BOOK) {
                  this.over = HoardScreen.Over.NONE;
               } else {
                  this.openBook(5);
               }

               return true;
            } else if (this.over == HoardScreen.Over.SHOP && key == 69) {
               this.over = HoardScreen.Over.NONE;
               return true;
            } else if (this.over != HoardScreen.Over.NONE) {
               return true;
            } else if (key != 32 && key != 257) {
               if (!this.shown.phase.equals("play")) {
                  return true;
               } else {
                  if (key == 69 && !this.slips.active()) {
                     this.openShop();
                  }

                  if (key == 81) {
                     this.weapon(0);
                  }

                  if (key == 82) {
                     this.weapon(1);
                  }

                  if (key >= 48 && key <= 57) {
                     int index = (key - 48 + 9) % 10;
                     if (index < this.shown.tickets.length) {
                        this.ticket(this.shown.tickets[index].get(0).getAsString());
                     } else if (this.slips.active() && index < 10 && this.next == null) {
                        this.slips.toss();
                     }
                  }

                  return true;
               }
            } else if (this.spaceDown) {
               return true;
            } else {
               this.spaceDown = true;
               if (this.rooms.click()) {
                  return true;
               } else {
                  if (this.slips.active()) {
                     this.slips.toss();
                  } else if (this.shown.phase.equals("play")) {
                     this.crank();
                  }

                  return true;
               }
            }
         } else {
            if (this.over == HoardScreen.Over.BOOK) {
               this.over = HoardScreen.Over.NONE;
            } else {
               this.openBook(0);
            }

            return true;
         }
      }
   }

   public boolean keyReleased(KeyEvent event) {
      if (event.key() == 32 || event.key() == 257) {
         this.spaceDown = this.cranking = false;
      }

      return true;
   }

   public boolean shouldCloseOnEsc() {
      return false;
   }

   public boolean isPauseScreen() {
      return false;
   }

   private record Heard(String text, long at) {
   }

   private record Hit(float x, float y, float w, float h, Runnable click) {
   }

   private record Later(long at, Runnable run) {
   }

   static enum Over {
      NONE,
      SHOP,
      BOOK,
      PAUSE;
   }

   private record Pop(String text, float x, float y, float scale, int color, long at, long life) {
   }

   private record Toast(String icon, String title, String text, int color) {
   }
}
