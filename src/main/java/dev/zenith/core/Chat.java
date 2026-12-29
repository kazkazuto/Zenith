package dev.zenith.core;

import dev.zenith.Zenith;
import dev.zenith.testmode.TestMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.AllowGame;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.Disconnect;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public final class Chat {
   private static final Pattern SPEAKER = Pattern.compile("^(Staff > )?(?:\\[([^\\]]{1,20})\\]\\s+)?(\\w{1,16})(?: [^\\w\\s]{1,3})*: (.*)$");
   private static final List<Chat.Listener> LISTENERS = new ArrayList<>();
   private static final List<Predicate<Chat.Line>> HIDERS = new ArrayList<>();
   private static final List<BiPredicate<Chat.Line, Boolean>> HOLDERS = new ArrayList<>();
   private static final List<Predicate<Chat.Line>> AFTER = new ArrayList<>();

   private Chat() {
   }

   public static void init() {
      VerboseLoot verboseLoot = new VerboseLoot();
      Identifier first = Identifier.fromNamespaceAndPath("zenith", "first");
      ClientReceiveMessageEvents.ALLOW_GAME.addPhaseOrdering(first, Event.DEFAULT_PHASE);
      ClientReceiveMessageEvents.ALLOW_GAME.register(first, (AllowGame)(message, overlay) -> {
         if (overlay) {
            return true;
         } else {
            Chat.Line line = new Chat.Line(message, Text.plain(message));
            TestMode.heard(line.text);
            tell(line);
            return true;
         }
      });
      ClientReceiveMessageEvents.ALLOW_GAME.register((AllowGame)(message, overlay) -> {
         if (overlay) {
            return true;
         } else {
            Chat.Line line = new Chat.Line(message, Text.plain(message));
            return verboseLoot.accept(line) ? false : !hidden(line);
         }
      });
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (mc.level == null) {
            verboseLoot.clear();
         } else {
            verboseLoot.tick();
         }
      });
      ClientPlayConnectionEvents.DISCONNECT.register((Disconnect)(handler, client) -> verboseLoot.clear());
   }

   private static void tell(Chat.Line line) {
      for (Chat.Listener l : LISTENERS) {
         try {
            l.onLine(line);
         } catch (RuntimeException var4) {
            Zenith.LOG.error("Chat listener failed on '{}'", line.text, var4);
         }
      }
   }

   public static void local(Component message) {
      Chat.Line line = new Chat.Line(message, Text.plain(message));
      tell(line);
      if (!hidden(line)) {
         Minecraft.getInstance().gui.getChat().addServerSystemMessage(message);
      }
   }

   static boolean hidden(Chat.Line line) {
      boolean hide = false;

      for (Predicate<Chat.Line> h : HIDERS) {
         try {
            hide |= h.test(line);
         } catch (RuntimeException var6) {
            Zenith.LOG.error("Chat hider failed on '{}'", line.text, var6);
         }
      }

      for (BiPredicate<Chat.Line, Boolean> h : HOLDERS) {
         try {
            hide |= h.test(line, hide);
         } catch (RuntimeException e) {
            Zenith.LOG.error("Chat holder failed on '{}'", line.text, e);
         }
      }

      if (!hide && !line.grouped()) {
         for (Predicate<Chat.Line> h : AFTER) {
            try {
               hide |= h.test(line);
            } catch (RuntimeException var5) {
               Zenith.LOG.error("Chat rewriter failed on '{}'", line.text, var5);
            }
         }
      }

      return hide;
   }

   public static void listen(Chat.Listener listener) {
      LISTENERS.add(listener);
   }

   public static void hide(Predicate<Chat.Line> hider) {
      HIDERS.add(hider);
   }

   /**
    * For what keeps a line back to show later. It hears every line, with whether a setting has already hidden it: such a
    * line must never be kept, or it would come back into chat against that setting. Give kept lines back with {@link #show}.
    */
   public static void hold(BiPredicate<Chat.Line, Boolean> holder) {
      HOLDERS.add(holder);
   }

   /** Puts a held line in chat, through the same stacking and last checks as any other line. */
   public static void show(Component message) {
      Chat.Line line = new Chat.Line(message, Text.plain(message));
      for (Predicate<Chat.Line> h : AFTER) {
         try {
            if (h.test(line)) {
               return;
            }
         } catch (RuntimeException e) {
            Zenith.LOG.error("Chat rewriter failed on '{}'", line.text, e);
         }
      }

      Minecraft.getInstance().gui.getChat().addServerSystemMessage(message);
   }

   public static void after(Predicate<Chat.Line> replaces) {
      AFTER.add(replaces);
   }

   public static Chat.Speaker speaker(String text) {
      Matcher m = SPEAKER.matcher(text.trim());
      return !m.matches() ? null : new Chat.Speaker(m.group(3), m.group(2) == null ? "" : m.group(2), m.group(4), m.group(1) != null);
   }

   /** A channel's own opening, or a name (with any rank, level or badges) and a colon. */
   private static final Pattern SAID = Pattern.compile("^(?:(?:Party|Guild|Instance|Staff) > |(?:From|To) [^:]{1,48}: |\\[Spy [^\\]]*] "
         + "|(?:\\[(?!(?i:NPC|BOSS|STATUE|DEBUG|ZENITH)\\])[^\\]]{1,24}]\\s*)*(?:[^\\w\\s\\[]{1,3}\\s*)?\\w{1,16}(?: \\[[^\\]]{1,16}]| [^\\w\\s:]{1,3})*: )");

   /**
    * Whether a player is talking on this line. Anything that reacts to the server's own words must not react to this,
    * or a player could set it off by repeating them.
    */
   public static boolean said(String text) {
      return SAID.matcher(text.replaceAll("§.", "").strip()).find();
   }

   public static boolean fromPlayer(String text) {
      return text.indexOf(58) >= 0;
   }

   public record Line(Component component, String text, boolean grouped) {
      public Line(Component component, String text) {
         this(component, text, false);
      }
   }

   @FunctionalInterface
   public interface Listener {
      void onLine(Chat.Line var1);
   }

   public record Speaker(String name, String rank, String message, boolean staffChat) {
   }
}
