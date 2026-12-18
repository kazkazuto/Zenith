package dev.zenith.feature.price;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.zenith.Config;
import dev.zenith.profile.Http;
import dev.zenith.profile.ItemData;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.LootFeed;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What slayer quests earn: drops at today's market prices, less what the quests cost to start. Everything is read from
 * the server's own chat lines; the fee is paid in a menu and never printed, so it comes from the quest's tier.
 */
public final class SlayerProfit extends Tracker {
	/** A slayer and the wiki's start fee for tiers 1 to 5. */
	private enum Slayer {
		REVENANT("Revenant", 25_000, 125_000, 500_000, 2_500_000, 5_000_000),
		VOIDGLOOM("Voidgloom", 25_000, 125_000, 500_000, 5_000_000, 10_000_000),
		VOIDBOUND("Voidbound", 25_000, 125_000, 500_000, 2_500_000, 5_000_000);

		final String label;
		final long[] fees;

		Slayer(String label, long... fees) {
			this.label = label;
			this.fees = fees;
		}
	}

	private static final class Quests {
		int quests, bosses, timed;
		long fees, activeMs, killMs;
		Map<String, Integer> drops = new LinkedHashMap<>();
	}

	private static final Pattern SLAY = Pattern.compile("^» Slay ([\\d,]+) Combat XP worth of (Zombies|Endermen|Enderlings)\\.");
	private static final Pattern EARN = Pattern.compile("^» Earn ([\\d,]+) Quest XP by defeating ");
	/** "41.2 → Revenant Viscera (✯ 349.3 | 1/1)": the only line a sure drop gets. */
	private static final Pattern SURE = Pattern.compile("^[\\d.]+ → (.+?)(?:; fixed odds)?(?: HIT)? \\(✯ [\\d.]+ \\| (?:1/1|guaranteed)\\)$");
	/** How long after a boss dies its drops still count. */
	private static final long AFTER_KILL = 10_000, PAUSE_AFTER = 180_000;
	private static final Gson GSON = new Gson();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("slayer.json");

	private static SlayerProfit instance;

	private final IntSetting discount = add(new IntSetting("discount", "Quest cost discount", "Used when no loan talisman is found in your accessory bag (that is checked for you).", 0, 0, 100, "%"));
	private final BoolSetting sure = add(new BoolSetting("sure", "Count sure drops", "Boss materials like Revenant Viscera, read from the roll lines.", true));
	/** This session's count and the all-time one, each slayer on its own. */
	private final Map<Slayer, Quests> mine = new java.util.EnumMap<>(Slayer.class), ever = new java.util.EnumMap<>(Slayer.class);
	private final Map<String, Quests> mineTier = new LinkedHashMap<>(), everTier = new LinkedHashMap<>();
	private final BoolSetting byTier = add(new BoolSetting("byTier", "Split by tier", "The panel counts only the tier you're doing. All time per tier starts from now; switch this off to see every tier together.", true));
	private Slayer slayer = Slayer.REVENANT;
	private int tier = 5;
	private boolean started, inQuest;
	private long questEvent, spawnedAt, endedAt, cancelledAt;
	/** You cancelled the quest: the panel stays away until another one starts. */
	private boolean cancelled;

	public SlayerProfit() {
		super("slayerProfit", "Slayer Profit", "Drops at market prices minus quest costs, per hour too. Shows while you're doing that slayer, where it's done.", "slayer-panel.json");
		resets(() -> {
			mine.clear();
			ever.clear();
			mineTier.clear();
			everTier.clear();
			started = false;
			keep();
		});
		add(new ActionSetting("resetQuests", "Reset this session's slayers", "Start this session's bosses, costs and drops again.", "Reset", () -> {
			mine.clear();
			mineTier.clear();
			started = false;
		}));
		instance = this;
	}

	@Override
	public void init() {
		load();
		super.init();
		Chat.listen(l -> {
			if (!enabled()) return;
			for (String raw : l.text().split("\\R")) line(raw.trim(), System.currentTimeMillis());
		});
		LootFeed.listen(loot -> {
			long now = System.currentTimeMillis();
			if (enabled() && counting(now)) loot(loot.drop().item(), loot.drop().count(), now);
		});
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> lookedAt = 0);
		ClientTickEvents.END_CLIENT_TICK.register(this::lookForLoan);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (enabled() && mc.level != null) scoreboard(Area.sidebar(), System.currentTimeMillis());
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			// A reading of the sack from before the kill, to compare the one after it with.
			if (enabled() && checksSacks() && inQuest && mc.level != null) SackCheck.reading(SackCheck.SLAYER);
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (started) keep();
		});
	}

	private boolean counting(long now) {
		return inQuest || now - endedAt < AFTER_KILL;
	}

	private void line(String line, long now) {
		if (Chat.fromPlayer(line)) return;
		Matcher m;
		if ((m = SLAY.matcher(line)).find()) {
			slayer = m.group(2).equals("Zombies") ? Slayer.REVENANT : Slayer.VOIDGLOOM;
			long xp = Long.parseLong(m.group(1).replace(",", ""));
			tier = xp <= 300 ? 1 : xp <= 2_600 ? 2 : xp <= 8_000 ? 3 : xp <= 12_000 || xp == 22_000 ? 4 : 5;
			begin(now);
		} else if ((m = EARN.matcher(line)).find()) {
			slayer = Slayer.VOIDBOUND;
			long xp = Long.parseLong(m.group(1).replace(",", ""));
			tier = xp <= 1_000 ? 1 : xp <= 2_250 ? 2 : xp <= 4_500 ? 3 : xp <= 7_500 ? 4 : 5;
			begin(now);
		} else if (line.startsWith("☠ SLAYER BOSS SPAWNING")) {
			spawnedAt = now;
			quested(now);
		} else if (line.contains("SLAYER BOSS SLAIN")) {
			quested(now);
			for (Quests s : quests()) {
				s.bosses++;
				if (spawnedAt > 0) {
					s.killMs += now - spawnedAt;
					s.timed++;
				}
			}
			spawnedAt = 0;
			inQuest = false;
			endedAt = now;
			expect(now, AFTER_KILL);
			if (checksSacks()) SackCheck.slayerKill();
			keep();
		} else if (line.startsWith("SLAYER QUEST FAILED") || line.contains("Slayer quest cancelled")) {
			if (line.contains("cancelled")) {
				cancelled = true;
				cancelledAt = now;
			}
			inQuest = false;
			spawnedAt = 0;
		} else if (sure.on() && counting(now) && (m = SURE.matcher(line)).matches() && !m.group(1).equals("DragonLootDrop")) {
			loot(m.group(1), 1, now);
		}
	}

	private void begin(long now) {
		quested(now);
		inQuest = true;
		cancelled = false;
		cancelledAt = 0;
		long fee = fee();
		lookedAt = 0;
		for (Quests s : quests()) {
			s.quests++;
			s.fees += fee;
		}
		keep();
	}

	private long fee() {
		int loan = Config.get().slayerLoan;
		return slayer.fees[tier - 1] * (100 - (loan > 0 ? loan : discount.get())) / 100;
	}

	/** The quest's line on the scoreboard: "Voidgloom Seraph IV". */
	private static final Pattern BOARD = Pattern.compile("^(Revenant Horror|Voidgloom Seraph|Voidbound[A-Za-z ]*?|Umbral Wyrmling|Dreadfang Drake|Abyssal Harbinger|Endermauler|Nihil[A-Za-z ]*?)(?: (V|IV|III|II|I))?$");
	private long boardAt;

	private void scoreboard(List<String> lines, long now) {
		if (lines.isEmpty()) return;
		for (String line : lines) {
			Matcher m = BOARD.matcher(line.replaceAll("[^A-Za-z0-9 ]", "").replaceAll(" +", " ").trim());
			if (!m.matches()) continue;
			// Just after a kill the old line can linger for a moment.
			if (!inQuest && (now - endedAt < AFTER_KILL || now - cancelledAt < AFTER_KILL)) return;
			cancelled = false;
			slayer = m.group(1).startsWith("Revenant") ? Slayer.REVENANT : m.group(1).startsWith("Voidgloom") ? Slayer.VOIDGLOOM : Slayer.VOIDBOUND;
			// The top Voidbound bosses carry no numeral.
			int numeral = m.group(2) == null ? m.group(1).startsWith("Nihil") ? 5 : m.group(1).equals("Endermauler") ? 4 : 0 : List.of("I", "II", "III", "IV", "V").indexOf(m.group(2)) + 1;
			if (numeral == 0) continue;
			tier = numeral;
			if (!inQuest) quested(now);
			inQuest = true;
			boardAt = now;
			return;
		}
		// Gone from the scoreboard: the quest was dropped without a line in chat.
		if (inQuest && boardAt > 0 && now - boardAt > 5_000) {
			inQuest = false;
			boardAt = 0;
		}
	}

	/** Reads made-up scoreboard lines, for the game test. */
	public static String testBoard(String... lines) {
		instance.endedAt = 0;
		instance.cancelledAt = 0;
		instance.scoreboard(List.of(lines), System.currentTimeMillis());
		return instance.slayer.label + " " + instance.tier + " active=" + instance.inQuest;
	}

	/** The talismans that take coins off a quest's start cost, in percent. */
	private static final Pattern LOAN = Pattern.compile("(?i)(big[_ ]loan|small[_ ]loan|spare[_ ]change[_ ]talisman)");
	private long lookedAt, askedAt;

	private static int loanIn(String text) {
		int best = 0;
		Matcher m = LOAN.matcher(text);
		while (m.find()) {
			char first = Character.toLowerCase(m.group(1).charAt(0));
			best = Math.max(best, first == 'b' ? 35 : m.group(1).toLowerCase(Locale.ROOT).startsWith("small") ? 25 : 10);
		}
		return best;
	}

	private static void loan(int percent) {
		if (Config.get().slayerLoan == percent) return;
		Config.get().slayerLoan = percent;
		Config.save();
	}

	/**
	 * Finds your loan talisman: in the accessory bag when you have it open, else in your profile on dragsim.co, asked
	 * after joining and when a quest starts, at most every five minutes.
	 */
	private void lookForLoan(Minecraft mc) {
		if (!enabled() || mc.player == null) return;
		if (mc.screen instanceof AbstractContainerScreen<?> screen && screen.getTitle().getString().contains("Accessory Bag")) {
			int found = 0;
			for (var slot : screen.getMenu().slots) {
				if (slot.container == mc.player.getInventory() || slot.getItem().isEmpty()) continue;
				found = Math.max(found, loanIn(ItemData.stampedId(slot.getItem()) + " " + slot.getItem().getHoverName().getString()));
			}
			// A bag can run to more than one page, so a page without one says nothing.
			if (found > Config.get().slayerLoan) loan(found);
		}
		long now = System.currentTimeMillis();
		if (lookedAt != 0 || now - askedAt < 300_000 && askedAt != 0) return;
		lookedAt = now;
		askedAt = now;
		Http.json("/api/player/" + Http.encode(mc.getUser().getName()) + "?mode=main").thenAccept(json -> mc.execute(() -> {
			if (json != null && json.isJsonObject() && json.getAsJsonObject().get("profile") instanceof JsonObject profile) {
				JsonElement bag = profile.get("accessory_bag");
				if (bag != null && !bag.isJsonNull()) loan(loanIn(bag.toString()));
			}
		}));
	}

	@Override
	void arrived(String item, int count, long now) {
		item = canonical(item);
		if (counted(item)) loot(item, count, now);
	}

	private void loot(String item, int count, long now) {
		item = canonical(item);
		if (!has(dropsOf(slayer.label), item)) return;
		InventoryDrops.said(item, count, now);
		SackCheck.counted(this, item, count);
		if (checksSacks()) SackCheck.dropped(item, SackCheck.SLAYER);
		quested(now);
		for (Quests s : quests()) s.drops.merge(item, count, Integer::sum);
	}

	/** Whether a rise in this item's count in the Slayer Sack is loot of the slayer you're doing. */
	boolean sackDrop(String item) {
		return has(dropsOf(slayer.label), canonical(item));
	}

	@Override
	void fromSack(String item, int count) {
		item = canonical(item);
		for (Quests s : quests()) s.drops.merge(item, count, Integer::sum);
		keep();
	}

	/** One slayer's totals from Dragsim Utils (added to the all-time count): quests started, bosses killed, fees paid, time spent and drops. */
	public void importTotals(String slayerName, int kills, int starts, long coins, long ms, Map<String, Integer> items) {
		Slayer which = null;
		for (Slayer s : Slayer.values()) if (s.label.equals(slayerName)) which = s;
		if (which == null) return;
		Quests q = of(ever, which);
		q.quests += starts;
		q.bosses += kills;
		q.fees += coins;
		q.activeMs += ms;
		items.forEach((item, n) -> q.drops.merge(canonical(item), n, Integer::sum));
		keep();
	}

	private List<Quests> quests() {
		return List.of(of(mine, slayer), of(ever, slayer), of(mineTier), of(everTier));
	}

	private static Quests of(Map<Slayer, Quests> map, Slayer slayer) {
		return map.computeIfAbsent(slayer, k -> new Quests());
	}

	private Quests of(Map<String, Quests> map) {
		return map.computeIfAbsent(slayer.name() + ":" + tier, k -> new Quests());
	}

	/** What the panel shows: this tier's count, or the slayer's as a whole. */
	private Quests current() {
		boolean session = view.get() == View.SESSION;
		return byTier.on() ? of(session ? mineTier : everTier) : of(session ? mine : ever, slayer);
	}

	private void load() {
		try {
			if (!Files.exists(FILE)) return;
			JsonObject saved = GSON.fromJson(readSaved(FILE), JsonObject.class);
			if (saved == null) return;
			if (saved.has("drops")) {
				// From when every slayer shared one count: give each its own drops, and the rest to the one with more.
				Quests all = GSON.fromJson(saved, Quests.class);
				long eman = all.drops.keySet().stream().filter(item -> has(dropsOf(Slayer.VOIDGLOOM.label), item) && !has(dropsOf(Slayer.REVENANT.label), item)).count();
				Slayer main = eman * 2 > all.drops.size() ? Slayer.VOIDGLOOM : Slayer.REVENANT;
				Slayer side = main == Slayer.REVENANT ? Slayer.VOIDGLOOM : Slayer.REVENANT;
				for (var it = all.drops.entrySet().iterator(); it.hasNext(); ) {
					var d = it.next();
					if (has(dropsOf(side.label), d.getKey()) && !has(dropsOf(main.label), d.getKey())) {
						of(ever, side).drops.put(d.getKey(), d.getValue());
						it.remove();
					}
				}
				all.drops.putAll(of(ever, main).drops);
				ever.put(main, all);
				return;
			}
			if (saved.get("tiers") instanceof JsonObject tiers) for (var e : tiers.entrySet()) everTier.put(e.getKey(), GSON.fromJson(e.getValue(), Quests.class));
			for (Slayer one : Slayer.values()) {
				Quests q = GSON.fromJson(saved.get(one.name()), Quests.class);
				if (q != null && q.drops != null) ever.put(one, q);
			}
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Could not read the slayer totals", e);
		}
	}

	/** Adds the time since the last thing that happened, unless it was long enough ago to be a break. */
	private void quested(long now) {
		if (started && now - questEvent < PAUSE_AFTER) for (Quests s : quests()) s.activeMs += now - questEvent;
		started = true;
		questEvent = now;
	}

	/** The all-time slayer totals go to the file with the others' autosave and on leaving a server, not only at shutdown. */
	@Override
	void flush() {
		if (started) keep();
	}

	private void keep() {
		try {
			JsonObject out = GSON.toJsonTree(ever).getAsJsonObject();
			out.add("tiers", GSON.toJsonTree(everTier));
			writeSaved(FILE, GSON.toJson(out));
		} catch (IOException e) {
			dev.zenith.Zenith.LOG.warn("Could not save the slayer totals", e);
		}
	}

	/** Feeds one chat line, for the game test; returns the session in short. */
	public static String test(String line) {
		instance.line(line, System.currentTimeMillis());
		Quests s = of(instance.mine, instance.slayer);
		return instance.slayer.label + " " + instance.tier + " quests=" + s.quests + " bosses=" + s.bosses + " fees=" + s.fees + " drops=" + s.drops;
	}

	@Override
	public String id() {
		return "slayer";
	}

	@Override
	public String name() {
		return "Slayer profit";
	}

	/** The mobs of {@link DropTable} that are this slayer's bosses, lowest tier first. */
	private static List<String> tiersOf(String group) {
		if (group.equals(Slayer.REVENANT.label)) return List.of("Revenant Horror I", "Revenant Horror II", "Revenant Horror III", "Revenant Horror IV", "Atoned Horror");
		if (group.equals(Slayer.VOIDGLOOM.label)) return List.of("Voidgloom Seraph II", "Voidgloom Seraph III", "Voidgloom Seraph IV", "Riftborn Seraph");
		if (group.equals(Slayer.VOIDBOUND.label)) return List.of("Umbral Wyrmling", "Dreadfang Drake", "Abyssal Harbinger", "Endermauler", "Nihil, the Eclipsed One");
		return List.of();
	}

	private static List<String> dropsOf(String group) {
		return DropTable.of(tiersOf(group)::contains);
	}

	private static boolean has(List<String> list, String item) {
		return list.stream().anyMatch(item::equalsIgnoreCase);
	}

	/** Only what a slayer boss is known to drop is listed: whatever else turns up during a quest isn't the slayer's. */
	@Override
	java.util.Set<String> seen() {
		return java.util.Set.of();
	}

	@Override
	List<String> known() {
		return java.util.Arrays.stream(Slayer.values()).flatMap(s -> dropsOf(s.label).stream()).distinct().toList();
	}

	/** Each slayer under its bosses' names, a folding list for every tier. */
	@Override
	public java.util.Map<String, List<String>> groups() {
		var out = new java.util.LinkedHashMap<String, List<String>>();
		for (Slayer s : Slayer.values()) for (String boss : tiersOf(s.label)) out.put(s.label + "|" + boss, DropTable.of(boss::equals));
		return out;
	}

	/** Each slayer has its own switches, so a drop two of them share can count for one and not the other. */
	@Override
	public boolean counted(String group, String item) {
		group = group.split("\\|")[0];
		Boolean chosen = Config.get().trackerDrops.getOrDefault(id(), Map.of()).get((group + ":" + item).toLowerCase(Locale.ROOT));
		return chosen != null ? chosen : has(dropsOf(group), item);
	}

	@Override
	public void setCounted(String group, String item, boolean on) {
		group = group.split("\\|")[0];
		Config.get().trackerDrops.computeIfAbsent(id(), k -> new LinkedHashMap<>()).put((group + ":" + item).toLowerCase(Locale.ROOT), on);
	}

	/** For the slayer you're doing: another slayer's drops never count towards it. */
	@Override
	public boolean counted(String item) {
		return has(dropsOf(slayer.label), item) && counted(slayer.label, item);
	}

	private final dev.zenith.setting.BoolSetting hideInHub = add(new dev.zenith.setting.BoolSetting("hideInHub", "Hide in the hub", "Slayers can't be fought in the hub, so the panel stays out of it.", true));

	@Override
	boolean active() {
		if (!started || cancelled) return false;
		if (hideInHub.on() && Area.place() == Area.Place.HUB) return false;
		// Only where this slayer is fought, so the Revenant panel stays out of the End and the like.
		Area.Place at = Area.place();
		boolean here = switch (slayer) {
			case REVENANT -> at != Area.Place.END && at != Area.Place.VOID_SEPULTURE && at != Area.Place.DUNGEON && at != Area.Place.RIFT;
			case VOIDGLOOM -> Area.inEnd() || at == Area.Place.RIFT;
			case VOIDBOUND -> at == Area.Place.RIFT || at == Area.Place.UNKNOWN;
		};
		return here && (idle.get() == 0 || inQuest || System.currentTimeMillis() - questEvent < idle.get() * 60_000L);
	}

	@Override
	boolean empty() {
		return view.get() == View.SESSION && current().quests == 0;
	}

	@Override
	String title() {
		return slayer.label + (byTier.on() ? " " + tier : "") + " §8· §7" + view.get().label;
	}

	@Override
	List<Row> rows() {
		Quests s = current();
		double earned = worth(s.drops), profit = earned - s.fees;
		List<Row> out = new ArrayList<>();
		out.add(new Row("Bosses", Integer.toString(s.bosses), WHITE));
		addActivityRate(out, "Kills per hour", s.bosses, s.activeMs);
		out.add(new Row("Drops", signed(earned), GREEN));
		out.add(new Row("Quest costs", signed(-s.fees), RED));
		out.add(new Row("Profit", signed(profit), profit < 0 ? RED : GREEN));
		// Under a minute of play says nothing about an hour of it.
		out.add(new Row("Time", time(s.activeMs), WHITE));
		out.add(new Row("Per hour", hourly(profit, s.activeMs), profit < 0 ? RED : GREEN));
		out.add(new Row("Avg kill", s.timed == 0 ? "..." : String.format(Locale.ROOT, "%.1fs", s.killMs / 1000.0 / s.timed), WHITE));
		List<Row> best = dropRows(s.drops);
		if (!best.isEmpty()) out.add(Row.divider());
		out.addAll(best);
		return out;
	}

	@Override
	List<Row> sample() {
		return List.of(new Row("Bosses", "24", WHITE), new Row("Drops", "+182.4M", GREEN), new Row("Quest costs", "-108M", RED),
				new Row("Profit", "+74.4M", GREEN), new Row("Time", "21m 4s", WHITE), new Row("Per hour", "+212M", GREEN), new Row("Avg kill", "4.2s", WHITE), Row.divider(),
				new Row("Revenant Viscera", "96M", GOLD, "Revenant Viscera", 24));
	}
}
