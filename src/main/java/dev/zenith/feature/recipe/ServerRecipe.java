package dev.zenith.feature.recipe;

import dev.zenith.core.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;

/** Opens an item's page in DragSim's own recipe menu, where it can be crafted: asks for it by name, and picks it if a list comes back. */
final class ServerRecipe {
	private static final long WAIT = 4000;
	private static String wanted;
	private static long until;
	private static boolean ticking;

	private ServerRecipe() {
	}

	static void open(String item) {
		var mc = Minecraft.getInstance();
		if (mc.player == null) return;
		String base = Recipes.baseOf(item);
		String search = (base == null ? item : base).replaceFirst("^\\s*\\[Lvl \\d+]\\s*", "").replace("™", "").strip();
		mc.setScreen(null);
		if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
		wanted = Recipes.key(search);
		until = System.currentTimeMillis() + WAIT;
		if (!ticking) {
			ticking = true;
			ClientTickEvents.END_CLIENT_TICK.register(ServerRecipe::tick);
		}
		mc.player.connection.sendCommand("recipe " + search);
	}

	private static void tick(Minecraft mc) {
		if (wanted == null) return;
		if (System.currentTimeMillis() > until || mc.player == null) {
			wanted = null;
			return;
		}
		// Only ever a click in a recipe menu; anywhere else what the server shows is left for you.
		if (!(mc.screen instanceof AbstractContainerScreen<?> screen)
				|| !Text.plain(screen.getTitle()).toLowerCase(java.util.Locale.ROOT).contains("recipe")) return;
		for (var slot : screen.getMenu().slots) {
			if (slot.container == mc.player.getInventory() || !slot.hasItem()
					|| !Recipes.key(Text.plain(slot.getItem().getHoverName())).equals(wanted)) continue;
			wanted = null;
			mc.gameMode.handleContainerInput(screen.getMenu().containerId, slot.index, 0, ContainerInput.PICKUP, mc.player);
			return;
		}
	}
}
