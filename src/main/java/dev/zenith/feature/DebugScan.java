package dev.zenith.feature;

import dev.zenith.Zenith;
import dev.zenith.core.Chat;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * "/z scandebug": opens /debug and writes down every menu you then open, and what chat says, until you run it again.
 * It only reads: you do the clicking, so nothing gets switched that you didn't switch.
 */
public final class DebugScan {
	private static final Set<String> PAGES = new LinkedHashSet<>(), SAID = new LinkedHashSet<>();
	private static boolean active, hooked;

	private DebugScan() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("debug-menu.txt");
	}

	public static void toggle() {
		Minecraft mc = Minecraft.getInstance();
		if (active) {
			active = false;
			save();
			tell("Saved " + PAGES.size() + " menu pages to config/zenith/debug-menu.txt");
			return;
		}
		hook();
		PAGES.clear();
		SAID.clear();
		active = true;
		tell("Scanning. Open every tab and option in /debug, then run /z scandebug again.");
		if (mc.getConnection() != null) mc.getConnection().sendCommand("debug");
	}

	private static void hook() {
		if (hooked) return;
		hooked = true;
		Chat.listen(l -> {
			if (active && SAID.size() < 500 && !l.text().contains("[Zenith]") && !Chat.fromPlayer(l.text().strip())) SAID.add(l.text());
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!active || !(screen instanceof AbstractContainerScreen<?> menu)) return;
			int[] age = {0};
			ScreenEvents.afterTick(screen).register(s -> {
				// The items come a moment after the window, and some change in place when clicked.
				if (active && ++age[0] % 10 == 0) capture(menu);
			});
		});
	}

	private static void capture(AbstractContainerScreen<?> menu) {
		var player = Minecraft.getInstance().player;
		if (player == null) return;
		StringBuilder page = new StringBuilder("== " + Text.plain(menu.getTitle()) + "\n");
		boolean any = false;
		for (Slot slot : menu.getMenu().slots) {
			if (slot.container == player.getInventory() || slot.getItem().isEmpty()) continue;
			var stack = slot.getItem();
			String name = Items.name(stack).strip();
			if (name.isEmpty()) continue;
			any = true;
			page.append(slot.index).append(" | ").append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())
					.append(" | ").append(name);
			var lore = stack.get(DataComponents.LORE);
			if (lore != null) for (Component line : lore.lines()) page.append(" | ").append(Text.plain(line));
			page.append('\n');
		}
		if (any && PAGES.add(page.toString())) {
			save();
			tell("Noted " + Text.plain(menu.getTitle()) + " (" + PAGES.size() + ")");
		}
	}

	private static void save() {
		try {
			Files.createDirectories(file().getParent());
			Files.writeString(file(), String.join("\n", PAGES) + "\n== Chat while scanning\n" + String.join("\n", SAID) + "\n");
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save the debug scan", e);
		}
	}

	private static void tell(String message) {
		Minecraft.getInstance().gui.getChat().addClientSystemMessage(Component.literal("§d[Zenith] §7" + message));
	}
}
