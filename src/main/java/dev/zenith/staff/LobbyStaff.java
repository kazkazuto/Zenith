package dev.zenith.staff;

import dev.zenith.core.Staff;
import dev.zenith.core.Text;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The staff in your lobby, read from the tab list. A row like "[V] [ADMIN] Lauchy" says who it is, their rank and
 * whether they're vanished; each staff rank seen is remembered (Rank Colours keeps it), so someone whose row doesn't
 * show a tag right now (the server pages a busy tab list) still counts. Owner, admin, manager, mod, helper and dev are
 * staff. Someone gone from the tab list counts for another half minute, as the pages come round.
 */
public final class LobbyStaff {
	/** A tab list row that is a player: tags, then the name, then nothing or marks ("⚠", "✎"). */
	private static final Pattern ROW = Pattern.compile("^((?:\\[[^\\]]{1,20}]\\s*)*)(\\w{3,16})(?:\\s+[^\\w\\s].*)?$");
	private static final Pattern TAG = Pattern.compile("\\[([^\\]]{1,20})]");
	private static final long GONE_MS = 30_000;
	private static final List<String> ORDER = List.of("OWNER", "MANAGER", "ADMIN", "DEV", "MOD", "HELPER");

	public record Member(String name, String rank, String as, boolean vanished, long at) {
	}

	private static final Map<String, Member> SEEN = new HashMap<>();
	private static int ticks;

	private LobbyStaff() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.getConnection() == null || !Staff.is() || ++ticks % 10 != 0) return;
			look(mc);
		});
		ClientPlayConnectionEvents.JOIN.register((h, s, mc) -> SEEN.clear());
	}

	/** The rank a staff tag stands for in one spelling ("MOD", "DEV"), or "" when it isn't a staff rank. */
	static String staffRank(String tag) {
		String k = RankColours.key(tag);
		if (k.equals("MODERATOR")) k = "MOD";
		if (k.equals("DEVELOPER")) k = "DEV";
		return ORDER.contains(k) ? k : "";
	}

	private static void look(Minecraft mc) {
		long now = Util.getMillis();
		Map<String, Integer> times = new HashMap<>();
		record Entry(String name, String rank, boolean vanishTag, boolean row) {
		}
		List<Entry> entries = new ArrayList<>();
		for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
			String profile = info.getProfile().name();
			Component shownName = info.getTabListDisplayName();
			String shown = shownName == null ? "" : Text.plain(shownName).trim();
			Matcher m = ROW.matcher(shown);
			String name, rank = "";
			boolean vanish = false;
			if (m.matches()) {
				name = m.group(2);
				Matcher t = TAG.matcher(m.group(1));
				while (t.find()) {
					String tag = t.group(1).trim();
					if (tag.equalsIgnoreCase("V")) vanish = true;
					else if (rank.isEmpty()) rank = staffRank(tag);
				}
			} else {
				if (profile == null || !profile.matches("\\w{3,16}")) continue;
				name = profile;
			}
			entries.add(new Entry(name, rank, vanish, profile != null && !profile.equalsIgnoreCase(name)));
			times.merge(name.toLowerCase(Locale.ROOT), 1, Integer::sum);
		}
		Map<String, String> ranks = new HashMap<>(), names = new HashMap<>();
		Map<String, Boolean> vanished = new HashMap<>();
		for (Entry e : entries) {
			String key = e.name().toLowerCase(Locale.ROOT);
			names.putIfAbsent(key, e.name());
			if (!e.rank().isEmpty()) ranks.put(key, e.rank());
			// Only the server's page rows show the [V]; a player's own entry never does, so it can't say "not vanished".
			if (e.vanishTag() || e.row() || times.get(key) > 1) vanished.merge(key, e.vanishTag(), Boolean::logicalOr);
		}
		for (var e : names.entrySet()) {
			String shown = e.getValue(), real = Nicks.realName(shown), who = real != null ? real : shown;
			String tag = ranks.getOrDefault(e.getKey(), "");
			// A nicked player's row shows the nick's rank, not theirs: only remember ranks shown under a real name.
			if (real == null && !tag.isEmpty()) RankColours.learn(who, tag);
			String rank = real == null && !tag.isEmpty() ? tag : staffRank(RankColours.rankOf(who));
			if (rank.isEmpty()) continue;
			Member old = SEEN.get(who.toLowerCase(Locale.ROOT));
			Boolean v = vanished.get(e.getKey());
			SEEN.put(who.toLowerCase(Locale.ROOT), new Member(who, rank, real != null ? shown : "", v != null ? v : old != null && old.vanished(), now));
		}
		SEEN.values().removeIf(m -> now - m.at() > GONE_MS);
	}

	/** Staff in the lobby, highest rank first, then by name. */
	public static List<Member> members() {
		return SEEN.values().stream().sorted(Comparator.comparingInt((Member m) -> ORDER.indexOf(m.rank()))
				.thenComparing(m -> m.name().toLowerCase(Locale.ROOT))).toList();
	}

	public static int vanishedCount() {
		return (int) SEEN.values().stream().filter(Member::vanished).count();
	}

	/** One staff member as a panel row: " ADMIN Lauchy vanished", " MOD Fexous as petseklapsas". */
	public static String row(Member m) {
		String tag = RankColours.tag(m.rank());
		return " " + (tag == null ? "§7" + m.rank() : tag) + " §f" + m.name() + (m.as().isEmpty() ? "" : " §7as §e" + m.as()) + (m.vanished() ? " §8vanished" : "");
	}
}
