package dev.zenith.feature;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** The wither's spawn roar, swapped for a gentler sound (or kept) at a volume you pick. */
public final class WitherSound {
	/** The choices, in menu order; null is the wither's own roar. */
	public static final String[] NAMES = {"Original", "Bell", "Chime", "Amethyst", "Level up", "Beacon", "Pling", "Harp", "Meow", "Silent"};
	private static final String[] IDS = {null, "block.bell.use", "block.note_block.chime", "block.amethyst_block.chime", "entity.player.levelup",
			"block.beacon.activate", "block.note_block.pling", "block.note_block.harp", "entity.cat.ambient", ""};
	private static final String WITHER = "minecraft:entity.wither.spawn";
	private static boolean ours;

	private WitherSound() {
	}

	public static String label(int choice) {
		return NAMES[Math.floorMod(choice, NAMES.length)];
	}

	/** Called for each sound the game is about to play: true when it's the wither's roar and we played ours instead. */
	public static boolean replace(SoundInstance s) {
		if (ours || s == null) return false;
		Config c = Config.get();
		if (c.witherSound == 0 && c.witherVolume >= 100) return false;
		if (!WITHER.equals(s.getIdentifier().toString())) return false;
		if (c.witherVolume <= 0 || c.witherSound == NAMES.length - 1) return true;
		play(c.witherSound, c.witherVolume / 100f);
		return true;
	}

	/** Plays the choice at {@code volume} (also the preview in the menu). */
	public static void play(int choice, float volume) {
		String id = IDS[Math.floorMod(choice, IDS.length)];
		if (id != null && id.isEmpty()) return;
		var event = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id == null ? "entity.wither.spawn" : id));
		ours = true;
		try {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, 1f, Math.max(0f, Math.min(1f, volume))));
		} finally {
			ours = false;
		}
	}
}
