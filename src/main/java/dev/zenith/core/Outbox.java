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
	private static final ArrayDeque<String> QUEUE = new ArrayDeque<>();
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
			if (now - lastSent < GAP_MS) return;
			lastSent = now;
			String next = QUEUE.poll();
			if (next.startsWith("/")) mc.getConnection().sendCommand(next.substring(1));
			else mc.getConnection().sendChat(next);
		});
	}

	public static void send(String line) {
		if (line == null || line.isBlank() || QUEUE.size() >= MAX_WAITING) return;
		// Section signs get a player kicked for illegal characters.
		QUEUE.add(line.replace('§', '&'));
	}
}
