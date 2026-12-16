package dev.zenith.share;

import net.minecraft.util.Util;

/** Waits longer after each failed call to the Zenith Worker, so a broken one isn't asked over and over. */
public final class Backoff {
	private static final long[] WAITS = {60_000, 5 * 60_000, 20 * 60_000, 60 * 60_000};
	private volatile int failures;
	private volatile long until;

	public boolean ready() {
		return Util.getMillis() >= until;
	}

	public void worked() {
		failures = 0;
		until = 0;
	}

	public void failed() {
		until = Util.getMillis() + WAITS[Math.min(failures++, WAITS.length - 1)];
	}
}
