package dev.zenith.feature;

import dev.zenith.core.ChatPicks;
import dev.zenith.core.Items;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** DragSim sends the title, subtitle and item separately, on either side of the loot announcement. */
final class ServerDropPopup {
	// Allow the loot feed's 150 ms merge and another few ticks before giving the server the screen.
	private static final long GRACE = 350;
	private static final long MATCH = 3000;
	private final ArrayDeque<Burst> pending = new ArrayDeque<>();
	private final ArrayDeque<Claim> claims = new ArrayDeque<>();

	private record Claim(String key, long time) {}

	static final class Burst {
		final long time;
		ItemStack stack = ItemStack.EMPTY;
		final List<Runnable> text = new ArrayList<>();

		Burst(long time) { this.time = time; }
		String item() { return Items.name(stack); }
	}

	static String key(String item) {
		String name = ChatPicks.key(item);
		return name.equals("necron's aegis") ? "necron aegis" : name;
	}

	private Burst burst(long now, boolean item) {
		Burst last = pending.peekLast();
		if (last == null || now - last.time >= GRACE || item && !last.stack.isEmpty()) {
			if (pending.size() == 16) pending.removeFirst();
			pending.addLast(last = new Burst(now));
		}
		return last;
	}

	void item(ItemStack stack, long now) {
		burst(now, true).stack = stack.copy();
	}

	ItemStack model(String item) {
		String name = key(item);
		for (Burst b : pending) if (!b.stack.isEmpty() && name.equals(key(b.item()))) return b.stack;
		return ItemStack.EMPTY;
	}

	void text(Runnable show, long now) {
		var lines = burst(now, false).text;
		if (lines.size() < 8) lines.add(show);
	}

	/** A real Zenith presentation or an explicit mute owns just this drop. */
	void claim(String item, long now) {
		claims.addLast(new Claim(key(item), now));
		if (claims.size() > 64) claims.removeFirst();
	}

	Burst poll(long now) {
		while (!pending.isEmpty() && now - pending.getFirst().time >= GRACE) {
			Burst next = pending.removeFirst();
			String key = key(next.item());
			// A title alone has no item ID. Associate it only within the short packet burst.
			boolean taken = claims.stream().anyMatch(c -> key.isEmpty()
					? Math.abs(next.time - c.time) <= GRACE
					: key.equals(c.key) && next.time - c.time <= MATCH);
			if (!taken) return next;
		}
		while (!claims.isEmpty() && now - claims.getFirst().time > MATCH + GRACE) claims.removeFirst();
		return null;
	}

	void clear() {
		pending.clear();
		claims.clear();
	}
}
