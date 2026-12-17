package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Sounds;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** The anvil sound the server plays: leave it, mute it, or swap it for a softer one. */
public final class AnvilSound extends Feature {
	private enum Mode {NORMAL, MUTED, REPLACED}

	private enum Swap {
		BELL, CHIME, PLING, LEVEL_UP, ORB, CLICK, HAT;

		SoundEvent event() {
			return switch (this) {
				case BELL -> SoundEvents.NOTE_BLOCK_BELL.value();
				case CHIME -> SoundEvents.NOTE_BLOCK_CHIME.value();
				case PLING -> SoundEvents.NOTE_BLOCK_PLING.value();
				case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
				case ORB -> SoundEvents.EXPERIENCE_ORB_PICKUP;
				case CLICK -> SoundEvents.UI_BUTTON_CLICK.value();
				case HAT -> SoundEvents.NOTE_BLOCK_HAT.value();
			};
		}
	}

	private static final String ID = "minecraft:block.anvil.place";
	private final ChoiceSetting<Mode> mode = add(new ChoiceSetting<>("mode", "Anvil sound", "Leave it as it is, mute it, or play another sound instead.", Mode.REPLACED).preview(AnvilSound::hear));
	private final ChoiceSetting<Swap> swap = add(new ChoiceSetting<>("swap", "Plays instead", "The sound that takes its place.", Swap.CLICK).preview(AnvilSound::hear));
	private final IntSetting volume = add(new IntSetting("volume", "Volume", "How loud the replacement is.", 40, 0, 100, "%").preview(AnvilSound::hear));
	private static AnvilSound instance;
	private long lastAt, heardAt;

	/** What you'd hear from the choice you just made. */
	private static void hear() {
		AnvilSound a = instance;
		long now = System.currentTimeMillis();
		if (a == null || now - a.heardAt < 150) return;
		a.heardAt = now;
		var sounds = Minecraft.getInstance().getSoundManager();
		switch (a.mode.get()) {
			case NORMAL -> sounds.play(SimpleSoundInstance.forUI(SoundEvents.ANVIL_PLACE, 1f, 1f));
			case REPLACED -> {
				if (a.volume.get() > 0) sounds.play(SimpleSoundInstance.forUI(a.swap.get().event(), 1.1f, a.volume.get() / 100f));
			}
			default -> {
			}
		}
	}

	public AnvilSound() {
		super("anvilSound", "Anvil Sound", "Mutes the anvil sound the server plays (minecraft:block.anvil.place), or swaps it for a quieter one. Changing a choice or the volume plays it.", Category.GENERAL, false);
		instance = this;
	}

	@Override
	public void init() {
		Sounds.register((id, x, y, z) -> {
			if (!enabled() || !id.equals(ID) || mode.get() == Mode.NORMAL) return false;
			if (mode.get() == Mode.REPLACED) {
				long now = System.currentTimeMillis();
				// A burst of breaking glass is one sound, not twenty.
				if (now - lastAt > 120) {
					lastAt = now;
					float vol = volume.get() / 100f;
					if (vol > 0) Minecraft.getInstance().execute(() -> Minecraft.getInstance().getSoundManager()
							.play(SimpleSoundInstance.forUI(swap.get().event(), 1.1f, vol)));
				}
			}
			return true;
		});
	}
}
