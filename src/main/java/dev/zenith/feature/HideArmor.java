package dev.zenith.feature;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;

/** Hides chosen armor pieces on players, only on your screen. Capes that match armor still read the real armor. */
public final class HideArmor {
	private HideArmor() {
	}

	/** Whether this player's armor should be hidden at all (the who option). */
	public static boolean applies(EntityRenderState state) {
		Config c = Config.get();
		if (c.hideArmor == Config.ArmorHide.OFF || !(state instanceof AvatarRenderState a) || a.id == dev.zenith.feature.HeadPets.PREVIEW_ID) return false;
		var me = Minecraft.getInstance().player;
		boolean mine = me != null && a.id == me.getId();
		return switch (c.hideArmor) {
			case ME -> mine;
			case OTHERS -> !mine;
			case EVERYONE -> true;
			case OFF -> false;
		};
	}
}
