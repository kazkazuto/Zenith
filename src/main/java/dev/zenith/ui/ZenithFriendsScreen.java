package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.feature.Heads;
import dev.zenith.feature.ZenithFriends;
import dev.zenith.feature.ZenithFriends.Msg;
import dev.zenith.feature.ZenithFriends.Person;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Zenith friends: your Zenith friends down the left, the chat with the picked one on the right, and a place to add people. */
public final class ZenithFriendsScreen extends Screen {
	private record Hit(int x, int y, int w, int h, Consumer<Integer> action) {
	}

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
	private static String selected = "";

	private final List<Hit> hits = new ArrayList<>();
	private int px, py, pw, ph, mouseX, mouseY;
	private String addText = "", chatText = "", note = "";
	private boolean addFocused, chatFocused = true;
	private float listScroll, chatScroll = 1e9f;
	private int listContent, chatContent, listTop, listBottom, chatTop, chatBottom;
	private boolean confirmRemove;
	private int lastCount = -1;

	public ZenithFriendsScreen() {
		super(Component.literal("Zenith friends"));
	}

	public static void open() {
		net.minecraft.client.Minecraft.getInstance().setScreen(new ZenithFriendsScreen());
	}

	/** Opens the friends screen on one friend's chat (from a message toast). */
	public static void openChat(String uuid) {
		selected = uuid;
		open();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void added() {
		super.added();
		ZenithFriends.refresh();
	}

	@Override
	public void removed() {
		ZenithFriends.viewing(false, "");
		super.removed();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
	}

	private int accent(int x, int y) {
		return FriendsScreen.accent(x, y);
	}

	// ------------------------------------------------------------------ drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		Theme.refresh();
		hits.clear();
		mouseX = mx;
		mouseY = my;
		pw = Math.min(560, width - 20);
		ph = Math.min(300, height - 40);
		px = (width - pw) / 2;
		py = (height - ph) / 2 + 8;
		Draw.rect(g, 0, 0, width, height, 0x66000000);
		Draw.round(g, px, py, pw, ph, 8, FriendsScreen.panelColor());
		if (Config.get().themeDecorations) {
			var scene = FriendsScreen.sceneFor(Config.get().friendsTheme);
			ThemeFx.videoActive = false;
			ThemeFx.backdrop(g, px, py, pw, ph, scene);
			ThemeFx.foreground(g, px, py, pw, ph, scene);
		}
		Draw.roundOutline(g, px, py, pw, ph, 8, Anim.withAlpha(accent(px, py), 0.45f));
		tabs(g, font, px, py - 17, mx, my, hits, true);
		if (!ZenithFriends.enabled()) {
			intro(g);
			return;
		}
		ZenithFriends.viewing(true, selected);
		int leftW = Math.min(190, pw / 3);
		left(g, px + 8, py + 8, leftW - 8, ph - 16);
		Draw.rect(g, px + leftW + 2, py + 10, 1, ph - 20, 0x22FFFFFF);
		right(g, px + leftW + 10, py + 8, pw - leftW - 18, ph - 16);
	}

	/** The two tabs above a friends panel: the server's friend list and Zenith friends. */
	private void tabs(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, int x, int y, int mx, int my, List<Hit> list, boolean active) {
		int unread = ZenithFriends.unreadTotal() + ZenithFriends.incoming().size();
		String a = "Server friends", b = "Zenith friends" + (unread > 0 ? " (" + unread + ")" : "");
		int aw = f.width(a) + 16, bw = f.width(b) + 16;
		Draw.round(g, x, y, aw, 15, 7, Draw.inside(mx, my, x, y, aw, 15) ? dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.07f) : FriendsScreen.cardColor());
		Draw.text(g, f, a, x + 8, y + 4, Theme.MUTED);
		list.add(new Hit(x, y, aw, 15, k -> dev.zenith.ui.FriendsScreen.open(Config.get().friendsStyle)));
		int bx = x + aw + 4;
		Draw.round(g, bx, y, bw, 15, 7, accent(bx, y));
		Draw.text(g, f, b, bx + 8, y + 4, 0xFF111111);
	}

	private void intro(GuiGraphicsExtractor g) {
		int cx = px + pw / 2, y = py + 30;
		Draw.textCentered(g, font, "Zenith friends", cx, y, Theme.TEXT);
		String[] lines = {
				"Add other Zenith users and chat with them privately.",
				"Messages go through the Zenith server, never the Minecraft server, so staff and",
				"other players can't see them in chat or logs.",
				"Turning this on shares your Minecraft name and when you're online with the",
				"Zenith server. Nothing is sent until you do."};
		y += 18;
		for (String l : lines) {
			Draw.textCentered(g, font, l, cx, y, Theme.MUTED);
			y += 12;
		}
		int bw = font.width("Turn on Zenith friends") + 24, bx = cx - bw / 2, by = y + 14;
		boolean over = Draw.inside(mouseX, mouseY, bx, by, bw, 20);
		Draw.round(g, bx, by, bw, 20, 6, over ? accent(bx, by) : Anim.withAlpha(accent(bx, by), 0.85f));
		Draw.textCentered(g, font, "Turn on Zenith friends", cx, by + 6, 0xFF111111);
		hits.add(new Hit(bx, by, bw, 20, k -> ZenithFriends.enable()));
	}

	private void left(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Draw.text(g, font, "Zenith friends", x + 2, y + 2, Theme.TEXT);
		String s = ZenithFriends.connected() ? ZenithFriends.friends().stream().filter(Person::online).count() + " online" : "…";
		Draw.textRight(g, font, s, x + w, y + 3, Theme.FAINT);
		// the add box at the bottom
		int addY = y + h - 16;
		field(g, x, addY, w - 36, addText, "Add by Minecraft name", addFocused);
		boolean ov = Draw.inside(mouseX, mouseY, x + w - 32, addY, 32, 14);
		Draw.round(g, x + w - 32, addY, 32, 14, 6, ov ? accent(x, addY) : Anim.withAlpha(accent(x, addY), 0.8f));
		Draw.textCentered(g, font, "Add", x + w - 16, addY + 3, 0xFF111111);
		hits.add(new Hit(x, addY, w - 36, 14, k -> {
			addFocused = true;
			chatFocused = false;
		}));
		hits.add(new Hit(x + w - 32, addY, 32, 14, k -> addFriend()));
		if (!note.isEmpty()) Draw.text(g, font, Draw.fit(font, note, w), x + 2, addY - 11, Theme.MUTED);

		listTop = y + 16;
		listBottom = addY - (note.isEmpty() ? 4 : 13);
		listScroll = Math.clamp(listScroll, 0, Math.max(0, listContent - (listBottom - listTop)));
		g.enableScissor(x, listTop, x + w, listBottom);
		int ry = listTop - Math.round(listScroll);
		int start = ry;
		if (!ZenithFriends.connected() && !ZenithFriends.status().isEmpty()) {
			for (String l : Draw.wrap(font, ZenithFriends.status(), w - 4)) {
				Draw.text(g, font, l, x + 2, ry, Theme.BAD);
				ry += 10;
			}
			ry += 4;
		}
		for (Person p : ZenithFriends.incoming()) {
			Draw.round(g, x, ry, w, 30, 5, FriendsScreen.cardColor());
			Heads.draw(g, p.name(), x + 4, ry + 4, 14, FriendsScreen.cardColor());
			Draw.text(g, font, Draw.fit(font, p.name(), w - 26), x + 22, ry + 4, Theme.TEXT);
			Draw.text(g, font, "wants to be friends", x + 22, ry + 15, Theme.FAINT);
			button(g, x + w - 70, ry + 16, 32, "Yes", true, () -> ZenithFriends.respond(p.uuid(), true));
			button(g, x + w - 34, ry + 16, 32, "No", false, () -> ZenithFriends.respond(p.uuid(), false));
			ry += 34;
		}
		for (Person p : ZenithFriends.friends()) {
			boolean sel = p.uuid().equals(selected), over = Draw.inside(mouseX, mouseY, x, ry, w, 22) && mouseY >= listTop && mouseY < listBottom;
			Draw.round(g, x, ry, w, 22, 5, sel ? dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.12f) : over ? dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.07f) : FriendsScreen.cardColor());
			if (sel) Draw.roundOutline(g, x, ry, w, 22, 5, accent(x, ry));
			Heads.draw(g, p.name(), x + 4, ry + 4, 14, FriendsScreen.cardColor());
			Draw.text(g, font, Draw.fit(font, p.name(), w - 50), x + 22, ry + 7, p.online() ? Theme.TEXT : Theme.MUTED);
			Draw.circle(g, x + w - 9, ry + 11, 3, p.online() ? Theme.GOOD : 0xFF555566);
			int un = ZenithFriends.unread(p.uuid());
			if (un > 0 && !p.uuid().equals(selected)) {
				String n = un > 9 ? "9+" : String.valueOf(un);
				int bw = font.width(n) + 8;
				Draw.round(g, x + w - 18 - bw, ry + 5, bw, 12, 6, accent(x, ry));
				Draw.text(g, font, n, x + w - 14 - bw, ry + 7, 0xFF111111);
			}
			final String id = p.uuid();
			hits.add(new Hit(x, ry, w, 22, k -> {
				if (mouseY < listTop || mouseY >= listBottom) return;
				selected = id;
				confirmRemove = false;
				chatFocused = true;
				addFocused = false;
				chatScroll = 1e9f;
				ZenithFriends.loadHistory(id);
				ZenithFriends.markRead(id);
			}));
			ry += 25;
		}
		if (!ZenithFriends.outgoing().isEmpty()) {
			Draw.text(g, font, "Waiting for a reply", x + 2, ry + 2, Theme.FAINT);
			ry += 14;
			for (Person p : ZenithFriends.outgoing()) {
				Draw.text(g, font, Draw.fit(font, p.name(), w - 10), x + 6, ry, Theme.FAINT);
				ry += 11;
			}
		}
		if (ZenithFriends.friends().isEmpty() && ZenithFriends.incoming().isEmpty() && ZenithFriends.connected()) {
			Draw.text(g, font, "No Zenith friends yet.", x + 2, ry + 4, Theme.MUTED);
			Draw.text(g, font, "Add one by name below.", x + 2, ry + 15, Theme.FAINT);
			ry += 28;
		}
		listContent = ry - start;
		g.disableScissor();
	}

	private void right(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Person who = null;
		for (Person p : ZenithFriends.friends()) if (p.uuid().equals(selected)) who = p;
		if (who == null) {
			Draw.textCentered(g, font, "Pick a friend to chat", x + w / 2, y + h / 2 - 8, Theme.MUTED);
			Draw.textCentered(g, font, "Only Zenith users can be added", x + w / 2, y + h / 2 + 4, Theme.FAINT);
			return;
		}
		Heads.draw(g, who.name(), x, y, 16, FriendsScreen.panelColor() | 0xFF000000);
		Draw.text(g, font, who.name(), x + 22, y + 1, Theme.TEXT);
		Draw.text(g, font, who.online() ? "online" : "offline", x + 22, y + 10, who.online() ? Theme.GOOD : Theme.FAINT);
		String rm = confirmRemove ? "Sure? Remove" : "Remove";
		int rw = font.width(rm) + 12;
		boolean ov = Draw.inside(mouseX, mouseY, x + w - rw, y + 2, rw, 13);
		Draw.round(g, x + w - rw, y + 2, rw, 13, 6, confirmRemove ? Theme.BAD : ov ? dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.12f) : FriendsScreen.cardColor());
		Draw.text(g, font, rm, x + w - rw + 6, y + 5, confirmRemove ? 0xFFFFFFFF : Theme.MUTED);
		final String whoId = who.uuid();
		hits.add(new Hit(x + w - rw, y + 2, rw, 13, k -> {
			if (confirmRemove) {
				ZenithFriends.remove(whoId);
				selected = "";
				confirmRemove = false;
			} else confirmRemove = true;
		}));

		int inY = y + h - 18;
		field(g, x, inY, w - 44, chatText, "Message " + who.name(), chatFocused);
		boolean sv = Draw.inside(mouseX, mouseY, x + w - 40, inY, 40, 16);
		Draw.round(g, x + w - 40, inY, 40, 16, 6, sv ? accent(x, inY) : Anim.withAlpha(accent(x, inY), 0.8f));
		Draw.textCentered(g, font, "Send", x + w - 20, inY + 4, 0xFF111111);
		hits.add(new Hit(x, inY, w - 44, 16, k -> {
			chatFocused = true;
			addFocused = false;
		}));
		hits.add(new Hit(x + w - 40, inY, 40, 16, k -> sendChat()));

		chatTop = y + 22;
		chatBottom = inY - 6;
		List<Msg> msgs = new ArrayList<>(ZenithFriends.chat(selected));
		int total = 0;
		List<Object[]> rows = new ArrayList<>();
		int maxBubble = (int) (w * 0.72f);
		for (Msg m : msgs) {
			boolean mine = m.from().equals(ZenithFriends.myUuid());
			List<String> lines = Draw.wrap(font, m.text(), maxBubble - 12);
			int bw = 0;
			for (String l : lines) bw = Math.max(bw, font.width(l));
			int bh = lines.size() * 10 + 8;
			rows.add(new Object[]{m, mine, lines, bw + 12, bh});
			total += bh + 12;
		}
		chatContent = total;
		int view = chatBottom - chatTop;
		if (msgs.size() != lastCount) {
			lastCount = msgs.size();
			chatScroll = 1e9f;
		}
		chatScroll = Math.clamp(chatScroll, 0, Math.max(0, chatContent - view));
		g.enableScissor(x, chatTop, x + w, chatBottom);
		int ry = chatTop - Math.round(chatScroll) + Math.max(0, view - chatContent);
		for (Object[] r : rows) {
			Msg m = (Msg) r[0];
			boolean mine = (Boolean) r[1];
			@SuppressWarnings("unchecked") List<String> lines = (List<String>) r[2];
			int bw = (Integer) r[3], bh = (Integer) r[4];
			int bx = mine ? x + w - bw - 4 : x + 2;
			Draw.round(g, bx, ry, bw, bh, 6, mine ? Anim.withAlpha(accent(bx, ry), 0.9f) : dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.12f));
			int ty = ry + 4;
			for (String l : lines) {
				Draw.text(g, font, l, bx + 6, ty, mine ? 0xFF111111 : Theme.TEXT);
				ty += 10;
			}
			String t = TIME.format(Instant.ofEpochMilli(m.ts()).atZone(ZoneId.systemDefault()));
			Draw.text(g, font, t, mine ? bx + bw - font.width(t) : bx, ry + bh + 1, Theme.FAINT);
			ry += bh + 12;
		}
		if (msgs.isEmpty()) Draw.textCentered(g, font, "Say hi", x + w / 2, chatTop + 20, Theme.FAINT);
		g.disableScissor();
	}

	private void field(GuiGraphicsExtractor g, int x, int y, int w, String text, String hint, boolean focused) {
		int h = y == 0 ? 14 : 14;
		Draw.round(g, x, y, w, 16, 6, focused ? dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.07f) : FriendsScreen.cardColor());
		if (focused) Draw.roundOutline(g, x, y, w, 16, 6, accent(x, y));
		if (text.isEmpty() && !focused) Draw.text(g, font, Draw.fit(font, hint, w - 12), x + 6, y + 4, Theme.FAINT);
		else {
			String s = text;
			while (font.width(s) > w - 14 && !s.isEmpty()) s = s.substring(1);
			Draw.text(g, font, s, x + 6, y + 4, Theme.TEXT);
			if (focused && Util.getMillis() / 500 % 2 == 0) Draw.rect(g, x + 7 + font.width(s), y + 3, 1, 9, Theme.TEXT);
		}
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean primary, Runnable press) {
		boolean over = Draw.inside(mouseX, mouseY, x, y - 12, w, 12);
		int by = y - 12;
		Draw.round(g, x, by, w, 12, 5, primary ? (over ? accent(x, by) : Anim.withAlpha(accent(x, by), 0.8f)) : over ? dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.12f) : dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.07f));
		Draw.textCentered(g, font, label, x + w / 2, by + 2, primary ? 0xFF111111 : Theme.MUTED);
		hits.add(new Hit(x, by, w, 12, k -> press.run()));
	}

	// ------------------------------------------------------------------ actions

	private void addFriend() {
		String name = addText.trim();
		if (name.isEmpty()) return;
		note = "Sending…";
		ZenithFriends.request(name, r -> {
			note = r.equals("ok") ? "Request sent to " + name : r;
			if (r.equals("ok")) addText = "";
		});
	}

	private void sendChat() {
		String text = chatText.trim();
		if (text.isEmpty() || selected.isEmpty()) return;
		chatText = "";
		final String to = selected;
		ZenithFriends.send(to, text, r -> {
			if (!r.equals("ok")) note = r;
			else note = "";
		});
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) {
				h.action.accept(event.button());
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
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		int leftW = Math.min(190, pw / 3);
		if (mx < px + leftW) listScroll -= (float) dy * 20;
		else chatScroll -= (float) dy * 20;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		boolean typing = addFocused || chatFocused;
		if (key == GLFW.GLFW_KEY_ESCAPE) {
			if (typing && (addFocused ? !addText.isEmpty() : !chatText.isEmpty())) {
				if (addFocused) addText = "";
				else chatText = "";
				return true;
			}
			onClose();
			return true;
		}
		if (key == GLFW.GLFW_KEY_BACKSPACE) {
			if (addFocused && !addText.isEmpty()) addText = addText.substring(0, addText.length() - 1);
			else if (chatFocused && !chatText.isEmpty()) chatText = chatText.substring(0, chatText.length() - 1);
			return true;
		}
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
			if (addFocused) addFriend();
			else if (chatFocused) sendChat();
			return true;
		}
		if (event.hasControlDown() && key == GLFW.GLFW_KEY_V) {
			String clip = net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
			if (clip != null) type(clip.replaceAll("[\\r\\n]+", " "));
			return true;
		}
		return typing || super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		String s = event.codepointAsString();
		if (s.codePointAt(0) < 32 || s.indexOf('§') >= 0) return true;
		type(s);
		return true;
	}

	private void type(String s) {
		if (addFocused) {
			if (addText.length() + s.length() <= 16) addText += s;
		} else if (chatFocused && !selected.isEmpty()) {
			if (chatText.length() + s.length() <= 400) chatText += s;
		}
	}
}
