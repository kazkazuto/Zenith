package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class ProtectorAlert extends Feature {
   private long alertedAt;

   public ProtectorAlert() {
      super("protectorAlert", "Protector Spawn Alert", "A title, a pop-up and a ping when the Endstone Protector spawns.", Category.TRACKERS, true);
   }

   @Override
   public void init() {
      Chat.listen(line -> {
         if (this.enabled() && ProtectorStatus.spawnLine(line.text().trim())) {
            this.spawned();
         }
      });
   }

   private void spawned() {
      long now = System.currentTimeMillis();
      Minecraft mc = Minecraft.getInstance();
      if (!TestMode.running()) {
         if (now - this.alertedAt < 60000L) {
            return;
         }

         this.alertedAt = now;
      }

      if (mc.player != null) {
         mc.player.playSound((SoundEvent)SoundEvents.NOTE_BLOCK_PLING.value(), 1.0F, 1.4F);
      }

      mc.gui.setTimes(0, 50, 10);
      mc.gui.setSubtitle(Component.literal("§eThe Endstone Protector has spawned"));
      mc.gui.setTitle(Component.literal("§6§lPROTECTOR"));
      Toasts.show("§6§lEndstone Protector spawned!", -14003);
   }
}
