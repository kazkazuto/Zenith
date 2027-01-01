package dev.zenith.feature.rune;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * The runes on weapons: a burst and sometimes a sound where a mob dies by your hand. Whose kill it was is worked out by
 * Kill Effects, from the server's own word. The shapes are adapted from Eclipse, with its developer's permission.
 */
public final class KillRunes {
	private static final int[] NOTES = {5825984, 16303687, 10779117, 7187195, 15826350};
	private static final DustParticleOptions RED = new DustParticleOptions(0xB90823, 0.85f), PINK = new DustParticleOptions(0xFF689B, 0.7f);
	private static final ParticleOptions AQUA = ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF4CE3DA), EGG = new ItemParticleOption(ParticleTypes.ITEM, Items.VILLAGER_SPAWN_EGG);
	private static int count;
	private static long tuneAt;

	private KillRunes() {
	}

	/** Whether what you hold has one of these on it, so kills are worth following. */
	public static boolean wanted() {
		return held() != null;
	}

	private static Rune held() {
		var player = Minecraft.getInstance().player;
		if (player == null || !Runes.showing()) return null;
		Rune rune = Runes.on(player.getMainHandItem());
		return rune != null && rune.on == Rune.On.WEAPON ? rune : null;
	}

	/** A mob of this height died here, and it was yours. */
	public static void died(Vec3 feet, double tall) {
		Rune rune = held();
		if (rune == null) return;
		Minecraft mc = Minecraft.getInstance();
		Vec3 center = feet.add(0, Math.max(0.35, tall / 2), 0), eye = mc.gameRenderer.getMainCamera().position();
		// The shape stands facing you.
		Vec3 facing = eye.subtract(center).normalize(), right = new Vec3(0, 1, 0).cross(facing).normalize();
		if (right.lengthSqr() < 0.01) right = new Vec3(1, 0, 0);
		Vec3 r = right, up = facing.cross(right).normalize();
		int number = count++;
		int[] picture = {number};
		java.util.function.UnaryOperator<Vec3> place = p -> center.add(r.scale(p.x + p.z * 0.09)).add(up.scale(p.y + p.z * 0.21)).add(facing.scale(p.z * 0.5));
		draw(rune, number, Runes.fewer() ? 2 : 1, (options, at, velocity, scale, life, tint) ->
				Runes.keep(RuneSprite.spawn(mc, place, at, velocity, RuneLook.of(options, scale, tint, false), picture[0]++, RuneLook.life(life), Runes.size(), false)));
		sound(mc, rune);
	}

	private static void sound(Minecraft mc, Rune rune) {
		var sounds = mc.getSoundManager();
		switch (rune) {
			case MUSIC -> {
				SoundEvent harp = SoundEvents.NOTE_BLOCK_HARP.value();
				long now = net.minecraft.util.Util.getMillis();
				// Kills right after each other play one note each, not a tune on top of a tune.
				boolean rapid = now - tuneAt < 150;
				tuneAt = now;
				sounds.play(sound(harp, rapid ? 1.33f : 1.06f, rapid ? .42f : .56f));
				if (rapid) return;
				sounds.playDelayed(sound(harp, 1.33f, .5f), 2);
				sounds.playDelayed(sound(harp, 1.59f, .45f), 5);
			}
			case MEOW_MUSIC -> sounds.play(sound(SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("entity.cat.ambient")), 1, .6f));
			case JERRY -> sounds.play(sound(SoundEvents.VILLAGER_YES, 1.31f, .68f));
			default -> {
			}
		}
	}

	private static SimpleSoundInstance sound(SoundEvent event, float pitch, float volume) {
		return new SimpleSoundInstance(event.location(), SoundSource.PLAYERS, volume, pitch, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
	}

	/** The burst itself, around 0, 0, 0. */
	static void draw(Rune rune, int number, int stride, ArmorRunes.ParticleSink sink) {
		switch (rune) {
			case MUSIC -> {
				for (int i = 0; i < 3; i += stride) sink.spawn(ParticleTypes.NOTE, new Vec3((i - 1) * 0.3, 0.15 + i * 0.22, 0), Vec3.ZERO, 1.15f, 22, NOTES[Math.floorMod(number + i, NOTES.length)]);
				for (int i = 0; i < 12; i += stride) {
					Vec3 way = around(i * Math.PI / 6 + number * 0.45);
					sink.spawn(ParticleTypes.END_ROD, way.scale(0.4).add(0, i * 0.065, 0), way.scale(0.025).add(0, 0.03, 0), 0.63f, 20, i % 2 == 0 ? 0xFFDC85 : 0x72E7EA);
				}
			}
			case MEOW_MUSIC -> sink.spawn(ParticleTypes.NOTE, new Vec3(0, 0.63, 0), Vec3.ZERO, 1.2f, 23, 0xFFA5E8);
			case BLOOD -> {
				for (int i = 0; i < 21; i += stride) {
					double sweep = (i % 7 - 3) * 0.17;
					float tier = i / 7 * 0.15f;
					Vec3 way = around(number * 0.6 + i * 0.9);
					sink.spawn(RED, new Vec3(sweep, sweep * 0.48 + tier, tier - 0.15), way.scale(0.093).add(0, -0.08 + tier * 0.2, 0), 0.7f + tier, 15, i % 2 == 0 ? 0xFF4350 : 0xAD092C);
				}
			}
			case SNOW -> {
				for (int spoke = 0; spoke < 6; spoke++) {
					Vec3 way = around(spoke * Math.PI / 3 + number * 0.24);
					for (int i = 1; i <= 3; i += stride) sink.spawn(ParticleTypes.SNOWFLAKE, way.scale(i * 0.23).add(0, 0.17 * i, 0), way.scale(0.06).add(0, 0.025, 0), 0.95f, 23, i == 3 ? 0xC0EDFF : 0xFFFFFF);
					if (spoke % stride == 0) sink.spawn(ParticleTypes.POOF, way.scale(0.12), way.scale(0.08), 0.64f, 13, 0xD7F4FF);
				}
			}
			case HEARTS -> {
				for (int i = 0; i < 20; i += stride) {
					double a = i * Math.PI / 10, y = 0.031 * (13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a));
					sink.spawn(PINK, new Vec3(0.496 * Math.pow(Math.sin(a), 3), y + 0.44, 0), new Vec3(0, 0.018, 0), 0.88f, 24, 0);
				}
				sink.spawn(ParticleTypes.HEART, new Vec3(0, 0.41, 0), new Vec3(0, 0.075, 0), 1.05f, 21, 0);
			}
			case HEARTSPLOSION -> {
				for (int i = 0; i < 24; i += stride) {
					Vec3 way = around(i * 2.4 + number * 0.45).add(0, (i % 5 - 2) * 0.18, 0);
					sink.spawn(i % 3 == 0 ? ParticleTypes.HEART : ParticleTypes.ENCHANTED_HIT, way.scale(0.3).add(0, 0.25, 0), way.scale(0.16).add(0, 0.05, 0), 1, 20, i % 3 == 0 ? 0 : 0xFF9CCB);
				}
			}
			case SPIRIT -> {
				for (int i = 0; i < 20; i += stride) {
					Vec3 way = around(i * 1.44 + number * 0.5), at = way.scale(0.31).add(0, i * 0.078, 0);
					sink.spawn(i % 4 == 0 ? AQUA : ParticleTypes.ENCHANT, at, way.scale(0.036).add(0, 0.085, 0), 1, 23, 0);
					if (i % 4 == 0) sink.spawn(ParticleTypes.SOUL, at, new Vec3(0, 0.055, 0), 0.63f, 22, 0x91EFE0);
				}
			}
			case JERRY -> {
				for (int i = 0; i < 16; i += stride) {
					Vec3 way = around(i * Math.PI / 8 + number * 0.37);
					boolean egg = i % 3 == 0;
					sink.spawn(egg ? EGG : ParticleTypes.HAPPY_VILLAGER, way.scale(0.27).add(0, egg ? 0.02 : 0.26, 0), way.scale(egg ? 0.14 : 0.062).add(0, egg ? 0.16 : 0.095, 0), egg ? 1.15f : 0.78f, 20, 0);
				}
			}
			default -> {
			}
		}
	}

	private static Vec3 around(double angle) {
		return new Vec3(Math.cos(angle), 0, Math.sin(angle));
	}
}
