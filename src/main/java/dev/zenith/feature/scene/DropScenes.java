package dev.zenith.feature.scene;

import dev.zenith.Config;
import dev.zenith.channel.ZenithLine;
import dev.zenith.core.Chat;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.price.Market;
import dev.zenith.feature.price.PriceMath;
import dev.zenith.profile.Catalog;
import dev.zenith.profile.ItemData;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

public final class DropScenes {
   private static DropScene.Theme scene;
   private static String heading = "";
   private static String item = "";
   private static long startedAt;
   private static long until;
   private static long soundUpTo;
   private static long nextPriceCheck;
   private static String medianLabel = "";
   private static final int LEAD = 700;
   private static final int CLEAR = 400;
   private static final int SUSPENSE = 1700;
   private static final int[] BEATS = new int[]{120, 620, 1060, 1420};
   private static final long PLAYED = 45000L;
   private static int lead = 700;
   private static int beats;
   private static boolean early;
   private static Set<Integer> secretEntities = Set.of();
   private static final List<Component> SECRET_LINES = new ArrayList<>();
   private static Supplier<ItemStack> stack = () -> ItemStack.EMPTY;

   private DropScenes() {
   }

   public static void init() {
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (!SECRET_LINES.isEmpty() && !secret()) {
            List<Component> held = List.copyOf(SECRET_LINES);
            SECRET_LINES.clear();
            held.forEach(Chat::show);
         }

         if (scene != null && !showing()) {
            stop();
         } else if (scene != null && scene.kind() == DropScene.Kind.PHOENIX) {
            PhoenixDropEffect.tick(mc, (float)(System.currentTimeMillis() - startedAt) / 1000.0F);
         }
      });
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, mc) -> {
         stop();
         SECRET_LINES.clear();
      });
      Chat.hold((line, hidden) -> {
         if (!hidden && secret() && !ZenithLine.marked(line.text()) && line.text().toLowerCase(Locale.ROOT).contains(item.toLowerCase(Locale.ROOT))) {
            SECRET_LINES.add(line.component());
            return true;
         } else {
            return false;
         }
      });
      PictureInPictureRendererRegistry.register(ctx -> new SceneItem.Renderer(ctx.minecraft().renderBuffers().bufferSource()));
   }

   public static boolean has(String itemName) {
      Config c = Config.get();
      DropScene.Theme th = DropScene.pick(itemName);
      if (c.dropScenes && th != null) {
         return switch (th.kind()) {
            case NECRON -> c.sceneNecron;
            case PHOENIX -> c.scenePhoenix;
            case EGG -> c.sceneEgg;
            case VOID -> c.sceneVoid;
            case HEART -> c.sceneHeart;
            case JUDGEMENT -> c.sceneJudgement;
            case FROZEN -> c.sceneFrozen;
            case WARDEN -> c.sceneWarden;
         };
      } else {
         return false;
      }
   }

   public static void start(String tier, String itemName, Supplier<ItemStack> landed) {
      start(tier, itemName, landed, 700);
   }

   public static void suspense(String itemName, Supplier<ItemStack> landed, Set<Integer> entities) {
      start("", itemName, landed, 1700);
      secretEntities = entities;
      early = true;
   }

   private static boolean secret() {
      return showing() && lead == 1700 && System.currentTimeMillis() < startedAt + DropScene.shownAt(scene);
   }

   public static boolean hides(int entity) {
      return !secretEntities.isEmpty() && secretEntities.contains(entity) && secret();
   }

   static void beforePickup() {
      early = true;
   }

   public static boolean played(String itemName) {
      return early && itemName.equalsIgnoreCase(item) && System.currentTimeMillis() - startedAt < 45000L;
   }

   private static void start(String tier, String itemName, Supplier<ItemStack> landed, int leadIn) {
      stop();
      lead = leadIn;
      beats = 0;
      early = false;
      secretEntities = Set.of();
      scene = DropScene.pick(itemName);
      if (scene != null) {
         if (scene.kind() == DropScene.Kind.PHOENIX) {
            PhoenixDropEffect.startInFrontOfPlayer();
         }

         MediaPause.begin();
         heading = DropScene.heading(tier);
         item = itemName;
         stack = landed;
         startedAt = System.currentTimeMillis() + lead;
         until = startedAt + DropScene.length(scene);
         soundUpTo = -1L;
         nextPriceCheck = 0L;
         medianLabel = "";
      }
   }

   public static void retitle(String tier) {
      if (!tier.isBlank()) {
         heading = DropScene.heading(tier);
      }
   }

   public static void preview(String tier, String itemName, Supplier<ItemStack> landed) {
      start(tier, itemName, landed);
   }

   public static void forget() {
      stop();
      early = false;
      SECRET_LINES.clear();
   }

   public static void stop() {
      DropSceneSound.stopTrack();
      PhoenixDropEffect.stop();
      if (scene != null) {
         MediaPause.end();
      }

      scene = null;
      until = 0L;
   }

   public static boolean showing() {
      return scene != null && System.currentTimeMillis() < until;
   }

   public static void draw(GuiGraphicsExtractor g) {
      Minecraft mc = Minecraft.getInstance();
      if (showing() && mc.player != null) {
         long now = System.currentTimeMillis();
         long since = now - startedAt;
         int width = mc.getWindow().getGuiScaledWidth();
         int height = mc.getWindow().getGuiScaledHeight();
         boolean showReward = DropAlerts.priceShown();
         ItemStack s = stack.get();
         if (s == null) {
            s = ItemStack.EMPTY;
         }

         if (showReward && now >= nextPriceCheck) {
            nextPriceCheck = now + 250L;
            String id = ItemData.stampedId(s);
            if (id.isEmpty()) {
               id = Catalog.id(item);
            }

            double median = Market.auctionMedian(id);
            medianLabel = median > 0.0 ? "[+" + PriceMath.coins(median) + " Coins]" : "";
         }

         if (since < 0L) {
            long in = lead + since;
            closing(g, width, height, SceneFx.outCubic(Math.min(1.0F, (float)in / 700.0F)), 1.0F);
            if (lead == 1700) {
               suspense(g, width, height, in);
            }
         } else {
            if (Config.get().dropSceneSounds) {
               DropSceneSound.play(scene.kind(), soundUpTo, since);
            }

            soundUpTo = since;
            DropScene.draw(g, mc.font, scene, heading, item, s, now, since, width, height);
            boolean necron = scene.kind() == DropScene.Kind.NECRON;
            boolean egg = scene.kind() == DropScene.Kind.EGG;
            boolean ownTitle = necron || egg || scene.kind() == DropScene.Kind.PHOENIX;
            if (!necron && !egg && since < 400L) {
               closing(g, width, height, 1.0F, 1.0F - (float)since / 400.0F);
            }

            boolean hasMedian = !medianLabel.isEmpty();
            if (showReward && (hasMedian || !ownTitle)) {
               String text = hasMedian ? medianLabel : item;
               float fade = egg
                  ? GoldenEggScene.opacity(since)
                  : (necron ? NecronScene.opacity((float)since) : Math.min(1.0F, Math.max(0.0F, (float)(until - now) / 400.0F)));
               drawReward(g, scene, text, hasMedian, since - DropScene.shownAt(scene), fade);
            }
         }
      }
   }

   private static void suspense(GuiGraphicsExtractor g, int w, int h, long in) {
      while (beats < BEATS.length && in >= BEATS[beats]) {
         float pitch = 0.8F + 0.15F * beats++;
         if (Config.get().dropSceneSounds) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, pitch, 1.0F));
         }
      }

      float beat = beats == 0 ? 0.0F : Math.max(0.0F, 1.0F - (float)(in - BEATS[beats - 1]) / 380.0F);
      float t = (float)in / 1700.0F;
      float shown = Math.min(1.0F, (float)in / 450.0F);
      float u = h / 360.0F;
      float orb = u * (26.0F + 46.0F * t + 22.0F * beat);
      float ring = u * (300.0F - 230.0F * SceneFx.outCubic(t));
      g.nextStratum();
      CoreScene.sprite(g, CoreScene.GLOW, 64, 64, w / 2.0F, h / 2.0F, orb * 4.0F, orb * 4.0F, 0.0F, SceneFx.alpha(13225691, shown * (0.16F + 0.3F * beat)));
      CoreScene.sprite(g, CoreScene.GLOW, 64, 64, w / 2.0F, h / 2.0F, orb, orb, 0.0F, SceneFx.alpha(16777215, shown * (0.6F + 0.4F * beat)));
      CoreScene.sprite(g, CoreScene.RING, 512, 512, w / 2.0F, h / 2.0F, ring, ring, 0.0F, SceneFx.alpha(15133170, shown * (0.25F + 0.45F * t)));
   }

   public static int drawAlertPrice(GuiGraphicsExtractor g, String itemName, String text, long elapsed, long remaining) {
      return drawReward(g, DropScene.pick(itemName), text, true, elapsed, Math.min(1.0F, (float)remaining / 400.0F));
   }

   private static int drawReward(GuiGraphicsExtractor g, DropScene.Theme theme, String text, boolean price, long elapsed, float fade) {
      boolean high = theme != null && (theme.kind() == DropScene.Kind.NECRON || theme.kind() == DropScene.Kind.EGG);
      float k = Math.clamp((float)elapsed / 300.0F, 0.0F, 1.0F);
      float a = k * fade;
      float y = g.guiHeight() * (high ? 0.08888889F : 0.2F);
      float scale = g.guiHeight() / 360.0F * (high ? 2.3F : 3.4F);
      if (a >= 0.015686275F) {
         Font font = Minecraft.getInstance().font;
         float sc = scale * (1.25F - 0.25F * SceneFx.outCubic(k));
         g.nextStratum();
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(g.guiWidth() / 2.0F, y);
         pose.scale(sc, sc);
         if (price) {
            DropRewardText.PRICE.draw(g, font, text, a);
         } else {
            MutableComponent comp = Component.literal(text).withStyle(ChatFormatting.BOLD);
            g.text(font, comp, -font.width(comp) / 2, 0, SceneFx.alpha(theme.light(), a), true);
         }

         pose.popMatrix();
      }

      return (int)Math.ceil(y + 13.0F * scale);
   }

   private static void closing(GuiGraphicsExtractor g, int w, int h, float p, float a) {
      g.nextStratum();
      float sw = w * (2.8F - 2.35F * p);
      float sh = h * (2.8F - 2.35F * p);
      float x0 = (w - sw) / 2.0F;
      float y0 = (h - sh) / 2.0F;
      float x1 = x0 + sw;
      float y1 = y0 + sh;
      int black = SceneFx.alpha(0, 0.97F * a);
      if (y0 > 0.0F) {
         g.fill(0, 0, w, Math.round(y0), black);
      }

      if (y1 < h) {
         g.fill(0, Math.round(y1), w, h, black);
      }

      if (x0 > 0.0F) {
         g.fill(0, Math.max(0, Math.round(y0)), Math.round(x0), Math.min(h, Math.round(y1)), black);
      }

      if (x1 < w) {
         g.fill(Math.round(x1), Math.max(0, Math.round(y0)), w, Math.min(h, Math.round(y1)), black);
      }

      CoreScene.sprite(g, CoreScene.VIGNETTE, 256, 160, w / 2.0F, h / 2.0F, sw, sh, 0.0F, SceneFx.alpha(0, 0.97F * a));
      g.fill(0, 0, w, h, SceneFx.alpha(0, 0.8F * p * p * a));
   }
}
