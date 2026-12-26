package dev.zenith.testmode;

import java.util.Collection;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

final class FakeSackScreen extends ContainerScreen {
   FakeSackScreen(Inventory inventory, Collection<String> names) {
      super(ChestMenu.sixRows(101, inventory, filled(names)), inventory, Component.literal("Sack of Sacks"));
   }

   private static SimpleContainer filled(Collection<String> names) {
      SimpleContainer sack = new SimpleContainer(54);
      int slot = 10;

      for (String name : names) {
         sack.setItem(slot++, Props.stack(name));
      }

      return sack;
   }

   protected void slotClicked(Slot slot, int id, int button, ContainerInput input) {
   }

   public void onClose() {
      this.minecraft.setScreen(null);
   }
}
