package dev.zenith.profile;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * {@code /zenith scanitems}: opens {@code /admin item} and remembers how every item on the pages you look at is drawn, for the
 * trackers' icons. Each list's "Next page" arrow is pressed for you, and nothing else is ever clicked. Closing the menu
 * ends the scan.
 */
public final class ItemScan {
	/** Long enough on a page for its items to arrive, and on a new one before it counts as unchanged. */
	private static final long SETTLE = 600, STUCK = 3_000, GONE = 2_000;
	private static final Set<String> SEEN = new HashSet<>();
	private static final java.util.Map<String, com.google.gson.JsonObject> FOUND = new java.util.HashMap<>();
	private static boolean scanning, opened, processed;
	private static int shown;
	private static String page = "", clicked = "";
	private static long changedAt, clickedAt, goneAt;

	private ItemScan() {
	}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(ItemScan::tick);
	}

	public static void start() {
		// A tick later, once the chat box has closed.
		Minecraft mc = Minecraft.getInstance();
		mc.schedule(() -> {
			if (mc.getConnection() == null) return;
			SEEN.clear();
			FOUND.clear();
			scanning = true;
			opened = false;
			shown = 0;
			page = clicked = "";
			goneAt = System.currentTimeMillis() + 3_000; // the server may take a moment to open it
			say("Scanning items. Open each category; pages turn by themselves. Close the menu when you're done.");
			mc.getConnection().sendCommand("admin item");
		});
	}

	private static void tick(Minecraft mc) {
		if (!scanning) return;
		long now = System.currentTimeMillis();
		if (mc.player == null) {
			finish("Scan interrupted. Saved item looks.");
			return;
		}
		if (!(mc.screen instanceof AbstractContainerScreen<?> screen)) {
			if (now > goneAt) finish(opened ? "Saved " + SEEN.size() + " item looks." : "/admin item didn't open a menu, so nothing was scanned.");
			return;
		}
		opened = true;
		goneAt = now + GONE;
		StringBuilder contents = new StringBuilder();
		int next = -1;
		var slots = screen.getMenu().slots;
		for (int i = 0; i < slots.size(); i++) {
			Slot slot = slots.get(i);
			if (slot.container instanceof Inventory) break;
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			String name = Text.plain(stack.getHoverName()).trim();
			contents.append(name).append('|');
			if (name.toLowerCase(Locale.ROOT).equals("next page")) next = i;
		}
		String here = screen.getTitle().getString() + "|" + contents;
		if (!here.equals(page)) {
			page = here;
			processed = false;
			changedAt = now;
			return;
		}
		if (now - changedAt < SETTLE) return;
		if (here.equals(clicked) && now - clickedAt < STUCK) return;
		if (!processed) {
			processed = true;
			ItemLooks.scan(screen, SEEN);
			for (Slot slot : slots) {
				if (slot.container instanceof Inventory) break;
				if (!slot.getItem().isEmpty()) ItemIcons.add(FOUND, slot.getItem());
			}
			if (SEEN.size() >= shown + 250) {
				shown = SEEN.size();
				say(shown + " items so far...");
			}
		}
		// The same page as when the arrow was last pressed: give it a while before pressing again.
		if (next < 0 || mc.gameMode == null || !screen.getMenu().getCarried().isEmpty()) return;
		clicked = here;
		clickedAt = now;
		mc.gameMode.handleContainerInput(screen.getMenu().containerId, next, 0, ContainerInput.PICKUP, mc.player);
	}

	private static void finish(String message) {
		scanning = false;
		ItemLooks.flush();
		if (!FOUND.isEmpty()) message += " " + ItemIcons.export(FOUND) + " written to config/zenith/scanned-looks.json.";
		say(message);
	}

	private static void say(String message) {
		Minecraft.getInstance().gui.getChat().addClientSystemMessage(Component.literal("\u00a7d[Zenith] \u00a77" + message));
	}
}
