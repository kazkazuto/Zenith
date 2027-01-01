package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Starting a slayer quest while another is active: cancels the old one and starts your pick. Only ever after you pick a
 * quest yourself, from a menu or by command, and the server says you already have one, or only warps you.
 */
public final class AutoSlayerSwap extends Feature {
	/** How long the server has to answer your pick, how long after a warp to carry on, and how long to take the cancel. */
	private static final long ANSWER_MS = 4_000, WARP_MS = 3_000, CANCEL_MS = 2_000;
	private static final Pattern COMMAND = Pattern.compile("^slayer(?: [a-z]+)? [1-9]$");
	private static final Pattern TIER = Pattern.compile("\\b(IV|V|I{1,3}|[1-5])$");
	/** "You already have an active quest!" from the menu, "... active slayer quest!" for a command. */
	private static final Pattern ACTIVE = Pattern.compile("already have an active (?:slayer )?quest");

	/** Your pick: the command that starts it (null when unknown), and the menu button (null for a typed command). */
	private String command, quest;
	private int slot, tier;
	private long pickedAt, cancelAt, againAt;
	/** Ours, not yours: it isn't a new pick. */
	private boolean sending;

	public AutoSlayerSwap() {
		super("slayerSwap", "Auto Slayer Quest Swap", "Pick a slayer quest while another is active and Zenith cancels the old one and starts your pick.", Category.COMBAT, false);
	}

	@Override
	public void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu)) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
				Slot hovered = ((ContainerScreenAccess) menu).zenith$hoveredSlot();
				if (enabled() && hovered != null && quest(hovered.getItem())) {
					quest = Items.name(hovered.getItem());
					slot = hovered.index;
					tier = tierOf(quest);
					command = commandFor(Text.plain(menu.getTitle()), quest);
					picked();
				}
				return true;
			});
		});
		ClientSendMessageEvents.COMMAND.register(sent -> {
			String typed = sent.strip().toLowerCase(Locale.ROOT);
			if (!enabled() || sending || !COMMAND.matcher(typed).matches()) return;
			command = typed;
			quest = null;
			tier = typed.charAt(typed.length() - 1) - '0';
			picked();
		});
		Chat.listen(l -> {
			String line = l.text().strip();
			if (!enabled() || Chat.fromPlayer(line)) return;
			long now = System.currentTimeMillis();
			String lower = line.toLowerCase(Locale.ROOT);
			boolean waiting = pickedAt != 0 && now - pickedAt < ANSWER_MS;
			if (lower.contains("slayer quest started")) {
				// It took: nothing to do.
				pickedAt = cancelAt = againAt = 0;
			} else if (againAt != 0 && lower.contains("cancelled")) againAt = now + 250;
			else if (waiting && ACTIVE.matcher(lower).find()) cancel();
			else if (waiting && (lower.startsWith("travelling to the crypts") || lower.startsWith("travelling to the end") || lower.startsWith("travelling to the ruins"))) {
				// Where you were sent says which slayer it was, whatever the button was called.
				if (command == null && tier > 0) command = (lower.contains("crypts") ? "slayer " : lower.contains("ruins") ? "slayer wolf " : "slayer enderman ") + tier;
				// Warped to where the slayer is, without the quest starting: the old one is still in the way.
				pickedAt = 0;
				quest = null;
				cancelAt = now + WARP_MS;
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			long now = System.currentTimeMillis();
			if (cancelAt != 0 && now >= cancelAt) cancel();
			if (againAt != 0 && now >= againAt) {
				againAt = 0;
				again(mc);
			}
		});
	}

	private void picked() {
		pickedAt = System.currentTimeMillis();
		cancelAt = againAt = 0;
	}

	/** Once for each pick of yours, so it can never go round. */
	private void cancel() {
		pickedAt = cancelAt = 0;
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null) return;
		againAt = System.currentTimeMillis() + CANCEL_MS;
		send(mc, "slayer cancel");
	}

	private void send(Minecraft mc, String what) {
		sending = true;
		mc.getConnection().sendCommand(what);
		sending = false;
	}

	/** The tier a button names at its end, or 0. */
	static int tierOf(String button) {
		Matcher m = TIER.matcher(button.strip());
		if (!m.find()) return 0;
		return switch (m.group(1)) {
			case "I", "1" -> 1;
			case "II", "2" -> 2;
			case "III", "3" -> 3;
			case "IV", "4" -> 4;
			default -> 5;
		};
	}

	/** The command that starts what a menu button does, for the slayers that have one. */
	static String commandFor(String title, String button) {
		int tier = button.strip().endsWith("Fenrir") ? 5 : tierOf(button);
		if (tier == 0) return null;
		String which = (title + " " + button).toLowerCase(Locale.ROOT);
		if (which.contains("revenant") || which.contains("atoned") || which.contains("zombie")) return "slayer " + tier;
		if (which.contains("voidgloom") || which.contains("enderman")) return "slayer enderman " + tier;
		if (which.contains("sven") || which.contains("fenrir") || which.contains("wolf")) return "slayer wolf " + (which.contains("fenrir") ? 5 : tier);
		return null;
	}

	/** A button that starts a quest says so. */
	private static boolean quest(ItemStack stack) {
		var lore = stack.get(DataComponents.LORE);
		if (lore == null) return false;
		for (Component line : lore.lines()) if (Text.plain(line).contains("Click to slay!")) return true;
		return false;
	}

	private void again(Minecraft mc) {
		String wanted = quest, typed = command;
		quest = command = null;
		if (!enabled() || mc.player == null || mc.gameMode == null || mc.getConnection() == null) return;
		if (wanted != null && mc.screen instanceof AbstractContainerScreen<?> menu && slot < menu.getMenu().slots.size() && menu.getMenu().getCarried().isEmpty()) {
			ItemStack now = menu.getMenu().getSlot(slot).getItem();
			if (quest(now) && Items.name(now).equals(wanted)) {
				mc.gameMode.handleContainerInput(menu.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
				menu.getMenu().setCarried(ItemStack.EMPTY);
				return;
			}
		}
		if (typed != null) send(mc, typed);
		else mc.gui.getChat().addClientSystemMessage(Component.literal("§d[Zenith] §7Your old quest is cancelled. Open the slayer menu to start the new one."));
	}
}
