package dev.zenith.staff;

import dev.zenith.core.Chat;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A player's punishment history, as /history answers it, kept out of chat: a header, page tabs (/history name 2,
 * 3…), and the lines, scrolling when long. Used beside the punish menu and in the alt check.
 */
public final class HistoryPanel {
	/** "Page 2/5", "page 2 of 5", "(2/5)": which page this is and how many there are. */
	private static final Pattern PAGES = Pattern.compile("(?i)(?:page\\s*)?\\(?(\\d{1,3})\\s*(?:/|of)\\s*(\\d{1,3})\\)?");
	/** A line that is only paging ("Page 1/3", "« Previous | Next »", "Next: /history name 2"). */
	private static final Pattern PAGE_LINE = Pattern.compile("(?i)^\\W*(?:page\\s*\\d+\\s*(?:/|of)\\s*\\d+|«?\\s*prev(?:ious)?.*|.*next\\s*»?|.*/history\\s+\\S+\\s+\\d+.*)\\W*$");
	private static final int TAB_W = 18, TAB_H = 13, HEAD_H = 50;

	/** Where clicks go, in the owning screen's hit list. */
	public interface Hits {
		void add(int x, int y, int w, int h, Runnable action);
	}

	private final Font font = Minecraft.getInstance().font;
	private final Anim hover;
	private String player;
	private int page = 1, pages;
	private List<String> lines;
	private float scroll;
	private int contentH, x, y, w, h;

	public HistoryPanel(Anim hover) {
		this.hover = hover;
	}

	public String player() {
		return player;
	}

	/** Shows a player's history from page 1, asking the server. */
	public void open(String name) {
		if (!name.equalsIgnoreCase(player)) pages = 0;
		player = name;
		ask(1);
	}

	/** Asks again for the page that's showing (after a punishment, say). */
	public void refresh() {
		if (player != null) ask(page);
	}

	private void ask(int p) {
		page = Math.max(1, p);
		lines = null;
		scroll = 0;
		String asked = player;
		int askedPage = page;
		Reply.ask("history " + player + (page > 1 ? " " + page : ""), player, true, t -> Chat.speaker(t) == null, 5000, got -> {
			if (!asked.equals(player) || askedPage != page) return;
			List<String> rows = ServerLines.rows(got), kept = new ArrayList<>();
			for (String r : rows) {
				String plain = Colours.plain(r).trim();
				Matcher m = PAGES.matcher(plain);
				if (plain.toLowerCase(Locale.ROOT).contains("page") && m.find()) {
					int total = Integer.parseInt(m.group(2));
					if (total >= 1 && total < 1000) pages = Math.max(pages, total);
				}
				if (!PAGE_LINE.matcher(plain).matches()) kept.add(r);
			}
			if (pages > 0 && page > pages) pages = page;
			lines = kept;
		});
	}

	/** Scrolls when the mouse is over the panel; true when it was. */
	public boolean scrolled(double mx, double my, double dy) {
		if (player == null || !Draw.inside(mx, my, x, y, w, h)) return false;
		scroll -= (float) dy * 20;
		return true;
	}

	/** Draws the panel; {@code close} (when not null) adds a × that runs it. */
	public void draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, Hits hits, Runnable close) {
		this.x = x;
		this.y = y;
		this.w = w;
		this.h = h;
		StaffUi.card(g, x, y, w, h, StaffUi.BG, StaffUi.BORDER);
		StaffUi.text(g, font, "§lHistory", x + 8, y + 8, StaffUi.TEXT);
		StaffUi.text(g, font, StaffUi.fit(font, player == null ? "" : player, w - 70), x + 8, y + 19, StaffUi.MUTED);
		int rx = x + w - 52 - (close != null ? 17 : 0);
		float hr = hover.to("hist-refresh", Draw.inside(mx, my, rx, y + 8, 44, 13));
		StaffUi.round(g, rx, y + 8, 44, 13, Anim.lerpColor(StaffUi.FIELD, 0xFF26262C, hr));
		StaffUi.textCentered(g, font, "Refresh", rx + 22, y + 11, StaffUi.SUB);
		hits.add(rx, y + 8, 44, 13, this::refresh);
		if (close != null) {
			int cx = x + w - 21;
			float hc = hover.to("hist-close", Draw.inside(mx, my, cx, y + 8, 13, 13));
			StaffUi.round(g, cx, y + 8, 13, 13, Anim.lerpColor(StaffUi.FIELD, 0xFF26262C, hc));
			StaffUi.textCentered(g, font, "×", cx + 7, y + 10, StaffUi.MUTED);
			hits.add(cx, y + 8, 13, 13, close);
		}
		tabs(g, x + 8, y + 32, w - 16, mx, my, hits);
		Draw.rect(g, x + 1, y + HEAD_H - 2, w - 2, 1, StaffUi.BORDER);
		int top = y + HEAD_H + 3, bottom = y + h - 6;
		if (lines == null) {
			StaffUi.text(g, font, "Asking the server…", x + 8, top + 2, StaffUi.FAINT);
			return;
		}
		if (lines.isEmpty()) {
			StaffUi.text(g, font, page > 1 ? "Nothing on page " + page + "." : "The server sent no history.", x + 8, top + 2, StaffUi.FAINT);
			return;
		}
		List<String> wrapped = new ArrayList<>();
		for (String l : lines) wrapped.addAll(Draw.wrap(font, l, w - 18));
		contentH = wrapped.size() * 10;
		scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - (bottom - top))));
		g.enableScissor(x + 1, top, x + w - 1, bottom);
		int ly = top - Math.round(scroll);
		for (String l : wrapped) {
			if (ly > top - 10 && ly < bottom) StaffUi.text(g, font, colour(l), x + 8, ly, StaffUi.SUB);
			ly += 10;
		}
		g.disableScissor();
		if (contentH > bottom - top) {
			int barH = Math.max(12, (bottom - top) * (bottom - top) / contentH);
			int barY = top + Math.round((bottom - top - barH) * (scroll / (contentH - (bottom - top))));
			Draw.rect(g, x + w - 4, barY, 2, barH, StaffUi.BORDER);
		}
	}

	/**
	 * The page tabs: one per page when the server says how many there are (as many as fit, around the current one),
	 * with ‹ and › either side. When it doesn't say, › asks for the next page until one comes back empty.
	 */
	private void tabs(GuiGraphicsExtractor g, int x, int y, int w, int mx, int my, Hits hits) {
		int known = Math.max(pages, page);
		boolean more = pages == 0 ? lines == null || !lines.isEmpty() : page < pages;
		int fit = Math.max(1, (w - 2 * (TAB_W + 3)) / (TAB_W + 3));
		int last = pages > 0 ? pages : known;
		int from = Math.max(1, Math.min(page - fit / 2, last - fit + 1)), to = Math.min(last, from + fit - 1);
		int tx = x;
		tx = tab(g, tx, y, "‹", false, page > 1, mx, my, hits, () -> ask(page - 1));
		for (int p = from; p <= to; p++) {
			int pp = p;
			tx = tab(g, tx, y, String.valueOf(p), p == page, true, mx, my, hits, () -> ask(pp));
		}
		tab(g, tx, y, "›", false, more, mx, my, hits, () -> ask(page + 1));
		if (pages > 0) {
			String of = "of " + pages;
			StaffUi.text(g, font, of, x + w - StaffUi.width(font, of), y + 3, StaffUi.FAINT);
		}
	}

	private int tab(GuiGraphicsExtractor g, int x, int y, String label, boolean on, boolean enabled, int mx, int my, Hits hits, Runnable action) {
		int tw = Math.max(TAB_W, StaffUi.width(font, label) + 8);
		float h = enabled ? hover.to("hist-tab" + label, Draw.inside(mx, my, x, y, tw, TAB_H)) : 0f;
		StaffUi.round(g, x, y, tw, TAB_H, on ? StaffUi.VIOLET_BG : Anim.lerpColor(StaffUi.FIELD, 0xFF26262C, h));
		StaffUi.outline(g, x, y, tw, TAB_H, on ? StaffUi.VIOLET_EDGE : StaffUi.BORDER);
		StaffUi.textCentered(g, font, label, x + tw / 2, y + 3, on ? StaffUi.VIOLET_TEXT : enabled ? StaffUi.SUB : StaffUi.FAINT);
		if (enabled && !on) hits.add(x, y, tw, TAB_H, action);
		return x + tw + 3;
	}

	/** Bans and mutes stand out in a history: red and amber. */
	private static String colour(String line) {
		String l = line.toLowerCase(Locale.ROOT);
		if (line.contains("§")) return line;
		if (l.contains("ban")) return "§c" + line;
		if (l.contains("mute")) return "§6" + line;
		if (l.contains("kick") || l.contains("warn")) return "§e" + line;
		return line;
	}

	/** Test hook: shows lines without asking the server. */
	public void seed(String name, int page, int pages, List<String> rows) {
		this.player = name;
		this.page = page;
		this.pages = pages;
		this.lines = rows;
	}
}
