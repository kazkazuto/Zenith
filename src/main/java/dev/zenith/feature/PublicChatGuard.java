package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.ui.WarnScreen;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.util.Util;

import java.util.List;
import java.util.Locale;

/**
 * Two warnings about public chat. A chat command you type yourself ("!dig") goes to everyone, and Zenith answers it
 * there too, so it asks first. And when someone else types one, the answer isn't sent on its own: chat shows
 * [Send] and [Skip] for it. Each can be switched off on the Chat Commands page.
 */
public final class PublicChatGuard {
	private static String pending;
	private static long pendingAt;
	/** Set while Zenith itself is sending, so its own lines (or a confirmed one) aren't asked about again. */
	private static boolean sending;

	private PublicChatGuard() {
	}

	public static void init() {
		ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
			Config c = Config.get();
			if (sending || !c.warnPublicCommands || !c.chatCommandsEnabled) return true;
			if (!ChatCommands.isCommandText(message)) return true;
			// Only public chat needs the question: in party, guild or private chat everyone who sees it is chosen.
			if (!ChatChannel.isPublic()) return true;
			String note = c.replyPublic ? "Zenith will answer it in public chat too, where everyone sees both."
					: "Everyone in public chat will see it.";
			Minecraft mc = Minecraft.getInstance();
			String text = message;
			mc.execute(() -> mc.setScreen(new WarnScreen("Send to public chat?", List.of("\"" + text + "\" is a chat command. " + note,
					"Party, guild and private chat are safer for these."), "Send", "Cancel", () -> sendNow(text))));
			return false;
		});
	}

	/** Sends one line as chat without asking about it. */
	public static void sendNow(String line) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null) return;
		sending = true;
		try {
			mc.getConnection().sendChat(line);
		} finally {
			sending = false;
		}
	}

	/** Runs a send for Zenith's own queue without the warning. */
	public static void ownSend(Runnable send) {
		sending = true;
		try {
			send.run();
		} finally {
			sending = false;
		}
	}

	/** An answer to someone else's command that's ready for public chat: held until you click Send. */
	public static void askToAnswer(String from, String command, String answer) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		pending = answer;
		pendingAt = Util.getMillis();
		Component send = Component.literal("§a§l[Send]").withStyle(s -> s
				.withClickEvent(new ClickEvent.RunCommand("/z answer send"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Says it in public chat:\n§f" + answer))));
		Component skip = Component.literal("§8[Skip]").withStyle(s -> s
				.withClickEvent(new ClickEvent.RunCommand("/z answer skip")));
		mc.player.sendSystemMessage(Component.literal("§5§lZenith §r§7" + from + " asked §f" + command + "§7. Answer in public chat? ")
				.append(send).append(Component.literal(" ")).append(skip));
	}

	public static void answer(boolean send) {
		String line = pending;
		boolean fresh = line != null && Util.getMillis() - pendingAt < 120_000;
		pending = null;
		Minecraft mc = Minecraft.getInstance();
		if (!send) return;
		if (!fresh) {
			if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§5§lZenith §r§7That one's too old to send now."));
			return;
		}
		dev.zenith.core.Outbox.send(line);
	}

	static String lower(String s) {
		return s.toLowerCase(Locale.ROOT);
	}
}
