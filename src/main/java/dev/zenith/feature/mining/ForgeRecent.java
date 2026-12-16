package dev.zenith.feature.mining;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.HudStyle;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Quick Forge: the things you forged or looked at lately, listed beside the Forge menus. Clicking one opens its page
 * and picks it, so you only have to confirm.
 */
public final class ForgeRecent extends Feature {
	/** One thing that was picked: the menu it was on and its name. */
	private record Recent(String menu, String name) {
	}

	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("forge.json");

	private final IntSetting keep = add(new IntSetting("keep", "How many to list", "The newest first.", 6, 1, 12, ""));

	private final List<Recent> recent = new ArrayList<>();
	/** Menus reached from Select Process: their items are things you can forge. */
	private final java.util.Set<String> menus = new java.util.HashSet<>();
	private String lastTitle = "";
	private Recent pending;
	private long pendingAt;
	private int[] box;

	public ForgeRecent() {
		super("quickForge", "Quick Forge", "Your recent forge items beside the Forge menus, one click to pick again.", Category.MINING, true);
	}

	@Override
	public void init() {
		load();
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu) || !enabled()) return;
			String title = Text.plain(screen.getTitle()).trim();
			if (lastTitle.equals("Select Process") && !title.equals("Select Process")) menus.add(title);
			for (Recent r : recent) menus.add(r.menu());
			lastTitle = title;
			if (!title.contains("Forge") && !title.equals("Select Process") && !title.equals("Confirm Process") && !menus.contains(title)) return;
			box = null;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (enabled()) draw(g, menu, mx, my);
			});
			ScreenEvents.afterTick(screen).register(s -> follow(menu, title));
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> !(enabled() && click(menu, title, click.x(), click.y(), click.button())));
		});
	}

	private static Slot at(AbstractContainerScreen<?> menu, double mx, double my) {
		ContainerScreenAccess a = (ContainerScreenAccess) menu;
		for (Slot s : menu.getMenu().slots) {
			int x = a.zenith$leftPos() + s.x, y = a.zenith$topPos() + s.y;
			if (mx >= x && mx < x + 16 && my >= y && my < y + 16) return s;
		}
		return null;
	}

	/** Clicks the slot with this name in the menu part of the window, if it's there. */
	private static boolean press(AbstractContainerScreen<?> menu, String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gameMode == null) return false;
		for (Slot s : menu.getMenu().slots) {
			if (s.container == mc.player.getInventory() || !Items.name(s.getItem()).equals(name)) continue;
			mc.gameMode.handleContainerInput(menu.getMenu().containerId, s.index, 0, ContainerInput.PICKUP, mc.player);
			return true;
		}
		return false;
	}

	private boolean click(AbstractContainerScreen<?> menu, String title, double mx, double my, int button) {
		if (button != 0) return false;
		if (box != null && mx >= box[0] && mx < box[0] + box[2] && my >= box[1] + 15 && my < box[1] + box[3]) {
			int row = (int) ((my - box[1] - 15) / 12);
			if (row >= recent.size()) return true;
			Recent r = recent.get(row);
			if (mx >= box[0] + box[2] - 12) {
				recent.remove(row);
				save();
				return true;
			}
			pending = r;
			pendingAt = System.currentTimeMillis();
			if (!r.menu().equals(title) && !press(menu, r.menu())) pending = null;
			return true;
		}
		// Picking something in a process menu remembers it.
		Slot s = at(menu, mx, my);
		var player = Minecraft.getInstance().player;
		if (s != null && player != null && s.container != player.getInventory() && menus.contains(title) && !title.contains("Forge")
				&& !title.equals("Select Process") && !title.equals("Confirm Process")) {
			String name = Items.name(s.getItem());
			if (!name.isBlank() && !name.equals("Go Back") && !name.equals("Close") && !name.equals("Next") && !name.equals("Previous")) add(new Recent(title, name));
		}
		return false;
	}

	/** Once the recipe's page is open, picks the item on it. */
	private void follow(AbstractContainerScreen<?> menu, String title) {
		if (pending == null) return;
		if (System.currentTimeMillis() - pendingAt > 3_000) pending = null;
		else if (pending.menu().equals(title) && press(menu, pending.name())) {
			add(pending);
			pending = null;
		}
	}

	private void add(Recent r) {
		recent.remove(r);
		recent.addFirst(r);
		while (recent.size() > 12) recent.removeLast();
		save();
	}

	private void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int mx, int my) {
		int rows = Math.min(recent.size(), keep.get());
		// Only where picking works: the Select Process menu.
		if (rows == 0 || !Text.plain(menu.getTitle()).trim().equals("Select Process")) return;
		Font font = Minecraft.getInstance().font;
		int w = font.width("Quick Forge") + 16;
		for (Recent r : recent.subList(0, rows)) w = Math.max(w, font.width(r.name()) + 26);
		int x = Math.max(2, ((ContainerScreenAccess) menu).zenith$leftPos() - w - 6), y = ((ContainerScreenAccess) menu).zenith$topPos();
		box = new int[]{x, y, w, 17 + rows * 12};
		HudStyle.panel(g, x, y, w, box[3]);
		Draw.text(g, font, "Quick Forge", x + 7, y + 4, HudStyle.accent(x, y));
		for (int i = 0; i < rows; i++) {
			int at = y + 16 + i * 12;
			boolean over = mx >= x && mx < x + w && my >= at - 2 && my < at + 10;
			Draw.text(g, font, recent.get(i).name(), x + 7, at, over ? 0xFFFFFFFF : 0xFFC9C9D4);
			if (over) Draw.text(g, font, "×", x + w - 10, at, 0xFFFF7777);
		}
	}

	private void load() {
		if (!Files.exists(FILE)) return;
		try {
			List<Recent> saved = new Gson().fromJson(Files.readString(FILE), new TypeToken<List<Recent>>() {
			}.getType());
			if (saved != null) recent.addAll(saved);
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read {}", FILE, e);
		}
	}

	private void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, new Gson().toJson(recent));
		} catch (IOException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't save {}", FILE, e);
		}
	}
}
