package dev.zenith.core;

import dev.zenith.Config;

/** Per-item presentation choices. Automatic keeps the player's existing settings and thresholds. */
public final class LootPreferences {
	public enum Preset { AUTOMATIC, ROUTINE, NOTABLE, JACKPOT }
	public enum Choice { DEFAULT, SHOW, HIDE }
	public enum Debug { DEFAULT, HIDE, HITS, CLOSE, ALL }

	public record Rule(Preset preset, Choice chat, Debug debug, Choice alert, Choice gamble) {
		public static Rule of(Preset preset) {
			return new Rule(preset, Choice.DEFAULT, Debug.DEFAULT, Choice.DEFAULT, Choice.DEFAULT);
		}

		public Choice chatChoice() {
			return chat != Choice.DEFAULT ? chat : switch (preset) {
				case AUTOMATIC -> Choice.DEFAULT;
				case ROUTINE -> Choice.HIDE;
				case NOTABLE, JACKPOT -> Choice.SHOW;
			};
		}

		public Debug debugChoice() {
			return debug != Debug.DEFAULT ? debug : switch (preset) {
				case AUTOMATIC -> Debug.DEFAULT;
				case ROUTINE -> Debug.HIDE;
				case NOTABLE -> Debug.HITS;
				case JACKPOT -> Debug.ALL;
			};
		}

		public Choice alertChoice() {
			return alert != Choice.DEFAULT ? alert : switch (preset) {
				case AUTOMATIC -> Choice.DEFAULT;
				case ROUTINE -> Choice.HIDE;
				case NOTABLE, JACKPOT -> Choice.SHOW;
			};
		}

		public Choice gambleChoice() {
			return gamble != Choice.DEFAULT ? gamble : switch (preset) {
				case AUTOMATIC, NOTABLE -> Choice.DEFAULT;
				case ROUTINE -> Choice.HIDE;
				case JACKPOT -> Choice.SHOW;
			};
		}
	}

	private static final Rule AUTOMATIC = Rule.of(Preset.AUTOMATIC);
	private static final Rule ROUTINE = Rule.of(Preset.ROUTINE);
	private static final Rule JACKPOT = Rule.of(Preset.JACKPOT);

	private LootPreferences() {}

	public static Rule get(String item) {
		String key = ChatPicks.key(item);
		Config config = Config.get();
		Rule rule = config.lootRules.get(key);
		if (rule != null && rule.preset() != null && rule.chat() != null && rule.debug() != null
				&& rule.alert() != null && rule.gamble() != null) return rule;
		if (!config.lootDefaults) return AUTOMATIC;
		return switch (key) {
			case "revenant viscera", "revenant flesh", "null ovoid", "rift goo", "wolf tooth", "bone" -> ROUTINE;
			case "necron's handle", "warden heart", "judgement core", "void core", "frozen core",
					"warden core", "golden egg", "phoenix" -> JACKPOT;
			default -> AUTOMATIC;
		};
	}

	/** Hides an item's drop and roll lines unless a rule for it was made already. */
	public static void routine(Config config, String item) {
		config.lootRules.putIfAbsent(ChatPicks.key(item), ROUTINE);
	}

	public static boolean hasRules() {
		Config config = Config.get();
		return config.lootDefaults || !config.lootRules.isEmpty();
	}

	public static void set(String item, Rule rule) {
		Config.get().lootRules.put(ChatPicks.key(item), rule);
		Config.save();
	}
}
