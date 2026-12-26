package dev.zenith.feature;

import dev.zenith.core.Chat;
import dev.zenith.core.Drops;
import java.util.ArrayDeque;
import java.util.Iterator;
import net.minecraft.network.chat.Component;

/** Pairs an approved debug hit with the presentation of the same drop. */
final class DropDebugTiming {
	private static final long WAIT_MS = 1500;
	private static final long REORDER_MS = 250;
	private static final int MAX_PENDING = 32;
	private final ArrayDeque<Hit> pending = new ArrayDeque<>();
	private final ArrayDeque<Shown> presented = new ArrayDeque<>();

	boolean hold(String item, Component message, long now) {
		expire(now);
		for (Iterator<Shown> it = presented.iterator(); it.hasNext();) {
			if (!sameItem(it.next().item(), item)) continue;
			it.remove();
			return false;
		}
		if (pending.size() >= MAX_PENDING) Chat.show(pending.removeFirst().message());
		pending.addLast(new Hit(item, message, now));
		return true;
	}

	void presented(String item, long now) {
		expire(now);
		for (Iterator<Hit> it = pending.iterator(); it.hasNext();) {
			Hit hit = it.next();
			if (!sameItem(hit.item(), item)) continue;
			it.remove();
			Chat.show(hit.message());
			return;
		}
		presented.addLast(new Shown(item, now));
	}

	void expire(long now) {
		while (!pending.isEmpty() && now - pending.getFirst().at() >= WAIT_MS)
			Chat.show(pending.removeFirst().message());
		while (!presented.isEmpty() && now - presented.getFirst().at() >= REORDER_MS)
			presented.removeFirst();
	}

	void clear() {
		pending.clear();
		presented.clear();
	}

	private static boolean sameItem(String a, String b) {
		return Drops.isDrop(a, b) || Drops.isDrop(b, a);
	}

	private record Hit(String item, Component message, long at) {}
	private record Shown(String item, long at) {}
}
