package dev.zenith.storage;

import dev.zenith.Config;

/**
 * The storage and inventory views' colors (this stands in for Endsight's palette): one of the Zenith menu themes, the
 * theme the menu uses, or Clear, which keeps the frames and text but lets the game show through.
 */
final class Theme {
	static final int RADIUS = 6, RADIUS_LG = 10;

	private Theme() {
	}

	private static int[] cache;
	private static Config.MenuTheme cachedFor;
	private static long cachedAt;

	/** Which theme's colors the storage view uses (null = follow the menu). */
	static Config.MenuTheme theme() {
		String s = Config.get().storageTheme;
		if (s == null || s.isEmpty() || s.equals("MENU") || s.equals("CLEAR")) return dev.zenith.ui.Theme.current();
		try {
			return Config.MenuTheme.valueOf(s);
		} catch (IllegalArgumentException e) {
			return dev.zenith.ui.Theme.current();
		}
	}

	static boolean clear() {
		return "CLEAR".equals(Config.get().storageTheme);
	}

	private static int[] c() {
		Config.MenuTheme t = theme();
		long now = System.currentTimeMillis();
		if (cache == null || t != cachedFor || now - cachedAt > 1000) {
			cache = dev.zenith.ui.Theme.colorsFor(t);
			cachedFor = t;
			cachedAt = now;
		}
		return cache;
	}

	private static int surf(int color) {
		return clear() ? color & 0x00FFFFFF | 0x30000000 : color;
	}

	static int bg() {
		return clear() ? 0x00000000 : c()[1];
	}

	static int surface() {
		return surf(c()[3]);
	}

	static int hover() {
		return surf(c()[4]);
	}

	static int input() {
		return surf(c()[5]);
	}

	static int line() {
		return c()[7];
	}

	static int text() {
		return c()[8];
	}

	static int muted() {
		return c()[9];
	}

	static int dim() {
		return c()[10];
	}

	static int scrim() {
		return clear() ? 0 : c()[0];
	}

	static int accent() {
		return dev.zenith.ui.Theme.accentFor(theme(), (int) (System.currentTimeMillis() / 8 % 400), 0);
	}

	static int pos() {
		return dev.zenith.ui.Theme.GOOD;
	}

	static int obs() {
		return 0xFFFFD166;
	}
}
