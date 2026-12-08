package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.util.Util;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * The moment the server announces "⚔ FIRE SALE! Limited stock", runs /firesale straight away, with no queue or
 * delay. When the menu it opens appears, the mouse is put two slots above the gems emerald (the button at the bottom
 * middle, where Minecraft's centred cursor would otherwise land), so a stray click can't hit it.
 */
public final class FireSale {
	static final String ANNOUNCEMENT = "FIRE SALE! Limited stock";
	/** How long after running /firesale a menu that opens counts as its menu. */
	private static final long WINDOW_MS = 6000;
	/** A 6-row chest's bottom-middle slot, used when no emerald shows up. */
	private static final int FALLBACK_EMERALD = 49;

	private static long ranAt = -1;
	private static long lastAnnouncement;

	private FireSale() {
	}

	public static void init() {
		Chat.listen(line -> {
			Config c = Config.get();
			String t = line.text().trim();
			if (!c.firesaleAuto || Afk.active() || !t.contains(ANNOUNCEMENT) || Chat.fromPlayer(t.substring(0, t.indexOf(ANNOUNCEMENT)))) return;
			long now = Util.getMillis();
			if (now - lastAnnouncement < 10_000) return; // the same announcement twice
			lastAnnouncement = now;
			Minecraft mc = Minecraft.getInstance();
			if (mc.getConnection() == null) return;
			mc.getConnection().sendCommand("firesale");
			ranAt = now;
			Toasts.show("§6⚔ §fFire sale! §7Opening…", 0xFFFF9F1C);
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			if (ranAt < 0 || Util.getMillis() - ranAt > WINDOW_MS || !Config.get().firesaleCursor) return;
			ranAt = -1;
			int[] ticks = {0};
			boolean[] done = {false};
			// The items arrive a moment after the window opens; wait for the emerald, up to half a second.
			ScreenEvents.afterTick(screen).register(s -> {
				if (done[0]) return;
				ticks[0]++;
				int emerald = emeraldSlot(container);
				if (emerald < 0 && ticks[0] < 10) return;
				done[0] = true;
				placeCursor(mc, container, (emerald < 0 ? FALLBACK_EMERALD : emerald) - 18);
			});
		});
	}

	/** /firesale or /fs typed by hand: place the cursor in the menu it opens too. */
	public static void expectMenu() {
		ranAt = Util.getMillis();
	}

	/** The gems emerald: an emerald in the menu's own slots (not your inventory), lowest first. */
	private static int emeraldSlot(AbstractContainerScreen<?> screen) {
		List<Slot> slots = screen.getMenu().slots;
		int own = slots.size() - 36; // the last 36 are your inventory and hotbar
		for (int i = own - 1; i >= 0; i--) {
			if (slots.get(i).getItem().is(Items.EMERALD)) return i;
		}
		return -1;
	}

	/** Moves the mouse to the middle of a slot of the menu. */
	private static void placeCursor(Minecraft mc, AbstractContainerScreen<?> screen, int index) {
		List<Slot> slots = screen.getMenu().slots;
		if (index < 0 || index >= slots.size() || mc.getWindow() == null) return;
		Slot slot = slots.get(index);
		ContainerScreenAccess at = (ContainerScreenAccess) screen;
		double guiX = at.zenith$leftPos() + slot.x + 8, guiY = at.zenith$topPos() + slot.y + 8;
		double scale = mc.getWindow().getGuiScale();
		GLFW.glfwSetCursorPos(mc.getWindow().handle(), guiX * scale, guiY * scale);
	}
}
