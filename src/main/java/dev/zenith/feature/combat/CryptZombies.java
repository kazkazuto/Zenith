package dev.zenith.feature.combat;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.MobGlow;
import dev.zenith.core.World;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** In the Crypts, outlines the zombies (Revenant Horror and its kin) so they stand out from the dark. Walls still hide them. */
public final class CryptZombies extends Feature {
	private final ChoiceSetting<GlowStyle> style = add(new ChoiceSetting<>("style", "Style", "Glow is the game's own Glowing outline, around the mob's shape. Hitbox draws a box around it. Walls hide both.", GlowStyle.HITBOX));
	private final ColorSetting color = add(new ColorSetting("color", "Color", "The outline's color.", 0xFF55FF55));
	private final BoolSetting fill = add(new BoolSetting("fill", "Tint the body", "Tints the zombie as well as outlining it. Hitbox style only.", true));
	private final IntSetting range = add(new IntSetting("range", "Range", "How far away zombies are outlined.", 30, 8, 64, " blocks"));

	public CryptZombies() {
		super("cryptZombies", "Crypt Zombie Glow", "Outlines zombies in the Crypts in a color you pick. Walls hide it, like anything else you can't see.", Category.COMBAT, false);
	}

	@Override
	public void init() {
		World.paintFrame(this::paint);
		MobGlow.add(e -> style.get() == GlowStyle.GLOW && enabled() && Area.inCrypts() && zombie(e) ? color.get() & 0xFFFFFF : -1);
	}

	private void paint() {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || style.get() != GlowStyle.HITBOX || mc.level == null || mc.player == null || !Area.inCrypts()) return;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (zombie(e)) GlowStyle.hitbox(e, color.get(), fill.on());
		}
	}

	private boolean zombie(Entity e) {
		Minecraft mc = Minecraft.getInstance();
		EntityType<?> type = e.getType();
		return (type == EntityType.ZOMBIE || type == EntityType.HUSK || type == EntityType.DROWNED || type == EntityType.ZOMBIE_VILLAGER || type == EntityType.ZOMBIFIED_PIGLIN)
				&& e instanceof LivingEntity le && le.isAlive() && mc.player != null && e.distanceToSqr(mc.player) <= range.get() * (double) range.get();
	}
}
