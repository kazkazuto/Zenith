package dev.zenith.hoard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import org.joml.Matrix3x2fStack;

final class Machine {
   static final float X = 160.0F;
   static final float Y = 36.0F;
   static final float WX = 216.0F;
   static final float WY = 98.0F;
   static final int CELL = 42;
   static final float[][] SIDE_AT = new float[][]{{46.0F, 152.0F}, {514.0F, 152.0F}};
   static final int[] TONE = new int[]{-1449312, -12203600, -7935154, -3109633, -10952536, -9659393, -10155, -21982, -6662680};
   private static final int[][] BULBS = new int[][]{
      {45, 51},
      {71, 51},
      {96, 51},
      {122, 51},
      {147, 51},
      {173, 51},
      {198, 51},
      {224, 51},
      {249, 51},
      {275, 51},
      {275, 71},
      {275, 90},
      {275, 110},
      {275, 130},
      {275, 150},
      {275, 170},
      {275, 189},
      {275, 209},
      {45, 209},
      {45, 189},
      {45, 170},
      {45, 150},
      {45, 130},
      {45, 110},
      {45, 90},
      {45, 71}
   };
   private static final float SPEED = 0.84F;
   private final HoardScreen s;
   private final List<Machine.Cue> cues = new ArrayList<>();
   private final List<Machine.Line> lines = new ArrayList<>();
   private final long[] stop = new long[5];
   private final int[] litSide = new int[2];
   private int[] from = new int[15];
   private int[] grid = new int[15];
   private int[] after;
   private int[][] side = new int[0][];
   private long began;
   private long sideStop;
   private long leverAt = -10000L;
   private long moveAt;
   private long dropAt;
   private long lineAt;
   private long totalAt;
   private long boneAt = -10000L;
   private long shakeAt = -10000L;
   private int spinning;
   private int swapA = -1;
   private int swapB = -1;
   private int lit = -1;
   private int waveFrom = -1;
   private boolean waiting;
   private boolean showing;
   private boolean quick;
   private Runnable finish;
   private long missAt = -10000L;
   private float shake;
   double chips;
   double plus = 1.0;
   double times = 1.0;
   double total;
   boolean counting;
   boolean blank;
   boolean big;

   Machine(HoardScreen screen) {
      this.s = screen;
   }

   void show(Snap state) {
      this.cues.clear();
      this.lines.clear();
      this.grid = (int[])state.grid.clone();
      this.from = this.grid;
      this.side = state.side;
      this.spinning = 0;
      this.swapA = this.swapB = this.lit = this.waveFrom = -1;
      this.waiting = this.showing = this.counting = this.big = false;
      this.finish = null;
      this.total = state.lastWin;
   }

   boolean busy() {
      return this.waiting || this.showing;
   }

   private void cue(long at, Runnable run) {
      this.cues.add(new Machine.Cue(at, run));
   }

   void tick(long now) {
      while (!this.cues.isEmpty() && this.cues.getFirst().at <= now) {
         this.cues.removeFirst().run.run();
      }

      if (this.showing && this.cues.isEmpty()) {
         this.showing = false;
      }
   }

   void hurry() {
      this.cues.clear();
      this.showing = false;
      this.waiting = false;
      this.spinning = 0;
      this.lit = -1;
      this.swapA = this.swapB = -1;
      if (this.after != null) {
         this.grid = this.after;
      }

      this.counting = false;
      if (this.finish != null) {
         this.finish.run();
      }
   }

   void spin(long now) {
      this.hurry();
      this.from = this.grid;
      this.after = null;
      this.began = now;
      this.leverAt = now;
      this.waiting = true;
      this.spinning = 31;

      for (int i = 0; i < 5; i++) {
         this.stop[i] = Long.MAX_VALUE;
      }

      this.sideStop = Long.MAX_VALUE;
      this.lines.clear();
      this.big = false;
      this.chips = 0.0;
      this.plus = this.times = 1.0;
      this.counting = false;
      this.blank = false;
      Noise.LEVER.play();
   }

   void cancel() {
      this.finish = null;
      this.hurry();
      this.grid = this.from;
   }

   private static int[] ints(JsonElement element) {
      JsonArray array = element.getAsJsonArray();
      int[] out = new int[array.size()];

      for (int i = 0; i < out.length; i++) {
         out[i] = array.get(i).getAsInt();
      }

      return out;
   }

   private static boolean teases(int[] board, int reel) {
      if (reel < 2) {
         return false;
      } else {
         for (int row = 0; row < 15; row += 5) {
            boolean same = board[row] != 8;

            for (int col = 1; col < reel; col++) {
               same &= board[row + col] == board[row];
            }

            if (same && (reel > 2 || board[row] >= 6)) {
               return true;
            }
         }

         return false;
      }
   }

   void land(JsonObject event, long now) {
      String kind = event.get("e").getAsString();
      this.cues.clear();
      this.waiting = false;
      this.showing = true;
      this.finish = null;
      this.lines.clear();
      this.chips = 0.0;
      this.plus = this.times = 1.0;
      this.big = !kind.equals("pull") || event.get("eaten").getAsBoolean() || event.get("total").getAsDouble() >= this.s.shown.due * 0.25;
      this.quick = !this.big && this.s.rushing();
      if (!this.quick) {
         this.total = 0.0;
      }

      this.blank = event.get("blank").getAsBoolean();
      this.after = ints(event.get("grid"));

      for (JsonElement row : event.getAsJsonArray("lines")) {
         JsonArray line = row.getAsJsonArray();
         this.lines.add(new Machine.Line(line.get(0).getAsInt(), line.get(1).getAsInt(), line.get(2).getAsInt(), line.get(3).getAsDouble()));
      }

      JsonArray sides = event.getAsJsonArray("side");
      int[][] nextSide = new int[sides.size()][];

      for (int i = 0; i < nextSide.length; i++) {
         nextSide[i] = ints(sides.get(i));
      }

      long open = kind.equals("pull") ? this.began : now;

      long at = switch (kind) {
         case "pull" -> this.reels(event, nextSide, now);
         case "terminator" -> {
            int[] old = this.grid;
            this.from = old;
            this.began = now;
            this.spinning = this.s.shotReels;
            long stopAt = now + 420L;

            for (int i = 0; i < 5; i++) {
               this.stop[i] = (this.spinning >> i & 1) == 1 ? (stopAt += 130L) : 0L;
               if (this.stop[i] > 0L) {
                  int reel = i;
                  this.cue(this.stop[i], () -> this.stopped(reel));
               }
            }

            this.grid = this.after;
            yield stopAt + 120L;
         }
         case "hyperion" -> {
            this.dropAt = now;
            boolean[] blown = new boolean[15];

            for (int cell = 0; cell < 15; cell++) {
               blown[cell] = this.grid[cell] <= 2 || this.grid[cell] == 8;
               if (blown[cell]) {
                  this.s.dust.sparks(cx(cell), cy(cell), 6, 90.0F, TONE[this.grid[cell]]);
               }
            }

            this.shake(now, 5.0F);
            this.grid = this.after;
            this.cue(now + 330L, () -> Noise.LAND.play(1.5F));
            yield now + 420L;
         }
         default -> {
            this.swapA = this.s.swapA;
            this.swapB = this.s.swapB;
            this.moveAt = now;
            this.grid = this.after;
            yield now + 300L;
         }
      };
      this.count(event, at, kind.equals("pull") ? open + Math.max(this.big ? 2400L : 1300L, at - open + 400L) : at + 1100L);
   }

   private long reels(JsonObject event, int[][] nextSide, long now) {
      long first = Math.max(this.began + (this.quick ? 130 : 220), now + 30L);
      if (event.has("first") && !this.quick) {
         int[] lost = ints(event.get("first"));

         for (int i = 0; i < 5; i++) {
            this.stop[i] = first;
         }

         this.grid = lost;
         this.cue(first, () -> {
            Noise.STOP.play(0.8F);
            this.s.pop("Again!", 320.0F, 158.0F, 1.67F, -15814, 600L);
         });
         long again = first + 330L;
         this.cue(again, () -> {
            this.from = lost;
            this.grid = this.after;
            this.began = again;

            for (int ix = 0; ix < 5; ix++) {
               this.stop[ix] = again + 300L + ix * 90L;
            }

            Noise.LEVER.play(1.4F);
         });

         for (int i = 0; i < 5; i++) {
            int reel = i;
            this.cue(again + 300L + i * 90L, () -> this.stopped(reel));
         }

         this.sideStop = again + 700L;
         this.side(nextSide);
         return again + 300L + 360L + 110L;
      } else {
         this.grid = this.after;
         long at = first;

         for (int i = 0; i < 5; i++) {
            int col = i;
            if (!this.quick && teases(this.after, i)) {
               this.cue(at + 60L, () -> Noise.TEASE.play(1.0F + col * 0.12F));
               at += 220L;
            }

            this.stop[i] = at;
            this.cue(at, () -> this.stopped(col));
            at += this.quick ? 30L : 75L;
         }

         if (nextSide.length > 0) {
            this.sideStop = at;
            at += this.quick ? 20L : 110L;
         }

         this.side(nextSide);
         return at;
      }
   }

   private void side(int[][] next) {
      if (next.length != 0) {
         if (!this.quick) {
            this.cue(this.sideStop, () -> Noise.STOP.play(1.3F));
         }

         this.side = next;
      }
   }

   private void stopped(int reel) {
      if (!this.quick || reel == 4) {
         Noise.STOP.play(0.9F + reel * 0.07F);
      }

      this.spinning &= ~(1 << reel);
   }

   private void count(JsonObject event, long at, long end) {
      JsonArray steps = event.getAsJsonArray("steps");
      int beats = this.lines.size() + steps.size();
      this.cue(at - 1L, () -> {
         this.spinning = 0;
         this.swapA = this.swapB = -1;
         this.counting = !this.quick && !this.lines.isEmpty();
         if (this.lines.isEmpty()) {
            this.total = 0.0;
            this.missAt = this.s.now;
         }
      });
      boolean eaten = event.get("eaten").getAsBoolean();
      if (event.get("nihil").getAsInt() > 0) {
         this.cue(at, () -> {
            Noise.NIHIL.play();
            if (eaten) {
               this.shake(this.s.now, 6.0F);
               this.s.flash(-15465441, 700L);
               this.s.pop("Nihil ate your purse", 320.0F, 148.0F, 1.33F, -4158465, 1400L);
            }
         });
      }

      if (beats == 0) {
         this.cue(at + 60L, () -> {});
      } else {
         double paid = event.get("total").getAsDouble();
         this.finish = () -> {
            this.finish = null;
            this.lit = this.lines.size();
            this.total = paid;
            this.totalAt = this.s.now;
            this.s.won(paid, this.lines.size(), this.blank, this.quick);
         };
         if (this.quick) {
            for (JsonElement step : steps) {
               this.s.fired(step.getAsJsonObject().get("i").getAsInt(), "", 0);
            }

            this.cue(at, () -> {
               this.lineAt = this.s.now;
               this.finish.run();
            });
         } else {
            long beat = Math.clamp((end - at) / beats, 40, 150);
            long when = at;
            this.lineAt = at;

            for (int i = 0; i < this.lines.size(); i++) {
               int index = i;
               this.cue(when, () -> {
                  Machine.Line line = this.lines.get(index);
                  this.lit = index;
                  this.lineAt = this.s.now;
                  this.chips = this.chips + line.pay;
                  Noise.LINE.play(Noise.note(Math.min(index, 14)));
                  if (line.pattern < 8) {
                     for (int cell : cells(line)) {
                        this.s.dust.sparks(cx(cell), cy(cell), 2, 45.0F, TONE[line.symbol]);
                     }
                  }

                  if (line.pattern == 7) {
                     this.shake(this.s.now, 9.0F);
                  }
               });
               when += beat;
            }

            int[] rung = new int[]{0};

            for (JsonElement element : steps) {
               JsonObject step = element.getAsJsonObject();
               int from = step.get("i").getAsInt();
               String kind = step.get("k").getAsString();
               double value = step.get("v").getAsDouble();
               this.cue(when, () -> {
                  this.lit = this.lines.size();
                  this.step(from, kind, value, (int)(rung[0]++));
               });
               when += beat;
            }

            this.cue(when + 40L, () -> this.finish.run());
            this.cue(when + (this.big ? 700 : 260), () -> this.counting = false);
         }
      }
   }

   private void step(int from, String kind, double value, int rung) {
      String text;
      int color;
      if (kind.equals("+")) {
         this.plus += value;
         text = (value > 0.0 ? "+" : "") + Paint.number(value) + " mult";
         color = -38315;
         Noise.MULT.play(Noise.note(Math.min(rung, 12)) * 0.9F);
      } else if (kind.equals("x")) {
         this.times *= value;
         text = "x" + Paint.number(value);
         color = value < 1.0 ? -5203332 : -30148;
         if (value < 1.0) {
            Noise.BAD.play();
         } else {
            Noise.TIMES.play(Noise.note(Math.min(rung, 14)));
         }

         if (value >= 3.0) {
            this.shake(this.s.now, 3.0F);
         }
      } else {
         this.chips += value;
         text = "+" + Paint.money(value);
         color = -7351297;
         Noise.COIN.play();
      }

      if (from >= 0) {
         this.s.fired(from, text, color);
      } else if (from == -4) {
         this.s.pop(text, 24.0F, 146.0F, 1.0F, color, 700L);
      } else if (from == -5) {
         this.s.pop(text, 96.0F, 60.0F, 1.0F, color, 700L);
      } else {
         this.s.pop(text, 320.0F, 202.0F, 1.0F, color, 600L);
      }
   }

   void bone(double amount, long now) {
      this.cues.clear();
      this.showing = this.big = true;
      this.boneAt = now;
      Noise.SWING.play(0.8F);
      this.cue(now + 420L, () -> Noise.SWING.play(1.2F));
      this.finish = () -> {
         this.finish = null;
         this.total = amount;
         this.totalAt = this.s.now;
         this.s.won(amount, 1, false, false);
      };
      this.cue(now + 760L, () -> this.finish.run());
      this.cue(now + 1050L, () -> {});
   }

   void gild(int symbol, long now) {
      this.waveFrom = symbol;
      this.dropAt = now;
      Noise.EYE.play(1.2F);

      for (int cell = 0; cell < 15; cell++) {
         if (this.grid[cell] == symbol) {
            this.s.dust.sparks(cx(cell), cy(cell), 8, 80.0F, -15814);
         }
      }
   }

   void shake(long now, float force) {
      this.shakeAt = now;
      this.shake = force;
   }

   float shakeX(long now) {
      float left = 1.0F - Paint.part(now, this.shakeAt, 380L);
      return left <= 0.0F ? 0.0F : (float)Math.sin(now * 0.09) * this.shake * left;
   }

   static float cx(int cell) {
      return 216.0F + cell % 5 * 42 + 20.0F;
   }

   static float cy(int cell) {
      return 98.0F + cell / 5 * 42 + 20.0F;
   }

   private static int[] cells(Machine.Line line) {
      int at = line.at;

      return switch (line.pattern) {
         case 0, 1, 2 -> {
            int[] out = new int[at % 10];

            for (int i = 0; i < out.length; i++) {
               out[i] = at / 100 * 5 + at / 10 % 10 + i;
            }

            yield out;
         }
         case 3 -> new int[]{at, at + 5, at + 10};
         case 4 -> at < 3 ? new int[]{at, at + 6, at + 12} : new int[]{at + 7, at + 3, at - 1};
         case 5 -> at == 0 ? new int[]{0, 6, 12, 8, 4} : new int[]{10, 6, 2, 8, 14};
         case 6 -> new int[]{at, at + 1, at + 2, at + 7, at + 12, at + 11, at + 10, at + 5, at};
         case 7 -> new int[]{0, 1, 2, 3, 4, 9, 8, 7, 6, 5, 10, 11, 12, 13, 14};
         case 8 -> {
            int k = at % 100;
            yield k < 10
               ? new int[]{k * 3, k * 3 + 1, k * 3 + 2}
               : (k < 20 ? new int[]{k - 10, k - 7, k - 4} : (k == 20 ? new int[]{0, 4, 8} : new int[]{6, 4, 2}));
         }
         default -> new int[]{0, 1, 2, 5, 4, 3, 6, 7, 8};
      };
   }

   int cellAt(float x, float y) {
      int col = (int)Math.floor((x - 216.0F) / 42.0F);
      int row = (int)Math.floor((y - 98.0F) / 42.0F);
      return col >= 0 && col <= 4 && row >= 0 && row <= 2 ? row * 5 + col : -1;
   }

   private boolean gold(int symbol) {
      return symbol == this.s.shown.gold || symbol == this.s.shown.midas || symbol == this.waveFrom;
   }

   private void symbol(int symbol, float x, float y, float grow, float alpha) {
      if (this.gold(symbol)) {
         Paint.rect(x - 20.0F, y - 20.0F, 40.0F, 40.0F, Paint.alpha(-18402, alpha * (0.26F + 0.1F * (float)Math.sin(this.s.now / 260.0 + x))));
      }

      Paint.sprite("icon/reel_" + this.s.catalog.symbols.get(symbol).id, x, y, 38, 38, grow, grow, 0.0F, Paint.alpha(this.gold(symbol) ? -8054 : -1, alpha));
   }

   private static int filler(int col, int row, long seed) {
      long hash = (col * 73856093L ^ row * 19349663L ^ seed * 83492791L) & 2147483647L;
      return (int)(hash % 100L < 60L ? hash % 4L : hash % 8L);
   }

   private void reel(int col, long now) {
      float left = 216.0F + col * 42 + 20.0F;
      boolean dark = this.s.shown.dark == col && this.s.shown.phase.equals("play");
      boolean turning = (this.spinning >> col & 1) == 1 && now < this.stop[col];
      if (!turning) {
         float bounce = 0.0F;
         if (this.stop[col] > 0L && now - this.stop[col] < 240L && now >= this.stop[col]) {
            bounce = (float)Math.sin((now - this.stop[col]) / 240.0 * Math.PI) * 5.0F * (1.0F - (float)(now - this.stop[col]) / 240.0F);
         }

         for (int row = 0; row < 3; row++) {
            int cell = row * 5 + col;
            if (cell != this.swapA && cell != this.swapB) {
               float drop = this.dropAt > 0L && now - this.dropAt < 430L && this.waveFrom < 0
                  ? (1.0F - Paint.back(Paint.part(now, this.dropAt, 420L))) * -90.0F
                  : 0.0F;
               float grow = 1.0F;
               if (this.lit >= 0 && this.lit < this.lines.size() && this.lines.get(this.lit).pattern < 8) {
                  for (int hot : cells(this.lines.get(this.lit))) {
                     if (hot == cell) {
                        grow = 1.0F + 0.22F * (1.0F - Paint.part(now, this.lineAt, 200L));
                     }
                  }
               }

               boolean shown = !dark || this.lit >= 0 && grow > 1.0F;
               this.symbol(this.grid[cell], left, 98.0F + row * 42 + 20.0F + bounce + drop, grow, shown ? 1.0F : 0.07F);
            }
         }
      } else {
         boolean unknown = this.stop[col] == Long.MAX_VALUE;
         float gone = (float)(now - this.began) * 0.84F;
         float whole = unknown ? 0.0F : Math.round((float)(this.stop[col] - this.began) * 0.84F / 42.0F) * 42;
         float ahead = unknown ? 0.0F : whole * (1.0F - (float)(now - this.began) / (float)(this.stop[col] - this.began));
         float offset = unknown ? -(gone % 42.0F) : ahead % 42.0F;
         int first = unknown ? -((int)(gone / 42.0F)) : (int)(ahead / 42.0F);
         int last = unknown ? 0 : Math.round(whole / 42.0F);

         for (int rowx = -1; rowx < 4; rowx++) {
            int strip = first + rowx;
            int symbol;
            if (!unknown && strip >= 0 && strip < 3) {
               symbol = this.grid[strip * 5 + col];
            } else if (unknown ? strip >= 0 && strip < 3 : strip >= last && strip < last + 3) {
               symbol = this.from[(unknown ? strip : strip - last) * 5 + col];
            } else {
               symbol = filler(col, strip, this.began);
            }

            float y = 98.0F + rowx * 42 + 20.0F - offset;
            if (!dark) {
               this.symbol(symbol, left, y - 7.0F, 1.0F, 0.28F);
               this.symbol(symbol, left, y, 1.0F, 0.85F);
            }
         }

         if (this.stop[col] != Long.MAX_VALUE && teases(this.grid, col) && now > this.stop[col] - 330L) {
            Paint.outline(left - 21.0F, 97.0F, 42.0F, 126.0F, 1.5F, Paint.alpha(-15814, 0.6F + 0.4F * (float)Math.sin(now / 40.0)));
         }
      }
   }

   void draw(long now) {
      float dx = this.shakeX(now);
      Matrix3x2fStack pose = Paint.g.pose();
      pose.pushMatrix();
      pose.translate(dx, 0.0F);
      Paint.rect(215.0F, 97.0F, 210.0F, 126.0F, -15922938);
      Paint.clip(216.0F, 98.0F, 208.0F, 124.0F);

      for (int col = 0; col < 5; col++) {
         Paint.rect(216.0F + col * 42, 98.0F, 40.0F, 124.0F, col % 2 == 0 ? -14411246 : -14016747);
         this.reel(col, now);
      }

      if (this.swapA >= 0 && this.swapB >= 0) {
         float t = Paint.ease(Paint.part(now, this.moveAt, 260L));
         this.symbol(
            this.grid[this.swapB], cx(this.swapA) + (cx(this.swapB) - cx(this.swapA)) * t, cy(this.swapA) + (cy(this.swapB) - cy(this.swapA)) * t, 1.1F, 1.0F
         );
         this.symbol(
            this.grid[this.swapA], cx(this.swapB) + (cx(this.swapA) - cx(this.swapB)) * t, cy(this.swapB) + (cy(this.swapA) - cy(this.swapB)) * t, 1.1F, 1.0F
         );
      }

      Paint.rect(216.0F, 98.0F, 208.0F, 9.0F, 1711276032);
      Paint.rect(216.0F, 107.0F, 208.0F, 6.0F, 855638016);
      Paint.rect(216.0F, 214.0F, 208.0F, 8.0F, 1711276032);
      this.drawLines(now);
      Paint.unclip();
      Paint.image("scene/machine", 160.0F, 36.0F, 320, 240);
      this.bulbs(now);
      this.plate(now);
      this.lever(now);
      if (now - this.boneAt < 800L) {
         float t = Paint.part(now, this.boneAt, 780L);
         float out = (float)Math.sin(t * Math.PI);
         Paint.sprite(
            "icon/bonemerang",
            60.0F + 440.0F * out,
            250.0F - 120.0F * (float)Math.sin(t * Math.PI * 2.0) * (t < 0.5F ? 1.0F : 0.4F),
            32,
            32,
            1.4F,
            1.4F,
            (float)now / 45.0F,
            -1
         );
      }

      pose.popMatrix();
      if (this.waveFrom >= 0 && now - this.dropAt > 700L && this.s.settled()) {
         this.waveFrom = -1;
      }
   }

   private void drawLines(long now) {
      if (this.lit >= 0) {
         int upTo = Math.min(this.lit, this.lines.size() - 1);

         for (int i = 0; i <= upTo; i++) {
            Machine.Line line = this.lines.get(i);
            if (line.pattern < 8) {
               boolean hot = i == this.lit || this.quick && this.lit == this.lines.size();
               if (hot || upTo - i <= 5) {
                  int[] cells = cells(line);
                  int color = Paint.alpha(TONE[line.symbol], hot ? 1.0F : 0.45F);

                  for (int k = 1; k < cells.length; k++) {
                     Paint.line(cx(cells[k - 1]), cy(cells[k - 1]), cx(cells[k]), cy(cells[k]), hot ? 3.0F : 1.4F, color);
                  }

                  if (hot) {
                     float grow = 1.5F * (1.0F - Paint.part(now, this.lineAt, 180L));

                     for (int cell : cells) {
                        Paint.outline(cx(cell) - 20.0F - grow, cy(cell) - 20.0F - grow, 40.0F + grow * 2.0F, 40.0F + grow * 2.0F, 1.7F, color);
                     }
                  }
               }
            }
         }
      }
   }

   private void bulbs(long now) {
      double full = this.s.shown.heatCap <= 0.0 ? 0.0 : this.s.shown.heat / this.s.shown.heatCap;
      int on = (int)Math.round(full * BULBS.length);
      boolean party = this.total > 0.0 && now - this.totalAt < 900L;

      for (int i = 0; i < BULBS.length; i++) {
         boolean lit = party ? (i + now / 70L) % 3L == 0L : i < on || this.spinning != 0 && (i + now / 90L) % 9L == 0L;
         Paint.image(lit ? "scene/bulb_on" : "scene/bulb_off", 160.0F + BULBS[i][0] - 4.5F, 36.0F + BULBS[i][1] - 4.5F, 9, 9);
      }
   }

   private void plate(long now) {
      float y = 231.0F;
      if (this.counting && this.total == 0.0) {
         String left = Paint.money(this.chips);
         String right = Paint.number(this.plus * this.times);
         Paint.rect(234.0F, 229.0F, 84.0F, 12.0F, -14927278);
         Paint.rect(322.0F, 229.0F, 84.0F, 12.0F, -10871272);
         Paint.center(left, 276.0F, y, 1.0F, -7351297);
         Paint.center("x", 320.0F, y, 1.0F, -728132);
         Paint.center(right, 364.0F, y, 1.0F, -38315);
      } else if (this.total > 0.0 && now - this.totalAt < 2600L) {
         float pop = 1.0F - Paint.part(now, this.totalAt, 220L);
         Paint.center(Paint.money(this.total), 320.0F, y - pop * 2.0F, 1.0F + pop * 0.5F, -15814);
      } else {
         String text = now - this.missAt < 420L && !this.s.rushing() ? "No line" : this.s.prompt();
         Paint.center(text, 320.0F, y, 1.0F, this.spinning != 0 ? -5203332 : -728132);
      }
   }

   private void lever(long now) {
      long gone = now - this.leverAt;
      int frame = gone < 0L || gone > 620L ? 0 : (gone < 130L ? (int)(gone * 5L / 130L) : (gone < 300L ? 4 : Math.max(0, 4 - (int)((gone - 300L) / 64L))));
      Paint.image("scene/lever_" + Math.min(4, frame), 460.0F, 72.0F, 48, 130, this.s.canPull() ? -1 : -6646644);
   }

   void drawSides(long now) {
      for (int i = 0; i < this.side.length; i++) {
         float x = SIDE_AT[i][0];
         float y = SIDE_AT[i][1];
         Paint.rect(x + 16.0F, y + 23.0F, 76.0F, 76.0F, -15068660);
         Paint.clip(x + 17.0F, y + 24.0F, 74.0F, 74.0F);
         boolean turning = now < this.sideStop && (this.waiting || this.showing);

         for (int cell = 0; cell < 9; cell++) {
            float cx = x + 17.0F + cell % 3 * 25 + 12.0F;
            float cy = y + 24.0F + cell / 3 * 25 + 12.0F;
            int symbol = turning ? filler(cell % 3 + i * 7, cell / 3 - (int)((now - this.began) / 45L), this.began) : this.side[i][cell];
            float slide = turning ? (float)((now - this.began) % 45L) / 45.0F * 25.0F - 12.0F : 0.0F;
            Paint.sprite(
               "icon/reel_" + this.s.catalog.symbols.get(symbol).id, cx, cy + slide, 38, 38, 0.61F, 0.61F, 0.0F, Paint.alpha(-1, turning ? 0.7F : 1.0F)
            );
         }

         if (this.lit >= 0 && this.lit < this.lines.size() && this.lines.get(this.lit).pattern >= 8 && this.lines.get(this.lit).at / 100 == i) {
            Machine.Line line = this.lines.get(this.lit);
            int[] cells = cells(line);

            for (int k = 1; k < cells.length; k++) {
               Paint.line(
                  x + 29.0F + cells[k - 1] % 3 * 25,
                  y + 36.0F + cells[k - 1] / 3 * 25,
                  x + 29.0F + cells[k] % 3 * 25,
                  y + 36.0F + cells[k] / 3 * 25,
                  2.5F,
                  TONE[line.symbol]
               );
            }
         }

         Paint.unclip();
         Paint.image(i == 0 ? "scene/side_machine" : "scene/side_machine_2", x, y, 108, 128);
      }
   }

   private record Cue(long at, Runnable run) {
   }

   private record Line(int symbol, int pattern, int at, double pay) {
   }
}
