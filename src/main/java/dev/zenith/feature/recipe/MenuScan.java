package dev.zenith.feature.recipe;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.zenith.Zenith;
import dev.zenith.core.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes down every menu you open, as you open it: its title and the name and lore of what is in it. Turn it on, open
 * /slayer and click through the recipe pages yourself, and turn it off. It clicks nothing. The pages go to
 * config/zenith/menu-scan.json.
 */
public final class MenuScan {
	private record Item(int slot, String name, int count, String item, List<String> lore) {
	}

	private record Page(String title, List<Item> slots) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final int SETTLE = 8;
	private static final Map<String, Page> pages = new LinkedHashMap<>();
	private static boolean active, hooked;
	private static String last = "";
	private static int still;

	private MenuScan() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("menu-scan.json");
	}

	public static void toggle() {
		if (active) {
			active = false;
			save();
			RecipeScan.tell("Menu scan stopped: " + pages.size() + " pages saved to menu-scan.json");
			return;
		}
		if (!hooked) {
			hooked = true;
			ClientTickEvents.END_CLIENT_TICK.register(MenuScan::tick);
		}
		active = true;
		last = "";
		still = 0;
		RecipeScan.tell("Menu scan on: open /slayer and click through its recipe pages. Run /z scanmenus again to stop.");
	}

	private static void tick(Minecraft mc) {
		if (!active) return;
		if (!(mc.screen instanceof AbstractContainerScreen<?> screen)) {
			last = "";
			still = 0;
			return;
		}
		List<Item> items = new ArrayList<>();
		for (Slot s : screen.getMenu().slots) {
			if (s.container == mc.player.getInventory()) continue;
			ItemStack stack = s.getItem();
			if (stack.isEmpty()) continue;
			List<String> lore = new ArrayList<>();
			var lines = stack.get(DataComponents.LORE);
			if (lines != null) for (var line : lines.lines()) lore.add(Text.plain(line));
			items.add(new Item(s.index, Text.plain(stack.getHoverName()), stack.getCount(), stack.getItem().toString(), lore));
		}
		String title = Text.plain(screen.getTitle());
		String text = title + GSON.toJson(items);
		if (!text.equals(last)) {
			last = text;
			still = 0;
			return;
		}
		if (++still != SETTLE) return;
		if (pages.putIfAbsent(title + " #" + Integer.toHexString(text.hashCode()), new Page(title, items)) == null) save();
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(pages));
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save the menu scan", e);
		}
	}
}
