package dev.zenith.feature.mining;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The selected mining ability is shared across tools. Effect time and reuse time are distinct. */
final class DrillAbility {
	private static final long DEFAULT_COOLDOWN = 108_000;
	private static final Set<String> MINING = Set.of("void infusion", "mining speed boost", "pickobulus",
			"maniac miner", "gemstone infusion", "vein seeker");
	private static final String TIME = "(?:(\\d{1,3})\\s*(?:minutes?|mins?|m)\\s*)?(\\d{1,5}(?:\\.\\d+)?)\\s*(?:seconds?|secs?|s)\\b";
	private static final Pattern USED = Pattern.compile("(?i)^you (?:used|activated) (?:your )?([^!():.]{1,64}?)(?:[!.:]|\\s*\\(|$)");
	private static final Pattern SELECTED = Pattern.compile("(?i)^selected (.+?) as your (?:pickaxe|drill) ability\\b");
	private static final Pattern ACTIVE = Pattern.compile("(?i)^wait for your active (?:pickaxe|drill) ability to end\\b");
	private static final Pattern DURATION = Pattern.compile("(?i)\\bfor\\s+" + TIME);
	private static final Pattern COOLDOWN = Pattern.compile("(?i)^(?:your |this |the )?([^:!]{1,64}?) (?:(?:is )?(?:still )?on cooldown(?: for)?|(?:will be |is )?ready in|cooldown:?)\\s+" + TIME);
	private static final Pattern READY = Pattern.compile("(?i)^(?:your |the )?([^:!]{1,64}?) (?:is (?:now )?(?:ready|available)(?: to use| again)?|has (?:recharged|cooled down))\\s*[!.]?$");
	private static final Pattern STACKED = Pattern.compile("(?i)(?:\\s+\\(?[x×]\\d+\\)?)+$");
	private static final Pattern LORE = Pattern.compile("(?i)^(?:(?:pickaxe|drill|ability) )?cooldown\\s*:?\\s*" + TIME);

	private String selected = "", last = "";
	private long readyAt;
	private boolean pending, estimated;

	static long loreCooldown(String line) {
		Matcher m = LORE.matcher(line);
		return m.find() ? millis(m, 1) : 0;
	}

	private static long millis(Matcher m, int group) {
		long minutes = m.group(group) == null ? 0 : Long.parseLong(m.group(group));
		return minutes * 60_000 + Math.round(Double.parseDouble(m.group(group + 1)) * 1000);
	}

	private boolean mining(String name, String toolAbility) {
		return name.equals("pickaxe ability") || name.equals("drill ability") || MINING.contains(name)
				|| name.equalsIgnoreCase(toolAbility) || name.equals(selected) || name.equals(last);
	}

	void chat(String text, long now, boolean holding, String toolAbility, long cooldown) {
		// Match server sentences from the start. A player's quoted message must never start our timer.
		if (text.isEmpty() || !Character.isLetter(text.charAt(0))) return;
		String line = text.toLowerCase(Locale.ROOT);
		if (line.endsWith(")") || Character.isDigit(line.charAt(line.length() - 1))) line = STACKED.matcher(line).replaceFirst("");
		Matcher m = SELECTED.matcher(line);
		if (m.find()) {
			selected = m.group(1);
			return;
		}
		m = USED.matcher(line);
		if (m.find()) {
			String name = m.group(1).strip();
			if (!mining(name, toolAbility)) return;
			last = name;
			Matcher effect = DURATION.matcher(line);
			long duration = effect.find() ? millis(effect, 1) : 0;
			// "+300% for 30s" describes the buff, not the cooldown.
			start(now, Math.max(duration, cooldown > 0 ? cooldown : DEFAULT_COOLDOWN), cooldown <= 0);
			return;
		}
		if (ACTIVE.matcher(line).find()) {
			// Recovery for a missed activation. Repeated clicks can't extend a running timer.
			if (now >= readyAt) start(now, cooldown > 0 ? cooldown : DEFAULT_COOLDOWN, true);
			return;
		}
		m = COOLDOWN.matcher(line);
		if (m.find()) {
			String name = m.group(1);
			if (mining(name, toolAbility) || holding && name.equals("ability")) start(now, millis(m, 2), false);
			return;
		}
		// "Your ... has worn off" only ends the buff. Only a real ready notice overrides the cooldown.
		m = READY.matcher(line);
		if (m.matches() && (mining(m.group(1), toolAbility) || holding && m.group(1).equals("ability"))) readyAt = now;
	}

	private void start(long now, long length, boolean estimate) {
		readyAt = now + length;
		estimated = estimate;
		pending = true;
	}

	long left(long now) {
		return Math.max(0, readyAt - now);
	}

	boolean estimated() {
		return estimated;
	}

	boolean takeAlert(long now) {
		if (!pending || now < readyAt) return false;
		pending = false;
		return true;
	}
}
