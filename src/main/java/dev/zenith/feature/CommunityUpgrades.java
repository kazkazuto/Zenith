package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.setting.BoolSetting;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The upgrade running in the Community Shop: counts down from what its menu last said, and tells you when it's done. */
public final class CommunityUpgrades extends Panel {
	private static final Pattern MENU = Pattern.compile("(?i)^(?:community (?:shop|(?:account |profile )?upgrades?)|(?:account|profile) (?:&|and) (?:account|profile) upgrades|(?:account|profile) upgrades?)\\b.*");
	private static final Pattern LEFT = Pattern.compile("(?i)^(?:time (?:remaining|left)|remaining(?: time)?|ready in|(?:completes?|finish(?:es)?|ends) in)\\s*:?\\s*(.+)$");
	private static final Pattern CLOCK = Pattern.compile("(?:(\\d{1,3}):)?(\\d{1,3}):([0-5]\\d)");
	private static final Pattern UNIT = Pattern.compile("(?i)(\\d{1,4})\\s*(d|h|m|s)(?:ays?|(?:ou)?rs?|in(?:ute)?s?|ec(?:ond)?s?)?(?![a-z])");
	private static final Pattern LEVEL = Pattern.compile("(?i)\\s+(?:(?:level|tier)\\s+)?(?:\\d{1,2}|[IVX]{1,5})$");
	/** The menu's tabs and its clock repeat the running upgrade's time under names of their own. */
	private static final Pattern TAB = Pattern.compile("(?i)^(?:(?:community|account|profile)(?: (?:&|and) (?:account|profile))? (?:shop|upgrades?)|upgrades?)$");
	/** The whole shop has one title; the tab that's open says so. */
	private static final Pattern SHOP = Pattern.compile("(?i)^community shop\\b.*");
	private static final Pattern OPEN = Pattern.compile("(?i)^currently selected\\b.*");
	private static final Pattern FOR_SALE = Pattern.compile("(?i).* (?:skin|dye|rune|sound)$");
	private static final Pattern RUNNING = Pattern.compile("(?i)^upgrade in progress\\b.*");
	private static final Pattern STARTED = Pattern.compile("^Started your (?:profile|account) upgrade!(?: ?\\(?x\\d+\\)?)?$");
	private static final Pattern COLLECTED = Pattern.compile("^(?:Profile|Account) upgrade completed!(?: ?\\(?x\\d+\\)?)?$");

	private final BoolSetting onlyDone = add(new BoolSetting("onlyDone", "Only show it when it's done", "Keeps the panel away while an upgrade is still running.", false));
	private int ticks;
	/** Just after collecting, the open menu can still hold the old item. */
	private long quietUntil;
	/** Started but not timed yet: the menu it was started in may close before it shows a time. */
	private boolean untimed;
	private Object level;
	private long joined;

	public CommunityUpgrades() {
		super("communityUpgrades", "Community Upgrades", "Counts down your running Community Shop upgrade and tells you when it's ready to collect, even after a restart. Open the Community Shop while one is running so it can read the time. From Eclipse by StylerWKeys.", Category.DISPLAY, true, .005f, .5f);
	}

	private static Map<String, Long> saved() {
		return Config.get().communityUpgrades;
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> line(l.text().strip(), System.currentTimeMillis()));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != level) {
				level = mc.level;
				joined = System.currentTimeMillis();
			}
			if (!enabled() || mc.player == null || ++ticks % 10 != 0) return;
			long now = System.currentTimeMillis();
			if (tidy()) Config.save();
			if (mc.screen instanceof AbstractContainerScreen<?> menu && MENU.matcher(Text.plain(menu.getTitle()).strip()).matches()) read(mc, menu, now);
			// Give the lobby a moment, so it isn't lost behind the loading screen.
			else if (mc.screen == null && now - joined > 4000) remind(mc, now);
		});
	}

	/** Takes out what was never an upgrade: the tab and the clock that 6.9.1 test builds saved, and the fire sales 7.0.0 did. */
	static boolean tidy() {
		// Only one upgrade runs at a time, so several that end at the same moment are a sale.
		List<Long> ends = new ArrayList<>(saved().values());
		return saved().entrySet().removeIf(e -> TAB.matcher(e.getKey()).matches() || RUNNING.matcher(e.getKey()).matches() || FOR_SALE.matcher(e.getKey()).matches()
				|| java.util.Collections.frequency(ends, e.getValue()) > 1);
	}

	void line(String line, long now) {
		if (COLLECTED.matcher(line).matches()) {
			untimed = false;
			quietUntil = now + 3000;
			// Speeding one up collects it early, and only one of them can be running: the nearest to done goes.
			saved().entrySet().stream().min(Map.Entry.comparingByValue(java.util.Comparator.comparingLong(Math::abs))).ifPresent(e -> {
				saved().remove(e.getKey());
				Config.save();
			});
		} else if (STARTED.matcher(line).matches()) {
			untimed = true;
			quietUntil = 0;
		}
	}

	private void read(Minecraft mc, AbstractContainerScreen<?> menu, long now) {
		if (now < quietUntil) return;
		Map<String, List<String>> items = new java.util.LinkedHashMap<>();
		for (Slot slot : menu.getMenu().slots) {
			if (slot.container == mc.player.getInventory() || !slot.hasItem()) continue;
			ItemStack stack = slot.getItem();
			items.putIfAbsent(Items.name(stack).strip(), PetBinds.lore(stack).stream().map(s -> s.replaceAll("§.", "").strip()).toList());
		}
		if (upgrades(Text.plain(menu.getTitle()).strip(), items)) items.forEach((item, lore) -> see(item, lore, now));
	}

	/** Whether the page that's open is the one with the upgrades. The shop's others have times too, like its fire sales. */
	static boolean upgrades(String title, Map<String, List<String>> items) {
		return !SHOP.matcher(title).matches()
				|| items.entrySet().stream().anyMatch(e -> TAB.matcher(e.getKey()).matches() && e.getValue().stream().anyMatch(l -> OPEN.matcher(l).matches()));
	}

	void see(String item, List<String> lore, long now) {
		if (TAB.matcher(item).matches()) return;
		long left = -1;
		String above = "";
		for (String line : lore) {
			if ((left = left(line)) >= 0) break;
			if (!line.isBlank()) above = line;
		}
		if (left <= 0) return;
		// The clock names the upgrade right above its time.
		if (RUNNING.matcher(item).matches()) item = above;
		String name = LEVEL.matcher(item).replaceFirst("").strip();
		if (name.isEmpty()) return;
		untimed = false;
		long due = now + left, old = Math.abs(saved().getOrDefault(name, 0L));
		// The menu may only say whole minutes; keep the first reading unless it's really off.
		if (Math.abs(due - old) < 70_000) return;
		saved().put(name, due);
		Config.save();
	}

	private static void remind(Minecraft mc, long now) {
		List<String> done = settle(now);
		if (done.isEmpty()) return;
		mc.gui.setTimes(0, 60, 10);
		mc.gui.setSubtitle(Component.literal("§f" + String.join("§7, §f", done)));
		mc.gui.setTitle(Component.literal("§a§lUPGRADE READY"));
		Toasts.show("§aCommunity upgrade ready: §f" + String.join(", ", done), 0xFF55FF55);
		mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1, 1.4f);
	}

	/** The ones that have just finished. A time below 0 has already been told. */
	static List<String> settle(long now) {
		List<String> done = new ArrayList<>();
		for (var e : saved().entrySet()) {
			if (e.getValue() <= 0 || e.getValue() > now) continue;
			done.add(e.getKey());
			e.setValue(-e.getValue());
		}
		if (!done.isEmpty()) Config.save();
		return done;
	}

	/** Milliseconds left in a line of the menu; -1 when it isn't about time. */
	static long left(String line) {
		Matcher m = LEFT.matcher(line);
		if (!m.matches()) return -1;
		String text = m.group(1).strip();
		Matcher clock = CLOCK.matcher(text);
		if (clock.matches()) return ((clock.group(1) == null ? 0 : Long.parseLong(clock.group(1))) * 3600 + Long.parseLong(clock.group(2)) * 60 + Long.parseLong(clock.group(3))) * 1000;
		long seconds = 0;
		boolean any = false;
		for (Matcher u = UNIT.matcher(text); u.find(); any = true) {
			seconds += Long.parseLong(u.group(1)) * switch (u.group(2).toLowerCase(Locale.ROOT)) {
				case "d" -> 86400;
				case "h" -> 3600;
				case "m" -> 60;
				default -> 1;
			};
		}
		return any ? seconds * 1000 : -1;
	}

	static String countdown(long ms) {
		long s = Math.max(0, (ms + 999) / 1000), d = s / 86400, h = s / 3600 % 24, m = s / 60 % 60;
		return d > 0 ? d + "d " + h + "h " + m + "m" : h > 0 ? h + "h " + m + "m" : time(ms);
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("Minion Slots", "2h 15m", -1));
		long now = System.currentTimeMillis();
		List<Row> out = new ArrayList<>();
		saved().entrySet().stream().sorted(Map.Entry.comparingByValue(java.util.Comparator.comparingLong(Math::abs))).forEach(e -> {
			long due = Math.abs(e.getValue());
			if (due <= now) out.add(new Row(e.getKey(), "Ready", 0xFF55FF55));
			else if (!onlyDone.on()) out.add(new Row(e.getKey(), countdown(due - now), -1));
		});
		if (out.isEmpty() && untimed && !onlyDone.on()) out.add(new Row("Upgrade started", "Open the shop to time it", 0xFFAAAAAA));
		return out;
	}
}
