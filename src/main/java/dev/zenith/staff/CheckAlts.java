package dev.zenith.staff;

import dev.zenith.Config;
import dev.zenith.core.Staff;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The server's {@code /checkalts}, read into a menu: "Scanned 7872 players (141 online). 64 matching groups. Page 1/8",
 * then groups of linked accounts, each a "» Banned account linked Banned IP" header with its names on the next line,
 * each name coloured by its state (§a online, §7 offline, §c banned), and "Next: /checkalts 2" at the end.
 */
public final class CheckAlts {
	public enum State {ONLINE, OFFLINE, BANNED}

	public record Account(String name, State state) {
	}

	/** One group: why it's listed (the header, "Banned account linked Banned IP") and its accounts in order. */
	public record Group(String why, List<Account> accounts) {
		public boolean bannedAccount() {
			return why.toLowerCase(Locale.ROOT).contains("banned account");
		}

		public boolean bannedIp() {
			return why.toLowerCase(Locale.ROOT).contains("banned ip");
		}
	}

	/** One page of the answer. */
	public record Page(int page, int pages, int scanned, int online, int groups, List<Group> list) {
	}

	private static final Pattern HEADER = Pattern.compile("^»\\s*(.+?)(?:\\s*\\(x\\d+\\))?$");
	private static final Pattern NAMES = Pattern.compile("^\\w{1,16}(?:\\s*,\\s*\\w{1,16})*$");
	private static final Pattern NEXT = Pattern.compile("^Next:\\s*/checkalts\\s+(\\d+)\\s*$");
	private static final Pattern SUMMARY = Pattern.compile("^Scanned\\s+(\\d+)\\s+players\\s*\\((\\d+)\\s+online\\)\\.?\\s*(\\d+)\\s+matching groups?\\.?\\s*Page\\s+(\\d+)/(\\d+)\\.?$");
	private static final Pattern CODE_OR_NAME = Pattern.compile("§(#[0-9a-fA-F]{6}|[0-9a-fk-orA-FK-OR])|(\\w{1,16})");
	/** True while Zenith asks for a page itself, so its own command isn't caught. */
	private static boolean asking;

	private CheckAlts() {
	}

	public static void init() {
		ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
			if (asking || !Staff.is() || !Config.get().staffCheckAltsMenu) return true;
			Matcher m = Pattern.compile("(?i)^checkalts(?:\\s+(\\d+))?\\s*$").matcher(command.trim());
			if (!m.matches()) return true;
			int page = m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> mc.setScreen(new CheckAltsScreen(page)));
			return false;
		});
	}

	/** Whether a line belongs to a checkalts answer. */
	public static boolean looksLike(String text) {
		String t = Colours.plain(text).trim();
		return t.startsWith("Scanning all known players") || t.startsWith("Scanned ") || HEADER.matcher(t).matches() || NAMES.matcher(t).matches()
				|| NEXT.matcher(t).matches() || t.startsWith("Shared IPs show");
	}

	/** Asks the server for a page, out of chat; {@code done} gets it (null when the server didn't answer). */
	public static void ask(int page, Consumer<Page> done) {
		asking = true;
		try {
			Reply.askColoured("checkalts" + (page > 1 ? " " + page : ""), "\0", true, CheckAlts::looksLike, lines -> done.accept(lines.isEmpty() ? null : parse(lines, page)));
		} finally {
			asking = false;
		}
	}

	public static Page parse(List<String> lines, int asked) {
		int page = asked, pages = 0, scanned = 0, online = 0, groups = 0;
		List<Group> list = new ArrayList<>();
		String header = null;
		for (String raw : lines) {
			for (String part : raw.split("\\R")) {
				String line = Colours.plain(part).trim();
				Matcher s = SUMMARY.matcher(line);
				if (s.matches()) {
					scanned = Integer.parseInt(s.group(1));
					online = Integer.parseInt(s.group(2));
					groups = Integer.parseInt(s.group(3));
					page = Integer.parseInt(s.group(4));
					pages = Integer.parseInt(s.group(5));
					continue;
				}
				Matcher n = NEXT.matcher(line);
				if (n.matches()) {
					pages = Math.max(pages, Integer.parseInt(n.group(1)));
					continue;
				}
				Matcher h = HEADER.matcher(line);
				if (h.matches()) {
					header = h.group(1);
					continue;
				}
				if (header != null && NAMES.matcher(line).matches()) {
					list.add(new Group(header, accounts(part)));
					header = null;
				}
			}
		}
		return new Page(page, Math.max(pages, page), scanned, online, groups, List.copyOf(list));
	}

	/** Each name on a group's line, with its state from the colour in front of it. */
	private static List<Account> accounts(String line) {
		List<Account> out = new ArrayList<>();
		String colour = "";
		Matcher m = CODE_OR_NAME.matcher(line);
		while (m.find()) {
			String code = m.group(1);
			if (code == null) {
				out.add(new Account(m.group(2), state(colour)));
				continue;
			}
			code = code.toLowerCase(Locale.ROOT);
			if (code.startsWith("#") || code.charAt(0) <= 'f' && !"klmno".contains(code)) colour = code;
			else if (code.equals("r")) colour = "";
		}
		return out;
	}

	private static State state(String colour) {
		if (colour.equals("a") || colour.equals("2")) return State.ONLINE;
		if (colour.equals("c") || colour.equals("4")) return State.BANNED;
		if (colour.startsWith("#")) {
			int rgb = Integer.parseInt(colour.substring(1), 16);
			int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
			if (r >= 0xAA && g < 0x70 && b < 0x70) return State.BANNED;
			if (g >= 0xAA && r < 0x90 && b < 0x90) return State.ONLINE;
		}
		return State.OFFLINE;
	}

	public static boolean excluded(String name) {
		for (String n : Config.get().staffAltExcluded) if (n.equalsIgnoreCase(name)) return true;
		return false;
	}

	public static void toggleExcluded(String name) {
		Config c = Config.get();
		if (!c.staffAltExcluded.removeIf(n -> n.equalsIgnoreCase(name))) c.staffAltExcluded.add(name);
		Config.save();
	}
}
