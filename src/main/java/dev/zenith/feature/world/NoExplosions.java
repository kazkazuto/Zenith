package dev.zenith.feature.world;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Particles;
import dev.zenith.setting.BoolSetting;
import net.minecraft.core.particles.ParticleTypes;

/** Hides explosion clouds. */
public final class NoExplosions extends Feature {
	private final BoolSetting smoke = add(new BoolSetting("smoke", "Smoke puffs too", "Also hides the white puffs and big smoke that come with blasts.", false));

	public NoExplosions() {
		super("noExplosions", "No Explosion Clouds", "Hides the big clouds from explosions.", Category.WORLD, false);
	}

	@Override
	public void init() {
		Particles.register((particle, x, y, z) -> {
			if (!enabled()) return false;
			var type = particle.getType();
			return type == ParticleTypes.EXPLOSION || type == ParticleTypes.EXPLOSION_EMITTER
					|| smoke.on() && (type == ParticleTypes.POOF || type == ParticleTypes.LARGE_SMOKE);
		});
	}
}
