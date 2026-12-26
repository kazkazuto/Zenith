package dev.zenith.feature.scene;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

final class HeartScene {
   static final int[] BEATS = new int[]{200, 850, 1380, 1800, 2130, 2400};
   static final int LOCK = BEATS[2];
   static final int STOP = 2560;
   static final int BURST = 2950;
   static final int SECOND = 3260;
   static final int ITEM = 3560;
   static final int STEADY = 780;
   static final int LENGTH = 5900;
   private static final int BLOOD = 14686250;
   private static final int EMBER = 16734756;
   private static final int GOLD = 16762186;
   private static final int WHITE = 16777215;
   private static final int ROT = 8364090;
   private static final float CX = 320.0F;
   private static final float CY = 158.0F;
   private static final Identifier BLOOM = CoreScene.tex("necron_glow");
   private static final Identifier GLINT = CoreScene.tex("aurum_glint");
   private static final Identifier DIAL = CoreScene.tex("aurum_dial1");
   private static final Identifier SUN = CoreScene.tex("aurum_rays");
   private static final Identifier WAVE = CoreScene.tex("aurum_wave");
   private static final Identifier FLESH = CoreScene.tex("heart_flesh");
   private static final Identifier STONE = CoreScene.tex("heart_stone");
   private static final Identifier CRACKS = CoreScene.tex("heart_cracks");
   private static final Identifier RIB = CoreScene.tex("heart_rib");
   private static final Identifier SEAL = CoreScene.tex("heart_seal");
   private static final Identifier[] ARTERIES = new Identifier[]{
      CoreScene.tex("heart_artery0"), CoreScene.tex("heart_artery1"), CoreScene.tex("heart_artery2")
   };
   private static final float[][] VEINS = new float[][]{
      {-2.86F, 0.36F}, {-2.25F, 0.3F}, {-0.94F, 0.3F}, {-0.3F, 0.37F}, {0.34F, 0.36F}, {0.98F, 0.27F}, {2.2F, 0.28F}, {2.82F, 0.36F}
   };

   private HeartScene() {
   }

   static float beat(float t) {
      float b = 0.0F;

      for (int at : BEATS) {
         b = Math.max(b, thump(t - at));
      }

      b = Math.max(b, Math.max(1.25F * thump(t - 2950.0F), 1.1F * thump(t - 3260.0F)));
      if (t >= 3560.0F) {
         b = Math.max(b, thump((t - 3560.0F) % 780.0F));
      }

      return b;
   }

   private static float thump(float since) {
      return Math.max(knock(since), 0.55F * knock(since - 150.0F));
   }

   private static float knock(float since) {
      return since < 0.0F ? 0.0F : (since < 45.0F ? since / 45.0F : (float)Math.exp(-(since - 45.0F) / 95.0F));
   }

   static void draw(GuiGraphicsExtractor g, Font font, String heading, String item, ItemStack stack, float t, int width, int height) {
      CoreScene.Stage st = new CoreScene.Stage(width, height, height / 360.0F);
      float out = 1.0F - CoreScene.seg(t, 5450.0F, 5860.0F);
      float in = SceneFx.outCubic(t / 500.0F) * out;
      float beat = beat(t);
      float still = CoreScene.seg(t, 2560.0F, 2720.0F) * (1.0F - CoreScene.seg(t, 2930.0F, 2950.0F));
      boolean calm = GambleStage.calm();
      CoreScene.dim(g, st, 786949, (0.8F + 0.15F * still) * in, 262145, 0.98F * in);
      float shake = (t < 2560.0F ? 0.9F * beat : 5.0F * (1.0F - CoreScene.seg(t, 2950.0F, 3210.0F)) * CoreScene.seg(t, 2949.0F, 2950.0F))
         * (calm ? 0.4F : 1.0F);
      Matrix3x2fStack pose = g.pose();
      pose.pushMatrix();
      pose.translate(Mth.sin(t * 0.9F) * shake * st.u(), Mth.cos(t * 1.3F) * shake * st.u());
      CoreScene.push(g, st);
      CoreScene.sprite(
         g,
         BLOOM,
         128,
         128,
         320.0F,
         158.0F,
         520.0F + 90.0F * beat,
         400.0F + 70.0F * beat,
         0.0F,
         SceneFx.alpha(
            t < 2950.0F ? 14686250 : SceneFx.lerp(14686250, 16734756, 0.35F),
            (0.2F + 0.3F * beat) * (1.0F - 0.8F * still) * out * CoreScene.seg(t, 0.0F, 400.0F)
         )
      );
      spores(g, t, out);
      veins(g, t, beat, still, out);
      pulseLine(g, t, out);
      if (t < 3450.0F) {
         seal(g, t, beat, out);
      }

      if (t < 3820.0F) {
         heart(g, t, beat, still);
      }

      if (t >= 2950.0F) {
         burst(g, t, out);
      }

      CoreScene.pop(g);
      if (t >= 3520.0F && !stack.isEmpty()) {
         float grow = SceneFx.outBack(CoreScene.seg(t, 3520.0F, 3860.0F));
         float settle = SceneFx.outCubic(CoreScene.seg(t, 3760.0F, 4460.0F));
         float spin = (1.0F - SceneFx.outCubic(CoreScene.seg(t, 3520.0F, 4610.0F))) * (float) (Math.PI * 2) * 2.0F;
         g.nextStratum();
         SceneItem.draw(
            g,
            stack,
            st.x(320.0F),
            st.y(156.0F + Mth.sin(t / 460.0F) * 1.6F),
            st.height() * (0.29F - 0.075F * settle) * grow * (1.0F + 0.1F * beat) * (0.4F + 0.6F * out),
            spin + Mth.sin(t / 1000.0F) * 0.3F,
            0.14F,
            0.0F
         );
      }

      CoreScene.push(g, st);
      if (t >= 2950.0F) {
         shell(g, t, true);
      }

      if (t >= 3560.0F) {
         glints(g, t, out);
      }

      CoreScene.pop(g);
      CoreScene.border(g, st, t, t < 2950.0F ? 12721964 : 16762186, 0.75F * in * (1.0F - still), false);
      CoreScene.push(g, st);
      CoreScene.title(g, font, t, 3720, item, heading, CoreScene.playerName() + " · Atoned Horror", 16772036, 16738876, out);
      CoreScene.pop(g);
      pose.popMatrix();
      float burst = t < 2950.0F ? 0.0F : 1.0F - CoreScene.seg(t, 2950.0F, 3180.0F);
      float land = CoreScene.seg(t, 3510.0F, 3560.0F) * (1.0F - CoreScene.seg(t, 3560.0F, 3750.0F));
      float white = Math.max(0.9F * burst * burst, 0.6F * land * land);
      if (!(white <= 0.0F) && !calm) {
         g.nextStratum();
         g.fill(0, 0, width, height, SceneFx.alpha(t < 3500.0F ? 16765624 : 16773320, white));
      }
   }

   private static void spores(GuiGraphicsExtractor g, float t, float out) {
      for (int i = 0; i < 46; i++) {
         if (i % 23 == 0) {
            g.nextStratum();
         }

         float life = (t / (2200.0F + CoreScene.rnd(i, 3) * 1900.0F) + CoreScene.rnd(i, 4)) % 1.0F;
         float size = 2.0F + CoreScene.rnd(i, 5) * 3.2F;
         CoreScene.sprite(
            g,
            CoreScene.GLOW,
            64,
            64,
            CoreScene.rnd(i, 6) * 760.0F - 60.0F + Mth.sin(t / 700.0F + i) * 9.0F,
            380.0F - life * 330.0F,
            size,
            size,
            0.0F,
            SceneFx.alpha(
               i % 4 == 0 ? 8364090 : (t < 2950.0F ? 16734756 : 16762186), 0.8F * Mth.sin(life * (float) Math.PI) * out * CoreScene.seg(t, 0.0F, 500.0F)
            )
         );
      }
   }

   private static void veins(GuiGraphicsExtractor g, float t, float beat, float still, float out) {
      float grown = 0.0F;

      for (int i = 0; i < BEATS.length; i++) {
         grown += (i < 2 ? 0.2F : 0.15F) * SceneFx.outCubic(CoreScene.seg(t, BEATS[i], BEATS[i] + 330));
      }

      if (!(grown <= 0.0F)) {
         int shown = Math.min(1024, Math.round(1024.0F * grown));
         float gold = CoreScene.seg(t, 2950.0F, 3450.0F);
         float glow = (0.5F + 0.5F * beat) * (1.0F - 0.75F * still) * out * (1.0F - 0.5F * CoreScene.seg(t, 3560.0F, 4060.0F));
         int colour = SceneFx.lerp(SceneFx.lerp(9309980, 16726580, beat), SceneFx.lerp(13132830, 16765802, beat), gold);
         Matrix3x2fStack pose = g.pose();

         for (int i = 0; i < VEINS.length; i++) {
            if (i % 4 == 0) {
               g.nextStratum();
            }

            pose.pushMatrix();
            pose.translate(320.0F + Mth.cos(VEINS[i][0]) * 40.0F, 158.0F + Mth.sin(VEINS[i][0]) * 38.0F);
            pose.rotate(VEINS[i][0]);
            pose.scale(VEINS[i][1], VEINS[i][1]);
            boolean over = i % 2 != 0;
            g.blit(
               RenderPipelines.GUI_TEXTURED,
               ARTERIES[i % 3],
               0,
               -256,
               0.0F,
               over ? 512.0F : 0.0F,
               shown,
               512,
               shown,
               over ? -512 : 512,
               1024,
               512,
               SceneFx.alpha(colour, glow)
            );
            pose.popMatrix();
         }
      }
   }

   private static float trace(float t) {
      float v = 0.0F;

      for (int at : BEATS) {
         v += spike(t - at);
      }

      v += 1.25F * spike(t - 2950.0F) + 1.1F * spike(t - 3260.0F);

      for (int i = 0; i < 4; i++) {
         v += 0.8F * spike(t - 3560.0F - i * 780);
      }

      return v;
   }

   private static float spike(float d) {
      return !(d < -160.0F) && !(d > 330.0F)
         ? 0.12F * hump(d + 85.0F, 20.0F)
            - 0.2F * hump(d + 24.0F, 11.0F)
            + hump(d - 14.0F, 13.0F)
            - 0.42F * hump(d - 46.0F, 13.0F)
            + 0.25F * hump(d - 185.0F, 36.0F)
         : 0.0F;
   }

   private static float hump(float d, float wide) {
      return (float)Math.exp(-d * d / (2.0F * wide * wide));
   }

   private static void pulseLine(GuiGraphicsExtractor g, float t, float out) {
      float faint = (1.0F - 0.55F * CoreScene.seg(t, 3560.0F, 3960.0F)) * out;
      float head = Math.min(640.0F, t * 0.62F);
      int colour = t < 2950.0F ? 16724032 : SceneFx.lerp(16724032, 16763738, CoreScene.seg(t, 2950.0F, 3250.0F));
      g.nextStratum();
      float lastY = 158.0F - 74.0F * trace(t - head / 0.3F);
      int step = 4;

      for (int x = 0; x < head; x += step) {
         if (x % 160 == 0) {
            g.nextStratum();
         }

         float y = 158.0F - 74.0F * trace(t - (head - x - step) / 0.3F);
         float old = x / Math.max(1.0F, head);
         float a = faint * (0.12F + 0.88F * old * old);
         CoreScene.line(g, x, lastY, x + step + 0.3F, y, 4.6F, SceneFx.alpha(colour, 0.2F * a));
         CoreScene.line(g, x, lastY, x + step + 0.3F, y, 1.5F, SceneFx.alpha(SceneFx.lerp(colour, 16777215, 0.45F), a));
         lastY = y;
      }

      CoreScene.sprite(g, BLOOM, 128, 128, head, lastY, 26.0F, 26.0F, 0.0F, SceneFx.alpha(colour, faint));
      CoreScene.sprite(g, CoreScene.GLOW, 64, 64, head, lastY, 8.0F, 8.0F, 0.0F, SceneFx.alpha(16777215, faint));
   }

   private static void seal(GuiGraphicsExtractor g, float t, float beat, float out) {
      float come = CoreScene.seg(t, BEATS[0], LOCK);
      float broken = SceneFx.outCubic(CoreScene.seg(t, 2950.0F, 3450.0F));
      float turn = -1.6F * (1.0F - SceneFx.outCubic(come));

      for (int i = 2; i < BEATS.length; i++) {
         turn += (float) (Math.PI / 12) * SceneFx.outBack(CoreScene.seg(t, BEATS[i], BEATS[i] + 190));
      }

      float size = 238.0F + 260.0F * (1.0F - SceneFx.outCubic(come)) + 420.0F * broken;
      float a = CoreScene.seg(come, 0.0F, 0.6F) * (1.0F - broken) * out;
      g.nextStratum();
      CoreScene.sprite(g, BLOOM, 128, 128, 320.0F, 158.0F, size * 1.15F, size * 1.15F, 0.0F, SceneFx.alpha(14686250, (0.22F + 0.35F * beat) * a));
      CoreScene.sprite(g, SEAL, 1024, 1024, 320.0F, 158.0F, size, size, turn + broken * 0.8F, SceneFx.alpha(16777215, a));
      float ring = CoreScene.seg(t, LOCK, LOCK + 520);
      if (ring > 0.0F && ring < 1.0F) {
         CoreScene.sprite(
            g,
            CoreScene.RING,
            512,
            512,
            320.0F,
            158.0F,
            238.0F + 320.0F * SceneFx.outCubic(ring),
            238.0F + 320.0F * SceneFx.outCubic(ring),
            0.0F,
            SceneFx.alpha(16747114, (1.0F - ring) * 0.9F)
         );
      }
   }

   private static void heart(GuiGraphicsExtractor g, float t, float beat, float still) {
      float shown = SceneFx.outCubic(CoreScene.seg(t, 60.0F, 700.0F));
      float size = 214.0F * (0.8F + 0.2F * shown) * (1.0F + (t < 2950.0F ? 0.055F : 0.13F) * beat);
      float jolt = still > 0.0F ? Mth.sin(t / 9.0F) * 1.3F * CoreScene.seg(t, 2680.0F, 2950.0F) : 0.0F;
      g.nextStratum();
      if (t >= 2950.0F) {
         float gone = CoreScene.seg(t, 3520.0F, 3760.0F);
         CoreScene.sprite(g, BLOOM, 128, 128, 320.0F, 158.0F, 260.0F + 90.0F * beat, 260.0F + 90.0F * beat, 0.0F, SceneFx.alpha(16734756, 0.8F * (1.0F - gone)));
         CoreScene.sprite(
            g, FLESH, 512, 512, 320.0F, 158.0F, size * (1.0F - 0.5F * gone), size * (1.0F - 0.5F * gone), 0.0F, SceneFx.alpha(16777215, 1.0F - gone)
         );
         CoreScene.sprite(g, FLESH, 512, 512, 320.0F, 158.0F, size * 1.04F, size * 1.04F, 0.0F, SceneFx.alpha(16756848, 0.5F * beat * (1.0F - gone)));
      } else {
         float cracked = 0.0F;

         for (int i = 0; i < BEATS.length; i++) {
            cracked += CoreScene.seg(t, BEATS[i], BEATS[i] + 60) / BEATS.length;
         }

         CoreScene.sprite(g, CoreScene.GLOW, 64, 64, 320.0F, 162.0F, 200.0F, 220.0F, 0.0F, SceneFx.alpha(0, 0.75F * shown));
         CoreScene.sprite(g, STONE, 512, 512, 320.0F + jolt, 158.0F, size, size, 0.0F, SceneFx.alpha(SceneFx.lerp(6969946, 16777215, shown), shown));
         CoreScene.sprite(
            g,
            CRACKS,
            512,
            512,
            320.0F + jolt,
            158.0F,
            size,
            size,
            0.0F,
            SceneFx.alpha(
               SceneFx.lerp(13637148, 16757850, 0.35F * cracked + 0.5F * beat + 0.5F * still), shown * cracked * (0.45F + 0.55F * Math.max(beat, still))
            )
         );
         if (still > 0.0F) {
            CoreScene.sprite(g, CRACKS, 512, 512, 320.0F + jolt, 158.0F, size, size, 0.0F, SceneFx.alpha(16773320, CoreScene.seg(t, 2720.0F, 2950.0F)));
         }

         ribs(g, t, jolt);
         if (!(still <= 0.0F)) {
            float draw = CoreScene.seg(t, 2620.0F, 2950.0F);

            for (int i = 0; i < 40; i++) {
               if (i % 20 == 0) {
                  g.nextStratum();
               }

               float angle = CoreScene.rnd(i, 21) * (float) (Math.PI * 2);
               float far = (70.0F + CoreScene.rnd(i, 22) * 230.0F) * (1.0F - draw * draw) + 14.0F;
               CoreScene.line(
                  g,
                  320.0F + Mth.cos(angle) * far,
                  158.0F + Mth.sin(angle) * far,
                  320.0F + Mth.cos(angle) * (far + 16.0F),
                  158.0F + Mth.sin(angle) * (far + 16.0F),
                  1.1F,
                  SceneFx.alpha(i % 3 == 0 ? 16777215 : 16747098, 0.8F * still)
               );
            }
         }
      }
   }

   private static void ribs(GuiGraphicsExtractor g, float t, float jolt) {
      g.nextStratum();

      for (int row = 0; row < 3; row++) {
         float shut = SceneFx.outBack(CoreScene.seg(t, BEATS[row + 3] - 150, BEATS[row + 3] + 60));
         float a = CoreScene.seg(t, BEATS[row + 3] - 150, BEATS[row + 3] - 40);

         for (int side = -1; side <= 1; side += 2) {
            rib(
               g,
               side,
               320.0F + jolt + side * (74.0F + 90.0F * (1.0F - shut)),
               124.0F + row * 34,
               0.12F - row * 0.1F - (1.0F - shut) * 0.5F,
               0.215F - row * 0.012F,
               a
            );
         }
      }
   }

   private static void rib(GuiGraphicsExtractor g, int side, float x, float y, float rot, float scale, float a) {
      if (!(a <= 0.0F)) {
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(x, y);
         pose.scale(scale, scale);
         pose.rotate(-side * rot);
         g.blit(
            RenderPipelines.GUI_TEXTURED,
            RIB,
            -320,
            -96,
            side < 0 ? 0.0F : 640.0F,
            0.0F,
            640,
            192,
            side < 0 ? 640 : -640,
            192,
            640,
            192,
            SceneFx.alpha(16777215, a)
         );
         pose.popMatrix();
      }
   }

   private static void burst(GuiGraphicsExtractor g, float t, float out) {
      float since = t - 2950.0F;
      float lit = CoreScene.seg(t, 3520.0F, 3760.0F);
      g.nextStratum();
      CoreScene.sprite(
         g,
         CoreScene.RAYS,
         512,
         512,
         320.0F,
         158.0F,
         620.0F * SceneFx.outCubic(since / 400.0F),
         620.0F * SceneFx.outCubic(since / 400.0F),
         t / 5000.0F,
         SceneFx.alpha(SceneFx.lerp(16734756, 16762186, lit), (0.95F - 0.35F * lit) * out)
      );
      CoreScene.sprite(
         g,
         CoreScene.RAYS,
         512,
         512,
         320.0F,
         158.0F,
         460.0F * SceneFx.outCubic(since / 400.0F),
         460.0F * SceneFx.outCubic(since / 400.0F),
         -t / 7500.0F,
         SceneFx.alpha(16769712, 0.5F * out)
      );

      for (int i = 0; i < 4; i++) {
         int at = i < 2 ? 2950 + i * 110 : (i == 2 ? 3260 : 3560);
         float k = CoreScene.seg(t, at, at + 760);
         float size = 70.0F + (i == 3 ? 420 : 600) * SceneFx.outCubic(k);
         if (k > 0.0F && k < 1.0F) {
            CoreScene.sprite(g, WAVE, 512, 512, 320.0F, 158.0F, size, size, 0.0F, SceneFx.alpha(i % 2 == 0 ? 16756874 : 16771520, (1.0F - k) * 0.9F * out));
         }
      }

      if (lit > 0.0F) {
         float beat = beat(t);
         g.nextStratum();
         CoreScene.sprite(
            g,
            SUN,
            1024,
            1024,
            320.0F,
            158.0F,
            600.0F * SceneFx.outCubic(lit),
            600.0F * SceneFx.outCubic(lit),
            -t / 9000.0F,
            SceneFx.alpha(16756848, 0.34F * lit * out)
         );
         CoreScene.sprite(
            g,
            DIAL,
            1024,
            1024,
            320.0F,
            158.0F,
            206.0F * (0.6F + 0.4F * SceneFx.outBack(lit)),
            206.0F * (0.6F + 0.4F * SceneFx.outBack(lit)),
            t / 5200.0F,
            SceneFx.alpha(16777215, 0.9F * lit * out)
         );
         CoreScene.sprite(
            g, BLOOM, 128, 128, 320.0F, 158.0F, 210.0F + 60.0F * beat, 210.0F + 60.0F * beat, 0.0F, SceneFx.alpha(14686250, (0.75F + 0.25F * beat) * lit * out)
         );
         CoreScene.sprite(
            g, BLOOM, 128, 128, 320.0F, 158.0F, 120.0F + 40.0F * beat, 120.0F + 40.0F * beat, 0.0F, SceneFx.alpha(16760970, (0.4F + 0.4F * beat) * lit * out)
         );
         float ring = (t - 3560.0F) % 780.0F / 620.0F;
         if (t > 4340.0F && ring < 1.0F) {
            CoreScene.sprite(
               g,
               CoreScene.RING,
               512,
               512,
               320.0F,
               158.0F,
               120.0F + 250.0F * SceneFx.outCubic(ring),
               120.0F + 250.0F * SceneFx.outCubic(ring),
               0.0F,
               SceneFx.alpha(16767370, 0.55F * (1.0F - ring) * out)
            );
         }
      }

      shell(g, t, false);
   }

   private static void shell(GuiGraphicsExtractor g, float t, boolean near) {
      float since = t - 2950.0F;
      float life = since / 1150.0F;
      if (!(life >= 1.0F)) {
         int cells = 7;
         float cell = 512.0F / cells;
         float k = 0.41796875F;
         Matrix3x2fStack pose = g.pose();
         g.nextStratum();

         for (int i = 0; i < cells * cells; i++) {
            if (i % 3 == 0 == near) {
               if (i % 16 < 3) {
                  g.nextStratum();
               }

               float hx = (i % cells + 0.5F) * cell - 256.0F;
               float hy = (i / cells + 0.5F) * cell - 256.0F;
               float angle = (float)Math.atan2(hy, hx) + (CoreScene.rnd(i, 31) - 0.5F) * 0.5F;
               float push = (0.16F + CoreScene.rnd(i, 32) * 0.42F) * 1000.0F * SceneFx.outCubic(life);
               float a = 1.0F - CoreScene.seg(life, 0.55F, 1.0F);
               float size = k * (near ? 1.25F : 0.95F);
               pose.pushMatrix();
               pose.translate(320.0F + hx * k + Mth.cos(angle) * push, 158.0F + hy * k + Mth.sin(angle) * push * 0.75F + life * life * 150.0F);
               pose.rotate((CoreScene.rnd(i, 33) - 0.5F) * 15.0F * life);
               pose.scale(size * (1.0F - 0.3F * life), size * (1.0F - 0.3F * life));
               int u = Math.round(i % cells * cell);
               int v = Math.round(i / cells * cell);
               int w = Math.round(cell);
               g.blit(
                  RenderPipelines.GUI_TEXTURED,
                  STONE,
                  -w / 2,
                  -w / 2,
                  u,
                  v,
                  w,
                  w,
                  w,
                  w,
                  512,
                  512,
                  SceneFx.alpha(SceneFx.lerp(16760970, 16777215, life * 3.0F), a)
               );
               pose.popMatrix();
            }
         }

         if (!near) {
            for (int row = 0; row < 3; row++) {
               for (int side = -1; side <= 1; side += 2) {
                  rib(
                     g,
                     side,
                     320.0F + side * (74.0F + 360.0F * SceneFx.outCubic(life)),
                     124.0F + row * 34 + (row - 1) * 130 * SceneFx.outCubic(life) + life * life * 90.0F,
                     0.12F - row * 0.1F + life * (2 + row),
                     0.215F,
                     1.0F - CoreScene.seg(life, 0.5F, 0.95F)
                  );
               }
            }

            for (int ix = 0; ix < 60; ix++) {
               if (ix % 20 == 0) {
                  g.nextStratum();
               }

               float angle = CoreScene.rnd(ix, 41) * (float) (Math.PI * 2);
               float far = (40.0F + CoreScene.rnd(ix, 42) * 330.0F) * SceneFx.outCubic(life * 1.2F);
               float size = (2.5F + CoreScene.rnd(ix, 43) * 4.0F) * (1.0F - life);
               CoreScene.sprite(
                  g,
                  CoreScene.GLOW,
                  64,
                  64,
                  320.0F + Mth.cos(angle) * far,
                  158.0F + Mth.sin(angle) * far * 0.8F + life * life * 80.0F,
                  size * 1.6F,
                  size * 1.6F,
                  0.0F,
                  SceneFx.alpha(ix % 3 == 0 ? 16774096 : (ix % 3 == 1 ? 16762186 : 16734756), 1.0F - life * 0.5F)
               );
            }
         }
      }
   }

   private static void glints(GuiGraphicsExtractor g, float t, float out) {
      g.nextStratum();

      for (int i = 0; i < 9; i++) {
         float twinkle = Mth.sin(t / 220.0F + i * 2.1F);
         float angle = i / 9.0F * (float) (Math.PI * 2) - t / 4600.0F;
         float far = 92.0F + 26.0F * CoreScene.rnd(i, 51);
         if (twinkle > 0.0F) {
            CoreScene.sprite(
               g,
               GLINT,
               192,
               192,
               320.0F + Mth.cos(angle) * far,
               158.0F + Mth.sin(angle) * far * 0.82F,
               30.0F * twinkle,
               30.0F * twinkle,
               0.0F,
               SceneFx.alpha(i % 3 == 0 ? 16756896 : 16771504, twinkle * out * CoreScene.seg(t, 3560.0F, 3960.0F))
            );
         }
      }
   }
}
