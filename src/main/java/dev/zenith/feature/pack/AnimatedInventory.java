package dev.zenith.feature.pack;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.Setting;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.repository.PackSource;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

/** Moving menus over whatever resource pack you use: only menus and the HUD change, never your items or blocks. */
public final class AnimatedInventory extends Feature {
	/** The id of the look that's picked. The menu shows it as the list of looks. */
	private static final class Picked extends Setting<String> {
		Picked() {
			super("look", "Look", "Which one you see.", "femme_soule");
		}

		@Override
		public JsonElement save() {
			return new JsonPrimitive(value);
		}

		@Override
		public void load(JsonElement json) {
			if (!json.isJsonPrimitive()) return;
			String id = json.getAsString().toLowerCase(Locale.ROOT);
			if (id.matches("[a-z0-9_]+")) value = id;
		}
	}

	private static AnimatedInventory instance;
	/** The look on screen: the last one stays until the next has downloaded. */
	private static String shown = "";
	private final Setting<String> look = add(new Picked());
	private final BoolSetting whole = add(new BoolSetting("whole", "Match everything", "Chests and other menus, buttons, the hotbar, hearts and bars match it too. Off changes only your inventory.", true));

	private final BoolSetting dim = add(new BoolSetting("dim", "Dim background", "Darken the moving artwork behind your items.", false));
	private final IntSetting dimAmount = add(new IntSetting("dimAmount", "Dimming", "How much light to take out of the background.", 35, 0, 90, "%").under(dim));
	private final BoolSetting frost = add(new BoolSetting("frost", "Frosted glass", "Soften the moving artwork while keeping your items and slots sharp.", false));
	private final IntSetting intensity = add(new IntSetting("intensity", "Frost intensity", "How much to blur and soften the background.", 40, 1, 100, "%").under(frost));

	public AnimatedInventory() {
		super("animatedInventory", "Animated Inventory", "A moving picture behind your inventory, over any resource pack. Items and blocks stay your pack's. Glass Inventory covers it.", Category.INVENTORY, false);
		instance = this;
	}

	@Override
	public void init() {
		InventoryLooks.tidy();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (on()) {
				InventoryLooks.refresh();
				InventoryLooks.get(look.get(), false);
			}
			PackLayers.tick(mc);
		});
	}

	public static boolean on() {
		return instance != null && instance.enabled();
	}

	static int dimming() {
		return on() && instance.dim.on() ? instance.dimAmount.get() : 0;
	}

	static int frost() {
		return on() && instance.frost.on() ? instance.intensity.get() : 0;
	}

	public static String picked() {
		return instance.look.get();
	}

	/** Picks a look from the menu, which switches the feature on too. */
	public static void pick(String id) {
		instance.look.set(id);
		InventoryLooks.get(id, true);
		if (!on()) instance.setEnabled(true);
	}

	/** The file of the look to show, or null while there's none. */
	private static Path file() {
		if (!on()) return null;
		Path file = InventoryLooks.file(instance.look.get());
		if (file == null) return InventoryLooks.file(shown);
		shown = instance.look.get();
		return file;
	}

	static String wanted() {
		Path file = file();
		return file == null ? "" : file.getFileName() + " " + instance.whole.on();
	}

	/** Whether a texture of the look is wanted: all of it, or only the inventory. */
	static boolean uses(Identifier id) {
		String path = id.getPath();
		// Whatever is in the file, only menus and the HUD.
		if (!path.startsWith("textures/gui/") && !path.startsWith("optifine/anim/")) return false;
		// The shade over the game behind an open menu stays your own pack's: several looks lay gray or solid white there.
		if (path.startsWith("textures/gui/") && path.endsWith("menu_background.png") || path.endsWith("menu_list_background.png")) return false;
		if (instance.whole.on()) return true;
		return path.startsWith("optifine/anim/") || path.startsWith("textures/gui/container/inventory.") || path.startsWith("textures/gui/container/creative_inventory/")
				|| path.startsWith("textures/gui/sprites/container/creative_inventory/");
	}

	static PackResources pack() {
		Path file = file();
		if (file == null || !InventoryLooks.whole(file)) return null;
		return new FilePackResources.FileResourcesSupplier(file).openPrimary(new PackLocationInfo("inventory/" + shown, Component.literal("Animated Inventory"), PackSource.BUILT_IN, Optional.empty()));
	}
}
