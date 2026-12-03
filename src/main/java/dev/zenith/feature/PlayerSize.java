package dev.zenith.feature;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Big heads and tiny players: other players drawn at a silly size, only on your screen. You stay as you are. */
public final class PlayerSize {
	private PlayerSize() {
	}

	private static boolean bigHeads() {
		var s = Config.get().playerSize;
		return s == Config.PlayerSize.BIG_HEADS || s == Config.PlayerSize.BOBBLEHEADS;
	}

	private static boolean tiny() {
		var s = Config.get().playerSize;
		return s == Config.PlayerSize.TINY || s == Config.PlayerSize.BOBBLEHEADS;
	}

	/** Shrinks another player as their state is made, name tag and all. */
	public static void shrink(LivingEntity entity, LivingEntityRenderState state) {
		if (!tiny() || !(entity instanceof Player) || entity == Minecraft.getInstance().player) return;
		float f = Config.get().tinySize / 100f;
		state.scale *= f;
		if (state.nameTagAttachment != null) state.nameTagAttachment = state.nameTagAttachment.scale(f);
	}

	/** How much bigger this model's head should be: 1 for you, for your pet, and for anything not a player. */
	public static float headScale(HumanoidRenderState state) {
		if (!bigHeads() || !(state instanceof AvatarRenderState a) || a.id == -1) return 1f;
		var me = Minecraft.getInstance().player;
		if (me != null && a.id == me.getId()) return 1f;
		return Config.get().bigHeadSize / 10f;
	}
}
