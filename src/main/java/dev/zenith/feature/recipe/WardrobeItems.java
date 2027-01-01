package dev.zenith.feature.recipe;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Zenith;
import dev.zenith.core.Text;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** The armor in your wardrobe, as its pages last showed it, so recipes can count it. */
final class WardrobeItems {
	private static final Pattern TITLE = Pattern.compile("(?i)^Wardrobe(?:\\s*\\((\\d+)\\s*/\\s*(\\d+)\\))?$");
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("wardrobe-items.json");
	private static final Map<String, List<String>> PAGES = new HashMap<>();
	private static List<String> last;
	private static int ticks;

	private WardrobeItems() {
	}

	static void init() {
		try {
			if (Files.exists(FILE)) {
				Map<String, List<String>> saved = new Gson().fromJson(Files.readString(FILE), new TypeToken<Map<String, List<String>>>() {
				}.getType());
				if (saved != null) PAGES.putAll(saved);
			}
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Couldn't read {}", FILE, e);
		}
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu)) return;
			Matcher title = TITLE.matcher(Text.plain(screen.getTitle()).strip());
			if (!title.matches()) return;
			String page = title.group(1) == null ? "1" : title.group(1);
			int count = title.group(2) == null ? 1 : Integer.parseInt(title.group(2));
			last = null;
			ScreenEvents.afterTick(screen).register(s -> {
				if (++ticks % 10 == 0) read(menu, page, count);
			});
		});
	}

	/** The server fills the menu a little after it opens, so a page counts once it reads the same twice. */
	static void read(AbstractContainerScreen<?> menu, String page, int count) {
		List<String> now = new ArrayList<>();
		boolean filled = false;
		for (Slot slot : menu.getMenu().slots) {
			if (slot.container instanceof Inventory || slot.getItem().isEmpty()) continue;
			filled = true;
			String name = Holdings.name(slot.getItem());
			if (Recipes.names().containsKey(name)) now.add(name);
		}
		boolean still = filled && now.equals(last);
		last = now;
		if (!still || now.equals(PAGES.get(page))) return;
		PAGES.put(page, now);
		PAGES.keySet().removeIf(k -> Integer.parseInt(k) > count);
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, new Gson().toJson(PAGES));
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't save {}", FILE, e);
		}
	}

	static Map<String, Long> counts() {
		Map<String, Long> out = new HashMap<>();
		PAGES.values().forEach(page -> page.forEach(name -> out.merge(name, 1L, Long::sum)));
		return out;
	}
}
