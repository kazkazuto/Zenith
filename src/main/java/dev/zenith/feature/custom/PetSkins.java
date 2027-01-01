package dev.zenith.feature.custom;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.DropColours;
import dev.zenith.core.LootFeed;
import dev.zenith.core.Text;
import dev.zenith.feature.ActivePet;
import dev.zenith.profile.ItemData;
import dev.zenith.profile.ProfileItems;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Another skin for your pets, on your screen only: on the pet floating beside you, in the pet panel and in the pet menu.
 * Each pet has its own, kept under the id its item carries, so another of the same kind stays as it is.
 */
public final class PetSkins {
	/** What a DragSim skin says it is for: "Fits Black Cat pets.", "the appearance of your Wolf pet." */
	private static final Pattern FOR = Pattern.compile("(?i)\\b(?:your|fits) ([a-z0-9' -]{2,40}?) pets?\\b");
	private static final Pattern PET = Pattern.compile("^\\[Lvl (\\d+)] (.+?)(?: ✦)?$");
	private static final Pattern PAGE = Pattern.compile("\\((\\d+)\\s*/\\s*(\\d+)\\)");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** One of your pets, as the pet menu last showed it, and the skin picked for it. */
	static final class Pet {
		String name = "", color = "", texture = "", skin = "";
		int level;
		/** Not in the pet menu any more; kept for its skin, in case it comes back. */
		boolean gone;
	}

	/** What is saved. The pets go by {@link #key}. */
	private static final class Saved {
		Map<String, Pet> pets = new LinkedHashMap<>();
		/** Which one of each kind was last out, by the kind's name. */
		Map<String, String> out = new HashMap<>();
		/** The kinds that came out since without saying which one: by an autopet rule or a command. */
		Set<String> unsure = new HashSet<>();
		/** Skins from when a whole kind shared one, until the pet menu shows which pets there are. */
		Map<String, String> kinds = new HashMap<>();
		/** Whether the pet menu is set to show only your own. */
		boolean onlyMine;
	}

	private static Saved saved = new Saved();
	private static Map<String, SkinData.Head> all;
	private static int catalogOf = -1;

	/** A skin tried on in the customizer, or "" for the pet's own look; null while nothing is. */
	private static String tryPet = "", tryId;

	/** Your own pets floating nearby: the entity's id to the pet's key, and the kind of pet to its entity. */
	private static final Map<Integer, String> mine = new HashMap<>();
	private static final Map<String, Integer> stands = new HashMap<>();
	/** The pets that could be yours: since when they were in your reach, and where you were then. */
	private static final Map<Integer, Near> near = new HashMap<>();
	private static Object level;
	private static int summonedAt = -10_000;

	private record Near(int since, Vec3 you) {
	}

	/** The pages of the open pet menu read so far, and what was on the last one read. */
	private static final Map<Integer, Set<String>> pages = new HashMap<>();
	private static Object reading;
	/** The pets the open menu showed for the first time. */
	private static final Set<String> added = new HashSet<>();
	private static boolean inMenu;
	/** What each slot of the open pet menu showed last, and which page that was. */
	private static final Map<Integer, Held> slots = new HashMap<>();
	private static String slotsOf = "";

	private record Held(String key, String name, String color, String level) {
	}

	private static final Map<ItemStack, String> KEYS = new WeakHashMap<>();
	private static final Map<ItemStack, ItemStack> MADE = new WeakHashMap<>();
	private static final Map<String, ItemStack> ICONS = new HashMap<>();
	private static int ticks;

	private PetSkins() {
	}

	static void init() {
		load();
		HeadFrames.init();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			inMenu = mc.screen instanceof AbstractContainerScreen<?> menu && ActivePet.menu(menu);
			ticks++;
			if (!inMenu) {
				pages.clear();
				added.clear();
				reading = null;
				slots.clear();
			}
			find(mc);
		});
	}

	/** The skins there are, the SkyBlock ones first and DragSim's own with them, by id. */
	static Map<String, SkinData.Head> all() {
		var catalog = dev.zenith.profile.Catalog.all();
		if (all != null && catalog.size() == catalogOf) return all;
		catalogOf = catalog.size();
		all = new LinkedHashMap<>();
		Map<String, Set<String>> known = new HashMap<>();
		for (var item : catalog) {
			if (item.skin() == null || item.skin().isEmpty() || !item.name().endsWith("Skin")) continue;
			Matcher m = FOR.matcher(String.join(" ", item.description()).replaceAll("§.", ""));
			if (!m.find()) continue;
			String hash = SkinData.hash(item.skin());
			known.computeIfAbsent(m.group(1).toLowerCase(Locale.ROOT), k -> new HashSet<>()).add(hash);
			put(new SkinData.Head("ds:" + item.id(), item.name().replaceAll("§.", ""), m.group(1), List.of(item.skin()), 1));
		}
		var skins = SkinData.read("pet_skins.json").getAsJsonArray("skins");
		if (skins != null) for (JsonElement e : skins) {
			JsonObject o = e.getAsJsonObject();
			List<String> frames = new ArrayList<>();
			for (JsonElement f : o.getAsJsonArray("frames")) frames.add(SkinData.texture(f.getAsString()));
			String pet = o.get("pet").getAsString();
			Set<String> server = known.getOrDefault(pet.toLowerCase(Locale.ROOT), Set.of());
			// One still of a moving skin, or the same picture: the moving one takes its place.
			if (frames.size() > 1) all.values().removeIf(h -> h.id().startsWith("ds:") && h.applies().equalsIgnoreCase(pet) && frames.stream().anyMatch(t -> SkinData.hash(t).equals(SkinData.hash(h.textures().getFirst())))
					&& !petSkinPicked(h.id()));
			else if (server.contains(SkinData.hash(frames.getFirst())) && !petSkinPicked(o.get("id").getAsString())) continue;
			put(new SkinData.Head(o.get("id").getAsString(), o.get("name").getAsString(), pet, frames, o.has("ticks") ? o.get("ticks").getAsInt() : 1));
		}
		return all;
	}

	private static boolean petSkinPicked(String id) {
		return saved.pets.values().stream().anyMatch(p -> p.skin.equals(id));
	}

	private static void put(SkinData.Head h) {
		all.put(h.id(), h);
	}

	/** Whether any pet has another skin, so that which one is out has to be known. */
	public static boolean any() {
		return tryId != null || !saved.kinds.isEmpty() || saved.pets.values().stream().anyMatch(p -> !p.skin.isEmpty());
	}

	/** The keys of your pets that are known from the pet menu, the one that's out first. */
	static List<String> pets() {
		String out = out(Config.get().activePet);
		List<String> all = new ArrayList<>(saved.pets.keySet());
		all.removeIf(k -> saved.pets.get(k).gone);
		all.sort(java.util.Comparator.<String, Boolean>comparing(k -> !k.equals(out)).thenComparing(k -> saved.pets.get(k).name).thenComparing(k -> -saved.pets.get(k).level));
		return all;
	}

	/** One of your pets: "Black Cat", and its rarity's color code. */
	public record Owned(String name, String color) {
	}

	/** Every pet the pet menu last showed, for counting what you have for a recipe. */
	public static List<Owned> owned() {
		return saved.pets.values().stream().filter(p -> !p.gone).map(p -> new Owned(p.name, p.color)).toList();
	}

	/** The kind of pet it is: "Black Cat". */
	static String kind(String key) {
		Pet p = saved.pets.get(key);
		return p == null ? "" : p.name;
	}

	/** The pet as its menu names it: "[Lvl 100] Black Cat", in its rarity's color. */
	static String title(String key) {
		Pet p = saved.pets.get(key);
		return p == null ? "" : "§7[Lvl " + p.level + "] " + (p.color.isEmpty() ? "§f" : p.color) + p.name;
	}

	/** The picked skin's id, or "". */
	static String picked(String key) {
		Pet p = saved.pets.get(key);
		return p == null ? "" : p.skin;
	}

	static void pick(String key, String id) {
		Pet p = saved.pets.get(key);
		if (p == null) return;
		p.skin = id;
		save();
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(saved));
		} catch (Exception e) {
			Zenith.LOG.error("Couldn't save pet skins", e);
		}
	}

	/** Shows a skin on a pet without keeping it; a null id goes back to what's picked. */
	static void trial(String key, String id) {
		tryPet = key;
		tryId = id;
	}

	/** The skin a pet is drawn with now, or null for its own. */
	private static SkinData.Head skin(String key) {
		if (key == null || !ItemCustomizer.on()) return null;
		String id = tryId != null && key.equals(tryPet) ? tryId : picked(key);
		return id.isEmpty() ? null : all().get(id);
	}

	/** The head of your pet of this kind that's out, in the skin you picked, or null when it has none. */
	public static ItemStack icon(String kind) {
		return styled(out(kind));
	}

	/** A pet's head in the skin you picked, or null when it has none. */
	static ItemStack styled(String key) {
		SkinData.Head h = skin(key);
		if (h == null) return null;
		var face = HeadFrames.now(h);
		if (face == null) return null;
		ItemStack s = ICONS.computeIfAbsent(key, k -> new ItemStack(Items.PLAYER_HEAD));
		s.set(DataComponents.PROFILE, face);
		return s;
	}

	/** The pet's head as it really is, or null when it isn't known. */
	static ItemStack plain(String key) {
		Pet p = saved.pets.get(key);
		if (p == null) return null;
		if (p.texture.isEmpty()) return ProfileItems.icon(p.name);
		return PLAIN.computeIfAbsent(p.texture, t -> {
			ItemStack s = new ItemStack(Items.PLAYER_HEAD);
			ProfileItems.skin(s, t);
			return s;
		});
	}

	private static final Map<String, ItemStack> PLAIN = new HashMap<>();

	/** A pet in the pet menu with the skin you picked for it, or the stack itself. */
	static ItemStack forMenu(ItemStack stack) {
		if (!inMenu || !stack.is(Items.PLAYER_HEAD)) return stack;
		SkinData.Head h = skin(key(stack));
		if (h == null) return stack;
		var face = HeadFrames.now(h);
		if (face == null) return stack;
		ItemStack made = MADE.computeIfAbsent(stack, ItemStack::copy);
		made.set(DataComponents.PROFILE, face);
		return made;
	}

	/** What a pet in the pet menu is kept under: its own id, else everything that sets it apart. "" if it isn't a pet. */
	static String key(ItemStack stack) {
		return KEYS.computeIfAbsent(stack, s -> {
			Matcher m = PET.matcher(Text.plain(s.getHoverName()).strip());
			if (!m.matches()) return "";
			String id = ItemData.uuid(s);
			if (!id.isEmpty()) return id;
			String name = m.group(2), color = color(s, name);
			return settle(s, name + "|" + color + "|" + SkinData.look(texture(s)), name, color, m.group(1));
		});
	}

	/**
	 * A pet without an id is told apart by its picture, and the server can send another one for it while the menu is
	 * open. In the same slot, with the same name, color and level, it's still the same pet.
	 */
	private static String settle(ItemStack stack, String key, String name, String color, String level) {
		if (!(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> menu) || !ActivePet.menu(menu)) return key;
		String title = Text.plain(menu.getTitle());
		if (!title.equals(slotsOf)) slots.clear();
		slotsOf = title;
		var all = menu.getMenu().slots;
		int at = -1;
		for (int i = 0; i < all.size() && at < 0; i++) if (all.get(i).getItem() == stack && !(all.get(i).container instanceof net.minecraft.world.entity.player.Inventory)) at = i;
		if (at < 0) return key;
		Held was = slots.get(at);
		if (was != null && !was.key.equals(key) && was.name.equals(name) && was.color.equals(color) && was.level.equals(level)
				&& (picked(key).isEmpty() || !picked(was.key).isEmpty())) {
			// Unless that one only moved to another slot.
			String look = was.key.substring(was.key.lastIndexOf('|') + 1);
			boolean moved = false;
			for (Slot slot : all) moved |= slot.getItem() != stack && Text.plain(slot.getItem().getHoverName()).strip().endsWith(name) && SkinData.look(texture(slot.getItem())).equals(look);
			if (!moved) key = was.key;
		}
		slots.put(at, new Held(key, name, color, level));
		return key;
	}

	private static String color(ItemStack stack, String name) {
		String color = DropColours.colourOf(LootFeed.legacy(stack.getHoverName()), name);
		return color == null ? "" : color;
	}

	private static String texture(ItemStack stack) {
		var profile = stack.get(DataComponents.PROFILE);
		if (profile != null) for (var property : profile.partialProfile().properties().get("textures")) return property.value();
		return "";
	}

	/** Reads the open page of the pet menu: which pets there are, and which is out. */
	public static void read(AbstractContainerScreen<?> menu) {
		Map<String, ItemStack> here = new LinkedHashMap<>();
		boolean changed = false, more = false;
		for (Slot slot : menu.getMenu().slots) {
			ItemStack stack = slot.getItem();
			if (stack.isEmpty() || slot.container instanceof net.minecraft.world.entity.player.Inventory) continue;
			String label = Text.plain(stack.getHoverName()).strip();
			if (label.equalsIgnoreCase("Next Page") || label.equalsIgnoreCase("Previous Page")) more = true;
			if (label.equals("Pet visibility")) {
				boolean only = ActivePet.lore(stack).stream().anyMatch(l -> l.startsWith("►") && l.contains("Only your pet"));
				changed |= only != saved.onlyMine;
				saved.onlyMine = only;
			}
			String key = key(stack);
			if (!key.isEmpty()) here.put(key, stack);
		}
		if (here.isEmpty()) return;
		for (var e : here.entrySet()) {
			ItemStack stack = e.getValue();
			Matcher m = PET.matcher(Text.plain(stack.getHoverName()).strip());
			if (!m.matches()) continue;
			String name = m.group(2), color = color(stack, name), texture = texture(stack), look = SkinData.look(texture);
			int level = Integer.parseInt(m.group(1));
			Pet p = saved.pets.get(e.getKey());
			if (p == null) {
				saved.pets.put(e.getKey(), p = new Pet());
				added.add(e.getKey());
			}
			if (p.level != level || p.gone || !p.name.equals(name) || !p.color.equals(color) || !SkinData.look(p.texture).equals(look) && (p.texture.isEmpty() || !e.getKey().contains("|") || e.getKey().endsWith(look))) {
				p.name = name;
				p.level = level;
				p.color = color;
				p.texture = texture;
				p.gone = false;
				changed = true;
			}
			if (ActivePet.out(stack)) changed |= !e.getKey().equals(saved.out.put(name, e.getKey())) | saved.unsure.remove(name);
		}
		// Only once the page has stopped changing, and all of them were seen, can a pet be missing.
		Matcher page = PAGE.matcher(Text.plain(menu.getTitle()));
		int at = 1, total = more ? Integer.MAX_VALUE : 1;
		if (page.find()) {
			at = Integer.parseInt(page.group(1));
			total = Integer.parseInt(page.group(2));
		}
		if (here.keySet().equals(reading)) pages.put(at, Set.copyOf(here.keySet()));
		reading = Set.copyOf(here.keySet());
		if (pages.size() == total) changed |= complete();
		if (changed) save();
	}

	/** Every page was seen: pets that weren't on one are gone, and skins from before go to one of their kind. */
	private static boolean complete() {
		Set<String> seen = new HashSet<>();
		pages.values().forEach(seen::addAll);
		boolean changed = false;
		for (var e : List.copyOf(saved.pets.entrySet())) {
			Pet old = e.getValue();
			if (seen.contains(e.getKey()) || old.gone) continue;
			changed = true;
			old.gone = true;
			if (old.skin.isEmpty()) {
				saved.pets.remove(e.getKey());
				continue;
			}
			// The same pet under a new id: never one that was there all along.
			for (String key : added) {
				Pet now = saved.pets.get(key);
				if (now == null || !now.skin.isEmpty() || !now.name.equals(old.name) || !now.color.equals(old.color) || now.level < old.level || !SkinData.look(now.texture).equals(SkinData.look(old.texture))) continue;
				now.skin = old.skin;
				saved.pets.remove(e.getKey());
				break;
			}
		}
		for (var e : saved.kinds.entrySet()) {
			String out = saved.out.get(e.getKey());
			String to = seen.contains(out) ? out : seen.stream().filter(k -> kind(k).equals(e.getKey())).max(java.util.Comparator.comparingInt(k -> saved.pets.get(k).level)).orElse(null);
			if (to != null && picked(to).isEmpty()) saved.pets.get(to).skin = e.getValue();
			changed = true;
		}
		saved.kinds.clear();
		return changed;
	}

	/** The server says a pet came out: the one clicked in the menu, or null when it wasn't a click. */
	public static void summoned(String kind, ItemStack clicked) {
		summonedAt = ticks;
		stands.remove(kind);
		String key = clicked == null ? "" : key(clicked);
		if (key.isEmpty()) saved.unsure.add(kind);
		else {
			saved.unsure.remove(kind);
			saved.out.put(kind, key);
		}
		if (any()) save();
	}

	/**
	 * Your pet of this kind that's out: the one the menu or a click showed, else the only one it can be, else the
	 * one of those that was out last. Null when it's not clear.
	 */
	static String out(String kind) {
		if (kind == null || kind.isEmpty()) return null;
		String known = saved.out.get(kind);
		if (known != null && kind(known).equals(kind) && !saved.unsure.contains(kind)) return known;
		Config c = Config.get();
		List<String> can = new ArrayList<>(saved.pets.keySet());
		can.removeIf(k -> saved.pets.get(k).gone || !kind(k).equals(kind));
		if (kind.equals(c.activePet)) {
			narrow(can, p -> p.color.equals(c.activePetColor));
			narrow(can, p -> p.level == c.activePetLevel);
		}
		Minecraft mc = Minecraft.getInstance();
		if (can.size() > 1 && stands.containsKey(kind) && mc.level != null && mc.level.getEntity(stands.get(kind)) instanceof ArmorStand stand) {
			String look = SkinData.look(texture(stand.getItemBySlot(EquipmentSlot.HEAD)));
			narrow(can, p -> SkinData.look(p.texture).equals(look));
		}
		return can.size() == 1 ? can.getFirst() : can.contains(known) ? known : null;
	}

	/** Keeps the pets that fit, unless none does. */
	private static void narrow(List<String> keys, java.util.function.Predicate<Pet> fits) {
		if (keys.stream().anyMatch(k -> fits.test(saved.pets.get(k)))) keys.removeIf(k -> !fits.test(saved.pets.get(k)));
	}

	/** Opens the customizer on a pet hovered in the pet menu. */
	static boolean openFrom(Screen screen, ItemStack stack) {
		if (!(screen instanceof AbstractContainerScreen<?> menu) || !ActivePet.menu(menu)) return false;
		String pet = key(stack);
		if (pet.isEmpty()) return false;
		read(menu);
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.setScreen(CustomizeScreen.forPet(screen, pet)));
		return true;
	}

	/** Which of the pets floating around are yours. Their label has the level and the kind, but not whose they are. */
	private static void find(Minecraft mc) {
		mine.clear();
		if (level != mc.level) {
			level = mc.level;
			stands.clear();
			near.clear();
			summonedAt = -10_000;
		}
		if (mc.player == null || mc.level == null || !any()) return;
		Config c = Config.get();
		find(mc, c.activePet, c.activePetLevel);
		if (c.goopOut && !c.activePet.equals("Goop")) find(mc, "Goop", c.goopLevel);
	}

	private static void find(Minecraft mc, String kind, int level) {
		if (kind.isEmpty()) return;
		String me = mc.player.getGameProfile().name();
		Integer held = stands.get(kind);
		if (held != null) {
			// Yours comes along: one that's left behind was someone else's.
			if (mc.level.getEntity(held) instanceof ArmorStand stand && stand.distanceToSqr(mc.player) < 24 * 24 && whose(stand, me, kind, level) != Whose.OTHER) {
				String key = out(kind);
				if (key != null) mine.put(held, key);
				return;
			}
			stands.remove(kind);
		}
		List<ArmorStand> can = new ArrayList<>();
		for (ArmorStand stand : mc.level.getEntitiesOfClass(ArmorStand.class, mc.player.getBoundingBox().inflate(12))) {
			Whose whose = whose(stand, me, kind, level);
			if (whose == Whose.YOURS) {
				stands.put(kind, stand.getId());
				return;
			}
			if (whose == Whose.MAYBE) can.add(stand);
		}
		near.keySet().removeIf(id -> !(mc.level.getEntity(id) instanceof ArmorStand s) || s.distanceToSqr(mc.player) > 12 * 12);
		// Of those, the ones that look like it.
		String key = out(kind);
		if (key != null && !saved.pets.get(key).texture.isEmpty()) {
			String look = SkinData.look(saved.pets.get(key).texture);
			if (can.stream().anyMatch(s -> looks(s, look))) can.removeIf(s -> !looks(s, look));
		}
		int since = ticks - summonedAt;
		if (since <= 40) {
			// Just summoned: the one that appeared with it.
			List<ArmorStand> fresh = can.stream().filter(s -> s.tickCount <= since + 5).toList();
			if (fresh.size() == 1) stands.put(kind, fresh.getFirst().getId());
			return;
		}
		List<Player> others = new ArrayList<>();
		for (Player p : mc.level.players()) if (p != mc.player && !p.isSpectator() && real(mc, p)) others.add(p);
		// Nobody else's it could be, or you're the one it stays by.
		List<ArmorStand> yours = new ArrayList<>(), along = new ArrayList<>();
		for (ArmorStand s : can) {
			Near n = near.computeIfAbsent(s.getId(), id -> new Near(ticks, mc.player.position()));
			double far = s.distanceToSqr(mc.player);
			int here = ticks - n.since;
			if (!others.stream().allMatch(p -> p.distanceToSqr(s) > far)) {
				// Someone passing by it; it starts over, unless only your own pet is ever shown.
				if (!saved.onlyMine) near.remove(s.getId());
				if (!saved.onlyMine || can.size() > 1) continue;
			}
			boolean alone = can.size() == 1 && (saved.onlyMine || others.stream().allMatch(p -> p.distanceToSqr(s) > 16 * 16));
			if (here < (alone ? 5 : 40)) continue;
			yours.add(s);
			if (n.you.distanceToSqr(mc.player.position()) > 8 * 8) along.add(s);
		}
		// Two that could be: the one that came along when you went somewhere.
		if (yours.size() > 1) yours = along;
		if (yours.size() == 1) stands.put(kind, yours.getFirst().getId());
	}

	private static boolean looks(ArmorStand stand, String look) {
		return SkinData.look(texture(stand.getItemBySlot(EquipmentSlot.HEAD))).equals(look);
	}

	/** A player someone is playing, rather than one of the server's townspeople. */
	private static boolean real(Minecraft mc, Player p) {
		return p.getUUID().version() != 2 && mc.getConnection() != null && mc.getConnection().getPlayerInfo(p.getUUID()) != null;
	}

	enum Whose { YOURS, MAYBE, OTHER }

	private static Whose whose(ArmorStand stand, String me, String kind, int level) {
		if (stand.isRemoved() || stand.getCustomName() == null || !stand.getItemBySlot(EquipmentSlot.HEAD).is(Items.PLAYER_HEAD)) return Whose.OTHER;
		return whose(Text.plain(stand.getCustomName()), me, kind, level);
	}

	/** Whose pet of this kind a label is on: "[Lvl 100] Black Cat" doesn't say, "[Lvl 100] You's Black Cat" does. */
	static Whose whose(String label, String me, String kind, int level) {
		Matcher m = PET.matcher(label.strip());
		if (!m.matches()) return Whose.OTHER;
		if (m.group(2).equals(me + "'s " + kind) || m.group(2).equals(me + "’s " + kind)) return Whose.YOURS;
		return m.group(2).equals(kind) && (level == 0 || Integer.parseInt(m.group(1)) == level) ? Whose.MAYBE : Whose.OTHER;
	}

	/** Puts the picked skin on your pet as it's about to be drawn. */
	public static void wear(ArmorStand stand, HumanoidRenderState state) {
		if (mine.isEmpty()) return;
		SkinData.Head h = skin(mine.get(stand.getId()));
		var face = h == null ? null : HeadFrames.now(h);
		if (face == null) return;
		state.headItem.clear();
		state.wornHeadType = SkullBlock.Types.PLAYER;
		state.wornHeadProfile = face;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("pet-looks.json");
	}

	private static String steady(String key) {
		int at = key.lastIndexOf('|');
		return at < 0 ? key : key.substring(0, at + 1) + SkinData.look(key.substring(at + 1));
	}

	static void load() {
		try {
			if (!Files.exists(file())) return;
			JsonObject o = GSON.fromJson(Files.readString(file()), JsonObject.class);
			Saved s = new Saved();
			if (o != null && o.has("pets")) s = GSON.fromJson(o, Saved.class);
			else if (o != null) s.kinds.putAll(GSON.fromJson(o, new TypeToken<LinkedHashMap<String, String>>() {
			}.getType()));
			s.pets.values().removeIf(p -> p == null || p.name == null || p.color == null || p.texture == null || p.skin == null);
			if (s.out == null || s.unsure == null || s.kinds == null) return;
			// From before a moving skin's pictures counted as one: what was kept under any of them goes together.
			Map<String, Pet> pets = new LinkedHashMap<>();
			s.pets.forEach((k, p) -> pets.merge(steady(k), p, (a, b) -> {
				Pet keep = a.skin.isEmpty() && !b.skin.isEmpty() ? b : a;
				keep.gone = a.gone && b.gone;
				keep.level = Math.max(a.level, b.level);
				return keep;
			}));
			s.pets = pets;
			s.out.replaceAll((kind, k) -> steady(k));
			saved = s;
			KEYS.clear();
			slots.clear();
		} catch (Exception e) {
			Zenith.LOG.error("Couldn't load pet skins", e);
		}
	}
}
