package dev.zenith.feature;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Zenith;
import dev.zenith.core.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@code /z scanbestiary}: while it's on, every /bestiary page and boss drops menu you open is written to
 * config/zenith/bestiary-scan.json, to sort mobs and their drops by. It only reads; you do the clicking.
 * <p>
 * A page is kept under its title and the area you came through, so two mobs that drop the same things, or share a name
 * in different areas, stay apart.
 */
public final class BestiaryScan {
	/** "Bestiary", "Bestiary ➜ The Crypts", "Bestiary → Crypt Ghoul Drops". */
	private static final Pattern TITLE = Pattern.compile("^Bestiary(?:\\s*[^\\w\\s]+\\s*(.+?))?$");

	/** One item on a page: where it sits, its name with each color in braces, its item and its lore. */
	private record Entry(int slot, String name, String colored, String item, List<String> lore) {
		boolean has(String text) {
			return lore.stream().anyMatch(l -> l.contains(text));
		}
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	/** Page key to what's on it, by name and lore so a second look adds only what's new. */
	private static Map<String, Map<String, Entry>> pages = new LinkedHashMap<>();
	private static boolean active, hooked;
	private static String area = "", mob = "";
	/** When a page being scanned was last open: a menu that follows straight on belongs to it, whatever it's called. */
	private static long seenAt;
	private static final long FOLLOWS = 2_000;

	private BestiaryScan() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("bestiary-scan.json");
	}

	public static void toggle() {
		if (active) {
			active = false;
			save();
			tell("Scan stopped: " + drops().size() + " drop pages saved to config/zenith/bestiary-scan.json");
			return;
		}
		hook();
		load();
		area = "";
		mob = "";
		seenAt = 0;
		active = true;
		tell("Scanning. Open /bestiary (each area, mob and drops chest) and /slayer (each boss's drops, every tier). Run /z scanbestiary again when done.");
		if (!drops().isEmpty()) tell("Carrying on from last time: " + drops().size() + " drop pages already saved.");
		var connection = Minecraft.getInstance().getConnection();
		if (connection != null) connection.sendCommand("bestiary");
	}

	private static List<String> drops() {
		return pages.keySet().stream().filter(k -> k.contains(" Drops")).toList();
	}

	private static void hook() {
		if (hooked) return;
		hooked = true;
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!active || !(screen instanceof AbstractContainerScreen<?> menu)) return;
			// A boss's tier drops open in menus with their own titles.
			String title = Text.plain(menu.getTitle()).strip();
			boolean bestiary = TITLE.matcher(title).matches(), follows = System.currentTimeMillis() - seenAt <= FOLLOWS;
			if (!bestiary && !follows) {
				// Reached some other way, such as through /slayer: it isn't under the last area or mob.
				area = "";
				mob = "";
				if (!title.endsWith(" Drops")) return;
			}
			int[] age = {0};
			ScreenEvents.afterTick(screen).register(s -> {
				// The items come a moment after the window.
				if (!active) return;
				seenAt = System.currentTimeMillis();
				if (++age[0] % 5 == 0) capture(menu);
			});
		});
	}

	private static void capture(AbstractContainerScreen<?> menu) {
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		String full = Text.plain(menu.getTitle()).strip();
		Matcher title = TITLE.matcher(full);
		List<Entry> entries = new ArrayList<>();
		for (Slot slot : menu.getMenu().slots) {
			if (slot.container == player.getInventory() || slot.getItem().isEmpty()) continue;
			Entry e = entry(slot.index, slot.getItem());
			if (e != null) entries.add(e);
		}
		if (entries.isEmpty()) return;
		if (title.matches()) read(title.group(1) == null ? "" : title.group(1).strip(), entries);
		else other(full, entries);
	}

	/** Files a page under its title, and says what it was. */
	private static void read(String name, List<Entry> entries) {
		boolean isDrops = name.endsWith(" Drops");
		// A mob's own page shows the mob itself; an area's page lists others, by their family.
		boolean isMob = !isDrops && entries.stream().anyMatch(e -> e.name().equals(name));
		List<String> mobs = isDrops || isMob ? List.of() : entries.stream().filter(e -> e.has("Family Bestiary")).map(Entry::name).distinct().toList();
		if (name.isEmpty()) area = "";
		else if (!mobs.isEmpty()) area = name;
		if (name.isEmpty() || !mobs.isEmpty()) mob = "";
		else if (isMob) mob = name;
		String key = name.isEmpty() ? "Bestiary" : !mobs.isEmpty() || area.isEmpty() ? name : area + " > " + name;
		Map<String, Entry> page = keep(key, entries);
		if (page == null) return;
		if (isDrops) {
			long found = page.values().stream().filter(e -> e.has("Drop Chance")).count();
			tell(name.substring(0, name.length() - 6) + ": " + found + " drop" + (found == 1 ? "" : "s") + " saved (" + drops().size() + " drop pages)");
		} else if (isMob) {
			if (entries.stream().noneMatch(e -> e.name().contains("Drops"))) tell(name + ": no drops chest to open");
		} else if (!mobs.isEmpty()) {
			List<String> left = mobs.stream().filter(m -> !pages.containsKey(name + " > " + m + " Drops") && !noDrops(name + " > " + m)).toList();
			tell(name + ": " + (left.isEmpty() ? "all " + mobs.size() + " mobs done" : "still to open: " + String.join(", ", left)));
		}
	}

	/** A menu reached from a bestiary page under a title of its own, such as a boss's tier drops. */
	private static void other(String title, List<Entry> entries) {
		// A boss's tiers share one title: the marked one says whose drops are showing.
		String tier = entries.stream().filter(e -> e.has("Showing this tier")).map(Entry::name).findFirst().orElse("");
		String key = String.join(" > ", java.util.stream.Stream.of(area, mob, title, tier).filter(s -> !s.isEmpty()).toList());
		Map<String, Entry> page = keep(key, entries);
		if (page == null) return;
		long found = page.values().stream().filter(e -> e.has("Drop Chance")).count();
		tell((tier.isEmpty() ? title : title + ", " + tier) + ": saved" + (found == 0 ? "" : ", " + found + " drop" + (found == 1 ? "" : "s")));
	}

	/** A mob whose page has been seen and offers no drops. */
	private static boolean noDrops(String key) {
		Map<String, Entry> page = pages.get(key);
		return page != null && page.values().stream().noneMatch(e -> e.name().contains("Drops"));
	}

	/** Adds what's on a page; null when there was nothing new. */
	private static Map<String, Entry> keep(String key, List<Entry> entries) {
		Map<String, Entry> page = pages.computeIfAbsent(key, k -> new LinkedHashMap<>());
		boolean fresh = false;
		for (Entry e : entries) {
			fresh |= page.put(e.colored() + "|" + String.join("|", e.lore().stream().filter(l -> l.contains("Drop Chance") || l.contains("| Lv")).toList()), e) == null;
		}
		if (!fresh) return null;
		save();
		return page;
	}

	/** Null for the blank panes that fill a menu. */
	private static Entry entry(int slot, ItemStack stack) {
		String name = Text.plain(stack.getHoverName()).strip();
		if (name.isEmpty()) return null;
		StringBuilder colored = new StringBuilder();
		stack.getHoverName().visit((style, part) -> {
			var color = style.getColor();
			colored.append(color == null ? "" : "{" + color.serialize() + "}").append(part);
			return Optional.empty();
		}, Style.EMPTY);
		List<String> lore = new ArrayList<>();
		var lines = stack.get(DataComponents.LORE);
		if (lines != null) for (Component line : lines.lines()) lore.add(Text.plain(line));
		return new Entry(slot, name, colored.toString().strip(), BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), lore);
	}

	private static void load() {
		try {
			if (Files.exists(file())) {
				Map<String, Map<String, Entry>> read = GSON.fromJson(Files.readString(file()), new TypeToken<LinkedHashMap<String, LinkedHashMap<String, Entry>>>() {
				}.getType());
				if (read != null) pages = read;
			}
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read the bestiary scan, starting a new one", e);
		}
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(pages));
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save the bestiary scan", e);
		}
	}

	private static void tell(String message) {
		Minecraft.getInstance().gui.getChat().addClientSystemMessage(Component.literal("§d[Zenith] §7" + message));
	}
}
