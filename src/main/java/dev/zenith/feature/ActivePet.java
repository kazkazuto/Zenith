package dev.zenith.feature;

import dev.zenith.core.Area;
import dev.zenith.Config;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.DropColours;
import dev.zenith.core.LootFeed;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.feature.custom.PetSkins;
import dev.zenith.profile.ProfileItems;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The pet you have out, on a movable panel: its head (with its skin), level and name. Read from the /pet menu, the
 * server's summon and autopet lines, and the pet floating beside you. Skins are remembered from the menu, pet by pet, so
 * a summon or autopet shows the right one.
 */
public final class ActivePet extends Feature implements Hud.Element {
	private static final Pattern MENU = Pattern.compile("^Pets(?: Menu)?(?:\\s*\\(\\d+\\s*/\\s*\\d+\\))?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern PET = Pattern.compile("^\\[Lvl (\\d+)] (.+?)(?: ✦)?$");
	private static final Pattern AUTOPET = Pattern.compile("^Autopet equipped your \\[Lvl (\\d+)] (.+?)(?: ✦)?! VIEW RULE");
	private static final Pattern SUMMON = Pattern.compile("^You summoned your (.+?)(?: ✦)?!$");
	private static final Pattern ACTIVATED = Pattern.compile("^Activated \\[Lvl (\\d+)] (.+?)(?: ✦)?!$");
	private static final Pattern DEACTIVATED = Pattern.compile("^Deactivated (?:your )?(?:\\[Lvl \\d+] )?(.+?)(?: ✦)?!$");
	private static final String GOOP = "Goop";
	private static final Pattern DESPAWN = Pattern.compile("^You despawned your (.+?)(?: ✦)?!$");
	private static final Pattern LEVELLED = Pattern.compile("^Your (.+?)(?: ✦)? leveled up to level (\\d+)!");

	private final ColorSetting textColor = add(new ColorSetting("textColor", "Level color", "The level in front of the pet's name. The name keeps its rarity color.", 0xFFAAAAAA));
	private final BoolSetting rgb = add(new BoolSetting("rgb", "RGB text", "Flowing rainbow text instead.", false));

	/** The pet last clicked in the menu: two of one kind can wear different skins, and only the click says which. */
	private String pickedName = "", pickedSkin = "";
	private int pickedLevel;
	private long pickedUntil;
	private ItemStack pickedStack;
	private static ActivePet instance;

	/** The head as the pet floating beside you wears it, which shows its skin. */
	private ItemStack worn;
	private int ticks;
	/** The saved skin's head, kept until the texture changes. */
	private ItemStack made;
	private String madeFrom = "";

	public ActivePet() {
		super("activePet", "Active Pet", "Your summoned pet's head, level and name on a movable panel. Open /pet (every page) first so it can save your pets' skins, and again after changing one.", Category.TRACKERS, true);
	}

	@Override
	public void init() {
		instance = this;
		Hud.register(this);
		Chat.listen(l -> {
			if (!tracking()) return;
			String legacy = LootFeed.legacy(l.component());
			for (String raw : l.text().split("\\R")) line(raw.strip(), legacy);
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null || mc.level == null || ++ticks % 10 != 0) return;
			if (!tracking()) {
				// Recipes count your pets whether or not anything here is on.
				if (mc.screen instanceof AbstractContainerScreen<?> menu && menu(menu)) PetSkins.read(menu);
				return;
			}
			if (!Config.get().petSkinsHinted && Config.get().petSkins.isEmpty() && mc.screen == null && mc.getCurrentServer() != null
					&& mc.getCurrentServer().ip.toLowerCase(Locale.ROOT).contains("dragsim")) {
				Config.get().petSkinsHinted = true;
				Config.save();
				mc.gui.getChat().addClientSystemMessage(Component.literal("§d[Zenith] §7Open §f/pet §7once (every page) so the pet panel can show your pets and their skins."));
			}
			if (mc.screen instanceof AbstractContainerScreen<?> menu && MENU.matcher(Text.plain(menu.getTitle()).strip()).matches()) {
				read(menu);
				PetSkins.read(menu);
			}
			sidebar();
			leftRift(mc);
			look(mc);
		});
	}

	/** Whether a menu is the pet menu, any page of it. */
	public static boolean menu(AbstractContainerScreen<?> menu) {
		return MENU.matcher(Text.plain(menu.getTitle()).strip()).matches();
	}

	/** The lines under a pet in the pet menu. */
	public static java.util.List<String> lore(ItemStack stack) {
		return PetBinds.lore(stack);
	}

	/** Whether a pet in the pet menu is the one that's out. */
	public static boolean out(ItemStack stack) {
		return PetBinds.summoned(PetBinds.lore(stack));
	}

	/** A click in a menu, before the server hears of it. */
	public static void clicked(AbstractContainerScreen<?> menu, Slot slot) {
		if (instance != null && slot != null && MENU.matcher(Text.plain(menu.getTitle()).strip()).matches()) instance.pick(slot.getItem());
	}

	private void pick(ItemStack stack) {
		Matcher m = PET.matcher(Items.name(stack).strip());
		if (!m.matches() || PetBinds.summoned(PetBinds.lore(stack))) return;
		pickedName = m.group(2);
		pickedLevel = Integer.parseInt(m.group(1));
		pickedSkin = texture(stack);
		pickedStack = stack;
		pickedUntil = System.currentTimeMillis() + 5_000;
	}

	/** The server has summoned a pet: wear the skin of the one that was clicked. */
	private void summoned(String name) {
		boolean clicked = name.equals(pickedName) && System.currentTimeMillis() <= pickedUntil;
		PetSkins.summoned(name, clicked ? pickedStack : null);
		if (!name.equals(pickedName) || System.currentTimeMillis() > pickedUntil) return;
		pickedUntil = 0;
		Config c = Config.get();
		if (!name.equals(c.activePet)) return;
		c.activePetSkin = pickedSkin;
		c.activePetLevel = pickedLevel;
		worn = null;
		Config.save();
	}

	private void line(String line, String legacy) {
		if (Chat.fromPlayer(line)) return;
		Matcher m;
		if ((m = AUTOPET.matcher(line)).find()) {
			// An autopet rule doesn't say which skin, so the one remembered from a click no longer counts.
			Config.get().activePetSkin = "";
			worn = null;
			PetSkins.summoned(m.group(2), null);
			set(m.group(2), Integer.parseInt(m.group(1)), DropColours.colourOf(legacy, m.group(2)));
		}
		else if ((m = ACTIVATED.matcher(line)).matches()) {
			set(m.group(2), Integer.parseInt(m.group(1)), DropColours.colourOf(legacy, m.group(2)));
			summoned(m.group(2));
		}
		else if ((m = SUMMON.matcher(line)).matches()) {
			set(m.group(1), 0, DropColours.colourOf(legacy, m.group(1)));
			summoned(m.group(1));
		}
		else if ((m = DESPAWN.matcher(line)).matches() || (m = DEACTIVATED.matcher(line)).matches()) gone(m.group(1));
		else if ((m = LEVELLED.matcher(line)).find() && m.group(1).equals(Config.get().activePet)) set(m.group(1), Integer.parseInt(m.group(2)), DropColours.colourOf(legacy, m.group(1)));
	}

	private static boolean rift() {
		return Area.place() == Area.Place.RIFT;
	}

	/** The Goop alert needs to know your pet too, with this panel off. */
	private boolean tracking() {
		return enabled() || TopBar.showing() || dev.zenith.feature.rift.GoopPetAlert.on() || PetSkins.any();
	}

	/** Whether a Goop is out, in your own slot or beside your pet. */
	public static boolean goopOut(Minecraft mc) {
		return Config.get().goopOut || Config.get().activePet.equals(GOOP) || goopBesideYou(mc);
	}

	/** Whether a Goop is out next to your other pet. */
	private static boolean goopBeside() {
		return Config.get().goopOut && rift() && !Config.get().activePet.equals(GOOP);
	}

	/** A pet put away. With a Goop beside it, the other one stays. */
	private void gone(String name) {
		Config c = Config.get();
		if (c.goopOut && name.equals(GOOP)) {
			c.goopOut = false;
			Config.save();
		} else if (c.goopOut && name.equals(c.activePet)) {
			c.goopOut = false;
			set(GOOP, c.goopLevel, null);
		} else set("", 0, null);
	}

	/** A new pet out; a level of 0 keeps what's known for the same pet. */
	private void set(String name, int level, String color) {
		Config c = Config.get();
		// A Goop never takes another pet's place: it comes out beside it (in the Rift, which the scoreboard may not say yet).
		if (name.equals(GOOP) && !c.activePet.isEmpty() && !c.activePet.equals(GOOP)) {
			c.goopOut = true;
			if (level > 0) c.goopLevel = level;
			Config.save();
			return;
		}
		if (rift() && !name.isEmpty() && !name.equals(GOOP) && c.activePet.equals(GOOP)) {
			c.goopOut = true;
			c.goopLevel = c.activePetLevel;
		}
		if (name.isEmpty()) c.goopOut = false;
		show(name, level, color);
	}

	/** The pet in your own slot; a level of 0 keeps what's known for the same pet. */
	private void show(String name, int level, String color) {
		Config c = Config.get();
		boolean same = name.equals(c.activePet);
		// Two rarities of one pet share a name, so the color can change on its own.
		boolean recolored = color != null && !color.equals(c.activePetColor);
		if (same && !recolored && (level == 0 || level == c.activePetLevel)) return;
		if (color != null) c.activePetColor = color;
		else if (!same) c.activePetColor = "";
		if (same && level == 0) level = c.activePetLevel;
		c.activePet = name;
		c.activePetLevel = level;
		if (!same) {
			worn = null;
			c.activePetSkin = "";
		}
		Config.save();
	}

	private static final Pattern SIDEBAR = Pattern.compile("^Pet:\\s*(?:\\[Lvl (\\d+)]\\s*)?(.+?)(?:\\s*✦)?$");

	/** The scoreboard's "Pet:" line is the server's own word on which pet is yours. */
	private void sidebar() {
		java.util.List<String> lines = Area.sidebar(), colored = Area.sidebarColored();
		for (int i = 0; i < lines.size(); i++) {
			Matcher m = SIDEBAR.matcher(lines.get(i).strip());
			if (!m.matches()) continue;
			String name = m.group(2).strip();
			show(name.equalsIgnoreCase("None") ? "" : name, m.group(1) == null ? 0 : Integer.parseInt(m.group(1)),
					i < colored.size() ? DropColours.colourOf(colored.get(i), name) : null);
			return;
		}
	}

	private void read(AbstractContainerScreen<?> menu) {
		Map<String, String> skins = Config.get().petSkins;
		boolean changed = false;
		// Two can show as out in the Rift: the Goop is taken second, so it lands beside the other.
		java.util.List<Object[]> out = new java.util.ArrayList<>();
		for (Slot slot : menu.getMenu().slots) {
			ItemStack stack = slot.getItem();
			Matcher m = PET.matcher(Items.name(stack).strip());
			if (!m.matches()) continue;
			String name = m.group(2), texture = texture(stack);
			int level = Integer.parseInt(m.group(1));
			boolean isOut = PetBinds.summoned(PetBinds.lore(stack));
			if (isOut) out.add(new Object[]{name, level, DropColours.colourOf(LootFeed.legacy(stack.getHoverName()), name), texture});
			if (texture.isEmpty()) continue;
			changed |= !texture.equals(skins.put(name + "|" + level, texture));
			// Two pets of one kind: the one that's out, else the higher level, stands for the name.
			if (isOut || !skins.containsKey(name) || level >= best.getOrDefault(name, 0)) {
				best.put(name, level);
				changed |= !texture.equals(skins.put(name, texture));
			}
		}
		out.sort(java.util.Comparator.comparing(p -> GOOP.equals(p[0])));
		for (Object[] p : out) {
			set((String) p[0], (Integer) p[1], (String) p[2]);
			Config c = Config.get();
			// The menu marks the one that's out, so its skin is the right one.
			if (p[0].equals(c.activePet) && !p[3].equals("") && !p[3].equals(c.activePetSkin)) {
				c.activePetSkin = (String) p[3];
				worn = null;
				changed = true;
			}
		}
		if (changed) Config.save();
	}

	private boolean wasRift;
	/** Until when the pet beside you is being looked for again, after leaving the Rift. */
	private long findUntil;

	private long goopUntil;

	private static boolean goopBesideYou(Minecraft mc) {
		String me = mc.player.getGameProfile().name();
		for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(8))) {
			if (!(e instanceof ArmorStand) || e.getCustomName() == null) continue;
			String label = Text.plain(e.getCustomName());
			if (label.contains("[Lv") && label.contains(me) && label.contains(GOOP)) return true;
		}
		return false;
	}

	/** Out of the Rift only one pet stays: whichever is floating beside you says which. */
	private void leftRift(Minecraft mc) {
		Area.Place place = Area.place();
		if (place == Area.Place.RIFT) {
			// Just in: a Goop may have come along (an autopet rule), so look beside you for one.
			if (!wasRift) goopUntil = System.currentTimeMillis() + 15_000;
			wasRift = true;
			if (System.currentTimeMillis() < goopUntil && !Config.get().goopOut && goopBesideYou(mc)) {
				Config.get().goopOut = true;
				Config.save();
			}
		} else if (wasRift && place != Area.Place.UNKNOWN) {
			wasRift = false;
			Config.get().goopOut = false;
			Config.save();
			findUntil = System.currentTimeMillis() + 15_000;
		}
		if (System.currentTimeMillis() > findUntil) return;
		String me = mc.player.getGameProfile().name(), found = "";
		java.util.Set<String> known = new java.util.HashSet<>();
		for (String key : Config.get().petSkins.keySet()) if (!key.contains("|")) known.add(key);
		known.add(GOOP);
		known.add(Config.get().activePet);
		for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(8))) {
			if (!(e instanceof ArmorStand) || e.getCustomName() == null) continue;
			String label = Text.plain(e.getCustomName());
			if (!label.contains("[Lv") || !label.contains(me)) continue;
			// The longest name in the label: "Golden Dragon" rather than "Dragon".
			for (String name : known) if (!name.isEmpty() && label.contains(name) && name.length() > found.length()) found = name;
		}
		if (found.isEmpty()) return;
		findUntil = 0;
		set(found, 0, null);
	}

	private final Map<String, Integer> best = new HashMap<>();

	/** The head's base64 texture, or "" for anything that isn't a skinned head. */
	private static String texture(ItemStack stack) {
		var profile = stack.get(DataComponents.PROFILE);
		if (profile == null) return "";
		for (var property : profile.partialProfile().properties().get("textures")) return property.value();
		return "";
	}

	/** The summoned pet's head, for the top bar. */
	ItemStack icon(String pet) {
		return head(pet);
	}

	/** The head to draw: the floating pet's, else the skin saved from the menu, else the plain pet's. */
	private ItemStack head(String pet) {
		ItemStack styled = PetSkins.icon(pet);
		if (styled != null) return styled;
		if (worn != null) return worn;
		Config c = Config.get();
		String texture = pet.equals(c.activePet) && !c.activePetSkin.isEmpty() ? c.activePetSkin : c.petSkins.get(pet + "|" + c.activePetLevel);
		if (texture == null) texture = c.petSkins.get(pet);
		if (texture == null) return ProfileItems.icon(pet);
		if (!texture.equals(madeFrom)) {
			made = new ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
			ProfileItems.skin(made, texture);
			madeFrom = texture;
		}
		return made;
	}

	/** The pet beside you carries your name and its own on its label. */
	private void look(Minecraft mc) {
		String pet = Config.get().activePet;
		if (pet.isEmpty()) return;
		String me = mc.player.getGameProfile().name();
		for (Entity e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(8))) {
			if (!(e instanceof ArmorStand stand) || e.getCustomName() == null) continue;
			String label = Text.plain(e.getCustomName());
			if (!label.contains("[Lv") || !label.contains(me) || !label.contains(pet)) continue;
			ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
			if (!head.isEmpty() && head.has(DataComponents.PROFILE)) worn = head.copy();
		}
	}

	@Override
	public String id() {
		return id;
	}

	@Override
	public String name() {
		return name;
	}

	@Override
	public float defaultX() {
		return .005f;
	}

	@Override
	public float defaultY() {
		return .62f;
	}

	private static String goopLabel() {
		int level = Config.get().goopLevel;
		return (level > 0 ? "[Lvl " + level + "] " : "") + GOOP;
	}

	private ItemStack goopMade;

	private ItemStack goopHead() {
		ItemStack styled = PetSkins.icon(GOOP);
		if (styled != null) return styled;
		if (goopMade != null) return goopMade;
		String texture = Config.get().petSkins.get(GOOP);
		if (texture == null) return ProfileItems.icon(GOOP);
		goopMade = new ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
		ProfileItems.skin(goopMade, texture);
		return goopMade;
	}

	private String pet(boolean sample) {
		String pet = Config.get().activePet;
		return pet.isEmpty() && sample ? "Ender Dragon" : pet;
	}

	private String level(boolean sample) {
		int level = Config.get().activePetLevel;
		if (Config.get().activePet.isEmpty() && sample) level = 100;
		return level > 0 ? "[Lvl " + level + "] " : "";
	}

	/** The rarity color for a pet's name: the server's own for the one that's out, else what drops have shown. */
	private static String colorOf(String pet) {
		Config c = Config.get();
		String color = pet.equals(c.activePet) && !c.activePetColor.isEmpty() ? c.activePetColor : DropColours.of(pet);
		return color == null || color.isEmpty() ? "§6" : color;
	}

	/** The pet's level and name for the top bar, with this feature's level color and RGB options. Returns where the text ends. */
	int drawText(GuiGraphicsExtractor g, Font font, String pet, int x, int y) {
		String level = Config.get().activePetLevel > 0 ? "[Lvl " + Config.get().activePetLevel + "] " : "";
		if (rgb.on()) {
			for (String letter : (level + pet).split("")) {
				g.text(font, letter, x, y, RgbEverything.color(x, y) | 0xFF000000);
				x += font.width(letter);
			}
			return x;
		}
		g.text(font, level, x, y, textColor.argb());
		x += font.width(level);
		String name = colorOf(pet) + pet;
		g.text(font, name, x, y, 0xFFFFFFFF);
		return x + font.width(name);
	}

	@Override
	public int[] size(boolean sample) {
		// On the top bar until it has been moved somewhere of its own.
		if (!sample && TopBar.holdsPet()) return null;
		if (!sample && (!enabled() || pet(false).isEmpty() || Minecraft.getInstance().options.hideGui)) return null;
		Font font = Minecraft.getInstance().font;
		int w = font.width(level(sample) + pet(sample));
		boolean two = !sample && goopBeside();
		if (two) w = Math.max(w, font.width(goopLabel()));
		return new int[]{w + 34, two ? 40 : 22};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		int[] size = size(sample);
		if (size == null) return;
		Font font = Minecraft.getInstance().font;
		HudStyle.panel(g, x, y, size[0], size[1]);
		String pet = pet(sample), level = level(sample);
		ItemStack head = head(pet);
		if (head != null) g.item(head, x + 6, y + 3);
		if (!sample && goopBeside()) {
			ItemStack goop = goopHead();
			if (goop != null) g.item(goop, x + 6, y + 21);
			Draw.text(g, font, goopLabel(), x + 26, y + 25, 0xFFFFAA00);
		}
		int tx = x + 26, ty = y + 7;
		if (rgb.on()) {
			for (String letter : (level + pet).split("")) {
				Draw.text(g, font, letter, tx, ty, RgbEverything.color(tx, ty) | 0xFF000000);
				tx += font.width(letter);
			}
			return;
		}
		Draw.text(g, font, level, tx, ty, textColor.argb());
		Draw.text(g, font, colorOf(pet) + pet, tx + font.width(level), ty, 0xFFFFFFFF);
	}

}
