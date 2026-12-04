package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.core.Staff;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudEditorScreen;
import dev.zenith.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Staff only. Follows the server's player checks as they're set and cleared in chat:
 * <pre>
 * Steve: Breaking Power: 1, Mining Speed: normal, Frozen: no, By: fcxxv
 * Steve: No checks
 * </pre>
 * Each check running on a player (breaking power, mining speed, frozen) gets a timer on screen, movable in the HUD
 * editor, until the server says it's been lifted; then a line in your chat says how long it lasted, and the timer
 * stays up a few seconds more. Turns, nudges and item swaps play a ding, and so does a timer starting (high) or being lifted (low).
 */
public final class StaffChecks {
	public enum Check {
		BP("BP", "Breaking Power", "BP (breaking power) checked"),
		MS("MS", "Mining Speed", "MS (mining speed) checked"),
		FROZEN("Frozen", "Frozen", "frozen");

		final String tag, name, past;

		Check(String tag, String name, String past) {
			this.tag = tag;
			this.name = name;
			this.past = past;
		}
	}

	/** "Steve: Breaking Power: 1, Mining Speed: normal, Frozen: no, By: fcxxv" */
	static final Pattern STATE = Pattern.compile(
			"^(\\w{1,16}): Breaking Power: ([^,]+), Mining Speed: ([^,]+), Frozen: (yes|no), By: (\\w{1,16})$", Pattern.CASE_INSENSITIVE);
	/** "Steve: No checks" */
	static final Pattern CLEARED = Pattern.compile("^(\\w{1,16}): No checks\\.?$", Pattern.CASE_INSENSITIVE);
	/** The staff tool's button: "Cleared all checks on Steve." */
	static final Pattern TOOL_CLEARED = Pattern.compile("^Cleared all checks on (\\w{1,16})\\.?$", Pattern.CASE_INSENSITIVE);
	/** The staff tool's repeated nudge: "Nudging Steve 3 times over 3 seconds." */
	static final Pattern NUDGING = Pattern.compile("^Nudging (\\w{1,16}) \\d+ times? over \\d+ seconds?\\.?$", Pattern.CASE_INSENSITIVE);
	static final Pattern TURNED_180 = Pattern.compile("^Turned (\\w{1,16}) by [\\d.]+°\\. They didn't move\\.?$");
	static final Pattern TURNED = Pattern.compile("^Turned (\\w{1,16}) around\\.?$");
	static final Pattern NUDGED = Pattern.compile("^Nudged (\\w{1,16})\\.?$");
	static final Pattern SWAPPED = Pattern.compile("^Swapped (\\w{1,16})'s held item with slot \\d+\\.?$");

	/** One check running on a player: since when, the value set, and who set it; ended at, once lifted. */
	private static final class Running {
		final long since;
		final String value, by;
		long endedAt = -1;

		Running(long since, String value, String by) {
			this.since = since;
			this.value = value;
			this.by = by;
		}
	}

	/** Per player (by lower-case name, in the order they were checked), each check running on them. */
	private static final Map<String, Map<Check, Running>> ACTIVE = new LinkedHashMap<>();
	private static final Map<String, String> NAMES = new LinkedHashMap<>();

	private StaffChecks() {
	}

	public static void init() {
		Chat.listen(line -> read(line.text().trim()));
		Hud.register(new Timers());
	}

	static void read(String t) {
		if (!Staff.is()) return;
		Config c = Config.get();
		Matcher m;
		if ((m = STATE.matcher(t)).matches()) {
			String player = m.group(1), by = m.group(5);
			int changed = set(player, Check.BP, !m.group(2).trim().equalsIgnoreCase("normal"), m.group(2).trim(), by)
					| set(player, Check.MS, !m.group(3).trim().equalsIgnoreCase("normal"), m.group(3).trim(), by)
					| set(player, Check.FROZEN, m.group(4).equalsIgnoreCase("yes"), "yes", by);
			timerDing(changed);
			return;
		}
		if ((m = TOOL_CLEARED.matcher(t)).matches()) {
			// Clearing with the tool lifts every timer on the player and always dings, even when none was being timed.
			int changed = 0;
			for (Check k : Check.values()) changed |= set(m.group(1), k, false, "", "");
			if (changed == 0 && c.dingCheckEnd) ding(1.0f);
			else timerDing(changed);
			return;
		}
		if (c.dingNudge && NUDGING.matcher(t).matches()) {
			ding(1.6f);
			return;
		}
		if ((m = CLEARED.matcher(t)).matches()) {
			String player = m.group(1);
			int changed = 0;
			for (Check k : Check.values()) changed |= set(player, k, false, "", "");
			timerDing(changed);
			return;
		}
		if (c.dingTurn180 && TURNED_180.matcher(t).matches() || c.dingTurnAround && TURNED.matcher(t).matches()
				|| c.dingNudge && NUDGED.matcher(t).matches() || c.dingSwap && SWAPPED.matcher(t).matches()) {
			ding(1.6f);
		}
	}

	private static boolean tracked(Check k) {
		Config c = Config.get();
		return switch (k) {
			case BP -> c.checkBp;
			case MS -> c.checkMs;
			case FROZEN -> c.checkFrozen;
		};
	}

	private static final int STARTED = 1, ENDED = 2;

	/** One ding per line, however many timers it starts or ends: higher when one starts, lower when one is lifted. */
	private static void timerDing(int changed) {
		Config c = Config.get();
		if ((changed & STARTED) != 0 && c.dingCheckStart) ding(1.6f);
		else if ((changed & ENDED) != 0 && c.dingCheckEnd) ding(1.0f);
	}

	/** Starts or ends one check on a player, as the latest line says; returns STARTED, ENDED or 0. */
	private static int set(String player, Check k, boolean on, String value, String by) {
		String key = player.toLowerCase(Locale.ROOT);
		Map<Check, Running> checks = ACTIVE.computeIfAbsent(key, x -> new EnumMap<>(Check.class));
		NAMES.put(key, player);
		Running r = checks.get(k);
		long now = Util.getMillis();
		boolean running = r != null && r.endedAt < 0;
		int result = 0;
		if (on && !running && tracked(k)) {
			checks.put(k, new Running(now, value, by));
			result = STARTED;
		} else if (!on && running) {
			r.endedAt = now;
			if (Config.get().checkEndMessage) say(player + " was " + k.past + " for " + length(now - r.since));
			result = ENDED;
		}
		if (checks.isEmpty()) {
			ACTIVE.remove(key);
			NAMES.remove(key);
		}
		return result;
	}

	/** "42 seconds", "1 minute 5 seconds", "1 hour 2 minutes". */
	static String length(long millis) {
		long s = Math.max(0, Math.round(millis / 1000.0));
		long h = s / 3600, m = s / 60 % 60, sec = s % 60;
		List<String> parts = new ArrayList<>();
		if (h > 0) parts.add(h + (h == 1 ? " hour" : " hours"));
		if (m > 0) parts.add(m + (m == 1 ? " minute" : " minutes"));
		if (sec > 0 && h == 0 || parts.isEmpty()) parts.add(sec + (sec == 1 ? " second" : " seconds"));
		return String.join(" ", parts);
	}

	private static void say(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§5[Zenith] §7" + text));
	}

	private static void ding(float pitch) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.playSound(SoundEvents.NOTE_BLOCK_BELL.value(), 1f, pitch);
	}

	/** Rows to show now: running checks, and lifted ones for a few seconds after. Forgets older ones. */
	private static List<String[]> rows(boolean sample) {
		List<String[]> out = new ArrayList<>();
		if (sample) {
			out.add(new String[]{"sharkie_8", "BP 1", "2:14", "fcxxv", ""});
			out.add(new String[]{"Steve", "Frozen", "0:37", "dragsim", "done"});
			return out;
		}
		long now = Util.getMillis(), linger = Config.get().checkLinger * 1000L;
		ACTIVE.entrySet().removeIf(e -> {
			e.getValue().values().removeIf(r -> r.endedAt >= 0 && now - r.endedAt > linger);
			return e.getValue().isEmpty();
		});
		for (var e : ACTIVE.entrySet()) {
			String name = NAMES.getOrDefault(e.getKey(), e.getKey());
			for (var c : e.getValue().entrySet()) {
				Running r = c.getValue();
				Check k = c.getKey();
				String what = k == Check.FROZEN ? "Frozen" : k.tag + " " + r.value;
				long until = r.endedAt >= 0 ? r.endedAt : now;
				out.add(new String[]{name, what, clock(until - r.since), r.by, r.endedAt >= 0 ? "done" : ""});
			}
		}
		return out;
	}

	private static String clock(long millis) {
		long s = millis / 1000;
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}

	/** The timers, movable in the HUD editor; only staff see them. */
	private static final class Timers implements Hud.Element {
		@Override
		public String id() {
			return "checks";
		}

		@Override
		public String name() {
			return "Check timers";
		}

		@Override
		public float defaultX() {
			return 0.74f;
		}

		@Override
		public float defaultY() {
			return 0.30f;
		}

		@Override
		public boolean available() {
			return Staff.is();
		}

		private boolean shows(boolean sample) {
			if (!Staff.is()) return false;
			if (sample) return true;
			Minecraft mc = Minecraft.getInstance();
			return !mc.options.hideGui && !(mc.screen instanceof HudEditorScreen);
		}

		@Override
		public int[] size(boolean sample) {
			if (!shows(sample)) return null;
			List<String[]> rows = rows(sample);
			if (rows.isEmpty()) return null;
			Font font = Minecraft.getInstance().font;
			int w = font.width("CHECKS") + 16;
			for (String[] r : rows) w = Math.max(w, font.width(r[0] + "  " + r[1] + "  " + r[2]) + 22);
			return new int[]{w, 16 + rows.size() * 12};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			int[] s = size(sample);
			if (s == null) return;
			Font font = Minecraft.getInstance().font;
			Draw.round(g, x, y, s[0], s[1], 6, 0xD9111319);
			Draw.text(g, font, "CHECKS", x + 7, y + 4, Theme.FAINT);
			int ry = y + 15;
			for (String[] r : rows(sample)) {
				boolean done = !r[4].isEmpty();
				int dot = r[1].startsWith("Frozen") ? 0xFF5BD3FF : r[1].startsWith("MS") ? 0xFFFFC53D : 0xFFF87171;
				Draw.circle(g, x + 9, ry + 4, 2, done ? Theme.FAINT : dot);
				Draw.text(g, font, r[0], x + 15, ry, done ? Theme.MUTED : Theme.TEXT);
				Draw.text(g, font, r[1], x + 19 + font.width(r[0]), ry, done ? Theme.FAINT : dot);
				Draw.textRight(g, font, r[2], x + s[0] - 7, ry, done ? Theme.FAINT : Theme.TEXT);
				ry += 12;
			}
		}
	}
}
