package dev.zenith.feature.price;

import dev.zenith.core.Chat;
import dev.zenith.core.Items;
import dev.zenith.profile.Catalog;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Drops that never get a chat line, or whose line is switched off: whatever turns up in your inventory just after a kill,
 * fight or cache is counted, unless chat already said so. Nothing is counted while a menu is open or just after items are
 * fetched from somewhere else. Items that go straight into sacks without a message can't be seen at all.
 */
final class InventoryDrops {
	/** Lines that put items in your inventory which are not drops. */
	private static final Pattern FETCHED = Pattern.compile("^(?:Withdrew |You bought |You claimed |You purchased |\\[Bazaar\\] |Trade completed|Moved )");
	/** How long a gain waits for chat to claim it, and how far apart the two may be. */
	private static final long WAIT = 2_000, SAME = 4_000, AFTER_FETCH = 3_000;

	private record Said(String item, int[] left, long at) {
	}

	private record Gain(Tracker to, String item, int count, long at) {
	}

	private static final List<Tracker> TRACKERS = new ArrayList<>();
	private static final List<Said> SAID = new ArrayList<>();
	private static final List<Gain> WAITING = new ArrayList<>();
	private static Map<String, Integer> had;
	private static long pausedUntil;

	private InventoryDrops() {
	}

	static void watch(Tracker tracker) {
		if (TRACKERS.isEmpty()) {
			ClientTickEvents.END_CLIENT_TICK.register(InventoryDrops::tick);
			Chat.listen(l -> {
				if (FETCHED.matcher(l.text()).find()) pausedUntil = System.currentTimeMillis() + AFTER_FETCH;
			});
		}
		TRACKERS.add(tracker);
	}

	/** Chat named this drop, so the same items arriving aren't counted again. */
	static void said(String item, int count, long now) {
		SAID.add(new Said(item.toLowerCase(Locale.ROOT), new int[]{count}, now));
	}

	private static void tick(Minecraft mc) {
		long now = System.currentTimeMillis();
		settle(now);
		if (mc.player == null || mc.screen instanceof AbstractContainerScreen<?> || now < pausedUntil) {
			had = null;
			return;
		}
		Tracker to = null;
		for (Tracker t : TRACKERS) {
			if (t.expecting(now)) {
				to = t;
				break;
			}
		}
		if (to == null) {
			had = null;
			return;
		}
		Map<String, Integer> has = new HashMap<>();
		var inventory = mc.player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.isEmpty()) continue;
			String name = Items.name(stack).strip().replaceFirst("^\\[Lvl \\d+]\\s*", "");
			has.merge(name, stack.getCount(), Integer::sum);
		}
		if (had != null) {
			for (Map.Entry<String, Integer> e : has.entrySet()) {
				int more = e.getValue() - had.getOrDefault(e.getKey(), 0);
				// Only real SkyBlock items; vanilla filler and menu buttons have no catalog entry.
				String id = more > 0 ? Catalog.id(e.getKey()) : null;
				if (id != null && !id.isEmpty()) WAITING.add(new Gain(to, e.getKey(), more, now));
			}
		}
		had = has;
	}

	private static void settle(long now) {
		for (int i = 0; i < WAITING.size(); i++) {
			Gain g = WAITING.get(i);
			if (now - g.at < WAIT) continue;
			WAITING.remove(i--);
			int count = g.count;
			for (Said s : SAID) {
				if (!s.item.equals(g.item.toLowerCase(Locale.ROOT)) || Math.abs(s.at - g.at) > SAME) continue;
				int claimed = Math.min(count, s.left[0]);
				s.left[0] -= claimed;
				count -= claimed;
			}
			if (count > 0) g.to.arrived(g.item, count, now);
		}
		SAID.removeIf(s -> now - s.at > 2 * SAME);
	}
}
