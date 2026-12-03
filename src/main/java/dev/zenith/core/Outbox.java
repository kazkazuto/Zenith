package dev.zenith.core;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.util.Util;

import java.util.ArrayDeque;

/**
 * Messages and commands Zenith sends for you (chat command answers, Auto GG), one at a time with a gap between,
 * so a burst never floods chat or trips the server's spam filter. A line starting with "/" is sent as a command.
 */
public final class Outbox {
	private static final long GAP_MS = 1100;
	private static final int MAX_WAITING = 20;
	/** A line to send, and the earliest time it may go. */
	private record Entry(String line, long notBefore) {
	}

	private static final ArrayDeque<Entry> QUEUE = new ArrayDeque<>();
	private static long lastSent;

	private Outbox() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (QUEUE.isEmpty()) return;
			if (mc.getConnection() == null) {
				QUEUE.clear();
				return;
			}
			long now = Util.getMillis();
			if (now - lastSent < GAP_MS || now < QUEUE.peek().notBefore) return;
			lastSent = now;
			String next = QUEUE.poll().line;
			if (next.startsWith("/")) mc.getConnection().sendCommand(next.substring(1));
			else dev.zenith.feature.PublicChatGuard.ownSend(() -> mc.getConnection().sendChat(next));
		});
	}

	public static void send(String line) {
		sendAfter(line, 0);
	}

	/** Sends a line no sooner than {@code delayMs} from now (and still in turn after anything queued before it). */
	public static void sendAfter(String line, long delayMs) {
		if (line == null || line.isBlank() || QUEUE.size() >= MAX_WAITING) return;
		// Section signs get a player kicked for illegal characters.
		QUEUE.add(new Entry(line.replace('§', '&'), Util.getMillis() + Math.max(0, delayMs)));
	}
}
