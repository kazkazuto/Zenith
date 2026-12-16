package dev.zenith.profile;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Item looks that come with the mod, taken from the game's own catalogue by {@code /zenith scanitems}: only what an icon
 * needs (the game item, head texture, leather color, glint and model), by name. A scan writes the same shape to
 * {@code config/zenith/scanned-looks.json}, which is what gets shipped.
 */
final class ItemIcons {
	static final Path EXPORT = Cfg.dir().resolve("scanned-looks.json");
	private static final Pattern PET = Pattern.compile("^\\[Lvl \\d+] (.+)$");
	private static final Map<String, ItemStack> MADE = new HashMap<>();
	private static JsonObject shipped;

	private ItemIcons() {
	}

	/** The shipped look whose name starts with, or else holds, this: for a search typed short, like "end rune". */
	static ItemStack like(String search) {
		if (shipped == null) shipped = shipped();
		String key = ItemLooks.norm(search);
		if (key.length() < 4) return null;
		for (boolean start : new boolean[]{true, false})
			for (String name : new java.util.TreeSet<>(shipped.keySet()))
				if (start ? name.startsWith(key) : name.contains(key)) return get(name);
		return null;
	}

	/** The shipped look for an item or pet name, or null. */
	static ItemStack get(String name) {
		if (shipped == null) shipped = shipped();
		String key = ItemLooks.norm(name);
		ItemStack made = MADE.get(key);
		if (made != null) return made;
		if (!(shipped.get(key) instanceof JsonObject look)) return null;
		Identifier id = Identifier.tryParse(look.get("item").getAsString());
		Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
		if (item == Items.AIR) return null;
		made = new ItemStack(item);
		if (look.has("skin")) ProfileItems.skin(made, look.get("skin").getAsString());
		if (look.has("color")) made.set(DataComponents.DYED_COLOR, new DyedItemColor(look.get("color").getAsInt()));
		if (look.has("glint")) made.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, look.get("glint").getAsBoolean());
		if (look.has("model")) {
			Identifier model = Identifier.tryParse(look.get("model").getAsString());
			if (model != null) made.set(DataComponents.ITEM_MODEL, model);
		}
		MADE.put(key, made);
		return made;
	}

	private static JsonObject shipped() {
		try (InputStream in = ItemIcons.class.getResourceAsStream("/assets/zenith/item_looks.json")) {
			if (in == null) return new JsonObject();
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
				return JsonParser.parseReader(reader).getAsJsonObject();
			}
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Could not read the shipped item looks", e);
			return new JsonObject();
		}
	}

	/**
	 * Adds one menu item to an export, if it's a pet or an item in DragSim's public list: anything else a catalogue
	 * shows stays on this computer. No lore and nothing about who holds it.
	 */
	static void add(Map<String, JsonObject> to, ItemStack stack) {
		String name = Text.plain(stack.getHoverName()).trim();
		Matcher pet = PET.matcher(name);
		if (pet.matches()) name = pet.group(1);
		else {
			String id = ItemData.id(stack);
			if (id == null || Catalog.item(id) == null) return;
		}
		JsonObject look = new JsonObject();
		look.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
		var profile = stack.get(DataComponents.PROFILE);
		if (profile != null)
			for (var property : profile.partialProfile().properties().get("textures")) {
				look.addProperty("skin", property.value());
				break;
			}
		DyedItemColor color = stack.get(DataComponents.DYED_COLOR);
		if (color != null) look.addProperty("color", color.rgb());
		Boolean glint = stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
		if (glint != null) look.addProperty("glint", glint);
		Identifier model = stack.get(DataComponents.ITEM_MODEL);
		if (model != null && !model.equals(stack.getItem().components().get(DataComponents.ITEM_MODEL))) look.addProperty("model", model.toString());
		to.put(ItemLooks.norm(name), look);
	}

	/** Writes what was scanned, on top of earlier scans; returns how many the file holds. */
	static int export(Map<String, JsonObject> found) {
		Map<String, JsonElement> all = new TreeMap<>();
		try {
			if (Files.exists(EXPORT))
				for (var e : JsonParser.parseString(Files.readString(EXPORT)).getAsJsonObject().entrySet()) all.put(e.getKey(), e.getValue());
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Could not read the earlier item export", e);
		}
		all.putAll(found);
		JsonObject out = new JsonObject();
		all.forEach(out::add);
		try {
			Files.createDirectories(EXPORT.getParent());
			Files.writeString(EXPORT, new GsonBuilder().disableHtmlEscaping().create().toJson(out));
		} catch (IOException e) {
			dev.zenith.Zenith.LOG.warn("Could not write the item export", e);
		}
		return out.size();
	}
}
