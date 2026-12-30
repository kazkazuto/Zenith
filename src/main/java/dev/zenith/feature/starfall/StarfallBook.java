package dev.zenith.feature.starfall;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What Zenith knows about your Starfall hunting: the constellation you're on, the Dragonfall boost, the kills and
 * runs counted, and what the server's /starfall menu said about each creature. No game calls, so it can be tested.
 * Every chat pattern starts at the start of the line, so a player repeating one does nothing.
 */
public final class StarfallBook {
	private static final Pattern STACK = Pattern.compile(" \\(x?\\d+\\)$");

	public static String unstack(String line) {
		return line.endsWith(")") ? STACK.matcher(line).replaceFirst("") : line;
	}

	private static final Pattern NIGHT = Pattern.compile("^✦ You read the night sky\\. A constellation of (\\d{1,2}) stars falls around you\\.$");
	private static final Pattern HINT = Pattern.compile("^✦ Star (\\d{1,2})/(\\d{1,2}) [-–] \\d+m away");
	private static final Pattern HELD = Pattern.compile("^✦ The star held .+\\.$");
	private static final Pattern CRACKS = Pattern.compile("^✦ The star cracks open: (.{1,80}?)!");
	private static final Pattern ERUPTS = Pattern.compile("^✦ (.{1,80}?) erupts from the star!");
	private static final Pattern DEFEATED = Pattern.compile("^✦ You defeated (.{1,80}?)!$");
	private static final Pattern WAITS = Pattern.compile("^(?:✦ )?(?:Defeat ([^!:]{1,80}) before you read the sky again|The next star waits for ([^!:]{1,80}) to fall)\\.$");
	private static final Pattern DRAGONFALL = Pattern.compile(
			"^✦ DRAGONFALL! The dragon['’]s star shatters over the island: \\+(\\d{1,4}) (?:✯ )?Magic Find on Starfall drops for (\\d{1,3}) (minute|second)s?\\.");
	private static final Pattern DROPS = Pattern.compile("^Drops: (.+?) [x×](\\d+)(?:[-–]\\d+)?$");
	private static final Pattern SPECIAL = Pattern.compile("^(Rare|Crazy rare|Dye): (.+?) \\(([\\d.]+%)\\)$");
	private static final Pattern WITHIN = Pattern.compile("^Guaranteed within ([\\d,]+) kills?");
	private static final Pattern KILLS = Pattern.compile("^Kills: ([\\d,]+)$");
	/** The same kill arriving by chat and by the server's data is one kill if they're this close together. */
	private static final long SAME_KILL = 4000;

	/** A rare drop a creature can give. {@code within} is the kills still to go when the menu was read, 0 when there's no guarantee. */
	public record Reward(String item, String kind, String chance, int within) {
	}

	/** A creature as the menu described it: the kills it showed, and the ones counted since. */
	public static final class Creature {
		public String material = "";
		public int menuKills, since;
		public List<Reward> rewards = new ArrayList<>();

		public int kills() {
			return menuKills + since;
		}

		/** The menu says how many kills were still to go when it was read, so only the ones since count off it. */
		public int left(Reward reward) {
			return Math.max(0, reward.within() - since);
		}

		/** How far along the guarantee is, 0 to 1. */
		public float progress(Reward reward) {
			int whole = menuKills + reward.within();
			return reward.within() <= 0 || whole <= 0 ? 0 : Math.min(1f, kills() / (float) whole);
		}
	}

	/** Counts that exist both for this session and for all time. */
	public static final class Tally {
		public int runs, stars, constellations, dragonfalls;
		public long bestMs, huntMs;
		public Map<String, Integer> met = new LinkedHashMap<>(), slain = new LinkedHashMap<>();
	}

	public static final class Saved {
		public Tally total = new Tally();
		public Map<String, Creature> guide = new LinkedHashMap<>();
		/** "creature|item" of the drop pinned to the panel. */
		public String pinned = "";

		public Saved fix() {
			if (total == null) total = new Tally();
			if (total.met == null) total.met = new LinkedHashMap<>();
			if (total.slain == null) total.slain = new LinkedHashMap<>();
			if (guide == null) guide = new LinkedHashMap<>();
			guide.values().removeIf(c -> c == null || c.rewards == null);
			if (pinned == null) pinned = "";
			return this;
		}
	}

	public enum Event { NONE, CHANGED, SKY_READY }

	private final Saved saved;
	private Tally session = new Tally();
	private final Map<String, long[]> credit = new HashMap<>();
	private int chain, mined;
	private String waiting = "";
	private boolean ready;
	private long chainAt, activeAt, boostUntil, boostFor;
	private int boost;

	public StarfallBook(Saved saved) {
		this.saved = saved.fix();
	}

	public StarfallBook() {
		this(new Saved());
	}

	public Saved saved() {
		return saved;
	}

	public Tally tally(boolean total) {
		return total ? saved.total : session;
	}

	public int chain() {
		return chain;
	}

	public int mined() {
		return mined;
	}

	/** The boss or final regular creature that must fall before continuing. */
	public String waiting() {
		return waiting;
	}

	/** Whether every star is mined and the sky can be read again. */
	public boolean ready() {
		return ready;
	}

	public long boostLeft(long now) {
		return Math.max(0, boostUntil - now);
	}

	public float boostShare(long now) {
		return boostFor <= 0 ? 0 : Math.min(1f, boostLeft(now) / (float) boostFor);
	}

	public int boost() {
		return boost;
	}

	/** Milliseconds since anything Starfall happened; very large before the first. */
	public long quiet(long now) {
		return activeAt == 0 ? Long.MAX_VALUE : now - activeAt;
	}

	public void resetSession() {
		session = new Tally();
	}

	/** A single star's label in the world: joining late still shows where the constellation stands. */
	public void seen(int number, int of) {
		if (chain != 0 || number < 1 || number > of || of > 12) return;
		chain = of;
		mined = number - 1;
	}

	public Event line(String text, long now) {
		if (text == null || text.isEmpty()) return Event.NONE;
		if (text.startsWith("✦ ")) text = unstack(text);
		Matcher m;
		if ((m = NIGHT.matcher(text)).find()) {
			touch(now);
			chain = Math.min(12, Integer.parseInt(m.group(1)));
			mined = 0;
			waiting = "";
			ready = false;
			chainAt = now;
			both(t -> t.runs++);
			return Event.CHANGED;
		}
		if ((m = HINT.matcher(text)).find()) {
			int n = Integer.parseInt(m.group(1)), of = Integer.parseInt(m.group(2));
			if (n < 1 || n > of || of > 12) return Event.NONE;
			touch(now);
			chain = of;
			mined = n - 1;
			ready = false;
			return Event.CHANGED;
		}
		if (HELD.matcher(text).find()) {
			touch(now);
			return star(now);
		}
		if ((m = CRACKS.matcher(text)).find()) {
			touch(now);
			met(m.group(1));
			// Ordinary stars don't block the next waypoint, but the last one's mob
			// must die before the run, its time and the completion cue are final.
			if (chain > 0 && mined == chain - 1) waiting = m.group(1);
			return star(now);
		}
		if ((m = ERUPTS.matcher(text)).find()) {
			touch(now);
			met(m.group(1));
			waiting = m.group(1);
			return star(now);
		}
		if ((m = DEFEATED.matcher(text)).find()) return killed(m.group(1), false, now);
		if ((m = WAITS.matcher(text)).find()) {
			touch(now);
			waiting = m.group(1) != null ? m.group(1) : m.group(2);
			ready = false;
			return Event.CHANGED;
		}
		if ((m = DRAGONFALL.matcher(text)).find()) {
			touch(now);
			boost = Integer.parseInt(m.group(1));
			boostFor = Long.parseLong(m.group(2)) * (m.group(3).equals("minute") ? 60_000L : 1000L);
			boostUntil = now + boostFor;
			both(t -> t.dragonfalls++);
			return Event.CHANGED;
		}
		return Event.NONE;
	}

	private Event star(long now) {
		both(t -> t.stars++);
		if (chain == 0) return Event.CHANGED;
		mined = Math.min(chain, mined + 1);
		return settle(now);
	}

	/** The last star is mined and nothing is left standing. */
	private Event settle(long now) {
		if (ready || chain == 0 || mined < chain || !waiting.isEmpty()) return Event.CHANGED;
		ready = true;
		long took = chainAt == 0 ? 0 : now - chainAt;
		both(t -> {
			t.constellations++;
			if (took > 0 && (t.bestMs == 0 || took < t.bestMs)) t.bestMs = took;
		});
		return Event.SKY_READY;
	}

	/** A tracked mob's health can reach zero before its kill packet. Leave loot and kill credit to the server. */
	public Event fallen(String name, long now) {
		if (waiting.isEmpty() || !waiting.equals(name)) return Event.NONE;
		waiting = "";
		return settle(now);
	}

	public void leaveRun() {
		chain = mined = 0;
		chainAt = 0;
		waiting = "";
		ready = false;
		credit.clear();
	}

	/** A creature of yours fell; {@code data} says it came from the server's data rather than chat. */
	public Event killed(String name, boolean data, long now) {
		long[] at = credit.computeIfAbsent(name, n -> new long[2]);
		int mine = data ? 1 : 0, other = 1 - mine;
		if (at[other] != 0 && now - at[other] <= SAME_KILL) {
			at[other] = 0;
			return Event.NONE;
		}
		at[mine] = now;
		touch(now);
		both(t -> t.slain.merge(name, 1, Integer::sum));
		Creature creature = saved.guide.get(name);
		if (creature != null) creature.since++;
		return name.equals(waiting) ? fallen(name, now) : Event.CHANGED;
	}

	private void met(String name) {
		both(t -> t.met.merge(name, 1, Integer::sum));
	}

	private void both(java.util.function.Consumer<Tally> change) {
		change.accept(session);
		change.accept(saved.total);
	}

	/** Time counts as hunting while the gaps between events stay short. */
	private void touch(long now) {
		long gap = now - activeAt;
		if (activeAt != 0 && gap > 0 && gap < 120_000) both(t -> t.huntMs += gap);
		activeAt = now;
	}

	/**
	 * Reads one item of the server's /starfall menu: its name and lore. True when it described a creature, whose
	 * kill count and guarantees then replace what was counted since the last look.
	 */
	public boolean guide(String name, List<String> lore) {
		if (name == null || name.isBlank()) return false;
		Creature creature = new Creature();
		Matcher m;
		for (String raw : lore) {
			String line = raw.strip();
			if ((m = DROPS.matcher(line)).find()) creature.material = m.group(1);
			else if ((m = SPECIAL.matcher(line)).find()) creature.rewards.add(new Reward(m.group(2), m.group(1), m.group(3), 0));
			else if ((m = WITHIN.matcher(line)).find() && !creature.rewards.isEmpty()) {
				Reward last = creature.rewards.removeLast();
				creature.rewards.add(new Reward(last.item(), last.kind(), last.chance(), number(m.group(1))));
			} else if ((m = KILLS.matcher(line)).find()) creature.menuKills = number(m.group(1));
		}
		if (creature.material.isEmpty() && creature.rewards.isEmpty()) return false;
		saved.guide.put(name.strip(), creature);
		return true;
	}

	private static int number(String text) {
		try {
			return Integer.parseInt(text.replace(",", ""));
		} catch (NumberFormatException tooBig) {
			return 0;
		}
	}

	public void pin(String creature, String item) {
		String key = creature + "|" + item;
		saved.pinned = saved.pinned.equals(key) ? "" : key;
	}

	public boolean pinned(String creature, String item) {
		return saved.pinned.equals(creature + "|" + item);
	}

	public record Pinned(String creature, Creature info, Reward reward) {
	}

	public Pinned pin() {
		int bar = saved.pinned.indexOf('|');
		if (bar < 0) return null;
		String name = saved.pinned.substring(0, bar), item = saved.pinned.substring(bar + 1);
		Creature creature = saved.guide.get(name);
		if (creature == null) return null;
		for (Reward r : creature.rewards) if (r.item().equals(item)) return new Pinned(name, creature, r);
		return null;
	}
}
