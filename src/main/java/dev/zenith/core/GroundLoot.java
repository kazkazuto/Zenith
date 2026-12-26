package dev.zenith.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Display.ItemDisplay;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.phys.AABB;

public final class GroundLoot {
   private static final Pattern LABEL = Pattern.compile("^([\\d,]+)x (.+)$");
   private static final int FRESH = 60;
   private static final List<Consumer<GroundLoot.Found>> LISTENERS = new ArrayList<>();
   private static Set<Integer> seen = new HashSet<>();

   private GroundLoot() {
   }

   public static void init() {
      ClientTickEvents.END_CLIENT_TICK.register(GroundLoot::scan);
   }

   public static void listen(Consumer<GroundLoot.Found> listener) {
      LISTENERS.add(listener);
   }

   public static Drops.Drop label(String text) {
      Matcher m = LABEL.matcher(text.strip());
      return m.matches() ? Drops.item(text.strip(), Drops.Source.SUMMARY) : null;
   }

   private static void scan(Minecraft mc) {
      if (mc.level != null && Area.inEnd()) {
         Set<Integer> here = new HashSet<>();

         for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof TextDisplay display && display.tickCount <= 60) {
               Drops.Drop drop = label(Text.plain(display.getText()));
               if (drop != null) {
                  Set<Integer> entities = itemsUnder(mc, display);
                  if (!entities.isEmpty()) {
                     here.add(display.getId());
                     if (!seen.contains(display.getId())) {
                        entities.add(display.getId());
                        LISTENERS.forEach(listener -> listener.accept(new GroundLoot.Found(drop, entities)));
                     }
                  }
               }
            }
         }

         seen = here;
      } else {
         seen.clear();
      }
   }

   private static Set<Integer> itemsUnder(Minecraft mc, TextDisplay label) {
      Set<Integer> ids = new HashSet<>();
      AABB below = label.getBoundingBox().inflate(0.1).expandTowards(0.0, -0.6, 0.0);

      for (Entity item : mc.level.getEntities(label, below, ItemDisplay.class::isInstance)) {
         ids.add(item.getId());
      }

      return ids;
   }

   public static boolean unread(Entity entity) {
      return entity.tickCount == 0 && (entity instanceof TextDisplay || entity instanceof ItemDisplay) && Area.inEnd();
   }

   public record Found(Drops.Drop drop, Set<Integer> entities) {
   }
}
