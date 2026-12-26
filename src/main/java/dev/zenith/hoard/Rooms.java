package dev.zenith.hoard;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import org.joml.Matrix3x2fStack;

final class Rooms {
   private static final int[][] SOCKETS = new int[][]{{230, 187}, {261, 120}, {314, 68}, {383, 40}, {457, 40}, {526, 68}, {579, 120}, {610, 187}};
   private static final long SPIN = 4400L;
   private static final int WHEEL = 224;
   private final HoardScreen s;
   private final Deque<Rooms.Cut> cuts = new ArrayDeque<>();
   private Rooms.Cut cut;
   private long cutAt;
   private long enterAt;
   private long spinAt = -100000L;
   private long quietUntil;
   private int spinTo = -1;
   private int tick;
   private float turn;
   private float rows;

   Rooms(HoardScreen screen) {
      this.s = screen;
   }

   void enter(Snap state) {
      this.enterAt = this.s.now;
      if (state.phase.equals("host") && this.s.host() != null) {
         this.s.say(this.s.host().hello);
      }

      if (state.phase.equals("wheel") && state.wheel >= 0 && this.s.now - this.spinAt > 4400L) {
         this.spinTo = state.wheel;
         this.turn = (float)(-this.center(state.wheel));
      }

      if (state.phase.equals("fell") && this.s.host() != null) {
         this.s.say(this.s.host().fell);
      }

      this.quietUntil = this.s.now + state.quiet;
      if (state.phase.equals("awake")) {
         this.s.over = HoardScreen.Over.NONE;
         Noise.BELL.play();
         Noise.GROWL.play(1.2F);
      }

      if (state.phase.equals("play") && state.notch == 0) {
         this.s.over = HoardScreen.Over.NONE;
      }
   }

   boolean busy() {
      return this.cut != null || !this.cuts.isEmpty() || this.s.now - this.spinAt < 4700L;
   }

   boolean covers() {
      return this.cut != null && this.cut.kind == Rooms.Kind.FELL && this.s.now - this.cutAt > 1000L;
   }

   void take(JsonObject event, Snap state) {
      String var3 = event.get("e").getAsString();
      switch (var3) {
         case "paid":
            this.cuts
               .add(
                  new Rooms.Cut(
                     Rooms.Kind.PAID,
                     event.get("due").getAsDouble(),
                     event.get("left").getAsDouble(),
                     event.get("shield").getAsBoolean() ? "The shield covered the rest" : "",
                     1500L
                  )
               );
            break;
         case "night":
            this.cuts.add(new Rooms.Cut(Rooms.Kind.NIGHT, (double)event.get("scales").getAsInt(), (double)state.nightFalls, "", 3400L));
            break;
         case "fell":
            this.cuts.add(new Rooms.Cut(Rooms.Kind.FELL, event.get("short").getAsDouble(), event.get("due").getAsDouble(), "", 4300L));
            break;
         case "flip":
            this.cuts.add(new Rooms.Cut(Rooms.Kind.FLIP, (double)event.get("heads").getAsInt(), 0.0, "", 2300L));
            break;
         case "learned":
            this.cuts.add(new Rooms.Cut(Rooms.Kind.LEARN, (double)state.eyes, 0.0, event.get("id").getAsString(), 2000L));
            break;
         case "prestige":
            this.cuts.add(new Rooms.Cut(Rooms.Kind.PRESTIGE, (double)event.get("p").getAsInt(), 0.0, "", 3800L));
            break;
         case "wrong":
            this.quietUntil = this.s.now + state.quiet;
            Noise.NO.play();
            this.s.machine.shake(this.s.now, 5.0F);
            break;
         case "awake":
            Noise.GOOD.play();
            this.s.say("There you are.");
            break;
         case "wheel":
            this.spinAt = this.s.now;
            this.spinTo = event.get("i").getAsInt();
            this.tick = 0;
      }
   }

   void tick() {
      if (this.cut != null && this.s.now - this.cutAt >= this.cut.life) {
         boolean flip = this.cut.kind == Rooms.Kind.PRESTIGE;
         this.cut = null;
         if (flip) {
            this.s.flash(-1, 900L);
         }
      }

      if (this.cut == null && !this.cuts.isEmpty() && !this.s.machine.busy()) {
         this.cut = this.cuts.removeFirst();
         this.cutAt = this.s.now;
         switch (this.cut.kind) {
            case PAID:
               this.s.later(260L, () -> {
                  Noise.GAVEL.play();
                  Noise.WIN.play();
                  this.s.dust.coins(320.0F, 60.0F, 30, 160.0F);
                  this.s.machine.shake(this.s.now, 4.0F);
                  if (this.s.host() != null) {
                     this.s.say(this.s.host().paid);
                  }
               });
               break;
            case NIGHT:
               Noise.BELL.play();
               this.s.later(500L, () -> Noise.BELL.play(1.2F));
               this.s.later(1000L, () -> {
                  Noise.GOOD.play();
                  this.s.dust.sparks(320.0F, 190.0F, 40, 170.0F, -15814);
               });
               break;
            case FELL:
               Noise.BAD.play();
               this.s.later(300L, Noise.LEVER::play);
               this.s.later(1000L, Noise.FALL::play);
               this.s.later(3800L, () -> {
                  Noise.LAND.play();
                  this.s.machine.shake(this.s.now, 9.0F);
               });
               break;
            case FLIP:
               for (int i = 0; i < 8; i++) {
                  this.s.later(i * 150L, () -> Noise.COIN.play(1.2F));
               }

               boolean heads = this.cut.a > 0.0;
               this.s.later(1300L, () -> (heads ? Noise.BIG : Noise.BUST).play());
               break;
            case LEARN:
               Noise.CARD.play();
               this.s.later(900L, () -> {
                  Noise.EYE.play();
                  this.s.dust.sparks(320.0F, 150.0F, 30, 150.0F, -10952536);
               });
               break;
            case PRESTIGE:
               Noise.OPEN.play();
               Noise.FLAP.play();
               this.s.later(900L, Noise.GROWL::play);
               this.s.later(2600L, Noise.BIG::play);
         }
      }
   }

   boolean click() {
      if (this.cut == null) {
         return false;
      } else {
         if (this.s.now - this.cutAt > 600L && this.cut.kind != Rooms.Kind.FLIP && this.cut.kind != Rooms.Kind.PRESTIGE) {
            this.cutAt = Math.min(this.cutAt, this.s.now - this.cut.life + 160L);
         }

         return true;
      }
   }

   void cut() {
      if (this.cut != null) {
         this.s.live = false;
         Paint.layer();
         long gone = this.s.now - this.cutAt;
         float t = (float)gone / (float)this.cut.life;
         float fade = Math.min(1.0F, Math.min((float)gone / 200.0F, (float)(this.cut.life - gone) / 200.0F));
         switch (this.cut.kind) {
            case PAID:
               float drop = Paint.part(this.s.now, this.cutAt, 260L);
               Matrix3x2fStack pose = Paint.g.pose();
               pose.pushMatrix();
               pose.translate(320.0F, 18.0F);
               pose.rotate(-0.1F);
               float grow = 4.0F - 2.0F * Paint.ease(drop);
               pose.scale(grow, grow);
               Paint.rect(-26.0F, -8.0F, 52.0F, 16.0F, Paint.alpha(-803206650, fade));
               Paint.outline(-26.0F, -8.0F, 52.0F, 16.0F, 1.5F, Paint.alpha(-2605012, fade));
               Paint.text("PAID", 0.0F, -4.0F, 1.0F, Paint.alpha(-1552326, fade), 0.5F, true);
               pose.popMatrix();
               if (gone > 400L) {
                  Paint.center(
                     this.cut.text.isEmpty() ? Paint.money(this.cut.b) + " left over" : this.cut.text, 320.0F, 44.0F, 1.33F, Paint.alpha(-728132, fade)
                  );
               }
               break;
            case NIGHT:
               Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16448764, 0.84F * fade));
               Paint.fade = fade;
               Paint.center("The Night is over", 320.0F, 100.0F, 2.33F, -728132);
               Paint.center(
                  this.cut.b == 0.0 ? "You didn't fall once." : (this.cut.b == 1.0 ? "You fell once." : "You fell " + (int)this.cut.b + " times."),
                  320.0F,
                  128.0F,
                  1.0F,
                  -5203332
               );
               float pop = Paint.back(Paint.part(this.s.now, this.cutAt + 1000L, 300L));
               if (gone > 1000L) {
                  Paint.icon("scale", 320.0F - 22.0F * pop, 168.0F - 22.0F * pop, 44.0F * pop);
                  Paint.center("+" + (int)this.cut.a + " Golden Scales", 320.0F, 202.0F, 1.33F, -15814);
               }

               if (gone > 1700L) {
                  Paint.center("They buy upgrades you keep. Scratch one more ticket, this one pays Golden Scales too.", 320.0F, 226.0F, 1.0F, -728132);
               }

               Paint.fade = 1.0F;
               break;
            case FELL:
               this.fell(gone, fade);
               break;
            case FLIP:
               Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16448764, 0.8F * fade));
               float air = Math.min(1.0F, (float)gone / 1300.0F);
               float y = 190.0F - (float)Math.sin(air * Math.PI) * 120.0F;
               float flat = air >= 1.0F ? 1.0F : Math.abs((float)Math.cos(gone / 60.0));
               Paint.sprite(
                  "icon/coin",
                  320.0F,
                  y,
                  32,
                  32,
                  2.67F,
                  2.67F * Math.max(0.08F, flat),
                  0.0F,
                  Paint.alpha(air >= 1.0F && this.cut.a == 0.0 ? -9804704 : -1, fade)
               );
               if (air >= 1.0F) {
                  Paint.center(
                     this.cut.a > 0.0 ? "Heads. Your bank doubled." : "Tails. The bank is empty.",
                     320.0F,
                     246.0F,
                     1.67F,
                     Paint.alpha(this.cut.a > 0.0 ? -15814 : -1748164, fade)
                  );
               } else {
                  Paint.center("Heads doubles it", 320.0F, 246.0F, 1.33F, Paint.alpha(-5203332, fade));
               }
               break;
            case LEARN:
               Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16448764, 0.5F * fade));
               Catalog.Talisman learned = this.s.catalog.talisman(this.cut.text);
               if (learned == null) {
                  return;
               }

               float move = Paint.ease(Paint.part(this.s.now, this.cutAt + 500L, 500L));
               float size = 64.0F - 40.0F * move;
               Paint.icon(learned.id, 320.0F - size / 2.0F, 180.0F - 60.0F * move - size / 2.0F, size, Paint.alpha(-1, fade));
               Paint.center(learned.name + " is in the shop from now on", 320.0F, 252.0F, 1.33F, Paint.alpha(Paint.TIER[learned.tier], fade));
               break;
            case PRESTIGE:
               float pull = t * t;
               Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16448764, Math.min(0.75F, t * 1.4F)));

               for (int i = 0; i < 12; i++) {
                  Paint.sprite(
                     "ui/glow",
                     320.0F,
                     180.0F,
                     64,
                     64,
                     0.8F + pull * (14 + i),
                     0.35F + pull * 2.2F,
                     i * 0.52F + (float)gone / 1400.0F,
                     Paint.alpha(i % 2 == 0 ? -10952536 : -5092097, 0.5F)
                  );
               }

               Paint.sprite("icon/golden_eye", 320.0F, 180.0F, 32, 32, 1.5F + pull * 9.0F, 1.5F + pull * 9.0F, (float)gone / 900.0F, -1);
               if (t > 0.8F) {
                  Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-1, (t - 0.8F) * 5.0F));
               }
         }
      }
   }

   private void fell(long gone, float fade) {
      if (gone < 1000L) {
         float open = Paint.back((float)gone / 360.0F);
         Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16448764, Math.min(0.45F, (float)gone / 700.0F)));
         Paint.sprite("scene/hole", 320.0F, 262.0F, 360, 110, 1.5F * open, 1.5F * open, 0.0F, -1);
         Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16777216, Math.max(0.0F, (float)(gone - 760L) / 240.0F)));
      } else {
         float down = (float)(gone - 1000L);
         int scroll = (int)(down * down / 5200.0F + down * 0.25F) % 720;

         for (int y = -scroll; y < 360; y += 720) {
            Paint.image("scene/void", -100.0F, y, 840, 720);
         }

         for (int i = 0; i < 14; i++) {
            float x = i * 137 % 700 - 30;
            float y = 380.0F - (down * (0.5F + i % 5 * 0.14F) + i * 97) % 460.0F;
            Paint.sprite("icon/" + (i % 4 == 0 ? "coins" : "coin"), x, y, 32, 32, 0.5F + i % 3 * 0.2F, 0.5F + i % 3 * 0.2F, (float)gone / 210.0F + i, -4675440);
         }

         Paint.center("Short by " + Paint.money(this.cut.a), 320.0F, 132.0F, 2.67F, -728132);
         if (gone > 1700L) {
            Paint.center("The coins you made for this debt are gone. You keep your Talismans.", 320.0F, 164.0F, 1.0F, -5203332);
         }

         if (gone > 2300L) {
            Paint.center("You try again. He knocked the debt down to " + Paint.money(this.cut.b), 320.0F, 182.0F, 1.0F, -9846);
         }

         if (gone > this.cut.life - 450L) {
            Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16777216, (float)(gone - this.cut.life + 450L) / 300.0F));
         }
      }
   }

   void draw(Snap state) {
      if (!this.covers()) {
         String var2 = state.phase;
         switch (var2) {
            case "gate":
               this.gate(state);
               break;
            case "auction":
               this.auction(state);
               break;
            case "host":
               this.host(state);
               break;
            case "offer":
               this.offer(state);
               break;
            case "wheel":
               this.wheel(state);
               break;
            case "awake":
               this.awake(state);
               break;
            case "eye":
               this.eye(state);
               break;
            case "golden":
            case "last":
               this.altar(state, 0.25F);
               break;
            case "prestige":
               this.open(state);
               break;
            case "stage":
               this.stage(state);
               break;
            case "finale":
               this.finale(state);
               break;
            default:
               this.s.backdrop(state.stage, 0.4F);
         }
      }
   }

   private float in(long wait) {
      return Paint.ease(Paint.part(this.s.now, this.enterAt + wait, 420L));
   }

   private void altar(Snap state, float dim) {
      Paint.image("scene/altar", -100.0F, 0.0F, 840, 360);

      for (int i = 0; i < SOCKETS.length; i++) {
         float x = SOCKETS[i][0] - 100;
         float y = SOCKETS[i][1];
         if (i < state.eyes) {
            float beat = (float)Math.sin(this.s.now / 500.0 + i);
            Paint.sprite("ui/glow", x, y, 64, 64, 1.0F + 0.08F * beat, 1.0F + 0.08F * beat, 0.0F, 2002313384);
            Paint.sprite("icon/summoning_eye", x, y, 32, 32, 0.8F, 0.8F, 0.0F, -1);
         }
      }

      if (this.s.over == HoardScreen.Over.NONE && this.s.now / 60L % 4L == 0L) {
         this.s.dust.embers(160.0F, 210.0F, 320.0F, -1722228568);
      }

      if (dim > 0.0F) {
         Paint.rect(-100.0F, 0.0F, 840.0F, 360.0F, Paint.alpha(-16448764, dim));
      }
   }

   private void gate(Snap state) {
      this.altar(state, 0.0F);
      Catalog.Stage stage = this.s.catalog.stage(state.stage);
      Paint.center(state.awarded ? "Overtime" : "Prestige " + state.prestige, 320.0F, 118.0F, 1.33F, -15814);
      Paint.center(stage.name, 320.0F, 134.0F, 2.67F, -728132);
      Paint.wrap(stage.text, 320.0F, 162.0F, 210.0F, 1.0F, -5203332, 0.5F, true);
      this.scales(state);
      Paint.nine("ui/panel", 48, 8, 180.0F, 226.0F, 280, 96, -1);
      String title = state.awarded
         ? "Night " + (state.overtime + 1) + " of nobody's counting"
         : "Night " + (state.eyes * state.nightsNeeded + state.nights + 1) + " of " + state.nightsNeeded * 8;
      Paint.center(title, 320.0F, 235.0F, 1.33F, -728132);
      int left = (8 - state.eyes) * state.nightsNeeded - state.nights;
      String text = state.awarded
         ? "You already have the hat. Go outside."
         : "A Night is six debts. Finish "
            + left
            + (left == 1 ? " more Night" : " more Nights")
            + " to reach Prestige "
            + (state.prestige + 1)
            + (state.prestige >= 9 ? " and get The Sunk Cost." : ". It unlocks " + this.unlocks(this.s.catalog.stage(state.stage + 1)) + ".");
      Paint.wrap(text, 320.0F, 251.0F, 262.0F, 1.0F, -728132, 0.5F, true);
      boolean ready = this.s.button("Sit down", "candle", 250.0F, 291.0F, 140, 26, true, () -> {
         Noise.LIGHT.play();
         this.s.send("start");
      });
      if (ready) {
         this.s.tooltip(stage.name, -15814, stage.rule);
      }

      this.s.button("Upgrades", "scale", 30.0F, 326.0F, 120, 22, true, () -> this.s.openBook(0));
      if (state.scales >= this.cheapest()) {
         this.s.glow(30.0F, 326.0F, 120.0F, 22.0F);
      }

      this.s.button("Talismans", "ender_artifact", 156.0F, 326.0F, 100, 22, true, () -> this.s.openBook(1));
      if (!state.weapons.getFirst().isEmpty()) {
         this.s.button("Loadout", state.weapons.getFirst(), 262.0F, 326.0F, 100, 22, true, () -> this.s.openBook(4));
      }

      this.s.button("Feats", "star", 368.0F, 326.0F, 84, 22, true, () -> this.s.openBook(2));
      this.s.button("Guide", "question", 458.0F, 326.0F, 84, 22, true, () -> this.s.openBook(5));
      this.s.button("Menu", 560.0F, 326.0F, 60, true, () -> this.s.over = HoardScreen.Over.PAUSE);
      if (state.scales >= this.cheapest() && this.s.unseen("tree")) {
         this.s.tooltip("You have Golden Scales", -15814, "They buy upgrades you keep forever. Click Upgrades in the bottom left.");
      }
   }

   private int cheapest() {
      int least = Integer.MAX_VALUE;

      for (Catalog.Node node : this.s.catalog.tree) {
         int level = this.s.book().tree(node.id);
         if (level < node.max && (node.needs.isEmpty() || this.s.book().tree(node.needs) > 0)) {
            least = Math.min(least, node.cost * (level + 1));
         }
      }

      return least;
   }

   private void scales(Snap state) {
      Paint.nine("ui/plate", 24, 5, 528.0F, 4.0F, 104, 28, -1);
      Paint.icon("scale", 534.0F, 9.0F, 18.0F);
      Paint.text(String.valueOf(state.scales), 556.0F, 8.0F, 1.33F, -15814);
      Paint.text("Golden Scales", 556.0F, 21.0F, 0.67F, -5203332);
      if (this.s.over(528.0F, 4.0F, 104.0F, 28.0F)) {
         this.s.tooltip("Golden Scales", -15814, "They buy upgrades you keep forever. You get them for finishing Nights, for feats and for every Prestige.");
      }
   }

   private void auction(Snap state) {
      Paint.image("scene/auction", -100.0F, 0.0F, 840, 360);
      Snap.Lot lot = state.lot;
      if (lot != null) {
         int[] at = new int[]{4, 88, 456};

         for (int i = 0; i < 3; i++) {
            boolean leads = lot.leader == i && !lot.over;
            float bob = leads ? Math.abs((float)Math.sin(this.s.now / 180.0)) * 3.0F : 0.0F;
            Paint.image("scene/stranger_" + i, at[i], 190.0F - bob, 120, 160, (!lot.over || lot.leader == i) && (lot.still[i] || leads) ? -1 : -11186100);
            if (!lot.still[i] && !lot.over) {
               Paint.center("Out", at[i] + 60, 184.0F, 1.0F, -5203332);
            } else if (leads) {
               this.s.drawBubble(lot.bid + "%", at[i] + 44, 166.0F, 1.0F, 60);
            }
         }

         int color = -15814;
         String ups = lot.kind;
         String name;
         String text;
         String icon;
         switch (ups) {
            case "talisman":
               Catalog.Talisman talisman = this.s.catalog.talisman(lot.id);
               name = talisman.name;
               text = talisman.text;
               icon = talisman.id;
               color = Paint.TIER[talisman.tier];
               break;
            case "fragments":
               name = lot.id + " Fragments";
               text = "In a bag. Don't ask.";
               icon = "fragment";
               break;
            case "scales":
               name = lot.id + " Golden Scales";
               text = "Still warm.";
               icon = "scale";
               break;
            default:
               name = "Borrowed Belt";
               text = "Wear 1 more Talisman tonight.";
               icon = "lock";
         }

         Paint.sprite("ui/glow", 322.0F, 160.0F, 64, 64, 1.6F, 1.6F, 0.0F, 1728045216);
         Paint.icon(icon, 302.0F, 140.0F + (float)Math.sin(this.s.now / 600.0) * 3.0F, 40.0F);
         Paint.nine("ui/panel", 48, 8, 210.0F, 62.0F, 220, 50, -1);
         Paint.fit(name, 320.0F, 70.0F, 204.0F, 1.33F, color, 0.5F, true);
         Paint.wrap(text, 320.0F, 87.0F, 200.0F, 0.67F, -728132, 0.5F, true);
         Paint.nine("ui/panel", 48, 8, 196.0F, 262.0F, 248, 88, -1);
         if (lot.over) {
            boolean yours = lot.leader == 9;
            Paint.center(yours ? "Sold to you" : "Sold to somebody else", 320.0F, 274.0F, 1.33F, yours ? -15814 : -728132);
            Paint.center(yours ? "Every debt tonight is " + lot.bid + "% bigger." : "Your debts stay the way they were.", 320.0F, 292.0F, 1.0F, -5203332);
            this.s.button("Go to the table", 260.0F, 314.0F, 120, true, () -> this.s.send("pass"));
         } else {
            Paint.center("Bid with your debts. If you win, they all grow by that much tonight.", 320.0F, 271.0F, 0.67F, -728132);
            Paint.center("Now at " + lot.bid + "%", 320.0F, 282.0F, 1.33F, -7264);
            int[] bumps = new int[]{1, 3, 8};

            for (int ix = 0; ix < 3; ix++) {
               int up = bumps[ix];
               this.s.button("+" + up + "%", 212 + ix * 52, 302.0F, 48, true, () -> {
                  Noise.GAVEL.play();
                  this.s.send("bid", "up", up);
               });
            }

            this.s.button("Pass", 370.0F, 302.0F, 58, true, () -> this.s.send("pass"));
            Paint.center("You'd be at " + (lot.bid + 1) + ", " + (lot.bid + 3) + " or " + (lot.bid + 8) + "%", 320.0F, 328.0F, 0.67F, -5203332);
         }
      }
   }

   private void host(Snap state) {
      this.s.backdrop(state.stage, 0.3F);
      Catalog.Host host = this.s.host();
      if (host != null) {
         boolean pair = state.hosts.size() > 1;
         float in = this.in(0L);
         Paint.sprite(
            "scene/host_" + host.id + (this.s.now / 130L % 2L == 0L && this.s.now - this.enterAt < 2600L ? "_1" : "_0"),
            170.0F - 220.0F * (1.0F - in),
            170.0F + (float)Math.sin(this.s.now / 900.0) * 3.0F,
            168,
            132,
            2.0F,
            2.0F,
            0.0F,
            -1
         );
         float y = 78.0F;
         Paint.nine("ui/panel", 48, 8, 340.0F, y, 270, pair ? 206 : 150, Paint.alpha(-1, in));
         Paint.fade = this.in(150L);
         Paint.text("He runs the table tonight. His rule:", 356.0F, y + 12.0F, 0.67F, -5203332);
         Paint.text(host.name, 356.0F, y + 22.0F, 1.67F, -15814);
         float line = Paint.wrap(host.text, 356.0F, y + 42.0F, 240.0F, 1.0F, -728132, 0.0F, true) + 6.0F;
         if (pair) {
            Catalog.Host other = this.s.catalog.host(state.hosts.get(1));
            Paint.text("And " + other.name, 356.0F, line + 4.0F, 1.33F, -18358);
            line = Paint.wrap(other.text, 356.0F, line + 20.0F, 240.0F, 1.0F, -728132, 0.0F, true) + 6.0F;
         }

         Paint.text("Your first debt is " + Paint.money(state.owed) + " coins.", 356.0F, line + 2.0F, 1.0F, -7264);
         Paint.fade = 1.0F;
         float bottom = y + (pair ? 206 : 150);
         this.s.button("Pull up a chair", 400.0F, bottom - 32.0F, 150, this.in(300L) >= 1.0F, () -> {
            Noise.LIGHT.play();
            this.s.send("sit");
         });
         this.s.bubbleAt(300.0F, 40.0F);
      }
   }

   private void offer(Snap state) {
      this.s.backdrop(state.stage, 0.55F);
      this.s.drawHost(this.s.host(), -20.0F, 24.0F, this.s.now - this.enterAt < 1600L);
      Paint.center("Pick a contract", 350.0F, 34.0F, 2.0F, -728132);
      Paint.center("Debt " + state.debt + " is paid. The one you pick lasts until the Night is over.", 350.0F, 54.0F, 1.0F, -728132);
      Paint.center("The next debt is " + Paint.money(state.owed) + ".", 350.0F, 66.0F, 1.0F, -7264);
      int count = state.choices.size();
      float left = 350 - count * 62 + 3;

      for (int i = 0; i < count; i++) {
         Catalog.Picture boon = this.s.catalog.boon(state.choices.get(i));
         if (boon != null) {
            int index = i;
            float in = Paint.back(Paint.part(this.s.now, this.enterAt + 120L + i * 90L, 300L));
            float x = left + i * 124;
            float y = 84.0F + (1.0F - in) * 300.0F;
            boolean hover = this.s.over(x, 84.0F, 118.0F, 176.0F);
            if (hover) {
               y -= 5.0F;
            }

            Paint.nine("ui/panel_paper", 48, 8, x, y, 118, 170, hover ? -1 : -1647416);
            Paint.icon(boon.icon, x + 41.0F, y + 14.0F, 36.0F);
            Paint.wrap(boon.name, x + 59.0F, y + 56.0F, 104.0F, 1.0F, -12969976, 0.5F, false);
            Paint.wrap(boon.text, x + 59.0F, y + 80.0F, 98.0F, 0.67F, -11916780, 0.5F, false);
            Paint.rect(x + 18.0F, y + 148.0F, 82.0F, 0.7F, -9811412);
            if (hover) {
               Paint.text("You", x + 26.0F, y + 139.0F, 1.0F, -14009718, 0.0F, false);
            }

            Paint.text("x", x + 18.0F, y + 140.0F, 0.67F, -7720928, 0.0F, false);
            this.s.hit(x, 84.0F, 118.0F, 172.0F, () -> {
               if (this.s.settled()) {
                  Noise.PEN.play(1.4F);
                  this.s.send("offer", "i", index);
               }
            });
         }
      }

      this.s.wallet(state);
   }

   private void awake(Snap state) {
      this.s.backdrop(state.stage, 0.6F);
      this.s.drawHost(this.s.host(), -20.0F, 24.0F, this.s.now - this.enterAt < 1600L);
      long minutes = state.playedMs / 60000L;
      Paint.center("Are you still playing?", 380.0F, 34.0F, 2.0F, -728132);
      Paint.center(
         "That's " + (minutes < 120L ? minutes + " minutes" : minutes / 60L + " hours") + " so far. Show him you're awake.", 380.0F, 58.0F, 1.0F, -5203332
      );
      Paint.center("Point at these three, left to right", 380.0F, 84.0F, 1.0F, -7264);

      for (int i = 0; i < state.asked.length; i++) {
         float x = 380 + (i - 1) * 46;
         if (i == state.pointed) {
            Paint.sprite("ui/glow", x, 118.0F, 64, 64, 0.9F, 0.9F, 0.0F, -1711291846);
         }

         Paint.icon(this.reel(state.asked[i]), x - 16.0F, 102.0F, 32.0F, i < state.pointed ? -11186100 : -1);
         if (i < state.pointed) {
            Paint.icon("check", x - 8.0F, 110.0F, 16.0F);
         }
      }

      long left = this.quietUntil - this.s.now;
      boolean wait = left > 0L;

      for (int i = 0; i < state.lineup.length; i++) {
         int index = i;
         float xx = 268 + i % 4 * 57;
         float y = 152 + i / 4 * 57;
         boolean hover = !wait && this.s.over(xx, y, 52.0F, 52.0F);
         Paint.nine("ui/panel", 48, 8, xx, y, 52, 52, -1);
         if (hover) {
            Paint.outline(xx - 1.0F, y - 1.0F, 54.0F, 54.0F, 1.5F, -15814);
         }

         Paint.icon(this.reel(state.lineup[i]), xx + 8.0F, y + 8.0F, 36.0F, wait ? -11186100 : -1);
         if (!wait) {
            this.s.hit(xx, y, 52.0F, 52.0F, () -> {
               if (this.s.settled()) {
                  this.s.send("point", "i", index);
               }
            });
         }
      }

      Paint.center(
         wait ? "Wrong one. Three new ones in " + (left / 1000L + 1L) + "s" : "Take your time. Nothing burns while he's asking.",
         380.0F,
         276.0F,
         1.0F,
         wait ? -1748164 : -5203332
      );
   }

   private String reel(int symbol) {
      return "reel_" + this.s.catalog.symbols.get(symbol).id;
   }

   private double center(int wedge) {
      double total = 0.0;
      double before = 0.0;

      for (int i = 0; i < this.s.catalog.wheel.size(); i++) {
         int weight = this.s.catalog.wheel.get(i).weight;
         if (i < wedge) {
            before += weight;
         }

         if (i == wedge) {
            before += weight / 2.0;
         }

         total += weight;
      }

      return before / total * Math.PI * 2.0;
   }

   private void wheel(Snap state) {
      this.s.backdrop(state.stage, 0.6F);
      long gone = this.s.now - this.spinAt;
      boolean spinning = gone < 4400L;
      if (this.spinTo >= 0 && gone < 4700L) {
         float t = 1.0F - Math.min(1.0F, (float)gone / 4400.0F);
         double end = -this.center(this.spinTo) - (Math.PI * 14);
         double was = Math.toRadians(20.0);
         this.turn = (float)(end * (1.0F - t * t * t * t) + was * t);
         int notch = (int)Math.floor(this.turn / (Math.PI / 12));
         if (notch != this.tick) {
            this.tick = notch;
            Noise.TICK.play(0.8F + t * 0.6F);
         }

         if (!spinning && gone - 4400L < 40L) {
            Noise.GOOD.play();
            this.s.dust.sparks(320.0F, 66.0F, 16, 120.0F, -15814);
         }
      }

      Paint.sprite("scene/wheel", 320.0F, 176.0F, 224, 224, 1.0F, 1.0F, this.turn, -1);
      Paint.sprite("icon/wormhole_core", 320.0F, 176.0F, 32, 32, 1.3F, 1.3F, -this.turn * 0.4F, -1);
      float kick = spinning ? (float)Math.sin(this.s.now / 24.0) * 0.16F * (1.0F - (float)gone / 4400.0F) : 0.0F;
      Paint.sprite("scene/pointer", 320.0F, 58.0F, 20, 28, 1.0F, 1.0F, kick, -1);
      Paint.center("The Wormhole Wheel", 320.0F, 10.0F, 1.67F, -728132);
      Paint.center("You paid three debts, so this one is free. You can't lose anything on it.", 320.0F, 28.0F, 1.0F, -5203332);
      if (!spinning && this.spinTo >= 0 && state.wheel >= 0) {
         Paint.nine("ui/panel", 48, 8, 236.0F, 292.0F, 168, 24, -1);
         Paint.center(this.s.catalog.wheel.get(this.spinTo).name, 320.0F, 300.0F, 1.0F, -15814);
      }

      boolean more = state.wheelSpins > 0;
      if (!spinning) {
         this.s.button(more ? (state.wheel >= 0 ? "Spin again" : "Spin") : "Back to the table", 255.0F, 322.0F, 130, true, () -> {
            if (this.s.settled()) {
               Noise.LEVER.play();
               this.s.send("wheel");
            }
         });
      }

      this.s.wallet(state);
   }

   private void eye(Snap state) {
      this.altar(state, 0.45F);
      Paint.center(state.awarded ? "Something new for the shop" : "The altar took your Eye", 320.0F, 24.0F, 2.0F, -728132);
      Paint.center("Pick a Talisman. The shop can sell it from now on, and you keep that forever.", 320.0F, 48.0F, 1.0F, -728132);
      if (!state.awarded) {
         Paint.center(
            state.eyes >= 8
               ? "That was the last Eye. The next Prestige is open."
               : state.eyes + " of 8 Eyes. " + (8 - state.eyes) + " more to Prestige " + (state.prestige + 1) + ".",
            320.0F,
            62.0F,
            1.0F,
            -7345976
         );
      }

      int count = state.choices.size();
      if (count == 0) {
         this.s.button("You know them all. Move on", 235.0F, 180.0F, 170, true, () -> this.s.send("eye", "i", 0));
      } else {
         float left = 320 - count * 64 + 4;

         for (int i = 0; i < count; i++) {
            Catalog.Talisman talisman = this.s.catalog.talisman(state.choices.get(i));
            if (talisman != null) {
               int index = i;
               float in = Paint.back(Paint.part(this.s.now, this.enterAt + 150L + i * 110L, 320L));
               float x = left + i * 128;
               float y = 92.0F + (1.0F - in) * 300.0F;
               boolean hover = this.s.over(x, 92.0F, 120.0F, 150.0F);
               if (hover) {
                  y -= 4.0F;
               }

               Paint.nine("ui/panel", 48, 8, x, y, 120, 150, -1);
               if (hover) {
                  Paint.outline(x - 1.0F, y - 1.0F, 122.0F, 152.0F, 1.5F, Paint.TIER[talisman.tier]);
               }

               Paint.sprite("ui/glow", x + 60.0F, y + 34.0F, 64, 64, 1.0F, 1.0F, 0.0F, Paint.alpha(Paint.TIER[talisman.tier], 0.5F));
               Paint.icon(talisman.id, x + 42.0F, y + 16.0F, 36.0F);
               Paint.wrap(talisman.name, x + 60.0F, y + 60.0F, 108.0F, 1.0F, Paint.TIER[talisman.tier], 0.5F, true);
               Paint.center(this.s.catalog.tiers.get(talisman.tier), x + 60.0F, y + 82.0F, 0.67F, -5203332);
               Paint.wrap(talisman.text, x + 60.0F, y + 94.0F, 104.0F, 0.67F, -728132, 0.5F, true);
               this.s.hit(x, 92.0F, 120.0F, 150.0F, () -> {
                  if (this.s.settled()) {
                     this.s.send("eye", "i", index);
                  }
               });
            }
         }
      }
   }

   private void open(Snap state) {
      this.altar(state, 0.0F);
      Paint.sprite("ui/glow", 320.0F, 130.0F, 64, 64, 5.0F + 0.2F * (float)Math.sin(this.s.now / 300.0), 3.4F, 0.0F, -1716368129);
      Paint.nine("ui/panel", 48, 8, 140.0F, 200.0F, 360, 136, -1);
      Paint.center("All eight Eyes are in", 320.0F, 209.0F, 1.67F, -15814);
      boolean last = state.prestige >= 9;
      Paint.wrap(
         last
            ? "This is the last one. There's nothing behind it but him."
            : "You can go to Prestige "
               + (state.prestige + 1)
               + ", "
               + this.s.catalog.stage(state.stage + 1).name
               + ". It unlocks "
               + this.unlocks(this.s.catalog.stage(state.stage + 1))
               + ".",
         320.0F,
         228.0F,
         336.0F,
         1.0F,
         -728132,
         0.5F,
         true
      );
      Paint.icon("scale", 156.0F, 252.0F, 12.0F);
      Paint.text("You get 10 Golden Scales.", 172.0F, 255.0F, 1.0F, -15814);
      Paint.icon("check", 156.0F, 266.0F, 12.0F);
      Paint.text("You keep your upgrades, weapons, pets, levels and Talismans in the shop.", 172.0F, 269.0F, 0.67F, -728132);
      Paint.icon("cross", 156.0F, 280.0F, 12.0F);
      Paint.text(last ? "You lose nothing." : "You need 8 new Eyes for the next one, and the debts get bigger.", 172.0F, 283.0F, 0.67F, -728132);
      this.s.button(last ? "Wake him up" : "Go to Prestige " + (state.prestige + 1), 245.0F, 304.0F, 150, this.in(600L) >= 1.0F, () -> this.s.send("prestige"));
   }

   private String unlocks(Catalog.Stage stage) {
      Catalog.Ticket ticket = this.s.catalog.ticket(stage.ticket);
      return (ticket == null ? "" : the(ticket.name) + " ticket and ")
         + the(this.s.ledger.toy(stage))
         + (this.s.catalog.ticket(stage.toy) == null ? "" : " ticket");
   }

   private static String the(String name) {
      return name.startsWith("The ") ? name : "the " + name;
   }

   private void stage(Snap state) {
      this.s.backdrop(state.stage, 0.25F);
      Catalog.Stage stage = this.s.catalog.stage(state.stage);
      Paint.rect(-100.0F, 60.0F, 840.0F, 64.0F, Paint.alpha(-16448764, 0.8F * this.in(0L)));
      Paint.fade = this.in(200L);
      Paint.center("Prestige " + state.prestige, 320.0F, 68.0F, 1.33F, -15814);
      Paint.center(stage.name, 320.0F, 84.0F, 3.0F, -728132);
      Paint.center(stage.text, 320.0F, 132.0F, 1.0F, -728132);
      Paint.center(
         "Here "
            + (stage.nights == 1 ? "every Night earns" : "it takes " + stage.nights + " Nights to earn")
            + " an Eye. Fill the altar again for Prestige "
            + (state.prestige + 1)
            + ".",
         320.0F,
         146.0F,
         1.0F,
         -7345976
      );
      Paint.fade = this.in(700L);
      Catalog.Ticket ticket = this.s.catalog.ticket(stage.ticket);
      if (ticket != null && ticket.from != state.stage) {
         ticket = null;
      }

      Catalog.Weapon weapon = this.s.catalog.weapon(stage.toy);
      Catalog.Pet pet = this.s.catalog.pet(stage.toy);
      Catalog.Talisman talisman = weapon == null && pet == null ? this.s.catalog.talisman(stage.toy) : null;
      Catalog.Ticket second = this.s.catalog.ticket(stage.toy);
      int count = 1 + (ticket == null ? 0 : 1) + (weapon == null && pet == null && talisman == null && second == null ? 0 : 1);
      this.rows = 320 - count * 99 + 5;
      this.row(0, null, "New rule", stage.rule);
      if (ticket != null) {
         this.row(1, "ticket/" + ticket.id + "_small", ticket.name, ticket.text);
      }

      if (second != null) {
         this.row(count - 1, "ticket/" + second.id + "_small", second.name, second.text);
      }

      if (weapon != null) {
         this.row(count - 1, "icon/" + weapon.id, weapon.name, weapon.text);
      }

      if (pet != null) {
         this.row(
            count - 1,
            "icon/pet_" + pet.id.toLowerCase(Locale.ROOT),
            pet.name + " pet",
            pet.id.equals("WOLF")
               ? "Every pull gives him XP. You can swap him for the Sheep under Loadout."
               : this.s.petText(pet, this.s.book().petLevel(pet.id))
         );
      }

      if (talisman != null) {
         this.row(count - 1, "icon/" + talisman.id, talisman.name, talisman.text);
      }

      Paint.fade = 1.0F;
      this.s.button("Go on", 260.0F, 318.0F, 120, this.in(1000L) >= 1.0F, () -> this.s.send("prestige"));
   }

   private void row(int index, String picture, String title, String text) {
      float x = this.rows + index * 198;
      Paint.nine("ui/panel", 48, 8, x, 168.0F, 188, 130, -1);
      if (picture == null) {
         Paint.icon("gavel", x + 74.0F, 178.0F, 40.0F);
      } else if (picture.startsWith("ticket")) {
         Paint.sprite(picture, x + 94.0F, 198.0F, 44, 30, 1.33F, 1.33F, -0.06F, -1);
      } else {
         Paint.sprite(picture, x + 94.0F, 198.0F, 32, 32, 1.33F, 1.33F, 0.0F, -1);
      }

      Paint.fit(title, x + 94.0F, 226.0F, 172.0F, 1.33F, -15814, 0.5F, true);
      Paint.wrap(text, x + 94.0F, 244.0F, 168.0F, 1.0F, -728132, 0.5F, true);
   }

   private void finale(Snap state) {
      Paint.image("scene/last_room", -100.0F, 0.0F, 840, 360);
      Paint.center(String.valueOf(state.playedMs / 3600000L), 319.0F, 62.0F, 4.0F, Paint.alpha(-15814, this.in(400L)));
      Paint.center("hours", 319.0F, 98.0F, 1.33F, Paint.alpha(-728132, this.in(400L)));
      Paint.rect(-100.0F, 196.0F, 840.0F, 164.0F, Paint.alpha(-16448764, 0.82F * this.in(400L)));
      Paint.fade = this.in(700L);
      Paint.center("The Sunk Cost", 320.0F, 204.0F, 2.67F, -15814);
      Paint.center("Congratulations. You just wasted " + state.playedMs / 3600000L + " hours of your life.", 320.0F, 230.0F, 1.33F, -728132);
      Paint.fade = this.in(1600L);
      Paint.center(
         String.format(Locale.ROOT, "%,d pulls. %,d tickets. %,d falls. One hat.", this.s.book().count("pulls"), state.scratched, state.falls),
         320.0F,
         250.0F,
         1.0F,
         -5203332
      );
      Paint.center("Your biggest win was " + Paint.money(state.biggestWin) + ". None of it was real.", 320.0F, 264.0F, 1.0F, -5203332);
      Paint.center("The hat is on every profile you own. It does nothing.", 320.0F, 278.0F, 1.0F, -5203332);
      Paint.fade = 1.0F;
      this.s.button("Fine", 270.0F, 300.0F, 100, this.in(2600L) >= 1.0F, () -> this.s.send("prestige"));
   }

   private record Cut(Rooms.Kind kind, double a, double b, String text, long life) {
   }

   private static enum Kind {
      PAID,
      NIGHT,
      FELL,
      FLIP,
      LEARN,
      PRESTIGE;
   }
}
