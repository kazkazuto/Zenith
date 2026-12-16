package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;

import java.util.Locale;

/** Hides chat lines that contain any of your filter phrases (any capitals, colors ignored). */
public final class ChatFilter {
	private ChatFilter() {
	}

	public static void init() {
		Chat.hide(line -> hides(line.text()) && !(Config.get().chatFilterSkipPlayers && fromPlayer(line.text())));
		// Signed chat is always a player talking.
		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> Config.get().chatFilterSkipPlayers || !hides(message.getString()));
	}

	public static boolean hides(String text) {
		Config c = Config.get();
		if (!c.chatFilterOn || text == null || c.chatFilters.isEmpty()) return false;
		String plain = clean(text);
		for (String f : c.chatFilters) {
			if (f == null) continue;
			String p = clean(f).trim();
			if (!p.isEmpty() && plain.contains(p)) return true;
		}
		return false;
	}

	public static boolean isFromPlayer(String text) {
		return fromPlayer(text);
	}

	/** Whether a line is a player talking (chat, party, guild, a private message) rather than the server. */
	static boolean fromPlayer(String text) {
		String t = ChatFormatting.stripFormatting(text);
		if (t == null) t = text;
		t = t.trim();
		// "[DRAGON] Steve: hi", "Party > [VIP+] Steve: hi", "Guild > Steve: hi", "From [MVP] Steve: hi".
		return Chat.speaker(t) != null || t.matches("(?i)^(?:from |to )?(?:[\\w -]{1,15} > )?(?:\\[[^\\]]{1,20}]\\s*){0,3}\\w{1,16}(?: [^\\w\\s]{1,3})*: .+");
	}

	private static String clean(String s) {
		String noCodes = ChatFormatting.stripFormatting(s.replace('&', '§'));
		return (noCodes == null ? s : noCodes).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
	}
}
