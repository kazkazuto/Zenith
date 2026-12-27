package dev.zenith.feature.item;

import dev.zenith.feature.recipe.Recipes.Part;
import dev.zenith.feature.recipe.Recipes.Recipe;
import dev.zenith.profile.ItemData;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

/** Read-only discovery. The only automated input is a labeled next-page arrow after a scan request. */
final class AccessoryScan {
	static final Pattern BAG = Pattern.compile("(?i)^Accessory Bag(?: \\((\\d+)/(\\d+)\\))?$");
	private static final Pattern NPC = Pattern.compile("(?i)^(?:Thaumaturgy|Accessory (?:Guide|List|Catalog|Book)|Missing Accessories|Accessories)(?:\\s*[-:· (].*)?$");
	private static final Pattern SOURCE = Pattern.compile("(?i)^(?:obtained (?:from|by)|obtain(?:able)? from|source|how to (?:obtain|get)|acquisition|drops? from)\\s*:?\\s+(.+)$");
	private static final Pattern ACCESSORY = Pattern.compile("(?i)\\bACCESSORY\\b\\)?$");
	private static final Pattern INGREDIENT = Pattern.compile("(?i)^(?:([\\d,]+)\\s*[×x]\\s+(.+)|(.+?)\\s+[×x]\\s*([\\d,]+))$");
	private static final int[] GRID = {10,11,12,19,20,21,28,29,30};
	private final AccessoryBook book;
	private final Set<String> visited = new HashSet<>();
	final BagUpgrades upgrades = new BagUpgrades();
	final Map<String, ItemStack> icons = new HashMap<>();
	private final Map<String, Boolean> ownership = new LinkedHashMap<>();
	private Path state;
	private String last;
	private long deadline;
	private int age;
	private boolean walking;
	String status = "";

	AccessoryScan(AccessoryBook book) { this.book = book; }
	static boolean npc(String title) { return NPC.matcher(title).matches(); }
	boolean walking() { return walking && System.currentTimeMillis() < deadline; }

	void player(UUID uuid) {
		Path path = AccessoryBook.DIR.resolve("thaumaturgy-" + uuid + ".json");
		if (path.equals(state)) return;
		state = path;
		upgrades.clear();
		ownership.clear();
		if (!Files.exists(state)) return;
		try {
			var data = com.google.gson.JsonParser.parseString(Files.readString(state)).getAsJsonObject();
			for (var entry : data.entrySet()) ownership.put(entry.getKey(), entry.getValue().getAsBoolean());
		} catch (IOException | RuntimeException e) { dev.zenith.Zenith.LOG.warn("Could not load Thaumaturgy",e); }
	}

	void clear() {
		upgrades.clear();
		ownership.clear();
		saveState();
	}

	private void saveState() {
		if (state == null) return;
		try {
			Files.createDirectories(AccessoryBook.DIR);
			Files.writeString(state, new com.google.gson.Gson().toJson(ownership));
		} catch (IOException e) { dev.zenith.Zenith.LOG.warn("Could not save Thaumaturgy",e); }
	}

	int scanned() { return ownership.size(); }

	Set<String> knownMissing() {
		Set<String> missing = new LinkedHashSet<>();
		ownership.forEach((name, owned) -> { if (!owned) missing.add(name); });
		return missing;
	}

	void apply(Set<String> ownedNames, boolean atNpc) {
		if (atNpc) ownedNames.removeIf(k -> Boolean.FALSE.equals(ownership.get(book.name(k))));
		ownership.forEach((name, owned) -> {
			if (owned) ownedNames.add(name);
		});
	}

	void start() {
		walking = true;
		deadline = System.currentTimeMillis() + 4500;
		visited.clear();
		last = null;
		status = "Reading pages…";
		age = 0;
	}

	void stop(String reason) {
		walking = false;
		status = reason;
	}

	void entered(boolean npc) {
		upgrades.clearSlots();
		age = 0;
		if (!npc || !walking()) stop("");
	}

	/** Return the current bag page only after the server has populated the menu. */
	List<String> tick(AbstractContainerScreen<?> menu, boolean npc, boolean bag) {
		var mc = Minecraft.getInstance();
		if (mc.player == null || mc.screen != menu) return null;
		if (walking && !walking()) stop("Page timed out");
		if (++age < 6 || (age - 6) % (walking ? 6 : 20) != 0) return null;
		var slots = menu.getMenu().slots.stream().filter(s -> s.container != mc.player.getInventory()).toList();
		if (slots.size() < 27) return null;
		if (!npc && !bag) {
			if (slots.size() >= 45 && preview(slots)) book.saveScan();
			return null;
		}
		if (bag) upgrades.clearSlots();
		boolean changed = false, populated = false, stateChanged = false;
		int arrow = -1;
		List<String> names = new ArrayList<>();
		for (Slot slot : slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String shown = ItemData.name(stack).strip();
			if (shown.isEmpty()) continue;
			int i = slot.index;
			if (i >= slots.size() - 9) {
				if (shown.matches("(?i).*\\bnext(?: page)?\\b.*")) arrow = i;
				if (shown.matches("(?i).*(?:back|close|page).*")) populated = true;
				continue;
			}
			if (npc && (i < 9 || i % 9 == 0 || i % 9 == 8)) continue;
			if (shown.matches("(?i)^(?:empty(?: slot)?|locked(?: slot)?|[-✔✖ ]+|.*glass pane)$")) continue;
			boolean missing = npc && (stack.is(net.minecraft.world.item.Items.GRAY_DYE) || stack.is(net.minecraft.world.item.Items.LIGHT_GRAY_DYE));
			String name = canonical(stack);
			if (missing && name == null && shown.matches("(?i)(?:(?:light )?gray dye|missing(?: accessory)?|locked accessory|unknown|\\?+)")) {
				for (String line : ItemData.lore(stack)) {
					String label = line.replaceFirst("(?i)^(?:name|item|accessory)\\s*:\\s*", "").strip();
					name = book.name(label);
					if (name != null) break;
					if (!label.equals(line.strip()) && !label.isBlank()) { name=label; break; }
				}
			}
			if (name == null) {
				if ((!npc && !tagged(stack)) || shown.matches("(?i)^(?:unknown|\\?+)$")) continue;
				name = shown.replaceFirst("^[✔✖✓✗•]+\\s*", "").replaceFirst("(?i)\\s*\\((?:missing|owned|locked|unlocked)\\)$", "").strip();
			}
			if (missing) name = name.replaceFirst("(?i)^(?:missing|locked|accessory)\\s*[:\\-]\\s*", "");
			if (name.isBlank() || name.matches("(?i)(?:(?:light )?gray dye|missing(?: accessory)?|locked accessory)")) continue;
			populated = true;
			names.add(name);
			if (bag) {
				String id = ItemData.stampedId(stack);
				upgrades.read(slot, id.isBlank() ? book.id(name) : id);
			}
			if (!missing) icons.put(name, stack.copyWithCount(1));
			if (npc || ownership.containsKey(name))
				stateChanged |= !Objects.equals(ownership.put(name, !missing), !missing);
			Recipe inline = npc && book.recipe(name) == null ? ingredients(name,stack) : null;
			changed |= book.remember(name, missing ? "" : ItemData.stampedId(stack), source(stack), inline);
		}
		if (changed) book.saveScan();
		if (stateChanged) {
			saveState();
			book.revision++;
		}
		if (npc && walking && !names.isEmpty()) {
			String fingerprint = String.join("\n", names);
			if (fingerprint.equals(last)) return null;
			if (!visited.add(fingerprint) || visited.size() > 64) stop("Repeated page");
			else if (arrow < 0) stop("Read " + visited.size() + " page(s)");
			else if (mc.getConnection() == null || !menu.getMenu().getCarried().isEmpty()) stop("Scan paused");
			else {
				last = fingerprint;
				status = "Read " + visited.size() + " page(s)";
				deadline = System.currentTimeMillis() + 4500;
				var m = menu.getMenu();
				mc.getConnection().send(new ServerboundContainerClickPacket(m.containerId, m.getStateId(), (short)arrow,
						(byte)0, ContainerInput.PICKUP, new Int2ObjectOpenHashMap<>(), HashedStack.EMPTY));
			}
		}
		return bag && populated ? names : null;
	}

	private String canonical(ItemStack stack) {
		String original = dev.zenith.core.Text.plain(ItemData.itemName(stack)).strip();
		if (!original.isEmpty() && tagged(stack)) return original;
		return book.name(ItemData.name(stack));
	}

	private static boolean tagged(ItemStack stack) {
		if (ItemData.lore(stack).stream().anyMatch(s -> ACCESSORY.matcher(s.strip()).find())) return true;
		var data = ItemData.data(stack).get("item_data");
		return data instanceof com.google.gson.JsonObject o && o.get("item_type") instanceof com.google.gson.JsonPrimitive p
				&& p.getAsString().equalsIgnoreCase("ACCESSORY");
	}

	private static String source(ItemStack stack) {
		for (String line : ItemData.lore(stack)) {
			var match = SOURCE.matcher(line.strip());
			if (match.matches() && !match.group(1).matches("(?i)(?:other|unknown|none|n/a|crafting|recipe)[.!]?"))
				return line.strip();
		}
		return "";
	}

	/** A counted ingredient list supplies costs, never an invented crafting layout. */
	private static Recipe ingredients(String name, ItemStack stack) {
		boolean reading = false;
		List<Part> parts = new ArrayList<>();
		for (String text : ItemData.lore(stack)) {
			String line = text.strip().replaceFirst("^[-•▸]\\s*", "");
			if (!reading) {
				reading = line.matches("(?i)(?:recipe|(?:crafting |recipe )?ingredients|materials needed):?");
				continue;
			}
			if (line.isBlank()) break;
			var match = INGREDIENT.matcher(line);
			if (!match.matches()) return null;
			String count = match.group(1) != null ? match.group(1) : match.group(4);
			String item = match.group(1) != null ? match.group(2) : match.group(3);
			count = count.replace(",", "");
			if (!count.matches("[1-9]\\d{0,6}")) return null;
			parts.add(new Part(item.strip(),Integer.parseInt(count)));
		}
		return parts.isEmpty() ? null : new Recipe(new Part(name,1),parts,"Ingredients","","Open the recipe for its layout");
	}

	private boolean preview(List<Slot> slots) {
		String type = ItemData.name(slots.get(23).getItem()).strip();
		boolean forge = type.equals("The Forge");
		if (!forge && !type.equals("Crafting Table")) return false;
		ItemStack result = slots.get(25).getItem();
		if (result.isEmpty()) return false;
		String name = canonical(result);
		if (name == null && tagged(result)) name = ItemData.name(result).strip();
		if (name == null || name.isBlank()) return false;
		List<Part> cells = new ArrayList<>();
		for (int index : GRID) {
			ItemStack stack = slots.get(index).getItem();
			String part = ItemData.name(stack).strip();
			if (part.isEmpty() || part.endsWith("Glass Pane")) cells.add(null);
			else cells.add(new Part(part, stack.getCount()));
		}
		if (cells.stream().allMatch(Objects::isNull)) return false;
		Recipe old = book.recipe(name);
		String time = forge && old != null && old.forge() ? old.time() : "";
		String requirement = forge && old != null && !"Ingredients".equals(old.process()) ? old.requirement() : "";
		if (forge && requirement.isBlank())
			requirement = ItemData.lore(slots.get(23).getItem()).stream().filter(s -> s.startsWith("Forged at") || s.contains(" Coins")).findFirst().orElse("");
		var recipe = new Recipe(new Part(name, result.getCount()), cells, forge ? type : null, time, requirement);
		return book.remember(name, ItemData.stampedId(result), source(result), recipe);
	}
}
