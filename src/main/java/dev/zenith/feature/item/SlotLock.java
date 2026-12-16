package dev.zenith.feature.item;

import com.google.gson.Gson;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Slot locking and slot binds. Tap the lock key over one of your slots to lock it: it can't be clicked, moved or thrown.
 * Hold the key on a slot and let go over a hotbar slot to bind the two: shift-clicking the slot then swaps them.
 */
public final class SlotLock extends Feature {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("slots.json");
	private static SlotLock instance;
	/** Set by Zenith as it registers its keys. */
	public static net.minecraft.client.KeyMapping lockKey;

	private static final class Saved {
		Set<Integer> locked = new HashSet<>();
		/** A slot → the one it swaps with: a hotbar slot, or a piece of armor you wear (36 to 39). */
		Map<Integer, Integer> binds = new HashMap<>();
	}

	private final ColorSetting lockColor = add(new ColorSetting("lockColor", "Lock color", "The mark on a locked slot.", 0xFFFF5555));
	private final ColorSetting bindColor = add(new ColorSetting("bindColor", "Bind color", "The mark on bound slots.", 0xFF55FFFF));
	private final BoolSetting drop = add(new BoolSetting("drop", "Stop dropping locked items", "The drop key does nothing while you hold a locked hotbar slot.", true));

	private Saved saved = new Saved();
	/** The inventory slot the lock key went down on, -1 when it isn't down. */
	private int from = -1;

	public SlotLock() {
		super("slotLock", "Slot Locking and Binds", "Lock slots, and bind a slot to your hotbar or your armor for shift-click swaps.", Category.INVENTORY, true);
		add(new ActionSetting("clear", "Unlock and unbind everything", "", "Clear", () -> {
			saved = new Saved();
			save();
		}));
		instance = this;
	}

	@Override
	public void init() {
		load();
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu)) return;
			from = -1;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, key) -> !(enabled() && lockKey.matches(key) && press(menu)));
			ScreenKeyboardEvents.afterKeyRelease(screen).register((s, key) -> {
				if (enabled() && lockKey.matches(key)) release(menu);
			});
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (enabled() && from >= 0) line(g, menu, mx, my);
			});
		});
	}

	/** The slot's place in your inventory (0-8 the hotbar), or -1 when it isn't one of yours. */
	private static int mine(Slot slot) {
		var player = Minecraft.getInstance().player;
		return slot == null || player == null || slot.container != player.getInventory() ? -1 : slot.getContainerSlot();
	}

	private static Slot hovered(AbstractContainerScreen<?> menu) {
		return ((ContainerScreenAccess) menu).zenith$hoveredSlot();
	}

	private boolean press(AbstractContainerScreen<?> menu) {
		int at = mine(hovered(menu));
		if (at < 0) return false;
		// Key repeat mustn't move the start of the drag.
		if (from < 0) from = at;
		return true;
	}

	private void release(AbstractContainerScreen<?> menu) {
		if (from < 0) return;
		int to = mine(hovered(menu)), start = from;
		from = -1;
		if (to < 0) return;
		if (to == start) {
			if (saved.binds.remove(start) != null) say("Unbound");
			else if (saved.binds.values().removeIf(v -> v == start)) say("Unbound");
			else if (saved.locked.remove(start)) say("Unlocked");
			else {
				saved.locked.add(start);
				say("Locked");
			}
		} else if (armor(start) != armor(to) && Math.min(start, to) < 36) {
			saved.binds.put(Math.min(start, to), Math.max(start, to));
			say("Bound to your " + PIECES[Math.max(start, to) - 36]);
		} else if (to < 9 && start >= 9 && start < 36) {
			saved.binds.put(start, to);
			say("Bound to hotbar " + (to + 1));
		} else if (start < 9 && to >= 9 && to < 36) {
			saved.binds.put(to, start);
			say("Bound to hotbar " + (start + 1));
		}
		save();
	}

	private static final String[] PIECES = {"boots", "leggings", "chestplate", "helmet"};

	private static boolean armor(int slot) {
		return slot >= 36 && slot <= 39;
	}

	/** While the lock key is held: a line from the slot it went down on to the mouse, snapping to a slot you can bind. */
	private void line(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int mouseX, int mouseY) {
		ContainerScreenAccess a = (ContainerScreenAccess) menu;
		Slot start = null;
		for (Slot s : menu.getMenu().slots) if (mine(s) == from) start = s;
		if (start == null) return;
		float x0 = a.zenith$leftPos() + start.x + 8, y0 = a.zenith$topPos() + start.y + 8, x1 = mouseX, y1 = mouseY;
		Slot over = hovered(menu);
		if (mine(over) >= 0 && mine(over) != from) {
			x1 = a.zenith$leftPos() + over.x + 8;
			y1 = a.zenith$topPos() + over.y + 8;
		}
		float dx = x1 - x0, dy = y1 - y0;
		int color = bindColor.argb() | 0xFF000000;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x0, y0);
		pose.rotate((float) Math.atan2(dy, dx));
		g.fill(0, -1, Math.round((float) Math.sqrt(dx * dx + dy * dy)), 1, color);
		pose.popMatrix();
	}

	private static void say(String what) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), .4f, 1.4f);
		mc.gui.setOverlayMessage(Component.literal("§7Slot §f" + what), false);
	}

	/** Called before a click reaches the server. True stops it. */
	public static boolean clicked(AbstractContainerScreen<?> menu, Slot slot, int button, ContainerInput input) {
		if (instance == null || !instance.enabled()) return false;
		int at = mine(slot);
		Saved s = instance.saved;
		// A shift-click on a bound slot swaps the pair, from either side.
		if (input == ContainerInput.QUICK_MOVE && at >= 0) {
			Integer partner = s.binds.get(at);
			Slot first = slot, second = null;
			if (partner != null) {
				for (Slot candidate : menu.getMenu().slots) if (mine(candidate) == partner) second = candidate;
			} else {
				for (Slot candidate : menu.getMenu().slots) {
					Integer bound = s.binds.get(mine(candidate));
					if (bound != null && bound == at) {
						first = candidate;
						second = slot;
						partner = at;
						break;
					}
				}
			}
			Minecraft mc = Minecraft.getInstance();
			if (partner != null && mc.gameMode != null && mc.player != null) {
				int id = menu.getMenu().containerId;
				if (partner < 9) {
					mc.gameMode.handleContainerInput(id, first.index, partner, ContainerInput.SWAP, mc.player);
					return true;
				}
				// Armor: pick one up, set it on the other, and put what was there back. Only where the armor shows.
				if (second != null && menu.getMenu().getCarried().isEmpty() && !s.locked.contains(mine(first)) && !s.locked.contains(mine(second))) {
					for (Slot each : new Slot[]{first, second, first}) mc.gameMode.handleContainerInput(id, each.index, 0, ContainerInput.PICKUP, mc.player);
					return true;
				}
			}
		}
		if (at >= 0 && s.locked.contains(at)) return true;
		// A number key would pull the locked hotbar slot, or the off hand, out from under you.
		return input == ContainerInput.SWAP && slot != null && s.locked.contains(button);
	}

	/** True stops the drop key while a locked slot is in hand. */
	public static boolean keeps(int hotbarSlot) {
		return instance != null && instance.enabled() && instance.drop.on() && instance.saved.locked.contains(hotbarSlot);
	}

	/** Marks a locked or bound slot as the window draws it. */
	public static void mark(GuiGraphicsExtractor g, Slot slot) {
		if (instance == null || !instance.enabled()) return;
		int at = mine(slot);
		if (at < 0) return;
		int x = slot.x, y = slot.y;
		if (instance.saved.locked.contains(at)) {
			int c = instance.lockColor.argb() | 0xFF000000;
			g.fill(x, y, x + 16, y + 16, c & 0x30FFFFFF);
			// A small padlock in the corner.
			g.fill(x + 11, y + 3, x + 15, y + 7, c);
			g.fill(x + 12, y + 1, x + 14, y + 3, c);
		}
		Integer hotbar = instance.saved.binds.get(at);
		if (hotbar != null || instance.saved.binds.containsValue(at)) {
			int c = instance.bindColor.argb() | 0xFF000000;
			g.fill(x, y + 15, x + 16, y + 16, c);
			g.fill(x, y, x + 1, y + 16, c);
			var font = Minecraft.getInstance().font;
			if (hotbar != null) g.text(font, armor(hotbar) ? PIECES[hotbar - 36].substring(0, 1).toUpperCase(java.util.Locale.ROOT) : String.valueOf(hotbar + 1), x + 2, y + 1, c, true);
		}
	}

	private void load() {
		if (!Files.exists(FILE)) return;
		try {
			Saved read = new Gson().fromJson(Files.readString(FILE), Saved.class);
			if (read != null) saved = read;
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read {}", FILE, e);
		}
	}

	private void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, new Gson().toJson(saved));
		} catch (IOException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't save {}", FILE, e);
		}
	}
}
