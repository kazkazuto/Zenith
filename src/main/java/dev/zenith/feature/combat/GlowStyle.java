package dev.zenith.feature.combat;

import dev.zenith.core.World;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

/** How a slayer mob is lit up: the game's Glowing outline, or a box. */
public enum GlowStyle {
	GLOW, HITBOX;

	static void hitbox(Entity e, int color, boolean fill) {
		float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		AABB box = e.getBoundingBox().move(e.getPosition(pt).subtract(e.position())).inflate(.05);
		World.box(box, 0xFF000000 | color & 0xFFFFFF, true, fill, false);
	}
}
