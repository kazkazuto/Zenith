package dev.zenith.ui;

import dev.zenith.feature.Heads;
import dev.zenith.feature.fun.TokenBoard;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.List;

/** {@code /z leaderboard}: who has found a pirate token, and how many times, most first. */
public final class LeaderboardScreen extends Screen {
	private static final int GOLD = 0xFFFFC94A, SILVER = 0xFFD6DCE4, BRONZE = 0xFFE0955A;
	private final long openedAt = Util.getMillis();
	private List<TokenBoard.Entry> entries;
	private boolean failed;
	private float scroll;
	private int px, py, pw, ph, contentH;

	public LeaderboardScreen() {
		super(Component.literal("Pirate token leaderboard"));
	}

	@Override
	public void added() {
		super.added();
		TokenBoard.load(list -> {
			if (list == null) failed = true;
			else entries = list;
		});
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		Theme.refresh();
		float in = Anim.out(Anim.clamp01((Util.getMillis() - openedAt) / 200f));
		float before = Draw.alpha;
		Draw.alpha = in;
		pw = Math.min(300, width - 20);
		ph = Math.min(300, height - 20);
		px = (width - pw) / 2;
		py = (height - ph) / 2 + Math.round((1 - in) * 8);
		Draw.round(g, px, py, pw, ph, 6, Theme.PANEL | 0xF0000000);
		Draw.roundOutline(g, px, py, pw, ph, 6, Anim.withAlpha(GOLD, 0.55f));
		// A coin and the title.
		Draw.circle(g, px + 20, py + 18, 8, GOLD);
		Draw.circle(g, px + 20, py + 18, 6, 0xFFE8A93A);
		Draw.textCentered(g, font, "§l$", px + 20, py + 14, 0xFFFFF4C0);
		Draw.text(g, font, "§lPirate Token Leaderboard", px + 34, py + 10, GOLD);
		Draw.text(g, font, entries == null ? (failed ? "§cCouldn't reach the leaderboard." : "Loading…")
				: entries.isEmpty() ? "Nobody has found one yet." : entries.size() + " found so far · 1 in 137,500 per kill", px + 34, py + 21, Theme.MUTED);
		Draw.rect(g, px + 1, py + 36, pw - 2, 1, Theme.LINE);
		if (entries == null || entries.isEmpty()) {
			Draw.alpha = before;
			return;
		}
		int top = py + 40, bottom = py + ph - 6;
		scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - (bottom - top))));
		g.enableScissor(px, top, px + pw, bottom);
		int y = top - Math.round(scroll), start = y;
		String me = minecraft != null && minecraft.getUser() != null ? minecraft.getUser().getName() : "";
		long now = System.currentTimeMillis();
		for (int i = 0; i < entries.size(); i++) {
			TokenBoard.Entry e = entries.get(i);
			int x = px + 8, w = pw - 16, h = 24;
			if (y + h > top && y < bottom) {
				boolean mine = e.name().equalsIgnoreCase(me);
				int place = i + 1;
				int medal = place == 1 ? GOLD : place == 2 ? SILVER : place == 3 ? BRONZE : 0;
				Draw.round(g, x, y, w, h, 4, mine ? Anim.withAlpha(Theme.ACCENT, 0.22f) : Theme.CARD);
				if (medal != 0) Draw.round(g, x, y, 3, h, 1, medal);
				Draw.textCentered(g, font, (medal != 0 ? "§l" : "") + "#" + place, x + 16, y + 8, medal != 0 ? medal : Theme.MUTED);
				Heads.draw(g, e.name(), x + 32, y + 4, 16, 0xFF3F3F46);
				Draw.text(g, font, (mine ? "§l" : "") + e.name(), x + 54, y + 4, Theme.TEXT);
				Draw.text(g, font, e.last() > 0 ? "last " + ago(now - e.last()) : "", x + 54, y + 14, Theme.FAINT);
				String count = "§l×" + e.count();
				Draw.textRight(g, font, count, x + w - 10, y + 8, GOLD);
			}
			y += h + 3;
		}
		contentH = y - start;
		g.disableScissor();
		Draw.alpha = before;
	}

	private static String ago(long ms) {
		long m = ms / 60_000;
		if (m < 60) return Math.max(1, m) + "m ago";
		long h = m / 60;
		return h < 24 ? h + "h ago" : h / 24 + "d ago";
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		scroll -= (float) dy * 22;
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!Draw.inside(event.x(), event.y(), px, py, pw, ph)) {
			onClose();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}
}
