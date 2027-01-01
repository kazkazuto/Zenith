package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.feature.rift.AntiRift;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws a name tag in front of the mob covering it. Only a mob: a tag behind blocks stays hidden. */
public final class NametagPopout extends Feature {
	private static NametagPopout instance;

	public NametagPopout() {
		super("nametagPop", "Nametag Pop-out", "Mob names covered by a mob's body show in front of it. Walls still hide them.", Category.VISUAL, true);
		instance = this;
	}

	@Override
	public void init() {
	}

	/** DragSim's mob names are floating text, not name tags: one riding or floating by a mob pops out too. */
	private static boolean looksOut(Display.TextDisplay tag, float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		Vec3 at = tag.getPosition(partialTick).add(0, 0.2 - AntiRift.riderDrop(tag), 0);
		Vec3 eye = mc.gameRenderer.getMainCamera().position();
		if (eye.distanceToSqr(at) > 48 * 48) return false;
		// Some servers attach the text to an intermediate marker rather than the creature itself.
		for (Entity mount = tag.getVehicle(); mount != null; mount = mount.getVehicle()) {
			if (mount instanceof Player) return false;
			if (isMob(mount)) return pops(eye, at);
		}
		String name = dev.zenith.core.Entities.name(tag);
		boolean health = name.indexOf('❤') >= 0 || name.contains("♥");
		return (health || !mc.level.getEntities(tag, tag.getBoundingBox().inflate(1.5, 5, 1.5), NametagPopout::isMob).isEmpty())
				&& pops(eye, at);
	}

	/**
	 * Where the world is really seen from: View Bobbing moves the view a little with every step. That's nothing for a
	 * mob, but a tag held right in front of the camera has to move along or it swings across the screen.
	 */
	public static Vec3 eye() {
		Minecraft mc = Minecraft.getInstance();
		var camera = mc.gameRenderer.getGameRenderState().levelRenderState.cameraRenderState;
		var walker = camera.entityRenderState;
		if (!mc.options.bobView().get() || !walker.isPlayer) return camera.pos;
		Vector3f shift = camera.viewRotationMatrix.invert(new Matrix4f()).transformDirection(bobbed(walker.backwardsInterpolatedWalkDistance, walker.bob));
		return camera.pos.add(shift.x, shift.y, shift.z);
	}

	/** The spot, seen from the camera, that Minecraft's own bobbing brings to the middle of the view. */
	static Vector3f bobbed(float walked, float bob) {
		float step = walked * (float) Math.PI, side = Mth.sin(step), down = Math.abs(Mth.cos(step) * bob);
		return new Matrix4f().translate(side * bob * .5f, -down, 0)
				.rotateZ((float) Math.toRadians(side * bob * 3))
				.rotateX((float) Math.toRadians(Math.abs(Mth.cos(step - .2f) * bob) * 5))
				.invert().transformPosition(new Vector3f());
	}

	/** Texts already looked at this tick: a mob or a wall doesn't come between any sooner than that. */
	private static final it.unimi.dsi.fastutil.ints.Int2BooleanOpenHashMap SEEN = new it.unimi.dsi.fastutil.ints.Int2BooleanOpenHashMap();
	private static long seenAt;
	private static Object seenIn;

	public static boolean popsText(Display.TextDisplay tag, float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		if (instance == null || !instance.enabled() || mc.level == null) return false;
		if (seenAt != mc.level.getGameTime() || seenIn != mc.level) {
			SEEN.clear();
			seenAt = mc.level.getGameTime();
			seenIn = mc.level;
		}
		if (SEEN.containsKey(tag.getId())) return SEEN.get(tag.getId());
		boolean pops = looksOut(tag, partialTick);
		SEEN.put(tag.getId(), pops);
		return pops;
	}

	private static boolean isMob(Entity e) {
		return e instanceof LivingEntity && !(e instanceof Player) && !(e instanceof ArmorStand);
	}

	/** Whether the tag at this spot should be drawn over everything: it's on, and no block is in the way. */
	public static boolean pops(Vec3 eye, Vec3 tag) {
		Minecraft mc = Minecraft.getInstance();
		if (instance == null || !instance.enabled() || mc.level == null || mc.player == null || eye.distanceToSqr(tag) > 48 * 48) return false;
		return mc.level.clip(new ClipContext(eye, tag, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
	}
}
