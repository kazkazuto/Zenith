package dev.zenith.feature.price;

import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.feature.Advent;
import dev.zenith.feature.Afk;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Counts the drops that go straight into sacks. A chat line names such a drop but not always how many came, so after
 * one the sack is read in the background ("/sacks", right-click the sack, read what's "Stored", close) and compared
 * with the reading before it. What rose by more than chat already counted is added to the tracker.
 *
 * <p>Only rises from drops count: a sack you open yourself is followed without counting anything, and depositing,
 * withdrawing or buying forgets the old readings, so the next one starts fresh.
 */
public final class SackCheck {
	static final String DRAGON = "Dragon Sack", RIFT = "Rift Sack", SLAYER = "Slayer Sack";
	private static final String MAIN = "sack of sacks";
	private static final Pattern STORED = Pattern.compile("^Stored: ([\\d,]+)\\s*/\\s*[\\d,]+");
	/** Lines saying items moved in or out of your sacks or reached you some other way than a drop. */
	private static final Pattern MOVED = Pattern.compile("^(?:Deposited |Withdrew |You bought |You claimed |You purchased |\\[Bazaar\\] |Trade completed)");
	private static final long TIMEOUT = 4_000, FORGET = 600_000;
	/** A hidden window is read once nothing new has arrived in it for this long (or after {@code FILL_LIMIT}). */
	private static final long FILL_WAIT = 350, FILL_LIMIT = 2_000, EMPTY_WAIT = 1_500;

	/** A drop already counted (or items used up, when negative), not to be counted again from the sack. */
	private record Counted(Tracker by, String item, int count, long at) {
	}

	private enum State { IDLE, MAIN_WINDOW, SACK_WINDOW }

	private static final List<Counted> COUNTED = new ArrayList<>();
	/** The last reading of each sack, item name (lower case) to how many. */
	private static final Map<String, Map<String, Integer>> READINGS = new HashMap<>();
	/** Sacks read through every page since the readings were last forgotten. */
	private static final java.util.Set<String> COMPLETE = new java.util.HashSet<>();
	/** The counts and names from the pages of the sack being read, gathered before comparing. */
	private static final Map<String, Integer> PAGES = new HashMap<>();
	private static final Map<String, String> PAGE_NAMES = new HashMap<>();
	private static final int MOST_PAGES = 6;
	private static int page;
	/** Whether anything has arrived since the last page was asked for. */
	private static boolean arrived;
	/** Sacks to read, each with the earliest time to do it. */
	private static final Map<String, Long> WANTED = new java.util.LinkedHashMap<>();
	private static SlayerProfit slayer;
	/** When a slayer boss last died, and when the Slayer Sack was last read. */
	private static long slainAt, slayerReadAt;
	private static boolean started;

	private static State state = State.IDLE;
	private static String asking;
	private static int window = -1, failures;
	private static long askedAt, notBefore, doneAt = -1, lastScreenAt, lastSignAt, swallowUntil;
	private static boolean sending;
	/** The hidden window's top slots as they stand now: menus can arrive empty and fill in slot by slot. */
	private static final List<ItemStack> ITEMS = new ArrayList<>();
	/** Whether the whole window has been sent (which also says how big it is), and the latest state id. */
	private static int stateId;
	/** How many slots the hidden menu has of its own, and what has arrived for it (for the log when it goes wrong). */
	private static int top, contents, updates, sent;
	private static long openedAt, readAt;

	private SackCheck() {
	}

	static void watch(Tracker tracker) {
		if (tracker instanceof SlayerProfit s) slayer = s;
		if (started) return;
		started = true;
		ClientTickEvents.END_CLIENT_TICK.register(SackCheck::tick);
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
			READINGS.clear();
			COMPLETE.clear();
			COUNTED.clear();
			WANTED.clear();
			slainAt = 0;
			reset();
		});
		Chat.listen(l -> {
			if (!Chat.fromPlayer(l.text()) && MOVED.matcher(l.text().trim()).find()) {
				READINGS.clear();
				COMPLETE.clear();
				slainAt = 0;
			}
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> container) own(container);
		});
	}

	// ------------------------------------------------------------------ what trackers report

	/** A drop a tracker has counted: the sack's rise by this much is already accounted for. */
	static void counted(Tracker by, String item, int count) {
		COUNTED.add(new Counted(by, key(item), count, System.currentTimeMillis()));
	}

	/** Check the sacks these drops of {@code item} landed in, a moment from now, so more of them can land first. */
	static void dropped(String item, String sack) {
		String k = key(item);
		want(k.equals("goop") || k.equals("rift pass") || k.equals("warden catalyst") ? RIFT : sack, 1_500);
	}

	/** Takes a first reading of these sacks, if there is none, so the next drop has something to be compared with. */
	static void reading(String... sacks) {
		for (String sack : sacks) if (!COMPLETE.contains(sack)) want(sack, 1_000);
	}

	/** A slayer boss died: whatever its drops added to the Slayer Sack counts. */
	static void slayerKill() {
		slainAt = System.currentTimeMillis();
		want(SLAYER, 1_200);
	}

	private static void want(String sack, long delay) {
		// A check already waiting keeps its time: more kills in the meantime must not keep putting it off.
		WANTED.putIfAbsent(sack, System.currentTimeMillis() + delay);
	}

	// ------------------------------------------------------------------ comparing

	private static String key(String item) {
		return item.trim().toLowerCase(Locale.ROOT);
	}

	/** Whether a boss died since the Slayer Sack was last read, so its rises are loot. Marks it read. */
	private static boolean sinceKill(String sack) {
		if (!sack.equals(SLAYER)) return false;
		// A kill just before the last reading may only have reached the sack after it, so it still counts for this one.
		boolean kill = slainAt > 0 && slainAt >= slayerReadAt - 3_000;
		slayerReadAt = System.currentTimeMillis();
		return kill;
	}

	/** Compares a reading (of one page or several) with the one before it, counts what drops added, and keeps it. */
	private static void settle(String sack, Map<String, Integer> now, Map<String, String> names, boolean kill) {
		long at = System.currentTimeMillis();
		COUNTED.removeIf(c -> at - c.at > FORGET);
		// Kept over the reading before: one page of a sack doesn't say anything about the others.
		Map<String, Integer> before = READINGS.get(sack);
		Map<String, Integer> kept = before == null ? new HashMap<>() : new HashMap<>(before);
		kept.putAll(now);
		READINGS.put(sack, kept);
		for (Map.Entry<String, Integer> e : now.entrySet()) {
			String item = e.getKey();
			List<Counted> mine = COUNTED.stream().filter(c -> c.item.equals(item)).toList();
			COUNTED.removeAll(mine);
			// Nothing to compare with (sacks list what they can hold, so a missing line means a half-sent window).
			if (before == null || !before.containsKey(item)) continue;
			// The slayer and zealot panels can both count one and the same drop: it only arrived once.
			int twice = Math.min(mine.stream().filter(c -> c.by instanceof SlayerProfit).mapToInt(Counted::count).sum(),
					mine.stream().filter(c -> c.by instanceof ZealotProfit).mapToInt(Counted::count).sum());
			int gain = e.getValue() - before.get(item) - mine.stream().mapToInt(Counted::count).sum() + twice;
			if (gain <= 0) continue;
			String name = names.get(item);
			// The Slayer Sack after a kill: every rise in one of this slayer's drops is loot, chat line or not.
			if (kill && slayer != null && slayer.sackDrop(name)) {
				add(slayer, name, gain);
				continue;
			}
			// Otherwise only an item chat named counts. Goop comes one or two at a time (the Goop pet's perk), so each
			// drop can be short by one at most; zealots' own drops are served before the Disturbed's listed rewards.
			int most = item.equals("goop") ? 1 : 64;
			for (Counted c : mine.stream().filter(c -> c.by != null && c.count > 0)
					.sorted(java.util.Comparator.comparingInt(c -> c.by instanceof ZealotProfit ? 0 : 1)).toList()) {
				int extra = (int) Math.min(gain, (long) most * c.count);
				if (extra <= 0) break;
				add(c.by, name, extra);
				gain -= extra;
			}
		}
	}

	private static void add(Tracker to, String item, int count) {
		if (!to.enabled() || !to.checksSacks()) return;
		dev.zenith.Zenith.LOG.info("[Zenith] Sack check: {} more {} for {}", count, item, to.id);
		to.fromSack(item, count);
	}

	/** The items and counts a sack window holds, read from each item's "Stored: 9/25,000" line. */
	private static Map<String, Integer> read(List<ItemStack> items, Map<String, String> names) {
		Map<String, Integer> out = new HashMap<>();
		for (ItemStack stack : items) {
			if (stack.isEmpty()) continue;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			for (Component line : lore.lines()) {
				Matcher m = STORED.matcher(Text.plain(line).trim());
				if (!m.find()) continue;
				// The name the trackers count it under, so chat's count and the sack's are the same item.
				String name = Tracker.canonical(Items.name(stack).strip());
				out.merge(key(name), Integer.parseInt(m.group(1).replace(",", "")), Integer::sum);
				names.put(key(name), name);
				break;
			}
		}
		return out;
	}

	private static String sackTitled(String title) {
		for (String sack : new String[]{DRAGON, RIFT, SLAYER}) if (title.equalsIgnoreCase(sack)) return sack;
		return null;
	}

	/** A sack you opened yourself: read as it opens (counting what drops added until then), then only followed. */
	private static void own(AbstractContainerScreen<?> screen) {
		String sack = sackTitled(Text.plain(screen.getTitle()).trim());
		if (sack == null) {
			if (Text.plain(screen.getTitle()).toLowerCase(Locale.ROOT).contains(MAIN)) note(screen);
			return;
		}
		java.util.Set<String> seen = new java.util.HashSet<>();
		Boolean[] kill = {null};
		ScreenEvents.afterTick(screen).register(s -> {
			Minecraft mc = Minecraft.getInstance();
			List<ItemStack> items = new ArrayList<>();
			for (var slot : screen.getMenu().slots) if (mc.player != null && slot.container != mc.player.getInventory()) items.add(slot.getItem());
			Map<String, String> names = new HashMap<>();
			Map<String, Integer> now = read(items, names);
			if (now.isEmpty()) return;
			// Items showing for the first time (the first page, or one you turned to) are compared; the rest followed.
			Map<String, Integer> fresh = new HashMap<>(now);
			fresh.keySet().removeAll(seen);
			Map<String, Integer> reading = READINGS.get(sack);
			if (reading != null) for (var e : now.entrySet()) if (seen.contains(e.getKey())) reading.put(e.getKey(), e.getValue());
			COUNTED.removeIf(c -> seen.contains(c.item) && now.containsKey(c.item));
			if (fresh.isEmpty()) return;
			if (kill[0] == null) kill[0] = sinceKill(sack);
			seen.addAll(fresh.keySet());
			settle(sack, fresh, names, kill[0]);
		});
	}

	/** Writes where each thing sits in a Sack of Sacks you opened, so a check that can't find one can be traced. */
	private static void note(AbstractContainerScreen<?> screen) {
		int[] ticks = {0};
		ScreenEvents.afterTick(screen).register(s -> {
			if (++ticks[0] != 20) return;
			List<String> seen = new ArrayList<>();
			for (var slot : screen.getMenu().slots) {
				if (slot.index >= screen.getMenu().slots.size() - 36 || slot.getItem().isEmpty()) continue;
				String name = Text.plain(slot.getItem().getHoverName()).trim();
				if (!name.isEmpty()) seen.add(slot.index + " " + name);
			}
			dev.zenith.Zenith.LOG.info("[Zenith] Sack of Sacks you opened has {} slots: {}", screen.getMenu().slots.size() - 36, seen);
		});
	}

	// ------------------------------------------------------------------ the background check

	/** Whether a check is under way (or only just over), so nothing else should open a menu. */
	public static boolean busy() {
		return state != State.IDLE || doneAt > 0 && System.currentTimeMillis() - doneAt < 500;
	}

	/** True while a sound from the server would give the check away. */
	public static boolean muting() {
		long now = System.currentTimeMillis();
		return state != State.IDLE || doneAt > 0 && now - doneAt < 500;
	}

	/** While a check is under way or just over: the server's "close your window" messages are about its hidden menus. */
	public static boolean closing() {
		long now = System.currentTimeMillis();
		return state != State.IDLE || doneAt > 0 && now - doneAt < 2_000;
	}

	private static void reset() {
		state = State.IDLE;
		window = -1;
		asking = null;
		swallowUntil = 0;
	}

	private static void tick(Minecraft mc) {
		long now = System.currentTimeMillis();
		if (mc.screen != null) lastScreenAt = now;
		if (mc.screen instanceof AbstractSignEditScreen) lastSignAt = now;
		if (mc.player == null || mc.getConnection() == null) return;
		if (state != State.IDLE) {
			// You opened something of your own, or the server never answered: leave it.
			if (mc.screen instanceof AbstractContainerScreen<?>) abort(0);
			else if (window >= 0 && (now >= readAt || now - openedAt > FILL_LIMIT)) act(now);
			else if (now - askedAt > TIMEOUT) fail(window < 0 ? "no window came back" : "the window stayed empty");
			return;
		}
		if (now < notBefore || WANTED.values().stream().noneMatch(due -> now >= due)) return;
		// The same care as the advent check: never near a sign or a menu, while AFK, or while that check is out.
		if (mc.screen != null || now - lastSignAt < 5_000 || now - lastScreenAt < 2_500 || Afk.active() || Area.server() == null || Advent.checking()) return;
		state = State.MAIN_WINDOW;
		window = -1;
		askedAt = now;
		sending = true;
		mc.getConnection().sendCommand("sacks");
		sending = false;
	}

	private static void fail(String why) {
		dev.zenith.Zenith.LOG.info("[Zenith] Sack check gave up at {}: {} (menu of {} slots; {} item lists, last {} long; {} single slots)",
				state == State.SACK_WINDOW ? asking : "Sack of Sacks", why, top, contents, sent, updates);
		abort(++failures >= 3 ? 30 * 60_000 : 5_000);
	}

	/** Gives the check up: closes the hidden window, and swallows any window still on its way. */
	private static void abort(long wait) {
		// A menu you opened from the server has already replaced ours; closing now would close yours.
		var screen = Minecraft.getInstance().screen;
		if (!(screen instanceof AbstractContainerScreen<?>) || screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen) close(window);
		if (asking != null) WANTED.putIfAbsent(asking, 0L);
		state = State.IDLE;
		window = -1;
		asking = null;
		long now = System.currentTimeMillis();
		swallowUntil = now + 2_000;
		doneAt = now;
		notBefore = Math.max(notBefore, now + wait);
	}

	/** You typed /sacks yourself while a check was out: yours must show. */
	public static void commandSent(String command) {
		if (sending || !command.trim().toLowerCase(Locale.ROOT).startsWith("sack")) return;
		if (state != State.IDLE) abort(5_000);
		swallowUntil = 0;
	}

	private static void close(int containerId) {
		var connection = Minecraft.getInstance().getConnection();
		if (containerId >= 0 && connection != null) connection.send(new ServerboundContainerClosePacket(containerId));
	}

	private static void click(int containerId, int stateId, int slot, int button) {
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) return;
		connection.send(new ServerboundContainerClickPacket(containerId, stateId, (short) slot, (byte) button,
				ContainerInput.PICKUP, new Int2ObjectOpenHashMap<>(), HashedStack.EMPTY));
	}

	/** A window is opening; true to keep it off screen. */
	public static boolean open(int containerId, Component title, int slots) {
		String t = Text.plain(title).trim();
		boolean main = t.toLowerCase(Locale.ROOT).contains(MAIN);
		if (state == State.IDLE) {
			if (System.currentTimeMillis() >= swallowUntil || !main && sackTitled(t) == null) return false;
			close(containerId);
			return true;
		}
		if (state == State.MAIN_WINDOW ? !main : !t.equalsIgnoreCase(asking)) return false;
		window = containerId;
		askedAt = openedAt = System.currentTimeMillis();
		readAt = openedAt + EMPTY_WAIT;
		ITEMS.clear();
		top = slots;
		contents = updates = sent = 0;
		return true;
	}

	/** A hidden window's items. True when the window is ours. */
	public static boolean content(int containerId, int id, List<ItemStack> items) {
		if (state == State.IDLE || containerId != window || containerId < 0) return false;
		ITEMS.clear();
		// Anything past the menu's own slots is your inventory.
		ITEMS.addAll(items.subList(0, Math.min(items.size(), top)));
		contents++;
		sent = items.size();
		filled(id);
		return true;
	}

	/** A single slot of the hidden window filling in; true when the window is ours. */
	public static boolean slotUpdate(int containerId, int slot, ItemStack stack, int id) {
		if (!ours(containerId)) return false;
		if (slot >= 0 && slot < top) {
			updates++;
			while (ITEMS.size() <= slot) ITEMS.add(ItemStack.EMPTY);
			ITEMS.set(slot, stack);
			filled(id);
		}
		return true;
	}

	public static boolean ours(int containerId) {
		return state != State.IDLE && containerId == window && containerId >= 0;
	}

	private static void filled(int id) {
		stateId = id;
		arrived = true;
		askedAt = System.currentTimeMillis();
		readAt = askedAt + (ITEMS.stream().allMatch(ItemStack::isEmpty) ? EMPTY_WAIT : FILL_WAIT);
	}

	/** The hidden window has settled: open the next sack from the menu, or read the one that's open. */
	private static void act(long now) {
		if (state == State.MAIN_WINDOW) {
			for (var it = WANTED.entrySet().iterator(); it.hasNext(); ) {
				var want = it.next();
				if (now < want.getValue()) continue;
				int slot = slot(ITEMS, want.getKey());
				if (slot < 0) continue;
				asking = want.getKey();
				state = State.SACK_WINDOW;
				PAGES.clear();
				PAGE_NAMES.clear();
				page = 1;
				arrived = true;
				// Off the list now, so a kill while it's being read asks for another read.
				it.remove();
				int from = window;
				window = -1;
				askedAt = now;
				click(from, stateId, slot, 1);
				// A menu that only swaps its items instead of opening a new window keeps this id.
				window = from;
				openedAt = now;
				readAt = now + TIMEOUT;
				ITEMS.clear();
				return;
			}
			if (now - askedAt > 0 && now - openedAt > FILL_LIMIT) {
				List<String> seen = ITEMS.stream().filter(i -> !i.isEmpty()).map(i -> Text.plain(i.getHoverName()).trim()).filter(n -> !n.isEmpty()).toList();
				fail("wanted " + WANTED.keySet() + " but it holds " + seen);
			}
			return;
		}
		if (arrived) {
			Map<String, Integer> read = read(ITEMS, PAGE_NAMES);
			if (read.isEmpty() && PAGES.isEmpty()) {
				if (now - askedAt > TIMEOUT || now - openedAt > TIMEOUT) fail("no stored counts in it");
				return;
			}
			PAGES.putAll(read);
			// Some sacks run over onto more pages.
			int next = slot(ITEMS, "Next");
			if (next >= 0 && page < MOST_PAGES) {
				page++;
				arrived = false;
				int from = window;
				window = -1;
				click(from, stateId, next, 0);
				// The next page may come in this window or a new one.
				window = from;
				askedAt = openedAt = now;
				readAt = now + TIMEOUT;
				return;
			}
		}
		dev.zenith.Zenith.LOG.info("[Zenith] Sack check read {}: {} kinds on {} pages", asking, PAGES.size(), page);
		settle(asking, PAGES, PAGE_NAMES, sinceKill(asking));
		COMPLETE.add(asking);
		failures = 0;
		asking = null;
		int back = slot(ITEMS, "Go Back");
		if (back >= 0 && WANTED.values().stream().anyMatch(due -> now >= due)) {
			state = State.MAIN_WINDOW;
			int from = window;
			click(from, stateId, back, 0);
			askedAt = openedAt = now;
			readAt = now + TIMEOUT;
			ITEMS.clear();
		} else finish();
	}

	private static int slot(List<ItemStack> items, String name) {
		for (int i = 0; i < items.size(); i++) {
			if (!items.get(i).isEmpty() && Text.plain(items.get(i).getHoverName()).trim().equalsIgnoreCase(name)) return i;
		}
		return -1;
	}

	private static void finish() {
		close(window);
		state = State.IDLE;
		window = -1;
		asking = null;
		doneAt = System.currentTimeMillis();
	}
}
