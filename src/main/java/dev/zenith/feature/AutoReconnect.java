package dev.zenith.feature;

import dev.zenith.Config;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/**
 * Joins the server again after you're disconnected, after a few seconds, and (if you like) keeps trying until it
 * works. Leaving yourself never reconnects. AFK mode carries on once you're back.
 */
public final class AutoReconnect {
	private static ServerData last;
	private static long reconnectAt = -1, inWorldSince;
	private static int attempts;

	private AutoReconnect() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			long now = Util.getMillis();
			if (mc.level != null && mc.getCurrentServer() != null) {
				last = mc.getCurrentServer();
				if (inWorldSince == 0) inWorldSince = now;
				// Connected and settled: the next disconnect starts counting again.
				if (now - inWorldSince > 15000) attempts = 0;
			} else inWorldSince = 0;
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen) {
				// You left (or gave up): nothing to reconnect to.
				reconnectAt = -1;
				Afk.leftServer();
				return;
			}
			if (!(screen instanceof DisconnectedScreen)) return;
			Config c = Config.get();
			if (!c.autoReconnect || last == null || (c.reconnectOnlyAfk && !Afk.active())) return;
			if (c.onlyDragSim && !dev.zenith.core.DragSimOnly.isDragSim(last.ip)) return;
			if (attempts > 0 && !c.reconnectKeepTrying) return;
			if (reconnectAt < 0 || attempts > 0) {
				// Waits longer after each failed try, up to a minute.
				long delay = Math.min(60, c.reconnectDelay * (long) Math.max(1, Math.min(attempts + 1, 4))) * 1000L;
				reconnectAt = Util.getMillis() + delay;
			}
			Screens.getWidgets(screen).add(Button.builder(Component.literal("Cancel auto reconnect"), b -> {
				reconnectAt = -1;
				b.active = false;
				b.setMessage(Component.literal("Auto reconnect canceled"));
			}).bounds(w / 2 - 100, h - 30, 200, 20).build());
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (reconnectAt < 0) return;
				long left = Math.max(0, (reconnectAt - Util.getMillis() + 999) / 1000);
				String text = "§dZenith §7· reconnecting to §f" + last.ip + " §7in §f" + left + "s" + (attempts > 0 ? " §8(try " + (attempts + 1) + ")" : "");
				g.text(mc.font, text, w / 2 - mc.font.width(text) / 2, 12, 0xFFFFFFFF, true);
			});
			ScreenEvents.afterTick(screen).register(s -> {
				if (reconnectAt < 0 || Util.getMillis() < reconnectAt) return;
				reconnectAt = -1;
				attempts++;
				ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc, ServerAddress.parseString(last.ip), last, false, null);
			});
		});
	}
}
