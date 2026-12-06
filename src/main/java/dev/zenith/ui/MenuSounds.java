package dev.zenith.ui;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** The little sounds the menu can make when you change page or flip a switch. */
public final class MenuSounds {
	private MenuSounds() {
	}

	public static String label(Config.MenuSound s) {
		return switch (s) {
			case NONE -> "None";
			case CLICK -> "Click";
			case TICK -> "Tick";
			case POP -> "Pop";
			case BELL -> "Bell";
			case CHIME -> "Chime";
			case BUBBLE -> "Bubble";
			case MEOW -> "Meow";
		};
	}

	public static void tab() {
		play(Config.get().menuSoundTab, 1.0f);
	}

	public static void category() {
		play(Config.get().menuSoundCategory, 0.9f);
	}

	public static void toggle() {
		play(Config.get().menuSoundToggle, 1.2f);
	}

	public static void play(Config.MenuSound s, float pitch) {
		Config c = Config.get();
		if (s == Config.MenuSound.NONE || c.menuSoundVolume <= 0) return;
		if (s == Config.MenuSound.MEOW) {
			dev.zenith.core.Meow.play(c.menuSoundVolume / 100f, pitch);
			return;
		}
		SoundEvent e = switch (s) {
			case CLICK -> SoundEvents.UI_BUTTON_CLICK.value();
			case TICK -> SoundEvents.NOTE_BLOCK_HAT.value();
			case POP -> SoundEvents.EXPERIENCE_ORB_PICKUP;
			case BELL -> SoundEvents.NOTE_BLOCK_BELL.value();
			case CHIME -> SoundEvents.NOTE_BLOCK_CHIME.value();
			case BUBBLE -> SoundEvents.BUBBLE_COLUMN_BUBBLE_POP;
			default -> null;
		};
		if (e != null) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, pitch, c.menuSoundVolume / 100f));
	}
}
