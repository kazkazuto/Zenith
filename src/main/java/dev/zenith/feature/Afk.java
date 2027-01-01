package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.api.Ext;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.DragSimOnly;
import dev.zenith.core.Say;
import dev.zenith.core.Text;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Toasts;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterExtract;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AfterInit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.joml.Matrix3x2fStack;

public final class Afk {
   private static final String STARTED = "You are now AFK!";
   private static final String STOPPED = "AFK rewards stopped.";
   private static final Pattern REWARD = Pattern.compile("^AFK REWARD! You earned (\\d+) ");
   private static int credits;
   private static boolean active;
   private static long lastTry;
   private static long lastHub;
   private static long enteredWorld;
   private static long stoppedAt;
   private static int tries;
   private static boolean wasInWorld;
   private static long since;

   public static final int QUIET_FPS = 30;
   /** Set while AFK mode itself sends /afk, so that one isn't taken for yours. */
   private static boolean sending;

   private Afk() {
   }

   /** Performance mode is showing only the /afk menu: no world, HUD or other panels. */
   public static boolean quiet() {
      return active && Config.get().afkPerformance && isMenu(Minecraft.getInstance().screen);
   }

   /** Your own /afk, when it's set to start AFK mode instead; true when it was taken. */
   static boolean command(String command) {
      if (sending || !Config.get().afkCommand || !command.equalsIgnoreCase("afk") || DragSimOnly.hidden()) return false;
      var server = Minecraft.getInstance().getCurrentServer();
      if (server == null || !DragSimOnly.isDragSim(server.ip)) return false;
      toggle();
      return true;
   }

   public static void init() {
      AfkCredits.init();
      Chat.listen(line -> {
         if (active) {
            String t = line.text();
            if (!Chat.fromPlayer(t)) {
               if (t.contains("You are now AFK!")) {
                  tries = 0;
               }

               Matcher reward = REWARD.matcher(t);
               if (reward.find()) {
                  credits = credits + Integer.parseInt(reward.group(1));
               }

               if (t.contains("AFK rewards stopped.")) {
                  stoppedAt = Util.getMillis();
                  lastTry = 0L;
               }
            }
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register(Afk::tick);
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("zenith", "afk_banner"), (g, d) -> {
         if (Minecraft.getInstance().screen == null) {
            banner(g);
         }
      });
      ScreenEvents.AFTER_INIT
         .register((AfterInit)(mc, screen, w, h) -> ScreenEvents.afterExtract(screen).register((AfterExtract)(sc, g, mx, my, delta) -> banner(g)));
   }

   static void banner(GuiGraphicsExtractor g) {
      if (active) {
         Minecraft mc = Minecraft.getInstance();
         Font font = mc.font;
         int w = g.guiWidth();
         int h = g.guiHeight();
         long now = Util.getMillis();
         float pulse = 0.5F + 0.5F * (float)Math.sin(now / 600.0);
         int glow = -4809473;

         for (int i = 0; i < 8; i++) {
            int c = Anim.withAlpha(glow, (0.1F + 0.1F * pulse) * (1.0F - i / 8.0F));
            Draw.rect(g, 0, i * 2, w, 2, c);
            Draw.rect(g, 0, h - i * 2 - 2, w, 2, c);
            Draw.rect(g, i * 2, 0, 2, h, c);
            Draw.rect(g, w - i * 2 - 2, 0, 2, h, c);
         }

         long secs = Math.max(0L, (now - since) / 1000L);
         String time = secs >= 3600L ? String.format("%dh %02dm", secs / 3600L, secs / 60L % 60L) : String.format("%dm %02ds", secs / 60L, secs % 60L);
         String title = "☾ AFK MODE";
         String sub = "Keeping /afk open · " + time + " · Esc to stop";
         int cw = Math.max(font.width(sub) + 24, 150);
         int ch = 34;
         int x = (w - cw) / 2;
         int y = TopBar.atTop() ? TopBar.height() + 8 : 8;
         Draw.round(g, x - 2, y - 2, cw + 4, ch + 4, 9, Anim.withAlpha(glow, 0.25F + 0.35F * pulse));
         Draw.round(g, x, y, cw, ch, 8, -300806626);
         Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate(w / 2.0F, y + 5);
         pose.scale(1.5F, 1.5F);
         g.text(font, title, -font.width(title) / 2, 0, Anim.lerpColor(-4809473, -1, pulse), true);
         pose.popMatrix();
         Draw.textCentered(g, font, "§7" + sub, w / 2, y + 22, -1);
      }
   }

   public static boolean active() {
      return active;
   }

   static String presence() {
      return presence(credits, (Util.getMillis() - since) / 60000L);
   }

   public static String presence(int credits, long minutes) {
      return "AFKing · "
         + credits
         + (credits == 1 ? " credit" : " credits")
         + " gained · "
         + (minutes >= 60L ? minutes / 60L + "h " + minutes % 60L + "m" : minutes + "m");
   }

   public static void toggle() {
      set(!active);
   }

   public static void set(boolean on) {
      if (on != active) {
         active = on;
         tries = 0;
         lastTry = 0L;
         if (on) {
            since = Util.getMillis();
            credits = 0;
            if (Ext.freecam()) {
               Ext.freecamOff();
            }

            Toasts.show("§d☾ §fAFK mode §aon§7 · keeping /afk open", -4809473);
            Say.say(
               "§7AFK mode §aon§7. Zenith keeps the /afk menu open and pauses anything that would open another menu. Close the menu yourself (Esc) or press the AFK key to stop."
            );
         } else {
            Toasts.show("§d☾ §fAFK mode §coff", -4809473);
            Say.say("§7AFK mode §coff§7.");
         }
      }
   }

   public static boolean isMenu(Screen s) {
      return s instanceof AbstractContainerScreen && Text.plain(s.getTitle()).trim().startsWith("AFK Rewards");
   }

   public static void closedByYou(Screen s) {
      if (active && isMenu(s)) {
         active = false;
         Toasts.show("§d☾ §fAFK mode §coff§7 · you closed the menu", -4809473);
         Say.say("§7AFK mode §coff§7: you closed the AFK menu.");
      }
   }

   public static void leftServer() {
      if (active) {
         active = false;
         Say.say("§7AFK mode §coff§7: you left the server.");
      }
   }

   private static void tick(Minecraft mc) {
      boolean inWorld = mc.player != null && mc.getConnection() != null;
      long now = Util.getMillis();
      if (inWorld && !wasInWorld) {
         enteredWorld = now;
      }

      wasInWorld = inWorld;
      if (active && inWorld) {
         if (isMenu(mc.screen)) {
            tries = 0;
         } else if (mc.screen == null) {
            if (now - enteredWorld >= 3000L && now - stoppedAt >= 1500L) {
               long wait = tries < 4 ? 4000L : 15000L;
               if (now - lastTry >= wait) {
                  Area.Place place = Area.place();
                  boolean hub = place == Area.Place.HUB || place == Area.Place.UNKNOWN && now - enteredWorld > 8000L;
                  if (hub) {
                     lastTry = now;
                     tries++;
                     sending = true;
                     try {
                        mc.getConnection().sendCommand("afk");
                     } finally {
                        sending = false;
                     }
                  } else {
                     if (Config.get().afkGoHub && place != Area.Place.UNKNOWN && now - lastHub > 20000L) {
                        lastHub = now;
                        lastTry = now;
                        Say.say("§7AFK mode: heading to the hub, /afk only works there.");
                        mc.getConnection().sendCommand("hub");
                     }
                  }
               }
            }
         }
      }
   }
}
