package dev.zenith.feature.custom;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.zenith.Zenith;
import dev.zenith.feature.custom.ItemCustomizer.Style;
import dev.zenith.ui.Toasts;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Whole outfits of looks, saved by name to change between at once. Armor looks are kept by where they are worn, so a
 * loadout goes on whatever armor you have on; the look of a held item stays with that one item.
 */
public final class Loadouts {
	static final int MOST = 50, NAME = 24;
	static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	static final class Loadout {
		String name = "";
		/** By slot name: "head", "chest", "legs", "feet". A plain look is kept too, so it takes the last one off. */
		Map<String, Style> armor = new LinkedHashMap<>();
		/** By the item's own key. */
		Map<String, Style> items = new LinkedHashMap<>();

		boolean plain() {
			return armor.values().stream().allMatch(Style::plain) && items.values().stream().allMatch(Style::plain);
		}
	}

	private static final class Saved {
		List<Loadout> loadouts = new ArrayList<>();
		/** What you had on before a loadout, when it wasn't saved anywhere. */
		Loadout last;
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static Saved saved = new Saved();
	/** Where the key goes on from when your look is none of the loadouts. */
	private static int at = -1;

	private Loadouts() {
	}

	static List<Loadout> all() {
		return saved.loadouts;
	}

	static Loadout last() {
		return saved.last;
	}

	public static List<String> names() {
		return saved.loadouts.stream().map(l -> l.name).toList();
	}

	/** The looks you have on now, or null with nothing on that can have one. */
	private static Loadout now() {
		Player player = Minecraft.getInstance().player;
		if (player == null) return null;
		Loadout l = new Loadout();
		for (EquipmentSlot slot : ARMOR) {
			String key = ItemCustomizer.key(player.getItemBySlot(slot));
			if (!key.isEmpty()) l.armor.put(slot.getName(), copy(ItemCustomizer.style(key)));
		}
		ItemStack held = player.getMainHandItem();
		String key = ItemCustomizer.key(held);
		// Only one with an id of its own, which is still the same item tomorrow.
		if (!key.isEmpty() && !key.startsWith("data:") && ItemCustomizer.armorSlot(held) == null) l.items.put(key, copy(ItemCustomizer.style(key)));
		return l.armor.isEmpty() && l.items.isEmpty() ? null : l;
	}

	private static Style copy(Style s) {
		return s == null ? new Style() : s.copy();
	}

	/** Saves what you have on under a name, with a number behind it when that is taken. Null if there is nothing to save. */
	static Loadout save(String name) {
		if (saved.loadouts.size() >= MOST) {
			Toasts.show("You have " + MOST + " loadouts. Delete one first", false);
			return null;
		}
		Loadout l = now();
		if (l == null) {
			Toasts.show("Put on your armor first", false);
			return null;
		}
		l.name = free(name, null);
		saved.loadouts.add(l);
		at = saved.loadouts.size() - 1;
		store();
		return l;
	}

	/** Puts what you have on in place of what a loadout had. */
	static void update(Loadout l) {
		Loadout now = now();
		if (now == null) {
			Toasts.show("Put on your armor first", false);
			return;
		}
		// A slot with nothing on keeps what the loadout had for it.
		l.armor.putAll(now.armor);
		l.items.putAll(now.items);
		store();
	}

	static void rename(Loadout l, String name) {
		if (!name.isBlank()) l.name = free(name, l);
		store();
	}

	static void delete(Loadout l) {
		saved.loadouts.remove(l);
		store();
	}

	private static String free(String typed, Loadout own) {
		String name = typed.strip();
		if (name.length() > NAME) name = name.substring(0, NAME).strip();
		boolean unnamed = name.isEmpty();
		String base = unnamed ? "Loadout" : name;
		for (int n = unnamed ? 1 : 2; unnamed && n == 1 || taken(name, own); n++) {
			String end = " " + n;
			name = base.substring(0, Math.min(base.length(), NAME - end.length())).strip() + end;
			unnamed = false;
		}
		return name;
	}

	private static boolean taken(String name, Loadout own) {
		return saved.loadouts.stream().anyMatch(l -> l != own && l.name.equalsIgnoreCase(name));
	}

	/** What a loadout makes of the things you have on, by their keys. */
	static Map<String, Style> looks(Loadout l) {
		Map<String, Style> out = new LinkedHashMap<>(l.items);
		Player player = Minecraft.getInstance().player;
		if (player != null) for (EquipmentSlot slot : ARMOR) {
			Style s = l.armor.get(slot.getName());
			String key = ItemCustomizer.key(player.getItemBySlot(slot));
			if (s != null && !key.isEmpty()) out.put(key, s);
		}
		return out;
	}

	/** Whether everything you have on looks as this loadout has it. */
	static boolean on(Loadout l) {
		Map<String, Style> looks = looks(l);
		if (looks.isEmpty()) return false;
		for (var e : looks.entrySet()) {
			Style now = ItemCustomizer.style(e.getKey());
			if (!e.getValue().same(now == null ? new Style() : now)) return false;
		}
		return true;
	}

	static boolean wear(Loadout l) {
		Map<String, Style> looks = looks(l);
		if (looks.isEmpty()) {
			Toasts.show("Put on your armor first", false);
			return false;
		}
		// A look that was never saved can be put back.
		Loadout now = now();
		if (now != null && !now.plain() && saved.loadouts.stream().noneMatch(Loadouts::on)) {
			now.name = "Last look";
			saved.last = now;
		} else if (l == saved.last) saved.last = null;
		looks.forEach((key, style) -> ItemCustomizer.put(key, style.copy()));
		ItemCustomizer.changed();
		at = saved.loadouts.indexOf(l);
		store();
		return true;
	}

	/** The key: on to the next loadout, and around again after the last. */
	public static void next() {
		if (!ready()) return;
		List<Loadout> all = saved.loadouts;
		if (all.isEmpty()) {
			Toasts.show("Save a loadout in the customizer first", false);
			return;
		}
		int from = at;
		// Two loadouts can be the same: the one last worn counts first.
		if (from < 0 || from >= all.size() || !on(all.get(from))) for (int i = 0; i < all.size(); i++) if (on(all.get(i))) {
			from = i;
			break;
		}
		Loadout l = all.get(Math.floorMod(from + 1, all.size()));
		if (wear(l)) Toasts.show("Loadout: " + l.name, true);
	}

	/** /z loadout name */
	public static void wear(String name) {
		if (!ready()) return;
		String wanted = name.strip().toLowerCase(Locale.ROOT);
		Loadout found = null;
		for (Loadout l : saved.loadouts) {
			String own = l.name.toLowerCase(Locale.ROOT);
			if (own.equals(wanted)) {
				found = l;
				break;
			}
			if (found == null && own.startsWith(wanted)) found = l;
		}
		if (found == null) Toasts.show("No loadout named " + name.strip(), false);
		else if (wear(found)) Toasts.show("Loadout: " + found.name, true);
	}

	/** /z loadout: the page, with the first thing you have on. */
	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		if (!ready() || mc.player == null) return;
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
			ItemStack s = mc.player.getItemBySlot(slot);
			if (ItemCustomizer.key(s).isEmpty()) continue;
			mc.setScreen(new CustomizeScreen(null, s.copy(), CustomizeScreen.Tab.LOADOUTS));
			return;
		}
		Toasts.show("Put on your armor first", false);
	}

	private static boolean ready() {
		if (ItemCustomizer.on()) return true;
		Toasts.show("Turn on Item Customizer in the Items tab first", false);
		return false;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("item-loadouts.json");
	}

	private static void store() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(saved));
		} catch (Exception e) {
			Zenith.LOG.error("Couldn't save loadouts", e);
		}
	}

	static void load() {
		try {
			if (!Files.exists(file())) return;
			Saved read = GSON.fromJson(Files.readString(file()), Saved.class);
			if (read == null || read.loadouts == null) return;
			read.loadouts.removeIf(l -> !sound(l));
			if (!sound(read.last)) read.last = null;
			saved = read;
		} catch (Exception e) {
			Zenith.LOG.error("Couldn't load loadouts", e);
		}
	}

	private static boolean sound(Loadout l) {
		if (l == null || l.name == null || l.armor == null || l.items == null) return false;
		l.armor.values().removeIf(s -> !ItemCustomizer.sound(s));
		l.items.values().removeIf(s -> !ItemCustomizer.sound(s));
		return true;
	}
}
