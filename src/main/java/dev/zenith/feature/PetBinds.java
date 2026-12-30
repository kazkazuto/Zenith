package dev.zenith.feature;

import com.mojang.blaze3d.platform.InputConstants;
import dev.zenith.Config;
import dev.zenith.core.Items;
import dev.zenith.core.ServerCommand;
import dev.zenith.core.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keys that summon pets: each bind is a key and the place of a pet in /pet, so J can summon the pet in slot 4.
 * Pressing it runs /pet, waits for the menu to settle, clicks that pet (turning pages when it's further on) and
 * closes the menu. A pet already out is left out rather than put away. The binds live in {@code Config.petBinds}:
 * each a key and, as its text, the slot number.
 */
public final class PetBinds {
	/** "Pets", "Pets Menu", or either with its page, "Pets (1/3)". */
	private static final Pattern TITLE = Pattern.compile("^Pets(?: Menu)?(?:\\s*\\((\\d+)\\s*/\\s*(\\d+)\\))?$", Pattern.CASE_INSENSITIVE);
	/** A pet as the menu names it: "[Lvl 100] Ender Dragon". */
	private static final Pattern PET = Pattern.compile("^\\[Lvl \\d+] .+");
	private static final int TIMEOUT_TICKS = 100, SETTLE_TICKS = 3, CLOSE_TICKS = 20;

	private static final Set<Integer> held = new HashSet<>();
	/** The slot asked for (from 1), 0 when idle; the slots on pages already turned past. */
	private static int asked, before, waited, still, sinceClick = -1;
	private static List<String> last = List.of();

	private PetBinds() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(PetBinds::tick);
	}

	/** The slot a bind summons (its text), or 0 when it isn't a number. */
	public static int slot(Config.CommandBind b) {
		try {
			return Math.max(0, Integer.parseInt(b.command.trim()));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null || mc.gameMode == null || mc.getConnection() == null) {
			asked = 0;
			sinceClick = -1;
			held.clear();
			return;
		}
		if (mc.screen == null && mc.getWindow() != null) {
			for (Config.CommandBind b : Config.get().petBinds) {
				if (b.key < 0 || slot(b) <= 0) continue;
				boolean down = dev.zenith.Keys.down(b.key);
				if (down && held.add(b.key) && asked == 0 && sinceClick < 0) open(slot(b));
				else if (!down) held.remove(b.key);
			}
		} else held.clear();
		pick(mc);
	}

	private static void open(int slot) {
		asked = slot;
		before = waited = still = 0;
		last = List.of();
		ServerCommand.send("pet");
	}

	private static void pick(Minecraft mc) {
		AbstractContainerScreen<?> menu = mc.screen instanceof AbstractContainerScreen<?> cs && TITLE.matcher(Text.plain(cs.getTitle()).trim()).matches() ? cs : null;
		if (sinceClick >= 0) {
			// After the click the server may leave the menu open, or open it again refreshed: close what it shows.
			if (++sinceClick > CLOSE_TICKS) sinceClick = -1;
			else if (mc.screen instanceof AbstractContainerScreen<?> cs && cs.getMenu() != mc.player.inventoryMenu && sinceClick > 1) mc.player.closeContainer();
			return;
		}
		if (asked == 0) return;
		if (++waited > TIMEOUT_TICKS) {
			asked = 0;
			say("§cThe pet menu didn't open.");
			return;
		}
		if (menu == null) return;
		List<Slot> slots = new ArrayList<>();
		for (Slot s : menu.getMenu().slots) if (!(s.container instanceof Inventory)) slots.add(s);
		List<String> names = slots.stream().map(s -> Items.name(s.getItem())).toList();
		if (names.stream().allMatch(String::isEmpty)) return; // still arriving
		still = names.equals(last) ? still + 1 : 0;
		last = names;
		if (still < SETTLE_TICKS) return;
		int at = find(names, asked - before), next = next(names), here = count(names);
		if (at < 0 && next >= 0 && here > 0 && !lastPage(Text.plain(menu.getTitle()))) {
			before += here;
			still = waited = 0;
			last = List.of(); // the next page must show new names before it's read
			click(mc, menu, slots.get(next));
			return;
		}
		int slot = asked;
		asked = 0;
		if (at < 0) {
			mc.player.closeContainer();
			say("§cNo pet in slot " + slot + ".");
			return;
		}
		if (summoned(lore(slots.get(at).getItem()))) {
			mc.player.closeContainer();
			say("§7" + names.get(at).replaceFirst("^\\[Lvl \\d+]\\s*", "") + " is already out.");
			return;
		}
		click(mc, menu, slots.get(at));
		sinceClick = 0;
	}

	static int find(List<String> names, int n) {
		for (int i = 0; i < names.size(); i++) if (PET.matcher(names.get(i).trim()).matches() && --n == 0) return i;
		return -1;
	}

	static int count(List<String> names) {
		return (int) names.stream().filter(n -> PET.matcher(n.trim()).matches()).count();
	}

	static int next(List<String> names) {
		for (int i = 0; i < names.size(); i++) {
			String n = names.get(i).trim().toLowerCase(Locale.ROOT);
			if (n.equals("next page") || n.equals("next")) return i;
		}
		return -1;
	}

	static boolean lastPage(String title) {
		Matcher m = TITLE.matcher(title.trim());
		return m.matches() && m.group(1) != null && Integer.parseInt(m.group(1)) >= Integer.parseInt(m.group(2));
	}

	/** Whether a pet with this lore is the one already out, which a click would put away. */
	static boolean summoned(List<String> lore) {
		return lore.stream().map(l -> l.trim().toLowerCase(Locale.ROOT)).anyMatch(l -> l.startsWith("click to deactivate") || l.startsWith("click to despawn"));
	}

	static List<String> lore(ItemStack stack) {
		List<String> out = new ArrayList<>();
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) for (Component c : lore.lines()) out.add(Text.plain(c).trim());
		return out;
	}

	private static void click(Minecraft mc, AbstractContainerScreen<?> menu, Slot slot) {
		ActivePet.clicked(menu, slot);
		mc.gameMode.handleContainerInput(menu.getMenu().containerId, slot.index, 0, ContainerInput.PICKUP, mc.player);
	}

	private static void say(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§5[Zenith] " + text));
	}
}
