package dev.zenith.profile;

import dev.zenith.Config;
import net.minecraft.util.Util;

/**
 * The profile viewer's colours (ARGB). They follow the Zenith menu's theme and accent, with the background and bars
 * from the viewer's own settings (Utilities → Profile viewer). {@link #refresh()} sets them for the frame.
 */
public final class Theme {
	public static int PANEL, PANEL_HI, CARD, CARD_HOVER, ROW_HOVER = 0x14FFFFFF, LINE, FIELD, FIELD_HOVER, HUD_BG = 0x80101014;
	public static int ACCENT, ACCENT_SOFT, ACCENT_HOVER, TEXT, MUTED, FAINT, OFF;
	public static final int GOOD = 0xFF4ADE80, BAD = 0xFFF87171, WARN = 0xFFFFC857, HALO = 0xFFFFD166;

	static {
		refresh();
	}

	private Theme() {
	}

	/** The background colour (no alpha) the settings pick: the menu's own panel, full black, or a chosen colour. */
	public static int background() {
		Config c = Config.get();
		return switch (c.profileBg) {
			case 1 -> 0x000000;
			case 2 -> c.profileBgColor & 0xFFFFFF;
			default -> dev.zenith.ui.Theme.PANEL & 0xFFFFFF;
		};
	}

	/** Sets the colours for this frame. Cheap: call it every frame. */
	public static void refresh() {
		dev.zenith.ui.Theme.refresh();
		Config c = Config.get();
		int alpha = Math.round(Math.clamp(c.profileBgOpacity, 20, 100) * 2.55f);
		boolean black = c.profileBg == 1;
		PANEL = alpha << 24 | background();
		PANEL_HI = black ? 0xFF0D0D0D : dev.zenith.ui.Theme.SIDEBAR;
		CARD = black ? 0xFF0F0F0F : dev.zenith.ui.Theme.CARD;
		CARD_HOVER = black ? 0xFF181818 : dev.zenith.ui.Theme.CARD_HOVER;
		FIELD = black ? 0xFF161616 : dev.zenith.ui.Theme.FIELD;
		FIELD_HOVER = black ? 0xFF222222 : dev.zenith.ui.Theme.FIELD_HOVER;
		LINE = black ? 0xFF222222 : dev.zenith.ui.Theme.LINE;
		TEXT = dev.zenith.ui.Theme.TEXT;
		MUTED = dev.zenith.ui.Theme.MUTED;
		FAINT = dev.zenith.ui.Theme.FAINT;
		OFF = black ? 0xFF262626 : dev.zenith.ui.Theme.OFF;
		ACCENT = dev.zenith.ui.Theme.accent(0, 0);
		ACCENT_SOFT = 0x40000000 | ACCENT & 0xFFFFFF;
		ACCENT_HOVER = dev.zenith.ui.Anim.lerpColor(ACCENT, 0xFFFFFFFF, 0.3f);
	}

	/** The accent at a spot, flowing when the menu's accent is a rainbow. */
	public static int accent(int x, int y) {
		return dev.zenith.ui.Theme.accent(x, y);
	}

	/** A progress bar's colour at a spot: rainbow when maxed (if on), else the bar setting. */
	public static int bar(int x, int y, boolean maxed) {
		Config c = Config.get();
		if (maxed && c.profileMaxRainbow || c.profileBar == 1) return rainbow(x, y);
		if (c.profileBar == 2) return c.profileBarColor | 0xFF000000;
		return accent(x, y);
	}

	/** A rainbow that flows along a bar. */
	public static int rainbow(int x, int y) {
		float hue = (x + y * 0.5f) / 160f - Util.getMillis() / 2400f;
		return dev.zenith.ui.Theme.hsv(hue - (float) Math.floor(hue), 0.62f, 1f);
	}
}
