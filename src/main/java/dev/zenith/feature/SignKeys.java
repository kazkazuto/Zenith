package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;

/** Enter presses Done on a sign (the arrow keys still move between lines). The work is in {@code SignEditMixin}. */
public final class SignKeys extends Feature {
	private static SignKeys instance;

	public SignKeys() {
		super("signKeys", "Enter Finishes Signs", "Enter presses Done on any sign; the up and down arrows move between its lines.", Category.UTILITY, true);
		instance = this;
	}

	@Override
	public void init() {
	}

	public static boolean on() {
		return instance != null && instance.enabled();
	}
}
