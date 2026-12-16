package dev.zenith.feature;

import dev.zenith.share.Looks;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** Which status goes over which player. */
public final class StatusTags {
	/** Added to a player's render state. */
	public interface Holder {
		Component zenith$status();

		void zenith$status(Component status);
	}

	private StatusTags() {
	}

	public static Component of(Player player) {
		Status.Shown shown = player == Minecraft.getInstance().player ? Status.mine() : Looks.status(player.getUUID());
		return shown == null ? null : shown.component();
	}
}
