package dev.zenith.staff;

import dev.zenith.core.CommandFix;
import dev.zenith.core.Staff;
import dev.zenith.core.Text;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the commands off the server's staff commands menu (/staffcommands, then the paper): each item's name is a
 * command, its lore what it does. Every command read is remembered for this server, so it autocompletes and isn't
 * shown red in any lobby, even one that doesn't list it.
 */
public final class StaffCommandsMenu {
	/** A command written on an item: "/ban <player> <time> [reason]" or "ban". */
	private static final Pattern COMMAND = Pattern.compile("^/?([a-z][a-z0-9_:-]{0,30})((?:\\s+(?:[<\\[][^>\\]]{1,30}[>\\]]|[a-z0-9_-]{1,20}))*)\\s*$");
	/** "Usage: /ban <player> ..." in an item's lore. */
	private static final Pattern USAGE = Pattern.compile("(?i)(?:usage:?\\s*)?(/[a-z][a-z0-9_:-]{0,30}(?:\\s+(?:[<\\[][^>\\]]{1,30}[>\\]]|[a-z0-9_-]{1,20}))*)");
	private static final Set<String> SEEN = new HashSet<>();
	private static int ticks;

	private StaffCommandsMenu() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks % 10 != 0 || !Staff.is() || !(mc.screen instanceof AbstractContainerScreen<?> s)) return;
			String title = Text.plain(s.getTitle()).toLowerCase(Locale.ROOT);
			if (!title.contains("staff command")) return;
			int learned = 0;
			int container = s.getMenu().slots.size() - 36;
			for (int i = 0; i < Math.max(0, container); i++) {
				Slot slot = s.getMenu().slots.get(i);
				ItemStack st = slot.getItem();
				if (st.isEmpty()) continue;
				String cmd = command(st);
				if (cmd == null || !SEEN.add(cmd)) continue;
				CommandFix.fromMenu(cmd);
				learned++;
			}
			if (learned > 0) Toasts.show("§dLearned " + learned + " staff command" + (learned == 1 ? "" : "s"), 0xFFE879F9);
		});
	}

	/** The command an item stands for, or null when it isn't one (arrows, close, info). */
	static String command(ItemStack st) {
		ItemLore lore = st.get(DataComponents.LORE);
		if (lore != null) for (var line : lore.lines()) {
			Matcher u = USAGE.matcher(Text.plain(line).trim());
			if (u.find() && Text.plain(line).toLowerCase(Locale.ROOT).contains("usage")) return u.group(1);
		}
		String name = Text.plain(st.getHoverName()).trim();
		if (name.startsWith("/")) {
			Matcher m = COMMAND.matcher(name.toLowerCase(Locale.ROOT).replaceAll("\\s+", " "));
			return m.matches() ? name : null;
		}
		// A lower-case single word, like "checkalts", is a command; "Next Page" or "Close" isn't.
		if (name.matches("[a-z][a-z0-9_:-]{1,30}( [<\\[].*)?")) return name;
		return null;
	}
}
