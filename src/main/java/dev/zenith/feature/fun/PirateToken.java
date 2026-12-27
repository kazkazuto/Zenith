package dev.zenith.feature.fun;

import dev.zenith.Config;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Meow;
import dev.zenith.feature.Cosmetics;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Quads;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import org.joml.Matrix3x2fStack;

public final class PirateToken {
   public static final int ODDS = 137500;
   public static final int[] BOOSTS = new int[]{1, 2, 5, 10, 25, 50, 100, 1000, 10000};
   private static final long LENGTH = 6200L;
   private static final Random RANDOM = new Random();
   private static final Sfx SFX = new Sfx();
   private static final Sfx RUSH = new Sfx();
   private static long startedAt = -1L;
   private static final FxVideo VIDEO = new FxVideo("pirate_token_v1.zip", 960, 540, 30);
   private static final SoundEvent VIDEO_SOUND = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("zenith", "pirate_token"));
   private static boolean video;
   private static SoundInstance playing;
   public static long fixedT = -1L;
   private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("zenith", "textures/gui/pirate_token.png");
   private static final float[][] SPARKS = new float[70][4];
   private static final String[] SKULL = new String[]{
      "...XXXXX...",
      "..XXXXXXX..",
      ".XXXXXXXXX.",
      ".XX..X..XX.",
      ".XX..X..XX.",
      ".XXXX.XXXX.",
      "..XXXXXXX..",
      "..X.X.X.X..",
      "...XXXXX...",
      "X.........X",
      ".XX.....XX.",
      "...XX.XX...",
      ".....X.....",
      "...XX.XX...",
      ".XX.....XX.",
      "X.........X"
   };

   public static int odds() {
      return Math.max(1, Math.round(137500.0F / Math.max(1, Config.get().pirateBoost)));
   }

   private PirateToken() {
   }

   public static void init() {
      ZenithChannel.listen("kill", kill -> {
         if (Config.get().pirateToken && !TestMode.running() && RANDOM.nextInt(odds()) == 0) {
            Minecraft.getInstance().execute(() -> {
               find();
               if (Config.get().pirateBoost <= 1) {
                  Cosmetics.unlock("pirate");
                  TokenBoard.found();
               }
            });
         }
      });
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("zenith", "pirate_token"), (g, d) -> draw(g));
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (Config.get().pirateToken && Config.get().pirateTokenAnimation) {
            VIDEO.ready();
         }
      });
   }

   public static void find() {
      long now = Util.getMillis();
      startedAt = now;

      for (float[] s : SPARKS) {
         s[0] = RANDOM.nextFloat();
         s[1] = 0.4F + RANDOM.nextFloat();
         s[2] = RANDOM.nextFloat();
         s[3] = 1 + RANDOM.nextInt(3);
      }

      video = Config.get().pirateTokenAnimation && VIDEO.ready();
      Minecraft mc0 = Minecraft.getInstance();
      if (video) {
         VIDEO.reset();
         SFX.stop();
         if (playing != null) {
            mc0.getSoundManager().stop(playing);
         }

         playing = SimpleSoundInstance.forUI(VIDEO_SOUND, 1.0F, 1.0F);
         mc0.getSoundManager().play(playing);
      } else {
         SFX.start(
            now,
            List.of(
               new Sfx.Cue(0L, SoundEvents.CHEST_OPEN, 0.8F, 1.0F),
               new Sfx.Cue(0L, SoundEvents.BEACON_ACTIVATE, 1.6F, 0.7F),
               new Sfx.Cue(250L, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 1.0F),
               new Sfx.Cue(420L, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 1.0F),
               new Sfx.Cue(590L, SoundEvents.AMETHYST_BLOCK_CHIME, 1.25F, 1.0F),
               new Sfx.Cue(760L, SoundEvents.AMETHYST_BLOCK_CHIME, 1.5F, 1.0F),
               new Sfx.Cue(900L, SoundEvents.TOTEM_USE, 1.25F, 0.8F),
               new Sfx.Cue(900L, (SoundEvent)SoundEvents.ARMOR_EQUIP_GOLD.value(), 0.7F, 1.0F),
               new Sfx.Cue(1000L, Meow.mode() ? Meow.SOUND : SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F),
               new Sfx.Cue(1150L, (SoundEvent)SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, 0.8F),
               new Sfx.Cue(1300L, (SoundEvent)SoundEvents.NOTE_BLOCK_BELL.value(), 1.26F, 0.8F),
               new Sfx.Cue(1450L, (SoundEvent)SoundEvents.NOTE_BLOCK_BELL.value(), 1.5F, 0.8F),
               new Sfx.Cue(1600L, (SoundEvent)SoundEvents.NOTE_BLOCK_CHIME.value(), 2.0F, 0.8F),
               new Sfx.Cue(1700L, SoundEvents.PLAYER_LEVELUP, 1.2F, 0.7F),
               new Sfx.Cue(2400L, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.6F, 0.6F),
               new Sfx.Cue(3300L, SoundEvents.AMETHYST_CLUSTER_BREAK, 1.8F, 0.5F),
               new Sfx.Cue(5600L, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6F, 0.6F)
            )
         );
      }

      long boom = video ? 1500L : 900L;
      List<Sfx.Cue> rush = new ArrayList<>(
         List.of(
            new Sfx.Cue(boom, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0F, 1.0F),
            new Sfx.Cue(boom, SoundEvents.TOTEM_USE, 1.1F, 0.6F),
            new Sfx.Cue(boom + 60L, SoundEvents.FIREWORK_ROCKET_BLAST, 1.2F, 1.0F),
            new Sfx.Cue(boom + 200L, SoundEvents.PLAYER_LEVELUP, 1.0F, 0.8F),
            new Sfx.Cue(boom + 2100L, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.1F, 0.9F),
            new Sfx.Cue(boom + 2200L, SoundEvents.PLAYER_LEVELUP, 1.3F, 0.7F)
         )
      );

      for (int b = 0; b < 10; b++) {
         rush.add(
            new Sfx.Cue(
               boom + 120L + b * 420L, b % 2 == 0 ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.FIREWORK_ROCKET_LARGE_BLAST_FAR, 0.9F + b * 0.04F, 0.8F
            )
         );
         rush.add(new Sfx.Cue(boom + 520L + b * 420L, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.0F + b % 3 * 0.1F, 0.6F));
      }

      for (int c = 0; c < 14; c++) {
         rush.add(new Sfx.Cue(boom + 300L + c * 260L, (SoundEvent)SoundEvents.ARMOR_EQUIP_GOLD.value(), 1.2F + c % 4 * 0.15F, 0.35F));
      }

      rush.sort(Comparator.comparingLong(Sfx.Cue::at));
      RUSH.start(now, rush);
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null) {
         mc.player
            .sendSystemMessage(
               Component.literal(
                  "§6§l✦ PIRATE TOKEN! §r§eYou found a §6§lPirate Token§r§e! §7(1 in "
                     + String.format("%,d", odds())
                     + (Config.get().pirateBoost > 1 ? ", your " + Config.get().pirateBoost + "x boost: just for fun, it doesn't count" : "")
                     + ")"
               )
            );
      }
   }

   public static void stop() {
      startedAt = -1L;
      SFX.stop();
      RUSH.stop();
      if (playing != null) {
         Minecraft.getInstance().getSoundManager().stop(playing);
      }

      playing = null;
   }

   public static boolean showing() {
      return startedAt >= 0L && Util.getMillis() - startedAt < (video ? VIDEO.lengthMs() : 6200L);
   }

   private static float clamp01(float v) {
      return Math.max(0.0F, Math.min(1.0F, v));
   }

   private static float outBack(float t) {
      float c1 = 1.70158F;
      float c3 = c1 + 1.0F;
      return 1.0F + c3 * (float)Math.pow(t - 1.0F, 3.0) + c1 * (float)Math.pow(t - 1.0F, 2.0);
   }

   private static float outCubic(float t) {
      return 1.0F - (float)Math.pow(1.0F - t, 3.0);
   }

   static void draw(GuiGraphicsExtractor g) {
      if (startedAt >= 0L) {
         long now = Util.getMillis();
         long t = fixedT >= 0L ? fixedT : now - startedAt;
         if (fixedT < 0L) {
            SFX.tick(now);
            RUSH.tick(now);
         }

         long len = video ? VIDEO.lengthMs() : 6200L;
         long boom = video ? 1500L : 900L;
         if (t >= len) {
            startedAt = -1L;
         } else {
            float[] shake = GoldRush.shake(t, boom);
            Matrix3x2fStack pose0 = g.pose();
            pose0.pushMatrix();
            pose0.translate(shake[0], shake[1]);

            try {
               if (video) {
                  int a = t > len - 500L ? Math.round((float)(255L * (len - t)) / 500.0F) : 255;
                  VIDEO.draw(g, t, a, fixedT >= 0L);
               } else {
                  drawn(g, t);
               }

               GoldRush.draw(g, t, boom, len, odds());
            } finally {
               pose0.popMatrix();
            }
         }
      }
   }

   private static void drawn(GuiGraphicsExtractor g, long t) {
      Minecraft mc = Minecraft.getInstance();
      Font font = mc.font;
      int w = g.guiWidth();
      int h = g.guiHeight();
      int cx = w / 2;
      int cy = h / 2 - 10;
      float out = t > 5500L ? (float)(6200L - t) / 700.0F : 1.0F;
      float in = clamp01((float)t / 350.0F);
      Quads rays = new Quads(38 + (t > 850L ? 2 * Math.min(w, h) : 0));
      Draw.rect(rays, 0, 0, w, h, Anim.withAlpha(-16379617, 0.62F * in * out));

      for (int i = 0; i < 24; i++) {
         float k = i / 24.0F;
         Draw.rect(rays, 0, h - Math.round(h * 0.5F * (k + 1.0F) / 24.0F * 12.0F), w, Math.max(1, h / 48), Anim.withAlpha(-19680, 0.025F * (1.0F - k) * in * out));
      }

      if (t < 1400L) {
         float b = t < 900L ? clamp01((float)t / 300.0F) : 1.0F - (float)(t - 900L) / 500.0F;

         for (int i = -6; i <= 6; i++) {
            float a = (1.0F - Math.abs(i) / 7.0F) * 0.45F * b * out;
            Draw.rect(rays, cx + i * 3 - 1, 0, 3, h, Anim.withAlpha(i == 0 ? -1 : -11443, a));
         }
      }

      float rise = outBack(clamp01((float)(t - 150L) / 800.0F));
      int coinY = Math.round(h + 60 + (cy - (h + 60)) * rise);
      int radius = Math.round(Math.min(w, h) * 0.17F * (0.35F + 0.65F * outCubic(clamp01((float)(t - 150L) / 800.0F))));
      double spin = t < 950L ? t / 1000.0 * 26.0 : 24.7 + (t - 950L) / 1000.0 * 1.4;
      float face = (float)Math.cos(spin);
      if (t > 850L) {
         float ra = clamp01((float)(t - 850L) / 400.0F) * out;
         double turn = t / 2600.0;

         for (int r = 0; r < 16; r++) {
            double a = turn + r * Math.PI * 2.0 / 16.0;
            int len = Math.round(radius * (r % 2 == 0 ? 3.1F : 2.3F));

            for (int d = radius + 4; d < len; d += 3) {
               float fall = 1.0F - (float)(d - radius) / (len - radius);
               int x = cx + (int)Math.round(Math.cos(a) * d);
               int y = coinY + (int)Math.round(Math.sin(a) * d);
               int s = 2 + Math.round(fall * 3.0F);
               Draw.rect(rays, x - s / 2, y - s / 2, s, s, Anim.withAlpha(r % 2 == 0 ? -7558 : -19154, 0.35F * fall * ra));
            }
         }

         rays.draw(g);
         for (int k = 6; k >= 1; k--) {
            int rr = radius + k * 6;
            Draw.circle(g, cx, coinY, rr, Anim.withAlpha(-14006, 0.05F * ra));
         }
      } else {
         rays.draw(g);
      }

      token(g, cx, coinY, radius, face, t, out);
      if (t > 880L && t < 1250L) {
         float f = 1.0F - (float)(t - 880L) / 370.0F;
         Draw.rect(g, 0, 0, w, h, Anim.withAlpha(-3390, 0.55F * f * f));
      }

      if (t > 900L) {
         float sa = clamp01((float)(t - 900L) / 300.0F) * out;

         Quads sparks = new Quads(SPARKS.length * 3);
         for (float[] s : SPARKS) {
            float life = ((float)(t - 900L) / 2600.0F * s[1] + s[2]) % 1.0F;
            int x = Math.round(s[0] * w + (float)Math.sin((float)t / 400.0F + s[2] * 9.0F) * 6.0F);
            int y = Math.round(h - life * (h + 20));
            float tw = (float)Math.abs(Math.sin((float)t / 120.0F + s[2] * 20.0F));
            int sz = Math.round(s[3]);
            int col = Anim.withAlpha(tw > 0.7F ? -1 : -11443, sa * (1.0F - life) * (0.4F + 0.6F * tw));
            Draw.rect(sparks, x, y, sz, sz, col);
            if (tw > 0.85F) {
               Draw.rect(sparks, x - 2, y + sz / 2, sz + 4, 1, col);
               Draw.rect(sparks, x + sz / 2, y - 2, 1, sz + 4, col);
            }
         }
         sparks.draw(g);
      }

      if (t > 1000L) {
         float p = outBack(clamp01((float)(t - 1000L) / 450.0F));
         float a = clamp01((float)(t - 1000L) / 200.0F) * out;
         Matrix3x2fStack pose = g.pose();
         int ty = coinY + radius + 18;
         pose.pushMatrix();
         pose.translate(cx, ty);
         float sc = 2.6F * p;
         pose.scale(sc, sc);
         String title = "PIRATE TOKEN!";
         int tw = font.width(title);
         Draw.text(g, font, title, -tw / 2 + 1, 1, Anim.withAlpha(-10867200, a));
         int x = -tw / 2;

         for (int i = 0; i < title.length(); i++) {
            String ch = title.substring(i, i + 1);
            float wave = (float)Math.sin(t / 180.0 - i * 0.55) * 0.5F + 0.5F;
            Draw.text(g, font, ch, x, 0, Anim.withAlpha(Anim.lerpColor(-19712, -2360, wave), a));
            x += font.width(ch);
         }

         pose.popMatrix();
         float b = clamp01((float)(t - 1400L) / 300.0F) * out;
         Draw.textCentered(g, font, "You found treasure!", cx, ty + 30, Anim.withAlpha(-1, b));
         Draw.textCentered(g, font, "1 in " + String.format("%,d", odds()), cx, ty + 42, Anim.withAlpha(-11443, b));
      }
   }

   private static void token(GuiGraphicsExtractor g, int cx, int cy, int r, float face, long t, float out) {
      float squash = Math.max(0.06F, Math.abs(face));
      int size = Math.round(r * 2.5F);
      int w = Math.max(2, Math.round(size * squash));
      float light = 0.55F + 0.45F * squash;
      int c = (int)(light * 255.0F);
      int tint = Math.round(out * 255.0F) << 24 | c << 16 | c << 8 | c;
      g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, cx - w / 2, cy - size / 2, 0.0F, 0.0F, w, size, 256, 256, 256, 256, tint);
      if (t > 1100L) {
         float s = (float)((t - 1100L) % 1800L) / 600.0F;
         if (s < 1.0F) {
            int gr = Math.round(size * 0.24F * squash);
            int sx = Math.round(cx - gr + s * gr * 2.0F);

            Quads shine = new Quads(size / 2 + 1);
            for (int dy = -Math.round(size * 0.24F); dy <= Math.round(size * 0.24F); dy++) {
               float k = dy / (size * 0.24F);
               int half = Math.round((float)Math.sqrt(Math.max(0.0F, 1.0F - k * k)) * gr);
               int x = sx + dy / 3;
               if (x > cx - half && x < cx + half - 2) {
                  Draw.rect(shine, x, cy + dy, 2, 1, Anim.withAlpha(-1, 0.45F * out));
               }
            }
            shine.draw(g);
         }
      }
   }

   private static void coin(GuiGraphicsExtractor g, int cx, int cy, int r, float face, long t, float out) {
      float squash = Math.max(0.08F, Math.abs(face));
      boolean back = face < 0.0F;

      for (int dy = -r; dy <= r; dy++) {
         float k = (float)dy / r;
         int half = Math.round((float)Math.sqrt(Math.max(0.0F, 1.0F - k * k)) * r * squash);
         int edge = Math.round((1.0F - squash) * r * 0.16F);
         if (edge > 0) {
            Draw.rect(g, cx - half - (back ? 0 : edge), cy + dy, half * 2 + edge, 1, Anim.withAlpha(-7710200, out));
         }

         int rim = Math.max(1, Math.round(r * 0.12F * squash));
         Draw.rect(g, cx - half, cy + dy, half * 2, 1, Anim.withAlpha(-3634670, out));
         float inner = (float)Math.sqrt(Math.max(0.0F, 1.0F - k * k * (r * r) / ((r - r * 0.12F) * (r - r * 0.12F))));
         int ih = Math.round(inner * (r - r * 0.12F) * squash);
         if (Math.abs(dy) < r - r * 0.12F) {
            int col = Anim.lerpColor(-6528, -1465830, (k + 1.0F) / 2.0F);
            Draw.rect(g, cx - ih, cy + dy, ih * 2, 1, Anim.withAlpha(col, out));
            if (rim > 0 && Math.abs(dy) % 3 == 0 && ih > 2) {
               Draw.rect(g, cx - half, cy + dy, Math.max(1, half - ih), 1, Anim.withAlpha(-11443, out * 0.6F));
            }
         }
      }

      if (squash > 0.25F) {
         int rows = SKULL.length;
         int cols = SKULL[0].length();
         float px = r * 1.1F / rows;

         for (int y = 0; y < rows; y++) {
            for (int x = 0; x < cols; x++) {
               if (SKULL[y].charAt(x) == 'X') {
                  float fx = (x - cols / 2.0F) * px * squash * (back ? -1 : 1);
                  float fy = (y - rows / 2.0F) * px;
                  Draw.rect(
                     g,
                     Math.round(cx + fx),
                     Math.round(cy + fy),
                     Math.max(1, Math.round(px * squash) + 1),
                     Math.round(px) + 1,
                     Anim.withAlpha(-9748731, out * Math.min(1.0F, (squash - 0.25F) * 3.0F))
                  );
               }
            }
         }
      }

      if (t > 1100L) {
         float s = (float)((t - 1100L) % 1800L) / 600.0F;
         if (s < 1.0F) {
            int sx = Math.round(cx - r * squash + s * r * 2.0F * squash);

            for (int dy = -r; dy <= r; dy++) {
               float kx = (float)dy / r;
               int halfx = Math.round((float)Math.sqrt(Math.max(0.0F, 1.0F - kx * kx)) * r * squash);
               int xx = sx + dy / 2;
               if (xx > cx - halfx && xx < cx + halfx - 3) {
                  Draw.rect(g, xx, cy + dy, 3, 1, Anim.withAlpha(-1, 0.55F * out));
               }
            }
         }
      }
   }
}
