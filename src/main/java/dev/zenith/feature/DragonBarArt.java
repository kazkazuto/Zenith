package dev.zenith.feature;

import com.mojang.blaze3d.platform.NativeImage;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.BossEvent.BossBarColor;
import org.lwjgl.system.MemoryUtil;

final class DragonBarArt {
   static final int WIDTH = 182;
   private static final Pattern SLIME_BAR = Pattern.compile(
      "^(?:Rift (?:Slime|Corruptor|Devourer|Colony) |The Disturbed |FINISH IT |Submerged\\.\\.\\.|\\? \\? \\?$)"
   );
   private static final int PIECE = 13;
   private static final int END_W = 20;
   private static final int END_H = 17;
   private static final int PICTURE_W = 230;
   private static final int PICTURE_H = 40;
   private static final int LEFT = 24;
   private static final int TOP = 14;
   private static final long FRAME_NANOS = 33000000L;
   private static final Map<DragonBarArt.Dragon, DragonBarArt.Picture> PICTURES = new EnumMap<>(DragonBarArt.Dragon.class);
   private static final int[] CANVAS = new int[9200];
   private static final int x = 24;
   private static final int y = 14;
   private static int w;
   private static double t;
   private static final int[][][] RUNES = new int[][][]{
      {{1, 0, 1, 5}, {0, 1, 3, 1}},
      {{0, 0, 3, 1}, {1, 1, 1, 3}, {0, 4, 3, 1}},
      {{0, 0, 1, 3}, {2, 2, 1, 3}, {1, 2, 1, 1}},
      {{1, 0, 1, 1}, {0, 1, 1, 3}, {2, 1, 1, 3}, {1, 4, 1, 1}}
   };
   private static final int[] GRID = new int[340];
   private static final double[][] SPARKS = new double[32][4];
   private static int sparks;
   private static int outline;
   private static final String[] SHIELD = new String[]{
      "mmmmmmmmmmmmm",
      "mllllllllllmm",
      "mlsssssssssdm",
      "mlsssssssssdm",
      "mlssssgssssdm",
      "mlsssgGgsssdm",
      "mlssgGWGgssdm",
      "mlsssgGgsssdm",
      "mlssssgssssdm",
      "mlsssssssssdm",
      "mllsssssssddm",
      " mlsssssssdm ",
      " mmlsssssdmm ",
      "  mmlsssdmm  ",
      "   mmlsdmm   ",
      "    mmdmm    ",
      "     mmm     "
   };
   private static final String HEAD_KEYS = "gldkwhjme";
   private static final int[] HEAD_COLORS = new int[]{16761370, 16770688, 13140992, 5910528, 16777215, 16774080, 14263872, 5903360, 16722474};
   private static final String[] SKULL = new String[]{
      "hh", "jhhh", "  jhhhh", "    jhhhhh", "  h   jhhhgggg", "  jhh  gggllllgg", "   jhhggglkkklllg", "  d  gggggwekllllggg", "  ddgggggggggggllllkg"
   };
   private static final String[] UPPER_JAW = new String[]{"ddgdggggggggggggggg", "  ddggdgggmwmwmwmwm"};
   private static final String[] LOWER_JAW = new String[]{"ddgdgggkmmmmmmmm", "  ddggdggwmwmwmw", " ddgddgggggggg", "  dd   ddddd"};

   private DragonBarArt() {
   }

   static void draw(GuiGraphicsExtractor g, int left, int top, DragonBarArt.Dragon dragon, float shown, float trail) {
      DragonBarArt.Picture picture = PICTURES.computeIfAbsent(dragon, DragonBarArt.Picture::new);
      long now = System.nanoTime();
      if (picture.at == 0L || now - picture.at >= 33000000L) {
         picture.at = now;
         paint(dragon, now / 1.0E9, shown, trail);
         upload(picture);
      }

      g.blit(RenderPipelines.GUI_TEXTURED, picture.id, left - 24, top + 1 - 14, 0.0F, 0.0F, 230, 40, 230, 40);
   }

   private static void upload(DragonBarArt.Picture picture) {
      NativeImage image = picture.texture.getPixels();
      if (image != null) {
         IntBuffer out = MemoryUtil.memIntBuffer(image.getPointer(), CANVAS.length);

         for (int i = 0; i < CANVAS.length; i++) {
            int c = CANVAS[i];
            out.put(i, c & -16711936 | c >> 16 & 0xFF | (c & 0xFF) << 16);
         }

         picture.texture.upload();
      }
   }

   private static void paint(DragonBarArt.Dragon dragon, double time, float shown, float trail) {
      Arrays.fill(CANVAS, 0);
      t = time;
      w = Math.round(182.0F * shown);
      int tw = Math.round(182.0F * trail);
      r(23.0, 13.0, 184.0, 9.0, 328968, 1.0);
      r(24.0, 14.0, 182.0, 7.0, dragon.empty, 0.7);
      if (tw > w) {
         r(24 + w, 14.0, tw - w, 7.0, dragon.fill(), 1.0);
         r(24 + w, 15.0, tw - w, 5.0, 16777215, 0.6);
      }

      r(24.0, 14.0, w, 7.0, dragon.fill(), 1.0);
      r(24.0, 15.0, w, 1.0, 16777215, 0.32);
      r(24.0, 19.0, w, 2.0, 0, 0.25);
      effects(dragon);
      if (w > 1 && w < 182) {
         r(24 + w - 1, 14.0, 1.0, 7.0, 16777215, 0.8);
      }

      ends(dragon);
   }

   private static void r(double a, double b, double width, double height, int color, double alpha) {
      int al = (int)Math.round(Math.max(0.0, Math.min(1.0, alpha)) * 255.0);
      if (al != 0 && !(width <= 0.0) && !(height <= 0.0)) {
         int i = (int)Math.round(a);
         int j = (int)Math.round(b);
         int right = Math.min(230, i + (int)Math.round(width));
         int bottom = Math.min(40, j + (int)Math.round(height));

         for (int row = Math.max(0, j); row < bottom; row++) {
            for (int col = Math.max(0, i); col < right; col++) {
               blend(row * 230 + col, color, al);
            }
         }
      }
   }

   private static void blend(int at, int color, int al) {
      int under = CANVAS[at];
      int below = under >>> 24;
      if (al != 255 && below != 0) {
         int kept = below * (255 - al) / 255;
         int alpha = al + kept;
         int red = ((color >> 16 & 0xFF) * al + (under >> 16 & 0xFF) * kept) / alpha;
         int green = ((color >> 8 & 0xFF) * al + (under >> 8 & 0xFF) * kept) / alpha;
         int blue = ((color & 0xFF) * al + (under & 0xFF) * kept) / alpha;
         CANVAS[at] = alpha << 24 | red << 16 | green << 8 | blue;
      } else {
         CANVAS[at] = al << 24 | color;
      }
   }

   private static void p(double u, double v, double width, double height, int color, double alpha) {
      double s = Math.max(0.0, u);
      double e = Math.min((double)w, u + width);
      if (e > s) {
         r(24.0 + s, 14.0 + v, e - s, height, color, alpha);
      }
   }

   private static void band(double at, int half, double alpha, int color) {
      for (int i = -half; i < half; i++) {
         for (int row = 0; row < 7; row++) {
            p(Math.round(at + i + (6 - row) / 2.0), row, 1.0, 1.0, color, alpha * (1.0 - (double)Math.abs(i) / half));
         }
      }
   }

   private static double wave(double q) {
      return 0.5 + 0.5 * Math.sin(q * 6.283);
   }

   private static double n(double seed) {
      double v = Math.sin(seed * 127.1) * 43758.5;
      return v - Math.floor(v);
   }

   private static int floor(double v) {
      return (int)Math.floor(v);
   }

   private static void effects(DragonBarArt.Dragon dragon) {
      switch (dragon) {
         case PROTECTOR:
            for (int ixxx = 0; ixxx < 14; ixxx++) {
               p(ixxx * 13, 0.0, 1.0, 3.0, 0, 0.45);
               p(ixxx * 13 + 6, 4.0, 1.0, 3.0, 0, 0.45);
               p(ixxx * 13 + 2 + floor(n(ixxx) * 8.0), 1 + floor(n(ixxx + 9) * 4.0), 2.0, 1.0, 0, 0.3);
            }

            p(0.0, 3.0, 182.0, 1.0, 0, 0.35);
            band(t * 0.4 % 1.0 * 230.0 - 24.0, 14, 0.5, 16777215);
            break;
         case OLD:
            for (int ixxx = 0; ixxx < 20; ixxx++) {
               p(
                  floor((n(ixxx) + t * 0.03) % 1.0 * 182.0),
                  floor(n(ixxx + 40) * 5.0 + wave(t * 0.4 + n(ixxx)) * 1.5),
                  1.0,
                  1.0,
                  ixxx % 3 != 0 ? 16775388 : 4020778,
                  0.5 + 0.5 * wave(t + n(ixxx))
               );
            }

            for (int ixxx = 0; ixxx < 6; ixxx++) {
               int u = floor(n(ixxx + 5) * 182.0);
               p(u, 0.0, 1.0, 3.0, 4864796, 0.7);
               p(u + 1, 2.0, 1.0, 3.0, 4864796, 0.7);
            }
            break;
         case UNSTABLE:
            for (int b = 0; b < 3; b++) {
               int q = floor(t * 11.0) * 7 + b * 31;
               if (!(n(q) < 0.3)) {
                  int u = floor(n(q + 1) * w);
                  int v = 3;

                  for (int ixxx = 0; ixxx < 9 && u <= w; u += 2) {
                     int next = (int)Math.max(-3L, Math.min(9L, v + Math.round((n(q + 2 + ixxx) - 0.5) * 7.0)));
                     r(24 + u, 14 + Math.min(v, next), 1.0, Math.abs(next - v) + 1, 16773375, 1.0);
                     r(24 + u - 1, 14 + next, 3.0, 1.0, 15761663, 0.45);
                     v = next;
                     ixxx++;
                  }
               }
            }

            band(t * 0.9 % 1.0 * 200.0, 10, 0.35, dragon.light);
            break;
         case STRONG:
            strong();
            break;
         case WISE:
            for (int u = 0; u < w; u++) {
               p(u, Math.round(wave(u / 40.0 - t * 0.45) * 4.0) + 1L, 1.0, 2.0, 9427199, 0.65);
            }

            for (int ixx = 0; ixx < 18; ixx++) {
               p(floor((n(ixx) + t * 0.14) % 1.0 * 182.0), floor(n(ixx + 9) * 6.0), 1.0, 1.0, 16777215, wave(t + n(ixx)));
            }

            for (int ixx = 0; ixx < 8; ixx++) {
               double q = (t * 0.45 + n(ixx)) % 1.0;
               int u = floor(n(ixx + 20) * 182.0);
               if (u < w) {
                  r(24 + u, 14L + Math.round(1.0 - q * 7.0), 1.0, 1.0, 9427199, 1.0 - q);
               }
            }
            break;
         case YOUNG:
            for (int ixx = 0; ixx < 18; ixx++) {
               double speed = 0.8 + ixx % 3 * 0.4;
               int u = floor((n(ixx) + t * speed) % 1.0 * 222.0) - 20;
               int v = ixx * 3 % 7;
               int length = 9 + ixx % 3 * 8;
               int color = ixx % 3 == 0 ? 9365642 : (ixx % 3 == 1 ? 13172672 : 16777215);

               for (int j = 0; j < length; j++) {
                  p(u + j, v, 1.0, 1.0, color, (double)j / length);
               }
            }
            break;
         case SUPERIOR:
            double at = t * 0.55 % 1.0 * 260.0 - 40.0;
            band(at, 12, 0.95, 16777215);
            int[] prism = new int[]{16751258, 10146047, 12648346};

            for (int ix = 0; ix < 3; ix++) {
               band(at - 16.0 - ix * 7, 5, 0.75, prism[ix]);
            }

            for (int ix = 0; ix < 12; ix++) {
               double s = wave(t * 1.3 + n(ix + 11));
               int u = floor(n(ix) * 182.0);
               int v = floor(n(ix + 5) * 7.0);
               if (s > 0.75 && u < w) {
                  r(24 + u - 2, 14 + v, 5.0, 1.0, 16777215, (s - 0.75) * 4.0);
                  r(24 + u, 14 + v - 2, 1.0, 5.0, 16777215, (s - 0.75) * 4.0);
               }
            }
            break;
         case GOLDEN:
            p(0.0, 0.0, 182.0, 1.0, 16773792, 0.95);
            p(0.0, 1.0, 182.0, 1.0, 16767050, 0.9);
            p(0.0, 4.0, 182.0, 1.0, 13137920, 0.8);
            p(0.0, 5.0, 182.0, 2.0, 9062912, 0.85);

            for (int i = 0; i < 182; i += 9) {
               p(i + 4, 2.0, 3.0, 2.0, 16770688, 0.5);
            }

            band(t * 0.45 % 1.0 * 250.0 - 30.0, 18, 0.9, 16776166);
            band(t * 0.45 % 1.0 * 250.0 - 55.0, 4, 0.7, 16777215);

            for (int i = 0; i < 30; i++) {
               double q = (t * 0.5 + n(i)) % 1.0;
               int u = floor(n(i + 3) * 182.0);
               if (u < w) {
                  r(24 + u, 14L + Math.round(q * 16.0 - 6.0), 1.0, n(i) > 0.5 ? 2.0 : 1.0, q < 0.5 ? 16774856 : 16761370, wave(q));
               }
            }
            break;
         case ARCANE:
            arcane();
            break;
         case CHAOTIC:
            int[] colors = new int[]{16728288, 4251903, 16769088, 6356864, 16777215};
            int frame = floor(t * 7.0);

            for (int i = 0; i < 34; i++) {
               int q = frame * 37 + i;
               p(floor(n(q) * 182.0), floor(n(q + 1) * 6.0), 1 + floor(n(q + 2) * 5.0), 2.0, colors[floor(n(q + 3) * 5.0)], 0.85);
            }
            break;
         case BERSERK:
            berserk();
            break;
         case DISTURBED:
         case COLONY:
         case EXPOSED:
         case FURY:
            slime(dragon);
      }
   }

   private static void strong() {
      double beat = t * 0.8 % 1.0;
      int[][] stops = new int[][]{{142, 24, 48}, {200, 52, 44}, {222, 108, 34}, {236, 166, 48}, {222, 108, 34}, {200, 52, 44}, {142, 24, 48}};

      for (int u = 0; u < w; u++) {
         double q = ((u / 182.0 + 0.06 * Math.sin(t * 1.7 + u / 22.0)) % 1.0 + 1.0) % 1.0 * 6.0;
         int i = Math.min(5, floor(q));
         double f = q - i;
         int[] c = new int[3];

         for (int j = 0; j < 3; j++) {
            c[j] = (int)Math.round(stops[i][j] + (stops[i + 1][j] - stops[i][j]) * f);
         }

         p(u, 0.0, 1.0, 1.0, shade(c, 1.45), 1.0);
         p(u, 1.0, 1.0, 4.0, shade(c, 1.0), 1.0);
         p(u, 5.0, 1.0, 2.0, shade(c, 0.62), 1.0);
      }

      for (int i = 0; i < 12; i++) {
         double m = (i * 9 + t * 26.0) % 100.0;

         for (int side = 0; side < 2; side++) {
            double u = side == 0 ? m : 181.0 - m;

            for (int row = 0; row < 7; row++) {
               int o = 3 - Math.abs(row - 3);
               p(Math.round(u + (side == 0 ? o : -o)), row, 2.0, 1.0, 16769184, 0.22 + 0.25 * (m / 100.0));
            }
         }
      }

      int reach = floor(beat * 125.0);
      if (beat < 0.75) {
         double fade = 1.0 - beat / 0.75;

         for (int u : new int[]{reach - 4, 182 - reach}) {
            p(u, 0.0, 4.0, 7.0, 16777215, 0.85 * fade);
            p(u + 1, -1.0, 2.0, 9.0, 16765024, 0.7 * fade);
         }
      }

      for (int c = 0; c < 2; c++) {
         int v = 3;

         for (int i = 0; i < 22; i++) {
            int u = c == 0 ? i : 181 - i;
            double al = Math.max(0.0, 1.0 - beat * 1.6) * (1.0 - i / 24.0);
            p(u, v, 1.0, 1.0, 16774848, al);
            p(u, v + 1, 1.0, 1.0, 16747040, al * 0.7);
            v = (int)Math.max(0L, Math.min(5L, v + Math.round((n(i + c * 31 + floor(t * 0.8) * 7) - 0.5) * 3.0)));
         }
      }

      if (beat < 0.1) {
         p(0.0, 0.0, 182.0, 7.0, 16777215, 0.35 * (1.0 - beat / 0.1));
      }

      for (int i = 0; i < 22; i++) {
         double q = (t * (0.5 + n(i) * 0.5) + n(i + 40)) % 1.0;
         int u = floor(n(i + 7) * 182.0);
         if (u < w) {
            r(
               24 + u + Math.round(wave(q + n(i)) * 3.0),
               14L + Math.round(4.0 - q * 11.0),
               1.0,
               1.0,
               q < 0.35 ? 16773296 : (q < 0.65 ? 16751152 : 13643804),
               1.0 - q
            );
         }
      }

      if (w > 2) {
         r(24 + w - 2, 13.0, 2.0, 9.0, 16765024, 0.6 + 0.4 * wave(t * 2.0));
      }
   }

   private static int shade(int[] c, double by) {
      int out = 0;

      for (int v : c) {
         out = out << 8 | (int)Math.max(0L, Math.min(255L, Math.round(v * by)));
      }

      return out;
   }

   private static void arcane() {
      for (int u = 0; u < w; u++) {
         p(u, Math.round(wave(u / 46.0 - t * 0.55) * 4.0), 1.0, 3.0, 5224703, 0.55);
         p(u, Math.round(wave(u / 28.0 + t * 0.4) * 5.0), 1.0, 2.0, 12881151, 0.55);
         p(u, Math.round(wave(u / 17.0 - t * 0.9) * 6.0), 1.0, 1.0, 16777215, 0.7);
      }

      for (int i = 0; i < 9; i++) {
         int u = floor((i / 9.0 + t * 0.07) % 1.0 * 192.0) - 5;

         for (int[] part : RUNES[i % 4]) {
            if (u + part[0] >= 0 && u + part[0] + part[2] <= w) {
               r(24 + u + part[0], 15 + part[1], part[2], part[3], 16777215, 0.45 + 0.55 * wave(t * 0.8 + i * 0.23));
            }
         }
      }

      int at = floor(t * 0.6 % 1.0 * 242.0) - 30;

      for (int j = -10; j < 10; j++) {
         p(at + j, 0.0, 1.0, 7.0, 16777215, 0.75 * (1.0 - Math.abs(j) / 10.0));
      }

      for (int i = 0; i < 14; i++) {
         double q = (t * 0.55 + n(i)) % 1.0;
         int u = floor(n(i + 30) * 182.0);
         if (u < w) {
            long yy = 14L + Math.round(2.0 - q * 9.0);
            r(24 + u, yy, 1.0, 1.0, i % 2 != 0 ? 8050943 : 14264575, 1.0 - q);
            if (q < 0.4) {
               r(24 + u - 1, yy, 3.0, 1.0, 16777215, 0.6);
            }
         }
      }

      if (w > 3) {
         r(24 + w - 3, 13.0, 3.0, 9.0, 8050943, 0.55);
         r(24 + w - 1, 12.0, 1.0, 11.0, 16777215, 1.0);
      }
   }

   private static void berserk() {
      double beat = t * 1.3 % 1.0;
      double s = Math.max(Math.max(0.0, 1.0 - beat * 5.0), 0.8 * Math.max(0.0, 1.0 - Math.abs(beat - 0.28) * 7.0));

      for (int i = 0; i < 182; i += 13) {
         p(i, 0.0, 2.0, 7.0, 0, 0.45);
         p(i + 2, 0.0, 1.0, 7.0, 16732256, 0.5);
         p(i, 0.0, 2.0, 1.0, 14212066, 0.9);
         p(i, 6.0, 2.0, 1.0, 14212066, 0.9);
      }

      for (int i = 0; i < 11; i++) {
         int u = i * 17 + floor(n(i) * 8.0);
         int v = floor(n(i + 3) * 5.0) + 1;

         for (int j = 0; j < 7; j++) {
            p(u + j, v, 1.0, 1.0, 16748640, 0.35 + 0.65 * s);
            v = Math.max(0, Math.min(6, v + (n(i * 9 + j) > 0.5 ? 1 : -1)));
         }
      }

      double cycle = t * 0.9 % 1.0;
      int at = floor(n(floor(t * 0.9)) * Math.max(10, w - 24));
      if (cycle < 0.45) {
         for (int claw = 0; claw < 3; claw++) {
            for (int j = 0; j < 7 && j <= cycle * 30.0; j++) {
               double al = 1.0 - cycle / 0.45;
               p(at + claw * 7 + j, j, 2.0, 1.0, 16777215, al);
               p(at + claw * 7 + j + 2, j, 1.0, 1.0, 16724032, al);
            }
         }
      }

      int reach = floor(beat * 91.0);
      p(91 - reach - 5, 0.0, 5.0, 7.0, 16744592, 0.9 * (1.0 - beat));
      p(91 + reach, 0.0, 5.0, 7.0, 16744592, 0.9 * (1.0 - beat));
      p(0.0, 0.0, 182.0, 7.0, 16719920, 0.55 * s);

      for (int i = 0; i < 16; i++) {
         int u = floor(((n(i) + t * 0.5 * (i % 2 != 0 ? 1 : -1)) % 1.0 * 182.0 + 182.0) % 182.0);
         p(u, floor(n(i + 7) * 6.0), 1.0, 2.0, 16765088, wave(t * 3.0 + n(i)));
      }

      if (w > 2) {
         r(24 + w - 2, 13.0, 2.0, 9.0, 16777215, 0.5 + 0.5 * s);
      }
   }

   private static void slime(DragonBarArt.Dragon dragon) {
      double health = w / 182.0;
      double pace = dragon == DragonBarArt.Dragon.FURY ? 2.2 : 1.0 + (1.0 - health) * 0.8;

      for (int u = 0; u < w; u++) {
         double sag = wave(u / 41.0 + t * 0.35 * pace) * 2.0 + wave(u / 17.0 - t * 0.5 * pace);
         p(u, 6L - Math.round(sag), 1.0, 1L + Math.round(sag), dragon.empty, 0.4);
         if (wave(u / 29.0 - t * 0.3 * pace) > 0.6) {
            p(u, 1.0, 1.0, 1.0, dragon.light, 0.7);
         }
      }

      for (int i = 0; i < 7; i++) {
         int ux = floor((n(i + 50) + t * 0.012 * (i % 2 == 0 ? 1 : -1) + 1.0) % 1.0 * 182.0);
         int wide = 4 + floor(wave(t * 0.6 * pace + n(i)) * 3.0);
         p(ux, 3.0, wide, 2.0, dragon.empty, 0.55);
         p(ux + 1, 2.0, wide - 2, 4.0, dragon.empty, 0.35);
      }

      for (int i = 0; i < 18; i++) {
         double q = (t * (0.25 + n(i + 3) * 0.3) * pace + n(i)) % 1.0;
         int ux = floor(n(i + 20 + floor(t * 0.25 + n(i))) * 182.0);
         int v = floor(6.0 - q * 7.0);
         if (q < 0.85) {
            p(ux, v, i % 3 == 0 ? 2.0 : 1.0, i % 3 == 0 ? 2.0 : 1.0, dragon.light, 0.75);
         } else if (ux < w) {
            for (int k = -1; k <= 1; k += 2) {
               r(24 + ux + k * 2, 12.0, 1.0, 1.0, dragon.light, (1.0 - q) * 6.0);
            }
         }
      }

      for (int ix = 0; ix < 9; ix++) {
         double q = (t * 0.22 * pace + n(ix + 70)) % 1.0;
         int ux = 4 + floor(n(ix + 90) * 174.0);
         if (ux + 2 <= w) {
            double hang = Math.min(1.0, q / 0.6) * (3.0 + n(ix) * 3.0);
            if (q < 0.6) {
               r(24 + ux - 1, 21.0, 4.0, 1.0, dragon.fill(), 1.0);
               r(24 + ux, 22.0, 2.0, Math.round(hang), dragon.fill(), 1.0);
               r(24 + ux, 22.0, 1.0, Math.max(1L, Math.round(hang) - 1L), dragon.light, 0.5);
            } else {
               double fall = (q - 0.6) / 0.4;
               r(24 + ux - 1, 21.0, 4.0, 1.0, dragon.fill(), 1.0 - fall);
               r(24 + ux, 22.0 + hang + fall * fall * 7.0, 2.0, 2.0, dragon.fill(), 1.0 - fall);
            }
         }
      }

      if (dragon == DragonBarArt.Dragon.COLONY) {
         for (int ux = 13; ux < 182; ux += 13) {
            r(24 + ux - 1, 14.0, 2.0, 7.0, 328968, 1.0);
         }
      }

      if (dragon == DragonBarArt.Dragon.EXPOSED) {
         band(t * 0.9 % 1.0 * 240.0 - 30.0, 16, 0.8, 16777215);
      }

      if (dragon == DragonBarArt.Dragon.FURY) {
         p(0.0, 0.0, 182.0, 7.0, 16734768, 0.4 * Math.pow(wave(t * 1.4), 3.0));
      }

      if (w > 4 && w < 182) {
         for (int row = 0; row < 7; row++) {
            r(24 + w - 1, 14 + row, 1L + Math.round(wave(row / 7.0 + t * 0.8 * pace) * 3.0), 1.0, dragon.fill(), 1.0);
         }
      }
   }

   private static void face(DragonBarArt.Dragon dragon) {
      double pace = dragon == DragonBarArt.Dragon.FURY ? 1.6 : 0.8;
      double squish = wave(t * pace);
      int wide = 13 + (int)Math.round(squish * 3.0);
      int high = 14 - (int)Math.round(squish * 3.0);
      int left = 18 - wide;
      int top = 16 - high;
      outline = dragon.empty;
      box(left, top, wide, high, dragon.fill());
      box(left, top, wide, 1, dragon.light);
      box(left, top, 1, high, dragon.light);
      box(left + 1, top + high - 2, wide - 1, 2, mix(dragon.fill(), dragon.empty, 0.5));
      box(left + 3, top + 3, wide - 6, high - 6, mix(dragon.fill(), dragon.empty, 0.3));
      boolean shut = t * 0.45 % 1.0 < 0.05;
      boolean angry = dragon == DragonBarArt.Dragon.FURY || dragon == DragonBarArt.Dragon.EXPOSED;
      int eyes = top + high / 3;
      int right = left + wide - 5;

      for (int eye : new int[]{left + 2, right}) {
         box(eye, eyes + (shut ? 1 : 0), 3, shut ? 1 : 3, 787986);
         if (!shut) {
            set(eye + 1, eyes + 1, angry ? 16777215 : 13660415);
         }
      }

      if (angry) {
         set(left + 4, eyes - 1, 787986);
         set(right, eyes - 1, 787986);
      }

      box(left + wide / 2 - 1, eyes + 5, 3, squish > 0.5 ? 2 : 1, 787986);

      for (int i = 0; i < 4; i++) {
         double q = (t * 0.7 * pace + n(i + 5)) % 1.0;
         spark(left - 1 + n(i + 11) * (wide + 2), top + 2 - q * 6.0, dragon.light, 1.0 - q);
      }
   }

   private static int mix(int from, int to, double by) {
      int out = 0;

      for (int shift = 16; shift >= 0; shift -= 8) {
         out |= (int)Math.round((from >> shift & 0xFF) * (1.0 - by) + (to >> shift & 0xFF) * by) << shift;
      }

      return out;
   }

   private static void set(double i, double j, int color) {
      int a = (int)Math.round(i);
      int b = (int)Math.round(j);
      if (a >= 0 && a < 20 && b >= 0 && b < 17) {
         GRID[b * 20 + a] = color;
      }
   }

   private static int at(int i, int j) {
      return i >= 0 && i < 20 && j >= 0 && j < 17 ? GRID[j * 20 + i] : -1;
   }

   private static void box(int i, int j, int width, int height, int color) {
      for (int a = 0; a < width; a++) {
         for (int b = 0; b < height; b++) {
            set(i + a, j + b, color);
         }
      }
   }

   private static void line(int a, int b, int c, int d, int color, int thick) {
      int steps = Math.max(Math.max(Math.abs(c - a), Math.abs(d - b)), 1);

      for (int i = 0; i <= steps; i++) {
         box((int)Math.round(a + (double)((c - a) * i) / steps), (int)Math.round(b + (double)((d - b) * i) / steps), thick, thick, color);
      }
   }

   private static void art(int left, int top, String[] rows, String keys, int... colors) {
      for (int j = 0; j < rows.length; j++) {
         for (int i = 0; i < rows[j].length(); i++) {
            int k = keys.indexOf(rows[j].charAt(i));
            if (k >= 0) {
               set(left + i, top + j, colors[k]);
            }
         }
      }
   }

   private static void spark(double i, double j, int color, double alpha) {
      if (sparks != SPARKS.length) {
         double[] s = SPARKS[sparks++];
         s[0] = i;
         s[1] = j;
         s[2] = color;
         s[3] = alpha;
      }
   }

   private static void ends(DragonBarArt.Dragon dragon) {
      Arrays.fill(GRID, -1);
      sparks = 0;
      outline = 657936;
      switch (dragon) {
         case PROTECTOR:
            shield();
            break;
         case OLD:
            hourglass();
            break;
         case UNSTABLE:
            crystals();
            break;
         case STRONG:
            hammer();
            break;
         case WISE:
            orb();
            break;
         case YOUNG:
            wing();
            break;
         case SUPERIOR:
            prism();
            break;
         case GOLDEN:
            head();
            break;
         case ARCANE:
            focus();
            break;
         case CHAOTIC:
            glitch();
            break;
         case BERSERK:
            spikes();
            break;
         case DISTURBED:
         case COLONY:
         case EXPOSED:
         case FURY:
            face(dragon);
      }

      boolean flip = dragon == DragonBarArt.Dragon.GOLDEN;

      for (int j = -1; j <= 17; j++) {
         for (int i = -1; i <= 20; i++) {
            if (at(i, j) < 0 && (at(i + 1, j) >= 0 || at(i - 1, j) >= 0 || at(i, j + 1) >= 0 || at(i, j - 1) >= 0)) {
               put(i, j, outline, 1.0, flip);
            }
         }
      }

      for (int j = 0; j < 17; j++) {
         for (int ix = 0; ix < 20; ix++) {
            if (at(ix, j) >= 0) {
               put(ix, j, at(ix, j), 1.0, flip);
            }
         }
      }

      for (int k = 0; k < sparks; k++) {
         double[] s = SPARKS[k];
         put((int)Math.round(s[0]), (int)Math.round(s[1]), (int)s[2], s[3], flip);
      }
   }

   private static void put(int i, int j, int color, double alpha, boolean flip) {
      if (flip) {
         i = 19 - i;
      }

      r(4 + i, 9 + j, 1.0, 1.0, color, alpha);
      r(225 - i, 9 + j, 1.0, 1.0, color, alpha);
   }

   private static void shield() {
      art(4, 0, SHIELD, "mlsdgGW", 13223608, 11841956, 9078652, 6315348, 9064400, wave(t * 0.6) > 0.5 ? 12615935 : 11036910, 16777215);
      set(5.0, 1.0, 16052968);
      set(15.0, 1.0, 16052968);
      set(5.0, 9.0, 16052968);
      set(15.0, 9.0, 16052968);
      double sweep = t * 0.5 % 1.0 * 40.0 - 8.0;

      for (int j = 1; j < 14; j++) {
         for (int k = 0; k < 2; k++) {
            int i = (int)Math.round(sweep - j * 0.6) + k;
            if (i >= 5 && i <= 15 && at(i, j) >= 0) {
               set(i, j, 15723744);
            }
         }
      }

      box(1, 4, 2, 9, 7828586);
      box(2, 3, 2, 11, 9078652);
      set(2.0, 8.0, 12615935);
   }

   private static void hourglass() {
      box(5, 0, 11, 2, 9071162);
      box(5, 15, 11, 2, 9071162);
      box(6, 0, 9, 1, 12622424);
      box(6, 15, 9, 1, 12622424);
      box(6, 2, 1, 13, 6966824);
      box(14, 2, 1, 13, 6966824);
      int[] glass = new int[]{7, 7, 6, 5, 4, 2, 1, 2, 4, 5, 6, 7, 7};

      for (int k = 0; k < glass.length; k++) {
         int a = 10 - glass[k] / 2;
         box(a, 2 + k, glass[k], 1, 13624552);
         set(a, 2 + k, 16056319);
      }

      double q = t * 0.22 % 1.0;
      int top = (int)Math.round(4.0 * (1.0 - q));

      for (int j = 6 - top; j <= 7; j++) {
         int width = glass[j - 2] - 2;
         if (width > 0) {
            box(10 - width / 2, j, width, 1, 15122522);
         }
      }

      set(10.0, 8.0, 15122522);
      set(10.0, floor(t * 10.0) % 2 != 0 ? 10.0 : 9.0, 15122522);
      int pile = 1 + (int)Math.round(3.0 * q);

      for (int k = 0; k < pile; k++) {
         int jx = 14 - k;
         int width = Math.max(1, glass[jx - 2] - 2 - k);
         box(10 - width / 2, jx, width, 1, 15122522);
      }

      line(1, 3, 4, 1, 15261892, 1);
      line(1, 3, 1, 13, 15261892, 2);
      line(1, 13, 4, 15, 15261892, 1);

      for (int i = 0; i < 3; i++) {
         double rise = (t * 0.3 + i / 3.0) % 1.0;
         spark(2.0 + n(i) * 14.0, 16.0 - rise * 18.0, 14272906, 1.0 - rise);
      }
   }

   private static void shard(int cx, int top, int bottom, int width, int jitter) {
      for (int row = top; row <= bottom; row++) {
         double f = row < top + 4 ? (row - top + 1) / 4.0 : (row > bottom - 4 ? (bottom - row + 1) / 4.0 : 1.0);
         int half = (int)Math.max(0L, Math.round(width * f / 2.0));
         box(cx - half + jitter, row, half * 2 + 1, 1, 10096840);
         box(cx - half + jitter, row, Math.max(1, half), 1, 13782256);
         set(cx + jitter, row, 16038143);
      }
   }

   private static int jitter(int k) {
      return n(floor(t * 12.0) + k) > 0.75 ? 1 : 0;
   }

   private static void crystals() {
      shard(12, 0, 16, 7, jitter(1));
      shard(6, 3, 12, 5, jitter(5));
      shard(2, 6, 11, 3, jitter(9));
      shard(16, 4, 13, 3, jitter(13));
      int q = floor(t * 14.0);

      for (int a = 0; a < 2; a++) {
         int i = 2 + floor(n(q + a) * 3.0);
         int j = 2 + floor(n(q + a + 7) * 12.0);

         for (int k = 0; k < 8; k++) {
            set(i, j, 16777215);
            i += 2;
            j = (int)Math.max(0L, Math.min(16L, j + Math.round((n(q + k + a * 31) - 0.5) * 6.0)));
            set(i - 1, j, 16751871);
         }
      }
   }

   private static void hammer() {
      double beat = t * 0.8 % 1.0;
      int push = beat < 0.1 ? 3 : (beat < 0.22 ? 2 : (beat < 0.4 ? 0 : (beat > 0.85 ? -1 : 0)));
      box(0, 7, 9 + push, 3, 5911576);

      for (int i = 1; i < 8 + push; i += 2) {
         box(i, 7, 1, 3, 9065512);
      }

      box(0, 6, 2, 5, 14263850);
      set(0.0, 7.0, 16773280);
      int head = 9 + push;
      box(head, 1, 7, 15, 6051424);
      box(head, 1, 7, 1, 10130336);
      box(head, 1, 1, 15, 8617096);
      box(head, 15, 7, 1, 3683132);
      box(head + 7, 0, 3, 17, 9077647);
      box(head + 7, 0, 3, 1, 14209756);
      box(head + 9, 0, 1, 17, 12893641);
      box(head + 7, 16, 3, 1, 4538186);
      box(head, 3, 7, 2, 14263850);
      box(head, 3, 7, 1, 16767072);
      box(head, 12, 7, 2, 14263850);
      box(head, 12, 7, 1, 16767072);
      int glow = beat < 0.3 ? 16773808 : (wave(t * 1.6) > 0.5 ? 16751146 : 14701084);
      art(head + 1, 6, new String[]{"..g..", ".ggg.", "ggwgg", ".ggg.", "..g.."}, "gw", glow, 16777215);
      box(head - 2, 5, 2, 7, 10491952);
      set(head - 2, 5.0, 14698602);
      if (beat < 0.3) {
         outline = 8006152;

         for (int i = 0; i < 12; i++) {
            double a = (n(i) - 0.5) * 3.6;
            double d = 2.0 + beat * (18.0 + n(i + 2) * 14.0);
            spark(head + 9 + Math.cos(a) * d * 0.5, 8.0 + Math.sin(a) * d, i % 3 != 0 ? 16765024 : 16777215, 1.0 - beat * 3.3);
         }
      }

      for (int i = 0; i < 4; i++) {
         double rise = (t * 0.7 + n(i)) % 1.0;
         spark(head + n(i + 6) * 9.0, 1.0 - rise * 6.0, rise < 0.5 ? 16756800 : 13647900, 1.0 - rise);
      }
   }

   private static void orb() {
      for (int j = 0; j < 17; j++) {
         for (int i = 0; i < 20; i++) {
            double dx = i - 10;
            double dy = j - 8;
            double d = Math.sqrt(dx * dx + dy * dy);
            if (!(d > 5.6)) {
               double swirl = Math.sin(Math.atan2(dy, dx) * 2.0 + d * 0.9 - t * 4.0);
               set(i, j, d > 4.7 ? 1332912 : (swirl > 0.5 ? 9427199 : (swirl > -0.3 ? 3516671 : 1929168)));
            }
         }
      }

      box(8, 5, 2, 2, 16777215);
      set(7.0, 7.0, 14743295);
      line(5, 3, 9, 0, 12896724, 2);
      line(9, 0, 14, 1, 12896724, 1);
      line(5, 13, 9, 15, 12896724, 2);
      line(9, 16, 14, 15, 12896724, 1);
      box(2, 6, 3, 5, 9080732);
      box(2, 7, 2, 3, 12896724);
      set(3.0, 8.0, 9427199);
      line(4, 6, 5, 3, 12896724, 1);
      line(4, 10, 5, 13, 12896724, 1);

      for (int ix = 0; ix < 4; ix++) {
         double a = (t * 0.45 + ix / 4.0) * 6.283;
         spark(10.0 + Math.cos(a) * 9.0, 8.0 + Math.sin(a) * 9.0, ix % 2 != 0 ? 13167871 : 9427199, 0.95);
      }
   }

   private static void feather(int ex, int ey, int color, int tip) {
      line(18, 8, ex, ey, color, 2);
      line((int)Math.round((18 + ex * 2) / 3.0), (int)Math.round((8 + ey * 2) / 3.0), ex, ey, tip, 2);
   }

   private static void wing() {
      int lift = (int)Math.round(Math.sin(t * 9.0) * 2.4);
      feather(1, 2 - lift, 16777215, 12121520);
      feather(1, 5 - (int)Math.round(lift * 0.7), 15659770, 9365642);
      feather(3, 9 - (int)Math.round(lift * 0.3), 16777215, 12121520);
      feather(5, 13, 14542064, 9365642);
      feather(10, 15, 15659770, 12121520);
      line(18, 8, 7, 3 - (int)Math.round(lift * 0.6), 16777215, 2);
      box(16, 6, 4, 5, 13161704);
      box(17, 7, 2, 3, 9365642);
      set(17.0, 7.0, 16777215);

      for (int i = 0; i < 3; i++) {
         double drift = (t * 0.9 + i / 3.0) % 1.0;
         spark(8.0 - drift * 11.0, 3.0 + n(i) * 12.0 + drift * 3.0, 13172672, 1.0 - drift);
      }
   }

   private static void prism() {
      int[] hues = new int[]{16738922, 16756810, 16773194, 8060810, 5953791, 11569919};
      int turn = floor(t * 5.0);
      int cx = 10;
      int cy = 8;

      for (int i = 0; i < 8; i++) {
         double a = i * 0.785 + t * 0.9;
         double length = i % 2 != 0 ? 7.0 : 9.5;

         for (int d = 6; d <= length; d++) {
            set(cx + Math.cos(a) * d, cy + Math.sin(a) * d, d > length - 1.5 ? 16777215 : 15916817);
         }
      }

      for (int j = 0; j < 17; j++) {
         for (int i = 0; i < 20; i++) {
            int dx = Math.abs(i - cx);
            int dy = Math.abs(j - cy);
            double d = dx + dy * 0.85;
            if (!(d > 6.6)) {
               if (d > 5.4) {
                  set(i, j, 13146624);
               } else if (d > 4.4) {
                  set(i, j, 16770624);
               } else {
                  set(i, j, hues[((i < cx ? 0 : 1) + (j < cy ? 0 : 2) + (d < 2.0 ? 4 : 0) + turn) % 6]);
               }
            }
         }
      }

      box(9, 6, 2, 2, 16777215);
      set(8.0, 8.0, 16777215);

      for (int ix = 0; ix < 5; ix++) {
         double s = wave(t * 0.9 + n(ix));
         if (!(s <= 0.7)) {
            double u = 1.0 + n(ix + 4) * 18.0;
            double v = n(ix + 8) * 16.0;
            double al = (s - 0.7) * 3.3;
            spark(u, v, 16777215, al);
            spark(u - 1.0, v, 16777215, al);
            spark(u + 1.0, v, 16777215, al);
            spark(u, v - 1.0, 16777215, al);
            spark(u, v + 1.0, 16777215, al);
         }
      }
   }

   private static void head() {
      int open = wave(t * 0.7) > 0.65 ? 1 : 0;
      art(0, 0, SKULL, "gldkwhjme", HEAD_COLORS);
      art(0, 9, UPPER_JAW, "gldkwhjme", HEAD_COLORS);
      if (open == 1) {
         box(8, 11, 11, 1, 5903360);
      }

      art(0, 11 + open, LOWER_JAW, "gldkwhjme", HEAD_COLORS);
      if (wave(t * 1.3) > 0.8) {
         set(10.0, 7.0, 16777215);
      }

      double sweep = t * 0.45 % 1.0 * 44.0 - 12.0;

      for (int j = 0; j < 17; j++) {
         for (int k = 0; k < 2; k++) {
            int i = (int)Math.round(sweep - j * 0.5) + k;
            int under = at(i, j);
            if (under >= 0 && under != 5903360 && under != 5910528) {
               set(i, j, 16776166);
            }
         }
      }

      for (int i = 0; i < 5; i++) {
         double rise = (t * 0.55 + n(i)) % 1.0;
         spark(n(i + 3) * 19.0, 18.0 - rise * 20.0, rise < 0.5 ? 16774856 : 16761370, wave(rise));
      }
   }

   private static void focus() {
      box(8, 1, 7, 15, 3875752);
      box(9, 0, 5, 17, 3875752);
      box(9, 3, 5, 11, 8050943);
      box(10, 5, 3, 7, wave(t) > 0.5 ? 16777215 : 14218495);
      box(6, 6, 2, 5, 13220095);
      box(15, 6, 2, 5, 13220095);

      for (int i = 0; i < 6; i++) {
         double a = (t * 0.7 + i / 6.0) * 6.283;
         box((int)Math.round(11.0 + Math.cos(a) * 9.0), (int)Math.round(8.0 + Math.sin(a) * 8.0), 2, 2, i % 2 != 0 ? 8050943 : 14264575);
      }
   }

   private static void glitch() {
      int[] colors = new int[]{16728288, 4251903, 16769088, 6356864, 16777215};
      int frame = floor(t * 8.0);
      box(8, 4, 9, 9, 4858536);
      box(10, 2, 5, 13, 4858536);
      box(10, 6, 5, 5, 1837628);
      box(11, 7, 3, 3, colors[frame % 5]);
      set(12.0, 8.0, 16777215);

      for (int i = 0; i < 14; i++) {
         int q = frame * 13 + i;
         box(floor(n(q) * 17.0), floor(n(q + 1) * 15.0), 2, 2, colors[i % 4]);
      }
   }

   private static void spikes() {
      int pulse = wave(t * 2.0) > 0.75 ? 1 : 0;
      box(16 - pulse, 2 - pulse, 4, 13 + 2 * pulse, 4850704);
      box(8, 3, 8, 11, 9080732);
      box(8, 3, 8, 1, 12896724);
      box(10, 5, 5, 2, 4277583);
      box(10, 8, 5, 2, 4277583);
      box(10, 11, 5, 1, 4277583);
      box(8, 1, 2, 2, 14212066);
      box(12, 1, 2, 2, 14212066);
      box(8, 14, 2, 2, 14212066);
      box(12, 14, 2, 2, 14212066);
      set(8.0, 0.0, 16777215);
      set(12.0, 0.0, 16777215);
      set(8.0, 16.0, 16777215);
      set(12.0, 16.0, 16777215);
      line(3, 4, 7, 5, 14212066, 2);
      line(2, 11, 7, 11, 14212066, 2);
      box(5, 7, 3, 3, wave(t * 4.0) > 0.4 ? 16722474 : 16748688);
      set(6.0, 8.0, 16777215);
   }

   static enum Dragon {
      PROTECTOR(10065803, 10065803, 13223608),
      OLD(14272906, 8022594, 16774084),
      UNSTABLE(11670243, 3934034, 15769855),
      STRONG(16751164, 3017744, 16765024),
      WISE(3516671, 534095, 9427199),
      YOUNG(14542064, 5859198, 16777215),
      SUPERIOR(15916817, 5917184, 16777152),
      GOLDEN(16765498, 5910016, 16774856),
      ARCANE(9403391, 1444936, 16777215),
      CHAOTIC(7554770, 1837628, 16736480),
      BERSERK(12062758, 2228490, 16744576),
      DISTURBED(6279482, 1191946, 13959068),
      COLONY(15755984, 3541548, 16766196),
      EXPOSED(16762414, 4861952, 16774336),
      FURY(12855354, 2491400, 16753274);

      final int color;
      final int empty;
      final int light;

      private Dragon(int color, int empty, int light) {
         this.color = color;
         this.empty = empty;
         this.light = light;
      }

      private int fill() {
         return this == PROTECTOR ? 10065803 : (this == GOLDEN ? 16757760 : this.color);
      }

      static DragonBarArt.Dragon of(String name) {
         for (DragonBarArt.Dragon d : values()) {
            String n = d.name().charAt(0) + d.name().substring(1).toLowerCase(Locale.ROOT) + " Dragon";
            if (name.contains(n)) {
               return d;
            }
         }

         return null;
      }

      static DragonBarArt.Dragon ofSlime(String name, BossBarColor bar) {
         if (!DragonBarArt.SLIME_BAR.matcher(name).find()) {
            return null;
         } else {
            return switch (bar) {
               case YELLOW -> EXPOSED;
               case PINK -> COLONY;
               case RED -> FURY;
               default -> DISTURBED;
            };
         }
      }
   }

   private static final class Picture {
      final Identifier id;
      final DynamicTexture texture;
      long at;

      Picture(DragonBarArt.Dragon dragon) {
         this.id = Identifier.fromNamespaceAndPath("zenith", "dragon_bar/" + dragon.name().toLowerCase(Locale.ROOT));
         this.texture = new DynamicTexture(() -> "Zenith dragon bar", 230, 40, true);
         Minecraft.getInstance().getTextureManager().register(this.id, this.texture);
      }
   }
}
