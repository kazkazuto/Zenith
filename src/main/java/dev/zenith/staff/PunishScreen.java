package dev.zenith.staff;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.feature.Heads;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The punish menu, {@code /punish <player>}: the player's head and name, their actions grouped (punish, teleport,
 * server, check, more), and beside it their punishment history, asked for with /history as the menu opens and kept
 * there until it closes. Ban, mute, kick and warn open a card: a rule from the ladder (which fills the reason and
 * offers the time for a 1st, 2nd, 3rd offence), the time and reason, the exact command it will send, and confirm;
 * a ban is held to confirm. What the server answered shows at the bottom.
 */
public final class PunishScreen extends Screen {
	private record Hit(int x, int y, int w, int h, Runnable action) {
	}

	private static final int MAIN_W = 214, HIST_W = 210, GAP = 8, HEAD_H = 34, BTN = 16;

	private final String player;
	private final Anim hover = new Anim();
	private final List<Hit> hits = new ArrayList<>();
	private final PunishCard card;
	private final long openedAt = Util.getMillis();
	private Punish.Action form;
	private int mx, my, mainX, mainY, mainH;
	/** The /history answer: null while it's asked for, then its lines (empty when it said nothing). */
	private List<String> history;
	private long historyAt, historyAgainAt;
	private float histScroll;
	private int histContentH, histX, histY, histH;

	private final Screen parent;

	public PunishScreen(String player) {
		this(player, null);
	}

	public PunishScreen(String player, Screen parent) {
		super(Component.literal("Punish " + player));
		this.player = player;
		this.parent = parent;
		this.card = Punish.card(net.minecraft.client.Minecraft.getInstance().font, hover, (x, y, w, h, a) -> hits.add(new Hit(x, y, w, h, a)));
	}

	@Override
	public void added() {
		super.added();
		if (Config.get().staffHistoryPopup) askHistory();
	}

	@Override
	public void onClose() {
		if (minecraft != null) minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Asks the server for the player's history, kept out of chat; every non-chat line of the answer is kept. */
	private void askHistory() {
		history = null;
		historyAt = Util.getMillis();
		histScroll = 0;
		Reply.ask("history " + player, player, true, t -> Chat.speaker(t) == null, 5000, lines -> history = ServerLines.rows(lines));
	}


	// ------------------------------------------------------------------ drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		Theme.refresh();
		hover.frame();
		hits.clear();
		if (historyAgainAt > 0 && Util.getMillis() >= historyAgainAt && !Reply.busy()) {
			historyAgainAt = 0;
			askHistory();
		}
		mx = mouseX;
		my = mouseY;
		float in = StaffUi.since(openedAt, 200);
		float before = Draw.alpha;
		Draw.alpha = in;
		boolean hist = Config.get().staffHistoryPopup;
		// The pair (history, then the menu) centred; the history never covers the menu.
		int total = hist ? HIST_W + GAP + MAIN_W : MAIN_W;
		if (hist && total > width - 16) total = MAIN_W; // too narrow: the history goes below instead
		boolean side = hist && total > MAIN_W;
		mainX = (width - total) / 2 + (side ? HIST_W + GAP : 0);
		mainH = mainHeight();
		mainY = Math.max(8, (height - mainH) / 2) + Math.round((1 - in) * 8);
		drawMain(g);
		if (hist) {
			if (side) history(g, mainX - GAP - HIST_W, mainY, HIST_W, mainH);
			else {
				int hy = mainY + mainH + GAP;
				if (hy + 60 < height) history(g, mainX, hy, MAIN_W, Math.min(160, height - hy - 8));
			}
		}
		// The card goes over the menu alone.
		if (card.isOpen() && form != null) {
			card.draw(g, mainX, mainY, MAIN_W, mainH, mx, my, player, form.fill(player, card.duration(), card.reason(), card.ip()), this::confirm);
		}
		Draw.alpha = before;
	}

	private int mainHeight() {
		int h = HEAD_H + 6;
		for (Punish.Group gr : Punish.Group.values()) {
			int n = actions(gr).size();
			h += 12 + rows(n, gr) * (BTN + 3) + 4;
		}
		return h + 26;
	}

	private static int perRow(Punish.Group gr) {
		return gr == Punish.Group.PUNISH ? 2 : gr == Punish.Group.MORE ? 3 : 2;
	}

	private static int rows(int n, Punish.Group gr) {
		return (n + perRow(gr) - 1) / perRow(gr);
	}

	private static List<Punish.Action> actions(Punish.Group gr) {
		List<Punish.Action> out = new ArrayList<>();
		for (Punish.Action a : Punish.Action.values()) if (a.group == gr) out.add(a);
		return out;
	}

	private void drawMain(GuiGraphicsExtractor g) {
		int x = mainX, y = mainY, w = MAIN_W;
		StaffUi.card(g, x, y, w, mainH, Theme.PANEL | 0xF0000000, Anim.withAlpha(Theme.accent(x, y), 0.45f));
		// Header: head, name, whether they're on your server, and close.
		Heads.draw(g, player, x + 9, y + 8, 18, 0xFF3F3F46);
		boolean here = online();
		StaffUi.text(g, font, "§l" + player, x + 33, y + 8, StaffUi.TEXT);
		StaffUi.text(g, font, here ? "§aOn your server" : "§7Not on your server", x + 33, y + 19, StaffUi.MUTED);
		if (WatchList.watched(player)) StaffUi.text(g, font, "§c⚠ watched", x + w - 72, y + 19, StaffUi.RED_TEXT);
		int cx = x + w - 20;
		float hc = hover.to("close", Draw.inside(mx, my, cx, y + 7, 13, 13));
		StaffUi.round(g, cx, y + 7, 13, 13, Anim.lerpColor(StaffUi.CARD, StaffUi.FIELD, hc));
		StaffUi.textCentered(g, font, "×", cx + 7, y + 9, StaffUi.MUTED);
		hits.add(new Hit(cx, y + 7, 13, 13, this::onClose));
		Draw.rect(g, x + 1, y + HEAD_H, w - 2, 1, StaffUi.BORDER);

		int by = y + HEAD_H + 6, bx = x + 9, bw = w - 18;
		for (Punish.Group gr : Punish.Group.values()) {
			StaffUi.text(g, font, gr.title, bx, by, StaffUi.FAINT);
			by += 12;
			List<Punish.Action> row = actions(gr);
			int per = perRow(gr), gap = 4;
			for (int i = 0; i < row.size(); i++) {
				Punish.Action a = row.get(i);
				int line = i / per, col = i % per, onLine = Math.min(per, row.size() - line * per);
				int cw = (bw - gap * (onLine - 1)) / onLine;
				int ax = bx + col * (cw + gap), ay = by + line * (BTN + 3);
				float h = hover.to("a" + a.name(), !card.isOpen() && Draw.inside(mx, my, ax, ay, cw, BTN));
				String label = a == Punish.Action.WATCH && WatchList.watched(player) ? "Unwatch" : a.label;
				int base = a.punish() ? 0x2AFF6B6B : StaffUi.FIELD, hot = a.punish() ? 0xCCE05555 : Anim.withAlpha(Theme.accent(ax, ay), 0.55f);
				StaffUi.round(g, ax, ay, cw, BTN, Anim.lerpColor(base, hot, h));
				StaffUi.textCentered(g, font, label, ax + cw / 2, ay + 4, a.punish() ? Anim.lerpColor(0xFFFF9C9C, StaffUi.TEXT, h) : StaffUi.TEXT);
				hits.add(new Hit(ax, ay, cw, BTN, () -> pick(a)));
			}
			by += rows(row.size(), gr) * (BTN + 3) + 4;
		}
		outcome(g, x + 9, y + mainH - 22, w - 18);
	}

	/** The last action's outcome: what was sent, then the server's answer (green) or a failure (red). */
	private void outcome(GuiGraphicsExtractor g, int x, int y, int w) {
		Outcome.Shown s = Outcome.shown();
		if (s == null) {
			StaffUi.text(g, font, "§8Esc closes · the server's answer shows here", x, y + 4, StaffUi.FAINT);
			return;
		}
		StaffUi.round(g, x, y, w, 16, StaffUi.INSET);
		Draw.rect(g, x, y + 2, 2, 12, s.color());
		String text = s.waiting() ? "§7" + s.label() + ": §8waiting…" : s.lines().isEmpty() ? "§f" + s.label() + " §7" + s.detail() : "§7" + s.label() + ": §f" + s.lines().getFirst();
		StaffUi.text(g, font, StaffUi.fit(font, text, w - 10), x + 6, y + 4, StaffUi.TEXT);
	}

	/** The history beside the menu: a header, then each line of /history, scrolling when long. */
	private void history(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		histX = x;
		histY = y;
		histH = h;
		StaffUi.card(g, x, y, w, h, StaffUi.BG, StaffUi.BORDER);
		StaffUi.text(g, font, "§lHistory", x + 8, y + 8, StaffUi.TEXT);
		StaffUi.text(g, font, player, x + 8, y + 19, StaffUi.MUTED);
		int rx = x + w - 52;
		float hr = hover.to("hist-refresh", Draw.inside(mx, my, rx, y + 8, 44, 13));
		StaffUi.round(g, rx, y + 8, 44, 13, Anim.lerpColor(StaffUi.FIELD, 0xFF26262C, hr));
		StaffUi.textCentered(g, font, "Refresh", rx + 22, y + 11, StaffUi.SUB);
		hits.add(new Hit(rx, y + 8, 44, 13, this::askHistory));
		Draw.rect(g, x + 1, y + 32, w - 2, 1, StaffUi.BORDER);
		int top = y + 37, bottom = y + h - 6;
		if (history == null) {
			StaffUi.text(g, font, "Asking the server…", x + 8, top + 2, StaffUi.FAINT);
			return;
		}
		if (history.isEmpty()) {
			StaffUi.text(g, font, "The server sent no history.", x + 8, top + 2, StaffUi.FAINT);
			return;
		}
		List<String> wrapped = new ArrayList<>();
		for (String l : history) wrapped.addAll(Draw.wrap(font, l, w - 18));
		histContentH = wrapped.size() * 10;
		histScroll = Math.max(0, Math.min(histScroll, Math.max(0, histContentH - (bottom - top))));
		g.enableScissor(x + 1, top, x + w - 1, bottom);
		int ly = top - Math.round(histScroll);
		for (String l : wrapped) {
			if (ly > top - 10 && ly < bottom) StaffUi.text(g, font, colour(l), x + 8, ly, StaffUi.SUB);
			ly += 10;
		}
		g.disableScissor();
		if (histContentH > bottom - top) {
			int barH = Math.max(12, (bottom - top) * (bottom - top) / histContentH);
			int barY = top + Math.round((bottom - top - barH) * (histScroll / (histContentH - (bottom - top))));
			Draw.rect(g, x + w - 4, barY, 2, barH, StaffUi.BORDER);
		}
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

	private boolean online() {
		var c = minecraft == null ? null : minecraft.getConnection();
		if (c == null) return false;
		for (var p : c.getOnlinePlayers()) if (p.getProfile().name().equalsIgnoreCase(player)) return true;
		return false;
	}

	// ------------------------------------------------------------------ actions

	private void pick(Punish.Action a) {
		switch (a) {
			case WATCH -> WatchList.toggle(player);
			case PROFILE -> dev.zenith.profile.ProfileViewer.show(player);
			case COPY -> {
				if (minecraft != null) minecraft.keyboardHandler.setClipboard(player);
				Outcome.done("Copied name", player);
			}
			case HISTORY -> {
				if (Config.get().staffHistoryPopup) askHistory();
				else Punish.run(a.label, a.fill(player, "", "", false), player);
			}
			default -> {
				if (!a.duration && !a.reason) {
					Punish.run(a.label, a.fill(player, "", "", false), player);
					return;
				}
				form = a;
				card.open(a.label, a.duration, a.reason, a.kind(), "", a == Punish.Action.BAN || a == Punish.Action.MUTE, false);
			}
		}
	}

	private void confirm() {
		if (form == null || !card.ready()) return;
		Punish.run(form.label, form.fill(player, card.duration(), card.reason(), card.ip()), player);
		form = null;
		card.close();
		// What was given shows in the history a moment later.
		if (Config.get().staffHistoryPopup) historyAgainAt = Util.getMillis() + 1500;
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (card.isOpen() && card.mousePressed(mainX, mainY, MAIN_W, mainH, event.x(), event.y())) return true;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) {
				h.action.run();
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		card.mouseReleased();
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (Draw.inside(x, y, histX, histY, HIST_W, histH)) histScroll -= (float) dy * 20;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (card.isOpen()) {
			card.keyPressed(event.key(), this::confirm);
			return true;
		}
		if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (!card.isOpen()) return false;
		String typed = event.codepointAsString();
		if (typed.codePointAt(0) >= 32) card.charTyped(typed);
		return true;
	}
}
