package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.core.Outbox;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Says GG in all chat when the server announces someone's rare drop:
 * "WOW! [MVP+] sharkie_8 found a Warden Heart from the Atoned Horror!".
 * <p>
 * Only the server's own line counts: it has to come from the server rather than a player (player lines always have a
 * "Name:" before what they said, and server lines never start with one), and match the announcement exactly from
 * start to end. Drops found by an [ADMIN], [MANAGER] or [OWNER] are skipped, except your own when Your Own Drops is on. Each announcement is answered once,
 * and never within a few seconds of the last, so nothing can make it spam.
 */
public final class AutoGG {
	/**
	 * "WOW! [MVP+] sharkie_8 found a Warden Heart from the Atoned Horror!", "WOW! PoWDr_ found a Bal Pet mining a
	 * Crying Obsidian!", "WORMHOLE! [DRAGON] PseudoCorp found Void Core!": with a rank or without, and however the line says where the drop came from (or not at all).
	 */
	static final Pattern ANNOUNCEMENT = Pattern.compile("^(?:WOW|WORMHOLE)! (?:\\[([A-Za-z0-9+ ]{1,20})] )?(?:[^\\w\\s\\[]{1,3} )?(\\w{1,16})(?: [^\\w\\s]{1,3})* found (?:an? |the )?(.+?)"
			+ "(?: (?:from|mining|while|by|killing|fishing|digging|breaking|opening|in|at|on) .+?)?!$");
	/** "❄ ADVENT CALENDAR ❄ [DRAGON] KaeferJunior opened a present and found 250 Gems! 🎁" */
	static final Pattern ADVENT = Pattern.compile("^\\S{0,3} ?ADVENT CALENDAR \\S{0,3} ?(?:\\[([A-Za-z0-9+ ]{1,20})] )?(\\w{1,16})(?: [^\\w\\s]{1,3})* opened a present and found (?:an? |the )?(.+?)!(?:\\s*\\S{0,4})?$");
	private static final Set<String> SKIP_RANKS = Set.of("ADMIN", "MANAGER", "OWNER");
	private static final long COOLDOWN_MS = 5000;

	private static long lastAt;
	private static String lastLine = "";

	private AutoGG() {
	}

	public static void init() {
		Chat.listen(line -> read(line.text()));
	}

	static void read(String text) {
		Config c = Config.get();
		if (!c.autoGgEnabled || dev.zenith.api.Ext.quiet("autogg")) return;
		String t = text.trim();
		Matcher m = ANNOUNCEMENT.matcher(t);
		boolean present = false;
		if (!m.matches()) {
			m = ADVENT.matcher(t);
			if (!c.autoGgAdvent || !m.matches() || commonPresent(m.group(3))) return;
			present = true;
		}
		if (never(t)) return;
		String rank = m.group(1) == null ? "" : m.group(1).trim().toUpperCase(Locale.ROOT);
		String who = m.group(2), item = m.group(3);
		var player = Minecraft.getInstance().player;
		boolean mine = player != null && who.equalsIgnoreCase(player.getGameProfile().name());
		// Your own drop: only when Your Own Drops is on, and then whatever your rank. Anyone else's: never a staff rank's.
		boolean staffOk = present ? c.autoGgStaffPresents : c.autoGgStaffDrops;
		if (mine ? !c.autoGgOwn : SKIP_RANKS.contains(rank) && !staffOk) return;
		long now = Util.getMillis();
		if (now - lastAt < COOLDOWN_MS || t.equals(lastLine) && now - lastAt < 60_000) return;
		lastAt = now;
		lastLine = t;

		int times = Math.clamp(c.autoGgRepeat, 1, 10);
		// Your own random messages go once if you've asked for that (a super rare drop's "GG!" still repeats).
		if (!superRare(item) && usesOwnRandom(item) && c.autoGgRandomOnce) times = 1;
		for (int i = 0; i < times; i++) Outbox.sendAuto("/allchat " + messageFor(item));
		// A super rare drop gets fireworks and confetti on your screen.
		// (or for every drop Auto GG answers, presents included, with Celebrate every drop on)
		if (c.dropCelebration && (superRare(item) || c.dropCelebrationAll)) Minecraft.getInstance().execute(dev.zenith.ui.Celebration::start);
	}

	private static final Pattern QUANTITY = Pattern.compile("^([\\d,]+)\\s*x?\\s+(.+)$", Pattern.CASE_INSENSITIVE);

	/** An advent present that isn't rare enough to GG (per the skip toggles). */
	static boolean commonPresent(String found) {
		Config c = Config.get();
		String f = norm(found);
		if (c.autoGgAdventSkipRefined && f.contains("refined")) return true;
		if (!c.autoGgAdventSkipCommon) return false;
		int qty = 1;
		Matcher q = QUANTITY.matcher(f);
		if (q.matches()) {
			qty = (int) Math.max(1, dev.zenith.core.Text.number(q.group(1)));
			f = q.group(2);
		}
		if (f.contains("golden eye") || f.contains("ritual residue") || f.contains("goop") || f.contains("flawless amethyst")) return true;
		if (f.contains("crypt cache")) return qty < 32;
		if (f.contains("frozen frag")) return qty < 24;
		if (f.contains("warden catalyst")) return qty < 16;
		if (f.contains("void frag")) return qty <= 16;
		if (f.equals("bits") || f.equals("bit")) return qty < 10_000;
		if (f.equals("gems") || f.equals("gem")) return qty < 1_000;
		return false;
	}

	/** Lower case with runs of spaces made one, so "[Lvl 100]  Phoenix" still matches "[lvl 100] phoenix". */
	private static String norm(String s) {
		return s.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
	}

	/** Whether the announcement has any of the Never GG words in it (item, player, mob, anything). */
	static boolean never(String line) {
		String l = norm(line);
		for (String entry : Config.get().autoGgNever.split(",")) {
			String e = norm(entry);
			if (!e.isEmpty() && l.contains(e)) return true;
		}
		return false;
	}

	/** Whether a drop is on the super rare list, which always gets exactly "GG!". */
	static boolean superRare(String item) {
		String name = norm(item);
		for (String entry : Config.get().autoGgSuperRare.split(",")) {
			String e = norm(entry);
			if (!e.isEmpty() && name.contains(e)) return true;
		}
		return false;
	}

	/** Your own Random GG messages that aren't blank. */
	private static java.util.List<String> ownRandom() {
		return Config.get().autoGgRandomMessages.stream().map(String::trim).filter(s -> !s.isEmpty()).toList();
	}

	/** Whether this drop's message will come from your own random list. */
	private static boolean usesOwnRandom(String item) {
		Config c = Config.get();
		if (!c.autoGgRandom || ownRandom().isEmpty()) return false;
		String name = item.toLowerCase(Locale.ROOT);
		for (Config.GgRule r : c.autoGgRules) {
			if (r.match == null || r.match.isBlank() || r.message == null || r.message.isBlank()) continue;
			if (name.contains(r.match.trim().toLowerCase(Locale.ROOT))) return false;
		}
		return true;
	}

	/** One of your own random messages, or else "gg" with random capitals and 1 to 5 "!". */
	static String randomGg() {
		var own = ownRandom();
		if (!own.isEmpty()) return own.get(ThreadLocalRandom.current().nextInt(own.size()));
		return generatedGg();
	}

	/** "gg", "Gg", "gG" or "GG" at random, then 1 to 5 "!". */
	static String generatedGg() {
		var r = ThreadLocalRandom.current();
		StringBuilder sb = new StringBuilder();
		for (char ch : new char[]{'g', 'g'}) sb.append(r.nextBoolean() ? Character.toUpperCase(ch) : ch);
		return sb.append("!".repeat(r.nextInt(1, 6))).toString();
	}

	/**
	 * The message for a drop: "GG!" for a super rare one; otherwise the first rule whose text is in the drop's name;
	 * otherwise a random gg when Random GG is on, else the default. Random ones are picked again for each repeat.
	 */
	static String messageFor(String item) {
		Config c = Config.get();
		if (superRare(item)) return "GG!";
		String name = item.toLowerCase(Locale.ROOT);
		for (Config.GgRule r : c.autoGgRules) {
			if (r.match == null || r.match.isBlank() || r.message == null || r.message.isBlank()) continue;
			if (name.contains(r.match.trim().toLowerCase(Locale.ROOT))) return r.message.trim();
		}
		return c.autoGgRandom ? randomGg() : c.autoGgMessage.trim();
	}
}
