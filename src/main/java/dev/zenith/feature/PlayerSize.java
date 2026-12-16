package dev.zenith.feature;

import dev.zenith.Config;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Big heads and tiny players, only on your screen: for other players, for everyone, or only for you (seen in third
 * person and the inventory).
 */
public final class PlayerSize {
	/** 3D Skin Layers draws the hat layer itself, sized from the head, so the hat mustn't be scaled a second time. */
	private static final boolean SKIN_LAYERS = FabricLoader.getInstance().isModLoaded("skinlayers3d");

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

	/** Whether the player with this entity id gets the silly size. */
	private static boolean applies(int id) {
		var me = Minecraft.getInstance().player;
		boolean mine = me != null && id == me.getId();
		return switch (Config.get().sizeTarget) {
			case OTHERS -> !mine;
			case EVERYONE -> true;
			case ME -> mine;
		};
	}

	/** Shrinks a player as their state is made, name tag and all. */
	public static void shrink(LivingEntity entity, LivingEntityRenderState state) {
		if (!tiny() || !(entity instanceof Player) || !applies(entity.getId())) return;
		float f = Config.get().tinySize / 100f;
		state.scale *= f;
		if (state.nameTagAttachment != null) state.nameTagAttachment = state.nameTagAttachment.scale(f);
	}

	/** How much bigger this model's head should be: 1 for anyone it doesn't apply to, your pet, and non-players. */
	public static float headScale(HumanoidRenderState state) {
		if (!bigHeads() || !(state instanceof AvatarRenderState a) || a.id == -1 || !applies(a.id)) return 1f;
		return Config.get().bigHeadSize / 10f;
	}

	/** Whether the hat layer should be scaled along with the head (not when another mod draws it from the head). */
	public static boolean scaleHat() {
		return !SKIN_LAYERS;
	}
}
