package dev.zenith.feature.custom;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.profile.ItemData;
import dev.zenith.profile.ProfileItems;
import dev.zenith.setting.ActionSetting;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Gives your items another look, on your screen only: a skin, a dye for leather armor, the enchant glint on or off.
 * The item itself is never changed; a styled copy is drawn in its place.
 */
public final class ItemCustomizer extends Feature {
	/** One item's chosen look. Empty strings and 0 mean left as it is. */
	static final class Style {
		String skin = "", dye = "", name = "";
		/** The name runs through the rainbow, at this speed from 1 to 10. */
		boolean rainbow;
		int speed;
		/** 0 as it is, 1 always, 2 never. */
		int glint;

		boolean plain() {
			return skin.isEmpty() && dye.isEmpty() && name.isEmpty() && glint == 0 && !rainbow;
		}
	}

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
		super("itemCustomizer", "Item Customizer", "Give your items skins and dyes that only you see. Hover an item in your inventory and press the customize key (C unless you change it below), or use /z customize on the one you hold.", Category.ITEMS, true);
		instance = this;
		add(new ActionSetting("open", "Customize held item", "Opens the customizer for the item in your hand.", "Open", ItemCustomizer::openHeld));
	}

	@Override
	public void init() {
		load();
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
				if (slot == null || !slot.hasItem()) return true;
				open(slot.getItem(), s);
				return false;
			});
		});
	}

	public static void openHeld() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) open(mc.player.getMainHandItem(), mc.screen);
	}

	private static void open(ItemStack stack, net.minecraft.client.gui.screens.Screen parent) {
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

	static void reset(String key) {
		styles.remove(key);
		changed();
	}

	/** The stack to draw in place of this one: itself unless it has a look. */
	public static ItemStack forRender(ItemStack stack) {
		if (instance == null || !instance.enabled() || styles.isEmpty() || stack == null || stack.isEmpty()) return stack;
		Style style = styles.get(key(stack));
		return style == null ? stack : apply(stack, style);
	}

	/** What the item looked like with its enchantment outline, redrawn over a texture you swapped in: the outline layers of the item's own outline model. */
	private static final Map<net.minecraft.world.item.Item, ItemStack> OUTLINES = new java.util.HashMap<>();
	private static Object outlinePacks;

	/**
	 * The stack whose layers draw this item's outline, or null: when it has a look that swaps its texture, would
	 * have had an outline, and a pack made for Zenith has outline models for it. The swapped model has no outline of its own.
	 */
	public static ItemStack outlineOf(ItemStack stack) {
		if (instance == null || !instance.enabled() || styles.isEmpty() || stack == null || stack.isEmpty()) return null;
		Style style = styles.get(key(stack));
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
		if (style.skin.startsWith("head:")) {
			SkinData.Head head = SkinData.head(style.skin.substring(5));
			if (head != null && skull(copy)) {
				// Any kind of head can wear any head skin.
				if (!copy.is(Items.PLAYER_HEAD)) copy = copy.transmuteCopy(Items.PLAYER_HEAD);
				copy.set(DataComponents.ITEM_MODEL, Items.PLAYER_HEAD.components().get(DataComponents.ITEM_MODEL));
				ProfileItems.skin(copy, head.textures().get((int) (Util.getMillis() / (50L * head.ticks()) % head.textures().size())));
			}
		} else if (style.skin.startsWith("pack:")) {
			Identifier model = Identifier.tryParse(style.skin.substring(5));
			if (model != null) copy.set(DataComponents.ITEM_MODEL, model);
		} else if (style.skin.startsWith("model:")) {
			copy.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("zenith_skins", style.skin.substring(6)));
		}
		int color = color(style.dye);
		if (color >= 0) copy.set(DataComponents.DYED_COLOR, new DyedItemColor(color));
		if (style.glint != 0) copy.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, style.glint == 1);
		if (!style.name.isEmpty() || style.rainbow) copy.set(DataComponents.CUSTOM_NAME, nameOf(stack, style));
		STYLED.put(stack, new Styled(version, frame, copy));
		return copy;
	}

	static boolean skull(ItemStack stack) {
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
		if (instance == null || !instance.enabled() || styles.isEmpty() || stack == null || stack.isEmpty()) return null;
		Style style = styles.get(key(stack));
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

	private static boolean moves(Style s) {
		if (s.rainbow) return true;
		if (s.dye.equals("rainbow")) return true;
		SkinData.Dye dye = SkinData.dyes().get(s.dye);
		if (dye != null && dye.colors().length > 1) return true;
		SkinData.Head head = s.skin.startsWith("head:") ? SkinData.head(s.skin.substring(5)) : null;
		return head != null && head.textures().size() > 1;
	}

	/** A dye choice's color right now, or -1 for none. */
	static int color(String dye) {
		if (dye.isEmpty()) return -1;
		if (dye.equals("rainbow")) return net.minecraft.util.Mth.hsvToRgb(Util.getMillis() % 4000 / 4000f, 0.8f, 1f) & 0xFFFFFF;
		if (dye.startsWith("#")) return SkinData.hex(dye);
		SkinData.Dye d = SkinData.dyes().get(dye);
		return d == null ? -1 : d.colors()[(int) (Util.getMillis() / 100 % d.colors().length)];
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("item-looks.json");
	}

	private static void load() {
		try {
			if (!Files.exists(file())) return;
			Map<String, Style> m = GSON.fromJson(Files.readString(file()), new TypeToken<LinkedHashMap<String, Style>>() {
			}.getType());
			if (m != null) styles = m;
			styles.values().removeIf(s -> s == null || s.skin == null || s.dye == null);
			styles.values().forEach(s -> s.name = s.name == null ? "" : s.name);
		} catch (Exception e) {
			Zenith.LOG.error("Couldn't load item looks", e);
		}
	}
}
