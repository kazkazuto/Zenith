package dev.zenith.core;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.ping.ServerboundPingRequestPacket;
import net.minecraft.util.Util;
import net.minecraft.util.debugchart.LocalSampleLogger;

import java.util.ArrayDeque;

/**
 * Ping and TPS for the chat commands. Dragsim reports zero latency in the tab list, so ping is measured with the same
 * request the F3 chart sends. TPS comes from the time packets the server sends every 20 of its ticks: their spacing
 * in real time is the tick rate.
 */
public final class ServerStats {
	private static final ArrayDeque<Long> timePackets = new ArrayDeque<>();
	private static long lastPingMs;
	private static long shownAt;
	private static int shownPing = -1;
	private static double shownTps = 20;

	private ServerStats() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null) {
				timePackets.clear();
				return;
			}
			if (mc.getConnection() == null) return;
			long now = Util.getMillis();
			if (now - lastPingMs >= Math.clamp(dev.zenith.Config.get().pingDelayTenths, 5, 50) * 100L) {
				lastPingMs = now;
				mc.getConnection().send(new ServerboundPingRequestPacket(now));
			}
			// The HUD's numbers change only this often, however often answers arrive (the F3 charts and other mods ask too).
			if (shownPing < 0 || now - shownAt >= Math.clamp(dev.zenith.Config.get().pingDelayTenths, 5, 50) * 100L) {
				shownAt = now;
				shownPing = ping();
				shownTps = tps();
			}
		});
	}

	/** Called from the time packet handler (ClientPacketListenerMixin). */
	public static void onTimePacket() {
		timePackets.addLast(Util.getMillis());
		while (timePackets.size() > 11) timePackets.pollFirst();
	}

	public static double tps() {
		if (timePackets.size() < 3) return 20;
		long span = timePackets.peekLast() - timePackets.peekFirst();
		long since = Util.getMillis() - timePackets.peekLast();
		if (since > 3000) return 20.0 * 1000 / Math.max(1000, since);
		double perPacket = span / 1000.0 / (timePackets.size() - 1);
		return Math.min(20, 20 / perPacket);
	}

	public static int shownPing() {
		return shownPing;
	}

	public static double shownTps() {
		return shownTps;
	}

	/** The last measured round trip in milliseconds, or -1 before the first answer. */
	public static int ping() {
		LocalSampleLogger log = Minecraft.getInstance().getDebugOverlay().getPingLogger();
		return log.size() > 0 ? (int) log.get(log.size() - 1) : -1;
	}
}
