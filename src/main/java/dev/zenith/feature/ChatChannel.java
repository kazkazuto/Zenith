package dev.zenith.feature;

import dev.zenith.core.Chat;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which chat a plain message you type will go to: public, party or guild. Nothing tells the client directly, so it is
 * worked out from what the server shows: "You are now in the PARTY channel", the chat commands you use to switch
 * (/chat party, /allchat ...), and the channel your own last line appeared in. It starts as public on joining.
 */
public final class ChatChannel {
	private static final Pattern NOW_IN = Pattern.compile("(?i)\\bnow (?:in|talking in|chatting in) (?:the )?([a-z\\-]+)(?: chat)?(?: channel)?\\b");
	private static volatile ChatCommands.Channel current = ChatCommands.Channel.PUBLIC;

	private ChatChannel() {
	}

	public static ChatCommands.Channel current() {
		return current;
	}

	public static boolean isPublic() {
		return current == ChatCommands.Channel.PUBLIC;
	}

	public static void init() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> current = ChatCommands.Channel.PUBLIC);
		ClientSendMessageEvents.COMMAND.register(ChatChannel::command);
		Chat.listen(line -> read(line.text()));
	}

	/** A command you ran: the ones that switch your chat. */
	static void command(String raw) {
		String c = raw.trim().toLowerCase(Locale.ROOT);
		String[] w = c.split("\\s+");
		if (w.length == 0) return;
		switch (w[0]) {
			case "allchat", "ac", "gc" -> current = ChatCommands.Channel.PUBLIC;
			case "partychat", "pchat" -> current = ChatCommands.Channel.PARTY;
			case "guildchat", "gchat" -> {
				// Alone it switches into guild chat; with a message it only sends one. (/gc is global chat now.)
				if (w.length == 1) current = ChatCommands.Channel.GUILD;
			}
			case "pc" -> {
				if (w.length == 1) current = ChatCommands.Channel.PARTY;
			}
			case "chat" -> {
				if (w.length >= 2) set(w[1]);
			}
			default -> {
			}
		}
	}

	private static void set(String name) {
		switch (name.toLowerCase(Locale.ROOT)) {
			case "a", "all", "public" -> current = ChatCommands.Channel.PUBLIC;
			case "p", "party" -> current = ChatCommands.Channel.PARTY;
			case "g", "guild", "o", "officer" -> current = ChatCommands.Channel.GUILD;
			default -> {
			}
		}
	}

	static void read(String text) {
		Matcher m = NOW_IN.matcher(text);
		if (m.find() && text.length() < 80 && !Chat.said(text)) set(m.group(1));
		// The channel a line of your own appeared in is the channel you are talking in.
		ChatCommands.Channel own = ChatCommands.channelOfOwn(text);
		if (own != null && own != ChatCommands.Channel.PRIVATE) current = own;
	}

	static String me() {
		return Minecraft.getInstance().getUser().getName();
	}
}
