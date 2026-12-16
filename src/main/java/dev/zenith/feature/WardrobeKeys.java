package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * In the Wardrobe, your hotbar number keys press the slot of that number instead of moving items. The server refuses
 * a swap in the first second after the menu opens, so a pick made sooner waits and is sent the moment it's allowed.
 */
public final class WardrobeKeys extends Feature {
	private static final Pattern SLOT = Pattern.compile("^Slot (\\d+) ·.*");
	/** A little past the server's second, which began before the menu reached you. */
	private static final long OPEN_DELAY = 1_050;

	private final BoolSetting keys = add(new BoolSetting("keys", "Number keys pick slots", "Press 1 to 9 for wardrobe slot 1 to 9. Items are never moved by the key.", true));
	private final BoolSetting wait = add(new BoolSetting("queue", "Queue early picks", "A slot picked in the first second is sent as soon as the server allows it.", true));

	private long openedAt;
	/** The slot waiting to be pressed, or -1. */
	private int queued = -1;

	public WardrobeKeys() {
		super("wardrobeKeys", "Wardrobe Keys", "Number keys pick wardrobe slots, and early picks wait out the opening delay.", Category.INVENTORY, true);
	}

	@Override
	public void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu) || !Text.plain(screen.getTitle()).trim().startsWith("Wardrobe")) return;
			// Resizing the window sets the screen up again: the server's second doesn't start over.
			if (openedContainer != menu.getMenu().containerId) {
				openedContainer = menu.getMenu().containerId;
				openedAt = System.currentTimeMillis();
				queued = -1;
			}
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!enabled() || !keys.on()) return true;
				for (int i = 0; i < 9; i++) {
					if (!mc.options.keyHotbarSlots[i].matches(event)) continue;
					int slot = slotOf(menu, i + 1);
					if (slot >= 0) pick(menu, slot);
					return false;
				}
				return true;
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
				Slot hovered = ((ContainerScreenAccess) menu).zenith$hoveredSlot();
				if (!enabled() || !wait.on() || click.button() != 0 || hovered == null || !early()
						|| !SLOT.matcher(Items.name(hovered.getItem()).strip()).matches()) return true;
				queued = hovered.index;
				return false;
			});
			ScreenEvents.afterTick(screen).register(s -> {
				if (queued < 0 || early()) return;
				int slot = queued;
				queued = -1;
				press(menu, slot);
			});
		});
	}

	private int openedContainer = -1;

	private boolean early() {
		return System.currentTimeMillis() - openedAt < OPEN_DELAY;
	}

	private void pick(AbstractContainerScreen<?> menu, int slot) {
		if (wait.on() && early()) queued = slot;
		else press(menu, slot);
	}

	/** The menu slot whose button is for this wardrobe slot, or -1. */
	private static int slotOf(AbstractContainerScreen<?> menu, int number) {
		for (Slot slot : menu.getMenu().slots) {
			Matcher m = SLOT.matcher(Items.name(slot.getItem()).strip());
			if (m.matches() && Integer.parseInt(m.group(1)) == number) return slot.index;
		}
		return -1;
	}

	private static void press(AbstractContainerScreen<?> menu, int slot) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gameMode == null || mc.screen != menu || !menu.getMenu().getCarried().isEmpty()) return;
		mc.gameMode.handleContainerInput(menu.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
		menu.getMenu().setCarried(net.minecraft.world.item.ItemStack.EMPTY);
	}
}
