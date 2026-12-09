package dev.zenith.staff;

import com.mojang.brigadier.CommandDispatcher;
import dev.zenith.Zenith;
import dev.zenith.core.CommandFix;
import dev.zenith.core.Staff;
import dev.zenith.core.Text;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the commands off the server's staff commands menu (/staffcommands, then the "All Commands" paper and its pages):
 * each item's name is a command, its lore what it does. Every command read is remembered for this server, so it
 * autocompletes and isn't shown red in any lobby, even one that doesn't list it.
 * <p>
 * Open the menu yourself and Zenith reads each page you look at. {@code /scancommands} does all of it: it opens the menu,
 * presses All Commands, turns every page and closes it. What each page held is written to
 * {@code config/zenith/staff-menu-dump.txt}, so a menu Zenith misreads can be checked.
 */
public final class StaffCommandsMenu {
	/** A command written on an item: "/ban <player> <time> [reason]" or "ban". */
	private static final Pattern COMMAND = Pattern.compile("^/?([A-Za-z][A-Za-z0-9_:-]{0,30})((?:\\s+(?:[<\\[][^>\\]]{1,30}[>\\]]|[A-Za-z0-9_-]{1,20}))*)\\s*$");
	/** "Usage: /ban <player> ..." in an item's lore. */
	private static final Pattern USAGE = Pattern.compile("(?i)(?:usage:?\\s*)?(/[a-z][a-z0-9_:-]{0,30}(?:\\s+(?:[<\\[][^>\\]]{1,30}[>\\]]|[a-z0-9_-]{1,20}))*)");
	/** Items that run the menu itself, not a command. */
	private static final Pattern NAVIGATION = Pattern.compile("(?i).*\\b(next|previous|prev|back|close|exit|page|menu|filter|search|sort|info|information|all commands|staff commands)\\b.*");
	private static final Set<String> SEEN = new HashSet<>();

	private static boolean scanning;
	private static int scanTicks, cooldown, clicks, found;
	private static boolean openedMenu, pressedAll;
	private static String lastPage = "";
	private static int ticks;

	private StaffCommandsMenu() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (scanning) scan(mc);
			if (++ticks % 10 != 0 || !Staff.is() || !(mc.screen instanceof AbstractContainerScreen<?> s)) return;
			if (!isCommandMenu(s)) return;
			int learned = learnPage(s);
			if (learned > 0) Toasts.show("§dLearned " + learned + " staff command" + (learned == 1 ? "" : "s"), 0xFFE879F9);
		});
	}

	/** /scancommands: opens the menu and reads every page by itself. */
	public static void register(CommandDispatcher<FabricClientCommandSource> d) {
		d.register(ClientCommands.literal("scancommands").executes(c -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return 0;
			scanning = true;
			scanTicks = 0;
			cooldown = 0;
			clicks = 0;
			found = 0;
			openedMenu = false;
			pressedAll = false;
			lastPage = "";
			mc.player.connection.sendCommand("staffcommands");
			Toasts.show("§dScanning the staff commands menu…", 0xFFE879F9);
			return 1;
		}));
	}

	private static boolean isCommandMenu(AbstractContainerScreen<?> s) {
		return Text.plain(s.getTitle()).toLowerCase(Locale.ROOT).contains("command");
	}

	private static void finish(Minecraft mc, String why) {
		scanning = false;
		if (mc.screen instanceof AbstractContainerScreen<?> && mc.player != null) mc.player.closeContainer();
		Toasts.show("§dStaff commands: " + why + " §7(" + CommandFix.count() + " remembered)", 0xFFE879F9);
	}

	private static void scan(Minecraft mc) {
		if (!Staff.is() || mc.player == null || mc.gameMode == null) {
			scanning = false;
			return;
		}
		if (++scanTicks > 600 || clicks > 14) {
			finish(mc, "stopped");
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (!(mc.screen instanceof AbstractContainerScreen<?> s)) {
			if (openedMenu && scanTicks > 20) finish(mc, "the menu closed");
			else if (!openedMenu && scanTicks > 100) {
				scanning = false;
				Toasts.show("§cThe staff commands menu never opened", 0xFFF87171);
			}
			return;
		}
		if (!isCommandMenu(s)) return;
		openedMenu = true;
		found += learnPage(s);
		int container = Math.max(0, s.getMenu().slots.size() - 36);
		StringBuilder page = new StringBuilder();
		Slot all = null, next = null;
		for (int i = 0; i < container; i++) {
			Slot slot = s.getMenu().slots.get(i);
			if (slot.getItem().isEmpty()) continue;
			String name = Text.plain(slot.getItem().getHoverName()).trim().toLowerCase(Locale.ROOT);
			page.append(name).append('|');
			if (all == null && name.contains("all commands")) all = slot;
			if (next == null && name.contains("next")) next = slot;
		}
		Slot press = !pressedAll && all != null ? all : next;
		if (press == null || page.toString().equals(lastPage)) {
			finish(mc, found + " new");
			return;
		}
		if (press == all) pressedAll = true;
		lastPage = page.toString();
		clicks++;
		cooldown = 12;
		mc.gameMode.handleContainerInput(s.getMenu().containerId, press.index, 0, ContainerInput.PICKUP, mc.player);
	}

	/** Remembers each command on the open page; how many were new. */
	private static int learnPage(AbstractContainerScreen<?> s) {
		int learned = 0;
		int container = Math.max(0, s.getMenu().slots.size() - 36);
		StringBuilder dump = new StringBuilder();
		for (int i = 0; i < container; i++) {
			Slot slot = s.getMenu().slots.get(i);
			ItemStack st = slot.getItem();
			if (st.isEmpty()) continue;
			String cmd = command(st);
			dump.append(i).append(" | ").append(BuiltInRegistries.ITEM.getKey(st.getItem()).getPath()).append(" | ")
					.append(Text.plain(st.getHoverName())).append(" | ").append(cmd == null ? "-" : "-> " + cmd).append('\n');
			if (cmd == null || !SEEN.add(cmd)) continue;
			CommandFix.fromMenu(cmd);
			learned++;
		}
		if (dump.length() > 0) dump(Text.plain(s.getTitle()), dump.toString());
		return learned;
	}

	private static String lastDump = "";

	/** What a page held, for checking later (only when it changed). */
	private static void dump(String title, String body) {
		if (body.equals(lastDump)) return;
		lastDump = body;
		try {
			Path f = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("staff-menu-dump.txt");
			Files.createDirectories(f.getParent());
			Files.writeString(f, "== " + title + "\n" + body, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (Exception e) {
			Zenith.LOG.debug("Couldn't write the menu dump", e);
		}
	}

	/** The command an item stands for, or null when it isn't one (arrows, close, info). */
	static String command(ItemStack st) {
		ItemLore lore = st.get(DataComponents.LORE);
		if (lore != null) for (var line : lore.lines()) {
			String plain = Text.plain(line).trim();
			Matcher u = USAGE.matcher(plain);
			if (u.find() && plain.toLowerCase(Locale.ROOT).contains("usage")) return u.group(1);
		}
		String name = Text.plain(st.getHoverName()).trim().replaceAll("\\s+", " ");
		if (name.isEmpty() || NAVIGATION.matcher(name).matches()) return null;
		String item = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
		if (item.contains("glass_pane") || item.contains("barrier") || item.equals("arrow")) return null;
		Matcher m = COMMAND.matcher(name);
		return m.matches() ? name : null;
	}
}
