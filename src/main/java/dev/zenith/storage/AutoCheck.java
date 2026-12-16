package dev.zenith.storage;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Checks every storage page for you: when the Storage menu opens, Zenith opens the ender chest and then each page in
 * turn, just long enough for its items to arrive and be remembered, then brings you back to Storage. Every card is
 * then up to date, which matters most after switching profiles, when the remembered pages belong to the other one.
 * Off, the first time Storage opens after joining or switching profile, or every time. Esc stops it.
 */
public final class AutoCheck {
	private static final long PAGE_TIMEOUT_MS = 7_000;

	private enum Phase {IDLE, OPENING, READING, RETURNING}

	private static Phase phase = Phase.IDLE;
	private static final Deque<Integer> queue = new ArrayDeque<>();
	private static int target = -1, total, done, tries, missed;
	/** The pages the Storage menu listed, to carry on past one that wouldn't open. */
	private static List<Integer> known = List.of();
	/** The last window told to go back while returning. */
	private static Object backed;
	/** Whether the ender chest has been asked for yet, and the window last told to go back on the way to it. */
	private static boolean chestAsked;
	private static Object chestBacked;
	private static long phaseAt, filledAt;
	/** Whether the pages have been checked since you joined or switched profile. */
	private static boolean checkedThisProfile;
	/** The root menu that's been offered a check, so reopening it to come back doesn't start another. */
	private static Object offered;
	private static long rootSince;
	private static Object rootScreen;

	private AutoCheck() {
	}

	/** You clicked "Switch to Profile": the next Storage open checks every page again. */
	public static void profileSwitched() {
		checkedThisProfile = false;
		StorageOverview.forgetPages();
	}

	public static boolean running() {
		return phase != Phase.IDLE;
	}

	public static void init() {
		ClientPlayConnectionEvents.JOIN.register((h, s, mc) -> profileSwitched());
		// A profile switch (also caught from the "Switch to Profile" button): the pages you remember are the other profile's now.
		Chat.listen(line -> {
			String t = line.text().toLowerCase();
			if (Chat.fromPlayer(line.text())) return;
			if (t.contains("switching to profile") || t.contains("you are playing on profile") || t.contains("switched to profile")) profileSwitched();
		});
		ClientTickEvents.END_CLIENT_TICK.register(AutoCheck::tick);
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?>)) return;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, d) -> banner(g));
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> {
				if (running() && e.key() == GLFW.GLFW_KEY_ESCAPE) {
					stop("Stopped checking storage");
					return false;
				}
				return true;
			});
		});
	}

	/** Starts checking every page now (the menu button), from the open Storage menu or any page. */
	public static void start() {
		Minecraft mc = Minecraft.getInstance();
		if (running() || !(mc.screen instanceof AbstractContainerScreen<?> screen)) return;
		begin(screen);
	}

	private static void begin(AbstractContainerScreen<?> screen) {
		List<Integer> pages = StorageOverview.openablePages();
		// The ender chest, then page 1 and each page's "Next page" arrow until there is none (the last one you own).
		queue.clear();
		queue.add(StoragePreview.ENDER_CHEST);
		queue.add(1);
		known = pages;
		total = Math.max(2, pages.size() + 1);
		done = 0;
		missed = 0;
		checkedThisProfile = true;
		next(screen);
	}

	private static void next(AbstractContainerScreen<?> from) {
		Minecraft mc = Minecraft.getInstance();
		if (queue.isEmpty()) {
			// Back to Storage, as you left it.
			phase = Phase.RETURNING;
			phaseAt = now();
			target = -1;
			backed = from;
			if ((StorageOverview.leaveByCommand(from) || !StorageOverview.goBack(from)) && mc.getConnection() != null) mc.getConnection().sendCommand("storage");
			return;
		}
		target = queue.poll();
		tries = 0;
		go(from);
	}

	/** Heads for the target page: by the open page's own arrow when it leads there, else by way of Storage. */
	private static void go(AbstractContainerScreen<?> from) {
		Minecraft mc = Minecraft.getInstance();
		phase = Phase.OPENING;
		phaseAt = now();
		filledAt = 0;
		if (target == StoragePreview.ENDER_CHEST) {
			// Its button is in the Storage menu; tick() gets there and presses it when the menu is ready for a click.
			chestAsked = false;
			chestBacked = null;
			return;
		}
		int arrow = tries == 0 && StoragePreview.isStorageWindow(from) && !StoragePreview.isRoot(from)
				&& StoragePreview.currentPage(from) == target - 1 ? nextArrow(from) : -1;
		if (arrow >= 0 && mc.gameMode != null && mc.player != null) {
			mc.gameMode.handleContainerInput(from.getMenu().containerId, arrow, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, mc.player);
			from.getMenu().setCarried(net.minecraft.world.item.ItemStack.EMPTY);
		} else StorageOverview.openPage(from, target, tries > 1);
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null) {
			phase = Phase.IDLE;
			return;
		}
		AbstractContainerScreen<?> screen = mc.screen instanceof AbstractContainerScreen<?> c ? c : null;
		if (phase == Phase.IDLE) {
			offerOnOpen(mc, screen);
			return;
		}
		// You closed the menu yourself: stop.
		// The server closes one window before it opens the next, so give that a moment.
		if (screen == null && now() - phaseAt > 3_000) {
			stop(null);
			return;
		}
		switch (phase) {
			case OPENING -> {
				if (target == StoragePreview.ENDER_CHEST && !chestAsked && screen != null && !at(screen, target)) {
					askForChest(mc, screen);
					return;
				}
				if (screen != null && at(screen, target)) {
					phase = Phase.READING;
					phaseAt = now();
				} else if (now() - phaseAt > PAGE_TIMEOUT_MS && screen != null) {
					// The server can drop a request or be slow: ask again before giving up on this one page.
					if (++tries < 3) go(screen);
					else {
						done++;
						missed++;
						if (target > 0 && known.contains(target + 1)) queue.add(target + 1);
						next(screen);
					}
				}
			}
			case READING -> {
				if (screen == null) return;
				long settle = Config.get().storageCheckDelay;
				// A page really empty shows nothing however long you wait: give it a little longer than one with items.
				if (filledAt == 0 && (!empty(screen) || now() - phaseAt > 300 + settle)) filledAt = now();
				// Long enough for the page to be remembered (it's read every tick while open).
				// The ender chest is left by command, which the server also refuses if it comes too soon.
				if (filledAt != 0 && now() - filledAt >= settle && (target != StoragePreview.ENDER_CHEST || StorageOverview.openFor(screen) >= StorageOverview.clickAfter())) {
					done++;
					if (target > 0 && nextArrow(screen) >= 0) {
						queue.add(target + 1);
						total = Math.max(total, done + 1);
					}
					next(screen);
				}
			}
			case RETURNING -> {
				if (screen != null && screen != backed && !StoragePreview.isRoot(screen) && StorageOverview.goBack(screen)) backed = screen;
				if (screen != null && StoragePreview.isRoot(screen) || now() - phaseAt > PAGE_TIMEOUT_MS) {
					phase = Phase.IDLE;
					offered = screen;
					SnapshotStore.markDirty();
					if (missed > 0) Toast.info("Storage", missed + (missed == 1 ? " page" : " pages") + " wouldn't open");
				}
			}
			default -> {
			}
		}
	}

	/** From a page, back to the Storage menu first; from the menu, press Ender Chest, or use /ec if there's no button. */
	private static void askForChest(Minecraft mc, AbstractContainerScreen<?> screen) {
		if (!StoragePreview.isRoot(screen)) {
			if (screen != chestBacked && StorageOverview.goBack(screen)) chestBacked = screen;
			if (chestBacked != null || now() - phaseAt < PAGE_TIMEOUT_MS) return;
		} else if (StorageOverview.openFor(screen) < StorageOverview.clickAfter()) return;
		chestAsked = true;
		phaseAt = now();
		if (StoragePreview.isRoot(screen) && StorageOverview.clickEnderChest(screen)) return;
		dev.zenith.Zenith.LOG.info("No Ender Chest button in this menu; opening it by command");
		if (mc.getConnection() != null) mc.getConnection().sendCommand("ec");
	}

	/** Storage was opened by you: check every page if the setting says so. */
	private static void offerOnOpen(Minecraft mc, AbstractContainerScreen<?> screen) {
		int mode = Config.get().storageAutoCheck;
		if (screen == null || !StoragePreview.isRoot(screen)) {
			if (screen == null) offered = null;
			return;
		}
		if (offered == screen || mode == 0 || mode == 1 && checkedThisProfile) return;
		if (StorageOverview.inTransit() || StorageOverview.pageRequested()) return;
		if (rootScreen != screen) {
			rootScreen = screen;
			rootSince = now();
		}
		// Wait for the menu's items, so the pages it lists are known.
		StorageOverview.pages(screen);
		if (StorageOverview.openablePages().isEmpty() && now() - rootSince < 1_500) return;
		offered = screen;
		begin(screen);
	}

	private static boolean at(AbstractContainerScreen<?> screen, int page) {
		return page == StoragePreview.ENDER_CHEST ? StoragePreview.isEnderChest(screen) : StoragePreview.isStorageWindow(screen) && !StoragePreview.isRoot(screen) && StoragePreview.currentPage(screen) == page;
	}

	/** The page's "Next page" arrow, as a slot index; -1 on the last page. */
	private static int nextArrow(AbstractContainerScreen<?> screen) {
		var slots = screen.getMenu().slots;
		for (int i = 0; i < slots.size(); i++) {
			Slot s = slots.get(i);
			if (s.container instanceof Inventory) break;
			if (!s.getItem().isEmpty() && dev.zenith.core.Text.plain(s.getItem().getHoverName()).trim().equalsIgnoreCase("Next page")) return i;
		}
		return -1;
	}

	private static boolean empty(AbstractContainerScreen<?> screen) {
		for (Slot s : screen.getMenu().slots) {
			if (s.container instanceof Inventory) break;
			if (!s.getItem().isEmpty()) return false;
		}
		return true;
	}

	private static void stop(String message) {
		phase = Phase.IDLE;
		queue.clear();
		target = -1;
		offered = Minecraft.getInstance().screen;
		if (message != null) Toast.info("Storage", message);
	}

	/** A small card while checking: which page, how many to go. */
	private static void banner(GuiGraphicsExtractor g) {
		if (!running()) return;
		var font = Minecraft.getInstance().font;
		String text = phase == Phase.RETURNING ? (missed > 0 ? "Checked storage" : "Checked every page") : "Checking storage · " + Math.min(done + 1, total) + "/" + total
				+ (target == StoragePreview.ENDER_CHEST ? " · Ender Chest" : target > 0 ? " · Page " + target : "");
		String hint = "Esc to stop";
		int w = Math.max(font.width(text), font.width(hint)) + 20, x = (g.guiWidth() - w) / 2, y = 4;
		Draw.roundedRect(g, x, y, w, 26, 6, 0xE0101018);
		float k = total == 0 ? 0 : (float) done / total;
		Draw.rect(g, x + 6, y + 22, Math.round((w - 12) * k), 2, 0xFFB69CFF);
		g.text(font, text, x + (w - font.width(text)) / 2, y + 4, 0xFFFFFFFF, true);
		g.text(font, hint, x + (w - font.width(hint)) / 2, y + 13, 0xFF9A9AA6, false);
	}

	private static long now() {
		return System.currentTimeMillis();
	}
}
