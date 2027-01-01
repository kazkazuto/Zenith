package dev.zenith.core;

import java.util.ArrayList;
import java.util.List;

/** Sounds the server plays, by id ("minecraft:entity.player.hurt_freeze"), offered to features that watch or mute them. */
public final class Sounds {
	@FunctionalInterface
	public interface Filter {
		/** @return true to keep the sound from playing */
		boolean test(String id, double x, double y, double z);
	}

	private static final List<Filter> FILTERS = new ArrayList<>();

	private Sounds() {
	}

	public static void register(Filter filter) {
		FILTERS.add(filter);
	}

	@FunctionalInterface
	public interface Loudness {
		/** @return how loud to play it: 1 is as the server sent it, 0 is silent */
		float of(String id);
	}

	private static final List<Loudness> LOUDNESS = new ArrayList<>();

	public static void quieten(Loudness loudness) {
		LOUDNESS.add(loudness);
	}

	public static float loudness(String id) {
		float all = 1;
		for (Loudness l : LOUDNESS) all *= l.of(id);
		return all;
	}

	/** The volume to play at. Over 1 the server's number is how far a sound carries, not how loud it is. */
	public static float scaled(float volume, float loudness) {
		return loudness >= 1 ? volume : Math.min(1, volume) * loudness;
	}

	public static boolean blocked(String id, double x, double y, double z) {
		boolean block = false;
		for (Filter f : FILTERS) block |= f.test(id, x, y, z);
		return block;
	}
}
