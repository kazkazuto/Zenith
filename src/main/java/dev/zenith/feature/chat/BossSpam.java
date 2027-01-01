package dev.zenith.feature.chat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Hides boss chatter: the Disturbed's dialogue and warnings (who placed the goop, the results and the loot still
 * show), and if you want it, the lines a slayer quest prints for every boss. Hidden lines still reach the trackers.
 */
public final class BossSpam extends Feature {
	private static final Pattern PLACER = Pattern.compile("(squeezes the goop into the altar\\.|has woken something under the altar\\.\\.\\.)$");
	private static final Pattern SPEAKER = Pattern.compile("^(?:\\[[A-Z ]+\\] )?(?:Rift Slime|Rift Colony|Rift Corruptor|Rift Devourer|The Disturbed)\\s*[:>].*");
	private static final Set<String> LINES = Set.of(
			"The ground begins to shake...", "The ground is shaking...", "The rift throws you skyward!",
			"It bursts into pieces! Kill every last one of them.", "It pulls itself back together...", "??? ...under you...",
			"IT RISES under you!", "The slime hurls you into the sky!", "The corruption begins. The sky is not empty any more.",
			"The island itself starts to come apart.", "What was left of it dissolves.", "It stops moving.", "The rift swallows everything.",
			"The rift falls silent.", "The island pulls itself back together.", "It drags you under...", "The lance runs you through.",
			"It sheds a whole layer of itself!", "The slime sinks into the island...",
			"The rift is crumbling!", "It is coming up. Get off the altar.", "Stones tear loose and drift toward the altar...",
			"Something is coming up through the altar!");
	private static final List<Pattern> PATTERNS = List.of(
			Pattern.compile("It sheds a dreg\\. \\(\\d+ crawling\\)"),
			Pattern.compile("The rift slime swells\\.{3} \\(phase \\d+\\)"),
			Pattern.compile("Corruption rains from the sky! \\d+ revenants? fell\\."),
			Pattern.compile("\\d+ pieces? of it (?:is|are) still crawling around\\."),
			Pattern.compile("Your bowstring turns to smoke\\.{3} \\(bows are useless for [\\d.]+s\\)"),
			Pattern.compile("A dreg crawls back into it\\. \\+[\\d.]+% \\(it swells\\)"),
			Pattern.compile("A glob reaches the core and it re-forms\\. \\+[\\d.]+%"),
			Pattern.compile("The ground softens under \\w{1,16}\\.{3} \\(JUMP\\)"),
			Pattern.compile("The ground bulges under \\w{1,16}\\.{3}"),
			Pattern.compile("The corruption tide rolls in from the [A-Z]+\\. Find the gap\\."),
			Pattern.compile("GOO TIDE . seam [A-Z]+"));

	/** Anything opening with one of its names. */
	private static final List<String> PREFIXES = List.of("Rift Slime ", "Rift Colony", "Rift Corruptor ", "Rift Devourer ", "The Disturbed ");

	/** A repeat counter another chat mod may stick on the end of a line. */
	private static final String STACKED = "(?: \\(x?\\d+\\))?";

	private final BoolSetting goop = add(new BoolSetting("goop", "Hide Disturbed boss spam", "The Disturbed's dialogue, warnings and its creatures' lines. Who placed the goop, results and loot still show.", true));

	private final BoolSetting voidgloom = add(new BoolSetting("voidSpam", "Hide Voidgloom spam", "Hide the Voidgloom quest lines switched on under this. Zenith still reads them.", false));
	private final BoolSetting revenant = add(new BoolSetting("revSpam", "Hide Revenant spam", "Hide the Revenant quest lines switched on under this. Zenith still reads them.", false));

	private final BoolSetting wolf = add(new BoolSetting("wolfSpam", "Hide Wolf Slayer spam", "Hide the Sven and Fenrir quest lines switched on under this. Zenith still reads them.", false));

	private final BoolSetting warden = add(new BoolSetting("wardenSpam", "Hide Warden boss spam", "The Warden's Sculk Shockwave, Obsidian Defender, Darkness, Sonic Boom and Mana Drain lines.", false));
	private static final Pattern WARDEN_LINE = Pattern.compile("\\W*(?:The Warden (?:unleashes a Sculk Shockwave|summons \\d+ Obsidian Defenders?)!"
			+ "|DARKNESS The Warden's aura weakens you! -\\d+% damage for \\d+s\\."
			+ "|SONIC BOOM You took [\\d,]+ true damage!|MANA DRAIN You lost \\d+% of your mana!)(?: \\(x?\\d+\\))?");

	private static final Pattern ABILITY_LINE = Pattern.compile("Your .+ hit [\\d,]+ enem(?:y|ies) for .+|This ability is on cooldown.*|Salvation found nothing in its path\\.");
	private static final Pattern NO_MANA = Pattern.compile("(?i)(?:OOPS! )?You (?:don't|do not) have enough mana.*");

	/** A slayer line, and the switch that hides it for one slayer. */
	/** "» Bounty: +500,000 coins." and "» Reward: +10 Health" read like somebody called Bounty talking; a player's line never starts this way. */
	private static final Pattern QUEST_PAY = Pattern.compile("\\s*» (?:Bounty: \\+[\\d,.]+[KMB]? coins\\.?|Reward: \\+.+)" + STACKED);

	private record Line(BoolSetting on, Pattern pattern) {
	}

	private final List<Line> voidLines = new ArrayList<>(), revLines = new ArrayList<>(), wolfLines = new ArrayList<>();
	/** Which slayer the lines that don't say belong to: the last quest named. Null until one is. */
	private Slayer quest;

	/** The slayers with lines to hide, and what their quest lines call them. */
	private enum Slayer {
		VOID("void", "Enderman", "Endermen", "(?:Endermen|Enderlings)", "(?:Voidling|Voidcrazed|Duskfang|Voidscale) \\w+"),
		REVENANT("rev", "Zombie", "Zombies", "Zombies", "(?:Deformed Revenant|Revenant \\w+)"),
		WOLF("wolf", "Wolf", "Wolves", "Wolves", "(?:Pack Enforcer|Sven Follower|Sven Alpha)");

		final String id, type, prey, hunted, minis;

		Slayer(String id, String type, String prey, String hunted, String minis) {
			this.id = id;
			this.type = type;
			this.prey = prey;
			this.hunted = hunted;
			this.minis = minis;
		}
	}

	private final BoolSetting streaks = add(new BoolSetting("revStreak", "Hide Revenant streak messages", "\"Revenant Streak 3! The next Tier 5: ...\" and \"Streak 3 Start another and it comes back harder.\" Zenith still reads them.", false));
	private static final Pattern STREAK_LINE = Pattern.compile("\\W*(?:Revenant Streak \\d+! The next Tier \\d+: .+|Streak \\d+ Start another and it comes back harder\\..*?)" + STACKED);
	private final BoolSetting overflow = add(new BoolSetting("riftOverflow", "Hide Rift Overflow rolls", "\"RIFT OVERFLOW · Roll 4.38/100\". The line that says what you got, like \"+10 minutes for this Rift visit\", still shows.", false));
	private static final Pattern OVERFLOW_ROLL = Pattern.compile("\\W*RIFT OVERFLOW\\s*·\\s*Roll\\s+[\\d.]+\\s*/\\s*\\d+.*");

	private final BoolSetting abilities = add(new BoolSetting("ability", "Hide ability messages", "\"Your Implosion hit 3 enemies for ...\", \"This ability is on cooldown\" and the like. Cooldown timers still work.", false));
	private final BoolSetting mana = add(new BoolSetting("noMana", "Hide no-mana messages", "\"OOPS! You don't have enough mana!\"", false));

	public BossSpam() {
		super("bossSpam", "Hide Chat Spam", "Keep boss chatter, slayer quest lines, ability and no-mana messages out of chat.", Category.CHAT, true);
		for (Slayer s : Slayer.values()) {
			List<Line> lines = lines(s);
			String id = s.id;
			BoolSetting parent = parent(s);
			line(lines, parent, id + "Slain", "Boss slain", "\"☠ NICE! SLAYER BOSS SLAIN!\"", "\\W*NICE! SLAYER BOSS SLAIN!");
			line(lines, parent, id + "Reward", "Collecting reward", "\"» Collecting reward...\"", "» Collecting reward(?:\\.{3}|…)");
			line(lines, parent, id + "Complete", "Quest complete", "\"SLAYER QUEST COMPLETE!\"", "\\W*SLAYER QUEST COMPLETE!");
			line(lines, parent, id + "Started", "Quest started", "\"SLAYER QUEST STARTED!\"", "\\W*SLAYER QUEST STARTED!");
			line(lines, parent, id + "Spawning", "Boss spawning", "\"☠ SLAYER BOSS SPAWNING!\" The spawn alert and marker still work.", "\\W*SLAYER BOSS SPAWNING!");
			line(lines, parent, id + "Level", "Slayer level", "\"" + s.type + " Slayer LVL 9 - ...\"", "\\W*" + s.type + " Slayer LVL \\d+ - .+");
			line(lines, parent, id + "Objective", "What to kill", "\"» Slay 13,750 Combat XP worth of " + s.prey + ".\"",
					"» Slay [\\d,]+ Combat XP worth of " + s.hunted + "\\.(?: They live in .+)?");
			line(lines, parent, id + "Miniboss", "Miniboss appeared", "\"⚠ ... has appeared!\"",
					"⚠ " + s.minis + " has appeared!");
		}
		line(wolfLines, wolf, "wolfPlace", "Where wolves live", "\"» Wolves live in the Ruins. /warp ruins\"", "» Wolves live in the Ruins\\..*");
		line(wolfLines, wolf, "wolfBounty", "Bounty", "\"» Bounty: +500,000 coins.\"", "» Bounty: \\+[\\d,.]+[KMB]? coins\\.?");
		line(wolfLines, wolf, "wolfRewards", "Level-up reward", "\"» Reward: +10 Health & Radiant Power Orb recipe\"", "» Reward: .+");
		line(voidLines, voidgloom, "voidSpawned", "Hitshield message", "\"☠ The Voidgloom Seraph IV has spawned! Land 100 hits to break its hitshield.\"",
				"\\W*The Voidgloom Seraph(?: [IVX]+)? has spawned! Land \\d+ hits to break its hitshield\\.");
		line(voidLines, voidgloom, "voidRadiation", "Broken heart radiation", "\"☠ BROKEN HEART RADIATION! Stay within 15 blocks and dodge the beams!\"",
				"\\W*BROKEN HEART RADIATION! .+");
		line(voidLines, voidgloom, "voidShattered", "Hitshield shatters", "\"☠ The hitshield shatters! The Seraph can be damaged now.\"",
				"\\W*The hitshield shatters! The Seraph can be damaged now\\.");
		line(voidLines, voidgloom, "voidShield", "Malevolent Hitshield", "\"☠ Malevolent Hitshield! Land 100 hits to break it.\"",
				"\\W*Malevolent Hitshield! Land \\d+ hits to break it\\.");
		line(voidLines, voidgloom, "voidHead", "Nukekubi head destroyed", "\"☠ Nukekubi head destroyed!\"",
				"\\W*Nukekubi head destroyed!");
		line(voidLines, voidgloom, "voidHeads", "All Nukekubi heads destroyed", "\"☠ All Nukekubi heads destroyed!\"",
				"\\W*All Nukekubi heads destroyed!");
		line(voidLines, voidgloom, "voidSoulcry", "Soulcry", "The katana's \"☠ Soulcry! +400 Ferocity against Endermen for 4s.\"",
				"\\W*Soulcry! \\+[\\d,]+ .{0,4}Ferocity against Endermen for \\d+s\\.");
	}

	private void line(List<Line> lines, BoolSetting parent, String key, String name, String description, String regex) {
		BoolSetting on = add(new BoolSetting(key, name, description, true).under(parent));
		lines.add(new Line(on, Pattern.compile(regex + STACKED)));
	}

	@Override
	public void init() {
		var config = dev.zenith.Config.get();
		if (config.wolfSpamFollows) {
			config.wolfSpamFollows = false;
			if (voidgloom.on() || revenant.on()) wolf.set(true);
		}
		Chat.hide(line -> enabled() && ((goop.on() && hides(line.text())) || slayerSpam(line.text()) || (warden.on() && WARDEN_LINE.matcher(line.text().trim()).matches())
				|| (streaks.on() && lines(text -> STREAK_LINE.matcher(text.trim()).matches(), line.text())) || (overflow.on() && lines(text -> OVERFLOW_ROLL.matcher(text.trim()).matches(), line.text()))
				|| (abilities.on() && ABILITY_LINE.matcher(line.text().trim()).matches()) || (mana.on() && NO_MANA.matcher(line.text().trim()).matches())));
	}

	/** Whether every line of a message passes {@code test}: a message with anything else in it stays. */
	private static boolean lines(java.util.function.Predicate<String> test, String text) {
		boolean any = false;
		for (String raw : text.split("\\R")) {
			if (raw.isBlank()) continue;
			// The patterns start at the line's first word, so a player talking (name first) never matches; these lines have colons in them.
			if (!test.test(raw)) return false;
			any = true;
		}
		return any;
	}

	/** Whether a message is nothing but slayer lines you've switched off: one with anything else in it stays. */
	private boolean slayerSpam(String text) {
		String[] all = text.split("\\R");
		// The line naming the slayer can come after the ones that don't, in the same message.
		for (String raw : all) {
			if (Chat.fromPlayer(raw) && !QUEST_PAY.matcher(raw).matches()) return false;
			if (raw.matches(".*(?:Voidgloom Seraph|Enderman Slayer|worth of End(?:ermen|erlings)|(?:Voidling|Voidcrazed|Duskfang|Voidscale) \\w+ has appeared).*")) quest = Slayer.VOID;
			else if (raw.matches(".*(?:Revenant|Zombie Slayer|worth of Zombies).*")) quest = Slayer.REVENANT;
			else if (raw.matches(".*(?:Wolf Slayer|worth of Wolves|Wolves live in|Sven Packmaster|Fenrir|(?:Pack Enforcer|Sven Follower|Sven Alpha) has appeared).*")) quest = Slayer.WOLF;
		}
		boolean any = false;
		for (String raw : all) {
			String line = raw.trim();
			if (line.isEmpty()) continue;
			boolean hide = false;
			for (Slayer s : Slayer.values()) hide |= hidden(parent(s), lines(s), line, quest == null || quest == s);
			if (!hide) return false;
			any = true;
		}
		return any;
	}

	private List<Line> lines(Slayer s) {
		return switch (s) {
			case VOID -> voidLines;
			case REVENANT -> revLines;
			case WOLF -> wolfLines;
		};
	}

	private BoolSetting parent(Slayer s) {
		return switch (s) {
			case VOID -> voidgloom;
			case REVENANT -> revenant;
			case WOLF -> wolf;
		};
	}

	private static boolean hidden(BoolSetting parent, List<Line> lines, String line, boolean active) {
		return active && parent.on() && lines.stream().anyMatch(l -> l.on().on() && l.pattern().matcher(line).matches());
	}

	static boolean hides(String text) {
		if (PLACER.matcher(text).find()) return false;
		return LINES.contains(text) || PREFIXES.stream().anyMatch(text::startsWith) || SPEAKER.matcher(text).matches() || PATTERNS.stream().anyMatch(p -> p.matcher(text).matches());
	}
}
