package dev.zenith.feature.mining;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What counts as having seen something: in front of the camera, on the screen, with no solid block in the way. */
final class Sighting {
	private Sighting() {
	}

	static boolean sees(Vec3 point, double range) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return false;
		var camera = mc.gameRenderer.getMainCamera();
		Vec3 from = camera.position(), to = point.subtract(from);
		double distance = to.length();
		if (distance > range) return false;
		var forward = camera.forwardVector();
		if (to.x * forward.x() + to.y * forward.y() + to.z * forward.z() <= 0) return false;
		Vec3 screen = mc.gameRenderer.projectPointToScreen(point);
		if (Math.abs(screen.x) > 0.95 || Math.abs(screen.y) > 0.95) return false;
		// Glass and the like can be seen through; anything solid can't.
		HitResult hit = mc.level.clip(new ClipContext(from, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		return hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(from) >= distance - 0.9;
	}
}
