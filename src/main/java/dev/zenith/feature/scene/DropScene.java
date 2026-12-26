package dev.zenith.feature.scene;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

final class DropScene {
   static final int LENGTH = 3600;
   private static final Identifier GLOW = tex("glow");
   private static final Identifier RING = tex("ring");
   private static final Identifier RAYS = tex("rays");
   private static final Identifier RUNE = tex("rune_ring");
   private static final Identifier VIGNETTE = tex("vignette");
   private static final Identifier LINE = tex("line_edge");

   private DropScene() {
   }

   static int length(DropScene.Theme th) {
      if (th.kind == DropScene.Kind.PHOENIX) {
         return 11000;
      } else {
         return th.kind == DropScene.Kind.FROZEN
            ? 5300
            : (
               th.kind == DropScene.Kind.WARDEN
                  ? 5450
                  : (th.kind == DropScene.Kind.NECRON ? 5800 : (th.kind == DropScene.Kind.EGG ? 6440 : (th.kind == DropScene.Kind.HEART ? 5900 : 3600)))
            );
      }
   }

   private static Identifier tex(String name) {
      return Identifier.fromNamespaceAndPath("zenith", "textures/gui/drop/" + name + ".png");
   }

   static DropScene.Theme pick(String item) {
      String name = item.toLowerCase(Locale.ROOT);
      // Only the Handle: Necron's Aegis is an ordinary drop.
      if (name.contains("necron") && name.contains("handle")) {
         return new DropScene.Theme(DropScene.Kind.NECRON, 3800992, 12713919, 6415);
      } else if (name.contains("phoenix")) {
         return new DropScene.Theme(DropScene.Kind.PHOENIX, 16747038, 16767082, 3803652);
      } else if (name.contains("golden egg")) {
         return new DropScene.Theme(DropScene.Kind.EGG, 16763197, 16774084, 3811332);
      } else if (name.contains("void core")) {
         return new DropScene.Theme(DropScene.Kind.VOID, 10514687, 15129599, 1181215);
      } else if (name.contains("warden heart")) {
         return new DropScene.Theme(DropScene.Kind.HEART, 12067884, 16766042, 659975);
      } else if (name.contains("judgement core") || name.contains("judgment core")) {
         return new DropScene.Theme(DropScene.Kind.JUDGEMENT, 11881727, 16184063, 1180700);
      } else if (name.contains("frozen core")) {
         return new DropScene.Theme(DropScene.Kind.FROZEN, 9430783, 15924223, 1556);
      } else {
         return name.contains("warden core") ? new DropScene.Theme(DropScene.Kind.WARDEN, 3991788, 9305343, 516) : null;
      }
   }

   static String heading(String tier) {
      return tier.isBlank() ? "DROP" : tier.toUpperCase(Locale.ROOT) + " DROP";
   }

   static int shownAt(DropScene.Theme th) {
      return switch (th.kind) {
         case NECRON -> 3910;
         case PHOENIX -> 9000;
         case EGG -> 4200;
         default -> hit(th);
         case HEART -> 3560;
         case FROZEN -> 2900;
         case WARDEN -> 3250;
      };
   }

   static int hit(DropScene.Theme th) {
      return switch (th.kind) {
         case NECRON -> 3000;
         case PHOENIX -> 2000;
         case EGG -> 3240;
         case VOID -> 1200;
         case HEART, FROZEN, WARDEN -> 0;
         case JUDGEMENT -> 1250;
      };
   }

   static void draw(
      GuiGraphicsExtractor g, Font font, DropScene.Theme th, String heading, String item, ItemStack stack, long now, long since, int width, int height
   ) {
      Minecraft mc = Minecraft.getInstance();
      if (th.kind == DropScene.Kind.FROZEN || th.kind == DropScene.Kind.WARDEN) {
         CoreScene.draw(g, font, th.kind == DropScene.Kind.FROZEN, heading, item, stack, since, width, height);
      } else if (th.kind == DropScene.Kind.NECRON) {
         NecronScene.draw(g, font, heading, item, stack, since, width, height);
      } else if (th.kind == DropScene.Kind.HEART) {
         HeartScene.draw(g, font, heading, item, stack, (float)since, width, height);
      } else if (th.kind == DropScene.Kind.PHOENIX) {
         PhoenixHud.draw(g, (float)since / 1000.0F, width, height);
      } else if (th.kind == DropScene.Kind.EGG) {
         GoldenEggScene.draw(g, font, heading, item, stack, since, width, height);
      } else {
         boolean flashes = !(Boolean)mc.options.hideLightningFlash().get();
         float t = (float)since;
         float out = 1.0F - seg(t, 3000.0F, 3500.0F);
         float cx = width / 2.0F;
         float cy = height / 2.0F - height * 0.07F;
         float r = Math.min(width, height) * 0.5F;
         int hit = hit(th);
         float dimIn = SceneFx.outCubic(t / (th.kind != DropScene.Kind.VOID && th.kind != DropScene.Kind.JUDGEMENT ? 500.0F : 1000.0F)) * out;

         float veil = switch (th.kind) {
            case NECRON -> 0.45F;
            case VOID -> 0.62F;
            case JUDGEMENT -> 0.58F;
            default -> 0.32F;
         };
         g.nextStratum();
         g.fill(0, 0, width, height, SceneFx.alpha(th.kind != DropScene.Kind.VOID && th.kind != DropScene.Kind.JUDGEMENT ? 0 : 459279, veil * dimIn));
         sprite(g, VIGNETTE, 256, 160, cx, height / 2.0F, width, height, 0.0F, SceneFx.alpha(th.deep, 0.92F * dimIn));
         float shake = th.kind == DropScene.Kind.NECRON && t > hit && t < hit + 220 ? (1.0F - (t - hit) / 220.0F) * 5.0F : 0.0F;
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(Mth.sin(t * 0.9F) * shake, Mth.cos(t * 1.3F) * shake);
         g.nextStratum();
         switch (th.kind) {
            case NECRON:
               necronBack(g, th, t, hit, cx, cy, r, out);
            case PHOENIX:
            case EGG:
            case HEART:
            case FROZEN:
            case WARDEN:
            default:
               break;
            case VOID:
               voidBack(g, th, t, hit, cx, cy, r, out);
               break;
            case JUDGEMENT:
               judgementBack(g, th, t, hit, cx, cy, r, out);
         }

         if (stack != null && !stack.isEmpty() && t >= hit) {
            itemLanding(g, th, stack, t, hit, cx, cy, r);
         }

         g.nextStratum();
         switch (th.kind) {
            case NECRON:
               necronFront(g, th, t, hit, cx, cy, r, out);
            case PHOENIX:
            case EGG:
            case HEART:
            case FROZEN:
            case WARDEN:
            default:
               break;
            case VOID:
               voidFront(g, th, t, hit, cx, cy, r, out, width, height);
               break;
            case JUDGEMENT:
               judgementFront(g, th, t, hit, cx, cy, r, out, width, height);
         }

         frame(g, th, t, width, height, out);
         title(g, font, th, heading, item, now, t, hit, cx, cy + r * 0.5F, width, out);
         pose.popMatrix();
         if (flashes && t >= hit && t < hit + 160) {
            float k = 1.0F - (t - hit) / 160.0F;
            g.nextStratum();
            int flash = th.kind == DropScene.Kind.NECRON ? 16777215 : (th.kind == DropScene.Kind.JUDGEMENT ? 15186175 : th.light);
            g.fill(0, 0, width, height, SceneFx.alpha(flash, (th.kind == DropScene.Kind.NECRON ? 0.8F : 0.6F) * k * k));
         }
      }
   }

   private static void itemLanding(GuiGraphicsExtractor g, DropScene.Theme th, ItemStack stack, float t, int hit, float cx, float cy, float r) {
      float size = r * switch (th.kind) {
         case NECRON -> 0.36F;
         case PHOENIX -> 0.3F;
         case EGG, HEART, FROZEN, WARDEN -> 0.36F;
         case VOID -> 0.34F;
         case JUDGEMENT -> 0.36F;
      };
      float dx = 0.0F;
      float k = (t - hit) / 420.0F;
      float rot = 0.0F;
      float y = cy;
      float tilt = 0.0F;
      float scale;
      switch (th.kind) {
         case NECRON:
            scale = 0.3F + 0.7F * SceneFx.outBack(k);
            rot = -0.1F + Mth.sin(t / 700.0F) * 0.03F;
            break;
         case PHOENIX:
         case VOID:
            float in = seg(t, hit, hit + 700);
            scale = 0.08F + 0.92F * SceneFx.outBack(in);
            tilt = -0.22F;
            y = cy - r * 0.18F * (1.0F - SceneFx.outCubic(in));
            if (th.kind == DropScene.Kind.PHOENIX) {
               y += Mth.sin(t / 380.0F) * 2.0F;
            } else {
               scale *= 1.0F + Mth.sin(t / 240.0F) * 0.03F;
            }
            break;
         case EGG:
         case HEART:
         default:
            throw new IllegalStateException();
         case JUDGEMENT:
            float inJ = seg(t, hit, hit + 620);
            scale = 0.1F + 0.9F * SceneFx.outBack(inJ);
            int hop = (int)((t - hit) / 110.0F);
            float wander = (1.0F - SceneFx.outCubic(inJ)) * r * 0.22F;
            if (inJ < 1.0F) {
               dx = (rnd(hop, 61) - 0.5F) * 2.0F * wander;
               y = cy + (rnd(hop, 62) - 0.5F) * 2.0F * wander;
            }

            y += Mth.sin(t / 520.0F) * 1.5F;
            tilt = -0.12F;
      }

      if (!(scale <= 0.0F)) {
         float spinFrom = hit;
         float turns = 2.0F;
         float spin = (1.0F - SceneFx.outCubic(seg(t, spinFrom, spinFrom + 950.0F))) * turns * (float) (Math.PI * 2);
         float yaw = spin
            + Mth.sin(t / 1400.0F)
               * (th.kind != DropScene.Kind.VOID && th.kind != DropScene.Kind.PHOENIX && th.kind != DropScene.Kind.JUDGEMENT ? 0.45F : 0.1F);
         float pitch = 0.22F + tilt + Mth.sin(t / 1900.0F) * 0.05F;
         g.nextStratum();
         if (th.kind == DropScene.Kind.JUDGEMENT && dx != 0.0F) {
            sprite(g, GLOW, 64, 64, cx, cy, size * 1.4F, size * 1.4F, 0.0F, SceneFx.alpha(th.main, 0.35F * (1.0F - seg(t, hit, hit + 620))));
         }

         SceneItem.draw(g, stack, cx + dx, y, size * scale, yaw, pitch, rot);
      }
   }

   private static void necronBack(GuiGraphicsExtractor g, DropScene.Theme th, float t, int hit, float cx, float cy, float r, float out) {
      float arrive = SceneFx.outQuint(seg(t, 150.0F, 1000.0F));
      float pull = (float)Math.pow(seg(t, 1000.0F, hit), 3.0);
      if (t < hit + 60) {
         for (int i = 0; i < 3; i++) {
            float rad = r * (0.34F + i * 0.13F) * (1.6F - 0.6F * arrive) * (1.0F - 0.55F * pull);
            float spin = (i % 2 == 0 ? 1 : -1) * (t / 900.0F + i);
            int c = i == 1 ? th.main : th.light;
            float a = arrive * (1.0F - seg(t, hit, hit + 60)) * out;
            sprite(g, RUNE, 512, 512, cx, cy, rad * 2.27F, rad * 2.27F, spin, SceneFx.alpha(c, a));
         }
      } else {
         float a = 0.3F * seg(t, hit + 200, hit + 800) * out;
         sprite(g, RUNE, 512, 512, cx, cy, r * 1.3F, r * 1.3F, t / 2400.0F, SceneFx.alpha(th.main, a));
         sprite(g, GLOW, 64, 64, cx, cy, r * 1.1F, r * 1.1F, 0.0F, SceneFx.alpha(th.main, 0.22F * seg(t, hit, hit + 300) * out));
      }

      float s = seg(t, hit, hit + 700);
      if (s > 0.0F && s < 1.0F) {
         float d = r * (0.3F + 1.9F * SceneFx.outCubic(s));
         sprite(g, RING, 512, 512, cx, cy, d, d, 0.0F, SceneFx.alpha(th.light, (1.0F - s) * 0.9F * out));
      }
   }

   private static void necronFront(GuiGraphicsExtractor g, DropScene.Theme th, float t, int hit, float cx, float cy, float r, float out) {
      if (!(t < hit)) {
         for (int i = 0; i < 40; i++) {
            if (i % 20 == 0) {
               g.nextStratum();
            }

            float life = seg(t, hit + rnd(i, 1) * 200.0F, hit + 1400 + rnd(i, 2) * 900.0F);
            if (!(life <= 0.0F) && !(life >= 1.0F)) {
               float a = rnd(i, 3) * (float) (Math.PI * 2);
               float sp = r * (0.3F + rnd(i, 4) * 0.75F);
               float o = SceneFx.outCubic(life);
               float x = cx + Mth.cos(a) * sp * o;
               float y = cy + Mth.sin(a) * sp * o - life * r * 0.3F;
               boolean spark = i % 4 == 0;
               float size = spark ? r * 0.05F : r * (0.12F + life * 0.18F);
               int c = spark ? th.main : th.deep;
               sprite(g, GLOW, 64, 64, x, y, size, size, 0.0F, SceneFx.alpha(c, (1.0F - life) * (spark ? 1.0F : 0.75F) * out));
            }
         }
      }
   }

   private static void voidBack(GuiGraphicsExtractor g, DropScene.Theme th, float t, int hit, float cx, float cy, float r, float out) {
      for (int i = 0; i < 80; i++) {
         if (i % 24 == 0) {
            g.nextStratum();
         }

         float st = rnd(i, 1) * 600.0F;
         float k = (float)Math.pow(seg(t, st, hit), 3.0);
         if (!(k <= 0.0F) && !(k >= 1.0F)) {
            float a = rnd(i, 2) * (float) (Math.PI * 2) + k * 2.2F;
            float d = r * (1.1F + rnd(i, 3) * 1.1F) * (1.0F - k);
            float size = 3.0F + rnd(i, 4) * 3.0F;
            sprite(
               g, GLOW, 64, 64, cx + Mth.cos(a) * d, cy + Mth.sin(a) * d * 0.8F, size, size, 0.0F, SceneFx.alpha(i % 4 == 0 ? th.light : th.main, 0.9F * out)
            );
         }
      }

      if (t >= hit) {
         sprite(g, GLOW, 64, 64, cx, cy, r * 1.2F, r * 1.2F, 0.0F, SceneFx.alpha(th.main, 0.35F * seg(t, hit, hit + 200) * out));
         accretion(g, th, t, hit, cx, cy, r, out, false);
         float p = seg(t, hit + 80, hit + 900);
         if (p > 0.0F && p < 1.0F) {
            float d = r * (0.2F + 2.2F * SceneFx.outCubic(p));
            sprite(g, RING, 512, 512, cx, cy, d, d, 0.0F, SceneFx.alpha(th.light, (1.0F - p) * 0.85F * out));
         }
      }
   }

   private static void voidFront(GuiGraphicsExtractor g, DropScene.Theme th, float t, int hit, float cx, float cy, float r, float out, int w, int h) {
      if (t >= hit) {
         accretion(g, th, t, hit, cx, cy, r, out, true);
      }

      g.nextStratum();
      float perimeter = 2.0F * (w + h);

      for (int i = 0; i < 30; i++) {
         float st = rnd(i, 21) * 2600.0F;
         float k = seg(t, st, st + 700.0F + rnd(i, 22) * 500.0F);
         if (!(k <= 0.0F) && !(k >= 1.0F)) {
            float[] from = onEdge(rnd(i, 23) * perimeter, w, h);
            float pull = k * k * k;
            float swirl = (1.0F - pull) * 0.9F;
            float dx = from[0] - cx;
            float dy = from[1] - cy;
            float x = cx + (dx * Mth.cos(swirl) - dy * Mth.sin(swirl)) * (1.0F - pull);
            float y = cy + (dx * Mth.sin(swirl) + dy * Mth.cos(swirl)) * (1.0F - pull);
            sprite(g, GLOW, 64, 64, x, y, 4.0F, 4.0F, 0.0F, SceneFx.alpha(i % 3 == 0 ? th.light : th.main, Mth.sin(k * (float) Math.PI) * out));
         }
      }
   }

   private static void accretion(GuiGraphicsExtractor g, DropScene.Theme th, float t, int hit, float cx, float cy, float r, float out, boolean near) {
      float open = SceneFx.outBack(seg(t, hit, hit + 500));
      float spin = t / 500.0F;
      int n = 56;

      for (int i = 0; i < n; i++) {
         if (i % 24 == 0) {
            g.nextStratum();
         }

         float a = (float)i / n * (float) (Math.PI * 2) + spin;
         if (Mth.sin(a) > 0.0F == near) {
            float bright = 0.35F + 0.65F * (Mth.cos(a - spin * 0.3F) + 1.0F) / 2.0F;
            float x = cx + Mth.cos(a) * r * 0.55F * open;
            float y = cy + Mth.sin(a) * r * 0.55F * 0.3F * open;
            sprite(g, GLOW, 64, 64, x, y, r * 0.09F, r * 0.09F, 0.0F, SceneFx.alpha(th.main, 0.7F * bright * out));
            if (i % 2 == 0) {
               sprite(g, GLOW, 64, 64, x, y, r * 0.03F, r * 0.03F, 0.0F, SceneFx.alpha(th.light, bright * out));
            }
         }
      }
   }

   private static void judgementBack(GuiGraphicsExtractor g, DropScene.Theme th, float t, int hit, float cx, float cy, float r, float out) {
      g.nextStratum();

      for (int i = 0; i < 10; i++) {
         float open = seg(t, 120 + i * 70, 320 + i * 70);
         float gone = seg(t, hit - 220 + rnd(i, 71) * 120.0F, hit - 60 + rnd(i, 71) * 120.0F);
         float a = open * (1.0F - gone) * out;
         if (!(a <= 0.0F)) {
            float ang = rnd(i, 72) * (float) (Math.PI * 2);
            float d = r * (0.95F + rnd(i, 73) * 0.7F);
            float x = cx + Mth.cos(ang) * d;
            float y = cy + Mth.sin(ang) * d * 0.7F;
            float blink = Mth.sin(t / 260.0F + i * 1.9F) > 0.93F ? 0.15F : 1.0F;
            float look = Mth.sin(t / 700.0F + i) * r * 0.006F;
            float gap = r * 0.055F;
            float ew = r * 0.05F;
            float eh = r * 0.016F * blink;

            for (int s = -1; s <= 1; s += 2) {
               float ex = x + s * gap / 2.0F + look;
               sprite(g, GLOW, 64, 64, ex, y, ew * 3.0F, ew * 2.0F, 0.0F, SceneFx.alpha(th.main, 0.45F * a));
               g.fill(
                  Math.round(ex - ew / 2.0F), Math.round(y - eh / 2.0F), Math.round(ex + ew / 2.0F), Math.round(y + eh / 2.0F) + 1, SceneFx.alpha(15910143, a)
               );
            }
         }
      }

      for (int ix = 0; ix < 70; ix++) {
         if (ix % 24 == 0) {
            g.nextStratum();
         }

         float st = rnd(ix, 74) * 700.0F;
         float k = (float)Math.pow(seg(t, st, hit), 2.2);
         if (!(k <= 0.0F) && !(k >= 1.0F)) {
            float a = rnd(ix, 75) * (float) (Math.PI * 2) - k * 1.6F;
            float d = r * (1.2F + rnd(ix, 76) * 0.9F) * (1.0F - k);
            float size = 2.5F + rnd(ix, 77) * 3.0F;
            sprite(
               g,
               GLOW,
               64,
               64,
               cx + Mth.cos(a) * d,
               cy + Mth.sin(a) * d * 0.75F,
               size,
               size,
               0.0F,
               SceneFx.alpha(ix % 6 == 0 ? th.light : th.main, 0.85F * out)
            );
         }
      }

      float pillar = seg(t, hit - 260, hit) * (1.0F - seg(t, hit, hit + 380));
      if (pillar > 0.0F) {
         g.nextStratum();
         sprite(g, GLOW, 64, 64, cx, cy - r * 0.2F, r * 0.5F, r * 3.2F, 0.0F, SceneFx.alpha(th.main, 0.55F * pillar * out));
         sprite(g, GLOW, 64, 64, cx, cy - r * 0.2F, r * 0.16F, r * 3.0F, 0.0F, SceneFx.alpha(15915263, 0.8F * pillar * out));
      }

      if (!(t < hit)) {
         float seal = SceneFx.outCubic(seg(t, hit, hit + 700));
         g.nextStratum();
         sprite(g, GLOW, 64, 64, cx, cy, r * 1.3F, r * 1.3F, 0.0F, SceneFx.alpha(th.main, 0.3F * seal * out));
         sprite(
            g,
            RUNE,
            512,
            512,
            cx,
            cy,
            r * 1.45F * (1.3F - 0.3F * seal),
            r * 1.45F * (1.3F - 0.3F * seal),
            t / 2600.0F,
            SceneFx.alpha(th.light, 0.55F * seal * out)
         );
         sprite(g, RUNE, 512, 512, cx, cy, r * 1.05F, r * 1.05F, -t / 1800.0F + 1.0F, SceneFx.alpha(th.main, 0.5F * seal * out));
         float s = seg(t, hit, hit + 750);
         if (s > 0.0F && s < 1.0F) {
            float d = r * (0.3F + 2.2F * SceneFx.outCubic(s));
            sprite(g, RING, 512, 512, cx, cy, d, d, 0.0F, SceneFx.alpha(th.main, (1.0F - s) * out));
            sprite(g, RING, 512, 512, cx, cy, d * 0.82F, d * 0.82F, 0.0F, SceneFx.alpha(th.light, (1.0F - s) * 0.7F * out));
         }
      }
   }

   private static void judgementFront(GuiGraphicsExtractor g, DropScene.Theme th, float t, int hit, float cx, float cy, float r, float out, int w, int h) {
      if (!(t < hit)) {
         for (int i = 0; i < 46; i++) {
            if (i % 24 == 0) {
               g.nextStratum();
            }

            float st = hit + rnd(i, 81) * 2200.0F;
            float life = seg(t, st, st + 900.0F + rnd(i, 82) * 600.0F);
            if (!(life <= 0.0F) && !(life >= 1.0F)) {
               float a = rnd(i, 83) * (float) (Math.PI * 2);
               float d = r * (0.12F + rnd(i, 84) * 0.3F) + life * r * 0.35F;
               float x = cx + Mth.cos(a) * d;
               float y = cy + Mth.sin(a) * d * 0.6F - life * r * 0.55F;
               float size = 2.0F + rnd(i, 85) * 2.5F;
               sprite(g, GLOW, 64, 64, x, y, size * 2.0F, size * 2.0F, 0.0F, SceneFx.alpha(th.main, 0.4F * (1.0F - life) * out));
               g.fill(Math.round(x), Math.round(y), Math.round(x) + 1, Math.round(y) + 1, SceneFx.alpha(15780095, (1.0F - life) * out));
            }
         }

         g.nextStratum();

         for (int i = 0; i < 8; i++) {
            float tw = Mth.sin(t / 260.0F + i * 2.4F);
            if (!(tw <= 0.0F)) {
               float ang = i / 8.0F * (float) (Math.PI * 2) + t / 2600.0F;
               float x = cx + Mth.cos(ang) * r * 0.7F;
               float y = cy + Mth.sin(ang) * r * 0.7F;
               float sz = r * 0.045F * (0.6F + tw);
               sprite(g, GLOW, 64, 64, x, y, sz * 2.0F, sz * 2.0F, 0.0F, SceneFx.alpha(th.light, tw * tw * 0.7F * out));
               int ix = Math.round(x);
               int iy = Math.round(y);
               int is = Math.round(sz);
               g.fill(ix, iy - is, ix + 1, iy + is, SceneFx.alpha(16777215, tw * tw * out));
               g.fill(ix - is, iy, ix + is, iy + 1, SceneFx.alpha(16777215, tw * tw * out));
            }
         }
      }
   }

   private static void frame(GuiGraphicsExtractor g, DropScene.Theme th, float t, int w, int h, float out) {
      float q = SceneFx.outQuint(seg(t, 100.0F, 900.0F)) * out;
      if (!(q <= 0.0F)) {
         int inset = 2;
         int depth = 24;
         float breathe = 0.6F + 0.2F * Mth.sin(t / 420.0F);
         g.nextStratum();
         Matrix3x2fStack pose = g.pose();

         for (int side = 0; side < 4; side++) {
            int len = side % 2 == 0 ? w : h;
            pose.pushMatrix();
            switch (side) {
               case 1:
                  pose.translate(w, 0.0F);
                  pose.rotate((float) (Math.PI / 2));
                  break;
               case 2:
                  pose.translate(w, h);
                  pose.rotate((float) Math.PI);
                  break;
               case 3:
                  pose.translate(0.0F, h);
                  pose.rotate((float) (Math.PI * 3.0 / 2.0));
            }

            int from = inset + Math.round(depth * 10 / 64.0F);
            int span = len - 2 * from;
            int shown = Math.round(span * q);
            int x = from + (span - shown) / 2;
            if (shown > 0) {
               blit(g, LINE, x, inset, shown, depth, 16, 64, SceneFx.alpha(th.main, breathe * q));
               blit(g, LINE, x, inset, shown, depth, 16, 64, SceneFx.alpha(th.light, 0.85F * q));
            }

            pose.popMatrix();
         }
      }
   }

   private static void title(
      GuiGraphicsExtractor g, Font font, DropScene.Theme th, String heading, String item, long now, float t, int hit, float cx, float y, int w, float out
   ) {
      float start = hit + 250;
      float tt = seg(t, start, start + 1000.0F);
      if (!(tt <= 0.0F)) {
         String name = item.toUpperCase(Locale.ROOT);
         int spacing = 1;
         int total = -spacing;

         for (int i = 0; i < name.length(); i++) {
            total += font.width(String.valueOf(name.charAt(i))) + spacing;
         }

         float scale = Math.min(3.0F, w * 0.8F / Math.max(1, total));
         g.nextStratum();
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(cx, y);
         pose.scale(scale, scale);
         float x = -total / 2.0F;

         for (int i = 0; i < name.length(); i++) {
            String ch = String.valueOf(name.charAt(i));
            int cw = font.width(ch);
            float k = SceneFx.outCubic(seg(tt, i * 0.04F, i * 0.04F + 0.35F));
            if (k > 0.0F) {
               int ix = Math.round(x);
               int iy = Math.round((1.0F - k) * 6.0F);
               int base = th.light;
               if (th.kind == DropScene.Kind.VOID) {
                  int off = Math.round((1.0F - SceneFx.outQuint(seg(tt, 0.1F, 0.7F))) * 4.0F);
                  if (off > 0) {
                     SceneFx.text(g, font, ch, ix - off, iy, SceneFx.alpha(16723566, 0.7F * k * out));
                     SceneFx.text(g, font, ch, ix + off, iy, SceneFx.alpha(3073791, 0.7F * k * out));
                  }
               }

               int glow = SceneFx.alpha(th.main, 0.28F * k * out);
               SceneFx.text(g, font, ch, ix - 1, iy, glow);
               SceneFx.text(g, font, ch, ix + 1, iy, glow);
               SceneFx.text(g, font, ch, ix, iy - 1, glow);
               SceneFx.text(g, font, ch, ix, iy + 1, glow);
               SceneFx.text(g, font, ch, ix, iy, SceneFx.alpha(base, k * out));
            }

            x += cw + spacing;
         }

         pose.popMatrix();
         float s = SceneFx.outCubic(seg(tt, 0.35F, 0.9F));
         if (!(s <= 0.0F)) {
            int sub = th.main;
            pose.pushMatrix();
            pose.translate(cx, y + 12.0F * scale);
            pose.scale(1.25F, 1.25F);
            g.text(font, heading, -font.width(heading) / 2, 0, SceneFx.alpha(sub, s * out));
            int gap = font.width(heading) / 2 + 6;
            int reach = Math.round(48.0F * s);

            for (int i = 0; i < 12; i++) {
               float f = 1.0F - i / 12.0F;
               int a = gap + reach * i / 12;
               int b = gap + reach * (i + 1) / 12;
               if (b > a) {
                  g.fill(-b, 3, -a, 4, SceneFx.alpha(sub, 0.9F * f * f * s * out));
                  g.fill(a, 3, b, 4, SceneFx.alpha(sub, 0.9F * f * f * s * out));
               }
            }

            pose.popMatrix();
         }
      }
   }

   private static void sprite(GuiGraphicsExtractor g, Identifier tex, int tw, int th, float x, float y, float w, float h, float rot, int colour) {
      if (colour >>> 24 != 0 && !(w <= 0.0F) && !(h <= 0.0F)) {
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(x, y);
         if (rot != 0.0F) {
            pose.rotate(rot);
         }

         pose.scale(w / tw, h / th);
         blit(g, tex, -tw / 2, -th / 2, tw, th, tw, th, colour);
         pose.popMatrix();
      }
   }

   private static void blit(GuiGraphicsExtractor g, Identifier tex, int x, int y, int w, int h, int tw, int th, int colour) {
      if (colour >>> 24 != 0) {
         g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0F, 0.0F, w, h, tw, th, tw, th, colour);
      }
   }

   private static float seg(float t, float a, float b) {
      return Mth.clamp((t - a) / (b - a), 0.0F, 1.0F);
   }

   private static float rnd(int i, int salt) {
      int h = i * -1640531535 + salt * -2048144789;
      h ^= h >>> 15;
      h *= 739982445;
      h ^= h >>> 12;
      h *= 695872825;
      h ^= h >>> 15;
      return (h & 16777215) / 1.6777216E7F;
   }

   private static float[] onEdge(float p, float w, float h) {
      if (p < w) {
         return new float[]{p, 0.0F};
      } else if ((p = p - w) < h) {
         return new float[]{w, p};
      } else {
         float var4;
         return (var4 = p - h) < w ? new float[]{w - var4, h} : new float[]{0.0F, h - (var4 - w)};
      }
   }

   static enum Kind {
      NECRON,
      PHOENIX,
      EGG,
      VOID,
      HEART,
      JUDGEMENT,
      FROZEN,
      WARDEN;
   }

   record Theme(DropScene.Kind kind, int main, int light, int deep) {
   }
}
