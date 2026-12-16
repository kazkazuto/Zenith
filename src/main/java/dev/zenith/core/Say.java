package dev.zenith.core;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** A line in your own chat, marked as Zenith's. */
public final class Say {
	private Say() {
	}

	public static void say(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§5[Zenith] §r" + text));
	}
}
