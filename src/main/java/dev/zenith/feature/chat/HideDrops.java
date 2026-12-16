package dev.zenith.feature.chat;

import dev.zenith.Config;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Drops;
import dev.zenith.core.Feature;
import dev.zenith.core.Features;
import dev.zenith.core.Sounds;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.price.Tracker;
import dev.zenith.setting.BoolSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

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
	private static final Pattern ROLL = Pattern.compile("^[\\d.]+ → (.+?)(?:; fixed odds)?(?: HIT)? \\(✯ [^|]*\\| [^)]*\\)(?: \\(x?\\d+\\))?$");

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
	private net.minecraft.network.chat.Component wantedRoll;
	private boolean mostWanted;
	private long wantedAt;
	private boolean resending;

	private final BoolSetting debugUseless = add(new BoolSetting("debugUseless", "Hide their debug lines too", "A roll line for a drop you've switched off is hidden with it.", true));
	private final BoolSetting debugAll = add(new BoolSetting("debugAll", "Hide every debug roll line", "All the \"1.24 → Item (✯ 277 | 1/88)\" and \"[Debug]\" lines. Trackers still read them.", false));

	public HideDrops() {
		super("hideDrops", "Hide Useless Drops", "Keeps the drop messages you switch off below out of chat. They're still counted.", Category.CHAT, false);
	}

	private static final String PLING = "block.note_block.pling";
	private long quietUntil;

	/** Stops the server's ding for a drop that was just hidden, whether it came a moment before the line or after. */
	private void hush() {
		quietUntil = System.currentTimeMillis() + 600;
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.getSoundManager().stop(Identifier.withDefaultNamespace(PLING), null));
	}

	/** Whether Drop Alerts and the like should stay quiet about this one. */
	public static boolean hidden(String item) {
		for (Feature f : Features.all()) if (f instanceof HideDrops h) return h.enabled() && !h.shown(item);
		return false;
	}

	@Override
	public void init() {
		Sounds.register((id, x, y, z) -> System.currentTimeMillis() < quietUntil && id.endsWith(PLING));
		Chat.hide(line -> {
			if (!enabled()) return false;
			if (resending) return false;
			String said = line.text().strip();
			if (cacheRolls.on()) {
				if (CACHE_SET_DOWN.matcher(said).matches()) cacheUntil = System.currentTimeMillis() + CACHE_WINDOW_MS;
				else if (CACHE_ROLLED.matcher(said).matches()) {
					cacheUntil = System.currentTimeMillis() + CACHE_WINDOW_MS;
					return true;
				}
				else if (System.currentTimeMillis() < cacheUntil && (said.startsWith("[Debug]") || ROLL.matcher(said).matches())) {
					return true;
				}
			}
			if (wantedRolls.on() || cacheRolls.on()) {
				if (wantedRolls.on() && MOST_WANTED.matcher(said).matches() || cacheRolls.on() && CACHE_HEADER.matcher(said).matches()) {
					wantedRoll = line.component();
					mostWanted = MOST_WANTED.matcher(said).matches();
					wantedAt = System.currentTimeMillis();
					return true;
				}
				// The drop's name, on its own indented line right under the roll.
				if (wantedRoll != null && System.currentTimeMillis() - wantedAt <= PAIR_MS && line.component().getString().replaceAll("§.", "").startsWith("  ") && ITEM_NAME.matcher(said).matches()) {
					var held = wantedRoll;
					wantedRoll = null;
					String item = said.replaceFirst("^\\d+x\\s+", "").replaceFirst("\\s+x\\d+$", "");
					remember(item);
					if (!shown(item)) {
						hush();
						return true;
					}
					// The server's line for a Most Wanted drop has no tier, so Drop Alerts never hears of it: tell it here.
					if (mostWanted) {
						mostWanted = false;
						DropAlerts.mostWanted(item);
					}
					var player = Minecraft.getInstance().player;
					if (player != null) {
						resending = true;
						try {
							player.sendSystemMessage(held);
						} finally {
							resending = false;
						}
					}
					return false;
				}
				wantedRoll = null;
			}
			Matcher roll = ROLL.matcher(said);
			if (roll.matches()) {
				remember(roll.group(1));
				return debugAll.on() || debugUseless.on() && !shown(roll.group(1));
			}
			if (debugAll.on() && said.startsWith("[Debug]")) return true;
			Drops.Drop drop = Drops.parse(line.text());
			if (drop == null) return false;
			remember(drop.item());
			if (shown(drop.item())) return false;
			hush();
			return true;
		});
	}

	private static void remember(String item) {
		List<String> seen = Config.get().chatDrops;
		if (seen.size() >= REMEMBERED || seen.stream().anyMatch(item::equalsIgnoreCase)) return;
		seen.add(item);
		Config.save();
	}

	public boolean shown(String item) {
		Boolean chosen = Config.get().shownDrops.get(item.toLowerCase(Locale.ROOT));
		return chosen != null ? chosen : !DropAlerts.neverAlerts(item);
	}

	public void setShown(String item, boolean on) {
		Config.get().shownDrops.put(item.toLowerCase(Locale.ROOT), on);
		Config.save();
	}

	/** From the DragSim wiki. */
	private static final Map<String, List<String>> BOSSES = bosses();

	private static Map<String, List<String>> bosses() {
		Map<String, List<String>> out = new LinkedHashMap<>();
		out.put("Endstone Protector", List.of("Hot Potato Book", "Endstone Rose Bush", "Livid Dagger", "Precursor Gear", "Golem", "Tier Boost Core",
				"Mysterious Handle", "Giant's Core"));
		out.put("Warden", List.of("Golem Upgrader", "Lament", "Warden", "Wither Shield Scroll", "Warden Core"));
		out.put("Obsidian Defender", List.of("Defender Talisman", "Combat XP Boost"));
		return out;
	}

	/** Whether only a boss here gives this, so a slayer's "other" drops never list it. */
	public static boolean bossOnly(String item) {
		return BOSSES.values().stream().anyMatch(list -> list.stream().anyMatch(item::equalsIgnoreCase))
				&& !item.equalsIgnoreCase("Hot Potato Book");
	}

	/** Every drop there's a switch for, under the tracker that knows it; the rest chat has named, or you never want, last. */
	public Map<String, List<String>> groups() {
		Map<String, List<String>> out = new LinkedHashMap<>();
		Set<String> had = new HashSet<>();
		// The bosses without a tracker of their own, named first so no tracker's heading claims their drops.
		for (var boss : BOSSES.entrySet()) add(out, had, boss.getKey(), boss.getValue());
		for (Feature f : Features.all()) {
			if (!(f instanceof Tracker t)) continue;
			var groups = t.groups();
			if (groups.size() == 1) {
				add(out, had, t.name, t.choices());
				continue;
			}
			// Revenant and Voidgloom each in full: a drop they share is under both, with one switch.
			groups.forEach((group, items) -> {
				if (group.equals("Other")) add(out, had, t.name + ", other", items);
				else {
					out.put(group, items);
					items.forEach(item -> had.add(item.toLowerCase(Locale.ROOT)));
				}
			});
		}
		List<String> other = new ArrayList<>(Config.get().chatDrops);
		other.addAll(DropAlerts.pickedList());
		add(out, had, "Other", other);
		return out;
	}

	private static void add(Map<String, List<String>> out, Set<String> had, String group, List<String> items) {
		List<String> fresh = new ArrayList<>();
		for (String item : items) if (had.add(item.toLowerCase(Locale.ROOT))) fresh.add(item);
		if (!fresh.isEmpty()) out.put(group, fresh);
	}
}
