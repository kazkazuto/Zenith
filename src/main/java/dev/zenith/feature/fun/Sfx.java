package dev.zenith.feature.fun;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.List;

/** Sounds played on a timeline (ms after start), as menu sounds so they're heard wherever you are. */
final class Sfx {
	record Cue(long at, SoundEvent sound, float pitch, float volume) {
	}

	private final List<Cue> cues = new ArrayList<>();
	private long start = -1, upTo = -1;

	void start(long now, List<Cue> list) {
		cues.clear();
		cues.addAll(list);
		start = now;
		upTo = -1;
	}

	void stop() {
		cues.clear();
		start = -1;
	}

	void tick(long now) {
		if (start < 0) return;
		long t = now - start;
		for (Cue c : cues) if (c.at() > upTo && c.at() <= t) play(c.sound(), c.pitch(), c.volume());
		upTo = t;
	}

	static void play(SoundEvent s, float pitch, float volume) {
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
	}
}
