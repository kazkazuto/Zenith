package dev.zenith.profile;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How items really look in game, learned by looking: every pet and catalog item seen in a
 * menu is remembered as the server drew it (model, head skin, name and lore). {@code /l}
 * then shows a pet or a piece of equipment exactly as the game does when it has seen the
 * same one, and borrows the look (icon) of a near match when it hasn't.
 */
final class ItemLooks {
	private static final Path FILE = Cfg.dir().resolve("looks.nbt");
	private static final Pattern PET = Pattern.compile("^\\[Lvl (\\d+)] (.+)$");
	private static final Pattern RARITY = Pattern.compile("\\b(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL)\\b");
	/** Menu hints that belong to the menu the item was seen in, not to the item. */
	private static final Pattern HINT = Pattern.compile("^(Click|Left-click|Right-click|Shift-click|Left-Click|Right-Click|Shift-Click)\\b.*");

	/** Learned stacks: "pet:<type>:<rarity>:<level>", "pet:<type>:<rarity>", "item:<id>" and "uuid:<item uuid>". */
	private static final Map<String, ItemStack> looks = new HashMap<>();
	private static boolean loaded, dirty;
	// A cosmetic can be absent from the public catalog. Index only exact applied IDs
	// so another player's custom appearance never becomes the base item's look.
	private static final Map<String, ItemStack> cosmetics = new HashMap<>();

	static ItemStack cosmetic(String id) {
		if (id.isBlank()) return null;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) ensureLoaded(mc);
		return cosmetics.get(id.toLowerCase(Locale.ROOT));
	}

	private static void indexCosmetics(ItemStack stack) {
		if (!stack.has(DataComponents.PROFILE) && !stack.has(DataComponents.DYED_COLOR)) return;
		var custom = stack.get(DataComponents.CUSTOM_DATA);
		if (custom == null) return;
		var extra = custom.copyTag().getCompoundOrEmpty("extra");
		for (String key : List.of("item_skin_applied", "item_skin", "item_dye")) {
			boolean dye = key.equals("item_dye");
			if (!stack.has(dye ? DataComponents.DYED_COLOR : DataComponents.PROFILE)) continue;
			String id = extra.getCompoundOrEmpty(key).getStringOr(dye ? "dyeId" : "skinId", "");
			if (!id.isBlank()) cosmetics.put(id.toLowerCase(Locale.ROOT), stack);
		}
	}
	private static int ticks;
	/** The file is large after a catalogue scan, so it's written off the game thread and not for every menu. */
	private static final long SAVE_EVERY = 60_000;
	private static final java.util.concurrent.ExecutorService WRITER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "zenith-item-looks");
		t.setPriority(Thread.MIN_PRIORITY);
		return t;
	});
	private static long savedAt;

	private ItemLooks() {
	}

	static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
			ScreenEvents.afterTick(screen).register(s -> {
				if (++ticks % 10 == 0) learn(cs);
			});
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (dirty && mc.screen == null && System.currentTimeMillis() - savedAt > SAVE_EVERY) save();
		});
		// Leaving or quitting: write what's left and wait for it.
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(ItemLooks::flush));
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			flush();
			WRITER.shutdown();
			try {
				WRITER.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		});
	}

	/** Learns this screen's items now, adding the menu's own item ids to {@code seen}. */
	static void scan(AbstractContainerScreen<?> screen, java.util.Set<String> seen) {
		learn(screen);
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof net.minecraft.world.entity.player.Inventory) break;
			String id = slot.getItem().isEmpty() ? null : ItemData.id(slot.getItem());
			if (id != null) seen.add(id);
		}
	}

	static void flush() {
		if (dirty) save();
	}

	private static void learn(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		ensureLoaded(mc);
		for (Slot slot : screen.getMenu().slots) {
			ItemStack s = slot.getItem();
			if (s.isEmpty()) continue;
			String name = ItemData.name(s);
			Matcher pet = PET.matcher(name);
			if (pet.matches()) {
				rememberName(pet.group(2), s);
				String rarity = rarity(s);
				String base = "pet:" + norm(pet.group(2)) + ":" + rarity;
				remember(base + ":" + pet.group(1), s);
				remember(base, s);
				continue;
			}
			String id = ItemData.id(s);
			// By name too, for the trackers, which only hear names from chat. Menu buttons have no id.
			if (id != null) rememberName(name, s);
			// A skull with a skin and a rarity line is an item, even when it carries no catalog id (newer items often don't).
			else if (s.is(net.minecraft.world.item.Items.PLAYER_HEAD) && s.has(DataComponents.PROFILE) && rarity(s).length() > 0) rememberName(name, s);
			if (id != null) remember("item:" + id, s);
			String uuid = ItemData.unique(s);
			if (uuid != null && id != null) remember("uuid:" + uuid, s);
		}
	}

	private static void rememberName(String name, ItemStack seen) {
		String key = "name:" + norm(name);
		if (!looks.containsKey(key)) remember(key, seen);
	}

	private static void remember(String key, ItemStack seen) {
		ItemStack clean = seen.copyWithCount(1);
		List<Component> lore = new ArrayList<>(clean.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
		lore.removeIf(l -> HINT.matcher(Text.plain(l).trim()).matches());
		while (!lore.isEmpty() && Text.plain(lore.getLast()).isBlank()) lore.removeLast();
		clean.set(DataComponents.LORE, new ItemLore(lore));
		ItemStack old = looks.get(key);
		if (old != null && ItemStack.isSameItemSameComponents(old, clean)) return;
		looks.put(key, clean);
		indexCosmetics(clean);
		dirty = true;
	}

	/**
	 * A pet built from profile data, as the game shows it: the very same pet when one of
	 * this type, rarity and level has been seen, else its look with the built name and lore.
	 */
	static ItemStack pet(ItemStack built, String type, String rarity, String level) {
		String base = "pet:" + norm(type) + ":" + norm(rarity);
		ItemStack exact = get(base + ":" + level);
		if (exact != null) return keepGlint(exact.copy(), built);
		ItemStack near = get(base);
		return near == null ? built : withText(near, built);
	}

	/**
	 * An item built from profile data: the very item when it has been seen (same item UUID),
	 * else the look of one like it with the built name and lore, which carry its own stats.
	 */
	static ItemStack item(ItemStack built) {
		String uuid = ItemData.unique(built);
		ItemStack same = uuid == null ? null : get("uuid:" + uuid);
		if (same != null) return keepGlint(same.copyWithCount(built.getCount()), built);
		String id = ItemData.id(built);
		ItemStack seen = id == null ? null : get("item:" + id);
		return seen == null ? built : withText(seen, built);
	}

	/** The learned look (model, skin, colour) carrying the built name and lore. */
	private static ItemStack withText(ItemStack seen, ItemStack built) {
		ItemStack s = seen.copyWithCount(built.getCount());
		s.set(DataComponents.CUSTOM_NAME, built.get(DataComponents.CUSTOM_NAME));
		s.set(DataComponents.LORE, built.getOrDefault(DataComponents.LORE, ItemLore.EMPTY));
		return keepGlint(s, built);
	}

	private static ItemStack keepGlint(ItemStack s, ItemStack built) {
		Boolean glint = built.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
		if (glint != null) s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glint);
		return s;
	}

	/** The last item or pet seen with this name, or null. */
	static ItemStack named(String name) {
		return get("name:" + norm(name));
	}

	private static ItemStack get(String key) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null) ensureLoaded(mc);
		return looks.get(key);
	}

	/** The rarity a pet's lore ends with ("LEGENDARY PET"), or "" when it shows none. */
	private static String rarity(ItemStack s) {
		List<Component> lore = s.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
		for (int i = lore.size() - 1; i >= 0; i--) {
			Matcher m = RARITY.matcher(Text.plain(lore.get(i)));
			if (m.find()) return norm(m.group(1));
		}
		return "";
	}

	/** "Ender Dragon", "ender_dragon" and "ENDER DRAGON" all become "enderdragon". */
	static String norm(String s) {
		return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
	}

	private static void ensureLoaded(Minecraft mc) {
		if (loaded) return;
		loaded = true;
		if (!Files.exists(FILE)) return;
		try {
			CompoundTag root = NbtIo.readCompressed(FILE, NbtAccounter.create(256L * 1024 * 1024));
			RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, mc.level.registryAccess());
			for (String key : root.keySet()) {
				Tag t = root.get(key);
				ItemStack.OPTIONAL_CODEC.parse(ops, t).result().filter(s -> !s.isEmpty()).ifPresent(s -> {
					looks.putIfAbsent(key, s);
					indexCosmetics(s);
				});
			}
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Could not read learned item looks", e);
		}
	}

	private static void save() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || WRITER.isShutdown()) return;
		dirty = false;
		savedAt = System.currentTimeMillis();
		// The stored stacks are copies nothing changes, so a copy of the map is enough to write from.
		Map<String, ItemStack> snapshot = new HashMap<>(looks);
		RegistryOps<Tag> ops = RegistryOps.create(NbtOps.INSTANCE, mc.level.registryAccess());
		WRITER.execute(() -> {
			try {
				CompoundTag root = new CompoundTag();
				snapshot.forEach((key, s) -> ItemStack.OPTIONAL_CODEC.encodeStart(ops, s).result().ifPresent(t -> root.put(key, t)));
				Files.createDirectories(FILE.getParent());
				NbtIo.writeCompressed(root, FILE);
			} catch (IOException | RuntimeException e) {
				dev.zenith.Zenith.LOG.warn("Could not save learned item looks", e);
			}
		});
	}
}
