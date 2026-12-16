package dev.zenith.feature.chat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** The sounds the chat alerts choose between. */
enum ChatPing {
	PLING, BELL, CHIME, LEVEL_UP, ORB, NONE;

	void play() {
		if (this == NONE) return;
		var sound = switch (this) {
			case BELL -> SoundEvents.NOTE_BLOCK_BELL.value();
			case CHIME -> SoundEvents.NOTE_BLOCK_CHIME.value();
			case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
			case ORB -> SoundEvents.EXPERIENCE_ORB_PICKUP;
			default -> SoundEvents.NOTE_BLOCK_PLING.value();
		};
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, this == PLING ? 1.6f : 1.2f, .9f));
	}
}
