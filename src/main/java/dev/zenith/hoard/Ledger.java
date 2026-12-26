package dev.zenith.hoard;

import com.google.gson.JsonArray;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Ledger {
   static final int GUIDE = 5;
   static final int HOW = 0;
   static final int PRESTIGE = 8;
   static final int PRICES = 9;
   private static final String[] TABS = new String[]{"Upgrades", "Talismans", "Feats", "Numbers", "Loadout", "Guide"};
   private static final int[] ORDER = new int[]{5, 0, 1, 2, 3, 4};
   private static final String[] PAGES = new String[]{
      "How it works", "The machine", "Coins and debts", "Scratch tickets", "Talismans", "Weapons and mana", "Bonuses", "Nights and Eyes", "Prestige", "Prices"
   };
   private static final int[][] SHAPES = new int[][]{
      {5, 6, 7},
      {5, 6, 7, 8},
      {5, 6, 7, 8, 9},
      {2, 7, 12},
      {1, 7, 13},
      {0, 6, 12, 8, 4},
      {1, 2, 3, 6, 8, 11, 12, 13},
      {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14}
   };
   private static final String[] BRANCHES = new String[]{"Reels", "Heat", "Tickets", "Shop", "Bank"};
   private static final float[] BRANCH_AT = new float[]{0.5F, 2.0F, 3.5F, 5.5F, 7.5F};
   private static final float LEFT = 26.0F;
   private static final float TOP = 58.0F;
   private final HoardScreen s;
   private int tab;
   private int slot;
   private int page;
   private boolean first;
   private float at;
   private float scroll;
   private float shownScroll;
   private int tier = -1;

   Ledger(HoardScreen screen) {
      this.s = screen;
   }

   void open(int which) {
      this.tab = which;
      this.scroll = this.shownScroll = 0.0F;
      if (which == 0) {
         this.s.tip("tree");
      }

      if (which == 5) {
         this.first = this.s.tip("guide");
      }
   }

   void read(int which) {
      this.page = which;
      this.s.openBook(5);
   }

   void scroll(float amount) {
      this.scroll = Math.max(0.0F, this.scroll - amount * 22.0F);
   }

   void draw() {
      Paint.nine("ui/panel", 48, 8, 12.0F, 26.0F, 616, 312, -1);

      for (int i = 0; i < ORDER.length; i++) {
         int index = ORDER[i];
         float x = 22 + i * 88;
         boolean on = this.tab == index;
         Paint.nine("ui/tab", 24, 6, x, on ? 6.0F : 9.0F, 85, 24, on ? -1 : -5727088);
         Paint.center(TABS[index], x + 42.0F, on ? 14.0F : 16.0F, 1.0F, on ? -15814 : -5203332);
         this.s.hit(x, 6.0F, 85.0F, 22.0F, () -> this.open(index));
      }

      this.s.button("Close", 556.0F, 6.0F, 66, true, () -> this.s.over = HoardScreen.Over.NONE);
      this.shownScroll = this.shownScroll + (this.scroll - this.shownScroll) * 0.3F;
      switch (this.tab) {
         case 0:
            this.tree();
            break;
         case 1:
            this.talismans();
            break;
         case 2:
            this.feats();
            break;
         case 3:
            this.numbers();
            break;
         case 4:
         default:
            this.loadout();
            break;
         case 5:
            this.guide();
      }
   }

   private void tree() {
      Book book = this.s.book();
      Paint.icon("scale", 26.0F, 37.0F, 16.0F);
      Paint.text("You have " + this.s.shown.scales + " Golden Scales", 46.0F, 41.0F, 1.0F, -15814);
      Paint.right("You keep these forever. Golden Scales come from Nights, feats and prestiges.", 614.0F, 42.0F, 0.67F, -5203332);

      for (int i = 0; i < 5; i++) {
         Paint.center(BRANCHES[i], 60.0F + BRANCH_AT[i] * 65.0F, 58.0F, 1.0F, -9846);
      }

      for (Catalog.Node node : this.s.catalog.tree) {
         if (!node.needs.isEmpty()) {
            Catalog.Node from = this.s.catalog.node(node.needs);
            boolean on = book.tree(node.needs) > 0;
            float x0 = x(from);
            float y0 = y(from);
            float x1 = x(node);
            float y1 = y(node);
            int color = on ? -5211604 : -11912144;
            float bend = y1 - 21.0F;
            Paint.line(x0, y0, x0, bend, 2.0F, color);
            if (x0 != x1) {
               Paint.line(Math.min(x0, x1) - 1.0F, bend, Math.max(x0, x1) + 1.0F, bend, 2.0F, color);
            }

            Paint.line(x1, bend, x1, y1, 2.0F, color);
         }
      }

      for (Catalog.Node nodex : this.s.catalog.tree) {
         int level = book.tree(nodex.id);
         boolean open = nodex.needs.isEmpty() || book.tree(nodex.needs) > 0;
         boolean full = level >= nodex.max;
         int cost = nodex.cost * (level + 1);
         boolean can = open && !full && this.s.shown.scales >= cost;
         float x = x(nodex);
         float y = y(nodex);
         boolean hover = this.s.over(x - 31.0F, y - 14.0F, 62.0F, 39.0F);
         if (can) {
            Paint.sprite("ui/glow", x, y, 64, 64, 0.75F + 0.06F * (float)Math.sin(this.s.now / 240.0 + x), 0.75F, 0.0F, -1996504518);
         }

         Paint.sprite(
            full ? "ui/node_max" : (level > 0 ? "ui/node_on" : "ui/node"), x, y, 26, 26, hover ? 1.15F : 1.0F, hover ? 1.15F : 1.0F, 0.0F, open ? -1 : -8753048
         );
         int rows = Math.round((float)Paint.rows(nodex.name, 62.0F, 0.67F));
         Paint.rect(x - 30.0F, y + 13.0F, 60.0F, rows * 7 + 1, -434236142);
         Paint.wrap(nodex.name, x, y + 14.0F, 62.0F, 0.67F, full ? -15814 : (open ? -728132 : -8753048), 0.5F, true);
         if (!full && open) {
            Paint.text(String.valueOf(cost), x + 15.0F, y - 9.0F, 0.67F, can ? -15814 : -3121072);
         }

         if (!full && nodex.max > 1 && level > 0) {
            Paint.right(level + "/" + nodex.max, x + 23.0F, y + 4.0F, 0.67F, -728132);
         }

         if (hover) {
            this.s
               .tooltip(
                  nodex.name + (nodex.max > 1 ? "  " + level + "/" + nodex.max : ""),
                  full ? -15814 : -728132,
                  nodex.text + (nodex.max > 1 ? " per level." : "."),
                  full
                     ? "That's all of it."
                     : (!open ? "Get " + this.s.catalog.node(nodex.needs).name + " first." : cost + (cost == 1 ? " Golden Scale" : " Golden Scales"))
               );
         }

         if (can) {
            this.s.hit(x - 31.0F, y - 14.0F, 62.0F, 39.0F, () -> {
               Noise.EYE.play(1.2F);
               this.s.dust.sparks(x, y, 16, 90.0F, -15814);
               this.s.send("tree", "id", nodex.id);
            });
         }
      }
   }

   private static float x(Catalog.Node node) {
      return 60.0F + node.col * 65;
   }

   private static float y(Catalog.Node node) {
      return 88.0F + node.row * 43;
   }

   private void talismans() {
      Book book = this.s.book();
      int known = 0;

      for (Catalog.Talisman talisman : this.s.catalog.talismans) {
         if (book.known.contains(talisman.id)) {
            known++;
         }
      }

      Paint.text(known + " of " + this.s.catalog.talismans.size() + " unlocked", 26.0F, 41.0F, 1.0F, -728132);

      for (int i = 0; i < this.s.catalog.tiers.size(); i++) {
         int index = i;
         String name = this.s.catalog.tiers.get(i);
         float x = 182 + i * 62;
         boolean on = this.tier < 0 || this.tier == i;
         Paint.nine("ui/plate", 24, 5, x, 36.0F, 60, 16, on ? -1 : -9805220);
         Paint.center(name, x + 30.0F, 41.0F, 0.67F, on ? Paint.TIER[i] : -5203332);
         this.s.hit(x, 36.0F, 60.0F, 16.0F, () -> this.tier = this.tier == index ? -1 : index);
      }

      int at = 0;

      for (Catalog.Talisman talismanx : this.s.catalog.talismans) {
         if (this.tier < 0 || talismanx.tier == this.tier) {
            float x = 26 + at % 19 * 31;
            float y = 58 + at / 19 * 33;
            at++;
            boolean have = book.known.contains(talismanx.id);
            boolean cursed = talismanx.tier == 6;
            boolean reach = talismanx.from <= this.s.shown.stage;
            boolean hover = this.s.over(x, y, 30.0F, 32.0F);
            Paint.sprite(hover ? "ui/slot_hot" : "ui/slot", x + 15.0F, y + 15.0F, 36, 36, 0.83F, 0.83F, 0.0F, !have && (!cursed || !reach) ? -7699846 : -1);
            Paint.icon(talismanx.id, x + 3.0F, y + 3.0F, 24.0F, !have && (!cursed || !reach) ? (reach ? -14015456 : -15593972) : -1);
            if (have) {
               Paint.rect(x + 6.0F, y + 27.0F, 18.0F, 1.4F, Paint.TIER[talismanx.tier]);
            }

            if (hover) {
               String where = have
                  ? "The shop can sell it, for " + this.s.catalog.prices[talismanx.tier] + " Fragments."
                  : (
                     cursed
                        ? "Cursed. It turns up in the shop when it wants to."
                        : (reach ? "Not yet. Every Eye you put in the altar lets you pick one of three." : "From Prestige " + (talismanx.from - 1) + ".")
                  );
               this.s.tooltip(talismanx.name, Paint.TIER[talismanx.tier], this.s.catalog.tiers.get(talismanx.tier), talismanx.text, where);
            }
         }
      }
   }

   private void feats() {
      Book book = this.s.book();
      List<Catalog.Feat> list = new ArrayList<>();
      int done = 0;

      for (Catalog.Feat feat : this.s.catalog.feats) {
         if (!book.feats.contains(feat.id)) {
            list.add(feat);
         }
      }

      list.sort((a, b) -> Double.compare(this.part(b), this.part(a)));

      for (Catalog.Feat featx : this.s.catalog.feats) {
         if (book.feats.contains(featx.id)) {
            list.add(featx);
            done++;
         }
      }

      Paint.text(done + " of " + this.s.catalog.feats.size() + " done", 26.0F, 41.0F, 1.0F, -728132);
      Paint.right("Closest ones first", 614.0F, 42.0F, 0.67F, -5203332);
      int rows = (list.size() + 1) / 2;
      this.scroll = Math.min(this.scroll, (float)Math.max(0, rows * 30 - 272));
      Paint.clip(20.0F, 56.0F, 600.0F, 274.0F);

      for (int i = 0; i < list.size(); i++) {
         Catalog.Feat featxx = list.get(i);
         float x = 24 + i % 2 * 298;
         float y = 58 + i / 2 * 30 - this.shownScroll;
         if (!(y < 26.0F) && !(y > 332.0F)) {
            boolean have = book.feats.contains(featxx.id);
            Paint.nine("ui/plate", 24, 5, x, y, 292, 28, have ? -5712 : -1);
            Paint.icon(have ? "check" : "question", x + 6.0F, y + 6.0F, 16.0F, have ? -1 : -7700360);
            Paint.text(featxx.name, x + 28.0F, y + 5.0F, 1.0F, have ? -15814 : -728132);
            Paint.fit(featxx.text, x + 28.0F, y + 16.0F, 190.0F, 0.67F, -5203332, 0.0F, true);
            Paint.icon("scale", x + 270.0F, y + 7.0F, 14.0F);
            Paint.right(String.valueOf(featxx.scales), x + 268.0F, y + 10.0F, 1.0F, -15814);
            if (!have) {
               Paint.rect(x + 196.0F, y + 8.0F, 50.0F, 4.0F, -15068660);
               Paint.rect(x + 196.0F, y + 8.0F, (float)(50.0 * this.part(featxx)), 4.0F, -1464018);
               Paint.center(count(book.count(featxx.key)) + "/" + count(featxx.goal), x + 221.0F, y + 15.0F, 0.67F, -5203332);
            }
         }
      }

      Paint.unclip();
      this.bar(rows * 30, 272.0F);
   }

   private void bar(float whole, float window) {
      if (!(whole <= window)) {
         float h = window * window / whole;
         Paint.rect(617.0F, 58.0F, 3.0F, window, -15068660);
         Paint.rect(617.0F, 58.0F + (window - h) * this.shownScroll / (whole - window), 3.0F, h, -5211604);
      }
   }

   private static String count(long value) {
      return value < 10000L ? String.valueOf(value) : Paint.money(value);
   }

   private double part(Catalog.Feat feat) {
      return Math.min(1.0, (double)this.s.book().count(feat.key) / feat.goal);
   }

   private void numbers() {
      Book book = this.s.book();
      Paint.text("Collections", 26.0F, 41.0F, 1.0F, -9846);

      for (int i = 0; i < 8; i++) {
         Catalog.Symbol symbol = this.s.catalog.symbols.get(i);
         float y = 54 + i * 34;
         long lines = book.count("line_" + i);
         int level = this.s.catalog.collected(i, lines);
         Paint.sprite("icon/reel_" + symbol.id, 40.0F, y + 15.0F, 38, 38, 0.74F, 0.74F, 0.0F, -1);
         Paint.fit(symbol.name, 58.0F, y + 3.0F, 100.0F, 1.0F, Machine.TONE[i], 0.0F, true);
         Paint.text("Worth " + Paint.number(this.s.shown.worth[i]), 58.0F, y + 14.0F, 0.67F, -728132);
         Paint.right("Level " + level, 212.0F, y + 4.0F, 0.67F, -5203332);
         boolean full = level >= this.s.catalog.collection.length;
         double from = level == 0 ? 0.0 : this.s.catalog.collection[level - 1] * this.s.catalog.scarce[i];
         double to = full ? 1.0 : this.s.catalog.collection[level] * this.s.catalog.scarce[i];
         Paint.rect(58.0F, y + 23.0F, 154.0F, 4.0F, -15068660);
         Paint.rect(58.0F, y + 23.0F, full ? 154.0F : (float)(154.0 * Math.clamp((lines - from) / (to - from), 0.0, 1.0)), 4.0F, Machine.TONE[i]);
         if (this.s.over(22.0F, y, 192.0F, 32.0F)) {
            this.s
               .tooltip(
                  symbol.name,
                  Machine.TONE[i],
                  String.format(Locale.ROOT, "%,d lines paid. ", lines)
                     + (full ? "That's the last level." : String.format(Locale.ROOT, "Next level at %,d.", Math.round(to))),
                  "Every level makes it worth 8% more, for good."
               );
         }
      }

      Paint.text("Tickets", 232.0F, 41.0F, 1.0F, -9846);
      int row = 0;

      for (Catalog.Ticket ticket : this.s.catalog.tickets) {
         if (!ticket.id.equals("last_eye")) {
            float y = 54.0F + row++ * 27.2F;
            boolean open = ticket.from <= this.s.shown.stage;
            long count = book.count("tickets_" + ticket.id);
            int level = Catalog.level(this.s.catalog.mastery, count);
            Paint.sprite("ticket/" + ticket.id + "_small", 249.0F, y + 12.0F, 44, 30, 0.77F, 0.77F, 0.0F, open ? -1 : -14015456);
            Paint.fit(open ? ticket.name : "From Prestige " + (ticket.from - 1), 272.0F, y + 3.0F, 96.0F, 1.0F, open ? -728132 : -5203332, 0.0F, true);
            if (open) {
               Paint.right("Level " + level, 412.0F, y + 4.0F, 0.67F, -5203332);
               boolean full = level >= this.s.catalog.mastery.length;
               double from = level == 0 ? 0.0 : this.s.catalog.mastery[level - 1];
               double to = full ? 1.0 : this.s.catalog.mastery[level];
               Paint.rect(272.0F, y + 16.0F, 140.0F, 4.0F, -15068660);
               Paint.rect(272.0F, y + 16.0F, full ? 140.0F : (float)(140.0 * Math.clamp((count - from) / (to - from), 0.0, 1.0)), 4.0F, -1464018);
               if (this.s.over(230.0F, y, 184.0F, 26.0F)) {
                  this.s
                     .tooltip(
                        ticket.name,
                        -9846,
                        String.format(Locale.ROOT, "%,d scratched. ", count)
                           + (full ? "That's the last level." : String.format(Locale.ROOT, "Next level at %,d.", (long)to)),
                        "Every level pays 5% more and prints 1% more of them on gold."
                     );
               }
            }
         }
      }

      Paint.text("You", 432.0F, 41.0F, 1.0F, -9846);
      Snap state = this.s.shown;
      String[][] rows = new String[][]{
         {"Prestige", String.valueOf(state.prestige)},
         {"Time played", state.playedMs / 3600000L + "h " + state.playedMs / 60000L % 60L + "m"},
         {"Nights finished", String.valueOf(state.nightsTotal)},
         {"Pulls", String.format(Locale.ROOT, "%,d", book.count("pulls"))},
         {"Tickets", String.format(Locale.ROOT, "%,d", state.scratched)},
         {"Falls", String.valueOf(state.falls)},
         {"Biggest win", Paint.money(state.biggestWin)},
         {"Full Hoards", String.valueOf(book.count("pattern_7"))},
         {"Longest streak", String.valueOf(book.count("streak"))},
         {"Real handles", String.valueOf(book.count("handle"))},
         {"Golden Scales ever", String.valueOf(state.scalesEver)}
      };

      for (int ix = 0; ix < rows.length; ix++) {
         float y = 56 + ix * 13;
         if (ix % 2 == 0) {
            Paint.rect(428.0F, y - 2.5F, 186.0F, 13.0F, 587202559);
         }

         Paint.text(rows[ix][0], 432.0F, y, 1.0F, -5203332);
         Paint.right(rows[ix][1], 610.0F, y, 1.0F, -728132);
      }

      Paint.text("What lines pay", 432.0F, 208.0F, 1.0F, -9846);

      for (int ix = 0; ix < 8; ix++) {
         float y = 222 + ix * 12;
         Paint.text(this.s.catalog.patterns.get(ix).name, 432.0F, y, 0.67F, -5203332);
         Paint.right("x" + Paint.number(this.s.catalog.patterns.get(ix).pays), 500.0F, y, 0.67F, -728132);
      }

      Paint.wrap(
         "A line pays its symbol's worth times its shape. Talismans add mult from left to right, then everything gets multiplied.",
         512.0F,
         222.0F,
         102.0F,
         0.67F,
         -5203332,
         0.0F,
         true
      );
   }

   private void loadout() {
      Paint.text("Weapons", 26.0F, 41.0F, 1.0F, -9846);
      if (this.s.shown.holsters > 1) {
         for (int i = 0; i < 2; i++) {
            int pick = i;
            this.s.button(i == 0 ? "First holster" : "Second holster", 90 + i * 98, 34.0F, 94, this.slot != i, () -> this.slot = pick);
         }
      } else {
         this.slot = 0;
      }

      for (int i = 0; i < this.s.catalog.weapons.size(); i++) {
         Catalog.Weapon weapon = this.s.catalog.weapons.get(i);
         float x = 24 + i * 119;
         boolean open = weapon.from <= this.s.shown.stage && !this.s.shown.weapons.getFirst().isEmpty();
         boolean on = this.s.shown.weapons.contains(weapon.id);
         boolean hover = open && this.s.over(x, 58.0F, 114.0F, 128.0F);
         Paint.nine(on ? "ui/panel" : "ui/plate", on ? 48 : 24, on ? 8 : 5, x, 58.0F, 114, 128, !hover && !on ? -3620680 : -1);
         Paint.icon(weapon.id, x + 41.0F, 66.0F, 32.0F, open ? -1 : -15593972);
         Paint.fit(
            open ? weapon.name : "From Prestige " + (weapon.from <= 1 ? 1 : weapon.from - 1),
            x + 57.0F,
            102.0F,
            104.0F,
            1.0F,
            on ? -15814 : (open ? -728132 : -5203332),
            0.5F,
            true
         );
         if (open) {
            Paint.center("Uses " + this.s.shown.cost.getOrDefault(weapon.id, 0) + " mana", x + 57.0F, 114.0F, 0.67F, -9455617);
            Paint.wrap(weapon.text, x + 57.0F, 126.0F, 100.0F, 0.67F, -728132, 0.5F, true);
            if (on) {
               Paint.center("Equipped", x + 57.0F, 173.0F, 0.67F, -8662935);
            } else {
               this.s.hit(x, 58.0F, 114.0F, 128.0F, () -> {
                  Noise.SWING.play(1.4F);
                  this.s.send("equip", "slot", this.slot, "id", weapon.id);
               });
            }
         }
      }

      Paint.text("Pets", 26.0F, 196.0F, 1.0F, -9846);

      for (int ix = 0; ix < this.s.catalog.pets.size(); ix++) {
         Catalog.Pet pet = this.s.catalog.pets.get(ix);
         float x = 24 + ix * 149;
         boolean open = pet.from <= this.s.shown.stage;
         boolean on = pet.id.equals(this.s.shown.pet);
         boolean hover = open && this.s.over(x, 210.0F, 143.0F, 114.0F);
         Paint.nine(on ? "ui/panel" : "ui/plate", on ? 48 : 24, on ? 8 : 5, x, 210.0F, 143, 114, !hover && !on ? -3620680 : -1);
         Paint.icon("pet_" + pet.id, x + 55.0F, 218.0F, 32.0F, open ? -1 : -15593972);
         int level = this.s.book().petLevel(pet.id);
         Paint.fit(open ? pet.name : "From Prestige " + (pet.from - 1), x + 71.0F, 254.0F, 130.0F, 1.0F, on ? -15814 : (open ? -728132 : -5203332), 0.5F, true);
         if (open) {
            Paint.wrap(this.s.petText(pet, level), x + 71.0F, 266.0F, 126.0F, 0.67F, -728132, 0.5F, true);
            Paint.rect(x + 14.0F, 304.0F, 114.0F, 4.0F, -15068660);
            Paint.rect(x + 14.0F, 304.0F, 114.0F * this.s.book().petProgress(pet.id), 4.0F, -8662935);
            Paint.center("Level " + level, x + 71.0F, 311.0F, 0.67F, -5203332);
            if (!on) {
               this.s.hit(x, 210.0F, 143.0F, 114.0F, () -> {
                  Noise.GOOD.play();
                  this.s.send("pet", "id", pet.id);
               });
            }
         }
      }
   }

   private void guide() {
      for (int i = 0; i < PAGES.length; i++) {
         int index = i;
         float y = 36 + i * 26;
         boolean on = this.page == i;
         boolean hover = this.s.over(22.0F, y, 116.0F, 24.0F);
         Paint.nine("ui/plate", 24, 5, 22.0F, y, 116, 24, !on && !hover ? -5727088 : -1);
         Paint.text(PAGES[i], 30.0F, y + 8.0F, 1.0F, on ? -15814 : -728132);
         this.s.hit(22.0F, y, 116.0F, 24.0F, () -> {
            this.page = index;
            Noise.CARD.play(1.2F);
         });
      }

      if (this.page < PAGES.length - 1) {
         this.s.button("Next", 22.0F, 306.0F, 116, true, () -> {
            this.page++;
            Noise.CARD.play(1.2F);
         });
      }

      Paint.rect(144.0F, 36.0F, 1.0F, 292.0F, 1157619872);
      Paint.text(PAGES[this.page], 154.0F, 37.0F, 1.67F, -9846);
      this.at = 58.0F;
      Snap state = this.s.shown;
      Catalog c = this.s.catalog;
      String grows = Paint.number(state.interest * 100.0) + "%";
      switch (this.page) {
         case 0:
            this.entry("reel", "1. Make coins", "Pull the lever and scratch tickets. Pulling is free. Three of the same symbol in a line pays.");
            this.entry("bank", "2. Pay the debt", "You owe the dragon coins, and you get three candles to make them. When the third one goes out, you pay.");
            this.entry("ender_artifact", "3. Get stronger", "Tickets drop Dragon Fragments. Spend them on Talismans, which make every win bigger.");
            this.entry("scale", "4. Finish the Night", "Six debts make a Night. Finishing one pays Golden Scales. They buy upgrades you never lose.");
            this.entry("summoning_eye", "5. Prestige", "Nights earn Eyes. Eight Eyes take you to the next Prestige, with a new ticket and a new weapon or pet.");
            this.entry(
               "star",
               "The end",
               "Prestige 10. It takes about 100 hours, and all you get is a hat called The Sunk Cost. No money is involved, and nothing here touches your other profiles."
            );
            if (this.first) {
               this.s.button("Start playing", 330.0F, 300.0F, 130, true, () -> this.s.over = HoardScreen.Over.NONE);
            }
            break;
         case 1:
            this.machine(state);
            break;
         case 2:
            this.entry("coin", "Purse", "The coins you win. They pay for tickets and count for the debt.");
            this.entry(
               "bank",
               "Bank",
               "When a candle goes out you can bank your coins. They grow "
                  + grows
                  + " with every candle and count for the debt. You can't take them out again."
            );
            this.entry(
               "candle",
               "Candle",
               "One candle is " + c.notches + " pulls. A ticket uses up " + c.ticketNotches + " of them. There's no clock, so you can stop whenever you like."
            );
            this.entry(
               "gavel", "Debt", "It's due after the third candle. Your purse and your bank are added up. What's left over starts the next debt in your bank."
            );
            this.entry(
               "skull",
               "If you're short",
               "You fall. You lose the coins you made for this debt, then try the same debt again with three new candles. It gets a bit smaller every time, you get some Fragments, and your Talismans stay."
            );
            this.entry(
               "question",
               "Is it going well?",
               "The bar at the bottom of the table shows how much of the debt you have, and the box on the right says what to do next."
            );
            break;
         case 3:
            this.tickets(state);
            break;
         case 4:
            this.entry("ender_artifact", "What they do", "A Talisman works by itself on every pull. Put the mouse on one to read what it does.");
            this.entry(
               "fragment", "Buying them", "The shop sells them for Dragon Fragments. It gets new ones every candle, and you can pay for new stock sooner."
            );
            this.entry(
               "reel",
               "The order matters",
               "They work from left to right. Put the ones that add mult first and the ones that multiply last. Drag them to move them."
            );
            this.entry(
               "coin",
               "Selling them",
               "Click one you're wearing to sell it for "
                  + (this.s.book().tree("pawn") > 0 ? "what you paid, minus a Fragment." : "half the Fragments you paid.")
            );
            this.entry("clock", "How long you have them", "Until the Night is over. The next Night you start with none, so spend your Fragments.");
            this.entry(
               "summoning_eye",
               "New ones",
               "Every Eye you put in the altar lets you pick one of three new Talismans. From then on the shop can sell it. "
                  + this.s.book().known.size()
                  + " of "
                  + c.talismans.size()
                  + " so far."
            );
            break;
         case 5:
            this.weapons(state);
            break;
         case 6:
            this.entry("heat", "Heat", "The bar next to the candle. Wins in a row heat it up and everything pays more. A losing pull cools it down.");
            this.entry(
               "golden_dragon", "The dragon's rule", "Every Night another dragon runs the table, and each one has a rule. Put the mouse on him to read it."
            );
            this.entry(
               "gavel", "Contracts", "Most debts you pay let you sign one. It helps you until the Night is over. They're the small icons in the top left."
            );
            this.entry("wheel", "Wormhole Wheel", "Paying the third debt of a Night gets you a free spin. You can't lose anything on it.");
            this.entry(
               "candle", "Odd candles", "Now and then a candle does something strange, like half price tickets. The name is at the top right while it burns."
            );
            this.entry("pet_wolf", "Pets", "From Prestige 2. They level up while you pull, and they stay with you. Pick one under Loadout.");
            this.entry(
               "star", "Collections and feats", "Every symbol and every ticket levels up the more you use it. Feats pay Golden Scales. You keep all of it."
            );
            break;
         case 7:
            this.nights(state);
            break;
         case 8:
            this.prestige(state);
            break;
         default:
            this.prices(state);
      }
   }

   private void entry(String icon, String title, String text) {
      Paint.icon(icon, 154.0F, this.at, 22.0F);
      Paint.text(title, 184.0F, this.at + 1.0F, 1.0F, -15814);
      this.at = Math.max(this.at + 26.0F, Paint.wrap(text, 184.0F, this.at + 12.0F, 424.0F, 1.0F, -728132, 0.0F, true)) + 5.0F;
   }

   private void machine(Snap state) {
      Paint.wrap(
         "Pulling is free. You win when the same symbol lines up in one of these shapes. The number is how many times better it pays than a Row of 3.",
         154.0F,
         58.0F,
         456.0F,
         1.0F,
         -728132,
         0.0F,
         true
      );

      for (int i = 0; i < SHAPES.length; i++) {
         float x = 154 + i % 4 * 116;
         float y = 90 + i / 4 * 58;
         Paint.nine("ui/plate", 24, 5, x, y, 110, 53, -1);

         for (int cell = 0; cell < 15; cell++) {
            Paint.rect(x + 8.0F + cell % 5 * 9, y + 8.0F + cell / 5 * 9, 8.0F, 8.0F, -15068660);
         }

         for (int cell : SHAPES[i]) {
            Paint.rect(x + 8.0F + cell % 5 * 9, y + 8.0F + cell / 5 * 9, 8.0F, 8.0F, -15814);
         }

         Paint.text("x" + Paint.number(this.s.catalog.patterns.get(i).pays), x + 60.0F, y + 15.0F, 1.67F, -15814);
         Paint.text(this.s.catalog.patterns.get(i).name, x + 8.0F, y + 40.0F, 0.67F, -728132);
      }

      Paint.text("What a Row of 3 pays right now", 154.0F, 212.0F, 1.0F, -9846);

      for (int i = 0; i < 8; i++) {
         float x = 154 + i % 4 * 116;
         float y = 226 + i / 4 * 34;
         Paint.sprite("icon/reel_" + this.s.catalog.symbols.get(i).id, x + 14.0F, y + 15.0F, 38, 38, 0.74F, 0.74F, 0.0F, -1);
         float var10001 = x + 32.0F;
         float var10002 = y + 5.0F;
         int var10005 = Machine.TONE[i];
         Paint.fit(this.s.catalog.symbols.get(i).name, var10001, var10002, 82.0F, 1.0F, var10005, 0.0F, true);
         Paint.text(Paint.money(state.worth[i] * state.stake) + " coins", x + 32.0F, y + 16.0F, 1.0F, -728132);
      }

      Paint.wrap(
         "Talismans and heat multiply all of this. The coins go up with every debt, because the debts do too.",
         154.0F,
         300.0F,
         456.0F,
         1.0F,
         -5203332,
         0.0F,
         true
      );
   }

   private void tickets(Snap state) {
      this.entry("coin", "How to scratch", "Click a ticket on the right of the table to buy it. Then hold the left mouse button and rub the silver off.");
      this.entry(
         "fragment",
         "Why you want them",
         "They pay coins, and nearly every one drops a Dragon Fragment. Gold ones pay five times as much and drop twice the Fragments."
      );
      this.entry(
         "clock",
         "What they cost",
         "Each ticket you buy makes the next one 8% dearer, until the next candle. They also use up " + this.s.catalog.ticketNotches + " pulls."
      );
      int i = 0;

      for (Catalog.Ticket ticket : this.s.catalog.tickets) {
         if (!ticket.id.equals("last_eye")) {
            float x = 154 + i % 2 * 232;
            float y = this.at + 3.0F + i / 2 * 30;
            i++;
            boolean open = ticket.from <= state.stage;
            Paint.sprite("ticket/" + ticket.id + "_small", x + 19.0F, y + 13.0F, 44, 30, 0.84F, 0.84F, 0.0F, open ? -1 : -11910080);
            Paint.text(ticket.name, x + 42.0F, y, 1.0F, open ? -728132 : -5203332);
            Paint.wrap(
               open ? ticket.text : "From Prestige " + (ticket.from - 1) + ".", x + 42.0F, y + 11.0F, 184.0F, 0.67F, open ? -2570076 : -5203332, 0.0F, true
            );
         }
      }
   }

   private void weapons(Snap state) {
      this.entry("mana", "Mana", "Every pull gives you some. The blue bar in the bottom left shows how much you have.");
      this.entry(
         state.weapons.getFirst().isEmpty() ? "aspect_of_the_end" : state.weapons.getFirst(),
         "Using your weapon",
         "When its slot lights up, press Q or click it. Then do what the box on the right says. Right click cancels, and that costs nothing."
      );
      this.at += 2.0F;

      for (Catalog.Weapon weapon : this.s.catalog.weapons) {
         boolean open = weapon.from <= state.stage;
         Paint.nine("ui/plate", 24, 5, 154.0F, this.at, 456, 33, open ? -1 : -6252400);
         Paint.icon(weapon.id, 160.0F, this.at + 5.0F, 23.0F, open ? -1 : -12962768);
         Paint.text(weapon.name, 190.0F, this.at + 6.0F, 1.0F, open ? -15814 : -5203332);
         Paint.right(
            open ? state.cost.getOrDefault(weapon.id, 0) + " mana" : "From Prestige " + (weapon.from - 1),
            602.0F,
            this.at + 6.0F,
            1.0F,
            open ? -7550721 : -5203332
         );
         Paint.fit(weapon.text, 190.0F, this.at + 18.0F, 412.0F, 1.0F, -728132, 0.0F, true);
         this.at += 36.0F;
      }

      Paint.text("You can change weapons under Loadout, between candles.", 154.0F, this.at + 3.0F, 1.0F, -5203332);
   }

   private void nights(Snap state) {
      Paint.wrap("A Night is six debts in a row, and each one is bigger than the last.", 154.0F, 58.0F, 456.0F, 1.0F, -728132, 0.0F, true);
      String[] after = new String[]{"Contract", "Contract", "Wheel", "Contract", "Contract", "Golden Scales"};
      String[] icons = new String[]{"gavel", "gavel", "wheel", "gavel", "gavel", "scale"};

      for (int i = 0; i < 6; i++) {
         float x = 154 + i * 77;
         boolean on = state.debt == i && !state.phase.equals("gate");
         Paint.nine("ui/plate", 24, 5, x, 74.0F, 71, 54, on ? -1 : -3620680);
         if (on) {
            Paint.outline(x, 74.0F, 71.0F, 54.0F, 1.4F, -15814);
         }

         Paint.center("Debt " + (i + 1), x + 35.5F, 80.0F, 1.0F, on ? -15814 : -728132);
         Paint.icon(icons[i], x + 25.0F, 91.0F, 21.0F);
         Paint.center(after[i], x + 35.5F, 116.0F, 0.67F, -728132);
      }

      this.at = 138.0F;
      int stage = state.nightsNeeded;
      this.entry(
         "scale",
         "What a Night pays",
         2
            + state.stage / 3
            + " Golden Scales. One more if you never fell, and up to 3 more if you finish with a pile of coins. Then you scratch one free ticket that pays Golden Scales too."
      );
      this.entry(
         "summoning_eye",
         "Eyes",
         (stage == 1 ? "At your Prestige every Night earns an Eye." : "At your Prestige it takes " + stage + " Nights to earn an Eye.")
            + " It goes in the altar, and eight of them open the next Prestige. You have "
            + state.eyes
            + "."
      );
      this.entry("cross", "What ends with the Night", "Your coins, Fragments, Talismans and contracts. Everybody starts the next Night from zero.");
      this.entry(
         "check",
         "What you keep",
         "Eyes, Golden Scales, upgrades, weapons, pets, collections, ticket levels, feats, and every Talisman the shop has learned to sell."
      );
   }

   private void prestige(Snap state) {
      int nights = (8 - state.eyes) * state.nightsNeeded - state.nights;
      String next = state.awarded
         ? "You're done. There is nothing after Prestige 10."
         : "You are Prestige "
            + state.prestige
            + " with "
            + state.eyes
            + " of 8 Eyes. "
            + nights
            + (nights == 1 ? " more Night" : " more Nights")
            + " until Prestige "
            + (state.prestige + 1)
            + ".";
      Paint.text(next, 154.0F, 57.0F, 1.0F, -7345976);
      Paint.text("Going up is always good. You lose nothing but the Eyes, and you get 10 Golden Scales plus what's listed here.", 154.0F, 69.0F, 0.67F, -728132);
      Paint.text("Unlocks", 292.0F, 80.0F, 0.67F, -5203332);
      Paint.right("Nights to finish", 610.0F, 80.0F, 0.67F, -5203332);

      for (int i = 0; i < 10; i++) {
         Catalog.Stage stage = this.s.catalog.stage(i + 1);
         float y = 89.0F + i * 18.4F;
         boolean here = state.prestige == i;
         boolean done = state.prestige > i;
         boolean hover = this.s.over(152.0F, y, 460.0F, 18.0F);
         Paint.rect(152.0F, y, 460.0F, 17.4F, here ? 1442824762 : (hover ? 872415231 : 520093695));
         Paint.text(String.valueOf(i), 158.0F, y + 5.0F, 1.0F, here ? -15814 : (done ? -8662935 : -728132));
         Paint.fit(stage.name, 170.0F, y + 5.0F, 116.0F, 1.0F, here ? -15814 : (done ? -8662935 : -728132), 0.0F, true);
         Catalog.Ticket ticket = this.s.catalog.ticket(stage.ticket);
         if (ticket != null) {
            Paint.sprite("ticket/" + ticket.id + "_small", 303.0F, y + 8.7F, 44, 30, 0.5F, 0.5F, 0.0F, -1);
            Paint.fit(ticket.name, 318.0F, y + 5.0F, 92.0F, 1.0F, -728132, 0.0F, true);
         }

         String toy = this.toy(stage);
         Catalog.Ticket second = this.s.catalog.ticket(stage.toy);
         if (second != null) {
            Paint.sprite("ticket/" + second.id + "_small", 425.0F, y + 8.7F, 44, 30, 0.5F, 0.5F, 0.0F, -1);
         } else {
            Paint.icon(this.s.catalog.pet(stage.toy) == null ? stage.toy : "pet_" + stage.toy, 417.0F, y + 1.0F, 15.0F);
         }

         Paint.fit(toy, 440.0F, y + 5.0F, 130.0F, 1.0F, -728132, 0.0F, true);
         Paint.right(String.valueOf(stage.nights * 8), 606.0F, y + 5.0F, 1.0F, -5203332);
         if (hover) {
            this.s
               .tooltip(
                  "Prestige " + i + ": " + stage.name,
                  -15814,
                  "New rule: " + stage.rule,
                  ticket == null ? "" : ticket.name + ": " + ticket.text,
                  this.toyText(stage)
               );
         }
      }

      Paint.rect(152.0F, 274.0F, 460.0F, 17.4F, state.awarded ? 1442824762 : 867323135);
      Paint.text("10", 156.0F, 279.0F, 1.0F, -15814);
      Paint.text("The Sunk Cost", 170.0F, 279.0F, 1.0F, -15814);
      Paint.text("A hat for every profile you own. It does nothing.", 292.0F, 279.0F, 1.0F, -728132);
      Paint.icon("check", 154.0F, 297.0F, 11.0F);
      Paint.wrap(
         "You keep your Golden Scales, upgrades, weapons, pets, collections, ticket levels, feats and every Talisman the shop can sell.",
         170.0F,
         297.0F,
         440.0F,
         0.67F,
         -728132,
         0.0F,
         true
      );
      Paint.icon("cross", 154.0F, 313.0F, 11.0F);
      Paint.text("You start over with the 8 Eyes. The debts get bigger, but so does what every pull pays.", 170.0F, 316.0F, 0.67F, -728132);
   }

   String toy(Catalog.Stage stage) {
      if (this.s.catalog.pet(stage.toy) != null) {
         return stage.toy.equals("WOLF") ? "Wolf and Sheep pets" : this.s.catalog.pet(stage.toy).name + " pet";
      } else if (this.s.catalog.weapon(stage.toy) != null) {
         return this.s.catalog.weapon(stage.toy).name;
      } else if (this.s.catalog.ticket(stage.toy) != null) {
         return this.s.catalog.ticket(stage.toy).name;
      } else {
         return this.s.catalog.talisman(stage.toy) == null ? "" : this.s.catalog.talisman(stage.toy).name;
      }
   }

   private String toyText(Catalog.Stage stage) {
      Catalog.Pet pet = this.s.catalog.pet(stage.toy);
      Catalog.Thing thing = (Catalog.Thing)(pet != null
         ? null
         : (
            this.s.catalog.weapon(stage.toy) != null
               ? this.s.catalog.weapon(stage.toy)
               : (this.s.catalog.ticket(stage.toy) != null ? this.s.catalog.ticket(stage.toy) : this.s.catalog.talisman(stage.toy))
         ));
      return this.toy(stage) + ": " + (pet != null ? this.s.petText(pet, this.s.book().petLevel(pet.id)) : (thing == null ? "" : thing.text));
   }

   private void prices(Snap state) {
      Paint.text("Scratch tickets, in coins", 154.0F, 58.0F, 1.0F, -15814);
      int row = 0;

      for (Catalog.Ticket ticket : this.s.catalog.tickets) {
         if (!ticket.id.equals("last_eye")) {
            float y = 71 + row++ * 21;
            double price = -1.0;

            for (JsonArray offer : state.tickets) {
               if (offer.get(0).getAsString().equals(ticket.id)) {
                  price = offer.get(1).getAsDouble();
               }
            }

            boolean open = ticket.from <= state.stage;
            Paint.sprite("ticket/" + ticket.id + "_small", 167.0F, y + 9.0F, 44, 30, 0.6F, 0.6F, 0.0F, open ? -1 : -11910080);
            Paint.fit(ticket.name, 184.0F, y + 5.0F, 92.0F, 1.0F, open ? -728132 : -5203332, 0.0F, true);
            Paint.right(
               !open ? "Prestige " + (ticket.from - 1) : (price < 0.0 ? "-" : Paint.money(price)),
               318.0F,
               open ? y + 5.0F : y + 6.0F,
               open ? 1.0F : 0.67F,
               open ? -15814 : -5203332
            );
         }
      }

      Paint.wrap(
         state.tickets.length == 0 ? "You see the price as soon as a candle is lit." : "Up 8% with each one you buy, back down with the next candle.",
         154.0F,
         284.0F,
         156.0F,
         0.67F,
         -5203332,
         0.0F,
         true
      );
      Paint.text("Talismans, in Fragments", 334.0F, 58.0F, 1.0F, -29058);

      for (int i = 0; i < this.s.catalog.tiers.size(); i++) {
         float y = 75 + i * 15;
         Paint.text(this.s.catalog.tiers.get(i), 334.0F, y, 1.0F, Paint.TIER[i]);
         Paint.right(String.valueOf(this.s.catalog.prices[i]), 454.0F, y, 1.0F, -728132);
         Paint.icon("fragment", 456.0F, y - 2.0F, 11.0F);
      }

      Paint.text("New stock", 334.0F, 184.0F, 1.0F, -728132);
      Paint.right(state.rollPrice == 0 ? "Free" : String.valueOf(state.rollPrice), 454.0F, 184.0F, 1.0F, -728132);
      Paint.icon("fragment", 456.0F, 182.0F, 11.0F);
      Paint.wrap("New stock goes up by 1 each time, until the next candle.", 334.0F, 198.0F, 138.0F, 0.67F, -5203332, 0.0F, true);
      Paint.text("Upgrades, in Golden Scales", 334.0F, 226.0F, 1.0F, -15814);
      Paint.wrap(
         "Every upgrade shows its price next to it. Each level costs a bit more than the one before.", 334.0F, 239.0F, 138.0F, 0.67F, -728132, 0.0F, true
      );
      Paint.text("Abilities, in mana", 486.0F, 58.0F, 1.0F, -7550721);

      for (int i = 0; i < this.s.catalog.weapons.size(); i++) {
         Catalog.Weapon weapon = this.s.catalog.weapons.get(i);
         float y = 72 + i * 20;
         boolean open = weapon.from <= state.stage;
         Paint.icon(weapon.id, 484.0F, y, 15.0F, open ? -1 : -11910080);
         Paint.fit(weapon.name, 502.0F, y + 4.0F, 95.0F, 1.0F, open ? -728132 : -5203332, 0.0F, true);
         Paint.right(String.valueOf(state.cost.getOrDefault(weapon.id, 0)), 612.0F, y + 4.0F, 1.0F, open ? -7550721 : -5203332);
      }

      Paint.text("Free", 486.0F, 184.0F, 1.0F, -8662935);
      Paint.wrap("Pulling the lever, contracts, the wheel and the ticket at the end of a Night.", 486.0F, 198.0F, 130.0F, 0.67F, -728132, 0.0F, true);
      Paint.text("Real money", 486.0F, 226.0F, 1.0F, -728132);
      Paint.wrap("Never. You can't buy anything in here, and you can't take anything out.", 486.0F, 239.0F, 130.0F, 0.67F, -728132, 0.0F, true);
   }
}
