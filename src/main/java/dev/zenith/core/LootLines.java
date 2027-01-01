package dev.zenith.core;

import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Interprets loot debug fields independently of their display order. */
public final class LootLines {
	public enum Kind { SHOW, FAR_MISS, FOLLOW_UP }

	private static final String NUMBER = "(?:[0-9][0-9,]*(?:\\.[0-9]+)?|\\.[0-9]+)";
	private static final Pattern CLASSIC = Pattern.compile("^(" + NUMBER + ")\\s*→\\s*(.+?)\\s*\\(✯ [^|]*\\| ([^)]*)\\)(?: \\([x×]?\\d+\\))?$");
	/** A mayor perk's name before an ordinary roll line: "HOARDFALL 89.27979 → nothing (✯ 371.14076 | n/a)". */
	private static final Pattern PERK = Pattern.compile("^[A-Z][A-Z' ]{2,}\\s+(?=" + NUMBER + "\\s*→)");
	/** A mayor perk's roll that gave nothing: "HOARDFALL · Roll 65.7/100 · No drop", "EYE RUSH · Roll 40/100 · No extra Golden Eye". */
	private static final Pattern PERK_MISS = Pattern.compile("^[A-Z][A-Z' ]{2,}\\s*·\\s*Roll\\s+(" + NUMBER + ")\\s*/\\s*\\d+\\s*·\\s*No\\b.*$");
	private static final Pattern PREFIX = Pattern.compile("(?i)^\\[Debug]\\s*");
	private static final Pattern FOLLOW = Pattern.compile("(?i)^(?:\\[Debug]\\s*)?\\d+ item odds \\(hover\\)(?: \\([x×]?\\d+\\))?$");
	private static final Pattern ROLL = Pattern.compile("(?i)\\b(Roll|Table|Spawn)\\s+(" + NUMBER + ")\\s*/\\s*100\\b");
	private static final Pattern COMPACT = Pattern.compile("^(" + NUMBER + ")\\s+(?:(?:(?:Miss Chance|Chance)\\s+)?" + NUMBER + "%\\s*)?\\s*(?=[»→])");
	private static final Pattern COMPACT_CHANCE = Pattern.compile("^" + NUMBER + "\\s+(" + NUMBER + ")%\\s*[»→]");
	private static final Pattern RANGE = Pattern.compile("(?i)\\bRange\\s*\\[\\s*(" + NUMBER + ")\\s*,\\s*(" + NUMBER + ")\\s*\\)");
	private static final Pattern HOVER_ROW = Pattern.compile("^(.+?)\\s+" + NUMBER + "%\\s*[·|]\\s*.+?\\[\\s*(" + NUMBER + ")\\s*,\\s*(" + NUMBER + ")\\s*\\)\\s*$");
	private static final Pattern ODDS = Pattern.compile("(?i)(?:\\bOdds\\s+|\\(\\s*|^\\s*)1\\s*/\\s*(" + NUMBER + ")(?=\\s|\\)|$)");
	private static final Pattern OUTCOME = Pattern.compile("(?i)^(.+?)\\s+(miss|hit|nothing)$");
	private static final Pattern NON_RESULT = Pattern.compile("(?i)^(?:Roll|Table|Spawn|MF|PL|Luck|Chance|Miss Chance|Base|Range|Odds|Meter|Score|Rank|Eyes|Damage|Frags|Armor|Hit|No drop|Pet|Margin|To hit|Pool)\\s+(?:#?[0-9.×x\\[(]|none\\b|unchanged\\b|reduced\\b).*");
	private static final Pattern DECORATIONS = Pattern.compile("^[\\s⚠⚡✦➜»→]+|[\\s⚠⚡✦➜»→]+$");

	private static final Set<String> ITEMS = dev.zenith.feature.price.DropTable.all().values().stream()
			.flatMap(List::stream).map(ChatPicks::key).collect(java.util.stream.Collectors.toUnmodifiableSet());

	private LootLines() {}

	public record Roll(String item, boolean miss, boolean mob, double number, double distance, boolean exact) {
		public boolean far(double within) {
			return miss && (Double.isNaN(distance) ? mob && item.isEmpty() : distance > within + 1e-9);
		}

		public Roll withHover(List<String> hover) {
			if (!miss || exact || !Double.isFinite(number)) return this;
			double nearest = Double.POSITIVE_INFINITY;
			for (String text : hover) {
				for (String row : text.split("\\R")) {
					Matcher entry = HOVER_ROW.matcher(row.strip());
					if (!entry.matches()) continue;
					String name = itemName(entry.group(1));
					if (!name.equalsIgnoreCase(item)) continue;
					nearest = Math.min(nearest, distanceTo(number, LootLines.number(entry.group(2)), LootLines.number(entry.group(3))));
				}
			}
			return Double.isFinite(nearest) ? new Roll(item, miss, mob, number, nearest, true) : this;
		}
	}

	/** The line without a mayor perk's name in front of its roll. */
	public static String plain(String text) {
		return PERK.matcher(text.strip()).replaceFirst("");
	}

	/** A mayor perk's roll that gave nothing at all, in either layout. */
	public static boolean perkMiss(String line) {
		String text = line.strip();
		if (PERK_MISS.matcher(text).matches()) return true;
		if (!PERK.matcher(text).find()) return false;
		Roll roll = read(text);
		return roll != null && roll.miss() && roll.item().isEmpty();
	}

	public static boolean followUp(String text) {
		return FOLLOW.matcher(text.strip()).matches();
	}

	public static List<String> hover(Chat.Line line) {
		var values = new java.util.LinkedHashSet<String>();
		line.component().visit((style, text) -> {
			if (style.getHoverEvent() instanceof HoverEvent.ShowText tooltip) values.add(Text.plain(tooltip.value()));
			return Optional.empty();
		}, Style.EMPTY);
		return List.copyOf(values);
	}

	public static Roll read(Chat.Line line) {
		Roll roll = read(line.text());
		return roll == null || roll.exact() || !roll.miss() ? roll : roll.withHover(hover(line));
	}

	public static Roll read(String line) {
		String text = plain(Text.plain(line).replaceAll("\\s+", " "));
		Matcher none = PERK_MISS.matcher(text);
		if (none.matches()) return new Roll("", true, true, number(none.group(1)), Double.NaN, false);
		Matcher classic = CLASSIC.matcher(text);
		if (classic.matches()) {
			String label = classic.group(2).strip();
			double chance = odds(classic.group(3));
			if (bareMiss(label) && chance >= 100) chance = Double.NaN;
			Roll roll = outcome(label, number(classic.group(1)), chance, Double.NaN, null);
			// "95.68 → Frozen Core miss (✯ 192 | never)": this mob can't drop it, so no roll comes close.
			if (roll != null && roll.miss() && classic.group(3).strip().equalsIgnoreCase("never"))
				return new Roll(roll.item(), true, roll.mob(), roll.number(), Double.POSITIVE_INFINITY, true);
			return roll;
		}
		if (followUp(text) || Chat.said(text)) return null;
		Matcher prefix = PREFIX.matcher(text);
		boolean debug = prefix.find();
		if (debug) text = text.substring(prefix.end());
		Matcher labeled = ROLL.matcher(text), compact = COMPACT.matcher(text);
		double roll = Double.NaN;
		int resultStart = -1;
		if (labeled.find()) {
			if (labeled.group(1).equalsIgnoreCase("Spawn")) return null;
			roll = number(labeled.group(2));
		} else if (compact.find()) {
			roll = number(compact.group(1));
			resultStart = compact.end() + 1;
		}
		if (!debug && !Double.isFinite(roll) && !text.matches("(?i).*\\d%\\s*[»→].*")) return null;

		String label = "";
		String knownItem = "";
		for (String segment : (resultStart >= 0 ? text.substring(resultStart) : text).split("\\s*[·»→]\\s*")) {
			String candidate = DECORATIONS.matcher(segment.split("\\s+\\(1/|\\s+[✯✦]\\s", 2)[0]).replaceAll("").strip();
			String outcome = resultLabel(candidate);
			if (bareMiss(outcome) || OUTCOME.matcher(outcome).matches() && !NON_RESULT.matcher(outcome).matches()) {
				label = outcome;
				break;
			}
			if (ITEMS.contains(itemName(outcome).toLowerCase(Locale.ROOT))) knownItem = outcome;
		}
		if (label.isEmpty() && (resultStart >= 0 || text.contains("»") || text.contains("→"))) {
			int separator = Math.max(text.indexOf('»'), text.indexOf('→'));
			String result = text.substring(resultStart >= 0 ? resultStart : separator + 1).split("\\s*[·»→]\\s*|\\s+\\(1/|\\s+[✯✦]\\s", 2)[0];
			label = DECORATIONS.matcher(result).replaceAll("").strip();
			if (NON_RESULT.matcher(label).matches()) label = "";
		}
		if (label.isEmpty() && debug && Double.isFinite(roll)) {
			Drops.Roll parsed = Drops.roll(line.strip());
			if (parsed != null && !NON_RESULT.matcher(parsed.item()).matches()) label = parsed.item() + (parsed.hit() ? "" : " miss");
		}
		if (label.isEmpty()) label = knownItem;
		double chance = field(text, "Chance");
		double missChance = field(text, "(?:Miss Chance|No drop)");
		if (bareMiss(label)) {
			double tableHit = field(text, "Hit");
			chance = Double.isFinite(missChance) ? 100 - missChance : tableHit;
		} else if (!Double.isFinite(chance)) {
			Matcher percent = COMPACT_CHANCE.matcher(text);
			chance = percent.find() ? number(percent.group(1)) : odds(text);
		}
		double distance = field(text, "To hit");
		if (Double.isFinite(distance) && label.isEmpty()) return new Roll("", true, false, roll, Math.abs(distance), true);
		return label.isEmpty() ? null : outcome(label, roll, chance, Double.isFinite(distance) ? distance : field(text, "Margin"), RANGE.matcher(text));
	}

    private static final Pattern MAGIC = Pattern.compile("(?i)(?:✯|\\bMF|Magic Find)\\s*[:+]?\\s*(" + NUMBER + ")");
    public record Details(Roll roll, Double magic, String odds) {}
    public static Details details(String line) {
        Roll roll = read(line);
        if (roll == null || roll.mob || roll.item.isBlank()) return null;
        String text = plain(Text.plain(line));
        Matcher mf = MAGIC.matcher(text);
        Matcher classic = CLASSIC.matcher(text);
        Matcher odds = ODDS.matcher(classic.matches() ? classic.group(3) : text);
        String rate = odds.find() && number(odds.group(1)) >= 1 ? "1/" + odds.group(1) : null;
        double chance = field(text, "Chance");
        if (rate == null && chance > 0 && chance <= 100 && !text.contains("Miss Chance"))
            rate = java.math.BigDecimal.valueOf(chance).stripTrailingZeros().toPlainString() + "%";
        return new Details(roll, mf.find() ? number(mf.group(1)) : null, rate);
    }

	public static Kind judge(String text, double within) {
		if (followUp(text)) return Kind.FOLLOW_UP;
		Roll roll = read(text);
		return roll != null && roll.far(within) ? Kind.FAR_MISS : Kind.SHOW;
	}

	private static Roll outcome(String label, double roll, double chance, double margin, Matcher range) {
		boolean bare = bareMiss(label);
		String result = resultLabel(label);
		Matcher suffix = OUTCOME.matcher(result);
		boolean labeled = suffix.matches();
		boolean miss = bare || (labeled && !suffix.group(2).equalsIgnoreCase("hit"));
		String item = bare ? "" : itemName(labeled ? suffix.group(1) : result);
		if (item.equalsIgnoreCase("DragonLootDrop")) return null;
		boolean mob = bare || item.equalsIgnoreCase("Special Zealot") || item.equalsIgnoreCase("Goop") && labeled;
		if (miss && Double.isFinite(margin)) return new Roll(item, true, mob, roll, Math.abs(margin), true);
		if (miss && Double.isFinite(roll) && range != null && range.find()) {
			return new Roll(item, true, mob, roll, distanceTo(roll, number(range.group(1)), number(range.group(2))), true);
		}
		double distance = Double.isFinite(roll) && Double.isFinite(chance) ? distanceTo(roll, 0, chance) : Double.NaN;
		return new Roll(item, miss, mob, roll, distance, false);
	}

	private static String resultLabel(String text) {
		int separator = text.indexOf(';');
		if (separator < 0) return text.strip();
		String item = text.substring(0, separator).strip();
		String note = text.substring(separator + 1).strip().toLowerCase(Locale.ROOT);
		if (OUTCOME.matcher(item).matches()) return item;
		if (note.endsWith(" miss")) return item + " miss";
		if (note.endsWith(" hit")) return item + " hit";
		return item;
	}

	private static String itemName(String text) {
		return ChatPicks.dropName(text.strip());
	}

	private static boolean bareMiss(String text) {
		return text.equalsIgnoreCase("miss") || text.equalsIgnoreCase("nothing");
	}

	private static double distanceTo(double roll, double start, double end) {
		return Math.max(0, Math.max(start - roll, roll - end));
	}

	private static double field(String text, String label) {
		Matcher match = Pattern.compile("(?i)(?:^|[·»→]\\s*|(?<=\\s))" + label + "\\s+(" + NUMBER + ")(?:%|(?=\\s|$))").matcher(text);
		if (!match.find()) return Double.NaN;
		if (label.equals("Chance") && text.substring(0, match.start()).stripTrailing().toLowerCase(Locale.ROOT).endsWith("miss")) return Double.NaN;
		return number(match.group(1));
	}

	private static double odds(String text) {
		Matcher match = ODDS.matcher(text);
		double denominator = match.find() ? number(match.group(1)) : Double.NaN;
		return denominator > 0 ? 100 / denominator : Double.NaN;
	}

	private static double number(String text) {
		return Double.parseDouble(text.replace(",", ""));
	}
}
