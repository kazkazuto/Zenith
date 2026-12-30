package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.feature.rift.AntiRift;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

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
	public static boolean popsText(Display.TextDisplay tag, float partialTick) {
		Minecraft mc = Minecraft.getInstance();
		if (instance == null || !instance.enabled() || mc.level == null) return false;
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
