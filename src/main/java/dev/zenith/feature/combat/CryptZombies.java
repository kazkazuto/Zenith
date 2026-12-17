package dev.zenith.feature.combat;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/** In the Crypts, outlines the zombies (Revenant Horror and its kin) so they stand out from the dark. Walls still hide them. */
public final class CryptZombies extends Feature {
	private final ColorSetting color = add(new ColorSetting("color", "Color", "The outline's color.", 0xFF55FF55));
	private final BoolSetting fill = add(new BoolSetting("fill", "Tint the body", "Tints the zombie as well as outlining it.", true));
	private final IntSetting range = add(new IntSetting("range", "Range", "How far away zombies are outlined.", 30, 8, 64, " blocks"));

	public CryptZombies() {
		super("cryptZombies", "Crypt Zombie Glow", "Outlines zombies in the Crypts in a color you pick. Walls hide it, like anything else you can't see.", Category.COMBAT, false);
	}

	@Override
	public void init() {
		World.paintFrame(this::paint);
	}

	private void paint() {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || mc.level == null || mc.player == null || !Area.inCrypts()) return;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		double reach = range.get() * (double) range.get();
		int argb = 0xFF000000 | color.get() & 0xFFFFFF;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity le) || !le.isAlive() || e.distanceToSqr(mc.player) > reach) continue;
			EntityType<?> type = e.getType();
			if (type != EntityType.ZOMBIE && type != EntityType.HUSK && type != EntityType.DROWNED && type != EntityType.ZOMBIE_VILLAGER && type != EntityType.ZOMBIFIED_PIGLIN) continue;
			AABB box = e.getBoundingBox().move(e.getPosition(pt).subtract(e.position())).inflate(.05);
			World.box(box, argb, true, fill.on(), false);
		}
	}
}
