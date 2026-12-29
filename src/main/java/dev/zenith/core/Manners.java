package dev.zenith.core;

import dev.zenith.Config;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

/** Keeps slurs out of everything written in Zenith, except private messages between Zenith friends. */
public final class Manners {
	public static final String WARNING = "Slurs and derogatory language aren't allowed, and can get you blacklisted from Zenith.";
	private static volatile boolean caught, fromStatus;

	private Manners() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!caught || mc.player == null) return;
			String where = fromStatus ? "your status" : "your Zenith text";
			caught = fromStatus = false;
			Say.say("§cA slur was removed from " + where + ". §7" + WARNING);
			Toasts.show("Slurs aren't allowed in Zenith", false);
			// So the file on disk no longer holds it either.
			Config.save();
			Features.save();
		});
	}

	/** The text without slurs; you're told when something had to go. */
	public static String tidy(String text) {
		String kept = Slurs.clean(text);
		if (kept != text) caught = true;
		return kept;
	}

	public static String tidyStatus(String text) {
		String kept = Slurs.clean(text);
		if (kept != text) caught = fromStatus = true;
		return kept;
	}

	/** Something Zenith is about to send to chat. Commands that only name a player go as they are. */
	public static String outgoing(String line) {
		if (line == null || !Slurs.in(line) || line.matches("(?i)/(p|party|f|friend|friends) .*")) return line;
		if (!line.startsWith("/")) return tidy(line);
		int cut = line.indexOf(' ');
		return cut < 0 ? line : (line.substring(0, cut + 1) + tidy(line.substring(cut + 1))).strip();
	}
}
