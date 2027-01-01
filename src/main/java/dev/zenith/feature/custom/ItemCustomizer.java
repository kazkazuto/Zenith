package dev.zenith.feature.custom;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.profile.ItemData;
import dev.zenith.feature.rune.Rune;
import dev.zenith.feature.rune.Runes;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.level.block.SkullBlock;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Gives your items another look, on your screen only: a skin, a dye for leather armor, the enchant glint on or off.
 * The item itself is never changed; a styled copy is drawn in its place.
 */
public final class ItemCustomizer extends Feature {
	/** One item's chosen look. Empty strings and 0 mean left as it is. */
	static final class Style {
		String skin = "", dye = "", name = "";
		/** An armor trim's pattern and its material, by their ids without "minecraft:". Both are set or neither. */
		String trim = "", material = "";
		/** The {@link Rune} on it, by name. */
		String rune = "";
		/** The name runs through the rainbow, at this speed from 1 to 10. */
		boolean rainbow;
		int speed;
		/** 0 as it is, 1 always, 2 never. */
		int glint;
		/** Leaves out the undyed leather parts some packs draw over leather armor. */
		boolean bare;

		boolean plain() {
			return skin.isEmpty() && dye.isEmpty() && name.isEmpty() && glint == 0 && !rainbow && !bare && !trimmed() && rune.isEmpty();
		}

		boolean trimmed() {
			return !trim.isEmpty() && !material.isEmpty();
		}

		boolean same(Style o) {
			return skin.equals(o.skin) && dye.equals(o.dye) && name.equals(o.name) && trim.equals(o.trim) && material.equals(o.material) && rune.equals(o.rune)
					&& rainbow == o.rainbow && (!rainbow || speed == o.speed) && glint == o.glint && bare == o.bare;
		}

		Style copy() {
			Style s = new Style();
			s.skin = skin;
			s.dye = dye;
			s.name = name;
			s.trim = trim;
			s.material = material;
			s.rune = rune;
			s.rainbow = rainbow;
			s.speed = speed;
			s.glint = glint;
			s.bare = bare;
			return s;
		}
	}

	private static final IntSetting runeSize = new IntSetting("runeSize", "Rune size", "How big the particles of the runes you picked are.", 100, 50, 250, "%");

	private static final dev.zenith.setting.BoolSetting runesAway = new dev.zenith.setting.BoolSetting("runesFirst", "Hide armor runes in first person", "Your armor's runes only show in third person (F5), so they don't get in your view. Bow and weapon runes still show.", false);

	private record Styled(int version, long frame, ItemStack copy) {
	}

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ItemCustomizer instance;
	private static Map<String, Style> styles = new LinkedHashMap<>();
	/** By the stack itself: comparing data would walk all of an item's NBT, for every item, every frame. */
	private static final Map<ItemStack, Keyed> KEYS = new WeakHashMap<>();

	private record Keyed(CustomData data, String key) {
	}
	private static final Map<ItemStack, Styled> STYLED = new WeakHashMap<>();
	private static int version;

	public ItemCustomizer() {
		super("itemCustomizer", "Item Customizer", "Give your items skins, dyes, armor trims, runes and names that only you see, and your pets other skins. Hover an item in your inventory and press the customize key (C unless you change it below), or use /z customize on the one you hold. Save whole outfits as loadouts and change between them with a key or /z loadout. From Eclipse by StylerWKeys.", Category.ITEMS, true);
		instance = this;
		add(new ActionSetting("open", "Customize held item", "Opens the customizer for the item in your hand.", "Open", ItemCustomizer::openHeld));
		add(new ActionSetting("pets", "Pet skins", "Gives your pets another skin, on your screen only. You can also press the customize key over a pet in the pet menu.", "Open", ItemCustomizer::openPets));
		add(runeSize);
		add(runesAway);
	}

	@Override
	public void init() {
		load();
		Loadouts.load();
		PetSkins.init();
		Runes.init();
		// Your name for an item, at the top of its tooltip.
		net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
			var name = renamed(stack);
			if (name != null && !lines.isEmpty()) lines.set(0, name);
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!enabled() || !dev.zenith.Zenith.CUSTOMIZE_KEY.matches(event) || event.hasControlDown() || s.getFocused() instanceof net.minecraft.client.gui.components.EditBox) return true;
				var slot = ((ContainerScreenAccess) container).zenith$hoveredSlot();
				if (slot == null || !slot.hasItem()) {
					// Over nothing, it's for what you hold.
					if (Minecraft.getInstance().player == null || key(Minecraft.getInstance().player.getMainHandItem()).isEmpty()) return true;
					openHeld();
					return false;
				}
				if (PetSkins.openFrom(s, slot.getItem())) return false;
				open(slot.getItem(), s);
				return false;
			});
		});
	}

	public static void openHeld() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) open(mc.player.getMainHandItem(), mc.screen);
	}

	/** The key that works anywhere: what you hold, or else the first thing you wear. */
	public static void openKey() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.screen != null) return;
		for (EquipmentSlot at : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			ItemStack stack = mc.player.getItemBySlot(at);
			if (key(stack).isEmpty() && at != EquipmentSlot.FEET) continue;
			open(stack, null);
			return;
		}
	}

	private static void openPets() {
		if (PetSkins.pets().isEmpty()) {
			Toasts.show("Open /pet once so your pets are known", false);
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.execute(() -> mc.setScreen(CustomizeScreen.forPet(mc.screen, PetSkins.pets().getFirst())));
	}

	/** How big runes are, as a part of their own size. */
	public static float runeScale() {
		return runeSize.get() / 100f;
	}

	/** Whether the runes on your armor stay away while you look through your own eyes. */
	public static boolean runesAway() {
		return runesAway.on();
	}

	static IntSetting runeSize() {
		return runeSize;
	}

	/** The rune picked for an item that can still have it, or null. */
	public static Rune rune(ItemStack stack) {
		Style style = look(stack);
		Rune rune = style == null ? null : Rune.of(style.rune);
		return rune != null && rune.fits(stack) ? rune : null;
	}

	private static void open(ItemStack stack, net.minecraft.client.gui.screens.Screen parent) {
		if (instance == null || !instance.enabled()) {
			Toasts.show("Turn on Item Customizer in the Items tab first", false);
			return;
		}
		if (key(stack).isEmpty()) {
			Toasts.show("Hold or hover a DragSim item to customize it", false);
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.setScreen(new CustomizeScreen(parent, stack.copy())));
	}

	/** What a stack's look is kept under: that one item's own id, so others of its kind keep theirs. "" if it can't be styled. */
	static String key(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return "";
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		// Only the server's items: they carry data of their own.
		if (data == null) return "";
		Keyed known = KEYS.get(stack);
		if (known != null && known.data == data) return known.key;
		String key = ItemData.uuid(stack);
		// No id of its own (things that stack): only what is exactly the same as it matches.
		if (key.isEmpty()) key = "data:" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()) + ":" + Integer.toHexString(data.copyTag().hashCode());
		KEYS.put(stack, new Keyed(data, key));
		return key;
	}

	static String entry(ItemStack stack) {
		return ItemData.stampedId(stack);
	}

	static Style style(String key) {
		return styles.get(key);
	}

	/** The style to edit for a key; {@link #changed} keeps it. */
	static Style edit(String key) {
		return styles.computeIfAbsent(key, k -> new Style());
	}

	/** Looks the customizer is trying out, by item, in place of the saved ones. */
	private static Map<String, Style> trials = Map.of();

	/** Draws these looks without keeping them; an empty map goes back to the saved ones. */
	static void trial(Map<String, Style> looks) {
		if (looks.isEmpty() && trials.isEmpty()) return;
		trials = looks;
		version++;
	}

	/** The look a stack is drawn with, or null. */
	private static Style look(ItemStack stack) {
		if (instance == null || !instance.enabled() || styles.isEmpty() && trials.isEmpty() || stack == null || stack.isEmpty()) return null;
		String key = key(stack);
		Style trial = trials.get(key);
		return trial != null ? trial : styles.get(key);
	}

	/** The look being edited moved, to be drawn right away and written by {@link #changed} later. */
	static void touch() {
		version++;
	}

	static void changed() {
		version++;
		styles.values().removeIf(Style::plain);
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), GSON.toJson(styles));
		} catch (Exception e) {
			Zenith.LOG.error("Couldn't save item looks", e);
		}
	}

	/** Gives an item a whole look at once; {@link #changed} keeps it. */
	static void put(String key, Style style) {
		styles.put(key, style);
	}

	static boolean on() {
		return instance != null && instance.enabled();
	}

	static void reset(String key) {
		styles.remove(key);
		changed();
	}

	/** The stack to draw in place of this one: itself unless it has a look. */
	public static ItemStack forRender(ItemStack stack) {
		Style style = look(stack);
		return style == null ? PetSkins.forMenu(stack) : apply(stack, style);
	}

	/** What the item looked like with its enchantment outline, redrawn over a texture you swapped in: the outline layers of the item's own outline model. */
	private static final Map<net.minecraft.world.item.Item, ItemStack> OUTLINES = new java.util.HashMap<>();
	private static Object outlinePacks;

	/**
	 * The stack whose layers draw this item's outline, or null: when it has a look that swaps its texture, would
	 * have had an outline, and a pack made for Zenith has outline models for it. The swapped model has no outline of its own.
	 */
	public static ItemStack outlineOf(ItemStack stack) {
		Style style = look(stack);
		if (style == null || style.skin.isEmpty() || style.skin.startsWith("head:")) return null;
		dev.zenith.Config c = dev.zenith.Config.get();
		if (!c.enchantOutlines) return null;
		boolean shines = dev.zenith.feature.GlintItems.has(stack)
				|| (!c.outlineGearOnly || gear(stack)) && (!stack.getOrDefault(DataComponents.ENCHANTMENTS, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY).isEmpty() || c.glintCountsEnchanted && stack.hasFoil());
		if (!shines) return null;
		var resources = Minecraft.getInstance().getResourceManager();
		if (outlinePacks != resources) {
			OUTLINES.clear();
			outlinePacks = resources;
		}
		return OUTLINES.computeIfAbsent(stack.getItem(), item -> {
			String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getPath();
			for (String prefix : new String[]{"item_", "block_"}) {
				if (resources.getResource(Identifier.fromNamespaceAndPath("zenith_outline", "models/item/" + prefix + path + ".json")).isEmpty()) continue;
				ItemStack overlay = new ItemStack(item);
				overlay.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("zenith_skins", "outline/" + prefix + path));
				return overlay;
			}
			return ItemStack.EMPTY;
		}).isEmpty() ? null : OUTLINES.get(stack.getItem());
	}

	private static boolean gear(ItemStack s) {
		var item = s.getItem();
		return s.is(net.minecraft.tags.ItemTags.SWORDS) || s.is(net.minecraft.tags.ItemTags.AXES) || s.is(net.minecraft.tags.ItemTags.HEAD_ARMOR)
				|| s.is(net.minecraft.tags.ItemTags.CHEST_ARMOR) || s.is(net.minecraft.tags.ItemTags.LEG_ARMOR) || s.is(net.minecraft.tags.ItemTags.FOOT_ARMOR)
				|| item == Items.BOW || item == Items.CROSSBOW || item == Items.TRIDENT || item == Items.MACE || item == Items.PRISMARINE_SHARD;
	}

	static ItemStack apply(ItemStack stack, Style style) {
		// Animated skins and dyes move a frame every other game tick's worth of time.
		long frame = Util.getMillis() / 50;
		Styled done = STYLED.get(stack);
		if (done != null && done.version == version && (done.frame == frame || !moves(style))) return done.copy;
		ItemStack copy = stack.copy();
		boolean waiting = false;
		if (style.skin.startsWith("head:")) {
			SkinData.Head head = SkinData.head(style.skin.substring(5));
			var face = head != null && takesHead(copy) ? HeadFrames.now(head) : null;
			waiting = head != null && face == null;
			if (face != null) {
				// Any kind of head or helmet can wear any head skin.
				if (!copy.is(Items.PLAYER_HEAD)) copy = copy.transmuteCopy(Items.PLAYER_HEAD);
				copy.set(DataComponents.ITEM_MODEL, Items.PLAYER_HEAD.components().get(DataComponents.ITEM_MODEL));
				copy.set(DataComponents.PROFILE, face);
			}
		} else if (style.skin.startsWith("pack:")) {
			Identifier model = Identifier.tryParse(style.skin.substring(5));
			if (model != null) copy.set(DataComponents.ITEM_MODEL, model);
		} else if (style.skin.startsWith("model:")) {
			copy.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("zenith_skins", style.skin.substring(6)));
		}
		int color = color(style.dye);
		if (color >= 0) {
			copy.set(DataComponents.DYED_COLOR, new DyedItemColor(color));
			// Only leather takes color, so another kind of armor gets the look of leather with it.
			if (leathered(stack)) {
				var leather = leather(armorSlot(stack)).components();
				copy.set(DataComponents.EQUIPPABLE, leather.get(DataComponents.EQUIPPABLE));
				if (style.skin.isEmpty()) copy.set(DataComponents.ITEM_MODEL, leather.get(DataComponents.ITEM_MODEL));
			}
		}
		if (style.trimmed() && trimmable(stack)) trim(copy, style);
		if (style.glint != 0) copy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, style.glint == 1);
		if (!style.name.isEmpty() || style.rainbow) copy.set(DataComponents.CUSTOM_NAME, nameOf(stack, style));
		if (style.bare) BARE.add(copy);
		// Its skin is still on the way: it keeps its own look, and is made again until the skin is there.
		if (!waiting) STYLED.put(stack, new Styled(version, frame, copy));
		return copy;
	}

	/** Where a piece of armor or a head is worn, or null for anything else. */
	public static EquipmentSlot armorSlot(ItemStack stack) {
		Equippable worn = stack.get(DataComponents.EQUIPPABLE);
		return worn == null || stack.has(DataComponents.GLIDER) || worn.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR ? null : worn.slot();
	}

	/** Armor the game draws as armor on the body, which is what a trim goes over. */
	static boolean trimmable(ItemStack stack) {
		return armorSlot(stack) != null && stack.get(DataComponents.EQUIPPABLE).assetId().isPresent();
	}

	/** Anything a head skin can go on: a head, or whatever is worn as a helmet. */
	static boolean takesHead(ItemStack stack) {
		return skull(stack) || armorSlot(stack) == EquipmentSlot.HEAD;
	}

	/** Styled copies drawn without their undyed parts. */
	private static final Set<ItemStack> BARE = Collections.newSetFromMap(new WeakHashMap<>());

	/** The layers to wear, without the ones a dye doesn't reach when this look hides them. */
	public static List<EquipmentClientInfo.Layer> layers(ItemStack stack, List<EquipmentClientInfo.Layer> all) {
		if (BARE.isEmpty() || !BARE.contains(stack) || all.stream().noneMatch(l -> l.dyeable().isPresent())) return all;
		return all.stream().filter(l -> l.dyeable().isPresent()).toList();
	}

	/** The same for the item's picture: leather's undyed parts are the textures named "_overlay". */
	public static void bareIcon(ItemStackRenderState state, ItemStack stack) {
		if (BARE.isEmpty() || !BARE.contains(stack)) return;
		boolean cut = false;
		for (int i = 0; i < state.activeLayerCount; i++) cut |= state.layers[i].prepareQuadList().removeIf(q -> !q.materialInfo().isTinted() && q.materialInfo().sprite().contents().name().getPath().endsWith("_overlay"));
		if (cut) state.appendModelIdentityElement("zenith:bare");
	}

	/**
	 * Puts a swapped skin on the head of someone wearing it. The game draws a worn head from its own face and never looks
	 * at its item model, so a skin that is a model has to go on as an item, and one that is a head has to hide the helmet.
	 */
	public static void wearHead(HumanoidRenderState state, ItemStack worn, ItemModelResolver models, Player player) {
		Style style = look(worn);
		if (style == null || style.skin.isEmpty()) return;
		ItemStack styled = apply(worn, style);
		if (style.skin.startsWith("head:")) {
			if (!styled.is(Items.PLAYER_HEAD)) return;
			state.headItem.clear();
			state.wornHeadType = SkullBlock.Types.PLAYER;
			state.wornHeadProfile = styled.get(DataComponents.PROFILE);
		} else {
			state.wornHeadType = null;
			state.wornHeadProfile = null;
			models.updateForLiving(state.headItem, styled, ItemDisplayContext.HEAD, player);
		}
		state.headEquipment = ItemStack.EMPTY;
	}

	private static boolean takesColor(ItemStack stack) {
		return stack.has(DataComponents.DYED_COLOR) || BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().startsWith("leather_");
	}

	/** Armor that isn't leather: a dye turns it into the leather look. */
	static boolean leathered(ItemStack stack) {
		return !takesColor(stack) && trimmable(stack);
	}

	static boolean dyeable(ItemStack stack) {
		return takesColor(stack) || leathered(stack);
	}

	static Item leather(EquipmentSlot slot) {
		return switch (slot) {
			case HEAD -> Items.LEATHER_HELMET;
			case LEGS -> Items.LEATHER_LEGGINGS;
			case FEET -> Items.LEATHER_BOOTS;
			default -> Items.LEATHER_CHESTPLATE;
		};
	}

	/** The armor texture to wear in place of a piece's own: leather's for a dyed piece that isn't leather. */
	public static ResourceKey<EquipmentAsset> wornAsset(ItemStack stack, ResourceKey<EquipmentAsset> own) {
		Style style = look(stack);
		if (style == null || style.dye.isEmpty()) return own;
		// The stack here can be the item or its styled copy already.
		Equippable worn = apply(stack, style).get(DataComponents.EQUIPPABLE);
		return worn != null && worn.assetId().filter(EquipmentAssets.LEATHER::equals).isPresent() ? EquipmentAssets.LEATHER : own;
	}

	/** The trims there are on this server, by registry, or null when it has none. */
	static <T> HolderLookup.RegistryLookup<T> trims(ResourceKey<? extends Registry<T>> kind) {
		var level = Minecraft.getInstance().level;
		return level == null ? null : level.registryAccess().lookup(kind).orElse(null);
	}

	private static void trim(ItemStack copy, Style style) {
		var patterns = trims(Registries.TRIM_PATTERN);
		var materials = trims(Registries.TRIM_MATERIAL);
		Identifier pattern = Identifier.tryParse(style.trim), material = Identifier.tryParse(style.material);
		if (patterns == null || materials == null || pattern == null || material == null) return;
		var p = patterns.get(ResourceKey.create(Registries.TRIM_PATTERN, pattern));
		var m = materials.get(ResourceKey.create(Registries.TRIM_MATERIAL, material));
		if (p.isPresent() && m.isPresent()) copy.set(DataComponents.TRIM, new ArmorTrim(m.get(), p.get()));
	}

	public static boolean skull(ItemStack stack) {
		return stack.getItem() instanceof net.minecraft.world.item.BlockItem block && block.getBlock() instanceof net.minecraft.world.level.block.AbstractSkullBlock;
	}

	private static final String CODES = "0123456789abcdefklmnor";

	/** A typed name with & color codes (&a, &l, &#ff8800) turned into colored text. */
	static net.minecraft.network.chat.Component styledName(String typed) {
		var out = net.minecraft.network.chat.Component.empty();
		var plain = net.minecraft.network.chat.Style.EMPTY.withItalic(false);
		var style = plain;
		StringBuilder part = new StringBuilder();
		for (int i = 0; i < typed.length(); i++) {
			char c = typed.charAt(i);
			if (c == '&' && i + 1 < typed.length()) {
				char code = Character.toLowerCase(typed.charAt(i + 1));
				int hex = code == '#' && i + 8 <= typed.length() ? SkinData.hex(typed.substring(i + 1, i + 8)) : -1;
				var format = CODES.indexOf(code) >= 0 ? net.minecraft.ChatFormatting.getByCode(code) : null;
				if (hex >= 0 || format != null) {
					if (!part.isEmpty()) out.append(net.minecraft.network.chat.Component.literal(part.toString()).withStyle(style));
					part.setLength(0);
					if (hex >= 0) style = plain.withColor(hex);
					else if (format == net.minecraft.ChatFormatting.RESET) style = plain;
					else style = format.isColor() ? plain.applyFormat(format) : style.applyFormat(format);
					i += hex >= 0 ? 7 : 1;
					continue;
				}
			}
			part.append(c);
		}
		if (!part.isEmpty()) out.append(net.minecraft.network.chat.Component.literal(part.toString()).withStyle(style));
		return out;
	}

	/** The name you gave this item, or null. */
	public static net.minecraft.network.chat.Component renamed(ItemStack stack) {
		Style style = look(stack);
		return style == null || style.name.isEmpty() && !style.rainbow ? null : nameOf(stack, style);
	}

	/** The name a look gives an item: your words, or the item's own, plain or in moving rainbow. */
	private static net.minecraft.network.chat.Component nameOf(ItemStack stack, Style style) {
		var name = style.name.isEmpty() ? stack.getHoverName() : styledName(style.name);
		return style.rainbow ? rainbow(name, style.speed) : name;
	}

	/** Each letter its own color, the colors sliding along. Bold and the like are kept. */
	static net.minecraft.network.chat.Component rainbow(net.minecraft.network.chat.Component name, int speed) {
		var out = net.minecraft.network.chat.Component.empty();
		float shift = (float) (Util.getMillis() % 100_000 / 1000.0 * (speed <= 0 ? 4 : speed) * 0.1);
		int[] letter = {0};
		name.visit((style, text) -> {
			text.codePoints().forEach(c -> {
				float hue = net.minecraft.util.Mth.frac(letter[0]++ * 0.06f - shift);
				out.append(net.minecraft.network.chat.Component.literal(Character.toString(c))
						.withStyle(style.withItalic(style.isItalic()).withColor(net.minecraft.util.Mth.hsvToRgb(hue, 0.75f, 1f) & 0xFFFFFF)));
			});
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		return out;
	}

	/** The animated dyes you've made, from everything that has one on. */
	static List<String> blends() {
		return styles.values().stream().map(s -> s.dye).filter(d -> SkinData.Blend.of(d) != null).distinct().toList();
	}

	private static boolean moves(Style s) {
		if (s.rainbow) return true;
		if (s.dye.equals("rainbow")) return true;
		SkinData.Dye dye = SkinData.dyes().get(s.dye);
		if (dye != null && dye.colors().length > 1 || SkinData.Blend.of(s.dye) != null) return true;
		SkinData.Head head = s.skin.startsWith("head:") ? SkinData.head(s.skin.substring(5)) : null;
		return head != null && head.textures().size() > 1;
	}

	/** A dye choice's color right now, or -1 for none. */
	static int color(String dye) {
		if (dye.isEmpty()) return -1;
		if (dye.equals("rainbow")) return net.minecraft.util.Mth.hsvToRgb(Util.getMillis() % 4000 / 4000f, 0.8f, 1f) & 0xFFFFFF;
		if (dye.startsWith("#")) return SkinData.hex(dye);
		SkinData.Blend blend = SkinData.Blend.of(dye);
		if (blend != null) return blend.at(Util.getMillis());
		SkinData.Dye d = SkinData.dyes().get(dye);
		return d == null ? -1 : d.colors()[(int) (Util.getMillis() / 100 % d.colors().length)];
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("item-looks.json");
	}

	/** Whether a look read from a file is whole; one from before trims gets what it's missing. */
	static boolean sound(Style s) {
		if (s == null || s.skin == null || s.dye == null) return false;
		s.name = s.name == null ? "" : s.name;
		s.trim = s.trim == null ? "" : s.trim;
		s.material = s.material == null ? "" : s.material;
		s.rune = s.rune == null ? "" : s.rune;
		return true;
	}

	private static void load() {
		try {
			if (!Files.exists(file())) return;
			Map<String, Style> m = GSON.fromJson(Files.readString(file()), new TypeToken<LinkedHashMap<String, Style>>() {
			}.getType());
			if (m != null) styles = m;
			styles.values().removeIf(s -> !sound(s));
		} catch (Exception e) {
			Zenith.LOG.error("Couldn't load item looks", e);
		}
	}
}
