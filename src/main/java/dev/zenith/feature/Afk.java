package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.Text;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.util.Util;

/**
 * DragSim AFK mode: keeps the /afk menu open (it gives a Dragon Loot Credit every 15 minutes while it stays open).
 * While it's on, anything of Zenith's that opens a menu or acts on its own waits, the menu is reopened whenever the
 * server closes it (a teleport to another lobby, a restart), and after an auto reconnect /afk runs again. Closing the
 * menu yourself (Esc or your inventory key) ends AFK mode.
 */
public final class Afk {
	private static final String STARTED = "You are now AFK!";
	private static final String STOPPED = "AFK rewards stopped.";
	private static boolean active;
	private static long lastTry, lastHub, enteredWorld, stoppedAt;
	private static int tries;
	private static boolean wasInWorld;

	private Afk() {
	}

	public static void init() {
		Chat.listen(line -> {
			if (!active) return;
			String t = line.text();
			if (Chat.fromPlayer(t)) return;
			if (t.contains(STARTED)) tries = 0;
			// The server closed it: open it again soon.
			if (t.contains(STOPPED)) {
				stoppedAt = Util.getMillis();
				lastTry = 0;
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(Afk::tick);
	}

	public static boolean active() {
		return active;
	}

	public static void toggle() {
		set(!active);
	}

	public static void set(boolean on) {
		if (on == active) return;
		active = on;
		tries = 0;
		lastTry = 0;
		if (on) {
			// Nothing that flies the camera or clicks for you while you're away.
			if (Freecam.active()) Freecam.toggle();
			Toasts.show("§d☾ §fAFK mode §aon§7 · keeping /afk open", 0xFFB69CFF);
			PlayerEsp.say("§7AFK mode §aon§7. Zenith keeps the /afk menu open and pauses anything that would open another menu. Close the menu yourself (Esc) or press the AFK key to stop.");
		} else {
			Toasts.show("§d☾ §fAFK mode §coff", 0xFFB69CFF);
			PlayerEsp.say("§7AFK mode §coff§7.");
		}
	}

	/** True for the /afk menu: "AFK Rewards · 14:57". */
	public static boolean isMenu(Screen s) {
		return s instanceof AbstractContainerScreen<?> && Text.plain(s.getTitle()).trim().startsWith("AFK Rewards");
	}

	/** You closed a menu yourself (Esc or the inventory key, not the server): closing the AFK menu ends AFK mode. */
	public static void closedByYou(Screen s) {
		if (active && isMenu(s)) {
			active = false;
			Toasts.show("§d☾ §fAFK mode §coff§7 · you closed the menu", 0xFFB69CFF);
			PlayerEsp.say("§7AFK mode §coff§7: you closed the AFK menu.");
		}
	}

	/** You left the server yourself (to the title screen or server list): AFK mode ends with it. */
	public static void leftServer() {
		if (active) {
			active = false;
			PlayerEsp.say("§7AFK mode §coff§7: you left the server.");
		}
	}

	private static void tick(Minecraft mc) {
		boolean inWorld = mc.player != null && mc.getConnection() != null;
		long now = Util.getMillis();
		if (inWorld && !wasInWorld) enteredWorld = now;
		wasInWorld = inWorld;
		if (!active || !inWorld) return;
		if (isMenu(mc.screen)) {
			tries = 0;
			return;
		}
		// Another menu (yours, or the server's) is open: leave it be.
		if (mc.screen != null) return;
		// Give the server a moment after joining, or after it closed the menu, before asking again.
		if (now - enteredWorld < 3000 || now - stoppedAt < 1500) return;
		long wait = tries < 4 ? 4000 : 15000;
		if (now - lastTry < wait) return;
		Area.Place place = Area.place();
		boolean hub = place == Area.Place.HUB || (place == Area.Place.UNKNOWN && now - enteredWorld > 8000);
		if (hub) {
			lastTry = now;
			tries++;
			mc.getConnection().sendCommand("afk");
			return;
		}
		// /afk only works in the hub (Village).
		if (Config.get().afkGoHub && place != Area.Place.UNKNOWN && now - lastHub > 20000) {
			lastHub = now;
			lastTry = now;
			PlayerEsp.say("§7AFK mode: heading to the hub, /afk only works there.");
			mc.getConnection().sendCommand("hub");
		}
	}
}
