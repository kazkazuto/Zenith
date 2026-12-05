package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.core.Outbox;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auto W: says W in all chat when the server announces a live booster:
 * "Steve just activated a live booster that gives Magic Find Booster". Works like Auto GG: only the server's own
 * line counts, each kind of booster can be switched off, and there's a random W and your own messages.
 */
public final class AutoW {
	public enum Kind {
		WHALE("Whale"), DUNGEONS("Dungeons"), ADMIN("Admin"), MAGIC_FIND("Magic Find"), COMBAT("Combat XP"), OTHER("Other boosters");

		public final String title;

		Kind(String title) {
			this.title = title;
		}
	}

	/** "[MVP+] Steve just activated a live booster that gives Combat XP Booster!", with or without a rank. */
	static final Pattern BOOSTER = Pattern.compile("^(?:\\[[^\\]]{1,20}] )?(\\w{1,16})(?: [^\\w\\s]{1,3})* just activated an? live booster that gives (?:an? |the )?(.+?)(?: [Bb]ooster)?[!.]?$");
	private static final long COOLDOWN_MS = 5000;
	private static long lastAt;

	private AutoW() {
	}

	public static void init() {
		Chat.listen(line -> read(line.text()));
	}

	/** Which kind of booster the line's words describe. */
	static Kind kind(String what) {
		String s = what.toLowerCase(Locale.ROOT);
		if (s.contains("whale")) return Kind.WHALE;
		if (s.contains("dungeon")) return Kind.DUNGEONS;
		if (s.contains("admin")) return Kind.ADMIN;
		if (s.contains("magic") || s.matches(".*\\bmf\\b.*")) return Kind.MAGIC_FIND;
		if (s.contains("combat") || s.contains("xp")) return Kind.COMBAT;
		return Kind.OTHER;
	}

	static void read(String text) {
		Config c = Config.get();
		if (!c.autoWEnabled || StaffTools.vanished() && !c.vanishAutoW) return;
		Matcher m = BOOSTER.matcher(text.trim());
		if (!m.matches()) return;
		Kind kind = kind(m.group(2));
		if (!c.autoWKinds.contains(kind.name())) return;
		var player = Minecraft.getInstance().player;
		boolean mine = player != null && m.group(1).equalsIgnoreCase(player.getGameProfile().name());
		if (mine && !c.autoWOwn) return;
		long now = Util.getMillis();
		if (now - lastAt < COOLDOWN_MS) return;
		lastAt = now;
		int times = Math.clamp(c.autoWRepeat, 1, 10);
		if (c.autoWRandom && !own().isEmpty() && c.autoWRandomOnce) times = 1;
		for (int i = 0; i < times; i++) Outbox.send("/allchat " + message());
	}

	private static List<String> own() {
		return Config.get().autoWRandomMessages.stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
	}

	static String message() {
		Config c = Config.get();
		if (!c.autoWRandom) return c.autoWMessage.trim().isEmpty() ? "W" : c.autoWMessage.trim();
		var own = own();
		var r = ThreadLocalRandom.current();
		if (!own.isEmpty()) return own.get(r.nextInt(own.size()));
		// "W", "w", "WW!!", "Www!": one to three Ws in random capitals, then up to three "!".
		StringBuilder sb = new StringBuilder();
		int ws = 1 + r.nextInt(3);
		for (int i = 0; i < ws; i++) sb.append(r.nextBoolean() ? 'W' : 'w');
		return sb.append("!".repeat(r.nextInt(4))).toString();
	}
}
