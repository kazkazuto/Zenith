package dev.zenith.core;

import dev.zenith.feature.PublicChatGuard;
import dev.zenith.testmode.TestMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.minecraft.util.Util;

public final class Outbox {
   private static final long GAP_MS = 1100L;
   private static final int MAX_WAITING = 20;
   private static final ArrayDeque<Outbox.Entry> QUEUE = new ArrayDeque<>();
   private static long lastSent;
   private static final List<Outbox.Entry> HELD = new ArrayList<>();
   private static final long AUTO_MIN_MS = 1500L;
   private static final long AUTO_MAX_MS = 1800L;

   private Outbox() {
   }

   public static void init() {
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         if (mc.getConnection() == null) {
            QUEUE.clear();
            HELD.clear();
         } else {
            Iterator<Outbox.Entry> held = HELD.iterator();

            while (held.hasNext()) {
               Outbox.Entry e = held.next();
               if (Util.getMillis() >= e.notBefore) {
                  held.remove();
                  send(e.line);
               }
            }

            if (!QUEUE.isEmpty()) {
               long now = Util.getMillis();
               if (now - lastSent >= 1100L && now >= QUEUE.peek().notBefore) {
                  lastSent = now;
                  String next = QUEUE.poll().line;
                  if (next.startsWith("/")) {
                     mc.getConnection().sendCommand(next.substring(1));
                  } else {
                     PublicChatGuard.ownSend(() -> mc.getConnection().sendChat(next));
                  }
               }
            }
         }
      });
   }

   public static void send(String line) {
      sendAfter(line, 0L);
   }

   public static void sendAuto(String line) {
      if (line != null && !line.isBlank() && !TestMode.blocks(line) && HELD.size() < 20) {
         HELD.add(new Outbox.Entry(line, Util.getMillis() + ThreadLocalRandom.current().nextLong(1500L, 1801L)));
      }
   }

   public static void sendAfter(String line, long delayMs) {
      line = Manners.outgoing(line);
      if (line != null && !line.isBlank() && !TestMode.blocks(line) && QUEUE.size() < 20) {
         QUEUE.add(new Outbox.Entry(line.replace('§', '&'), Util.getMillis() + Math.max(0L, delayMs)));
      }
   }

   private record Entry(String line, long notBefore) {
   }
}
