package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** A title, a pop-up and a ping when the Endstone Protector spawns, from the server's own announcement. */
public final class ProtectorAlert extends Feature {
	private long alertedAt;

	public ProtectorAlert() {
		super("protectorAlert", "Protector Spawn Alert", "A title, a pop-up and a ping when the Endstone Protector spawns.", Category.TRACKERS, true);
	}

	@Override
	public void init() {
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (!overlay && enabled() && ProtectorStatus.spawnLine(Text.plain(message).trim())) spawned();
			return true;
		});
	}

	/** One alert a spawn, however often the line shows up. */
	private void spawned() {
		long now = System.currentTimeMillis();
		Minecraft mc = Minecraft.getInstance();
		if (now - alertedAt < 60_000) return;
		alertedAt = now;
		if (mc.player != null) mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1.4f);
		mc.gui.setTimes(0, 50, 10);
		mc.gui.setSubtitle(Component.literal("§eIt has spawned"));
		mc.gui.setTitle(Component.literal("§6§lENDSTONE PROTECTOR"));
		Toasts.show("§6§lEndstone Protector spawned!", 0xFFFFC94D);
	}
}
