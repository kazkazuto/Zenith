package dev.zenith.feature.combat;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.feature.Panel;
import dev.zenith.setting.BoolSetting;
import dev.zenith.testmode.TestMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public final class DragonTimer extends Panel {
   private static final Pattern EYE = Pattern.compile("» (.+?) placed an? (\\w+ Eye)! \\((\\d+)/(\\d+)\\)");
   /** Sent once for every eye they had in. */
   private static final Pattern LEFT = Pattern.compile("^» (.+?) disconnected! Their eye will be refunded");
   private static final Pattern SPAWNED = Pattern.compile("The (\\w+ Dragon) has spawned!");
   private static final Pattern DESPAWNED = Pattern.compile("The (\\w+ Dragon) has de-spawned\\.");
   private static final Pattern WAIT = Pattern.compile("(?:The )?Dragon Egg is respawning in (\\d+) (seconds?|minutes?)\\.", 2);
   private static final Pattern PLAYER_SAID = Pattern.compile("^(?:[\\w ]+> )?(?:\\[[^\\]]+] )?\\w{1,16}: ");
   private final BoolSetting who = this.add(new BoolSetting("who", "Who placed eyes", "Lists everyone who placed an eye this time, and how many.", true));
   private final BoolSetting oneLine = this.add(
      new BoolSetting("oneLine", "One line while a dragon is up", "Drops the \"Dragon Timer\" title while a dragon is alive, leaving its name and time.", false)
   );
   private final Map<String, Integer> placers = new LinkedHashMap<>();
   private final Set<Integer> counted = new HashSet<>();
   private int eyes;
   private int needed = 8;
   private String dragon;
   private long dragonSince;
   private long eggAt;
   private boolean ready;
   private Object level;

   public DragonTimer() {
      super("dragonTimer", "Dragon Timer", "Eyes placed, who placed them, the egg's respawn and the dragon's time alive.", Category.COMBAT, true, 0.59F, 0.05F);
   }

   @Override
   public void init() {
      super.init();
      Chat.listen(l -> this.line(l.text().trim()));
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         Object world = TestMode.world(mc.level);
         if (world != this.level) {
            this.level = world;
            this.cycle();
            this.dragon = null;
            this.eggAt = 0L;
            this.ready = false;
         }
      });
   }

   private void cycle() {
      this.eyes = 0;
      this.placers.clear();
      this.counted.clear();
   }

   void line(String line) {
      if (!PLAYER_SAID.matcher(line).find()) {
         Matcher m;
         if ((m = EYE.matcher(line)).find()) {
            int index = Integer.parseInt(m.group(3));
            this.eyes = Math.max(this.eyes, index);
            this.needed = Integer.parseInt(m.group(4));
            if (!this.counted.add(index)) {
               return;
            }

            String name = m.group(1).replaceAll("^\\[[^\\]]*]\\s*", "").trim();
            LocalPlayer player = Minecraft.getInstance().player;
            if (name.equalsIgnoreCase("You") && player != null) {
               name = player.getName().getString();
            }

            this.placers.merge(name, 1, Integer::sum);
            if (player != null && name.equalsIgnoreCase(player.getName().getString())) {
               EyeProtection.placed();
            }
         } else if ((m = LEFT.matcher(line)).find()) {
            this.eyes = Math.max(0, this.eyes - 1);
            // The numbers above are handed out again to whoever fills in.
            this.counted.removeIf(i -> i > this.eyes);
            String left = m.group(1).replaceAll("^\\[[^\\]]*]\\s*", "").trim();
            this.placers.computeIfPresent(left, (n, c) -> c > 1 ? c - 1 : null);
         } else if ((m = SPAWNED.matcher(line)).find()) {
            this.dragon = m.group(1);
            this.dragonSince = System.currentTimeMillis();
            this.eggAt = 0L;
            this.ready = false;
         } else if (DESPAWNED.matcher(line).find()) {
            this.dragon = null;
            this.eggAt = System.currentTimeMillis() + 10000L;
            this.cycle();
         } else if (line.contains(" DRAGON DOWN!")) {
            this.dragon = null;
         } else if ((m = WAIT.matcher(line)).find()) {
            this.dragon = null;
            this.eggAt = System.currentTimeMillis() + Long.parseLong(m.group(1)) * (m.group(2).startsWith("m") ? '\uea60' : 1000);
            this.ready = false;
            this.cycle();
         } else if (line.contains("The Egg has Spawned") || line.contains("Dragon Egg has respawned")) {
            this.dragon = null;
            this.eggAt = 0L;
            this.ready = true;
            this.cycle();
         } else if (line.contains("Sleeping Eyes have been awoken")) {
            this.eyes = this.needed;
         }
      }
   }

   String said() {
      return this.eyes + "/" + this.needed + " " + this.placers;
   }

   @Override
   protected boolean titled(boolean sample) {
      return !this.oneLine.on() || this.dragon == null || !Area.inEnd();
   }

   @Override
   protected List<Panel.Row> rows(boolean sample) {
      if (sample) {
         return List.of(new Panel.Row("Eyes", "5/8", -1), new Panel.Row("Steve", "3", -6645082), new Panel.Row("Alex", "2", -6645082));
      } else if (!Area.inEnd()) {
         return List.of();
      } else {
         long now = System.currentTimeMillis();
         List<Panel.Row> out = new ArrayList<>();
         if (this.dragon != null) {
            out.add(new Panel.Row(this.dragon, time(now - this.dragonSince), -43691));
         } else if (this.eggAt > now) {
            out.add(new Panel.Row("Egg respawn", time(this.eggAt - now), this.eggAt - now < 5000L ? -43691 : -1));
         } else if (this.eyes > 0) {
            out.add(new Panel.Row("Eyes", this.eyes + "/" + this.needed, this.eyes >= this.needed ? -11141291 : -1));
         } else if (this.ready) {
            out.add(new Panel.Row("Egg", "ready", -11141291));
         }

         if (this.who.on() && this.dragon == null) {
            this.placers.forEach((n, c) -> out.add(new Panel.Row(n, String.valueOf(c), -6645082)));
         }

         return out;
      }
   }
}
