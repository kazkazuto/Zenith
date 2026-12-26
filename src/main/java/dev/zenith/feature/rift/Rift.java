package dev.zenith.feature.rift;

import dev.zenith.core.Text;
import dev.zenith.mixin.BossBarAccess;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.BossEvent.BossBarColor;

public final class Rift {
   private static final Pattern CLOCK = Pattern.compile("(?i)(?:THE\\s+RIFT\\b[^\\d]*?|GET\\s+OUT\\b[^\\d]*?)(\\d+):(\\d\\d)");
   private static Rift.Clock clock;
   private static boolean disturbed;
   private static boolean otherBars;
   private static UUID timerId;
   private static Object level;
   private static final Pattern TIME = Pattern.compile("(?<!\\d)(\\d{1,3})\\s*:\\s*([0-5]\\d)(?!\\d)");

   static boolean otherBars() {
      return otherBars;
   }

   public static boolean disturbedActive() {
      return clock != null && disturbed;
   }

   private Rift() {
   }

   public static Rift.Clock clock() {
      return clock;
   }

   public static void init() {
      ClientTickEvents.END_CLIENT_TICK
         .register(
            (EndTick)mc -> {
               clock = read(mc);
               disturbed = clock != null
                  && ((BossBarAccess)mc.gui.getBossOverlay())
                     .zenith$events()
                     .values()
                     .stream()
                     .anyMatch(e -> Text.plain(e.getName()).matches("(?i)^(?:Rift Slime|The Disturbed)\\b.*\\d.*"));
            }
         );
   }

   private static Rift.Clock read(Minecraft mc) {
      if (mc.level != level) {
         level = mc.level;
         timerId = null;
      }

      if (mc.level == null) {
         return null;
      } else {
         Map<UUID, LerpingBossEvent> events = ((BossBarAccess)mc.gui.getBossOverlay()).zenith$events();
         if (timerId != null && !events.containsKey(timerId)) {
            timerId = null;
         }

         for (LerpingBossEvent e : ((BossBarAccess)mc.gui.getBossOverlay()).zenith$events().values()) {
            String name = Text.plain(e.getName());
            Matcher m = TIME.matcher(name);
            if ((e.getId().equals(timerId) || CLOCK.matcher(name).find()) && m.find()) {
               timerId = e.getId();
               return new Rift.Clock(
                  Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2)),
                  e.getProgress(),
                  e.getColor(),
                  name.toUpperCase(Locale.ROOT).contains("GET OUT") || name.toUpperCase(Locale.ROOT).contains("COMING APART")
               );
            }
         }

         return null;
      }
   }

   public static Collection<?> visibleBars(Collection<?> bars) {
      if (!RiftTimer.replacesBar()) {
         return bars;
      } else {
         Collection<?> shown = bars.stream()
            .filter(b -> !(b instanceof LerpingBossEvent e && (e.getId().equals(timerId) || CLOCK.matcher(Text.plain(e.getName())).find())))
            .toList();
         otherBars = !shown.isEmpty();
         return shown;
      }
   }

   public record Clock(int seconds, float progress, BossBarColor color, boolean getOut) {
   }
}
