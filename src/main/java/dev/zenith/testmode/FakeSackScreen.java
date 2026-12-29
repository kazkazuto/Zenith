package dev.zenith.testmode;

import java.util.Collection;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

public final class FakeSackScreen extends ContainerScreen {
   FakeSackScreen(Inventory inventory, Collection<String> names) {
      this(inventory,"Sack of Sacks",java.util.List.of("Slayer Sack","Rift Sack","Dragon Sack"));
   }

   private FakeSackScreen(Inventory inventory, String title, Collection<String> items) {
      super(ChestMenu.sixRows(101, inventory, filled(items)), inventory, Component.literal(title));
   }

   public void navigate(Slot slot) {
      String name = dev.zenith.core.Items.name(slot.getItem());
      var inv=minecraft.player.getInventory();
      var next=switch(name) {
         case "Slayer Sack", "Previous Page" -> new FakeSackScreen(inv,"Slayer Sack (1/2)",java.util.List.of("Null Atom","Next Page","Go Back"));
         case "Next Page" -> new FakeSackScreen(inv,"Slayer Sack (2/2)",java.util.List.of("Revenant Viscera","Previous Page","Go Back"));
         case "Rift Sack" -> new FakeSackScreen(inv,name,java.util.List.of("Rift Goo","Stardust","Talos Ichor","Go Back"));
         case "Dragon Sack" -> new FakeSackScreen(inv,name,java.util.List.of("Summoning Eye","Go Back"));
         default -> new FakeSackScreen(inv,java.util.List.of());
      };
      minecraft.setScreen(next);
   }

   private static SimpleContainer filled(Collection<String> names) {
      SimpleContainer sack = new SimpleContainer(54);
      int slot = 10;

      for (String name : names) {
         var stack=Props.stack(name).copy();
         stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal(name));
         sack.setItem(slot++,stack);
      }

      return sack;
   }

   protected void slotClicked(Slot slot, int id, int button, ContainerInput input) {
      if (slot != null && id >= 10 && id < 14 && slot.hasItem()) navigate(slot);
   }

   public void onClose() {
      this.minecraft.setScreen(null);
   }
}
