package dev.zenith.feature.recipe;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.feature.price.Tracker;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.profile.Catalog;
import dev.zenith.profile.ItemData;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Recipes in any menu, the way recipe mods do it: a searchable item list beside your inventory and chests, and a key
 * over any item for how it's made or what it goes into.
 */
public final class RecipeViewer extends Feature {
	private static final int CELL = 18, TAB = 11, HEAD = 16, PAD = 4;
	private static RecipeViewer instance;

	public enum Side {
		RIGHT("Right"), LEFT("Left");

		private final String label;

		Side(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}
	}

	private final BoolSetting list = add(new BoolSetting("list", "Side panel", "A searchable item list next to your inventory and chests. Click an item for its recipe, right-click for what it's used in. With it off, the recipe and uses keys and /z recipes still work.", true));
	private final ChoiceSetting<Side> side = add(new ChoiceSetting<>("side", "Panel side", "Which side of the menu the side panel is on.", Side.RIGHT));
	private final IntSetting columns = add(new IntSetting("columns", "Items across", "How wide the side panel is. It narrows itself where there isn't room.", 6, 3, 10, ""));
	private final IntSetting height = add(new IntSetting("rows", "Rows of items", "How tall the side panel is. It stops at what fits your screen.", 40, 2, 40, ""));
	final BoolSetting forge = add(new BoolSetting("forge", "Forge recipes", "Include what the forge refines and makes.", true));
	final BoolSetting totals = add(new BoolSetting("totals", "Show materials", "Under a recipe, what it takes and how much of it you have in your inventory, storage and sacks.", true));

	/** Whether the list is slid open; its arrow changes this, so it stays how you left it. */
	private final BoolSetting open = add(new BoolSetting("open", "Panel open", "The arrow beside the list opens and closes it.", true));

	/** The list's buttons, in the order they're drawn. */
	enum Kind {
		ALL("All items", Items.COMPASS), WEAPONS("Weapons", Items.IRON_SWORD), ARMOR("Armor", Items.IRON_CHESTPLATE),
		TOOLS("Tools", Items.IRON_AXE), FISHING("Fishing", Items.FISHING_ROD), MINING("Mining", Items.IRON_PICKAXE), ACCESSORIES("Accessories", Items.EMERALD),
		PETS("Pets and pet items", Items.BONE), DUNGEONS("Dungeons", Items.WITHER_SKELETON_SKULL),
		MATERIALS("Materials you can't craft", Items.AMETHYST_SHARD), SLAYER("Slayer", Items.ENDER_EYE), DRAGONS("Dragons", Items.DRAGON_EGG), ORION("Orion", Items.NETHER_STAR), OTHER("Other", Items.CHEST);

		final String label;
		final Item icon;

		Kind(String label, Item icon) {
			this.label = label;
			this.icon = icon;
		}
	}


	/** A single equipment or ingredient type, independent of the source tabs above the grid. */
	enum Type {
		ALL("All items", Items.COMPASS), ARMOR("Armor", Items.IRON_CHESTPLATE), WEAPONS("Weapons", Items.IRON_SWORD),
		PETS("Pets", Items.BONE), PET_ITEMS("Pet items", Items.NAME_TAG), ACCESSORIES("Accessories", Items.EMERALD),
		TOOLS("Tools", Items.IRON_PICKAXE), REFORGES("Reforges", Items.ANVIL),
		MATERIALS("Materials", Items.AMETHYST_SHARD), OTHER("Other", Items.CHEST);
		final String label;
		final ItemStack icon;
		Type(String label, Item item) { this.label = label; this.icon = new ItemStack(item); }
	}

	private final Map<String, Type> types = new HashMap<>();
	Type type(String name) {
		if (!types.containsKey(name)) kinds(name);
		return types.get(name);
	}

	private static Type type(String name, String tag, java.util.Set<Kind> groups) {
		if (groups.contains(Kind.ARMOR)) return Type.ARMOR;
		if (tag.contains("PET ITEM")) return Type.PET_ITEMS;
		if (groups.contains(Kind.PETS)) return Type.PETS;
		if (groups.contains(Kind.ACCESSORIES)) return Type.ACCESSORIES;
		if (tag.contains("REFORGE STONE")) return Type.REFORGES;
		if (groups.contains(Kind.WEAPONS) && !tag.contains("UPGRADE")) return Type.WEAPONS;
		if (groups.contains(Kind.TOOLS) || tag.matches(".*\\b(PICKAXE|DRILL|GAUNTLET|ROD)\\b.*")) return Type.TOOLS;
		if (groups.contains(Kind.MATERIALS) || !Recipes.using(name, true).isEmpty()) return Type.MATERIALS;
		return Type.OTHER;
	}

	private final Map<String, java.util.Set<Kind>> kinds = new HashMap<>();
	private String query = "";
	private Kind kind = Kind.ALL;
	/** How far down the list is, in pixels, and where it's gliding to. */
	private float scroll, target;
	private long frame;
	private List<String> shown = List.of();
	private String shownFor;
	/** The list's item under the mouse in the last frame. */
	private String over;

	public RecipeViewer() {
		super("recipeViewer", "Recipe Viewer", "See how any item is made and what it's used in. Press the recipe or uses key over an item in any menu, or type /z recipes.", Category.INVENTORY, true);
		instance = this;
	}

	static RecipeViewer get() {
		return instance;
	}

	@Override
	public void init() {
		WardrobeItems.init();
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> container) attach(container);
		});
	}

	/** The item's picture: as the game or the catalog draws it, a sheet of paper for one nobody has seen. */
	ItemStack icon(String name) {
		ItemStack made = look(name);
		if (made != null) return made;
		return new ItemStack(Items.PAPER);
	}

	void tooltip(GuiGraphicsExtractor g, String name, int mouseX, int mouseY) {
		g.setTooltipForNextFrame(Minecraft.getInstance().font, viewStack(name), mouseX, mouseY);
	}

	/** The same tooltip for a stack of them, so holding Shift prices the whole stack. */
	void tooltip(GuiGraphicsExtractor g, String name, long count, int mouseX, int mouseY) {
		ItemStack stack = viewStack(name);
		if (count > 1) {
			stack = stack.copy();
			stack.setCount((int) Math.min(count, Integer.MAX_VALUE));
		}
		g.setTooltipForNextFrame(Minecraft.getInstance().font, stack, mouseX, mouseY);
	}

	private static final Map<String, ItemStack> VIEWED = new HashMap<>();
	private static long viewedSince;

	/** The stack a tooltip is made from, kept for a moment: building its name and lore each frame is costly. */
	private static ItemStack viewStack(String name) {
		long now = System.currentTimeMillis();
		if (now - viewedSince > 2000) {
			VIEWED.clear();
			viewedSince = now;
		}
		return VIEWED.computeIfAbsent(name, RecipeViewer::built);
	}

	/** The item as the game drew it, or its look with the name and lore the scan read, in the colours it had. */
	private static ItemStack built(String name) {
		ItemStack stack = look(name);
		if (stack == null) stack = new ItemStack(Items.PAPER);
		// What the scan read wins over a stack seen somewhere else (an auction, a menu with its own hints in the lore).
		if (Recipes.lore(name).isEmpty() && stack.has(DataComponents.LORE) && !stack.get(DataComponents.LORE).lines().isEmpty()) return stack;
		stack = stack.copy();
		List<String> lines = Recipes.lore(name);
		ChatFormatting colour = ChatFormatting.WHITE;
		for (String line : lines) {
			var m = RARITY.matcher(strip(line));
			if (m.find()) colour = switch (m.group(1)) {
				case "UNCOMMON" -> ChatFormatting.GREEN;
				case "RARE" -> ChatFormatting.BLUE;
				case "EPIC" -> ChatFormatting.DARK_PURPLE;
				case "LEGENDARY" -> ChatFormatting.GOLD;
				case "MYTHIC" -> ChatFormatting.LIGHT_PURPLE;
				case "DIVINE" -> ChatFormatting.AQUA;
				case "SPECIAL" -> ChatFormatting.RED;
				case "SUPREME" -> ChatFormatting.DARK_RED;
				default -> ChatFormatting.WHITE;
			};
		}
		String title = Recipes.title(name);
		stack.set(DataComponents.CUSTOM_NAME, title != null ? legacy(title, ChatFormatting.WHITE) : Component.literal(name).withStyle(colour));
		List<Component> out = new ArrayList<>();
		boolean hasFont = Minecraft.getInstance().getResourceManager().getResource(TOOLTIP_FONT).isPresent();
		for (String line : lines) out.add(legacy(hasFont ? line : fallbackLore(line), ChatFormatting.GRAY));
		stack.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(out));
		return stack;
	}

	// Without DragSim's pack the decorative borders become hundreds of missing glyphs.
	private static final net.minecraft.resources.Identifier TOOLTIP_FONT =
			net.minecraft.resources.Identifier.fromNamespaceAndPath("dragsim", "font/tooltip.json");
	private static final Pattern FONT_MARKS = Pattern.compile("\u00a7\\[dragsim:tooltip(?:_label|_value)?]");
	private static final Pattern DECORATION = Pattern.compile("(?:(?:\u00a7r\u00a7.)?[\ue000-\uf8ff]++)+");

	static String fallbackLore(String line) {
		return DECORATION.matcher(FONT_MARKS.matcher(line).replaceAll("")).replaceAll(" ").strip();
	}

	/** The text without its colour codes and font marks. */
	static String strip(String text) {
		return text.replaceAll("\u00a7\\[[^\\]]*]", "").replaceAll("\u00a7.", "");
	}

	/** Section-sign colour codes as styled text; text with none of its own is drawn in {@code base}. */
	static Component legacy(String text, ChatFormatting base) {
		net.minecraft.network.chat.MutableComponent out = Component.empty();
		net.minecraft.network.chat.Style plain = net.minecraft.network.chat.Style.EMPTY.withColor(base), style = plain;
		StringBuilder run = new StringBuilder();
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c != '\u00a7' || i + 1 >= text.length()) {
				run.append(c);
				continue;
			}
			if (!run.isEmpty()) out.append(Component.literal(run.toString()).withStyle(style));
			run.setLength(0);
			char code = Character.toLowerCase(text.charAt(++i));
			if (code == '[') {
				int end = text.indexOf(']', i);
				if (end > i) {
					var id = net.minecraft.resources.Identifier.tryParse(text.substring(i + 1, end));
					if (id != null) style = style.withFont(new net.minecraft.network.chat.FontDescription.Resource(id));
					i = end;
				}
				continue;
			}
			if (code == 'x' && i + 12 < text.length() + 0 && text.charAt(i + 1) == '\u00a7') {
				StringBuilder hex = new StringBuilder();
				for (int k = 0; k < 6; k++) hex.append(text.charAt(i + 2 + k * 2));
				try {
					style = style.withColor(Integer.parseInt(hex.toString(), 16));
					i += 12;
				} catch (NumberFormatException e) {
					// Not a colour after all: carry on.
				}
				continue;
			}
			ChatFormatting f = ChatFormatting.getByCode(code);
			if (f == null) continue;
			if (f == ChatFormatting.RESET) style = plain;
			else if (f.isColor()) style = net.minecraft.network.chat.Style.EMPTY.withColor(f);
			else style = style.applyFormat(f);
		}
		if (!run.isEmpty()) out.append(Component.literal(run.toString()).withStyle(style));
		return out;
	}

	/** A recipe is for the item as it comes: as it was seen in a menu or shipped, and never one the catalog makes up. */
	private static ItemStack look(String name) {
		String base = Recipes.baseOf(name);
		return dev.zenith.profile.ProfileItems.plainIcon((base == null ? name : base).replaceFirst("^\\s*\\[Lvl \\d+]\\s*", ""));
	}

	private String matchedFor;
	private List<String> matched = List.of();

	/** The item list's names, narrowed by the search: only what the recipe scan found. */
	List<String> matching(String search) {
		String wanted = Recipes.key(search);
		// The list asks every frame; searching and sorting every name is only needed when the question changes.
		String question = forge.on() + "|" + wanted;
		if (question.equals(matchedFor)) return matched;
		List<String> out = new ArrayList<>();
		Recipes.names().forEach((key, name) -> {
			if (!key.contains(wanted)) return;
			// With the forge off, what only the forge knows drops out.
			if (forge.on() || !Recipes.using(name, false).isEmpty() || !Recipes.making(name, false).isEmpty()) out.add(name);
		});
		out.sort(Recipes.BY_RARITY);
		matchedFor = question;
		matched = java.util.Collections.unmodifiableList(out);
		return matched;
	}

	/** Whether an item goes under this button. */
	boolean inKind(String name, Kind k) {
		if (k == Kind.ALL) return true;
		if (k == Kind.ORION) return Recipes.orion(name);
		if (k == Kind.DRAGONS) return Recipes.dragon(name);
		if (k == Kind.SLAYER) return Recipes.slayers().values().stream().anyMatch(l -> l.contains(name));
		return kinds(name).contains(k);
	}

	/** The button the recipe window had open last. */
	static Kind screenKind = Kind.ALL;

	/** Items with no type of their own that stay out of Mining: they're something else, or not out yet. */
	private static final java.util.Set<String> NOT_MINING = java.util.Set.of("aegis plating", "ambrosia", "dragon sack", "enchanted clinker slag",
			"clinker slag", "enchanted bone", "enchanted bloom pearl", "enchanted hollow scale", "enchanted inkscale", "enchanted rotten flesh",
			"enchanted sunken scrap", "enchanted void thread", "fleece spool", "golden hot potato book", "goop", "goop bait", "hydra venom",
			"icy stone", "lament", "laurel wreath", "oracle's arcana", "rift sack", "scale bundle", "slayer sack", "tide sounder mk i");
	/** Items put where the rarity line doesn't say. */
	private static final Map<String, Kind> PLACED = Map.of("false king's binding", Kind.DUNGEONS, "weird tuba", Kind.TOOLS);

	/**
	 * Which buttons an item is under. Weapons and armor list every weapon and armor, dungeon and slayer ones too, so a
	 * dungeon sword is under Weapons and Dungeons both. What the rarity line doesn't place is a material if something is
	 * made from it; the rest, bar the few in {@link #NOT_MINING}, is Mining's.
	 */
	java.util.Set<Kind> kinds(String name) {
		java.util.Set<Kind> made = kinds.get(name);
		if (made != null) return made;
		// The lore's last rarity line says what it is: "LEGENDARY ACCESSORY", "EPIC DUNGEON SWORD", "COMMON ITEM".
		String tag = "";
		boolean mining = false, fishing = false;
		for (String line : Recipes.lore(name)) {
			String plain = strip(line).replaceAll("[\ue100-\uf8ff]+", " ");
			if (RARITY.matcher(plain).find()) tag = plain;
			if (plain.contains("Mining Speed") || plain.contains("Breaking Power")) mining = true;
			if (plain.contains("Fishing Speed") || plain.contains("Sea Creature Chance")) fishing = true;
		}
		made = sort(tag, mining, fishing);
		if (name.startsWith("[Lvl ") || Recipes.baseOf(name) != null) made.add(Kind.PETS);
		if (made.isEmpty() && Recipes.orion(name) && !Recipes.making(name, true).isEmpty()) made.add(Kind.OTHER);
		String key = Recipes.key(name);
		Kind placed = PLACED.get(key);
		if (placed != null) made.add(placed);
		if (made.isEmpty()) {
			if (!Recipes.using(name, true).isEmpty() && Recipes.making(name, true).isEmpty()) made.add(Kind.MATERIALS);
			else if (NOT_MINING.contains(key)) made.add(Kind.OTHER);
			else made.add(Kind.MINING);
		}
		types.put(name, type(name, tag, made));
		kinds.put(name, made);
		return made;
	}

	private static final Pattern RARITY = Pattern.compile("\\b(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SUPREME|SPECIAL)\\b");

	/** By what the rarity line calls it: every button it belongs under. */
	static java.util.Set<Kind> sort(String tag, boolean mining, boolean fishing) {
		String type = RARITY.matcher(tag).replaceAll(" ").toLowerCase(Locale.ROOT).trim();
		java.util.Set<Kind> out = java.util.EnumSet.noneOf(Kind.class);
		if (type.contains("dungeon")) out.add(Kind.DUNGEONS);
		if (type.contains("pet")) out.add(Kind.PETS);
		if (type.contains("accessory")) out.add(Kind.ACCESSORIES);
		boolean armor = type.matches(".*\\b(helmet|chestplate|leggings|boots|armor)\\b.*");
		if (armor) out.add(Kind.ARMOR);
		if (!armor && (type.matches(".*\\b(pickaxe|drill|gauntlet)\\b.*") || mining && !type.contains("accessory"))) out.add(Kind.MINING);
		if (type.contains("fishing") || fishing && type.matches(".*\\b(rod|tool)\\b.*")) out.add(Kind.FISHING);
		if (type.matches(".*\\b(hoe|shovel|axe|tool|pickaxe|drill|gauntlet|rod)\\b.*") && !type.contains("battle")) out.add(Kind.TOOLS);
		if (!type.contains("upgrade") && type.matches(".*\\b(sword|longsword|bow|wand|dagger|scythe|weapon|axe)\\b.*") && !out.contains(Kind.TOOLS) && !out.contains(Kind.MINING)) out.add(Kind.WEAPONS);
		return out;
	}

	/** The list as searched and filtered, worked out again only when something changes it. */
	private List<String> listed() {
		String wanted = query + "|" + kind + forge.on();
		if (!wanted.equals(shownFor)) {
			shownFor = wanted;
			shown = matching(query).stream().filter(n -> inKind(n, kind)).toList();
		}
		return shown;
	}

	/** The open list's place: its card, the category buttons in it and the rows of items under them. */
	private record Panel(int x, int y, int cols, int rows, int kindRows) {
		int width() {
			return cols * CELL;
		}

		int gridY() {
			return y + HEAD + kindRows * CELL + PAD;
		}

		/** Where the card ends: the search box sits under it, not on it. */
		int cardBottom() {
			return gridY() + rows * CELL + PAD;
		}

		int bottom() {
			return cardBottom() + 22;
		}

		/** A category button's size: all in one row, a little smaller, where they still fit at a fair size. */
		int button() {
			return kindRows == 1 ? Math.min(CELL, width() / Kind.values().length) : CELL;
		}

		int[] button(Kind k) {
			int per = kindRows == 1 ? Kind.values().length : cols, size = button();
			return new int[]{x + k.ordinal() % per * size, y + HEAD + k.ordinal() / per * CELL, size};
		}

		boolean has(double mx, double my) {
			return mx >= x - PAD && mx < x + width() + PAD && my >= y - PAD && my < bottom() + PAD;
		}
	}

	private boolean allowed(AbstractContainerScreen<?> screen) {
		// The storage views cover the whole screen with their own search.
		return enabled() && list.on() && !dev.zenith.feature.Afk.quiet() && !dev.zenith.feature.dungeon.ChestProfit.active(screen)
				&& !dev.zenith.feature.item.MissingAccessories.active(screen)
				&& !dev.zenith.storage.LiveStorageView.active(screen) && !dev.zenith.storage.StorageOverview.active(screen);
	}

	/** Where the list goes beside this menu, or null where there's no room for it, open or not. */
	private Panel panel(AbstractContainerScreen<?> screen) {
		if (!allowed(screen)) return null;
		int left = ((ContainerScreenAccess) screen).zenith$leftPos();
		if (screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen
				&& dev.zenith.feature.item.InventoryButtons.hasSide(side.get() == Side.RIGHT)) left -= 22;
		// The menu sits in the middle, so it takes the same room on both sides.
		int cols = Math.min(columns.get(), (left - TAB - 3 * PAD) / CELL);
		if (cols < 3) return null;
		int y = 8, kindRows = cols * CELL / Kind.values().length >= 13 ? 1 : (Kind.values().length + cols - 1) / cols;
		int rows = Math.min(height.get(), (screen.height - y - HEAD - kindRows * CELL - PAD - 30) / CELL);
		if (rows < 2) return null;
		int x = side.get() == Side.RIGHT ? screen.width - cols * CELL - PAD - 2 : PAD + 2;
		return new Panel(x, y, cols, rows, kindRows);
	}

	/** The arrow's tab: on the list's inner edge, or at the screen's edge while it's closed. */
	private int[] tab(AbstractContainerScreen<?> screen, Panel p) {
		boolean right = side.get() == Side.RIGHT;
		int x;
		if (open.on()) x = right ? p.x - PAD - TAB : p.x + p.width() + PAD;
		else x = right ? screen.width - TAB : 0;
		return new int[]{x, screen.height / 2 - 20, TAB, 40};
	}

	private int pinOffset(AbstractContainerScreen<?> screen) {
		Panel p = panel(screen);
		return side.get() == Side.LEFT && p != null ? (open.on() ? p.x + p.width() + PAD : 0) + TAB : 0;
	}

	private void attach(AbstractContainerScreen<?> screen) {
		new RecipePins(screen, () -> pinOffset(screen));
		var font = Minecraft.getInstance().font;
		Panel first = panel(screen);
		EditBox box = new EditBox(font, 0, 0, 10, 16, Component.literal("Search items"));
		box.setMaxLength(40);
		// Sized before it gets its text: put into a narrow box, the text sits scrolled out of sight.
		if (first != null) place(box, first);
		box.setValue(query);
		box.setHint(Component.literal("Search..."));
		box.setResponder(text -> {
			query = text;
			scroll = target = 0;
		});
		box.visible = false;
		if (first != null) {
			Screens.getWidgets(screen).add(box);
		}
		over = null;
		ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> draw(screen, box, g, mouseX, mouseY));
		ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
			Panel p = panel(screen);
			boolean onBox = box.visible && box.isMouseOver(click.x(), click.y());
			if (!onBox && box.isFocused()) {
				box.setFocused(false);
				screen.setFocused(null);
			}
			if (p == null || onBox) return true;
			int[] tab = tab(screen, p);
			if (Draw.inside(click.x(), click.y(), tab[0], tab[1], tab[2], tab[3])) {
				open.set(!open.on());
				Config.save();
				return false;
			}
			if (!open.on() || !p.has(click.x(), click.y())) return true;
			Kind button = kindAt(p, click.x(), click.y());
			if (button != null) {
				kind = button;
				scroll = target = 0;
			} else if (over != null) open(screen, over, click.button() == 1);
			return false;
		});
		ScreenMouseEvents.allowMouseScroll(screen).register((s, mouseX, mouseY, across, down) -> {
			Panel p = panel(screen);
			if (p == null || !open.on() || !p.has(mouseX, mouseY) || down == 0) return true;
			target -= (float) down * CELL * 2;
			return false;
		});
		ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
			if (!enabled()) return true;
			// While you type, the menu's own keys (close, drop, hotbar numbers) stay out of it.
			if (box.isFocused()) {
				if (event.key() == GLFW.GLFW_KEY_ESCAPE || event.key() == GLFW.GLFW_KEY_ENTER) {
					box.setFocused(false);
					screen.setFocused(null);
				} else box.keyPressed(event);
				return false;
			}
			// Another text box (a search of the menu's own) gets the letters first.
			if (screen.getFocused() instanceof EditBox) return true;
			return !key(screen, event, over != null ? over : hovered(screen));
		});
	}

	private static void place(EditBox box, Panel p) {
		box.setX(p.x);
		box.setY(p.cardBottom() + 4);
		box.setWidth(p.width());
	}

	private static Kind kindAt(Panel p, double mx, double my) {
		for (Kind k : Kind.values()) {
			int[] at = p.button(k);
			if (Draw.inside(mx, my, at[0], at[1], at[2], CELL)) return k;
		}
		return null;
	}

	private void draw(AbstractContainerScreen<?> screen, EditBox box, GuiGraphicsExtractor g, int mouseX, int mouseY) {
		over = null;
		Panel p = panel(screen);
		box.visible = p != null && open.on();
		if (p == null) return;
		var font = Minecraft.getInstance().font;
		int[] tab = tab(screen, p);
		boolean onTab = Draw.inside(mouseX, mouseY, tab[0], tab[1], tab[2], tab[3]);
		Draw.round(g, tab[0], tab[1], tab[2], tab[3], 4, onTab ? 0xF0303040 : 0xD0181820);
		// The arrow points the way the list will go.
		String arrow = open.on() == (side.get() == Side.RIGHT) ? "\u203a" : "\u2039";
		Draw.text(g, font, arrow, tab[0] + (tab[2] - font.width(arrow)) / 2, tab[1] + tab[3] / 2 - 4, Theme.TEXT);
		if (!open.on()) return;

		place(box, p);
		List<String> names = listed();
		int width = p.width(), view = p.rows * CELL, top = p.gridY();
		Draw.round(g, p.x - PAD, p.y - PAD, width + 2 * PAD, p.cardBottom() - p.y + PAD, 6, 0xD0121218);
		Draw.text(g, font, Draw.fit(font, kind.label, width - 30), p.x + 2, p.y + 2, Theme.TEXT);
		Draw.textRight(g, font, String.valueOf(names.size()), p.x + width - 2, p.y + 2, Theme.MUTED);
		Kind button = kindAt(p, mouseX, mouseY);
		for (Kind k : Kind.values()) {
			int[] at = p.button(k);
			if (k == kind) Draw.round(g, at[0], at[1], at[2], CELL, 4, 0x70A070E0);
			else if (k == button) Draw.round(g, at[0], at[1], at[2], CELL, 4, 0x40FFFFFF);
			float scale = Math.min(1, (at[2] - 1) / 16f);
			g.pose().pushMatrix();
			g.pose().translate(at[0] + (at[2] - 16 * scale) / 2, at[1] + (CELL - 16 * scale) / 2);
			g.pose().scale(scale, scale);
			g.item(new ItemStack(k.icon), 0, 0);
			g.pose().popMatrix();
		}

		// The glide covers most of what's left every frame, however fast the frames come.
		long now = System.nanoTime();
		float passed = Math.min(0.1f, (now - frame) / 1e9f);
		frame = now;
		int most = Math.max(0, (names.size() + p.cols - 1) / p.cols * CELL - view);
		target = Math.clamp(target, 0, most);
		scroll += (target - scroll) * (float) (1 - Math.exp(-passed * 16));
		if (Math.abs(target - scroll) < 0.5f) scroll = target;
		int offset = Math.round(Math.clamp(scroll, 0, most));

		g.enableScissor(p.x, top, p.x + width, top + view);
		boolean inView = Draw.inside(mouseX, mouseY, p.x, top, width, view);
		for (int i = offset / CELL * p.cols; i < names.size(); i++) {
			int x = p.x + i % p.cols * CELL, y = top + i / p.cols * CELL - offset;
			if (y >= top + view) break;
			if (inView && Draw.inside(mouseX, mouseY, x, y, CELL, CELL)) {
				Draw.round(g, x, y, CELL, CELL, 4, 0x40FFFFFF);
				over = names.get(i);
			}
			g.item(icon(names.get(i)), x + 1, y + 1);
		}
		g.disableScissor();
		if (most > 0) {
			dev.zenith.ui.Scrollbar.draw(g, p.x+width+1,top,view,view+most,offset,v -> scroll=target=v);
		}
		if (names.isEmpty()) Draw.textCentered(g, font, "Nothing found", p.x + width / 2, top + 6, Theme.MUTED);

		if (button != null) hover(g, screen, List.of(Component.literal(button.label).getVisualOrderText()), mouseX, mouseY);
		else if (over != null) hover(g, screen, describe(over), mouseX, mouseY);
	}

	/** An item's name and lore. */
	private List<FormattedCharSequence> describe(String name) {
		var font = Minecraft.getInstance().font;
		List<FormattedCharSequence> out = new ArrayList<>();
		ItemStack stack = viewStack(name);
		out.add(stack.getHoverName().getVisualOrderText());
		var lines = stack.get(DataComponents.LORE);
		if (lines != null) for (Component line : lines.lines()) {
			if (line.getString().isEmpty()) out.add(FormattedCharSequence.EMPTY);
			else out.addAll(font.split(line, 260));
		}
		return out;
	}

	/** A tooltip drawn here and now: one asked for this late in the frame never shows. */
	private static void hover(GuiGraphicsExtractor g, Screen screen, List<FormattedCharSequence> lines, int mouseX, int mouseY) {
		var font = Minecraft.getInstance().font;
		int w = 0;
		for (FormattedCharSequence line : lines) w = Math.max(w, font.width(line));
		int h = lines.size() * 10;
		int x = mouseX + 12 + w + 6 > screen.width ? mouseX - 12 - w : mouseX + 12;
		int y = Math.max(5, Math.min(mouseY - 8, screen.height - h - 6));
		x = Math.max(5, x);
		g.nextStratum();
		Draw.round(g, x - 5, y - 5, w + 10, h + 8, 5, 0xF4140C1C);
		Draw.roundOutline(g, x - 5, y - 5, w + 10, h + 8, 5, 0xFF5A3C8C);
		for (int i = 0; i < lines.size(); i++) g.text(font, lines.get(i), x, y + i * 10, 0xFFFFFFFF);
	}

	/** The name of the item in the slot under the mouse, or null. */
	private static String hovered(AbstractContainerScreen<?> screen) {
		var slot = ((ContainerScreenAccess) screen).zenith$hoveredSlot();
		return slot == null || !slot.hasItem() ? null : name(slot.getItem());
	}

	static String name(ItemStack stack) {
		String id = ItemData.stampedId(stack);
		Catalog.Item known = id == null || id.isEmpty() || !Catalog.loaded() ? null : Catalog.item(id);
		String found = Recipes.resolve(known != null ? known.name() : stack.getHoverName().getString());
		String base = Recipes.baseOf(found);
		if (base == null) return found;
		// A pet that comes in several rarities: the stack's own rarity line says which this one is.
		var lore = stack.get(DataComponents.LORE);
		if (lore != null) for (Component line : lore.lines().reversed()) {
			var m = RARITY.matcher(line.getString());
			if (!m.find()) continue;
			for (String variant : Recipes.variants(base)) if (variant.toUpperCase(Locale.ROOT).startsWith(m.group(1) + " ")) return variant;
			break;
		}
		return found;
	}

	/** Opens the viewer if this key is one of its two and there's an item under the mouse. */
	boolean key(Screen from, KeyEvent event, String item) {
		boolean uses = Zenith.USES_KEY.matches(event);
		if (!uses && !Zenith.RECIPE_KEY.matches(event) || item == null) return false;
		open(from, item, uses);
		return true;
	}

	private void open(Screen from, String item, boolean uses) {
		if (Recipes.making(item, forge.on()).isEmpty() && Recipes.using(item, forge.on()).isEmpty()) {
			dev.zenith.ui.Toasts.show("No recipes for " + item, false);
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (from instanceof RecipeScreen screen) screen.show(item, uses);
		else mc.execute(() -> mc.setScreen(new RecipeScreen(from, item, uses)));
	}

	/** Opens the whole list, for the command. */
	public static void browseOrion() {
		screenKind = Kind.ORION;
		browse();
	}

	public static void browseDragons() {
		screenKind = Kind.DRAGONS;
		browse();
	}

	public static void browse() {
		for (Feature f : Features.all()) if (f instanceof RecipeViewer v && v.enabled()) Minecraft.getInstance().setScreen(new RecipeScreen(null, null, false));
	}
}
