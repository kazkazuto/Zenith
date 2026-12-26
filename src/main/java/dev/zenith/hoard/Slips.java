package dev.zenith.hoard;

import com.google.gson.JsonObject;
import java.util.Arrays;
import org.joml.Matrix3x2fStack;

final class Slips {
   private static final long BEAT = 900L;
   private static final long FORGIVE = 170L;
   static final float X = 320.0F;
   static final float Y = 164.0F;
   private static final int[][] STARS = new int[][]{
      {124, 58}, {160, 50}, {200, 56}, {242, 50}, {268, 76}, {232, 88}, {190, 92}, {148, 96}, {118, 126}, {160, 138}, {206, 134}, {252, 130}
   };
   private static final String[] ZEALOTS = new String[]{"end_stone", "ender_pearl", "summoning_eye", "zealot", "zealot_special", "dragon_fragment"};
   private static final String[] HOARD = new String[]{"coin", "coins", "dragon_fragment", "golden_eye", "scale", "golden_dragon"};
   private static final String[] GOOPS = new String[]{"sludge", "goop_small", "goop_small", "goop", "goop", "goop_big", "goop_huge"};
   private static final String[] BLANKS = new String[]{
      "Nothing.", "Not this one.", "Better luck with the next one.", "That was a piece of paper.", "Zero. Impressive.", "Good for starting fires."
   };
   private final HoardScreen s;
   private Snap.Slip slip;
   private Slips.Cell[] cells;
   private Catalog.Ticket kind;
   private long dealtAt;
   private long resultAt = -1L;
   private long shakeAt = -10000L;
   private long beatFrom;
   private long lastBeat;
   private long matchAt;
   private int matched = -1;
   private int asked = -1;
   private boolean done;
   private boolean sent;
   private boolean scrubbing;
   private double prize;
   private int fragments;
   private int scales;
   private String blank = "";
   private float lastX;
   private float lastY;
   private String ghost;
   private long ghostAt = -10000L;

   Slips(HoardScreen screen) {
      this.s = screen;
   }

   boolean active() {
      return this.slip != null;
   }

   boolean finished() {
      return this.done;
   }

   boolean busy() {
      return this.slip != null && this.done && (this.resultAt < 0L || this.s.now < this.resultAt + 130L);
   }

   boolean holds(Snap.Slip other) {
      return this.slip != null && this.slip.id.equals(other.id);
   }

   void show(Snap.Slip open) {
      this.slip = null;
      if (open != null) {
         this.deal(open);
         if (open.done) {
            this.result(null);
         }
      }
   }

   private void deal(Snap.Slip fresh) {
      this.slip = fresh;
      this.kind = this.s.catalog.ticket(fresh.id);
      this.dealtAt = this.s.now;
      this.resultAt = -1L;
      this.done = this.sent = false;
      this.matched = this.asked = -1;
      this.prize = this.fragments = this.scales = 0;
      this.beatFrom = this.lastBeat = this.s.now;
      this.blank = BLANKS[Math.floorMod(this.s.now / 7L, BLANKS.length)];
      this.cells = new Slips.Cell[fresh.cells.length];

      for (int i = 0; i < this.cells.length; i++) {
         this.cells[i] = box(fresh.id, i);
         if (fresh.open(i)) {
            this.cells[i].clear = true;
            this.cells[i].openAt = this.s.now;
         }
      }
   }

   private static Slips.Cell box(String id, int i) {
      return switch (id) {
         case "special_zealot" -> new Slips.Cell(150 + i % 3 * 40, 50 + i / 3 * 40, 36, 36, false);
         case "goop_drop" -> new Slips.Cell(112 + i % 6 * 30, 48 + i / 6 * 30, 28, 28, false);
         case "wormhole_dig" -> new Slips.Cell(118 + i % 3 * 58, 50 + i / 3 * 24, 54, 20, false);
         case "voidgloom_heads" -> new Slips.Cell(116 + i % 5 * 35, 50 + i / 5 * 40, 32, 36, false);
         case "the_disturbed" -> new Slips.Cell(118 + i % 3 * 57, 50 + i / 3 * 59, 52, 54, false);
         case "orions_starfall" -> new Slips.Cell(STARS[i][0], STARS[i][1], 22, 22, true);
         case "wardens_heart" -> new Slips.Cell(130 + i % 4 * 38, 49 + i / 4 * 59, 36, 56, false);
         case "necrons_handle" -> new Slips.Cell(120 + i * 56, 56, 50, 100, false);
         case "judgement_core" -> new Slips.Cell(118 + i % 10 * 17, 50 + i / 10 * 59, 15, 54, false);
         case "golden_dragon" -> i == 8 ? new Slips.Cell(24, 78, 60, 60, true) : new Slips.Cell(108 + i % 4 * 44, 60 + i / 4 * 46, 40, 40, false);
         default -> new Slips.Cell(60, 52, 180, 110, false);
      };
   }

   void update(Snap.Slip fresh, boolean dealt) {
      if (fresh == null) {
         if (this.slip != null) {
            this.ghost = this.slip.id;
            this.ghostAt = this.s.now;
            this.slip = null;
         }
      } else if (dealt) {
         this.deal(fresh);
      } else {
         for (int i = 0; i < this.cells.length; i++) {
            if (this.slip.open(i) && fresh.code(i) != this.slip.code(i) && fresh.code(i) > 0) {
               this.cells[i].bounceAt = this.s.now;
            }
         }

         if (fresh.strikes > this.slip.strikes) {
            this.hurt(fresh);
         }

         this.slip = fresh;
         this.asked = -1;
         if (fresh.done && !this.done && fresh.id.equals("last_eye")) {
            this.result(null);
         }
      }
   }

   private void hurt(Snap.Slip fresh) {
      this.shakeAt = this.s.now;
      String var2 = fresh.id;

      (switch (var2) {
         case "goop_drop" -> Noise.SQUISH;
         case "wormhole_dig" -> Noise.BUST;
         case "voidgloom_heads" -> Noise.BLINK;
         default -> Noise.BAD;
      }).play();
   }

   void opened(int index) {
      if (this.slip != null && index >= 0 && index < this.cells.length) {
         Slips.Cell cell = this.cells[index];
         if (!this.slip.open(index)) {
            cell.fill();
            cell.badAt = this.s.now;
         } else {
            cell.openAt = this.s.now;
            if (this.slip.code(index) > 0
               && (!this.slip.id.equals("voidgloom_heads") || this.slip.code(index) != 2)
               && (!this.slip.id.equals("wormhole_dig") || this.slip.code(index) != 1)
               && (!this.slip.id.equals("the_disturbed") || this.slip.code(index) != 2)) {
               Noise.REVEAL.play(Noise.note(Math.min(10, this.slip.step + 2)));
            }
         }
      }
   }

   void finish(JsonObject event) {
      this.s.tip("ticket");
      this.result(event);
   }

   private void result(JsonObject event) {
      this.done = true;
      if (event != null) {
         if (event.has("scales")) {
            this.scales = event.get("scales").getAsInt();
         } else {
            this.prize = event.get("prize").getAsDouble();
            this.fragments = event.get("fragments").getAsInt();
         }
      }

      this.resultAt = this.s.now + (this.kind != null && this.kind.choices ? 420 : 160);
      this.s.later(this.resultAt - this.s.now, () -> {
         if (this.slip != null) {
            if (this.slip.id.equals("last_eye")) {
               Noise.OPEN.play();
               Noise.GROWL.play();
               this.s.machine.shake(this.s.now, 8.0F);
            } else if (this.scales > 0) {
               Noise.WIN.play();
               Noise.GOOD.play();
               this.s.dust.sparks(320.0F, 164.0F, 40, 190.0F, -15814);
            } else if (this.prize <= 0.0) {
               Noise.BAD.play(0.9F);
            } else {
               double size = this.prize / Math.max(1.0, this.slip.price > 0.0 ? this.slip.price : this.prize);
               Noise.WIN.play(size >= 8.0 ? 0.8F : 1.0F);
               if (size >= 8.0) {
                  Noise.BIG.play();
               }

               this.s.dust.coins(320.0F, 194.0F, (int)Math.min(80.0, 8.0 + size * 3.0), size >= 8.0 ? 320.0F : 200.0F);
               if (size >= 20.0) {
                  this.s.flash(1728037434, 420L);
               }
            }
         }
      });
   }

   boolean toss() {
      if (this.slip != null && this.done && this.resultAt >= 0L && this.s.now >= this.resultAt + 140L && !this.s.sending()) {
         this.s.send("toss");
         Noise.CARD.play(0.8F);
         return true;
      } else {
         return false;
      }
   }

   boolean click() {
      if (this.done) {
         this.toss();
         return true;
      } else if (this.canStop() && this.stopHover()) {
         Noise.CLICK.play();
         this.s.send("stop");
         return true;
      } else {
         return false;
      }
   }

   private boolean canStop() {
      return this.slip != null && this.kind != null && this.kind.stop && !this.done && this.slip.won > 0.0;
   }

   private boolean stopHover() {
      return this.s.mx >= 528.0F && this.s.mx < 632.0F && this.s.my >= 150.0F && this.s.my < 176.0F;
   }

   private String amount(int index) {
      return this.slip.scales ? Paint.number(this.slip.pay(index)) : Paint.money(this.slip.pay(index) * this.slip.price);
   }

   private float amountSize(float most) {
      float size = 1.0F;

      for (int i = 0; i < Math.min(this.cells.length, this.slip.id.equals("golden_dragon") ? 8 : 9); i++) {
         size = Math.min(size, Paint.fitting(this.amount(i), most, 1.0F));
      }

      return size;
   }

   boolean scratched() {
      for (Slips.Cell cell : this.cells) {
         if (cell.open() > 0.0F) {
            return true;
         }
      }

      return this.done;
   }

   float size() {
      return Math.max(1, Math.round(1.34F * Paint.pixels)) / Paint.pixels;
   }

   private boolean allowed(int cell) {
      if (this.slip.open(cell)) {
         return false;
      } else if (this.slip.id.equals("wormhole_dig")) {
         return cell / 3 == this.slip.step;
      } else {
         return this.slip.id.equals("judgement_core") ? cell % 10 == this.slip.step : true;
      }
   }

   void scrub(float x, float y) {
      float brush = 6.6F + 2.1F * this.s.book().tree("claws");
      boolean touched = false;

      for (int i = 0; i < this.cells.length; i++) {
         Slips.Cell cell = this.cells[i];
         if (!cell.clear
            && !(x < cell.x - brush)
            && !(y < cell.y - brush)
            && !(x > cell.x + cell.w + brush)
            && !(y > cell.y + cell.h + brush)
            && (!this.kind.choices || this.slip.open(i) || (this.asked < 0 || this.asked == i) && this.allowed(i) && (!this.s.sending() || this.asked == i))) {
            int before = cell.left;

            for (int by = 0; by < cell.high; by++) {
               for (int bx = 0; bx < cell.wide; bx++) {
                  float dx = cell.x + bx * cell.block + cell.block / 2.0F - x;
                  float dy = cell.y + by * cell.block + cell.block / 2.0F - y;
                  if (!cell.gone[by * cell.wide + bx] && !(dx * dx + dy * dy > brush * brush)) {
                     cell.gone[by * cell.wide + bx] = true;
                     cell.left--;
                  }
               }
            }

            if (cell.left != before) {
               touched = true;
               if (this.kind.choices && !this.slip.open(i) && cell.open() > 0.12F && this.asked < 0) {
                  this.asked = i;
                  long off = Math.floorMod(this.s.now - this.beatFrom, 900L);
                  this.s.send("scratch", "cell", i, "beat", Math.min(off, 900L - off) <= 170L);
               }

               if (cell.open() > 0.43F && (!this.kind.choices || this.slip.open(i))) {
                  this.reveal(i);
               }
            }
         }
      }

      if (touched) {
         this.scrubbing = true;
         Noise.SCRATCH.loop(this.s.now, 85L, 0.85F + (float)(this.s.now / 85L % 4L) * 0.08F);
         float size = this.size();
         if (this.s.now % 2L == 0L) {
            this.s.dust.crumbs(320.0F + (x - 150.0F) * size, 164.0F + (y - 100.0F) * size, 1, this.slip.gold ? -8054 : -2566964);
         }
      }
   }

   private void reveal(int index) {
      Slips.Cell cell = this.cells[index];
      if (!cell.clear) {
         cell.clear = true;
         if (cell.openAt < 0L) {
            cell.openAt = this.s.now;
         }

         if (!this.kind.choices) {
            Noise.REVEAL.play(0.9F + 0.05F * index);
            int same = 0;
            if (this.slip.id.equals("special_zealot") || this.slip.id.equals("golden_dragon") && index < 8) {
               for (int i = 0; i < Math.min(9, this.cells.length); i++) {
                  if (this.cells[i].clear && (i < 8 || !this.slip.id.equals("golden_dragon")) && this.slip.code(i) == this.slip.code(index)) {
                     same++;
                  }
               }

               if (same == 2) {
                  Noise.GOOD.play(0.9F);
               }

               if (same == 3) {
                  this.matched = this.slip.code(index);
                  this.matchAt = this.s.now;
                  Noise.GOOD.play(1.5F);
                  Noise.MULT.play(1.4F);
               }
            }

            if (this.slip.id.equals("necrons_handle") && this.slip.code(index) == 1) {
               Noise.BELL.play(0.8F + 0.2F * index);
            }

            for (Slips.Cell each : this.cells) {
               if (!each.clear) {
                  return;
               }
            }

            if (!this.sent) {
               this.sent = true;
               this.s.later(180L, this::submit);
            }
         }
      }
   }

   private void submit() {
      if (this.slip != null && !this.done) {
         if (this.s.sending()) {
            this.s.later(60L, this::submit);
         } else {
            this.s.send("scratch", "cell", 0);
         }
      }
   }

   private void foil(int x, int y, int w, int h, float alpha) {
      int color = Paint.alpha(this.slip.gold ? -8838 : -1, alpha);
      int py = y;

      while (py < y + h) {
         int ph = Math.min(64 - Math.floorMod(py, 64), y + h - py);
         int px = x;

         while (px < x + w) {
            int pw = Math.min(64 - Math.floorMod(px, 64), x + w - px);
            Paint.part("ticket/" + this.slip.id + "_foil", px, py, pw, ph, Math.floorMod(px, 64), Math.floorMod(py, 64), 64, 64, color);
            px += pw;
         }

         py += ph;
      }
   }

   private void cover(Slips.Cell cell, float alpha) {
      if (cell.left == cell.whole && !cell.round) {
         this.foil(cell.x, cell.y, cell.w, cell.h, alpha);
      } else {
         for (int by = 0; by < cell.high; by++) {
            for (int bx = 0; bx < cell.wide; bx++) {
               if (!cell.gone[by * cell.wide + bx]) {
                  int from = bx;

                  while (bx < cell.wide && !cell.gone[by * cell.wide + bx]) {
                     bx++;
                  }

                  int rows = 1;

                  while (by + rows < cell.high && same(cell, by, by + rows)) {
                     rows++;
                  }

                  if (rows > 1 && from == firstRun(cell, by) && lastRun(cell, by) == bx) {
                     this.foil(
                        cell.x + from * cell.block,
                        cell.y + by * cell.block,
                        Math.min(cell.w, bx * cell.block) - from * cell.block,
                        Math.min(cell.h, (by + rows) * cell.block) - by * cell.block,
                        alpha
                     );
                     by += rows - 1;
                     break;
                  }

                  this.foil(
                     cell.x + from * cell.block,
                     cell.y + by * cell.block,
                     Math.min(cell.w, bx * cell.block) - from * cell.block,
                     Math.min(cell.h, (by + 1) * cell.block) - by * cell.block,
                     alpha
                  );
               }
            }
         }
      }
   }

   private static boolean same(Slips.Cell cell, int a, int b) {
      return Arrays.equals(cell.gone, a * cell.wide, (a + 1) * cell.wide, cell.gone, b * cell.wide, (b + 1) * cell.wide);
   }

   private static int firstRun(Slips.Cell cell, int row) {
      int at = 0;

      while (at < cell.wide && cell.gone[row * cell.wide + at]) {
         at++;
      }

      return at;
   }

   private static int lastRun(Slips.Cell cell, int row) {
      int at = firstRun(cell, row);

      while (at < cell.wide && !cell.gone[row * cell.wide + at]) {
         at++;
      }

      for (int i = at; i < cell.wide; i++) {
         if (!cell.gone[row * cell.wide + i]) {
            return -1;
         }
      }

      return at;
   }

   void drawGhost() {
      float t = Paint.part(this.s.now, this.ghostAt, 340L);
      if (this.ghost != null && !(t >= 1.0F)) {
         Paint.sprite(
            "ticket/" + this.ghost, 320.0F + 60.0F * t, 164.0F + 300.0F * t * t, 300, 200, this.size(), this.size(), t * 0.5F, Paint.alpha(-1, 1.0F - t * 0.5F)
         );
      }
   }

   void draw(float dt) {
      float in = Paint.ease(Paint.part(this.s.now, this.dealtAt, 260L));
      Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16448764, 0.66F * in));
      boolean first = this.s.unseen("ticket");
      if (this.slip.id.equals("wardens_heart") && !this.done && this.s.now - this.lastBeat >= 900L) {
         this.lastBeat = this.s.now - Math.floorMod(this.s.now - this.beatFrom, 900L);
         Noise.HEART.play();
      }

      this.scrubbing = false;
      float size = this.size();
      float shake = this.s.now - this.shakeAt < 340L ? (float)Math.sin(this.s.now * 0.1) * 5.0F * (1.0F - (float)(this.s.now - this.shakeAt) / 340.0F) : 0.0F;
      float left = 320.0F - 150.0F * size + shake;
      float top = 164.0F - 100.0F * size + (1.0F - in) * 280.0F;
      float x = (this.s.mx - left) / size;
      float y = (this.s.my - top) / size;
      if (this.s.held && in >= 1.0F && !this.done && this.s.over == HoardScreen.Over.NONE) {
         float dx = x - this.lastX;
         float dy = y - this.lastY;
         int steps = Math.clamp((long)((int)(Math.sqrt(dx * dx + dy * dy) / 3.0)), 1, 40);

         for (int i = 1; i <= steps; i++) {
            this.scrub(this.lastX + dx * i / steps, this.lastY + dy * i / steps);
         }
      }

      this.lastX = x;
      this.lastY = y;
      Matrix3x2fStack pose = Paint.g.pose();
      pose.pushMatrix();
      pose.translate(left, top);
      pose.scale(size, size);
      Paint.rect(4.0F, 5.0F, 300.0F, 200.0F, 1711276032);
      Paint.image("ticket/" + this.slip.id, 0.0F, 0.0F, 300, 200, this.slip.gold ? -5722 : -1);
      if (this.slip.gold) {
         Paint.outline(-1.0F, -1.0F, 302.0F, 202.0F, 2.0F, -15814);
         if (this.s.now / 40L % 5L == 0L) {
            this.s.dust.sparks(left + (float)Math.random() * 300.0F * size, top + (float)Math.random() * 200.0F * size, 1, 12.0F, -5722);
         }
      }

      for (int i = 0; i < this.cells.length; i++) {
         this.cell(i);
      }

      this.status();
      pose.popMatrix();
      if (this.canStop()) {
         this.stopButton();
      }

      if (first && !this.done) {
         this.s.tooltip("Scratch it", -728132, "Hold the left mouse button and rub the silver off.");
      }

      if (this.kind != null && !this.done) {
         Paint.nine("ui/plate", 24, 5, 200.0F, 309.0F, 240, 24, -1);
         Paint.wrap(this.kind.text, 320.0F, this.kind.text.length() > 62 ? 312.0F : 317.0F, 232.0F, 0.67F, -728132, 0.5F, true);
      }

      if (this.done && this.resultAt >= 0L && this.s.now >= this.resultAt) {
         this.banner();
      }
   }

   private void stopButton() {
      boolean hover = this.stopHover();
      float beat = 1.0F + 0.02F * (float)Math.sin(this.s.now / 160.0);
      Paint.nine(hover ? "ui/button_hover" : "ui/button", 48, 20, 6, 528.0F, 150.0F, 104, 26, -1);
      double worth = this.slip.won * this.slip.price;
      Paint.center("Take " + Paint.money(worth), 580.0F, 158.0F, beat, -3886);
      Paint.center("or keep scratching", 580.0F, 180.0F, 0.67F, -5203332);
   }

   private void cell(int index) {
      Slips.Cell cell = this.cells[index];
      boolean known = this.slip.code(index) != -9 && (this.slip.open(index) || this.slip.peeked(index) || !this.kind.choices || this.done);
      if (known) {
         this.content(index, cell);
      }

      if (this.s.now - cell.badAt < 420L) {
         Paint.icon(
            "cross", cell.x + cell.w / 2.0F - 8.0F, cell.y + cell.h / 2.0F - 8.0F, 16.0F, Paint.alpha(-1, 1.0F - (float)(this.s.now - cell.badAt) / 420.0F)
         );
      }

      if (this.kind.choices && this.slip.open(index) && !cell.clear && this.s.now - cell.openAt > 220L) {
         cell.clear = true;
      }

      if (!cell.clear) {
         float alpha = this.done ? Math.max(0.25F, 1.0F - (float)(this.s.now - Math.max(0L, this.resultAt)) / 300.0F) : (this.slip.peeked(index) ? 0.5F : 1.0F);
         this.cover(cell, alpha);
         if (!this.done && this.kind.choices && !this.allowed(index)) {
            Paint.rect(cell.x, cell.y, cell.w, cell.h, 1426063360);
         }
      }
   }

   private void content(int index, Slips.Cell cell) {
      float cx = cell.x + cell.w / 2.0F;
      float cy = cell.y + cell.h / 2.0F;
      int code = this.slip.code(index);
      double pay = this.slip.pay(index);
      float bounce = Math.max(0.0F, 1.0F - (float)(this.s.now - Math.max(cell.bounceAt, cell.openAt)) / 240.0F);
      float grow = 1.0F + 0.35F * bounce * (cell.openAt < 0L ? 0 : 1);
      String var10 = this.slip.id;
      switch (var10) {
         case "special_zealot":
         case "golden_dragon":
            if (index == 8 && this.slip.id.equals("golden_dragon")) {
               Paint.icon("golden_eye", cx - 13.0F, cy - 21.0F, 26.0F);
               Paint.center("x" + this.slip.boost, cx, cy + 8.0F, 1.33F, -5226482);
               return;
            }

            boolean hot = code == this.matched && this.s.now - this.matchAt < 100000L;
            if (hot) {
               Paint.rect(cell.x, cell.y, cell.w, cell.h, Paint.alpha(-14278, 0.5F + 0.3F * (float)Math.sin((this.s.now - this.matchAt) / 90.0)));
            }

            String[] icons = this.slip.id.equals("special_zealot") ? ZEALOTS : HOARD;
            Paint.icon(icons[Math.clamp((long)code, 0, 5)], cx - 9.0F * grow, cell.y + 3 - 4.0F * (grow - 1.0F), 18.0F * grow);
            String text = this.amount(index);
            boolean purple = this.slip.boost == 2 && this.slip.id.equals("special_zealot") && this.slip.pay(index) == this.slip.won;
            Paint.text(text, cx, cell.y + cell.h - 11, this.amountSize(cell.w - 2), purple ? -7725104 : -14018032, 0.5F, false);
            break;
         case "goop_drop": {
            if (code < 0) {
               return;
            }

            float size = code == 0 ? 20.0F : 10.0F + code * 2.6F;
            Paint.icon(GOOPS[Math.clamp((long)code, 0, 6)], cx - size * grow / 2.0F, cy - size * grow / 2.0F, size * grow);
            break;
         }
         case "wormhole_dig":
            Paint.icon(code == 1 ? "collapse" : (code == 2 ? "scale" : "rock"), cx - 9.0F * grow, cy - 9.0F * grow, 18.0F * grow);
            break;
         case "voidgloom_heads":
            if (code == 0) {
               Paint.center("-", cx, cy - 4.0F, 1.0F, -7699308);
            } else {
               Paint.icon(code == 1 ? "zealot" : "laser", cx - 12.0F * grow, cy - 12.0F * grow, 24.0F * grow);
            }
            break;
         case "the_disturbed":
            if (code == 2) {
               Paint.icon("coffin_open", cx - 14.0F * grow, cy - 14.0F * grow, 28.0F * grow);
               return;
            }

            Paint.icon("coins", cx - 10.0F * grow, cy - 16.0F * grow, 20.0F * grow);
            Paint.fit(Paint.money(pay * this.slip.price), cx, cy + 6.0F, 40.0F, 1.0F, -14009830, 0.5F, false);
            break;
         case "orions_starfall":
            if (code < 0) {
               Paint.center("x", cx, cy - 4.0F, 1.0F, -7695432);
            } else if (code == 8) {
               Paint.icon("star", cx - 9.0F * grow, cy - 9.0F * grow, 18.0F * grow);
            } else {
               arrow(cx, cy, code, this.slip.open(index) ? -14865298 : -8616274);
            }
            break;
         case "wardens_heart": {
            float size = (code == 2 ? 28 : 18) * grow;
            Paint.icon(code == 2 ? "warden_heart" : "heart", cx - size / 2.0F, cy - 18.0F, size);
            Paint.fit(Paint.money(pay * this.slip.price), cx, cy + 12.0F, 34.0F, 0.67F, -10873824, 0.5F, false);
            break;
         }
         case "necrons_handle":
            if (code == 1) {
               Paint.icon("handle", cx - 18.0F * grow, cy - 18.0F * grow, 36.0F * grow);
            } else {
               Paint.icon("rock", cx - 10.0F, cy - 10.0F, 20.0F, -5209984);
            }
            break;
         case "judgement_core":
            Paint.icon(code == 1 ? "check" : "skull", cx - 7.0F * grow, cy - 7.0F * grow, 14.0F * grow);
            break;
         default:
            float open = Paint.ease((float)(this.s.now - Math.max(this.resultAt, 0L)) / 900.0F);
            Paint.icon("golden_eye", cx - 34.0F, cy - 34.0F, 68.0F, this.done ? -1 : -6645094);
            if (this.done && open > 0.0F) {
               Paint.center("It's looking at you.", cx, cy + 38.0F, 1.0F, Paint.alpha(-728132, open));
            }
      }
   }

   private static void arrow(float x, float y, int way, int color) {
      Matrix3x2fStack pose = Paint.g.pose();
      pose.pushMatrix();
      pose.translate(x, y);
      pose.rotate((float)(way * Math.PI / 4.0));
      Paint.rect(-7.0F, -1.2F, 11.0F, 2.4F, color);

      for (int i = 0; i < 5; i++) {
         Paint.rect(3 + i, -5 + i, 1.2F, 10 - i * 2, color);
      }

      pose.popMatrix();
   }

   private void status() {
      String dark = this.slip.id;

      String text = switch (dark) {
         case "special_zealot", "golden_dragon" -> this.matched >= 0
            ? "That's three."
            : (this.slip.scales ? "This one pays in Golden Scales." : "Three of the same pays that much.");
         case "goop_drop" -> "Sludge " + this.slip.strikes + " of 2. Worth " + this.worth();
         case "wormhole_dig" -> this.slip.step == 0 ? "Pick a spot and dig." : "Layer " + this.slip.step + " of 5. Worth " + this.worth();
         case "voidgloom_heads" -> this.slip.step
            + (this.slip.step == 1 ? " head, " : " heads, ")
            + this.slip.strikes
            + (this.slip.strikes == 1 ? " laser" : " lasers");
         case "the_disturbed" -> this.slip.won > 0.0 ? "Worth " + this.worth() : "Four are safe.";
         case "orions_starfall" -> this.slip.strikes > 0
            ? "One wrong star. One left."
            : (this.slip.step == 0 ? "Start at the lit star." : this.slip.step + " of 6. Worth " + this.worth());
         case "wardens_heart" -> this.slip.strikes > 0 ? this.slip.strikes + " off the beat. Worth " + this.worth() : "Worth " + this.worth();
         case "necrons_handle" -> "A real one within " + Math.max(1, 300 - this.s.shown.handle) + " tickets.";
         case "judgement_core" -> this.slip.step == 0 ? "Top or bottom?" : this.slip.step + " of 10. Worth " + this.worth();
         default -> "";
      };
      String var7 = this.slip.id;

      boolean bright = switch (var7) {
         case "last_eye", "necrons_handle", "orions_starfall", "voidgloom_heads", "wardens_heart" -> true;
         default -> false;
      };
      Paint.fit(text, 203.0F, 183.0F, 168.0F, 1.0F, bright ? -728132 : -14018032, 0.5F, bright);
      if (this.slip.id.equals("wardens_heart") && !this.done) {
         float t = (float)Math.floorMod(this.s.now - this.beatFrom, 900L) / 900.0F;
         float size = 26.0F + 10.0F * (float)Math.pow(1.0F - t, 3.0);
         Paint.icon("warden_heart", 66.0F - size / 2.0F, 116.0F - size / 2.0F, size);
         boolean good = Math.min(t, 1.0F - t) * 900.0F <= 170.0F;
         Paint.rect(36.0F, 156.0F, 60.0F, 5.0F, -16115172);
         Paint.rect(36.0F, 156.0F, 11.0F, 5.0F, -13727142);
         Paint.rect(84.666664F, 156.0F, 11.333333F, 5.0F, -13727142);
         Paint.rect(36.0F + 59.0F * t, 154.0F, 1.6F, 9.0F, good ? -8662935 : -728132);
      }
   }

   private String worth() {
      return Paint.money(this.slip.won * this.slip.price);
   }

   private void banner() {
      if (this.slip.id.equals("last_eye")) {
         if (this.s.now - this.resultAt > 1300L) {
            Paint.center("Click to stand up", 320.0F, 322.0F, 1.0F, -728132);
         }
      } else {
         float t = Paint.part(this.s.now, this.resultAt, 260L);
         int w = 230;
         Paint.nine("ui/panel", 48, 8, 320.0F - w / 2.0F, 290.0F, w, 40, Paint.alpha(-1, t));
         if (!(t < 0.2F)) {
            String title = this.scales > 0
               ? this.scales + (this.scales == 1 ? " Golden Scale" : " Golden Scales")
               : (this.prize > 0.0 ? Paint.money(this.prize * Paint.ease((float)(this.s.now - this.resultAt) / 520.0F)) : this.blank);
            Paint.center(
               title,
               320.0F,
               this.scales > 0 ? 302.0F : (this.prize > 0.0 ? 297.0F : 299.0F),
               (!(this.prize > 0.0) && this.scales <= 0 ? 1.33F : 2.0F) * (0.7F + 0.3F * Paint.back(t)),
               !(this.prize > 0.0) && this.scales <= 0 ? -728132 : -15814
            );
            String under = this.scales > 0
               ? ""
               : (this.slip.gold && this.prize > 0.0 ? "Printed on gold, pays x" + (this.s.shown.stage >= 10 ? 2 : 5) + ". " : "")
                  + (this.fragments > 0 ? this.fragments + (this.fragments == 1 ? " Fragment" : " Fragments") : "");
            Paint.center(under, 320.0F, 318.0F, 0.67F, this.slip.gold ? -9846 : -25972);
            if (this.s.now - this.resultAt > 700L) {
               Paint.center("Click or press Space to go on", 320.0F, 335.0F, 0.67F, -5203332);
            }
         }
      }
   }

   void cursor() {
      if (!this.done) {
         int claws = Math.min(4, this.s.book().tree("claws"));
         float wiggle = this.scrubbing ? (float)Math.sin(this.s.now / 28.0) * 1.5F : 0.0F;
         if (claws == 0) {
            Paint.image("ticket/coin", this.s.mx - 13.0F + wiggle, this.s.my - 13.0F, 26, 26);
         } else {
            Paint.image("ticket/tool_" + claws, this.s.mx - 2.0F + wiggle, this.s.my - 24.0F, 26, 26);
         }
      }
   }

   private static final class Cell {
      int x;
      int y;
      int w;
      int h;
      int block;
      int wide;
      int high;
      int left;
      int whole;
      boolean round;
      boolean[] gone;
      long openAt = -1L;
      long badAt = -10000L;
      long bounceAt = -10000L;
      boolean clear;

      Cell(int x, int y, int w, int h, boolean round) {
         this.x = x;
         this.y = y;
         this.w = w;
         this.h = h;
         this.round = round;
         this.block = w * h > 9000 ? 5 : (w * h > 1800 ? 3 : 2);
         this.wide = (w + this.block - 1) / this.block;
         this.high = (h + this.block - 1) / this.block;
         this.fill();
      }

      void fill() {
         this.gone = new boolean[this.wide * this.high];
         this.whole = 0;

         for (int i = 0; i < this.gone.length; i++) {
            float dx = i % this.wide * this.block + this.block / 2.0F - this.w / 2.0F;
            float dy = i / this.wide * this.block + this.block / 2.0F - this.h / 2.0F;
            if (this.round && dx * dx + dy * dy > (this.w / 2.0F - 0.6F) * (this.w / 2.0F - 0.6F)) {
               this.gone[i] = true;
            } else {
               this.whole++;
            }
         }

         this.left = this.whole;
         this.clear = false;
      }

      float open() {
         return 1.0F - (float)this.left / this.whole;
      }
   }
}
