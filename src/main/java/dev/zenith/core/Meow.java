package dev.zenith.core;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** The cat meow (entity.cat.ambient) that any Zenith sound can be swapped for, and Meow mode. */
public final class Meow {
	public static final SoundEvent SOUND = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace("entity.cat.ambient"));
	private static final java.util.Random RANDOM = new java.util.Random();

	private Meow() {
	}

	/** Meow mode: every celebration and fixed Zenith sound meows, and fireworks burst into cat faces. */
	public static boolean mode() {
		return Config.get().meowMode;
	}

	public static void play(float volume) {
		play(volume, 0.9f + RANDOM.nextFloat() * 0.3f);
	}

	public static void play(float volume, float pitch) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SOUND, pitch, volume));
	}

	/** Plays {@code normal} as usual, or a meow in Meow mode. */
	public static void orPlay(net.minecraft.sounds.SoundEvent normal, float volume, float pitch) {
		Minecraft mc = Minecraft.getInstance();
		if (mode()) play(volume);
		else if (mc.player != null) mc.player.playSound(normal, volume, pitch);
	}
}
