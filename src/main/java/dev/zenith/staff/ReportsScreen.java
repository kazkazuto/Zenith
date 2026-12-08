package dev.zenith.staff;

import dev.zenith.feature.Heads;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/** The report inbox ({@code /reports}): each open report with who, by whom, why and when, and punish, teleport and done. */
public final class ReportsScreen extends Screen {
	private record Hit(int x, int y, int w, int h, Runnable action) {
	}

	private final Anim hover = new Anim();
	private final List<Hit> hits = new ArrayList<>();
	private final long openedAt = Util.getMillis();
	private float scroll;
	private int px, py, pw, ph, mx, my, contentH;

	public ReportsScreen() {
		super(Component.literal("Reports"));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		Theme.refresh();
		hover.frame();
		hits.clear();
		mx = mouseX;
		my = mouseY;
		float in = StaffUi.since(openedAt, 180);
		float before = Draw.alpha;
		Draw.alpha = in;
		pw = Math.min(360, width - 20);
		ph = Math.min(300, height - 20);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		Draw.round(g, px, py, pw, ph, 5, 0xF5050506);
		Draw.roundOutline(g, px, py, pw, ph, 5, 0xFF1F1F23);
		List<Reports.Report> open = Reports.open();
		StaffUi.text(g, font, "§lReport inbox", px + 12, py + 10, StaffUi.TEXT);
		StaffUi.text(g, font, open.isEmpty() ? "Nothing open." : open.size() + " open", px + 12, py + 22, StaffUi.FAINT);
		if (!open.isEmpty()) {
			int cw = font.width("Close all") + 12;
			float h = hover.to("clear", Draw.inside(mx, my, px + pw - 12 - cw, py + 10, cw, 14));
			StaffUi.button(g, font, px + pw - 12 - cw, py + 10, cw, "Close all", "", StaffUi.Kind.DASHED, h, true);
			hits.add(new Hit(px + pw - 12 - cw, py + 10, cw, 14, Reports::clear));
		}
		int top = py + 38, bottom = py + ph - 8;
		scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - (bottom - top))));
		g.enableScissor(px, top, px + pw, bottom);
		int y = top - Math.round(scroll), start = y;
		long now = System.currentTimeMillis();
		for (Reports.Report r : open) {
			int h = r.reason().isEmpty() ? 40 : 50;
			int x = px + 10, w = pw - 20;
			if (y + h > top && y < bottom) {
				Draw.round(g, x, y, w, h, 4, 0xFF0C0C0E);
				Draw.roundOutline(g, x, y, w, h, 4, StaffUi.BORDER_SOFT);
				Heads.draw(g, r.target(), x + 7, y + 7, 14, 0xFF3F3F46);
				StaffUi.text(g, font, "§l" + r.target() + " §r§7by " + r.reporter(), x + 26, y + 7, StaffUi.TEXT);
				StaffUi.text(g, font, "#" + r.id() + " · " + ago(now - r.at()), x + w - 8 - font.width("#" + r.id() + " · " + ago(now - r.at())), y + 7, StaffUi.FAINT);
				if (!r.reason().isEmpty()) StaffUi.text(g, font, StaffUi.fit(font, r.reason(), w - 34), x + 26, y + 18, StaffUi.SUB);
				int by = y + h - 18, bx = x + 26;
				bx = small(g, bx, by, "Punish", StaffUi.Kind.DANGER_OUTLINE, () -> {
					if (minecraft != null) minecraft.setScreen(new PunishScreen(r.target(), this));
				}, top, bottom);
				bx = small(g, bx, by, "Teleport", StaffUi.Kind.PLAIN, () -> Punish.run("Teleport", "tp " + r.target(), r.target()), top, bottom);
				small(g, bx, by, "Done", StaffUi.Kind.ACCENT, () -> Reports.done(r.id()), top, bottom);
			}
			y += h + 5;
		}
		contentH = y - start;
		g.disableScissor();
		Draw.alpha = before;
	}

	private int small(GuiGraphicsExtractor g, int x, int y, String label, StaffUi.Kind kind, Runnable run, int top, int bottom) {
		int w = font.width(label) + 14;
		boolean visible = y >= top && y + StaffUi.BTN_H <= bottom;
		float h = hover.to(label + y, visible && Draw.inside(mx, my, x, y, w, StaffUi.BTN_H));
		StaffUi.button(g, font, x, y, w, label, "", kind, h, true);
		if (visible) hits.add(new Hit(x, y, w, StaffUi.BTN_H, run));
		return x + w + 4;
	}

	static String ago(long ms) {
		long m = ms / 60_000;
		if (m < 1) return "just now";
		if (m < 60) return m + "m ago";
		long h = m / 60;
		return h < 24 ? h + "h ago" : h / 24 + "d ago";
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) {
				h.action.run();
				return true;
			}
		}
		if (!Draw.inside(event.x(), event.y(), px, py, pw, ph)) {
			onClose();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		scroll -= (float) dy * 22;
		return true;
	}
}
