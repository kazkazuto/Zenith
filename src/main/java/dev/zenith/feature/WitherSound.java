package dev.zenith.feature;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** The wither's spawn roar and the dragon's growl (a slayer quest starting), each swapped for a gentler sound (or kept) at a volume you pick. */
public final class WitherSound {
	/** The choices, in menu order; null is the wither's own roar. */
	public static final String[] NAMES = {"Original", "Bell", "Chime", "Amethyst", "Level up", "Beacon", "Pling", "Harp", "Meow", "Silent"};
	private static final String[] IDS = {null, "block.bell.use", "block.note_block.chime", "block.amethyst_block.chime", "entity.player.levelup",
			"block.beacon.activate", "block.note_block.pling", "block.note_block.harp", "entity.cat.ambient", ""};
	private static final String WITHER = "minecraft:entity.wither.spawn";
	private static final String GROWL = "minecraft:entity.ender_dragon.growl";
	private static boolean ours;

	private WitherSound() {
	}

	public static String label(int choice) {
		return NAMES[Math.floorMod(choice, NAMES.length)];
	}

	/** Called for each sound the game is about to play: true when it's one of these two and we played ours instead. */
	public static boolean replace(SoundInstance s) {
		if (ours || s == null) return false;
		Config c = Config.get();
		String id = s.getIdentifier().toString();
		boolean wither = WITHER.equals(id);
		if (!wither && !GROWL.equals(id)) return false;
		int choice = wither ? c.witherSound : c.growlSound, volume = wither ? c.witherVolume : c.growlVolume;
		if (choice == 0 && volume >= 100) return false;
		if (volume <= 0 || choice == NAMES.length - 1) return true;
		if (wither) play(choice, volume / 100f);
		else playGrowl(choice, volume / 100f);
		return true;
	}

	/** Plays the choice at {@code volume} (also the preview in the menu). */
	public static void play(int choice, float volume) {
		play(choice, volume, "entity.wither.spawn");
	}

	/** The same choices for the growl, where "Original" is the growl itself. */
	public static void playGrowl(int choice, float volume) {
		play(choice, volume, "entity.ender_dragon.growl");
	}

	private static void play(int choice, float volume, String original) {
		String id = IDS[Math.floorMod(choice, IDS.length)];
		if (id != null && id.isEmpty()) return;
		var event = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id == null ? original : id));
		ours = true;
		try {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, 1f, Math.max(0f, Math.min(1f, volume))));
		} finally {
			ours = false;
		}
	}
}
