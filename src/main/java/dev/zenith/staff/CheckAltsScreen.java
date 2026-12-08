package dev.zenith.staff;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code /checkalts} as a menu: a plain black panel with the scan's numbers, the page and arrows (each page is asked
 * for with /checkalts N, out of chat), and each group of linked accounts as a card, its names coloured by state:
 * green online, grey offline, red banned. Clicking a name picks it: beside the list come punish shortcuts (the punish
 * menu, ban, mute, kick with the same card as the punish menu), teleport, alts, profile, copy, and Exclude, which
 * marks the account as checked so it no longer counts as a possible evader.
 */
public final class CheckAltsScreen extends Screen {
	private record Hit(int x, int y, int w, int h, Runnable action) {
	}

	private static final int BG = 0xF5050506, EDGE = 0xFF1F1F23, SIDE_W = 138;
	/** Pages already read this session, so paging back is instant. */
	private static final Map<Integer, CheckAlts.Page> PAGES = new HashMap<>();
	private static long pagesAt;

	private final Anim hover = new Anim();
	/** The picked account's /history, opened with History: beside the menu when there's room, over the list when not. */
	private final HistoryPanel historyPanel = new HistoryPanel(hover);
	private boolean showHistory;
	private final List<Hit> hits = new ArrayList<>();
	private final PunishCard card;
	private final long openedAt = Util.getMillis();
	private int page, pages;
	private CheckAlts.Page shown;
	private boolean loading, failed, hideExcluded;
	private String picked;
	private CheckAlts.State pickedState;
	private Punish.Action form;
	private float scroll;
	private int px, py, pw, ph, listTop, listBottom, contentH, mx, my;

	/** For the tests: a page as if the server had answered it. */
	public static void seed(CheckAlts.Page p) {
		PAGES.put(p.page(), p);
		pagesAt = Util.getMillis();
	}

	public CheckAltsScreen(int page) {
		super(Component.literal("Alt check"));
		this.page = Math.max(1, page);
		this.card = Punish.card(net.minecraft.client.Minecraft.getInstance().font, hover, (x, y, w, h, a) -> hits.add(new Hit(x, y, w, h, a)));
	}

	@Override
	public void added() {
		super.added();
		// A result older than five minutes is asked for again.
		if (Util.getMillis() - pagesAt > 5 * 60_000L) PAGES.clear();
		load(page, false);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void load(int p, boolean fresh) {
		page = Math.max(1, pages > 0 ? Math.min(p, pages) : p);
		scroll = 0;
		if (!fresh && PAGES.containsKey(page)) {
			shown = PAGES.get(page);
			pages = Math.max(pages, shown.pages());
			return;
		}
		loading = true;
		failed = false;
		int asked = page;
		CheckAlts.ask(asked, result -> {
			loading = false;
			if (result == null) {
				failed = true;
				return;
			}
			PAGES.put(asked, result);
			pagesAt = Util.getMillis();
			if (asked == page) {
				shown = result;
				pages = Math.max(pages, result.pages());
			}
		});
	}

	// ------------------------------------------------------------------ drawing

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
		pw = Math.min(560, width - 20);
		ph = Math.min(340, height - 20);
		int histW = Math.min(240, width - pw - 28);
		boolean beside = showHistory && histW >= 170;
		px = (width - pw - (beside ? histW + 8 : 0)) / 2;
		py = (height - ph) / 2 + Math.round((1 - in) * 6);
		Draw.round(g, px, py, pw, ph, 5, BG);
		Draw.roundOutline(g, px, py, pw, ph, 5, EDGE);
		header(g);
		int sideW = picked != null ? SIDE_W : 0;
		listTop = py + 46;
		listBottom = py + ph - 8;
		int listW = pw - 20 - (sideW > 0 ? sideW + 8 : 0);
		HistoryPanel.Hits add = (hx, hy, hw, hh, r) -> hits.add(new Hit(hx, hy, hw, hh, r));
		Runnable closeHistory = () -> showHistory = false;
		if (showHistory && !beside) historyPanel.draw(g, px + 10, listTop, listW, listBottom - listTop, mx, my, add, closeHistory);
		else list(g, px + 10, listTop, listW, listBottom - listTop);
		if (beside) historyPanel.draw(g, px + pw + 8, py, histW, ph, mx, my, add, closeHistory);
		if (picked != null) side(g, px + pw - 10 - SIDE_W, listTop, SIDE_W, listBottom - listTop);
		if (card.isOpen() && form != null && picked != null)
			card.draw(g, 0, 0, width, height, mx, my, picked, form.fill(picked, card.duration(), card.reason(), card.ip()), this::confirm);
		Draw.alpha = before;
	}

	private void header(GuiGraphicsExtractor g) {
		int x = px + 12, y = py + 10;
		StaffUi.text(g, font, "§lAlt check", x, y, StaffUi.TEXT);
		String stats = shown == null ? (loading ? "Asking the server…" : failed ? "§cThe server didn't answer." : "")
				: shown.scanned() + " scanned · " + shown.online() + " online · " + shown.groups() + " groups";
		StaffUi.text(g, font, stats, x, y + 12, StaffUi.FAINT);
		// The page and its arrows, and refresh.
		int right = px + pw - 12;
		int bw = 16;
		int nx = right - bw;
		button(g, nx, y, bw, "›", "next", pages == 0 || page < pages, () -> load(page + 1, false));
		String label = "Page " + page + (pages > 0 ? " / " + pages : "");
		int lw = font.width(label) + 12;
		int lx = nx - 4 - lw;
		StaffUi.round(g, lx, y, lw, 14, StaffUi.INSET);
		StaffUi.textCentered(g, font, label, lx + lw / 2, y + 3, StaffUi.SUB);
		int bx = lx - 4 - bw;
		button(g, bx, y, bw, "‹", "prev", page > 1, () -> load(page - 1, false));
		int rw = font.width("Refresh") + 12;
		button(g, bx - 6 - rw, y, rw, loading ? "…" : "Refresh", "refresh", !loading, () -> load(page, true));
		// The legend and the excluded filter.
		int ly = y + 26;
		int cx = x;
		for (CheckAlts.State s : CheckAlts.State.values()) {
			Draw.round(g, cx, ly + 2, 5, 5, 2, colour(s));
			String t = s == CheckAlts.State.ONLINE ? "Online" : s == CheckAlts.State.OFFLINE ? "Offline" : "Banned";
			StaffUi.text(g, font, t, cx + 8, ly, StaffUi.MUTED);
			cx += font.width(t) + 18;
		}
		String f = (hideExcluded ? "§a✔ " : "§8□ ") + "§7Hide excluded";
		int fw = font.width(f);
		StaffUi.text(g, font, f, right - fw, ly, StaffUi.MUTED);
		hits.add(new Hit(right - fw - 2, ly - 2, fw + 4, 12, () -> hideExcluded = !hideExcluded));
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, String key, boolean enabled, Runnable action) {
		float h = hover.to(key, enabled && Draw.inside(mx, my, x, y, w, 14));
		StaffUi.button(g, font, x, y, w, label, "", StaffUi.Kind.PLAIN, h, enabled);
		if (enabled) hits.add(new Hit(x, y, w, 14, action));
	}

	static int colour(CheckAlts.State s) {
		return switch (s) {
			case ONLINE -> StaffUi.GREEN;
			case OFFLINE -> StaffUi.GREY;
			case BANNED -> StaffUi.BANNED;
		};
	}

	private void list(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (shown == null) {
			StaffUi.textCentered(g, font, loading ? "Reading /checkalts…" : failed ? "No answer. Try Refresh." : "", x + w / 2, y + h / 2 - 4, StaffUi.FAINT);
			return;
		}
		if (loading) StaffUi.text(g, font, "§8updating…", x + w - 56, y - 10, StaffUi.FAINT);
		scroll = Math.max(0, Math.min(scroll, Math.max(0, contentH - h)));
		g.enableScissor(x - 1, y, x + w + 1, y + h);
		int cy = y - Math.round(scroll);
		int start = cy;
		for (CheckAlts.Group gr : shown.list()) {
			List<CheckAlts.Account> accounts = new ArrayList<>(gr.accounts());
			if (hideExcluded) accounts.removeIf(a -> a.state() != CheckAlts.State.BANNED && CheckAlts.excluded(a.name()));
			if (accounts.isEmpty()) continue;
			int ch = groupHeight(accounts, w);
			if (cy + ch > y && cy < y + h) group(g, gr, accounts, x, cy, w, ch);
			cy += ch + 5;
		}
		contentH = cy - start;
		g.disableScissor();
		if (contentH > h) {
			int barH = Math.max(14, h * h / contentH);
			int barY = y + Math.round((h - barH) * (scroll / (contentH - h)));
			Draw.rect(g, x + w - 2, barY, 2, barH, StaffUi.BORDER);
		}
	}

	private int groupHeight(List<CheckAlts.Account> accounts, int w) {
		int rows = 1, cx = 0;
		for (CheckAlts.Account a : accounts) {
			int pw0 = font.width(a.name()) + 14;
			if (cx > 0 && cx + pw0 > w - 16) {
				rows++;
				cx = 0;
			}
			cx += pw0 + 4;
		}
		return 22 + rows * 16;
	}

	private void group(GuiGraphicsExtractor g, CheckAlts.Group gr, List<CheckAlts.Account> accounts, int x, int y, int w, int h) {
		Draw.round(g, x, y, w, h, 4, 0xFF0C0C0E);
		Draw.roundOutline(g, x, y, w, h, 4, StaffUi.BORDER_SOFT);
		int tx = x + 8;
		if (gr.bannedAccount()) tx = tag(g, tx, y + 5, "Banned account", 0xFF2A1012, StaffUi.RED_TEXT);
		if (gr.bannedIp()) tx = tag(g, tx, y + 5, "Banned IP", 0xFF2A2010, 0xFFFCD34D);
		if (!gr.bannedAccount() && !gr.bannedIp()) tag(g, tx, y + 5, gr.why(), StaffUi.FIELD, StaffUi.MUTED);
		int cx = x + 8, cy = y + 20;
		for (CheckAlts.Account a : accounts) {
			int pwid = font.width(a.name()) + 14;
			if (cx > x + 8 && cx + pwid > x + w - 8) {
				cx = x + 8;
				cy += 16;
			}
			boolean ex = a.state() != CheckAlts.State.BANNED && CheckAlts.excluded(a.name());
			boolean sel = a.name().equalsIgnoreCase(picked);
			boolean over = !card.isOpen() && Draw.inside(mx, my, cx, cy, pwid, 13) && my >= listTop && my < listBottom;
			float hv = hover.to("n" + a.name(), over);
			Draw.round(g, cx, cy, pwid, 13, 3, Anim.lerpColor(StaffUi.FIELD, 0xFF232328, hv));
			if (sel) Draw.roundOutline(g, cx, cy, pwid, 13, 3, Theme.ACCENT);
			Draw.round(g, cx + 4, cy + 4, 4, 4, 2, colour(a.state()));
			int tc = ex ? StaffUi.FAINT : colour(a.state());
			StaffUi.text(g, font, (ex ? "§m" : "") + a.name(), cx + 10, cy + 3, tc);
			if (over) hits.add(new Hit(cx, cy, pwid, 13, () -> pick(a)));
			cx += pwid + 4;
		}
	}

	private int tag(GuiGraphicsExtractor g, int x, int y, String text, int fill, int colour) {
		int w = font.width(text) + 10;
		Draw.round(g, x, y, w, 11, 3, fill);
		StaffUi.text(g, font, text, x + 5, y + 2, colour);
		return x + w + 4;
	}

	private void pick(CheckAlts.Account a) {
		if (a.name().equalsIgnoreCase(picked)) {
			picked = null;
			return;
		}
		picked = a.name();
		pickedState = a.state();
	}

	/** The picked account: its head, state and the shortcuts. */
	private void side(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Draw.round(g, x, y, w, h, 4, 0xFF0C0C0E);
		Draw.roundOutline(g, x, y, w, h, 4, StaffUi.BORDER_SOFT);
		Heads.draw(g, picked, x + 8, y + 8, 16, 0xFF3F3F46);
		StaffUi.text(g, font, "§l" + StaffUi.fit(font, picked, w - 36), x + 30, y + 8, StaffUi.TEXT);
		String st = pickedState == CheckAlts.State.ONLINE ? "§aOnline" : pickedState == CheckAlts.State.BANNED ? "§cBanned" : "§7Offline";
		boolean ex = CheckAlts.excluded(picked);
		StaffUi.text(g, font, st + (ex ? " §8· excluded" : ""), x + 30, y + 18, StaffUi.MUTED);
		int by = y + 32, bx = x + 6, bw = w - 12, half = (bw - 4) / 2;
		by = action(g, bx, by, bw, "Punish menu", StaffUi.Kind.ACCENT, () -> {
			if (minecraft != null) minecraft.setScreen(new PunishScreen(picked, this));
		});
		action(g, bx, by, half, "Ban", StaffUi.Kind.DANGER, () -> open(Punish.Action.BAN));
		by = action(g, bx + half + 4, by, half, "Mute", StaffUi.Kind.DANGER_OUTLINE, () -> open(Punish.Action.MUTE));
		action(g, bx, by, half, "Kick", StaffUi.Kind.DANGER_OUTLINE, () -> open(Punish.Action.KICK));
		by = action(g, bx + half + 4, by, half, "Warn", StaffUi.Kind.DANGER_OUTLINE, () -> open(Punish.Action.WARN));
		by += 4;
		action(g, bx, by, half, "Teleport", StaffUi.Kind.PLAIN, () -> run(Punish.Action.TP_TO));
		by = action(g, bx + half + 4, by, half, "Alts", StaffUi.Kind.PLAIN, () -> run(Punish.Action.ALTS));
		action(g, bx, by, half, "History", showHistory && picked.equalsIgnoreCase(historyPanel.player()) ? StaffUi.Kind.ACCENT : StaffUi.Kind.PLAIN, () -> {
			if (showHistory && picked.equalsIgnoreCase(historyPanel.player())) showHistory = false;
			else {
				historyPanel.open(picked);
				showHistory = true;
			}
		});
		by = action(g, bx + half + 4, by, half, "Profile", StaffUi.Kind.PLAIN, () -> dev.zenith.profile.ProfileViewer.show(picked));
		action(g, bx, by, half, "Copy", StaffUi.Kind.PLAIN, () -> {
			if (minecraft != null) minecraft.keyboardHandler.setClipboard(picked);
			Outcome.done("Copied name", picked);
		});
		by = action(g, bx + half + 4, by, half, WatchList.watched(picked) ? "Unwatch" : "Watch", StaffUi.Kind.PLAIN, () -> WatchList.toggle(picked));
		by += 4;
		by = action(g, bx, by, bw, ex ? "Include again" : "Exclude", StaffUi.Kind.DASHED, () -> CheckAlts.toggleExcluded(picked));
		StaffUi.text(g, font, "§8Excluded: checked, not", bx, by + 2, StaffUi.FAINT);
		StaffUi.text(g, font, "§8an evader.", bx, by + 12, StaffUi.FAINT);
		Outcome.Shown o = Outcome.shown();
		if (o != null) {
			String text = o.waiting() ? "§7" + o.label() + "…" : o.lines().isEmpty() ? "§f" + o.label() : "§f" + o.lines().getFirst();
			List<String> lines = Draw.wrap(font, text, w - 12);
			int oy = y + h - 6 - lines.size() * 10;
			for (String l : lines) {
				StaffUi.text(g, font, l, bx, oy, o.color());
				oy += 10;
			}
		}
	}

	private int action(GuiGraphicsExtractor g, int x, int y, int w, String label, StaffUi.Kind kind, Runnable run) {
		float h = hover.to("act" + label + x, !card.isOpen() && Draw.inside(mx, my, x, y, w, StaffUi.BTN_H));
		StaffUi.button(g, font, x, y, w, label, "", kind, h, true);
		hits.add(new Hit(x, y, w, StaffUi.BTN_H, run));
		return y + StaffUi.BTN_H + 3;
	}

	private void open(Punish.Action a) {
		form = a;
		card.open(a.label, a.duration, a.reason, a.kind(), "Linked accounts: " + linkedTo(picked), a == Punish.Action.BAN || a == Punish.Action.MUTE, false);
	}

	/** The rest of the picked account's group, for the card's subtitle. */
	private String linkedTo(String name) {
		if (shown == null) return "";
		for (CheckAlts.Group gr : shown.list())
			for (CheckAlts.Account a : gr.accounts())
				if (a.name().equalsIgnoreCase(name)) return String.join(", ", gr.accounts().stream().map(CheckAlts.Account::name).filter(n -> !n.equalsIgnoreCase(name)).toList());
		return "";
	}

	private void run(Punish.Action a) {
		Punish.run(a.label, a.fill(picked, "", "", false), picked);
	}

	private void confirm() {
		if (form == null || !card.ready() || picked == null) return;
		Punish.run(form.label, card.command(form.fill(picked, card.duration(), card.reason(), card.ip())), picked);
		form = null;
		card.close();
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (card.isOpen() && card.mousePressed(0, 0, width, height, event.x(), event.y())) return true;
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
	public boolean mouseReleased(MouseButtonEvent event) {
		card.mouseReleased();
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (showHistory && historyPanel.scrolled(x, y, dy)) return true;
		scroll -= (float) dy * 22;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (card.isOpen()) {
			if (event.isPaste()) card.paste(minecraft.keyboardHandler.getClipboard());
			else card.keyPressed(event.key(), this::confirm);
			return true;
		}
		int k = event.key();
		if (k == GLFW.GLFW_KEY_RIGHT && (pages == 0 || page < pages)) {
			load(page + 1, false);
			return true;
		}
		if (k == GLFW.GLFW_KEY_LEFT && page > 1) {
			load(page - 1, false);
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
