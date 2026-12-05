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
		Chat.hide(line -> hides(line.text()));
		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> !hides(message.getString()));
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

	private static String clean(String s) {
		String noCodes = ChatFormatting.stripFormatting(s.replace('&', '§'));
		return (noCodes == null ? s : noCodes).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
	}
}
