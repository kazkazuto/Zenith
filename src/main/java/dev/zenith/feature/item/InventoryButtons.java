package dev.zenith.feature.item;

import dev.zenith.Config;
import dev.zenith.Config.InventoryButton;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.feature.CommandTools;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.setting.ActionSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.InventoryButtonScreen;
import dev.zenith.ui.FriendsScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Map;

/** Coordinates relative to the player inventory. The editor uses the very same positions. */
public final class InventoryButtons extends Feature {
	private static InventoryButtons instance;
	// Craft inputs begin at (98,18) and output at (154,28), including a one-pixel inset.
	private static final int[] INNER_Y = {1,17,35,61}, RESULT_Y = {7,27,45,63};
	private static final int[] SIDE_Y = {7,25,43,61,83,101,119,141};
	public static final int LEFT = 18, RIGHT = 26, INSIDE = 34, COUNT = 53;
	public static final Map<Integer, InventoryButton> SIMPLE = Map.of(
			2, new InventoryButton("Auction House", "/ah", "minecraft:gold_ingot"),
			3, new InventoryButton("Bazaar", "/bz", "minecraft:emerald"),
			4, new InventoryButton("Sacks", "/sacks", "minecraft:bundle"),
			5, new InventoryButton("Storage", "/storage", "minecraft:ender_chest"),
			6, new InventoryButton("Pets", "/pets", "minecraft:bone"));

	public record Preset(String name, Map<Integer, InventoryButton> buttons) {}
	private static final InventoryButton RECIPES = new InventoryButton("Recipes", "/z recipes", "minecraft:crafting_table");
	private static final InventoryButton FRIENDS = new InventoryButton("Zenith Friends", "/z friends", "minecraft:player_head");
	private static final InventoryButton SHOTS = new InventoryButton("Screenshots", "/z shots", "minecraft:painting");
	private static final InventoryButton MENU = new InventoryButton("Zenith", "/z", "minecraft:nether_star");
	private static final InventoryButton CUSTOMIZE = new InventoryButton("Customize held item", "/z customize", "minecraft:amethyst_shard");
	public static final List<Preset> PRESETS = List.of(
			new Preset("Simple", SIMPLE),
			new Preset("Compact", Map.of(40, SIMPLE.get(2), 41, SIMPLE.get(3), 45, SIMPLE.get(4),
					46, SIMPLE.get(5), 43, SIMPLE.get(6), 49, RECIPES)),
			new Preset("Side rails", Map.of(18, SIMPLE.get(2), 19, SIMPLE.get(3), 20, SIMPLE.get(4), 21, SIMPLE.get(5),
					26, SIMPLE.get(6), 27, RECIPES, 28, FRIENDS, 29, MENU)),
			new Preset("Social", Map.of(49, FRIENDS, 50, new InventoryButton("Friends", "/f list", "minecraft:book"),
					51, new InventoryButton("Name gradient", "/gradient", "minecraft:magenta_dye"), 52, SHOTS)),
			new Preset("Zenith tools", Map.of(10, FRIENDS, 11, SHOTS, 12, RECIPES, 13, MENU, 14, CUSTOMIZE,
					15, new InventoryButton("HUD editor", "/z hud", "minecraft:compass"),
					16, new InventoryButton("Arcade", "/z arcade", "minecraft:slime_ball"))));

	public InventoryButtons() {
		super("inventoryButtons", "Inventory Buttons", "Put commands and Zenith shortcuts around your inventory and in the crafting and recipe book area.", Category.INVENTORY, false);
		instance = this;
		add(new ActionSetting("edit", "Edit buttons", "Drag shortcuts into place, choose icons and commands, or load a preset.", "Edit", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.setScreen(new InventoryButtonScreen(mc.screen));
		}));
	}

	public static ItemStack icon(String key) {
		Identifier id = key == null ? null : Identifier.tryParse(key);
		var item = id == null ? null : BuiltInRegistries.ITEM.getValue(id);
		return new ItemStack(item == null || item == Items.AIR ? Items.PAPER : item);
	}

	public static boolean active() {
		return instance != null && instance.enabled();
	}

	public static boolean hasSide(boolean right) {
		if (!active()) return false;
		int first = right ? RIGHT : LEFT;
		for (int i=first; i<first+SIDE_Y.length; i++) if (Config.get().inventoryButtons.get(i) != null) return true;
		return false;
	}

	public static int dx(int slot) {
		if (slot < LEFT) return 7 + slot % 9 * 18;
		if (slot < INSIDE) return slot < RIGHT ? -22 : 180;
		// The last row starts one cell later to leave the offhand clear.
		int col = (slot - INSIDE + (slot >= INSIDE+15 ? 1 : 0)) % 5;
		return col == 4 ? 153 : 79 + col * 18;
	}

	public static int dy(int slot) {
		if (slot < LEFT) return slot < 9 ? -22 : 170;
		if (slot < INSIDE) return SIDE_Y[(slot - LEFT) % SIDE_Y.length];
		return (dx(slot) == 153 ? RESULT_Y : INNER_Y)[(slot - INSIDE) / 5];
	}

	public static int height(int slot) {
		return slot >= INSIDE && dy(slot) == 1 ? 16 : 18;
	}

	public static String position(int slot) {
		if (slot < LEFT) return (slot < 9 ? "Top" : "Bottom") + " · " + (slot%9+1);
		if (slot < INSIDE) return (slot < RIGHT ? "Left" : "Right") + " · " + ((slot-LEFT)%8+1);
		if (slot == INSIDE+15) return "Recipe book";
		if (slot == INSIDE+9) return "Craft output";
		if (slot == INSIDE+6 || slot == INSIDE+7 || slot == INSIDE+11 || slot == INSIDE+12)
			return "Crafting · " + ((slot-INSIDE)/5*2+(slot-INSIDE)%5-2);
		return "Inside · " + ((slot-INSIDE)/5+1) + " × " + ((dx(slot)-79)/18+1);
	}

	// Never cover a stack a server or another mod put in a real crafting slot.
	private static boolean available(InventoryScreen inv, int slot) {
		if (slot < INSIDE) return true;
		for (int i=0; i<5; i++) {
			var craft = inv.getMenu().getSlot(i);
			if (craft.hasItem() && dx(slot) < craft.x+16 && dx(slot)+18 > craft.x
					&& dy(slot) < craft.y+16 && dy(slot)+height(slot) > craft.y) return false;
		}
		return true;
	}

	private int hovered(InventoryScreen inv, ContainerScreenAccess origin, double mx, double my) {
		if (!enabled()) return -1;
		for (int slot : Config.get().inventoryButtons.keySet()) {
			if (slot >= 0 && slot < COUNT && Draw.inside(mx, my, origin.zenith$leftPos()+dx(slot),
					origin.zenith$topPos()+dy(slot), 18, height(slot)) && available(inv,slot)) return slot;
		}
		return -1;
	}

	private final ItemStack[] models = new ItemStack[COUNT];
	private final InventoryButton[] rendered = new InventoryButton[COUNT];

	public static void draw(InventoryScreen inv, net.minecraft.client.gui.GuiGraphicsExtractor g, int mx, int my) {
		if (!active()) return;
		var origin = (ContainerScreenAccess) inv;
		int hover = instance.hovered(inv, origin, mx, my);
		String tip = null;
		for (int i = 0; i < COUNT; i++) {
			InventoryButton b = Config.get().inventoryButtons.get(i);
			if (b == null || !available(inv,i)) continue;
			int x = origin.zenith$leftPos()+dx(i), y = origin.zenith$topPos()+dy(i);
			int h = height(i);
			Draw.round(g, x, y, 18, h, 3, i == hover ? 0xEF394B69 : 0xBA11192B);
			Draw.roundOutline(g, x, y, 18, h, 3, i == hover ? FriendsScreen.accent(x, y) : 0x50C9DEFF);
			if (instance.rendered[i] != b) {
				instance.models[i] = icon(b.icon());
				instance.rendered[i] = b;
			}
			g.item(instance.models[i], x + 1, y + (h-16)/2);
			if (i == hover) {
				String cmd = CommandTools.clean(b.command());
				tip = b.name() == null || b.name().isBlank() ? "/" + cmd : b.name() + "  §7/" + cmd;
			}
		}
		if (tip != null) dev.zenith.ui.MenuTooltip.panel(g, Minecraft.getInstance().font, tip, mx, my, inv.width, inv.height);
		g.nextStratum();
	}

	@Override public void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (!(screen instanceof InventoryScreen inv)) return;
			var origin = (ContainerScreenAccess) screen;
			boolean[] consumed = {false};
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
				int slot = hovered(inv, origin, click.x(), click.y());
				if (slot < 0) return true;
				consumed[0] = true;
				// Never let a click here drop a carried stack outside the container.
				if (click.button() != 0 || !inv.getMenu().getCarried().isEmpty()) return false;
				String command = CommandTools.expand(Config.get().inventoryButtons.get(slot).command());
				if (!command.isEmpty() && command.length() <= 256 && command.chars().noneMatch(Character::isISOControl)) {
					inv.onClose();
					CommandTools.run("/" + command);
				}
				return false;
			});
			ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> {
				boolean block = consumed[0] || hovered(inv, origin, click.x(), click.y()) >= 0;
				consumed[0] = false;
				return !block;
			});
		});
	}
}
