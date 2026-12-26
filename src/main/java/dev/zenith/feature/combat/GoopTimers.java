package dev.zenith.feature.combat;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Text;
import dev.zenith.feature.Panel;
import dev.zenith.setting.BoolSetting;
import dev.zenith.testmode.TestMode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class GoopTimers extends Panel {
   private static final Pattern PLACED = Pattern.compile("^(?:✦ )?(?:\\[[^\\]]+] )?\\w{1,16} squeezes the goop into the altar\\.$");
   private static final Pattern BAIT_USED = Pattern.compile("^The bait sinks in\\..*for\\s+(\\d{1,3}) minutes?\\.$", 2);
   private static final Pattern BAIT_TAB = Pattern.compile("^\\h*Goop\\h+Bait\\h*:\\h*(\\d{1,3}):([0-5]\\d)\\h*$", 2);
   private static final long PLACE_AFTER = 6000L;
   private static final long PLACE_SHOWN = 5000L;
   private final BoolSetting form = this.add(new BoolSetting("form", "Next form", "Counts down to the Disturbed's next form.", true));
   private final BoolSetting place = this.add(new BoolSetting("place", "Placement", "Counts down to when goop can be placed for the Disturbed again.", true));
   private final BoolSetting bait = this.add(new BoolSetting("bait", "Goop Bait timer", "How long your Goop Bait has left.", true));
   private final BoolSetting remind = this.add(new BoolSetting("remind", "Goop Bait reminder", "A title and a ping when your bait is about to run out.", true));
   private String next;
   private long due;
   private long endedAt;
   private long baitUntil;
   private boolean reminded;
   private int ticks;
   private Object test;

   public GoopTimers() {
      super(
         "goopTimers",
         "Disturbed Timers",
         "The Disturbed's next form, placement and Goop Bait countdowns, with a reminder.",
         Category.COMBAT,
         true,
         0.44F,
         0.28F
      );
   }

   @Override
   public void init() {
      super.init();
      Chat.listen(l -> this.line(l.text().strip()));
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         Object now = TestMode.world(null);
         if (now != this.test) {
            this.test = now;
            this.next = null;
            this.endedAt = 0L;
         }

         if (++this.ticks % 20 == 0) {
            this.readTab(mc);
         }

         long left = this.baitUntil - System.currentTimeMillis();
         if (this.enabled() && this.remind.on() && !this.reminded && this.baitUntil != 0L && left <= 5000L && mc.player != null) {
            this.reminded = true;
            mc.player.playSound((SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.4F);
            mc.gui.setTimes(3, 50, 10);
            mc.gui.setSubtitle(Component.literal("§7use another one"));
            mc.gui.setTitle(Component.literal("§aGOOP BAIT"));
         }
      });
   }

   private void readTab(Minecraft mc) {
      if (this.enabled() && mc.getConnection() != null) {
         for (PlayerInfo p : mc.getConnection().getListedOnlinePlayers()) {
            if (p.getTabListDisplayName() != null) {
               Matcher m = BAIT_TAB.matcher(Text.plain(p.getTabListDisplayName()));
               if (m.find()) {
                  this.bait((Integer.parseInt(m.group(1)) * 60L + Integer.parseInt(m.group(2))) * 1000L);
               }
            }
         }
      }
   }

   private void bait(long left) {
      if (left > 0L) {
         long until = System.currentTimeMillis() + left;
         if (until > this.baitUntil + 3000L) {
            this.reminded = false;
         }

         this.baitUntil = until;
      }
   }

   private void in(String what, long ms) {
      this.next = what;
      this.due = System.currentTimeMillis() + ms;
   }

   private void line(String line) {
      Matcher m = BAIT_USED.matcher(line);
      if (m.matches()) {
         this.bait(Long.parseLong(m.group(1)) * 60000L);
      } else if (PLACED.matcher(line).matches()) {
         this.endedAt = 0L;
         this.in("Rift Slime", 31300L);
      } else if (line.equals("The ground is shaking...")) {
         this.in("Rift Slime", 15500L);
      } else if (line.equals("??? ...under you...")) {
         this.in("Rift Corruptor", 12000L);
      } else if (line.equals("It drags you under...")) {
         this.in("Rift Corruptor", 4000L);
      } else if (line.equals("It spits you back out.")) {
         this.in("Rift Corruptor", 1000L);
      } else if (line.equals("It stops moving.")) {
         this.in("The Disturbed", 7000L);
      } else if (line.equals("The rift swallows everything.")) {
         this.in("The Disturbed", 2000L);
      } else if (line.equals("The rift falls silent.")) {
         this.next = null;
         this.endedAt = System.currentTimeMillis();
      }
   }

   @Override
   protected List<Panel.Row> rows(boolean sample) {
      if (sample) {
         return List.of(new Panel.Row("Rift Slime", "9s", -1), new Panel.Row("Goop Bait", "4m12s", -11141291));
      } else {
         List<Panel.Row> out = new ArrayList<>();
         long now = System.currentTimeMillis();
         if (Area.place() != Area.Place.RIFT && Area.place() != Area.Place.UNKNOWN) {
            return out;
         } else {
            if (this.form.on() && this.next != null && this.due > now) {
               out.add(new Panel.Row(this.next, time(this.due - now), this.due - now < 3000L ? -43691 : -1));
            }

            if (this.place.on() && this.endedAt != 0L && now - this.endedAt < 11000L) {
               long left = this.endedAt + 6000L - now;
               out.add(left > 0L ? new Panel.Row("Disturbed cooldown", time(left), -1) : new Panel.Row("Place goop", "now", -11141291));
            }

            if (this.bait.on() && this.baitUntil > now) {
               out.add(new Panel.Row("Goop Bait", time(this.baitUntil - now), this.baitUntil - now < 30000L ? -43691 : -11141291));
            }

            return out;
         }
      }
   }
}
