package dev.zenith.feature.rune;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The shapes the runes on armor draw around you, one wave of particles at a time. Adapted from Eclipse, with its developer's permission. */
final class ArmorRunes {
	private static final double TAU = Math.PI * 2;
	private static final int[] RAINBOW = new int[]{-56520, -27869, -5340, -12325790, -13204737, -5621512};
	private static final int[] ORNAMENTS = new int[]{-1586106, -12482561, -5942303, -461586, -9843112, -1554091};
	private static final DustParticleOptions[] SUN_SPARKS = new DustParticleOptions[]{dust(-34796, 0.92F), dust(-10983, 0.78F), dust(-1250012, 0.7F)};
	private static final DustParticleOptions[] GARDEN_SPARKS = new DustParticleOptions[]{dust(-11553984, 1.25F), dust(-7095227, 1.15F), dust(-3615159, 1.21F)};
	private static final BlockParticleOption ROSE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROSE_BUSH.defaultBlockState());
	private static final BlockParticleOption PEONY = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PEONY.defaultBlockState());
	private static final BlockParticleOption LEAVES = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.CHERRY_LEAVES.defaultBlockState());
	private static final BlockParticleOption ICE_CHIPS = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState());
	private static final ColorParticleOption LEAF_SWIRL = ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, -12200243);
	private static final BlockState[] TRAIL_FLOWERS = new BlockState[]{Blocks.POPPY.defaultBlockState(), Blocks.ALLIUM.defaultBlockState(), Blocks.DANDELION.defaultBlockState(), Blocks.PINK_TULIP.defaultBlockState(), Blocks.CORNFLOWER.defaultBlockState(), Blocks.ORANGE_TULIP.defaultBlockState(), Blocks.OXEYE_DAISY.defaultBlockState()};
	private static final BlockState[] FALL_FLOWERS = new BlockState[]{Blocks.OXEYE_DAISY.defaultBlockState(), Blocks.BLUE_ORCHID.defaultBlockState(), Blocks.PINK_PETALS.defaultBlockState(), Blocks.ORANGE_TULIP.defaultBlockState(), Blocks.ALLIUM.defaultBlockState(), Blocks.WILDFLOWERS.defaultBlockState(), Blocks.POPPY.defaultBlockState(), Blocks.CORNFLOWER.defaultBlockState(), Blocks.TORCHFLOWER.defaultBlockState(), Blocks.AZURE_BLUET.defaultBlockState(), Blocks.CACTUS_FLOWER.defaultBlockState(), Blocks.OPEN_EYEBLOSSOM.defaultBlockState(), Blocks.RED_TULIP.defaultBlockState(), Blocks.DANDELION.defaultBlockState()};
	private static final int[] NOTE_COLORS = new int[]{-5449473, -4411916, -1792018, -5382919};
	private static final int[] TURKEY_COLORS = new int[]{-6921153, -4553142, -2773138, -1388127};
	private static final int[] PEAFOWL_COLORS = new int[]{-15253679, -14916234, -14444119, -11614506};
	private static final DustParticleOptions ANTLER_DARK = dust(-10140879, 0.85F);
	private static final DustParticleOptions ANTLER_LIGHT = dust(-5537434, 0.7F);
	private static final DustParticleOptions CROWN_GOLD = dust(-12479, 0.78F);
	private static final DustParticleOptions CROWN_RED = dust(-56021, 0.72F);
	private static final DustParticleOptions CROWN_BLUE = dust(-14202369, 0.76F);
	private static final DustParticleOptions TRAIL_BLUE = dust(-14071303, 0.43F);
	private static final DustParticleOptions PUMPKIN_SKIN = dust(-1217263, 0.6F);
	private static final DustParticleOptions PUMPKIN_STEM = dust(-8085724, 0.68F);
	private static final DustParticleOptions RAIN_FLASH = dust(-5274, 0.5F);
	private static final Vec3 DRIFT = new Vec3(0.0, 0.018, 0.0);
	private static final double FREEZING_RADIUS = 1.25;
	private static final double FREEZING_RISE = 0.39;
	private static final double[] FREEZING_ANGLES = freezingAngles();

	private ArmorRunes() {
	}

	/** The part of you a rune's shape is measured from. */
	static RuneFrames.Frame anchor(Rune rune, RuneFrames frames) {
		return switch (rune) {
			case GRAND_SEARING, GRAND_FREEZING, FLOWING_FALL, ENDERSNAKE, TIDAL, ICE_SKATES, FLOWER_CARPET, GOLDEN_CARPET, RAINBOW_CARPET -> frames.ground();
			case GRAND_LEAFING -> frames.feet();
			default -> rune.on == Rune.On.HELMET ? frames.head() : rune.on == Rune.On.CHESTPLATE ? frames.chest() : frames.feet();
		};
	}

	/** How many ticks lie between two waves of a rune's particles; 0 while it only shows as you walk. */
	static int period(Rune rune, boolean moving) {
		return switch (rune) {
			case GRAND_FREEZING, BLAZING_SUN, GRAND_GARDENING -> 4;
			case GRAND_LEAFING, ORNAMENTAL, PRIMAL_FEAR, ANTLERS, CROWNED, PEAFOWL, TURKEY, SUPER_PUMPKIN, RAINY_DAY, SPELLBOUND, ENCHANT -> 3;
			case FLOWING_FALL -> moving ? 3 : 10;
			case ENDERSNAKE, TIDAL, ICE_SKATES, FLOWER_CARPET, GOLDEN_CARPET, RAINBOW_CARPET, CLOUDS, HOT, ZAP, REDSTONE, SPARKLING, RAINBOW, SNAKE, DARKNESS_WITHIN -> moving ? 2 : 0;
			case COUTURE -> moving ? 17 : 26;
			case SMITTEN -> 5;
			case HARMONY -> 9;
			case BLOOMING -> 6;
			default -> 2;
		};
	}

	static void emit(Rune rune, Emitter e) {
		boolean left = e.step / e.stride % 2 == 0;
		int rainbow = RAINBOW[e.step % RAINBOW.length];
		switch (rune) {
			case GRAND_SEARING:
				grandSearing(e);
				break;
			case GRAND_FREEZING:
				grandFreezing(e);
				break;
			case GRAND_LEAFING:
				grandLeafing(e);
				break;
			case FLOWING_FALL:
				flowingFall(e);
				break;
			case ENDERSNAKE:
				e.local(ParticleTypes.WITCH, 0.2 * Math.sin((double)e.step * Math.PI / 2.0), 0.075, -0.11, 0.58F, 29, -4969510);
				break;
			case TIDAL:
				e.local(TRAIL_BLUE, 0.17 * Math.sin(e.step * 0.48), 0.055, -0.11, 0.74F, 35, 0);
				break;
			case ICE_SKATES:
				double side = 0.12 * Math.sin(e.step * 0.72);
				e.local(ParticleTypes.FIREWORK, side, 0.08, -0.1, 0.47F, 34, -459265);
				e.local(ParticleTypes.FIREWORK, side - 0.12, 0.06, -0.23, 0.33F, 23, -919297);
				e.sink.spawn(ICE_CHIPS, e.anchor.point(0.23 * Math.sin(e.step * 1.74), 0.13, -0.24), e.anchor.direction(0.054 * Math.sin((double)e.step), -0.02, -0.043), 0.69F, 19, -2822657);
				break;
			case FLOWER_CARPET:
				e.carpet(ParticleTypes.HAPPY_VILLAGER, -7209120, rainbow);
				break;
			case GOLDEN_CARPET:
				e.carpet(ParticleTypes.FLAME, 0, -14811);
				break;
			case RAINBOW_CARPET:
				e.carpet(ParticleTypes.FIREWORK, -329473, rainbow);
				break;
			case CLOUDS:
				e.trail(ParticleTypes.CLOUD, left, 0.0, -0.13, 0.54F, 17);
				break;
			case HOT:
				e.trail(ParticleTypes.FALLING_LAVA, left, 0.0, -0.08, 0.79F, 15);
				break;
			case ZAP:
				e.trail(dust(-7858), left, 0.0, -0.08, 0.61F, 14);
				break;
			case REDSTONE:
				e.trail(DustParticleOptions.REDSTONE, left, 0.0, -0.1, 0.74F, 18);
				break;
			case SPARKLING:
				e.trail(ParticleTypes.FIREWORK, left, 0.0, -0.16, 0.72F, 20);
				e.at(e.frames.shoe(!left), ParticleTypes.FIREWORK, 0.0, 0.04, -0.25);
				break;
			case RAINBOW:
				e.trail(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, rainbow), left, 0.0, -0.12, 0.84F, 23);
				break;
			case SNAKE:
				e.trail(ParticleTypes.HAPPY_VILLAGER, left, left ? 0.06 : -0.06, -0.12, 0.58F, 21);
				break;
			case DARKNESS_WITHIN:
				e.trail(ParticleTypes.SMOKE, left, 0.0, -0.1, 0.47F, 22);
				e.at(e.frames.shoe(!left), ParticleTypes.SMOKE, 0.0, 0.04, -0.16);
				break;
			case COUTURE:
				int points = 14;

				for(int i = 0; i < points; i += e.stride) {
					double progress = (double)i / (double)(points - 1);
					double angle = e.step * 0.61 + progress * TAU * 1.4;
					double radius = 0.31 + 0.14 * progress;
					e.local(i / e.stride % 2 == 0 ? ParticleTypes.FLAME : ParticleTypes.CRIT, radius * Math.cos(angle), 0.04 + 0.53 * progress, radius * Math.sin(angle), 0.73F, 14, 0);
				}
				break;
			case SMITTEN:
				smitten(e);
				break;
			case ANTLERS:
				antlers(e);
				break;
			case CROWNED:
				crowned(e);
				break;
			case PEAFOWL:
				featherFan(e, PEAFOWL_COLORS, 1.5, 1.38);
				break;
			case TURKEY:
				featherFan(e, TURKEY_COLORS, 1.36, 1.23);
				break;
			case SUPER_PUMPKIN:
				superPumpkin(e);
				break;
			case RAINY_DAY:
				rainyDay(e);
				break;
			case BLAZING_SUN:
				blazingSun(e);
				break;
			case GRAND_GARDENING:
				grandGardening(e);
				break;
			case SPELLBOUND:
				spellbound(e);
				break;
			case ENCHANT:
				int rays = 14;

				for(int i = 0; i < rays; i += e.stride) {
					double angle = e.step * 1.37 + i * 2.39996;
					double radius = 0.66 + 0.59 * (0.5 + 0.5 * Math.sin(angle * 1.86));
					double height = 1.18 * Math.sin((double)(i + e.step) * 2.16);
					e.sink.spawn(ParticleTypes.ENCHANT, e.anchor.origin(), e.anchor.direction(Math.cos(angle) * radius, height, Math.sin(angle) * radius), 0.79F + 0.11F * (float)(i % 3), 29 + i % 5, -1556);
				}
				break;
			case HARMONY:
				harmony(e);
				break;
			case BLOOMING:
				blooming(e);
				break;
			case ORNAMENTAL:
				ornamental(e);
				break;
			case PRIMAL_FEAR:
				primalFear(e);
				break;
			case SUNNY_SPIRAL:
				for(int i = 0; i < 7; i += e.stride) {
					double progress = i / 7.0;
					e.ring(dust(i % 3 == 0 ? -11684 : -25802), 0.29 + 0.34 * progress, -0.4 + progress * 0.53, e.step * 0.71 + progress * TAU);
				}
		}

	}

	private static void antlers(Emitter e) {
		for(int side = -1; side <= 1; side += 2) {
			for(int i = 0; i < 9; i += e.stride) {
				double tip = (double)i / 8.0;
				e.local(i % 3 == 0 ? ANTLER_LIGHT : ANTLER_DARK, (double)side * (0.17 + 0.66 * tip), 0.25 + 0.5 * tip, 0.2 + 0.07 * tip, 0.83F, 7, 0);
			}

			for(int fork = 0; fork < 3; ++fork) {
				for(int i = 0; i < 4; i += e.stride) {
					double tip = (double)i / 3.0;
					double pulse = 0.025 * Math.sin((double)(e.step + fork * 2 + i));
					double y = 0.45 + fork * 0.14 + tip * (0.29 - fork * 0.035);
					double x = (double)side * (0.38 + fork * 0.19 - tip * 0.11 + pulse);
					e.local(i % 2 == 0 ? ANTLER_DARK : ANTLER_LIGHT, x, y, 0.27, 0.74F, 7, 0);
				}
			}
		}

	}

	private static void crowned(Emitter e) {
		for(int point = 0; point < 20; point += e.stride) {
			double angle = (double)point * TAU / 20.0;
			double x = 0.39 * Math.cos(angle);
			double z = 0.39 * Math.sin(angle);
			e.local(CROWN_GOLD, x, 0.38, z, 0.82F, 8, 0);
			e.local(CROWN_GOLD, x, 0.44 + 0.035 * Math.sin(angle * 5.0), z, 0.69F, 7, 0);
			if (point % 4 == 0) {
				boolean centerpiece = point == 4;
				e.local(centerpiece ? CROWN_BLUE : CROWN_RED, x * 0.94, centerpiece ? 0.66 : 0.57, z * 0.94, 0.91F, 8, 0);
				e.local(centerpiece ? CROWN_BLUE : CROWN_RED, x * 0.89, centerpiece ? 0.61 : 0.51, z * 0.89, 0.72F, 6, 0);
			}
		}

	}

	private static void rainyDay(Emitter e) {
		for(int i = 0; i < 10; i += e.stride) {
			double angle = i * 2.39996 + e.step * 0.33;
			double radius = 0.14 + 0.45 * ((double)i / 9.0);
			Vec3 point = e.anchor.point(radius * Math.cos(angle), 0.63 + 0.085 * Math.sin(angle * 2.0), 0.77 * radius * Math.sin(angle));
			e.sink.spawn(ParticleTypes.CLOUD, point, new Vec3(0.0, 0.005, 0.0), 1.02F, 11, i % 3 == 0 ? -4407097 : -1184271);
		}

		for(int i = 0; i < 4; i += e.stride) {
			double angle = i * 2.39996 + e.step * 1.33;
			double x = 0.6 * Math.cos(angle);
			double z = 0.36 * Math.sin(angle);
			e.sink.spawn(ParticleTypes.FALLING_WATER, e.anchor.point(x, 0.57 - 0.29 * (double)(i % 3), z), Vec3.ZERO, 0.68F, 16, -12819742);
		}

		int flash = e.step % 74;
		if (flash >= 34 && flash <= 38 || flash >= 44 && flash <= 46 || flash >= 51 && flash <= 53 || flash >= 69 && flash <= 72) {
			int side = (flash < 44 || flash >= 51) && flash < 69 ? 1 : -1;

			for(int i = 0; i < 12; i += e.stride) {
				double zigzag = 0.17 * (1.0 - (double)Math.abs(i % 5 - 2) / 2.0);
				e.local(RAIN_FLASH, (double)side * (0.57 + zigzag), 0.48 - i * 0.121, -0.07, 0.78F, 5, 0);
			}
		}

	}

	private static void smitten(Emitter e) {
		int phase = e.step % 5;
		if (phase == 0) {
			e.sink.spawn(ParticleTypes.HEART, e.anchor.point(0.0, 1.32, 0.0), new Vec3(0.0, 0.02, 0.0), 1.1F, 16, 0);
		}

		if (phase < 4) {
			for(int i = 0; i < 10; i += e.stride) {
				double angle = (double)(i * 2 + phase) * TAU / 20.0;
				double sin = Math.sin(angle);
				double height = 13.0 * Math.cos(angle) - 5.0 * Math.cos(2.0 * angle) - 2.0 * Math.cos(3.0 * angle) - Math.cos(4.0 * angle);
				e.local(CROWN_RED, 0.288 * sin * sin * sin, 0.91 + 0.018 * height, 0.0, 0.54F, 7, 0);
			}
		}

	}

	private static void blazingSun(Emitter e) {
		int pulse = e.step % 55;
		if (pulse < 27 || pulse > 30) {
			double phase = e.time() * TAU / 18.0;

			for(int point = 0; point < 8; point += e.stride) {
				double angle = phase + (double)point * TAU / 8.0;
				e.local(ParticleTypes.FLAME, 0.44 * Math.cos(angle), 0.51, 0.44 * Math.sin(angle), 0.68F, 11, 0);
			}

			for(int arm = 0; arm < 3; ++arm) {
				for(int point = 0; point < 5; point += e.stride) {
					double progress = (double)point / 4.0;
					double angle = phase + (double)arm * TAU / 3.0 - progress * 1.35;
					double height = 0.51 + Math.sin(angle + progress * 2.0) * 0.49 * progress;
					double radius = 0.42 + 0.74 * progress;
					e.local(SUN_SPARKS[(arm + point + e.step) % SUN_SPARKS.length], radius * Math.cos(angle), height, radius * Math.sin(angle), 0.75F, 9 + point, 0);
				}
			}

		}
	}

	private static void grandGardening(Emitter e) {
		double phase = e.time() * TAU / 12.0;

		for(int point = 0; point < 12; point += e.stride) {
			double angle = (double)point * TAU / 12.0 + phase;
			Vec3 position = e.frames.ground().point(0.65 * Math.cos(angle), 0.045, 0.65 * Math.sin(angle));
			e.sink.spawn(GARDEN_SPARKS[point % GARDEN_SPARKS.length], position, Vec3.ZERO, 0.78F, 10, 0);
		}

		if (!e.groundOnly) {
			Vec3 floor = e.frames.ground().origin();
			Vec3 waist = floor.lerp(e.frames.chest().origin(), 0.87);

			for(int wave = 0; wave < 2; ++wave) {
				for(int point = 0; point < 8; point += e.stride) {
					double rise = (double)point / 7.0;
					double angle = phase + (double)wave * Math.PI + rise * Math.PI * 1.12;
					double radius = 0.49 + 0.09 * Math.sin(rise * Math.PI);
					Vec3 center = floor.lerp(waist, rise);
					Vec3 offset = e.frames.ground().direction(radius * Math.cos(angle), 0.0, radius * Math.sin(angle));
					e.sink.spawn(GARDEN_SPARKS[(wave + point + e.step) % GARDEN_SPARKS.length], center.add(offset), Vec3.ZERO, 0.94F, 7, 0);
				}
			}

		}
	}

	private static void grandLeafing(Emitter e) {
		double phase = e.time() * 0.51;

		for(int point = 0; point < 8; point += e.stride) {
			double angle = phase + (double)point * TAU / 8.0;
			double radius = 0.51 + 0.17 * Math.sin(angle * 2.3 + (double)e.step);
			BlockParticleOption petals = point % 4 == 0 ? ROSE : point % 4 == 1 ? PEONY : LEAVES;
			e.sink.spawn(petals, e.anchor.point(radius * Math.cos(angle), 0.04 + 0.14 * (double)(point % 3), radius * Math.sin(angle)), e.anchor.direction(0.035 * Math.cos(angle), 0.048, 0.035 * Math.sin(angle)), 0.84F, 16, 0);
		}

		for(int arm = 0; arm < 2; ++arm) {
			for(int point = 0; point < 3; point += e.stride) {
				double angle = -phase + (double)arm * Math.PI + point * 0.35;
				double radius = 0.49 + point * 0.12;
				Vec3 position = e.anchor.point(radius * Math.cos(angle), 0.1 + point * 0.14, radius * Math.sin(angle));
				Vec3 drift = e.anchor.direction(0.023 * Math.cos(angle), 0.021, 0.023 * Math.sin(angle));
				e.sink.spawn((ParticleOptions)(point == 0 ? ParticleTypes.BUBBLE : LEAF_SWIRL), position, drift, 0.89F, 14, -12461621);
			}
		}

	}

	private static void flowingFall(Emitter e) {
		int count = e.moving ? 5 : 3;

		for(int i = 0; i < count; i += e.stride) {
			int index = e.step * count + i;
			double angle = index * 2.39;
			double spread = 0.39 + 0.14 * Math.sin(angle * 1.7);
			double side = e.moving ? spread * (double)(i - 2) / 2.0 + 0.1 * Math.cos(angle) : Math.cos(angle) * spread;
			double behind = e.moving ? -0.25 - 0.54 * (0.5 + 0.5 * Math.cos(index * 1.77)) : Math.sin(angle) * spread;
			Vec3 point = e.anchor.point(side, 0.015, behind);
			BlockState flower = FALL_FLOWERS[Math.floorMod(index, FALL_FLOWERS.length)];
			float size = (float)(0.32 + 0.29 * (0.5 + 0.5 * Math.sin(index * 1.62)));
			if (flower.is(Blocks.PINK_PETALS) || flower.is(Blocks.WILDFLOWERS)) {
				size *= 1.55F;
			}

			e.plants.spawn(flower, point, size, (float)index * 137.5F % 360.0F, (e.moving ? 36 : 22) + Math.floorMod(index, 8));
		}

		for(int i = 0; i < (e.moving ? 2 : 1); i += e.stride) {
			double angle = e.step * 0.95 + (double)i * Math.PI;
			int color = RAINBOW[Math.floorMod(e.step + i, RAINBOW.length)];
			e.sink.spawn(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, color), e.anchor.point(0.38 * Math.sin(angle), 0.16, e.moving ? -0.44 : 0.28 * Math.cos(angle)), new Vec3(0.008 * Math.cos(angle), 0.026, 0.008 * Math.sin(angle)), 0.73F, 19, 0);
		}

	}

	private static void blooming(Emitter e) {
		RuneFrames.Frame floor = e.frames.ground();
		double phase = e.step * 1.27;

		for(int point = 0; point < 6; point += e.stride) {
			double angle = phase + (double)point * TAU / 6.0;
			e.sink.spawn(ParticleTypes.HAPPY_VILLAGER, floor.point(0.67 * Math.cos(angle), 0.044, 0.53 * Math.sin(angle)), Vec3.ZERO, 0.52F, 13, -9373361);
		}

		for(int i = 0; i < 2; i += e.stride) {
			int index = e.step * 2 + i;
			double angle = phase + (double)i * Math.PI * 0.81;
			double radius = 0.69 + 0.18 * Math.sin(index * 1.71);
			double rise = 0.21 + 1.23 * (0.5 + 0.5 * Math.cos(index * 2.14));
			Vec3 point = floor.point(radius * Math.cos(angle), rise, radius * Math.sin(angle));
			e.plants.spawn(TRAIL_FLOWERS[index % TRAIL_FLOWERS.length], point, 0.18F + (float)(index % 3) * 0.02F, (float)index * 103.0F % 360.0F, 23);
		}

	}

	private static void grandSearing(Emitter e) {
		Vec3 center = e.frames.ground().origin();
		double phase = e.time() * 0.29;

		for(int i = 0; i < 18; i += e.stride) {
			double rise = (double)i / 17.0;
			double angle = phase + rise * TAU * 1.35;
			double radius = 0.94 + 0.26 * rise;
			Vec3 outward = new Vec3(Math.cos(angle), 0.0, Math.sin(angle));
			Vec3 point = center.add(outward.scale(radius)).add(0.0, 0.15 + rise * 0.92, 0.0);
			e.sink.spawn(i % 3 == 0 ? ParticleTypes.SMALL_FLAME : ParticleTypes.FLAME, point, outward.scale(0.009).add(0.0, 0.025, 0.0), i % 3 == 0 ? 0.64F : 0.88F, 13, 0);
		}

	}

	private static void grandFreezing(Emitter e) {
		Vec3 center = e.frames.ground().origin();
		double phase = e.time() * 0.23;
		int sparkLifetime = e.moving ? 10 : 8;

		for(int band = 0; band < 2; ++band) {
			int direction = band == 0 ? 1 : -1;

			for(int point = 0; point < FREEZING_ANGLES.length; point += e.stride) {
				double offset = FREEZING_ANGLES[point];
				double angle = offset + phase * (double)direction;
				double height = 0.56 + band * 0.22 + direction * 0.39 * Math.sin(offset);
				boolean highlight = (point / e.stride + direction * e.step + band) % 4 == 0;
				Vec3 spark = center.add(1.25 * Math.cos(angle), height, 1.25 * Math.sin(angle));
				e.sink.spawn(ParticleTypes.FIREWORK, spark, Vec3.ZERO, highlight ? 0.79F : 0.54F, sparkLifetime, highlight ? -1312001 : -4661517);
			}
		}

		for(int i = 0; i < 4; i += e.stride) {
			double angle = phase + (double)i * Math.PI / 2.0;
			double radius = 1.25 + (double)(i % 2) * 0.17;
			double height = 0.38 + 0.19 * Math.sin(angle + phase);
			e.sink.spawn(ICE_CHIPS, center.add(radius * Math.cos(angle), height, radius * Math.sin(angle)), new Vec3(0.041 * Math.cos(angle), 0.03, 0.041 * Math.sin(angle)), i % 2 == 0 ? 0.89F : 0.68F, 15, -2430218);
		}

	}

	private static double[] freezingAngles() {
		int segments = 192;
		double step = TAU / (double)segments;
		double[] lengths = new double[segments + 1];

		for(int i = 1; i <= segments; ++i) {
			double dy = 0.39 * (Math.sin((double)i * step) - Math.sin((double)(i - 1) * step));
			lengths[i] = lengths[i - 1] + Math.hypot(1.25 * step, dy);
		}

		double[] points = new double[24];
		int segment = 0;

		for(int i = 0; i < points.length; ++i) {
			double target;
			for(target = lengths[segments] * (double)i / (double)points.length; lengths[segment + 1] < target; ++segment) {
			}

			double part = (target - lengths[segment]) / (lengths[segment + 1] - lengths[segment]);
			points[i] = ((double)segment + part) * step;
		}

		return points;
	}

	private static void harmony(Emitter e) {
		for(int i = 0; i < 2; i += e.stride) {
			double angle = e.step * 0.91 + (double)i * Math.PI * 0.83;
			double height = i == 0 ? -0.39 : 0.02;
			e.sink.spawn(ParticleTypes.NOTE, e.anchor.point(0.47 * Math.cos(angle), height, 0.47 * Math.sin(angle)), e.anchor.direction(0.0, 0.018, 0.0), 0.72F, 17, NOTE_COLORS[(e.step + i) % NOTE_COLORS.length]);
		}

	}

	private static void spellbound(Emitter e) {
		double phase = e.time() * 0.49;

		for(int point = 0; point < 13; point += e.stride) {
			double angle = phase + (double)point * TAU / 13.0;
			double height = 0.39 + 0.054 * Math.sin(2.0 * angle);
			Vec3 target = e.anchor.point(0.44 * Math.cos(angle), height, 0.44 * Math.sin(angle));
			Vec3 motion = e.anchor.direction(0.12 * Math.sin(angle), 0.013 * Math.cos(angle), -0.12 * Math.cos(angle));
			e.sink.spawn(ParticleTypes.ENCHANT, target, motion, 0.99F, 12, -1);
		}

	}

	private static void primalFear(Emitter e) {
		double phase = e.step * 0.69;

		for(int i = 0; i < 7; i += e.stride) {
			double angle = phase + (double)i * TAU / 7.0;
			double radius = 0.59 + 0.2 * Math.sin(angle * 2.0 + phase);
			double y = -0.69 + 0.26 * Math.sin(angle + phase);
			Vec3 point = e.anchor.point(radius * Math.cos(angle), y, radius * Math.sin(angle));
			e.sink.spawn(ParticleTypes.WITCH, point, new Vec3(0.0, 0.027, 0.0), 0.92F, 20, -5298470);
			if (i % 2 == 0) {
				e.sink.spawn(ParticleTypes.FIREWORK, point.add(0.0, 0.25 + i * 0.09, 0.0), new Vec3(0.0, 0.037, 0.0), 0.72F, 15, -13361097);
			}
		}

	}

	private static void ornamental(Emitter e) {
		double phase = e.time() * 0.58;

		for(int point = 0; point < 13; point += e.stride) {
			double height = (double)point / 12.0;
			double angle = phase + height * TAU * 1.8;
			double y = -0.98 + 1.7 * height;
			double radius = 0.75 - height * 0.4 + 0.07 * Math.sin(angle * 2.0);
			Vec3 position = e.anchor.point(radius * Math.cos(angle), y, radius * Math.sin(angle));
			e.sink.spawn(ParticleTypes.FIREWORK, position, DRIFT, 0.69F, 13, -592897);
			if (point % 3 == 0) {
				DustParticleOptions colored = dust(ORNAMENTS[(e.step + point / 3) % ORNAMENTS.length], 0.93F);
				e.sink.spawn(colored, position.add(0.0, 0.12, 0.0), DRIFT, 1.13F, 13, 0);
			}
		}

		if (e.step % 7 == 0) {
			e.sink.spawn(ParticleTypes.HEART, e.frames.head().point(0.0, 0.79, 0.0), DRIFT, 0.85F, 18, 0);
		}

	}

	private static void featherFan(Emitter e, int[] colors, double width, double height) {
		for(int row = 0; row < 4; ++row) {
			int feathers = row == 0 ? 6 : (row == 3 ? 12 : 9);

			for(int feather = 0; feather < feathers; feather += e.stride) {
				double fraction = ((double)feather + 0.5 * (double)(row % 2)) / (double)feathers;
				double angle = (fraction - 0.5) * Math.PI * 1.03;
				double radius = 0.36 + row * 0.235;
				double flicker = 0.044 * Math.sin(e.step * 0.95 - row * 0.87 + feather * 1.35);
				Vec3 point = e.anchor.point(width * radius * Math.sin(angle) + flicker, -0.43 + height * radius * Math.cos(angle) + flicker, -0.42 - radius * 0.2);
				e.sink.spawn(ParticleTypes.FIREWORK, point, Vec3.ZERO, 0.47F + (float)row * 0.055F, 7, colors[row]);
				if (feather % 2 == 0) {
					Vec3 edge = point.add(e.anchor.direction(0.07, flicker, -0.04));
					e.sink.spawn(ParticleTypes.FIREWORK, edge, Vec3.ZERO, 0.34F, 6, colors[Math.min(3, row + 1)]);
				}
			}
		}

	}

	private static void superPumpkin(Emitter e) {
		for(int rib = 0; rib < 10; rib += e.stride) {
			for(int height = 0; height < 5; ++height) {
				double angle = (double)rib * TAU / 10.0 + 0.11 * Math.sin(e.step * 0.62 + height * 1.8);
				double t = (double)height / 4.0;
				double radius = 0.28 + (0.76 + 0.06 * Math.sin(e.step * 0.6 + (double)rib)) * Math.sin(Math.PI * t);
				Vec3 point = e.anchor.point(radius * Math.cos(angle), -0.78 + 1.16 * t, 0.69 * radius * Math.sin(angle));
				e.sink.spawn((ParticleOptions)(height % 2 == 0 ? PUMPKIN_SKIN : ParticleTypes.SMALL_FLAME), point, Vec3.ZERO, 0.73F + 0.14F * (float)Math.sin(angle + (double)e.step), 8, 0);
			}
		}

		for(int i = 0; i < 9; i += e.stride) {
			Vec3 tip = e.frames.head().point(0.2 * Math.sin(i * 0.32 + e.step * 0.24), 0.36 + 0.067 * (double)i, -0.04);
			e.sink.spawn(PUMPKIN_STEM, tip, Vec3.ZERO, 0.81F, 8, 0);
		}

	}

	private static DustParticleOptions dust(int color) {
		return dust(color, 0.78F);
	}

	private static DustParticleOptions dust(int color, float size) {
		return new DustParticleOptions(color, size);
	}

	@FunctionalInterface
	interface ParticleSink {
		void spawn(ParticleOptions options, Vec3 at, Vec3 velocity, float scale, int life, int tint);

		default void spawn(ParticleOptions options, Vec3 position, Vec3 velocity) {
			this.spawn(options, position, velocity, 1.0F, 0, 0);
		}
	}

	/** Whether a rune's waves are spread over the ticks between them, so its shape stays lit evenly and doesn't pulse. */
	static boolean even(Rune rune) {
		return rune.on == Rune.On.CHESTPLATE || rune.on == Rune.On.HELMET;
	}

	/** @param part how far between this wave and the next it is, from 0 to 1 */
	static record Emitter(ParticleSink sink, PlantSink plants, RuneFrames frames, RuneFrames.Frame anchor, int step, double part, int stride, boolean moving, boolean groundOnly) {
		/** The one that spawns only what falls to one tick of a wave: every {@code of}th, starting at the {@code turn}th. */
		static Emitter shared(ParticleSink sink, PlantSink plants, RuneFrames frames, RuneFrames.Frame anchor, int step, int turn, int of, int stride, boolean moving, boolean groundOnly) {
			int[] at = {0, 0};
			return new Emitter((options, from, velocity, scale, life, tint) -> {
				if (at[0]++ % of == turn) sink.spawn(options, from, velocity, scale, life, tint);
			}, (flower, from, size, yaw, life) -> {
				if (at[1]++ % of == turn) plants.spawn(flower, from, size, yaw, life);
			}, frames, anchor, step, turn / (double) of, stride, moving, groundOnly);
		}

		/** The step with how far it is to the next, for shapes that turn. */
		double time() {
			return this.step + this.part * this.stride;
		}

		void at(ParticleOptions particle, double side, double height, double front) {
			this.at(this.anchor, particle, side, height, front);
		}

		void at(RuneFrames.Frame frame, ParticleOptions particle, double side, double height, double front) {
			this.sink.spawn(particle, frame.point(side, height, front), DRIFT);
		}

		void local(ParticleOptions particle, double side, double height, double front, float scale, int lifetime, int tint) {
			this.sink.spawn(particle, this.anchor.point(side, height, front), Vec3.ZERO, scale, lifetime, tint);
		}

		void trail(ParticleOptions particle, boolean left, double side, double front, float scale, int lifetime) {
			RuneFrames.Frame shoe = this.frames.shoe(left);

			for(int i = 0; i < 4; i += this.stride) {
				double phase = i * 2.4 + this.step * 0.84;
				Vec3 point = shoe.point(side + 0.11 * Math.cos(phase), 0.035 + i * 0.035, front + 0.13 * Math.sin(phase));
				this.sink.spawn(particle, point, new Vec3(0.004 * Math.cos(phase), 0.01, 0.004 * Math.sin(phase)), scale, lifetime, 0);
			}

		}

		void carpet(ParticleOptions outside, int tint, int inside) {
			for(int side = -1; side <= 1; side += 2) {
				this.local(outside, side * 0.31, 0.085, -0.14, 0.82F, 34, tint);
				if (this.stride == 1) {
					this.local(outside, side * 0.27, 0.065, -0.26, 0.62F, 28, tint);
				}
			}

			DustParticleOptions color = dust(inside, 0.79F);

			for(int i = 0; i < 6; i += this.stride) {
				this.local(color, (double)(i % 3 - 1) * 0.14, 0.07 + (double)(i % 2) * 0.09, -0.12 - 0.052 * (double)i, 1.0F, 31, 0);
			}

			if (outside != ParticleTypes.FLAME) {
				this.local(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, inside), 0.0, 0.13, -0.17, 0.72F, 22, 0);
			}

		}

		void ring(ParticleOptions particle, double radius, double height, double angle) {
			this.at(particle, radius * Math.cos(angle), height, radius * Math.sin(angle));
		}
	}

	@FunctionalInterface
	interface PlantSink {
		void spawn(BlockState flower, Vec3 at, float size, float yaw, int life);
	}
}
