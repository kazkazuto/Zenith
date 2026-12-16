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
	/** Automatic chat waiting out its delay, before it joins the queue. */
	private static final java.util.List<Entry> HELD = new java.util.ArrayList<>();
	private static final long AUTO_MIN_MS = 1500, AUTO_MAX_MS = 1800;

	private Outbox() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.getConnection() == null) {
				QUEUE.clear();
				HELD.clear();
				return;
			}
			for (var held = HELD.iterator(); held.hasNext(); ) {
				Entry e = held.next();
				if (Util.getMillis() < e.notBefore) continue;
				held.remove();
				send(e.line);
			}
			if (QUEUE.isEmpty()) return;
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

	/**
	 * For what Zenith says on its own (Auto GG, Auto W, booping back): it goes 1.5 to 1.8 seconds later, never at once.
	 * Lines you asked for go through {@link #send} and aren't held up behind these.
	 */
	public static void sendAuto(String line) {
		if (line == null || line.isBlank() || HELD.size() >= MAX_WAITING) return;
		HELD.add(new Entry(line, Util.getMillis() + java.util.concurrent.ThreadLocalRandom.current().nextLong(AUTO_MIN_MS, AUTO_MAX_MS + 1)));
	}

	/** Sends a line no sooner than {@code delayMs} from now (and still in turn after anything queued before it). */
	public static void sendAfter(String line, long delayMs) {
		if (line == null || line.isBlank() || QUEUE.size() >= MAX_WAITING) return;
		// Section signs get a player kicked for illegal characters.
		QUEUE.add(new Entry(line.replace('§', '&'), Util.getMillis() + Math.max(0, delayMs)));
	}
}
