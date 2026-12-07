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
		if (s == null || s.isEmpty() || s.equals("MENU") || s.equals("CLEAR") || s.equals("NONE")) return dev.zenith.ui.Theme.current();
		try {
			return Config.MenuTheme.valueOf(s);
		} catch (IllegalArgumentException e) {
			return dev.zenith.ui.Theme.current();
		}
	}

	/** No theme: Minecraft's own chest look, in the greys of the popular dark mode resource packs; no effects. */
	static boolean none() {
		return "NONE".equals(Config.get().storageTheme);
	}

	/**
	 * No theme's colours. Darkness 0 is a chest from a dark mode pack (a #4F4F4F panel, #161616 slot edges); 100 is pure
	 * black. As the panel darkens the slot lines turn lighter than it, so the grid always shows.
	 * Order: scrim, panel, sidebar, card, card hover, field, field hover, line, text, muted, faint, off, tooltip.
	 */
	private static int[] vanilla() {
		float k = Math.clamp(Config.get().storageNoneDark, 0, 100) / 100f;
		int panel = grey(0x4F, 0x00, k);
		return new int[]{0x99101010, 0xFF101010, panel, panel, grey(0x5C, 0x16, k), grey(0x2A, 0x10, k), grey(0x33, 0x1A, k),
				grey(0x16, 0x3A, k), 0xFFE0E0E0, 0xFFA8A8A8, 0xFF7A7A7A, grey(0x38, 0x24, k), 0xF0100010};
	}

	private static int grey(int from, int to, float k) {
		int v = Math.round(from + (to - from) * k);
		return 0xFF000000 | v << 16 | v << 8 | v;
	}

	static boolean clear() {
		return "CLEAR".equals(Config.get().storageTheme);
	}

	private static int[] c() {
		if (none()) return vanilla();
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
		if (none()) return 0xFFCFCFCF;
		return dev.zenith.ui.Theme.accentFor(theme(), (int) (System.currentTimeMillis() / 8 % 400), 0);
	}

	static int pos() {
		return dev.zenith.ui.Theme.GOOD;
	}

	static int obs() {
		return 0xFFFFD166;
	}
}
