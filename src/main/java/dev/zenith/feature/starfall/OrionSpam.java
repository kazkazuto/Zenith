package dev.zenith.feature.starfall;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Drops;
import dev.zenith.core.Feature;
import dev.zenith.feature.price.OrionProfit;
import dev.zenith.setting.BoolSetting;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/**
 * Keeps Starfall chatter out of chat, kind by kind. Hidden lines still reach the panel and the trackers. Every
 * pattern starts where the server's line starts, so a player saying the same words is never hidden.
 */
public final class OrionSpam extends Feature {
	/** A repeat counter another chat mod may stick on the end of a line. */
	private static final String STACKED = "(?: \\(x?\\d+\\))?";
	private static final String CREATURES = OrionProfit.MOBS.stream().map(Pattern::quote).reduce((a, b) -> a + "|" + b).orElseThrow();

	private static final Pattern FALLING = Pattern.compile("You hear something falling from the sky\\." + STACKED);
	private static final Pattern WEAPON = Pattern.compile("Monsters of myth take only \\d+% damage .+");
	private static final Pattern DEATH = Pattern.compile("☠\\s+(?:\\[[^\\]]{1,20}\\] )*([A-Za-z0-9_]{3,16})(?: ♲)? was killed by (?:" + CREATURES + ")\\." + STACKED);
	private static final Pattern WOKE = Pattern.compile("✦ ([A-Za-z0-9_]{3,16})'s star woke .+!" + STACKED);
	// Match the start of the server sentence. A colon later in a tactic is not a player prefix.
	private static final Pattern TIPS = Pattern.compile(
			"(?:The Nemean Lion(?:'s)? (?!erupts)|Talos (?:pulls|guards|hurls)|Scorpius['’] |Scorpius (?:goes|digs|strikes)|Antares, |"
					+ "The Lernaean Hydra is |The immortal head |The Hydra |The Chimera's |All three heads wake and take turns: |"
					+ "Dodge a pounce and it is winded |Stay off him, and strike when the nail glows|From the front he takes |"
					+ "Asterion (?:raises the Labyrinth|takes up the bronze guard)|The Labyrinth swallows the light|Its spokes now turn on their own|"
					+ "Python of Delphi speaks in prophecy|The Delphic fumes rise|Typhon (?:calls|summons|wakes) |Typhon, Father of Monsters calls |"
					+ "Draco (?:lands!|takes the sky)|Rastaban wakes: Draco |Altais wakes: Draco |Edasich wakes: shards |Thuban, the pole star, wakes ).+");
	public static final Pattern ENCOUNTER = Pattern.compile(
			"✦ (?:(" + CREATURES + ") erupts from the star!|(You defeated |The star cracks open: )(" + CREATURES + ")!)" + STACKED);
	private static final Pattern MINING = Pattern.compile(
			"✦ (?:Star \\d+/\\d+ [-–] \\d+m away.*|The star held .+|You read the night sky\\..+)");

	private final BoolSetting falling = add(new BoolSetting("falling", "Falling star noises", "\"You hear something falling from the sky.\"", true));
	private final BoolSetting weapon = add(new BoolSetting("weapon", "Weapon warning", "\"Monsters of myth take only ...% damage from your weapon.\"", true));
	private final BoolSetting deaths = add(new BoolSetting("deaths", "Other players' deaths", "\"☠ Name was killed by Asterion, ...\". Your own still shows.", true));
	private final BoolSetting woke = add(new BoolSetting("woke", "Other players' bosses", "\"✦ Name's star woke Typhon, ...\".", true));
	private final BoolSetting drops = add(new BoolSetting("drops", "Other players' drops", "\"CRAZY RARE DROP! Name found ... from Scorpius, ...\" announcements.", false));
	private final BoolSetting dragonfall = add(new BoolSetting("dragonfall", "Dragonfall announcements", "Hide repeated Dragonfall chat lines. The bonus timer stays on the panel.", true));
	private final BoolSetting tips = add(new BoolSetting("tips", "Boss tactic lines", "What each boss says it is doing, like \"Scorpius digs in.\"", false));
	private final BoolSetting encounters = add(new BoolSetting("encounters", "Spawns and defeats", "Hide creatures emerging from stars and your victory messages. Drops stay visible.", true));
	private final BoolSetting mining = add(new BoolSetting("mining", "Your star lines", "Reading the sky, the distance to the next star and what it held. The panel shows these anyway.", false));

	public OrionSpam() {
		super("orionSpam", "Hide Starfall Spam", "Keeps Orion's Starfall chatter out of chat. The panel and trackers still read every line.", Category.MINING, true);
	}

	@Override
	public void init() {
		Chat.hide(line -> enabled() && hides(line.text(), Minecraft.getInstance().getUser().getName()));
	}

	/** Whether every line of a message is one that's switched off: anything else in it keeps the whole message. */
	public boolean hides(String message, String me) {
		boolean any = false;
		for (String raw : message.split("\\R")) {
			String line = raw.strip();
			if (line.isEmpty()) continue;
			if (!hidesLine(line, me)) return false;
			any = true;
		}
		return any;
	}

	private boolean hidesLine(String line, String me) {
		if (encounters.on() && ENCOUNTER.matcher(line).matches()) return true;
		if (falling.on() && FALLING.matcher(line).matches()) return true;
		if (weapon.on() && WEAPON.matcher(line).matches()) return true;
		var death = DEATH.matcher(line);
		if (deaths.on() && death.matches() && !death.group(1).equalsIgnoreCase(me)) return true;
		var boss = WOKE.matcher(line);
		if (woke.on() && boss.matches() && !boss.group(1).equalsIgnoreCase(me)) return true;
		if (drops.on() && Drops.someoneElses(line) && line.matches(".* from (?:" + CREATURES + ")!" + STACKED)) return true;
		if (dragonfall.on() && line.startsWith("✦ DRAGONFALL! The dragon's star shatters over the island")) return true;
		if (tips.on() && TIPS.matcher(line).matches()) return true;
		return mining.on() && MINING.matcher(line).matches();
	}
}
