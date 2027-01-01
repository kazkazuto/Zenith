package dev.zenith.feature;

import com.mojang.blaze3d.platform.InputConstants;
import dev.zenith.Config;
import dev.zenith.Zenith;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Command keybinds (a key runs a command, or says something) and short commands (/w stands for /warp, say), plus
 * /z and /zenith in any capitals: /Z, /ZENITH and /Zenith all work.
 */
public final class CommandTools {
	private static final Set<Integer> held = new HashSet<>();
	/** Set while an expanded short command is being sent, so it isn't expanded again. */
	private static boolean expanding;

	private CommandTools() {
	}

	public static void init() {
		ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
			String trimmed = command.trim();
			int space = trimmed.indexOf(' ');
			String first = space < 0 ? trimmed : trimmed.substring(0, space);
			String rest = space < 0 ? "" : trimmed.substring(space + 1).trim();

			// /Z and /ZENITH: Minecraft's commands are case sensitive, so other capitals are handled here.
			String lower = first.toLowerCase(Locale.ROOT);
			if ((lower.equals("z") || lower.equals("zenith")) && !first.equals(lower)) {
				Zenith.runMenuCommand(rest);
				return false;
			}

			if (lower.equals("zf") && !first.equals(lower)) {
				Zenith.runMenuCommand("zf");
				return false;
			}

			if (Afk.command(trimmed)) return false;

			// /firesale or /fs typed by hand gets the same safe cursor spot as the automatic one.
			if (lower.equals("firesale") || lower.equals("fs")) FireSale.expectMenu();

			if (expanding || trimmed.startsWith("/")) return true;
			String expanded = expand(trimmed);
			if (expanded.equals(trimmed)) return true;
			run("/" + expanded);
			return false;
		});
	}

	/** Resolve exactly one short command, preserving arguments and avoiding alias loops. */
	public static String expand(String command) {
		String line = clean(command);
		int space = line.indexOf(' ');
		String first = space < 0 ? line : line.substring(0, space);
		for (Config.Alias a : Config.get().aliases) {
			String from = clean(a.from), to = clean(a.to);
			if (from.isEmpty() || to.isEmpty() || !from.equalsIgnoreCase(first)) continue;
			return to + (space < 0 ? "" : " " + line.substring(space + 1).trim());
		}
		return line;
	}

	/** A command as typed in the menu, without its slash or spaces around it. */
	public static String clean(String command) {
		if (command == null) return "";
		String c = command.trim();
		while (c.startsWith("/")) c = c.substring(1);
		return c.trim();
	}

	/** Runs a command ("/warp end") or says a message ("hello"). */
	public static void run(String line) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null || line == null || line.isBlank()) return;
		String l = dev.zenith.core.Manners.outgoing(line.trim());
		if (l.isBlank()) return;
		expanding = true;
		try {
			if (l.startsWith("/")) mc.getConnection().sendCommand(l.substring(1));
			else mc.getConnection().sendChat(l);
		} finally {
			expanding = false;
		}
	}

	/** Each tick with no screen open: runs the command of any bind whose key was just pressed. */
	public static void tick(Minecraft mc) {
		if (mc.screen != null || mc.getWindow() == null || mc.player == null) {
			held.clear();
			return;
		}
		for (Config.CommandBind b : Config.get().commandBinds) {
			if (b.key < 0 || b.command == null || b.command.isBlank()) continue;
			boolean down = dev.zenith.Keys.down(b.key);
			if (down && held.add(b.key)) run(b.command.trim().startsWith("/") ? b.command : "/" + b.command.trim());
			else if (!down) held.remove(b.key);
		}
	}
}
