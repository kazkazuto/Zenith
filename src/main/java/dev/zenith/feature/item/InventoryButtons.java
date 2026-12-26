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
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Map;

/** Two strips on the inventory's slot grid. Read the live origin because the recipe book moves it. */
public final class InventoryButtons extends Feature {
	public static final Map<Integer, InventoryButton> SIMPLE = Map.of(
			2, new InventoryButton("Auction House", "/ah", "minecraft:gold_ingot"),
			3, new InventoryButton("Bazaar", "/bz", "minecraft:emerald"),
			4, new InventoryButton("Sacks", "/sacks", "minecraft:bundle"),
			5, new InventoryButton("Storage", "/storage", "minecraft:ender_chest"),
			6, new InventoryButton("Pets", "/pets", "minecraft:bone"));

	public InventoryButtons() {
		super("inventoryButtons", "Inventory Buttons", "Run commands and Zenith shortcuts above or below your inventory. Hover to see the name and command.", Category.INVENTORY, false);
		add(new ActionSetting("edit", "Edit buttons", "Pick slots, icons and commands, or load the Simple preset.", "Edit", () -> {
			Minecraft mc = Minecraft.getInstance();
			mc.setScreen(new InventoryButtonScreen(mc.screen));
		}));
	}

	public static ItemStack icon(String key) {
		Identifier id = key == null ? null : Identifier.tryParse(key);
		var item = id == null ? null : BuiltInRegistries.ITEM.getValue(id);
		return new ItemStack(item == null || item == Items.AIR ? Items.PAPER : item);
	}

	private static int x(ContainerScreenAccess origin, int slot) {
		return origin.zenith$leftPos() + 7 + slot % 9 * 18;
	}

	private static int y(ContainerScreenAccess origin, int slot) {
		return origin.zenith$topPos() + (slot < 9 ? -22 : 170);
	}

	private int hovered(ContainerScreenAccess origin, double mx, double my) {
		if (!enabled()) return -1;
		for (int i = 0; i < 18; i++)
			if (Draw.inside(mx, my, x(origin, i), y(origin, i), 18, 18) && Config.get().inventoryButtons.get(i) != null) return i;
		return -1;
	}

	@Override public void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (!(screen instanceof InventoryScreen inv)) return;
			var origin = (ContainerScreenAccess) screen;
			ItemStack[] models = new ItemStack[18];
			InventoryButton[] rendered = new InventoryButton[18];
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (!enabled()) return;
				int hover = hovered(origin, mx, my);
				String tip = null;
				for (int i = 0; i < 18; i++) {
					InventoryButton b = Config.get().inventoryButtons.get(i);
					if (b == null) continue;
					int x = x(origin, i), y = y(origin, i);
					Draw.round(g, x, y, 18, 18, 3, i == hover ? 0xF6393856 : 0xCF13141E);
					Draw.roundOutline(g, x, y, 18, 18, 3, i == hover ? Theme.accent(x, y) : 0x604D5367);
					if (rendered[i] != b) {
						models[i] = icon(b.icon());
						rendered[i] = b;
					}
					g.item(models[i], x + 1, y + 1);
					if (i == hover) {
						String cmd = CommandTools.clean(b.command());
						tip = b.name() == null || b.name().isBlank() ? "/" + cmd : b.name() + "  §7/" + cmd;
					}
				}
				if (tip != null) Draw.tooltip(g, mc.font, tip, mx, my, s.width, s.height);
			});
			boolean[] consumed = {false};
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
				int slot = hovered(origin, click.x(), click.y());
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
				boolean block = consumed[0] || hovered(origin, click.x(), click.y()) >= 0;
				consumed[0] = false;
				return !block;
			});
		});
	}
}
