package dev.zenith.feature.scene;

import dev.zenith.Zenith;
import dev.zenith.core.DropColours;
import dev.zenith.feature.price.PetRarity;
import dev.zenith.core.LootFeed;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.price.PriceMath;
import dev.zenith.feature.price.Tracker;
import dev.zenith.profile.ProfileItems;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.item.MissingItemModel;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3x2fStack;

final class GambleStage {
   static final String NOTHING = "Nothing";
   static final int REVEAL = 700;
   static final int CARD_SWAPS = 7;
   static final int CARD_HOPS = 13;
   private static final float SHUFFLE = 0.3F;
   private static final float PICK = 0.68F;
   private static final float STEP = (float) (Math.PI / 6);
   private static final int WHITE = 16777215;
   private static final int GOLD = 16763210;
   private static final int LAMP_ON = 16771496;
   private static final int LAMP_OFF = 5914146;
   private static final Identifier BLOOM = CoreScene.tex("necron_glow");
   private static final Identifier GLINT = CoreScene.tex("aurum_glint");
   private static final Identifier VORTEX = CoreScene.tex("wheel_vortex");
   private static final Identifier WEDGE = CoreScene.tex("wheel_wedge");
   private static final Identifier SPOKES = CoreScene.tex("wheel_spokes");
   private static final Identifier SHADE = CoreScene.tex("wheel_shade");
   private static final Identifier RIM = CoreScene.tex("wheel_rim");
   private static final Identifier HUB = CoreScene.tex("wheel_hub");
   private static final Identifier POINTER = CoreScene.tex("wheel_pointer");
   private static final Identifier LAMP = CoreScene.tex("scene_lamp");
   private static final Identifier COIN = CoreScene.tex("scene_coin");
   private static final Identifier BODY = CoreScene.tex("slots_body");
   private static final Identifier TRIM = CoreScene.tex("slots_trim");
   private static final Identifier DRUM = CoreScene.tex("slots_drum");
   private static final Identifier DRUM_SHADE = CoreScene.tex("slots_shade");
   private static final Identifier BALL = CoreScene.tex("slots_ball");
   private static final Identifier SOCKET = CoreScene.tex("slots_socket");
   private static final Identifier FRAME = CoreScene.tex("reel_frame");
   private static final Identifier TILE = CoreScene.tex("gamble_tile");
   private static final Identifier MARKER = CoreScene.tex("reel_marker");
   private static final Identifier CARD_BACK = CoreScene.tex("card_back");
   private static final Identifier CARD_FRAME = CoreScene.tex("card_frame");
   private static final Identifier CARD_FACE = CoreScene.tex("card_face");
   private static final Map<String, ItemStack> ICONS = new HashMap<>();
   private static final Map<String, Integer> TINTS = new HashMap<>();
   private final GuiGraphicsExtractor g;
   private final Font font;
   private final GambleStage.Show show;
   private final int width;
   private final int height;
   private final float t;
   private final float spun;
   private final float after;
   private final float out;
   private final float u;
   private final float cx;
   private final float cy;

   private GambleStage(GuiGraphicsExtractor g, GambleStage.Show show, long now) {
      this.font = Minecraft.getInstance().font;
      this.g = g;
      this.show = show;
      this.width = g.guiWidth();
      this.height = g.guiHeight();
      this.t = (float)(now - show.begun);
      this.spun = show.spinning == 0L ? -1.0F : (float)(now - show.spinning);
      this.after = show.landed == 0L ? -1.0F : (float)(now - show.landed);
      this.out = !show.scene && !(this.after < 0.0F) ? 1.0F - CoreScene.seg(this.after, (float)(show.length - 320L), (float)show.length) : 1.0F;
      this.u = this.height / 360.0F * show.size * (0.88F + 0.12F * this.out);
      this.cx = this.width / 2.0F;
      this.cy = this.height / 2.0F;
   }

   static void draw(GuiGraphicsExtractor g, GambleStage.Show show, long now) {
      GambleStage stage = new GambleStage(g, show, now);
      if (stage.t >= 0.0F && stage.out > 0.0F) {
         stage.frame();
      }
   }

   static void forgetLooks() {
      ICONS.clear();
      TINTS.clear();
   }

   static ItemStack icon(String item) {
      return ICONS.computeIfAbsent(item, name -> {
         ItemStack made = name.equals("Nothing") ? new ItemStack(Items.COBWEB) : Tracker.itemFor(name);
         return made != null && !made.isEmpty() ? drawable(made) : new ItemStack(Items.CHEST);
      });
   }

   private static ItemStack drawable(ItemStack made) {
      Identifier model = (Identifier)made.get(DataComponents.ITEM_MODEL);
      if (model != null && Minecraft.getInstance().getModelManager().getItemModel(model) instanceof MissingItemModel) {
         ItemStack plain = made.copy();
         plain.set(DataComponents.ITEM_MODEL, (Identifier)made.getItem().components().get(DataComponents.ITEM_MODEL));
         return plain;
      } else {
         return made;
      }
   }

   static int tint(String item) {
      // A pet that drops in several rarities: the one it was just announced in, not the one the catalog happens to list.
      String dropped = PetRarity.several(item) ? DropColours.of(item) : null;
      return TINTS.computeIfAbsent(dropped == null ? item : item + dropped, key -> {
         String name = item;
         String tier = dropped == null ? ProfileItems.tier(name) : dropped;
         String s0$ = tier == null ? String.valueOf(DropColours.of(name)) : tier.toUpperCase(Locale.ROOT);

         return switch (s0$) {
            case "UNCOMMON", "§a" -> 4973419;
            case "RARE", "§9" -> 5012991;
            case "EPIC", "§5" -> 11554047;
            case "LEGENDARY", "§6" -> 16756782;
            case "MYTHIC", "§d" -> 16736214;
            case "DIVINE", "§b" -> 5237247;
            case "SPECIAL", "VERY_SPECIAL", "§c" -> 16733525;
            default -> 11120322;
         };
      });
   }

   static int rank(String item) {
      return List.of(11120322, 4973419, 5012991, 11554047, 16756782, 16736214, 5237247, 16733525).indexOf(tint(item));
   }

   static boolean calm() {
      return (Boolean)Minecraft.getInstance().options.hideLightningFlash().get();
   }

   private void frame() {
      float in = SceneFx.outCubic(this.t / 350.0F) * this.out;
      CoreScene.dim(this.g, new CoreScene.Stage(this.width, this.height, this.height / 360.0F), 328459, 0.7F * in, 131334, 0.96F * in);
      this.push();
      this.art(BLOOM, 128, 128, 320.0F, 178.0F, 620.0F, 430.0F, 0.0F, this.show.event.accent, 0.32F * in);
      this.art(CoreScene.RAYS, 512, 512, 320.0F, 176.0F, 700.0F, 700.0F, this.t / 9000.0F, SceneFx.lerp(this.show.event.accent, 16777215, 0.25F), 0.6F * in);
      this.art(CoreScene.RAYS, 512, 512, 320.0F, 176.0F, 520.0F, 520.0F, -this.t / 12000.0F, this.show.event.accent, 0.5F * in);
      CoreScene.motes(this.g, this.t, 0, 40, SceneFx.alpha(SceneFx.lerp(this.show.event.accent, 16777215, 0.45F), 0.9F * this.out));
      switch (this.show.style) {
         case WHEEL:
            this.wheel();
            break;
         case SLOTS:
            this.slots();
            break;
         case CARDS:
            this.cards();
            break;
         default:
            this.reel();
      }

      this.hint();
      CoreScene.pop(this.g);
      if (!(this.after < 0.0F) && !this.show.scene) {
         if (this.show.outcome == Gamble.Outcome.BUST) {
            this.bust();
         } else {
            this.showcase();
         }
      }
   }

   private void hint() {
      if (!(this.spun < 0.0F) && !(this.after >= 0.0F)) {
         this.g.nextStratum();
         CoreScene.centered(
            this.g,
            this.font,
            "Hold " + Zenith.GAMBLE_SKIP_KEY.getTranslatedKeyMessage().getString() + " to skip",
            320.0F,
            347.0F,
            0.75F,
            SceneFx.alpha(13222618, 0.7F * CoreScene.seg(this.spun, 200.0F, 600.0F))
         );
      }
   }

   private void banner(float y) {
      float shown = SceneFx.outCubic(CoreScene.seg(this.t, 150.0F, 600.0F));
      float a = shown * this.out;
      String name = this.show.event.title.toUpperCase(Locale.ROOT);
      float half = this.font.width(name) * 1.1F + 10.0F;
      float wide = 90.0F * shown;
      int light = SceneFx.lerp(this.show.event.accent, 16777215, 0.55F);
      this.g.nextStratum();
      this.art(BLOOM, 128, 128, 320.0F, y, half * 3.4F, 74.0F, 0.0F, this.show.event.accent, 0.55F * shown);
      CoreScene.centered(this.g, this.font, name, 320.0F, y - 8.0F, 2.2F, SceneFx.alpha(light, a));

      for (int i = 0; i < 12; i++) {
         int fade = SceneFx.alpha(light, a * (1.0F - i / 12.0F));
         CoreScene.fill(this.g, 320.0F - half - (i + 1) * wide / 12.0F, y, wide / 12.0F, 1.0F, fade);
         CoreScene.fill(this.g, 320.0F + half + i * wide / 12.0F, y, wide / 12.0F, 1.0F, fade);
      }

      CoreScene.diamond(this.g, 320.0F - half, y + 0.5F, 3.4F, SceneFx.alpha(light, a));
      CoreScene.diamond(this.g, 320.0F + half, y + 0.5F, 3.4F, SceneFx.alpha(light, a));
   }

   private void push() {
      this.g.nextStratum();
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(this.cx, this.cy);
      pose.scale(this.u, this.u);
      pose.translate(-320.0F, -180.0F);
   }

   private void art(Identifier id, int tw, int th, float x, float y, float w, float h, float rot, int tint, float a) {
      CoreScene.sprite(this.g, id, tw, th, x, y, w, h, rot, SceneFx.alpha(tint, a * this.out));
   }

   private void lamp(int i, float x, float y, float size) {
      boolean on = this.after < 0.0F
         ? Math.floorMod(i - (int)(this.t / 85.0F), 4) < 2 && this.t > 250.0F
         : (
            this.show.outcome == Gamble.Outcome.BUST
               ? this.after < 260.0F && (int)(this.after / 50.0F) % 2 == 0
               : Math.floorMod(i + (int)(this.after / 110.0F), 2) == 0
         );
      if (on) {
         this.art(BLOOM, 128, 128, x, y, size * 3.4F, size * 3.4F, 0.0F, 16758858, 0.75F);
      }

      this.art(LAMP, 96, 96, x, y, size, size, 0.0F, on ? 16771496 : 5914146, 1.0F);
   }

   private float pulse() {
      return 0.5F + 0.5F * Mth.cos(this.after / 85.0F);
   }

   private void picture(String item, float x, float y, float size, float rot, float squeezeX, float squeezeY) {
      if (!(this.out < 0.6F) && !(squeezeX < 0.04F) && !(squeezeY < 0.04F)) {
         Matrix3x2fStack pose = this.g.pose();
         pose.pushMatrix();
         pose.translate(x, y);
         if (rot != 0.0F) {
            pose.rotate(rot);
         }

         pose.scale(squeezeX, squeezeY);
         CoreScene.item(this.g, icon(item), 0.0F, 0.0F, size, 0.0F);
         pose.popMatrix();
      }
   }

   private void wheel() {
      GambleSpin spin = this.show.spins[0];
      float x = 320.0F;
      float y = 177.0F;
      float turn = this.spun < 0.0F ? 0.0F : (float)(spin.at(this.spun) % 12.0);
      float speed = this.spun < 0.0F ? 0.0F : (float)spin.speed(this.spun);
      float open = SceneFx.outCubic(this.t / 520.0F);
      float grown = SceneFx.outBack(CoreScene.seg(this.t, 120.0F, 640.0F));
      float drift = this.t / 3600.0F + (this.spun < 0.0F ? 0.0F : (float)spin.at(this.spun) * 0.06F);
      this.art(VORTEX, 512, 512, x, y, 660.0F * open, 660.0F * open, drift, 16777215, 0.4F);
      this.art(VORTEX, 512, 512, x, y, 470.0F * open, 470.0F * open, -drift * 1.5F, 13219071, 0.25F);
      this.falling(x, y);
      if (!(grown <= 0.0F)) {
         Matrix3x2fStack pose = this.g.pose();
         pose.pushMatrix();
         pose.translate(x, y);
         pose.scale(grown, grown);
         pose.rotate((1.0F - open) * -2.2F);
         this.g.nextStratum();
         this.art(BLOOM, 128, 128, 0.0F, 0.0F, 390.0F, 390.0F, 0.0F, this.show.event.accent, 0.5F);
         this.art(CoreScene.DISC, 256, 256, 0.0F, 0.0F, 222.0F, 222.0F, 0.0F, 722201, 1.0F);
         boolean landed = this.after >= 0.0F;

         for (int i = 0; i < 12; i++) {
            float shown = this.spun < 0.0F ? 0.0F : SceneFx.outBack(CoreScene.seg(this.spun, i * 30, i * 30 + 260));
            if (!(shown <= 0.0F)) {
               boolean won = landed && i == spin.target();
               int tint = CoreScene.shade(tint(spin.strip().get(i)), i % 2 == 0 ? 0.98F : 0.74F);
               this.wedge((turn - i) * (float) (Math.PI / 6), shown, tint, 1.0F);
               if (won) {
                  this.wedge((turn - i) * (float) (Math.PI / 6), 1.0F, 16777215, 0.2F + 0.45F * this.pulse());
               }
            }
         }

         this.g.nextStratum();

         for (int ix = 0; ix < 12; ix++) {
            float shown = this.spun < 0.0F ? 0.0F : SceneFx.outBack(CoreScene.seg(this.spun, ix * 30 + 60, ix * 30 + 300));
            float angle = (turn - ix) * (float) (Math.PI / 6);
            boolean won = landed && ix == spin.target();
            if (shown > 0.0F) {
               this.picture(
                  spin.strip().get(ix),
                  Mth.sin(angle) * 76.0F,
                  -Mth.cos(angle) * 76.0F,
                  25.0F * shown * (won ? 1.15F + 0.12F * this.pulse() : 1.0F),
                  angle,
                  1.0F,
                  1.0F
               );
            }
         }

         this.g.nextStratum();
         if (landed) {
            for (int ixx = 0; ixx < 12; ixx++) {
               if (ixx != spin.target()) {
                  this.wedge((turn - ixx) * (float) (Math.PI / 6), 1.0F, 0, 0.6F * CoreScene.seg(this.after, 0.0F, 260.0F));
               }
            }
         }

         float laid = this.spun < 0.0F ? 0.0F : CoreScene.seg(this.spun, 120.0F, 420.0F);
         this.art(SPOKES, 1024, 1024, 0.0F, 0.0F, 268.7F, 268.7F, turn * (float) (Math.PI / 6), 16777215, laid);
         this.g.nextStratum();
         if (speed > 0.008F) {
            this.art(CoreScene.RING, 512, 512, 0.0F, 0.0F, 160.0F, 160.0F, 0.0F, 16777215, Math.min(0.35F, speed * 9.0F));
         }

         this.art(SHADE, 512, 512, 0.0F, 0.0F, 219.4F, 219.4F, 0.0F, 16777215, laid);
         this.art(RIM, 1024, 1024, 0.0F, 0.0F, 268.7F, 268.7F, 0.0F, 16777215, 1.0F);
         this.g.nextStratum();

         for (int ixxx = 0; ixxx < 24; ixxx++) {
            this.lamp(ixxx, Mth.cos(ixxx * (float) (Math.PI * 2) / 24.0F) * 118.4F, Mth.sin(ixxx * (float) (Math.PI * 2) / 24.0F) * 118.4F, 6.0F);
         }

         this.g.nextStratum();
         this.art(CoreScene.DISC, 256, 256, 0.0F, 0.0F, 50.0F, 50.0F, 0.0F, 328204, 1.0F);
         this.art(VORTEX, 512, 512, 0.0F, 0.0F, 62.0F, 62.0F, -this.t / 420.0F - turn * 0.5F, 16777215, 1.0F);
         this.art(BLOOM, 128, 128, 0.0F, 0.0F, 38.0F, 38.0F, 0.0F, 15005439, 0.7F + 0.3F * Mth.sin(this.t / 130.0F));
         this.art(HUB, 384, 384, 0.0F, 0.0F, 84.5F, 84.5F, 0.0F, 16777215, 1.0F);
         this.pointer(spin, speed);
         pose.popMatrix();
         float swallow = !(this.after < 0.0F) && !this.show.scene && this.show.outcome != Gamble.Outcome.BUST
            ? CoreScene.seg(this.after, 440.0F, 880.0F)
            : 0.0F;
         if (!(swallow <= 0.0F)) {
            this.g.nextStratum();
            this.art(
               VORTEX,
               512,
               512,
               x,
               y - 20.0F * swallow,
               62.0F + 330.0F * SceneFx.outCubic(swallow),
               62.0F + 330.0F * SceneFx.outCubic(swallow),
               -this.t / 300.0F,
               16777215,
               Math.min(1.0F, swallow * 2.0F)
            );
            this.art(BLOOM, 128, 128, x, y - 20.0F * swallow, 300.0F * swallow, 300.0F * swallow, 0.0F, 14271743, swallow);
         }
      }
   }

   private void wedge(float angle, float size, int tint, float a) {
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.rotate(angle);
      pose.scale(size * 0.2612F, size * 0.2612F);
      CoreScene.blit(this.g, WEDGE, -114, -422, 228, 424, 228, 424, SceneFx.alpha(tint, a * this.out));
      pose.popMatrix();
   }

   private void pointer(GambleSpin spin, float speed) {
      float bend = 0.0F;
      if (this.spun >= 0.0F) {
         double at = spin.at(this.spun) + 0.5;
         float gone = (float)(at - Math.floor(at));
         float since = speed <= 0.0F ? 0.0F : gone / speed;
         bend = -0.5F * CoreScene.seg(gone, 0.74F, 1.0F) + (speed <= 0.0F ? 0.0F : 0.3F * (float)Math.exp(-since / 70.0F) * Mth.cos(since / 17.0F));
         if (speed > 0.012F) {
            bend = -0.34F + 0.1F * Mth.sin(this.t / 9.0F);
         }
      }

      this.g.nextStratum();
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(0.0F, -130.0F);
      pose.rotate(bend);
      pose.scale(0.19F, 0.19F);
      CoreScene.blit(this.g, POINTER, -100, -88, 200, 272, 200, 272, SceneFx.alpha(16777215, this.out));
      pose.popMatrix();
      if (this.after >= 0.0F && this.show.outcome != Gamble.Outcome.BUST) {
         this.art(GLINT, 192, 192, 0.0F, -130.0F, 60.0F + 30.0F * this.pulse(), 60.0F + 30.0F * this.pulse(), 0.0F, 12580095, 1.0F);
      }
   }

   private void falling(float x, float y) {
      for (int i = 0; i < 54; i++) {
         if (i % 18 == 0) {
            this.g.nextStratum();
         }

         float life = (this.t / (1500.0F + CoreScene.rnd(i, 3) * 1100.0F) + CoreScene.rnd(i, 4)) % 1.0F;
         float far = (1.0F - life * life) * 330.0F + 40.0F;
         float angle = CoreScene.rnd(i, 5) * (float) (Math.PI * 2) + life * 2.4F;
         float size = 2.0F + CoreScene.rnd(i, 6) * 3.4F;
         this.art(
            CoreScene.GLOW,
            64,
            64,
            x + Mth.cos(angle) * far,
            y + Mth.sin(angle) * far * 0.72F,
            size,
            size,
            0.0F,
            i % 3 == 0 ? 10217727 : 14264575,
            Mth.sin(life * (float) Math.PI)
         );
      }
   }

   private void slots() {
      float rise = SceneFx.outBack(CoreScene.seg(this.t, 0.0F, 520.0F));
      float kick = this.spun < 0.0F ? 0.0F : 3.0F * impact(this.spun, 180.0F);

      for (GambleSpin spin : this.show.spins) {
         if (this.spun >= 0.0F) {
            kick += 2.4F * impact(this.spun - (float)spin.millis(), 160.0F);
         }
      }

      float left = 155.0F;
      float top = 32.0F + (1.0F - rise) * 330.0F + kick;
      this.art(BLOOM, 128, 128, 320.0F, top + 140.0F, 520.0F, 420.0F, 0.0F, this.show.event.accent, 0.5F);

      for (int i = 0; i < this.show.spins.length; i++) {
         this.drum(i, left + 84.0F + 81 * i, top + 143.0F);
      }

      this.g.nextStratum();
      this.art(BODY, 1024, 896, 320.0F, top + 144.4F, 330.0F, 288.8F, 0.0F, SceneFx.lerp(this.show.event.accent, 1706526, 0.3F), 1.0F);
      this.art(TRIM, 1024, 896, 320.0F, top + 144.4F, 330.0F, 288.8F, 0.0F, 16777215, 1.0F);
      this.payline(left, top + 143.0F);
      this.g.nextStratum();

      for (int i = 0; i < 13; i++) {
         float angle = (float)Math.toRadians(202.0 + i * 11.33);
         this.lamp(i, left + 165.0F + Mth.cos(angle) * 105.0F, top + 64.0F + Mth.sin(angle) * 55.0F, 7.5F);
      }

      for (int i = 0; i < 8; i++) {
         this.lamp(20 - i, left + 27.0F, top + 80.0F + i * 21, 7.5F);
         this.lamp(13 + i, left + 303.0F, top + 80.0F + i * 21, 7.5F);
      }

      this.g.nextStratum();
      String sign = this.after < 0.0F
         ? this.show.event.title.toUpperCase(Locale.ROOT)
         : (this.show.outcome == Gamble.Outcome.JACKPOT ? "JACKPOT!" : (this.show.outcome == Gamble.Outcome.WIN ? "WINNER!" : "NO LUCK"));
      boolean lit = this.after < 0.0F
         ? this.t > 300.0F && (this.t > 520.0F || (int)(this.t / 40.0F) % 2 == 0)
         : this.show.outcome == Gamble.Outcome.BUST || (int)(this.after / 130.0F) % 2 == 0;
      CoreScene.centered(
         this.g, this.font, sign, left + 165.0F, top + 37.0F, Math.min(1.5F, 118.0F / this.font.width(sign)), SceneFx.alpha(lit ? 16771496 : 8018476, this.out)
      );
      List<String> prizes = this.show.others;
      float gap = Math.min(24.0F, 234.0F / Math.max(1, prizes.size()));

      for (int i = 0; i < prizes.size(); i++) {
         this.art(
            BLOOM,
            128,
            128,
            left + 165.0F + (i - (prizes.size() - 1) / 2.0F) * gap,
            top + 229.0F,
            34.0F,
            34.0F,
            0.0F,
            SceneFx.lerp(tint(prizes.get(i)), 16777215, 0.3F),
            0.95F
         );
      }

      this.g.nextStratum();

      for (int i = 0; i < prizes.size(); i++) {
         this.picture(prizes.get(i), left + 165.0F + (i - (prizes.size() - 1) / 2.0F) * gap, top + 229.0F, Math.min(18.0F, gap - 2.0F), 0.0F, 1.0F, 1.0F);
      }

      this.lever(left + 330.0F, top + 158.0F);
   }

   private static float impact(float since, float fade) {
      return !(since < 0.0F) && !(since > fade * 5.0F) ? (float)Math.exp(-since / fade) * Mth.sin(since / 22.0F) : 0.0F;
   }

   private void drum(int reel, float x, float y) {
      GambleSpin spin = this.show.spins[reel];
      float stopped = this.spun < 0.0F ? -1.0F : this.spun - (float)spin.millis();
      float speed = !(this.spun < 0.0F) && !(stopped >= 0.0F) ? (float)spin.speed(this.spun) : 0.0F;
      double at = (this.spun < 0.0F ? 0.0 : spin.at(this.spun)) + (stopped >= 0.0F ? 0.2 * Math.exp(-stopped / 95.0F) * Math.sin(stopped / 32.0F) : 0.0);
      this.g.nextStratum();
      this.art(DRUM, 256, 384, x, y, 78.0F, 120.0F, 0.0F, 16777215, 1.0F);

      for (int i = (int)at - 2; i < Math.min((double)spin.strip().size(), at + 3.0); i++) {
         float angle = (float)(at - i) * 0.593F;
         float squeeze = Mth.cos(angle);
         float edge = angle + 0.2965F;
         if (Math.abs(edge) < 1.35F) {
            CoreScene.fill(this.g, x - 37.0F, y + Mth.sin(edge) * 66.8F - 0.6F, 74.0F, 1.2F * Mth.cos(edge), SceneFx.alpha(11901554, 0.75F * this.out));
         }

         if (!(squeeze < 0.12F)) {
            float at0 = y + Mth.sin(angle) * 66.8F;
            String item = spin.strip().get(i < 0 ? i + 20 : i);
            this.art(BLOOM, 128, 128, x, at0, 58.0F, 58.0F * squeeze, 0.0F, tint(item), 0.75F);
            this.picture(item, x, at0, 30.0F, 0.0F, 1.0F, squeeze);
         }
      }

      this.g.nextStratum();
      if (speed > 0.004F) {
         for (int i = 0; i < 7; i++) {
            float at0 = (CoreScene.rnd(i, 7) + this.t * (0.004F + CoreScene.rnd(i, 8) * 0.003F)) % 1.0F;
            this.art(
               CoreScene.GLOW,
               64,
               64,
               x + (CoreScene.rnd(i, 9) - 0.5F) * 60.0F,
               y - 60.0F + at0 * 120.0F,
               3.0F,
               70.0F,
               0.0F,
               16777215,
               Math.min(0.6F, speed * 36.0F)
            );
         }
      }

      this.art(DRUM_SHADE, 256, 384, x, y, 78.0F, 120.0F, 0.0F, 16777215, 1.0F);
   }

   private void payline(float left, float y) {
      this.g.nextStratum();
      float ready = 0.6F + 0.4F * Mth.sin(this.t / 160.0F);

      for (float x : new float[]{left + 36.5F, left + 293.5F}) {
         this.art(BLOOM, 128, 128, x, y, 30.0F, 30.0F, 0.0F, 16726606, 0.8F * ready);
         CoreScene.diamond(this.g, x, y, 6.5F, SceneFx.alpha(16769696, this.out));
         CoreScene.diamond(this.g, x, y, 4.6F, SceneFx.alpha(15212602, this.out));
      }

      String result = this.show.best == null ? "Nothing" : this.show.best.drop().item();
      int same = 0;

      for (GambleSpin spin : this.show.spins) {
         if (this.spun >= (float)spin.millis() && spin.result().equals(result)) {
            same++;
         }
      }

      for (int i = 0; i < this.show.spins.length; i++) {
         float stopped = this.spun - (float)this.show.spins[i].millis();
         if (!(this.spun < 0.0F) && !(stopped < 0.0F)) {
            float x = left + 84.0F + 81 * i;
            boolean pays = this.after >= 0.0F && this.show.outcome != Gamble.Outcome.BUST && this.show.spins[i].result().equals(result);
            float a = pays ? 0.55F + 0.45F * this.pulse() : (1.0F - CoreScene.seg(stopped, 0.0F, 420.0F)) * 0.8F;
            if (!(a <= 0.0F)) {
               int colour = pays ? 16763210 : 16777215;
               this.art(BLOOM, 128, 128, x, y, 104.0F, 66.0F, 0.0F, colour, 0.55F * a);
               CoreScene.outline(this.g, x - 37.0F, y - 20.0F, 74.0F, 40.0F, SceneFx.alpha(colour, a * this.out));
               CoreScene.outline(this.g, x - 36.0F, y - 19.0F, 72.0F, 38.0F, SceneFx.alpha(colour, 0.6F * a * this.out));
            }
         }
      }

      if (this.after < 0.0F && same == 2 && this.spun >= (float)this.show.spins[1].millis()) {
         this.art(BLOOM, 128, 128, left + 246.0F, y, 120.0F, 190.0F, 0.0F, 16763210, 0.35F + 0.25F * Mth.sin(this.t / 60.0F));
      }
   }

   private void lever(float x, float y) {
      float pull = this.spun < 0.0F
         ? CoreScene.seg(this.t, 470.0F, 600.0F)
         : (this.spun < 90.0F ? 1.0F : 1.0F - SceneFx.outBack(CoreScene.seg(this.spun, 90.0F, 520.0F)));
      float reach = Mth.cos(pull * 2.5F) * 66.0F;
      float size = 23.0F + 5.0F * Mth.sin(Math.clamp(pull, 0.0F, 1.0F) * (float) Math.PI);
      this.g.nextStratum();
      this.art(SOCKET, 96, 160, x, y, 31.0F, 51.6F, 0.0F, 16777215, 1.0F);
      float from = reach > 0.0F ? y - 4.0F : y + 4.0F;
      CoreScene.fill(this.g, x - 3.2F, Math.min(from, y - reach), 6.4F, Math.abs(from - y + reach), SceneFx.alpha(8012560, this.out));
      CoreScene.fill(this.g, x - 2.2F, Math.min(from, y - reach), 3.6F, Math.abs(from - y + reach), SceneFx.alpha(15314490, this.out));
      CoreScene.fill(this.g, x - 1.4F, Math.min(from, y - reach), 1.2F, Math.abs(from - y + reach), SceneFx.alpha(16773304, this.out));
      this.g.nextStratum();
      this.art(BALL, 128, 128, x, y - reach, size * 1.36F, size * 1.36F, 0.0F, 16777215, 1.0F);
   }

   private void reel() {
      GambleSpin spin = this.show.spins[0];
      float rise = SceneFx.outBack(CoreScene.seg(this.t, 0.0F, 480.0F));
      float y = 188.0F;
      float k = 0.3382353F;
      float settle = this.after < 0.0F ? 0.0F : SceneFx.outCubic(this.after / 260.0F);
      double at = this.spun < 0.0F ? 0.0 : spin.at(this.spun);
      if (this.after >= 0.0F) {
         at += (spin.target() - at) * settle;
      }

      float speed = !(this.spun < 0.0F) && !(this.after >= 0.0F) ? (float)spin.speed(this.spun) : 0.0F;
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(320.0F, y);
      pose.scale(1.2F * Math.min(1.0F, 0.4F + 0.6F * rise), 1.2F * Math.max(0.02F, rise));
      this.art(BLOOM, 128, 128, 0.0F, 0.0F, 640.0F, 260.0F, 0.0F, this.show.event.accent, 0.5F);
      CoreScene.fill(this.g, -214.0F, -43.0F, 428.0F, 86.0F, SceneFx.alpha(459535, this.out));

      for (int i = (int)at - 5; i < Math.min((double)spin.strip().size(), at + 6.0); i++) {
         float angle = (float)(i - at) * 0.2705F;
         float squeeze = Mth.cos(angle);
         float x = Mth.sin(angle) * 222.0F;
         if (!(Math.abs(angle) > 1.45F) && !(Math.abs(x) - 30.0F * squeeze > 212.0F)) {
            boolean won = this.after >= 0.0F && i == spin.target();
            float big = won ? 1.0F + 0.1F * settle : 1.0F;
            float dark = this.after >= 0.0F && !won ? Math.max(1.0F - squeeze, 0.66F * settle) : (1.0F - squeeze) * 0.9F;
            String item = spin.strip().get(i < 0 ? i + 20 : i);
            if (i % 3 == 0 || won) {
               this.g.nextStratum();
            }

            if (won) {
               this.art(BLOOM, 128, 128, x, 0.0F, 120.0F, 130.0F, 0.0F, tint(item), 0.6F + 0.4F * this.pulse());
            }

            this.art(TILE, 192, 256, x, 0.0F, 60.0F * squeeze * big, 80.0F * big, 0.0F, tint(item), 1.0F);
            this.picture(item, x, -3.0F, 36.0F * big, 0.0F, squeeze, 1.0F);
            if (dark > 0.02F && !won) {
               this.g.nextStratum();
               this.art(TILE, 192, 256, x, 0.0F, 60.0F * squeeze, 80.0F, 0.0F, 0, dark);
            }
         }
      }

      this.g.nextStratum();
      if (speed > 0.004F) {
         for (int ix = 0; ix < 12; ix++) {
            this.art(
               CoreScene.GLOW,
               64,
               64,
               ((CoreScene.rnd(ix, 7) - this.t * (0.0011F + CoreScene.rnd(ix, 8) * 9.0E-4F)) % 1.0F + 1.0F) % 1.0F * 420.0F - 210.0F,
               (CoreScene.rnd(ix, 9) - 0.5F) * 76.0F,
               120.0F,
               2.6F,
               0.0F,
               16777215,
               Math.min(0.5F, speed * 26.0F)
            );
         }
      }

      this.art(CoreScene.GLOW, 64, 64, 0.0F, 0.0F, 5.0F, 104.0F, 0.0F, this.after >= 0.0F ? 16763210 : 16777215, 0.55F + 0.2F * Mth.sin(this.t / 120.0F));
      this.art(FRAME, 1360, 400, 0.0F, 0.0F, 460.0F, 135.3F, 0.0F, 16777215, 1.0F);
      this.g.nextStratum();

      for (int ix = 0; ix < 26; ix++) {
         float x = (60.0F + ix * 1240 / 25.0F - 680.0F) * k;
         this.lamp(ix, x, -155.0F * k, 5.4F);
         this.lamp(25 - ix, x, 155.0F * k, 5.4F);
      }

      this.g.nextStratum();
      float nudge = speed > 0.001F ? Mth.sin((float)(at * (float) (Math.PI * 2))) * 0.12F : 0.0F;
      this.art(MARKER, 160, 176, 0.0F, -58.0F, 40.0F, 44.0F, nudge, 16777215, 1.0F);
      this.art(MARKER, 160, 176, 0.0F, 58.0F, 40.0F, 44.0F, (float) Math.PI + nudge, 16777215, 1.0F);
      pose.popMatrix();
      this.banner(78.0F);
   }

   private static int slot(GambleSpin spin, int card, int swaps) {
      int at = card;

      for (int i = 0; i < swaps; i++) {
         int a = (int)(CoreScene.rnd(i, (int)spin.landing()) * 5.0F);
         int b = (a + 1 + (int)(CoreScene.rnd(i, (int)spin.landing() + 1) * 4.0F)) % 5;
         at = at == a ? b : (at == b ? a : at);
      }

      return at;
   }

   static int hop(GambleSpin spin, float x) {
      return x < 0.68F ? -1 : Math.min(12, (int)(Math.pow(CoreScene.seg(x, 0.68F, 0.97F), 0.62) * 13.0));
   }

   static int swap(float x) {
      return x < 0.3F ? 0 : Math.min(7, 1 + (int)(CoreScene.seg(x, 0.3F, 0.64F) * 7.0F));
   }

   private void cards() {
      GambleSpin spin = this.show.spins[0];
      float x = this.spun < 0.0F ? 0.0F : Math.min(1.0F, this.spun / (float)spin.millis());
      float y = 0.0F;
      float moving = CoreScene.seg(x, 0.3F, 0.64F) * 7.0F;
      int done = Math.min(7, (int)moving);
      int hop = hop(spin, x);
      int chosen = slot(spin, spin.target(), 7);
      int lit = this.after >= 0.0F ? chosen : (hop < 0 ? -1 : (hop == 12 ? chosen : (chosen + 2 * (12 - hop)) % 5));
      float laid = SceneFx.outCubic(this.t / 450.0F);
      this.art(CoreScene.DISC, 256, 256, 320.0F, 268.0F, 620.0F * laid, 118.0F * laid, 0.0F, SceneFx.lerp(this.show.event.accent, 525327, 0.72F), 0.95F);
      this.art(BLOOM, 128, 128, 320.0F, 262.0F, 520.0F * laid, 96.0F * laid, 0.0F, this.show.event.accent, 0.6F);
      this.art(CoreScene.RING, 512, 512, 320.0F, 268.0F, 634.0F * laid, 121.0F * laid, 0.0F, 16763210, 0.9F);
      this.art(CoreScene.RING, 512, 512, 320.0F, 268.0F, 600.0F * laid, 113.0F * laid, 0.0F, 16763210, 0.45F);
      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(320.0F, 196.0F);
      pose.scale(1.24F, 1.24F);
      pose.translate(-320.0F, 0.0F);

      for (int layer = 0; layer < 2; layer++) {
         for (int card = 0; card < 5; card++) {
            boolean mine = card == spin.target();
            float deal = SceneFx.outCubic(CoreScene.seg(this.t, card * 70, card * 70 + 380));
            float from = slot(spin, card, done);
            float to = done < 7 ? slot(spin, card, done + 1) : from;
            float swing = moving - done;
            if ((from != to || this.after >= 0.0F && mine) == (layer == 1)) {
               float ease = swing * swing * (3.0F - 2.0F * swing);
               float place = Mth.lerp(ease, from, to);
               float arc = Mth.sin(swing * (float) Math.PI) * (to > from ? 1 : -1) * (from == to ? 0 : 1);
               float at = 320.0F + (place - 2.0F) * 78.0F * deal;
               float lift = arc * 26.0F + (1.0F - deal) * -190.0F;
               float facing = x < 0.2F ? (this.spun < 0.0F ? 0.0F : CoreScene.seg(this.spun, 40.0F, 260.0F)) : 1.0F - CoreScene.seg(x, 0.2F, 0.27F);
               if (this.after >= 0.0F) {
                  facing = mine ? SceneFx.outCubic(CoreScene.seg(this.after, 0.0F, 300.0F)) : CoreScene.seg(this.after, 420.0F, 680.0F);
               }

               boolean spot = Math.round(place) == lit && x >= 0.68F;
               if (spot) {
                  lift -= this.after >= 0.0F ? 12.0F : 7.0F;
               }

               this.card(
                  spin.strip().get(card),
                  at,
                  y + lift + Mth.sin(this.t / 520.0F + card) * 1.6F,
                  facing,
                  (1.0F - deal) * -1.4F,
                  spot,
                  this.after >= 0.0F && !mine
               );
            }
         }
      }

      pose.popMatrix();
      this.banner(78.0F);
   }

   private void card(String item, float x, float y, float facing, float rot, boolean spot, boolean dull) {
      this.g.nextStratum();
      float wide = Math.abs(Mth.cos(facing * (float) Math.PI));
      float high = 1.0F + 0.06F * Mth.sin(facing * (float) Math.PI);
      int tint = tint(item);
      this.art(CoreScene.GLOW, 64, 64, x, y + 52.0F, 70.0F, 14.0F, 0.0F, 0, 0.8F);
      if (spot) {
         this.art(BLOOM, 128, 128, x, y, 150.0F, 170.0F, 0.0F, facing > 0.5F ? tint : 16763210, 0.75F + 0.25F * Mth.sin(this.t / 70.0F));
      }

      Matrix3x2fStack pose = this.g.pose();
      pose.pushMatrix();
      pose.translate(x, y);
      if (rot != 0.0F) {
         pose.rotate(rot);
      }

      pose.scale(Math.max(0.03F, wide), high);
      if (facing > 0.5F) {
         this.art(CARD_FRAME, 256, 360, 0.0F, 0.0F, 66.0F, 92.8F, 0.0F, 16777215, 1.0F);
         this.art(CARD_FACE, 256, 360, 0.0F, 0.0F, 66.0F, 92.8F, 0.0F, tint, 1.0F);
         this.picture(item, 0.0F, -5.0F, 36.0F, 0.0F, 1.0F, 1.0F);
         if (dull) {
            this.g.nextStratum();
            CoreScene.fill(this.g, -29.0F, -42.5F, 58.0F, 85.0F, SceneFx.alpha(0, 0.5F * this.out));
         }
      } else {
         this.art(CARD_BACK, 256, 360, 0.0F, 0.0F, 66.0F, 92.8F, 0.0F, spot ? 16777215 : 14209770, 1.0F);
      }

      pose.popMatrix();
   }

   private void veil(float a) {
      this.g.nextStratum();
      this.g.fill(0, 0, this.width, this.height, SceneFx.alpha(196872, a * this.out));
   }

   private void bust() {
      float k = SceneFx.outCubic(CoreScene.seg(this.after, 420.0F, 720.0F));
      if (!(k <= 0.0F)) {
         this.veil(0.82F * k);
         this.push();
         float y = 150.0F + (1.0F - k) * 8.0F;
         String name = this.show.best == null ? "Nothing this time" : counted(this.show.best);
         if (this.out > 0.6F && this.show.best != null) {
            CoreScene.item(this.g, icon(this.show.best.drop().item()), 320.0F, y - 8.0F, 44.0F * k, 0.0F);
         }

         this.g.nextStratum();
         CoreScene.centered(this.g, this.font, name, 320.0F, y + 26.0F, 1.7F, SceneFx.alpha(14013406, k * this.out));
         String under = this.worthLine();
         if (!under.isEmpty()) {
            CoreScene.centered(this.g, this.font, under, 320.0F, y + 45.0F, 1.0F, SceneFx.alpha(10262700, k * this.out));
         }

         CoreScene.pop(this.g);
      }
   }

   private static String counted(LootFeed.Loot loot) {
      return (loot.drop().count() > 1 ? String.format(Locale.ROOT, "%,d× ", loot.drop().count()) : "") + loot.drop().item();
   }

   private String worthLine() {
      double worth = this.show.loot.stream().mapToDouble(Gamble::worth).sum();
      return (worth > 0.0 ? PriceMath.coins(worth) + " coins" : "")
         + (this.show.loot.size() > 1 ? (worth > 0.0 ? " with " : "with ") + (this.show.loot.size() - 1) + " more" : "");
   }

   private void showcase() {
      float k = CoreScene.seg(this.after, 540.0F, 820.0F);
      float since = this.after - 700.0F;
      boolean jackpot = this.show.outcome == Gamble.Outcome.JACKPOT;
      if (!(k <= 0.0F)) {
         String item = this.show.best.drop().item();
         int tint = tint(item);
         int light = SceneFx.lerp(tint, 16777215, 0.62F);
         this.veil(0.88F * k);
         if (!(since < 0.0F)) {
            this.push();
            float shine = SceneFx.outCubic(since / 420.0F);
            this.art(CoreScene.RAYS, 512, 512, 320.0F, 158.0F, 560.0F * shine, 560.0F * shine, this.after / 5200.0F, tint, 0.7F);
            this.art(CoreScene.RAYS, 512, 512, 320.0F, 158.0F, 430.0F * shine, 430.0F * shine, -this.after / 7400.0F, light, 0.45F);
            this.art(BLOOM, 128, 128, 320.0F, 158.0F, 330.0F, 330.0F, 0.0F, tint, 0.85F - 0.3F * CoreScene.seg(since, 0.0F, 700.0F));
            this.art(BLOOM, 128, 128, 320.0F, 158.0F, 150.0F, 150.0F, 0.0F, light, 0.8F - 0.35F * CoreScene.seg(since, 0.0F, 600.0F));

            for (int i = 0; i < (jackpot ? 3 : 2); i++) {
               float wave = CoreScene.seg(since, i * 170, i * 170 + 760);
               if (wave > 0.0F && wave < 1.0F) {
                  this.art(
                     CoreScene.RING,
                     512,
                     512,
                     320.0F,
                     158.0F,
                     60.0F + 560.0F * SceneFx.outCubic(wave),
                     60.0F + 560.0F * SceneFx.outCubic(wave),
                     0.0F,
                     i == 1 ? 16777215 : light,
                     1.0F - wave
                  );
               }
            }

            this.coins(since, jackpot ? 70 : 30, false);
            CoreScene.pop(this.g);
            float grow = SceneFx.outBack(CoreScene.seg(since, 0.0F, 380.0F));
            float spin = (1.0F - SceneFx.outCubic(CoreScene.seg(since, 0.0F, 1000.0F))) * (float) (Math.PI * 2) * 2.0F;
            this.g.nextStratum();
            SceneItem.draw(
               this.g,
               icon(item),
               this.cx,
               this.cy + (-22.0F + Mth.sin(this.after / 420.0F) * 2.0F) * this.u,
               74.0F * this.u * grow * (0.3F + 0.7F * this.out),
               spin + Mth.sin(this.after / 1100.0F) * 0.28F,
               0.16F,
               0.0F
            );
            this.push();
            this.coins(since, jackpot ? 70 : 30, true);

            for (int ix = 0; ix < 9; ix++) {
               float twinkle = Mth.sin(this.after / 210.0F + ix * 2.3F);
               float angle = ix / 9.0F * (float) (Math.PI * 2) + this.after / 4200.0F;
               if (twinkle > 0.0F) {
                  this.art(
                     GLINT,
                     192,
                     192,
                     320.0F + Mth.cos(angle) * (84.0F + 18.0F * CoreScene.rnd(ix, 3)),
                     158.0F + Mth.sin(angle) * (62.0F + 14.0F * CoreScene.rnd(ix, 4)),
                     34.0F * twinkle,
                     34.0F * twinkle,
                     0.0F,
                     light,
                     twinkle
                  );
               }
            }

            String tier = this.show.best.tier();
            String heading = !tier.isEmpty() && !tier.equals("NONE") ? DropScene.heading(tier) : (jackpot ? "JACKPOT" : "WINNER");
            String from = this.show.event == GambleEvent.WORMHOLE
               ? (this.show.opened > 1 ? this.show.opened + " Wormhole Cores" : "Wormhole Core")
               : this.show.event.title;
            CoreScene.title(this.g, this.font, this.after, 880, counted(this.show.best), heading, from, light, tint, this.out);
            this.haul(since);
            double worth = Gamble.worth(this.show.best);
            if (worth > 0.0 && DropAlerts.priceShown()) {
               float shown = CoreScene.seg(since, 260.0F, 560.0F);
               Matrix3x2fStack pose = this.g.pose();
               this.g.nextStratum();
               pose.pushMatrix();
               pose.translate(320.0F, 62.0F);
               pose.scale(3.75F - 0.75F * SceneFx.outCubic(shown), 3.75F - 0.75F * SceneFx.outCubic(shown));
               if (shown > 0.02F) {
                  DropRewardText.PRICE.draw(this.g, this.font, "[+" + PriceMath.coins(worth) + " Coins]", shown * this.out);
               }

               pose.popMatrix();
            }

            CoreScene.pop(this.g);
            float flash = (1.0F - CoreScene.seg(since, 0.0F, 230.0F)) * (calm() ? 0.0F : (jackpot ? 0.8F : 0.5F));
            if (!(flash <= 0.0F)) {
               this.g.nextStratum();
               this.g.fill(0, 0, this.width, this.height, SceneFx.alpha(light, flash));
            }
         }
      }
   }

   private void haul(float since) {
      List<LootFeed.Loot> rest = this.show
         .loot
         .stream()
         .filter(l -> l != this.show.best)
         .sorted((a, b) -> Double.compare(Gamble.worth(b), Gamble.worth(a)))
         .limit(12L)
         .toList();
      if (!rest.isEmpty()) {
         this.g.nextStratum();
         float shown = SceneFx.outCubic(CoreScene.seg(since, 620.0F, 900.0F)) * this.out;
         float gap = 27.0F;
         float half = rest.size() * gap / 2.0F + 5.0F;
         CoreScene.fill(this.g, 320.0F - half * shown, 321.0F, half * 2.0F * shown, 25.0F, SceneFx.alpha(722710, 0.72F * shown));
         CoreScene.fill(this.g, 320.0F - half * shown, 321.0F, half * 2.0F * shown, 0.8F, SceneFx.alpha(this.show.event.accent, 0.9F * shown));
         CoreScene.fill(this.g, 320.0F - half * shown, 345.2F, half * 2.0F * shown, 0.8F, SceneFx.alpha(this.show.event.accent, 0.9F * shown));

         for (int i = 0; i < rest.size(); i++) {
            float pop = SceneFx.outBack(CoreScene.seg(since, 760 + i * 55, 960 + i * 55));
            float x = 320.0F + (i - (rest.size() - 1) / 2.0F) * gap;
            if (!(pop <= 0.0F)) {
               this.picture(rest.get(i).drop().item(), x, 333.0F, 18.0F * pop, 0.0F, 1.0F, 1.0F);
               if (rest.get(i).drop().count() >= 2) {
                  this.g.nextStratum();
                  String count = String.valueOf(rest.get(i).drop().count());
                  Matrix3x2fStack pose = this.g.pose();
                  pose.pushMatrix();
                  pose.translate(x + 11.0F, 336.0F);
                  pose.scale(0.8F, 0.8F);
                  this.g.text(this.font, count, -this.font.width(count), 0, SceneFx.alpha(16777215, pop * this.out));
                  pose.popMatrix();
               }
            }
         }
      }
   }

   private void coins(float since, int count, boolean near) {
      for (int i = near ? 1 : 0; i < count; i += 2) {
         if (i % 16 < 2) {
            this.g.nextStratum();
         }

         float life = since - CoreScene.rnd(i, 11) * 380.0F;
         float angle = (float) (-Math.PI / 2) + (CoreScene.rnd(i, 12) - 0.5F) * 2.5F;
         float push = 0.16F + CoreScene.rnd(i, 13) * 0.3F;
         if (!(life <= 0.0F)) {
            float x = 320.0F + Mth.cos(angle) * push * life * 0.9F;
            float y = 158.0F + Mth.sin(angle) * push * life + 3.4E-4F * life * life;
            if (!(y > 390.0F)) {
               float size = (near ? 17 : 11) + CoreScene.rnd(i, 14) * 6.0F;
               float face = Mth.cos(life / (70.0F + CoreScene.rnd(i, 15) * 60.0F) + i);
               this.art(
                  COIN,
                  96,
                  96,
                  x,
                  y,
                  Math.max(1.4F, size * Math.abs(face)),
                  size,
                  (CoreScene.rnd(i, 16) - 0.5F) * 0.8F,
                  face > 0.0F ? 16777215 : 14198880,
                  1.0F
               );
            }
         }
      }
   }

   record Show(
      GambleEvent event,
      Gamble.Style style,
      GambleSpin[] spins,
      List<String> others,
      List<LootFeed.Loot> loot,
      LootFeed.Loot best,
      Gamble.Outcome outcome,
      boolean scene,
      int opened,
      long begun,
      long spinning,
      long landed,
      long length,
      float size
   ) {
   }
}
