package dev.zenith.hoard;

import com.google.gson.JsonArray;

final class Coach {
   private static final String OFF = "coach_off";
   private final HoardScreen s;
   private boolean told;

   Coach(HoardScreen screen) {
      this.s = screen;
   }

   void table(Snap state) {
      this.told = false;
      if (this.s.unseen("coach_off") && !this.s.unseen("guide")) {
         String var2 = state.phase;
         switch (var2) {
            case "play":
               this.play(state);
               break;
            case "out":
               this.out(state);
               break;
            case "fell":
               this.say(
                  "c_fell",
                  166.0F,
                  212.0F,
                  308.0F,
                  64.0F,
                  226.0F,
                  134.0F,
                  188,
                  "You were short, so you're back at the start of this debt with three new candles. Your Talismans stay on, and you got some Fragments to spend."
               );
         }
      }
   }

   private void play(Snap state) {
      this.say(
         "c_debt", 220.0F, 2.0F, 200.0F, 31.0F, 226.0F, 66.0F, 188, "This is what you owe the dragon. Make this many coins before three candles burn down."
      );
      this.act(
         "c_pull",
         this.s.did("pull") >= 5,
         454.0F,
         70.0F,
         58.0F,
         134.0F,
         300.0F,
         112.0F,
         146,
         "Pull the lever. Click it, or hold Space to keep pulling. Three of the same in a line pays."
      );
      this.say(
         "c_candle",
         4.0F,
         128.0F,
         48.0F,
         171.0F,
         58.0F,
         170.0F,
         150,
         "Every pull burns the candle. One candle is " + this.s.catalog.notches + " pulls. There's no clock, so take your time."
      );
      this.say("c_purse", 164.0F, 278.0F, 312.0F, 36.0F, 226.0F, 218.0F, 188, "What you win goes in your purse. The bar shows how much of the debt you have.");
      if (this.s.did("ticket") == 0 && cheapest(state) <= state.purse) {
         this.act("c_ticket", false, 526.0F, 28.0F, 112.0F, 58.0F, 366.0F, 60.0F, 152, "You can afford a scratch ticket. The price is next to it. Click it.");
      } else if (this.s.did("ticket") > 0) {
         this.act("c_ticket", true, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0, "");
      }

      if (state.fragments > 0) {
         this.say(
            "c_fragment", 574.0F, 2.0F, 64.0F, 24.0F, 448.0F, 34.0F, 160, "These are Dragon Fragments. Tickets drop them, and they buy Talismans in the shop."
         );
      }

      if (this.s.did("weapon") > 0) {
         this.act("c_mana", true, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0, "");
      } else if (this.s.charged(0)) {
         this.act(
            "c_mana",
            false,
            6.0F,
            318.0F,
            36.0F,
            36.0F,
            6.0F,
            238.0F,
            154,
            "Your weapon has enough mana. Press Q. " + this.s.catalog.weapon(state.weapons.getFirst()).text
         );
      }

      if (this.s.did("buy") > 0) {
         this.act("c_shop", true, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0, "");
      } else if (this.s.bargain()) {
         this.act(
            "c_shop",
            false,
            490.0F,
            316.0F,
            72.0F,
            20.0F,
            420.0F,
            244.0F,
            160,
            "You have enough Fragments for a Talisman. It makes your wins bigger. Open the shop."
         );
      }

      if (state.heat >= 3.0) {
         this.say(
            "c_heat",
            0.0F,
            150.0F,
            15.0F,
            116.0F,
            58.0F,
            170.0F,
            150,
            "Wins in a row heat this up. The hotter it is, the more everything pays. A losing pull cools it down."
         );
      }
   }

   private void out(Snap state) {
      if (state.candle >= 2) {
         this.say(
            "c_pay",
            166.0F,
            212.0F,
            308.0F,
            64.0F,
            226.0F,
            140.0F,
            188,
            "That was the last candle, so the debt is due. Purse and bank count together. What's left over goes in the bank for the next one."
         );
      } else {
         this.say(
            "c_bank",
            172.0F,
            245.0F,
            156.0F,
            22.0F,
            166.0F,
            160.0F,
            180,
            "Time for a break. Coins in the bank grow "
               + Paint.number(state.interest * 100.0)
               + "% with every candle and still count for the debt. You can't take them out again, so keep some for tickets."
         );
         this.act("c_light", this.s.did("light") > 0, 332.0F, 246.0F, 134.0F, 22.0F, 306.0F, 176.0F, 160, "When you're done here, light the next candle.");
      }
   }

   private static double cheapest(Snap state) {
      double least = Double.MAX_VALUE;

      for (JsonArray ticket : state.tickets) {
         least = Math.min(least, ticket.get(1).getAsDouble());
      }

      return state.nextFree ? 0.0 : least;
   }

   private void say(String id, float x, float y, float w, float h, float left, float top, int wide, String text) {
      this.note(id, true, x, y, w, h, left, top, wide, text);
   }

   private void act(String id, boolean done, float x, float y, float w, float h, float left, float top, int wide, String text) {
      if (done) {
         if (this.s.unseen(id)) {
            this.s.tip(id);
         }
      } else {
         this.note(id, false, x, y, w, h, left, top, wide, text);
      }
   }

   private void note(String id, boolean button, float x, float y, float w, float h, float left, float top, int wide, String text) {
      if (!this.told && this.s.unseen(id)) {
         this.told = true;
         this.s.glow(x, y, w, h);
         Paint.layer();
         int high = Paint.rows(text, wide - 16, 1.0F) * 10 + (button ? 32 : 24);
         Paint.nine("ui/panel_paper", 48, 8, left, top, wide, high, -1);
         Paint.wrap(text, left + 8.0F, top + 8.0F, wide - 16, 1.0F, -14018032, 0.0F, false);
         float foot = top + high - (button ? 23 : 13);
         boolean skip = this.s.over(left + 6.0F, top + high - 15.0F, 40.0F, 11.0F);
         Paint.text("Skip tips", left + 8.0F, top + high - 13.0F, 0.67F, skip ? -7720928 : -8758724, 0.0F, false);
         this.s.hit(left, top, wide, high, () -> {});
         this.s.hit(left + 6.0F, top + high - 16.0F, 40.0F, 13.0F, () -> this.s.tip("coach_off"));
         if (button) {
            this.s.button("Got it", left + wide - 58.0F, foot, 50, true, () -> {
               Noise.CLICK.play();
               this.s.tip(id);
            });
         }
      }
   }
}
