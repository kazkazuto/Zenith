package dev.zenith.ui;

import dev.zenith.Changelog;
import dev.zenith.core.Gate;
import dev.zenith.update.Updater;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.net.URI;
import java.util.List;

/** In place of every Zenith menu while this version or this player isn't allowed to use Zenith. */
public final class LockScreen extends FrostedScreen {
	private static final int W = 270;
	private int x, y, h;

	public LockScreen() {
		super(Component.literal("Zenith is turned off"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private String action() {
		if (Gate.why() != Gate.Why.VERSION) return "";
		return switch (Updater.state()) {
			case AVAILABLE, FAILED -> "Update now";
			case DOWNLOADING, CHECKING -> "One moment…";
			case READY -> "Restart now";
			default -> "Open download page";
		};
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
		super.extractRenderState(g, mx, my, tick);
		Theme.refresh();
		boolean player = Gate.why() == Gate.Why.PLAYER;
		String text = player ? "This account can't use Zenith or any of its features. Slurs and derogatory language are one reason that happens. If you think it's a mistake, talk to Zenith staff."
				: "Version " + Changelog.VERSION + " no longer works. Your settings are safe: they're back as soon as you update.";
		List<String> lines = Draw.wrap(font, text, W - 28);
		h = 70 + lines.size() * 11;
		x = (width - W) / 2;
		y = (height - h) / 2;
		glassPanel(g, x, y, W, h);
		Draw.text(g, font, player ? "You're blacklisted from Zenith" : "Update Zenith to keep using it", x + 14, y + 12, Theme.TEXT);
		int ty = y + 28;
		for (String line : lines) {
			Draw.text(g, font, line, x + 14, ty, Theme.MUTED);
			ty += 11;
		}
		String action = action();
		if (action.isEmpty()) button(g, mx, my, x + 14, W - 28, "Close", true);
		else {
			button(g, mx, my, x + 14, 80, "Close", false);
			button(g, mx, my, x + 100, W - 114, action, true);
		}
	}

	private void button(GuiGraphicsExtractor g, int mx, int my, int bx, int bw, String label, boolean primary) {
		int by = y + h - 30;
		boolean hover = Draw.inside(mx, my, bx, by, bw, 18);
		int base = primary ? Theme.accent(bx, by) : Theme.FIELD;
		Draw.round(g, bx, by, bw, 18, 5, hover ? primary ? Anim.lerpColor(base, 0xFFFFFFFF, 0.2f) : Theme.FIELD_HOVER : base);
		Draw.textCentered(g, font, label, bx + bw / 2, by + 5, primary || hover ? 0xFFFFFFFF : Theme.MUTED);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		String action = action();
		int by = y + h - 30;
		if (action.isEmpty() || !Draw.inside(event.x(), event.y(), x + 100, by, W - 114, 18)) {
			if (Draw.inside(event.x(), event.y(), x + 14, by, action.isEmpty() ? W - 28 : 80, 18)) onClose();
			return true;
		}
		switch (Updater.state()) {
			case AVAILABLE, FAILED -> Updater.update();
			case READY -> Updater.restart();
			case UP_TO_DATE, UNAVAILABLE -> Util.getPlatform().openUri(URI.create("https://github.com/" + Updater.REPO + "/releases/latest"));
			default -> {
			}
		}
		return true;
	}
}
