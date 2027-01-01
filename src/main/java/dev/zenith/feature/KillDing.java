package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Sounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/** How loud the ding the server plays for a kill is. */
public final class KillDing {
	public static final String ID = "dragsim:zenith.kill_ding";
	private static long heardAt;

	private KillDing() {
	}

	public static void init() {
		Sounds.quieten(id -> id.equals(ID) ? Config.get().killDingVolume / 100f : 1);
	}

	/** The ding at the volume just picked. Off the server, whose pack names it, the orb sound it is made of. */
	public static void hear() {
		long now = System.currentTimeMillis();
		float volume = Config.get().killDingVolume / 100f;
		if (volume <= 0 || now - heardAt < 150) return;
		heardAt = now;
		var sounds = Minecraft.getInstance().getSoundManager();
		Identifier id = Identifier.parse(ID);
		sounds.play(SimpleSoundInstance.forUI(sounds.getSoundEvent(id) == null ? SoundEvents.EXPERIENCE_ORB_PICKUP : SoundEvent.createVariableRangeEvent(id), 1, volume));
	}
}
