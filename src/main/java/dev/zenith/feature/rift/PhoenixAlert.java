package dev.zenith.feature.rift;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.IntSetting;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class PhoenixAlert extends Feature {
   private final IntSetting at = this.add(new IntSetting("seconds", "Alert at", "How many seconds left on the rift's clock.", 10, 1, 30, "s"));
   private Object level;
   private boolean alerted;
   private int pings;

   public PhoenixAlert() {
      super("phoenixAlert", "Phoenix Alert", "Tells you to use your Phoenix just before the rift closes.", Category.RIFT, true);
   }

   @Override
   public void init() {
      ClientTickEvents.END_CLIENT_TICK.register((EndTick)mc -> {
         Object world = TestMode.world(mc.level);
         if (world != this.level) {
            this.level = world;
            this.alerted = false;
            this.pings = 0;
         }

         if (mc.player != null) {
            Rift.Clock c = Rift.clock();
            if (this.enabled() && !this.alerted && c != null && c.seconds() > 0 && c.seconds() <= this.at.get()) {
               this.alerted = true;
               this.pings = 30;
               mc.gui.setTimes(0, 50, 10);
               mc.gui.setSubtitle(Component.literal("§eThe rift closes in " + c.seconds() + "s"));
               mc.gui.setTitle(Component.literal("§6§lUSE PHOENIX"));
               Toasts.show("§6§lUse your Phoenix!", -23235);
            }

            if (this.pings > 0 && this.pings-- % 10 == 0) {
               mc.player.playSound((SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.8F);
            }
         }
      });
   }
}
