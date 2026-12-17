package dev.zenith.feature.recipe;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Zenith;
import dev.zenith.core.Text;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Walks /recipe for you: opens each item of the list in turn, writes down what its recipe menu holds, goes back, and
 * turns the page, into config/zenith/recipe-scan.json. Only items in the list's middle are clicked, and only the back
 * arrow in a recipe. Closing the menu stops it, and the next run carries on where it left off.
 */
public final class RecipeScan {
	/** "Recipes (1/6)". */
	private static final Pattern LIST = Pattern.compile("(?i)recipe.*?(\\d+)\\s*/\\s*(\\d+)");

	/** An item in a recipe menu. The coloured name and lore, the skin, model and dye are there to build icons and tooltips from. */
	private record Entry(int slot, String name, int count, String item, List<String> lore, String coloredName, List<String> coloredLore,
						 String skin, String model, Integer dye) {
	}

	private record Seen(String listName, int page, int slot, String title, List<Entry> slots) {
	}

	private enum Step {LIST, DETAIL, BACK}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	/** Ticks a menu has to hold still before it's read, and ticks to wait for one before giving up on it. */
	private static final int SETTLE = 6, PATIENCE = 80;

	private static Map<String, Seen> found = new LinkedHashMap<>();
	private static boolean active, hooked;
	private static Step step;
	private static int page, slot, waited, still, added, failures;
	private static String contents = "", clicked = "";

	private RecipeScan() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("recipe-scan.json");
	}

	public static void toggle() {
		if (active) {
			stop("Recipe scan stopped");
			return;
		}
		if (!hooked) {
			hooked = true;
			ClientTickEvents.END_CLIENT_TICK.register(RecipeScan::tick);
		}
		load();
		active = true;
		step = Step.LIST;
		page = 1;
		slot = 0;
		added = failures = waited = still = 0;
		contents = "";
		tell("Scanning every recipe. Leave the menu alone; press Esc to stop." + (found.isEmpty() ? "" : " " + found.size() + " already saved."));
		var connection = Minecraft.getInstance().getConnection();
		if (connection != null) connection.sendCommand("recipe");
	}

	private static void stop(String why) {
		active = false;
		save();
		tell(why + ": " + added + " new, " + found.size() + " recipes saved to config/zenith/recipe-scan.json");
	}

	private static void tick(Minecraft mc) {
		if (!active || mc.player == null) return;
		if (!(mc.screen instanceof AbstractContainerScreen<?> screen)) {
			// Between two menus there can be a gap; a menu that stays shut was closed.
			if (++waited > PATIENCE) stop("Recipe menu closed, scan stopped");
			return;
		}
		String title = Text.plain(screen.getTitle()).strip();
		List<Slot> own = screen.getMenu().slots.stream().filter(s -> s.container != mc.player.getInventory()).toList();
		List<Entry> entries = own.stream().filter(s -> !s.getItem().isEmpty()).map(s -> entry(s.index, s.getItem())).filter(java.util.Objects::nonNull).toList();
		String now = screen.getMenu().containerId + title + entries;
		still = now.equals(contents) ? still + 1 : 0;
		contents = now;
		if (++waited > PATIENCE) {
			// Something didn't answer. Skip that item and start the list again.
			if (++failures > 5) {
				stop("The menu stopped answering, scan stopped");
				return;
			}
			if (step != Step.LIST) slot++;
			step = Step.LIST;
			waited = still = 0;
			if (mc.getConnection() != null) mc.getConnection().sendCommand("recipe");
			return;
		}
		if (still < SETTLE || entries.isEmpty()) return;
		Matcher list = LIST.matcher(title);
		boolean onList = list.find();
		switch (step) {
			case LIST -> {
				if (!onList) return;
				int showing = Integer.parseInt(list.group(1));
				if (showing != page) {
					turn(screen, entries, showing < page ? "next" : "prev|previous|back");
					return;
				}
				// The list's items: columns 2 to 8 of the middle four rows.
				Entry next = entries.stream().filter(e -> e.slot() >= slot && e.slot() >= 9 && e.slot() < 45 && e.slot() % 9 >= 1 && e.slot() % 9 <= 7
						&& !done(key(page, e))).findFirst().orElse(null);
				if (next != null) {
					slot = next.slot();
					clicked = next.name();
					click(screen, slot);
					step = Step.DETAIL;
					waited = still = 0;
					return;
				}
				if (page >= Integer.parseInt(list.group(2))) {
					stop("Recipe scan finished");
					mc.player.closeContainer();
					return;
				}
				page++;
				slot = 0;
				waited = still = 0;
				tell("Page " + (page - 1) + " done, " + found.size() + " recipes so far.");
			}
			case DETAIL -> {
				if (onList) return;
				found.put(page + ":" + slot + ":" + clicked, new Seen(clicked, page, slot, title, entries));
				added++;
				failures = 0;
				save();
				step = Step.BACK;
				waited = still = 0;
				Entry back = entries.stream().filter(e -> e.name().matches("(?i).*(go back|back|return).*")).findFirst().orElse(null);
				if (back != null) click(screen, back.slot());
				else if (mc.getConnection() != null) mc.getConnection().sendCommand("recipe");
			}
			case BACK -> {
				if (!onList) return;
				slot++;
				step = Step.LIST;
				waited = still = 0;
			}
		}
	}

	/** Whether this item's recipe was read by a version that kept colours: earlier scans did not, and are done again. */
	private static boolean done(String key) {
		Seen seen = found.get(key);
		// Read by a version that kept colors and fonts: the pack's pill glyphs come with their font, or there are none.
		return seen != null && seen.slots().stream().anyMatch(e -> e.coloredName() != null && (e.coloredLore() == null
				|| e.coloredLore().stream().noneMatch(l -> l.matches("(?s).*[\ue100-\uf8ff].*")) || e.coloredLore().stream().anyMatch(l -> l.contains("\u00a7["))));
	}

	private static String key(int page, Entry e) {
		return page + ":" + e.slot() + ":" + e.name();
	}

	private static void turn(AbstractContainerScreen<?> screen, List<Entry> entries, String words) {
		Entry arrow = entries.stream().filter(e -> (e.slot() >= 45 || e.slot() < 9) && e.name().matches("(?i).*\\b(" + words + ")\\b.*")).findFirst().orElse(null);
		if (arrow == null) {
			stop("Couldn't find the page arrow, scan stopped");
			return;
		}
		click(screen, arrow.slot());
		still = 0;
		contents = "";
	}

	private static void click(AbstractContainerScreen<?> screen, int index) {
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) return;
		connection.send(new ServerboundContainerClickPacket(screen.getMenu().containerId, screen.getMenu().getStateId(), (short) index, (byte) 0,
				ContainerInput.PICKUP, new Int2ObjectOpenHashMap<>(), HashedStack.EMPTY));
	}

	/** Null for the blank panes that fill a menu. */
	private static Entry entry(int slot, ItemStack stack) {
		String name = Text.plain(stack.getHoverName()).strip();
		if (name.isEmpty()) return null;
		List<String> lore = new ArrayList<>();
		var lines = stack.get(DataComponents.LORE);
		if (lines != null) for (Component line : lines.lines()) lore.add(Text.plain(line));
		List<String> colored = new ArrayList<>();
		if (lines != null) for (Component line : lines.lines()) colored.add(legacy(line));
		String skin = null;
		var profile = stack.get(DataComponents.PROFILE);
		if (profile != null) for (var property : profile.partialProfile().properties().get("textures")) {
			skin = property.value();
			break;
		}
		var model = stack.get(DataComponents.ITEM_MODEL);
		String custom = model != null && !model.equals(stack.getItem().components().get(DataComponents.ITEM_MODEL)) ? model.toString() : null;
		var dye = stack.get(DataComponents.DYED_COLOR);
		return new Entry(slot, name, stack.getCount(), BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), lore, legacy(stack.getHoverName()), colored,
				skin, custom, dye == null ? null : dye.rgb());
	}

	/** Text as section-sign codes, with the colours and bold it was written in (any colour, not only the sixteen). */
	private static String legacy(Component text) {
		StringBuilder out = new StringBuilder();
		text.visit((style, part) -> {
			if (part.isEmpty()) return java.util.Optional.empty();
			out.append("\u00a7r");
			var color = style.getColor();
			if (color != null) {
				net.minecraft.ChatFormatting f = net.minecraft.ChatFormatting.getByName(color.serialize());
				if (f != null && f.isColor()) out.append('\u00a7').append(f.getChar());
				else {
					out.append("\u00a7x");
					for (char c : String.format("%06x", color.getValue()).toCharArray()) out.append('\u00a7').append(c);
				}
			}
			if (style.isBold()) out.append("\u00a7l");
			// The server's resource pack draws its rarity pills and stat icons in fonts of its own.
			if (style.getFont() instanceof net.minecraft.network.chat.FontDescription.Resource font && !font.equals(net.minecraft.network.chat.FontDescription.DEFAULT))
				out.append("\u00a7[").append(font.id()).append(']');
			out.append(part);
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		return out.toString();
	}

	private static void load() {
		try {
			if (Files.exists(file())) {
				Map<String, Seen> read = GSON.fromJson(Files.readString(file()), new TypeToken<LinkedHashMap<String, Seen>>() {
				}.getType());
				if (read != null) found = read;
			}
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read the recipe scan, starting a new one", e);
		}
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(found));
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save the recipe scan", e);
		}
	}

	static void tell(String message) {
		Minecraft.getInstance().gui.getChat().addClientSystemMessage(Component.literal("§d[Zenith] §7" + message));
	}
}
