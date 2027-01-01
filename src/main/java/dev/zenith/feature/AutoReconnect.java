package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.DragSimOnly;
import dev.zenith.mixin.DisconnectedScreenAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Joins the server again after you're disconnected, whatever the reason, after a few seconds, and (if you like) keeps
 * trying until it works. When DragSim's address doesn't answer, its other ones get a turn. Leaving yourself never
 * reconnects. AFK mode carries on once you're back.
 */
public final class AutoReconnect {
	/** Every way into DragSim. The beta server is a different one, so it isn't here. */
	static final List<String> ADDRESSES = List.of("dragsim.co", "us.dragsim.co", "eu.dragsim.co", "asia.dragsim.co", "au.dragsim.co");
	/** Tries on your own address before the others get a turn: a restart only takes a minute or two. */
	private static final int OWN_TRIES = 3;
	/** Joining again would only get you removed again, or throw out whoever is playing on your account. */
	private static final Pattern FINAL = Pattern.compile("(?i)\\bbanned\\b|\\bblacklisted\\b|logged in from another location");
	/** Longer than Minecraft's own limits, with room for the server's resource pack. */
	static long stuckAfter = 120_000;

	/** The server as you joined it, and the copy of it that Zenith last joined. */
	private static ServerData home, sent;
	private static long reconnectAt = -1, inWorldSince, connectingSince;
	private static int attempts;
	private static boolean canceled;
	/** Pressing the connecting screen's own Cancel opens the server list, which isn't you leaving. */
	private static boolean ours;
	private static long afkMenuAt;
	private static boolean resumeAfk;
	/** The disconnect a wait was last started for, so resizing the window doesn't start it over. */
	private static Screen planned;

	private AutoReconnect() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(AutoReconnect::tick);
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen) {
				if (ours) return;
				// You left (or gave up): nothing to reconnect to.
				stop();
				attempts = 0;
				Afk.leftServer();
			} else if (screen instanceof DisconnectedScreen lost) disconnected(mc, lost, w, h);
		});
	}

	private static void stop() {
		reconnectAt = -1;
		connectingSince = 0;
		resumeAfk = false;
	}

	private static void tick(Minecraft mc) {
		long now = Util.getMillis();
		if (Afk.isMenu(mc.screen)) afkMenuAt = now;
		if (mc.level != null && mc.getCurrentServer() != null) {
			joined(mc, now);
			return;
		}
		inWorldSince = 0;
		if (reconnectAt >= 0 && now >= reconnectAt && mc.getOverlay() == null) {
			if (mc.screen instanceof DisconnectedScreen) join(mc);
			else reconnectAt = -1;
		} else if (connectingSince > 0 && now - connectingSince > stuckAfter) unstick(mc);
	}

	private static void joined(Minecraft mc, long now) {
		ServerData current = mc.getCurrentServer();
		// On one of the other addresses after a failed try, the next disconnect still goes to yours first.
		if (current != sent) home = current;
		connectingSince = 0;
		reconnectAt = -1;
		canceled = false;
		planned = null;
		if (inWorldSince == 0) inWorldSince = now;
		// Connected and settled: the next disconnect starts counting again.
		if (now - inWorldSince > 15000) attempts = 0;
		if (resumeAfk && mc.player != null) {
			resumeAfk = false;
			if (!Afk.active()) Afk.set(true);
		}
	}

	private static void disconnected(Minecraft mc, DisconnectedScreen screen, int w, int h) {
		Config c = Config.get();
		connectingSince = 0;
		if (!c.autoReconnect || home == null || canceled) return;
		if (c.onlyDragSim && !DragSimOnly.isDragSim(home.ip)) return;
		// A plain /afk menu that was open counts as being AFK too.
		if (planned == null && Util.getMillis() - afkMenuAt < 5000) resumeAfk = true;
		if (c.reconnectOnlyAfk && !Afk.active() && !resumeAfk) return;
		if (attempts > 0 && !c.reconnectKeepTrying) return;
		String reason = ((DisconnectedScreenAccess) screen).zenith$details().reason().getString();
		if (isFinal(reason)) {
			reconnectAt = -1;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> note(mc, s, g, "§dZenith §7· not reconnecting: joining again wouldn't work"));
			return;
		}
		if (planned != screen) {
			planned = screen;
			// Waits longer after each failed try, up to a minute.
			reconnectAt = Util.getMillis() + Math.min(60, c.reconnectDelay * (long) Math.max(1, Math.min(attempts + 1, 4))) * 1000L;
		}
		if (reconnectAt < 0) return;
		Screens.getWidgets(screen).add(Button.builder(Component.literal("Cancel auto reconnect"), b -> {
			stop();
			canceled = true;
			b.active = false;
			b.setMessage(Component.literal("Auto reconnect canceled"));
		}).bounds(w / 2 - 100, h - 30, 200, 20).build());
		ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
			if (reconnectAt < 0) return;
			long left = Math.max(0, (reconnectAt - Util.getMillis() + 999) / 1000);
			note(mc, s, g, "§dZenith §7· reconnecting to §f" + address(home.ip, attempts + 1) + " §7in §f" + left + "s" + (attempts > 0 ? " §8(try " + (attempts + 1) + ")" : ""));
		});
	}

	private static void note(Minecraft mc, Screen s, net.minecraft.client.gui.GuiGraphicsExtractor g, String text) {
		g.text(mc.font, text, s.width / 2 - mc.font.width(text) / 2, 12, 0xFFFFFFFF, true);
	}

	static boolean isFinal(String reason) {
		return FINAL.matcher(reason).find();
	}

	/** Where a try goes: your own address first, then every other try is one of DragSim's others. */
	static String address(String own, int attempt) {
		String host = DragSimOnly.host(own);
		if (attempt <= OWN_TRIES || !ADDRESSES.contains(host)) return own;
		int turn = attempt - OWN_TRIES - 1;
		if (turn % 2 == 1) return own;
		List<String> others = new ArrayList<>(ADDRESSES);
		others.remove(host);
		return others.get(turn / 2 % others.size());
	}

	private static void join(Minecraft mc) {
		reconnectAt = -1;
		attempts++;
		String to = address(home.ip, attempts);
		sent = home;
		if (!to.equals(home.ip)) {
			sent = new ServerData(home.name, to, home.type());
			// Without this it would stop to ask about the server's resource pack.
			sent.setResourcePackStatus(home.getResourcePackStatus());
		}
		connectingSince = Util.getMillis();
		Zenith.LOG.info("Auto reconnect: try {} to {}", attempts, to);
		try {
			ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc, ServerAddress.parseString(to), sent, false, null);
		} catch (RuntimeException e) {
			Zenith.LOG.warn("Auto reconnect couldn't start joining", e);
			failed(mc);
		}
	}

	/** Joining has hung: gives up on this try so the next one can start. */
	private static void unstick(Minecraft mc) {
		Zenith.LOG.warn("Auto reconnect: joining got stuck, trying again");
		connectingSince = 0;
		if (mc.screen instanceof ConnectScreen) {
			ours = true;
			try {
				for (var child : mc.screen.children()) {
					if (child instanceof Button b && b.getMessage().equals(CommonComponents.GUI_CANCEL)) {
						// Its own Cancel also stops the connection, which would otherwise finish later over the next try.
						b.onPress(new net.minecraft.client.input.KeyEvent(org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER, 0, 0));
						break;
					}
				}
			} finally {
				ours = false;
			}
		}
		failed(mc);
	}

	private static void failed(Minecraft mc) {
		mc.disconnect(new DisconnectedScreen(new JoinMultiplayerScreen(new TitleScreen()), CommonComponents.CONNECT_FAILED, Component.literal("Joining took too long")), false);
	}
}
