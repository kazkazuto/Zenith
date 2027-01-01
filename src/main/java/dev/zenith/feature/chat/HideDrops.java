package dev.zenith.feature.chat;

import dev.zenith.Config;
import dev.zenith.channel.ZenithLine;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Drops;
import dev.zenith.core.Feature;
import dev.zenith.core.LootPreferences;
import dev.zenith.core.Features;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keeps the drops you don't care about out of chat. Every drop shows until you switch it off, except those with a red
 * pill in Drop Alerts, which start off. The trackers still count a hidden drop.
 */
public final class HideDrops extends Feature {
	private static final int REMEMBERED = 120;

	/** "1.24468 → Defender Talisman (✯ 277.33462 | 1/88)", with or without "HIT" or "fixed odds". */
	private static final Pattern ROLL = Pattern.compile("^[\\d.]+ → (.+?)(?:;[^(]*?)?(?: HIT| miss)?(?:;[^(]*?)? \\(✯ [^|]*\\| [^)]*\\)(?: \\(x?\\d+\\))?$");
	private long oddsHiddenAt;
	private final dev.zenith.core.DropSummary summary = new dev.zenith.core.DropSummary();

	/** The Most Wanted mayor's roll: "MOST WANTED · Roll 21.49/100", with the drop's name on the line under it when it hit. */
	private static final Pattern MOST_WANTED = Pattern.compile("^MOST WANTED\\s*·\\s*Roll\\s+[\\d.]+\\s*/\\s*\\d+$");
	private static final long PAIR_MS = 1500;
	/** An item name and nothing else: letters, digits and the odd apostrophe or dash, so "» Collecting reward..." is not one. */
	private static final Pattern ITEM_NAME = Pattern.compile("^(?:\\d+x\\s+)?[A-Za-z0-9' ,.\\-]+(?:\\s+x\\d+)?$");

	private final BoolSetting wantedRolls = add(new BoolSetting("wantedRolls", "Hide Most Wanted rolls", "The Most Wanted mayor's roll line, and the drop name under it, stay hidden for drops you've switched off. A roll that gives a drop you keep shows with it. Rolls that give nothing are hidden.", true));
	/** A cache's header line, "✦ Porier's Present" (a Crypt Cache's name for now), with the drop's name on the line under it. */
	private static final Pattern CACHE_HEADER = Pattern.compile("^[✦☠]\\s*(?:Porier's Present|Crypt Cache)(?: \\(x\\d+\\))?$");
	/** "✦ Porier's Present rolled like Unstable Dragon! Loot number: 17.492". */
	private static final Pattern CACHE_ROLLED = Pattern.compile("^[✦☠]\\s*.+ rolled like .+! Loot number: [\\d.]+$");
	private static final Pattern CACHE_SET_DOWN = Pattern.compile("^[✦☠]\\s*You set down\\b.*(?:Porier's|Crypt Cache|Present).*");
	private static final long CACHE_WINDOW_MS = 15000;

	private final BoolSetting cacheRolls = add(new BoolSetting("cacheRolls", "Hide cache rolls", "A cache's \"rolled like Unstable Dragon! Loot number\" lines and the debug roll lines while it opens stay hidden. The drop under each \"Porier's Present\" line is hidden with it when you've switched that drop off.", true));
	private long cacheUntil;
	private record Pending(Component header, long at, boolean wanted, boolean filter) {}
	private Pending pending;

	private final BoolSetting perkRolls = add(new BoolSetting("perkRolls", "Hide empty perk rolls", "A mayor perk's roll that gave nothing, like \"HOARDFALL · Roll 62/100 · No drop\" or \"EYE RUSH · ... · No extra Golden Eye\". Rolls that give something still show.", true));

	private final BoolSetting debugUseless = add(new BoolSetting("debugUseless", "Hide their debug lines too", "A roll line for a drop you've switched off is hidden with it.", true));
	private final BoolSetting debugAll = add(new BoolSetting("debugAll", "Hide every debug roll line", "All the \"1.24 → Item (✯ 277 | 1/88)\" and \"[Debug]\" lines. Trackers still read them.", false));

	public HideDrops() {
		super("hideDrops", "Hide Useless Drops", "Keeps the drop messages you switch off below out of chat. They're still counted.", Category.CHAT, false);
	}

	/** Whether Drop Alerts and the like should stay quiet about this one. */
	public static boolean hidden(String item) {
		var choice = LootPreferences.get(item).chatChoice();
		if (choice != LootPreferences.Choice.DEFAULT) return choice == LootPreferences.Choice.HIDE;
		for (Feature f : Features.all()) if (f instanceof HideDrops h) return h.enabled() && !h.shown(item);
		return false;
	}

	@Override
	public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (pending != null && System.currentTimeMillis() - pending.at() > PAIR_MS) flushHeader();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> pending = null);
		Chat.hide(line -> {
			if (pending != null && reward(line)) return true;
			if (line.text().startsWith("MOST WANTED") && MOST_WANTED.matcher(line.text()).matches()) {
				boolean filter = enabled() && wantedRolls.on();
				if (!filter && !Gamble.watchesMostWanted()) return false;
				pending = new Pending(line.component(), System.currentTimeMillis(), true, filter);
				return true;
			}
			if (!enabled() && !LootPreferences.hasRules()) {
				summary.reset();
				return false;
			}
			String summaryItem = summary.item(line.component().getString(), System.currentTimeMillis());
			if (summaryItem != null) {
				remember(summaryItem);
				return hidden(summaryItem);
			}
			if (!enabled()) {
				Drops.Drop drop = Drops.parse(line.text());
				return drop != null && hidden(drop.item());
			}
			String said = line.text().strip();
			if (perkRolls.on() && dev.zenith.core.LootLines.perkMiss(said)) return true;
			var diagnostic = dev.zenith.core.LootLines.read(said);
			if (diagnostic != null) {
				if (LootPreferences.get(diagnostic.item()).debugChoice() == LootPreferences.Debug.CLOSE) return false;
				Boolean choice = DebugMessages.choice(diagnostic);
				if (choice == null) choice = CloseMisses.choice(diagnostic);
				if (choice != null) {
					oddsHiddenAt = choice ? 0 : System.currentTimeMillis();
					return !choice;
				}
			}
			if (!dev.zenith.core.LootLines.followUp(said)) oddsHiddenAt = 0;
			if (cacheRolls.on()) {
				if (CACHE_SET_DOWN.matcher(said).matches()) cacheUntil = System.currentTimeMillis() + CACHE_WINDOW_MS;
				else if (CACHE_ROLLED.matcher(said).matches()) {
					cacheUntil = System.currentTimeMillis() + CACHE_WINDOW_MS;
					return true;
				}
				else if (System.currentTimeMillis() < cacheUntil && (said.startsWith("[Debug]") || ROLL.matcher(dev.zenith.core.LootLines.plain(said)).matches())) {
					return true;
				}
				if (CACHE_HEADER.matcher(said).matches()) {
					pending = new Pending(line.component(), System.currentTimeMillis(), false, true);
					return true;
				}
			}
			Matcher roll = ROLL.matcher(dev.zenith.core.LootLines.plain(said));
			if (roll.matches()) {
				remember(roll.group(1));
				return debugAll.on() || debugUseless.on() && !shown(roll.group(1));
			}
			// The same rolls in the "[Debug] Mob · Roll 12/100 · Item miss" layout.
			Drops.Roll debugRoll = Drops.roll(said);
			if (debugRoll != null) {
				remember(debugRoll.item());
				if (debugAll.on() || debugUseless.on() && !shown(debugRoll.item())) {
					oddsHiddenAt = System.currentTimeMillis();
					return true;
				}
			}
			if (dev.zenith.core.LootLines.followUp(said) && System.currentTimeMillis() - oddsHiddenAt < 300) return true;
			if (debugAll.on() && said.startsWith("[Debug]")) return true;
			Drops.Drop drop = Drops.parse(line.text());
			if (drop == null) return false;
			remember(drop.item());
			if (shown(drop.item())) return false;
			return true;
		});
	}

	/** The indented reward tells us which chat and gamble rules apply to both lines. */
	private boolean reward(Chat.Line line) {
		Pending pair = pending;
		String said = line.text().strip();
		// A kill packet or another player's chat can arrive between the two server messages.
		if (pair.wanted() && (ZenithLine.marked(said) || Chat.speaker(said) != null)) return false;
		if (System.currentTimeMillis() - pair.at() > PAIR_MS || !line.component().getString().replaceAll("§.", "").startsWith("  ")
				|| !ITEM_NAME.matcher(said).matches()) {
			flushHeader();
			return false;
		}
		pending = null;
		String item = said.replaceFirst("^\\d+x\\s+", "").replaceFirst("\\s+x\\d+$", "");
		if (pair.filter()) {
			remember(item);
			if (!shown(item)) return true;
		} else if (LootPreferences.get(item).chatChoice() == LootPreferences.Choice.HIDE) return true;
		if (pair.wanted()) {
			if (Gamble.holdMostWanted(item, pair.header(), line.component(), pair.filter())) return true;
			if (pair.filter()) DropAlerts.mostWanted(item);
		}
		Chat.show(pair.header());
		return false;
	}

	private void flushHeader() {
		Pending pair = pending;
		pending = null;
		// Only the optional chat filter discards a roll with no reward.
		if (!pair.filter()) Chat.show(pair.header());
	}

	private static void remember(String said) {
		String item = dev.zenith.core.ChatPicks.tidy(said);
		if (item == null) return;
		List<String> seen = Config.get().chatDrops;
		if (seen.size() >= REMEMBERED || seen.stream().anyMatch(item::equalsIgnoreCase)) return;
		seen.add(item);
		Config.save();
	}

	public boolean shown(String item) {
		var choice = LootPreferences.get(item).chatChoice();
		if (choice != LootPreferences.Choice.DEFAULT) return choice == LootPreferences.Choice.SHOW;
		Boolean chosen = dev.zenith.core.ChatPicks.get(Config.get().shownDrops, item);
		return chosen != null ? chosen : !DropAlerts.legacyNeverAlerts(item);
	}

	public void setShown(String item, boolean on) {
		Config.get().shownDrops.put(dev.zenith.core.ChatPicks.key(item), on);
		Config.save();
	}

	/** A staff roll that gave nothing names its drop "Frozen Fragment miss": not a drop of its own. */
	/** Every drop there's a switch for, under each mob that gives it; then what only caches give, and the rest chat has named. */
	public Map<String, List<String>> groups() {
		Map<String, List<String>> out = new LinkedHashMap<>(dev.zenith.feature.price.DropTable.all());
		Set<String> had = new HashSet<>();
		out.values().forEach(items -> items.forEach(item -> had.add(dev.zenith.core.ChatPicks.key(item))));
		had.add("crypt cache");
		had.add("infinieye");
		for (Feature f : Features.all()) if (f instanceof dev.zenith.feature.price.CacheProfit c) add(out, had, "Caches", c.choices());
		for (Feature f : Features.all()) if (f instanceof dev.zenith.feature.price.OrionProfit o) add(out, had, "Orion", o.choices());
		for (Feature f : Features.all()) if (f instanceof dev.zenith.feature.price.DisturbedProfit d)
			add(out, had, out.keySet().stream().filter(k -> k.endsWith("|The Disturbed")).findFirst().orElse("The Disturbed"), d.choices());
		add(out, had, "Wormhole Core", dev.zenith.feature.scene.Gamble.coreRewards());
		// The rolls name mobs too: "Special Zealot" is who was rolled for, not a drop.
		dev.zenith.feature.price.DropTable.all().keySet().forEach(k -> had.add(dev.zenith.core.ChatPicks.key(k.substring(k.indexOf('|') + 1))));
		List<String> other = new ArrayList<>(Config.get().chatDrops);
		other.addAll(DropAlerts.pickedList());
		other.addAll(Config.get().shownDrops.keySet());
		other.addAll(Config.get().missPicks.keySet());
		other.addAll(Config.get().debugPicks.keySet());
		other.addAll(Config.get().lootRules.keySet());
		add(out, had, "Other", other);
		return out;
	}

	private static void add(Map<String, List<String>> out, Set<String> had, String group, List<String> items) {
		List<String> fresh = new ArrayList<>();
		for (String said : items) {
			String item = dev.zenith.core.ChatPicks.tidy(said);
			if (item != null && had.add(dev.zenith.core.ChatPicks.key(item))) fresh.add(item);
		}
		if (fresh.isEmpty()) return;
		if (out.containsKey(group)) fresh.addAll(0, out.get(group));
		out.put(group, fresh);
	}
}
