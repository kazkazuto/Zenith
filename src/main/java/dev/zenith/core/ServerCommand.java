package dev.zenith.core;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;

/**
 * Sends a command straight to the server. Commands Zenith sends for you (/checkalts 2, /history, /nicklist, /sc) skip
 * the client's own commands: another mod's client command of the same name (a /checkalts that takes no page) would
 * otherwise catch it and answer "Incorrect argument".
 */
public final class ServerCommand {
	private ServerCommand() {
	}

	public static void send(String command) {
		var mc = Minecraft.getInstance();
		var connection = mc.getConnection();
		if (connection == null) return;
		String c = command.startsWith("/") ? command.substring(1) : command;
		String from = StackWalker.getInstance().walk(frames -> frames
				.filter(f -> f.getClassName().startsWith("dev.zenith.") && !f.getClassName().equals(ServerCommand.class.getName()))
				.findFirst()
				.map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName() + ":" + f.getLineNumber())
				.orElse("?"));
		dev.zenith.Zenith.LOG.info("[Zenith] Sent command /{} (from {})", c, from);
		connection.send(new ServerboundChatCommandPacket(c));
	}
}
