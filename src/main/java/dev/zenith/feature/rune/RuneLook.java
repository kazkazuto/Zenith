package dev.zenith.feature.rune;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * How one particle of a rune looks and moves: which picture it has as it ages, how wide it is, its color. The same for
 * the ones in the world and the ones in the customizer. Adapted from Eclipse, with its developer's permission.
 *
 * @param still its picture, or null when it has several that follow each other
 */
record RuneLook(Identifier still, ParticleType<?> type, float width, int rgb) {
	private static final Identifier[] PUFF = frames("generic_", 8), SPARK = frames("spark_", 8), SPELL = frames("spell_", 8), EFFECT = frames("effect_", 8), GLITTER = frames("glitter_", 8), SOUL = frames("soul_", 11);
	private static final Identifier[] LETTERS = new Identifier[26];
	private static final Map<ParticleType<?>, Identifier> STILLS = new HashMap<>();
	private static final Map<Block, Identifier> BLOCKS = new IdentityHashMap<>();
	/** How many pixels of a block's or item's picture a chip of it shows. */
	static final int CHIP = 6;

	static {
		for (int i = 0; i < LETTERS.length; i++) LETTERS[i] = particle("sga_" + (char) ('a' + i));
		STILLS.put(ParticleTypes.FLAME, particle("flame"));
		STILLS.put(ParticleTypes.SMALL_FLAME, particle("flame"));
		STILLS.put(ParticleTypes.CRIT, particle("critical_hit"));
		STILLS.put(ParticleTypes.ENCHANTED_HIT, particle("enchanted_hit"));
		STILLS.put(ParticleTypes.HEART, particle("heart"));
		STILLS.put(ParticleTypes.NOTE, particle("note"));
		STILLS.put(ParticleTypes.HAPPY_VILLAGER, particle("glint"));
		STILLS.put(ParticleTypes.BUBBLE, particle("bubble"));
		STILLS.put(ParticleTypes.FALLING_LAVA, particle("drip_fall"));
		STILLS.put(ParticleTypes.FALLING_WATER, particle("drip_fall"));
	}

	private static Identifier particle(String name) {
		return Identifier.withDefaultNamespace("textures/particle/" + name + ".png");
	}

	private static Identifier[] frames(String name, int count) {
		Identifier[] out = new Identifier[count];
		for (int i = 0; i < count; i++) out[i] = particle(name + i);
		return out;
	}

	static RuneLook of(ParticleOptions options, float scale, int tint, boolean spellbound) {
		ParticleType<?> type = options.getType();
		Identifier still = switch (options) {
			case BlockParticleOption block -> block(block.getState().getBlock());
			case ItemParticleOption item -> BuiltInRegistries.ITEM.getKey(item.getItem().item().value()).withPath(p -> "textures/item/" + p + ".png");
			default -> STILLS.get(type);
		};
		float size = 0.19f;
		if (type == ParticleTypes.CLOUD || type == ParticleTypes.SMOKE || type == ParticleTypes.WHITE_SMOKE) size = 0.37f;
		else if (type == ParticleTypes.HEART || type == ParticleTypes.NOTE || type == ParticleTypes.SOUL) size = 0.28f;
		else if (type == ParticleTypes.FALLING_WATER || type == ParticleTypes.FALLING_LAVA || type == ParticleTypes.BUBBLE) size = 0.13f;
		else if (type == ParticleTypes.ENCHANT) size = spellbound ? 0.086f : 0.1f;
		if (options instanceof DustParticleOptions dust) size *= dust.getScale();
		return new RuneLook(still, type, size * scale, tint == 0 ? color(options) : tint);
	}

	static Identifier block(Block block) {
		return BLOCKS.computeIfAbsent(block, b -> {
			String path = BuiltInRegistries.BLOCK.getKey(b).getPath();
			return Identifier.withDefaultNamespace("textures/block/" + path + (path.equals("rose_bush") || path.equals("peony") ? "_top" : "") + ".png");
		});
	}

	/** The picture for how far through its life it is, from 0 to 1. */
	Identifier texture(double progress, int number) {
		if (still != null) return still;
		if (type == ParticleTypes.ENCHANT) return LETTERS[Math.floorMod(number, LETTERS.length)];
		Identifier[] frames = type == ParticleTypes.FIREWORK ? SPARK : type == ParticleTypes.WITCH ? SPELL : type == ParticleTypes.ENTITY_EFFECT ? EFFECT
				: type == ParticleTypes.END_ROD ? GLITTER : type == ParticleTypes.SOUL ? SOUL : PUFF;
		int at = Math.min(frames.length - 1, (int) (progress * frames.length));
		// The game's own pictures shrink from the last to the first, but a soul's go forward.
		return frames[type == ParticleTypes.SOUL ? at : frames.length - 1 - at];
	}

	/** A chip of a block or item, not a whole picture. */
	boolean chip() {
		return type == ParticleTypes.BLOCK || type == ParticleTypes.ITEM;
	}

	static int chipX(int number) {
		return Math.floorMod(number * 7, 16 - CHIP);
	}

	static int chipY(int number) {
		return Math.floorMod(number * 3 + number / 10, 16 - CHIP);
	}

	boolean falls(boolean spellbound) {
		return type == ParticleTypes.ENCHANT && !spellbound || type == ParticleTypes.BLOCK || type == ParticleTypes.FALLING_WATER || type == ParticleTypes.FALLING_LAVA;
	}

	/** How far it has gone from where it started, {@code age} in ticks. */
	Vec3 moved(Vec3 velocity, double age, double progress, boolean spellbound) {
		boolean letter = type == ParticleTypes.ENCHANT;
		double drift = letter ? spellbound ? progress : 1 - progress : Math.min(age, 14), rise = letter && !spellbound ? -1.2 * progress * progress * progress : 0;
		if (type == ParticleTypes.FALLING_WATER || type == ParticleTypes.FALLING_LAVA) rise -= 0.0034 * age * age;
		else if (type == ParticleTypes.BLOCK) rise -= 0.0024 * age * age;
		return velocity.scale(drift).add(0, rise, 0);
	}

	static float alpha(double progress) {
		return (float) Math.clamp((1 - progress) * 3, 0, 1);
	}

	static int life(int asked) {
		return asked > 0 ? asked : 18;
	}

	private static int color(ParticleOptions options) {
		if (options instanceof DustParticleOptions dust) return rgb(dust.getColor().x, dust.getColor().y, dust.getColor().z);
		if (options instanceof ColorParticleOption c) return rgb(c.getRed(), c.getGreen(), c.getBlue());
		ParticleType<?> type = options.getType();
		return type == ParticleTypes.FALLING_LAVA ? 0xFF8C18 : type == ParticleTypes.FALLING_WATER ? 0x638CFF : type == ParticleTypes.HAPPY_VILLAGER ? 0x65ED4A
				: type == ParticleTypes.WITCH ? 0xB656DC : type == ParticleTypes.SMOKE ? 0x64646B : 0xFFFFFF;
	}

	private static int rgb(float r, float g, float b) {
		return Math.round(255 * r) << 16 | Math.round(255 * g) << 8 | Math.round(255 * b);
	}
}
