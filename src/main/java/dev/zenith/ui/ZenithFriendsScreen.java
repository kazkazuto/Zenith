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

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.ENGLISH);
	private static final DateTimeFormatter OLD_DAY = DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH);

	/** The line that heads a day's messages. */
	static String day(java.time.LocalDate date, java.time.LocalDate today) {
		if (date.equals(today)) return "Today";
		if (date.equals(today.minusDays(1))) return "Yesterday";
		return (date.getYear() == today.getYear() ? DAY : OLD_DAY).format(date);
	}
	private static String selected = "";

	private final List<Hit> hits = new ArrayList<>();
	private int px, py, pw, ph, mouseX, mouseY;
	private final TextField addF = new TextField(16), chatF = new TextField(400);
	private String note = "";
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
		FriendsScreen.unfrost();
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
		FriendsScreen.panel(g, px, py, pw, ph);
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
		drawZoomed(g);
	}

	/** The tabs above a friends panel: the server's friend list, Zenith friends and the list's settings. */
	private void tabs(GuiGraphicsExtractor g, net.minecraft.client.gui.Font f, int x, int y, int mx, int my, List<Hit> list, boolean active) {
		FriendsSettingsScreen.tabs(g, f, x, y, mx, my, 1, (hx, hy, hw, hh, a) -> list.add(new Hit(hx, hy, hw, hh, k -> a.run())));
	}

	private void intro(GuiGraphicsExtractor g) {
		int cx = px + pw / 2, y = py + 30;
		Draw.textCentered(g, font, "Zenith friends", cx, y, Theme.TEXT);
		String[] lines = {
				"Add other Zenith users and chat with them privately.",
				"Messages go through the Zenith server, never the Minecraft server, so staff and",
				"other players can't see them in chat or logs.",
				"This shares your Minecraft name and when you're online with the Zenith server.",
				"It's on by default so friend requests reach you; turn it off here or in the menu."};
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
		field(g, x, addY, w - 36, addF, "Add by Minecraft name", addFocused);
		boolean ov = Draw.inside(mouseX, mouseY, x + w - 32, addY, 32, 14);
		Draw.round(g, x + w - 32, addY, 32, 14, 6, ov ? accent(x, addY) : Anim.withAlpha(accent(x, addY), 0.8f));
		Draw.textCentered(g, font, "Add", x + w - 16, addY + 3, 0xFF111111);
		final int addX = x, addW = w - 36;
		hits.add(new Hit(x, addY, w - 36, 14, k -> {
			addFocused = true;
			chatFocused = false;
			addF.click(font, addX, addW, mouseX, shiftHeld());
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
		int fieldW = w - 134;
		field(g, x, inY, fieldW, chatF, "Message " + who.name(), chatFocused);
		small(g, x + fieldW + 4, inY, 42, "Paste", () -> pasteFor(whoId));
		small(g, x + fieldW + 50, inY, 40, "Shots", () -> minecraft.setScreen(new ScreenshotGallery(this, file -> attach(whoId, file))));
		// A picture waiting to go sits above the box, with what you're typing to send along with it.
		boolean attached = pending != null && whoId.equals(pendingFor);
		int cardY = inY - PENDING_TALL - 4;
		if (attached) {
			Draw.round(g, x, cardY, w, PENDING_TALL, 6, FriendsScreen.cardColor());
			if (pendingPicture.width == 0) Draw.text(g, font, pendingPicture.gone ? "Can't show this picture" : "…", x + 8, cardY + 8, Theme.FAINT);
			else {
				float s = Math.min(90f / pendingPicture.width, (PENDING_TALL - 8f) / pendingPicture.height);
				int dw = Math.max(1, Math.round(pendingPicture.width * s)), dh = Math.max(1, Math.round(pendingPicture.height * s));
				g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, pendingPicture.id, x + 4, cardY + (PENDING_TALL - dh) / 2, 0f, 0f, dw, dh, dw, dh);
			}
			Draw.text(g, font, Draw.fit(font, "Ready to send", w - 104), x + 100, cardY + 10, Theme.TEXT);
			Draw.text(g, font, Draw.fit(font, "Add a message below", w - 104), x + 100, cardY + 22, Theme.FAINT);
			small(g, x + 100, cardY + PENDING_TALL - 22, 56, "Cancel", () -> pending = null);
		}
		boolean sv = Draw.inside(mouseX, mouseY, x + w - 40, inY, 40, 16);
		Draw.round(g, x + w - 40, inY, 40, 16, 6, sv ? accent(x, inY) : Anim.withAlpha(accent(x, inY), 0.8f));
		Draw.textCentered(g, font, "Send", x + w - 20, inY + 4, 0xFF111111);
		final int chatX = x, chatW = fieldW;
		hits.add(new Hit(x, inY, fieldW, 16, k -> {
			chatFocused = true;
			addFocused = false;
			chatF.click(font, chatX, chatW, mouseX, shiftHeld());
		}));
		hits.add(new Hit(x + w - 40, inY, 40, 16, k -> sendChat()));

		chatTop = y + 22;
		chatBottom = attached ? cardY - 4 : inY - 6;
		List<Msg> msgs = new ArrayList<>(ZenithFriends.chat(selected));
		int total = 0;
		List<Object[]> rows = new ArrayList<>();
		int maxBubble = (int) (w * 0.72f);
		java.time.LocalDate today = java.time.LocalDate.now(), last = null;
		for (Msg m : msgs) {
			boolean mine = m.from().equals(ZenithFriends.myUuid());
			String pic = dev.zenith.feature.ChatPictures.idOf(m.text());
			List<String> lines = pic != null ? List.of() : Draw.wrap(font, m.text(), maxBubble - 12);
			int bw = 0;
			for (String l : lines) bw = Math.max(bw, font.width(l));
			int bh = lines.size() * 10 + 8;
			if (pic != null) {
				int[] size = fit(dev.zenith.feature.ChatPictures.picture(pic), Math.min(160, maxBubble - 8), 90);
				bw = size[0];
				bh = size[1] + 8;
			}
			// The first message of each day gets the date above it.
			java.time.LocalDate date = Instant.ofEpochMilli(m.ts()).atZone(ZoneId.systemDefault()).toLocalDate();
			String head = date.equals(last) ? null : day(date, today);
			last = date;
			rows.add(new Object[]{m, mine, lines, bw + 12, bh, head});
			total += bh + 12 + (head == null ? 0 : 14);
		}
		// At the bottom before this frame's height (a picture finishing loading grows it) means staying there.
		boolean atBottom = chatScroll >= chatContent - (chatBottom - chatTop) - 2;
		boolean grew = total != chatContent;
		chatContent = total;
		int view = chatBottom - chatTop;
		if (msgs.size() != lastCount || grew && atBottom) {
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
			if (r[5] != null) {
				Draw.textCentered(g, font, (String) r[5], x + w / 2, ry + 2, Theme.MUTED);
				ry += 14;
			}
			int bx = mine ? x + w - bw - 4 : x + 2;
			Draw.round(g, bx, ry, bw, bh, 6, mine ? Anim.withAlpha(accent(bx, ry), 0.9f) : dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.12f));
			String pic = dev.zenith.feature.ChatPictures.idOf(m.text());
			if (pic != null) {
				picture(g, pic, bx + 4, ry + 4, bw - 8, bh - 8);
				int top = Math.max(ry, chatTop), bottom = Math.min(ry + bh, chatBottom);
				if (bottom > top) hits.add(new Hit(bx, top, bw, bottom - top, k -> zoomed = pic));
			}
			int ty = ry + 4;
			for (String l : lines) {
				Draw.text(g, font, l, bx + 6, ty, mine ? 0xFF111111 : Theme.TEXT);
				ty += 10;
			}
			String t = Clock.time(Instant.ofEpochMilli(m.ts()).atZone(ZoneId.systemDefault()));
			Draw.text(g, font, t, mine ? bx + bw - font.width(t) : bx, ry + bh + 1, Theme.FAINT);
			ry += bh + 12;
		}
		if (msgs.isEmpty()) Draw.textCentered(g, font, "Say hi", x + w / 2, chatTop + 20, Theme.FAINT);
		g.disableScissor();
	}

	/** A picture picked but not yet sent, whose chat it's for, and how it looks. */
	private java.io.File pending;
	private String pendingFor = "";
	private dev.zenith.feature.ChatPictures.Picture pendingPicture;
	private static final int PENDING_TALL = 66;

	private void attach(String to, java.io.File file) {
		pending = file;
		pendingFor = to;
		pendingPicture = dev.zenith.feature.ChatPictures.preview(file);
		chatFocused = true;
		addFocused = false;
		note = "";
	}

	private void pasteFor(String to) {
		dev.zenith.feature.ChatPictures.fromClipboard(file -> {
			if (file != null) attach(to, file);
			else {
				note = "There's no picture on the clipboard";
				Toasts.show(note, false);
			}
		});
	}

	/** The picture shown large over the chat, or null. */
	private String zoomed;

	private void sent(String result) {
		note = result.equals("ok") ? "" : Character.toUpperCase(result.charAt(0)) + result.substring(1);
		if (!result.equals("ok")) Toasts.show(note, false);
	}

	private void small(GuiGraphicsExtractor g, int x, int y, int w, String label, Runnable press) {
		boolean over = Draw.inside(mouseX, mouseY, x, y, w, 16);
		Draw.round(g, x, y, w, 16, 6, over ? Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.14f) : FriendsScreen.cardColor());
		Draw.textCentered(g, font, label, x + w / 2, y + 4, over ? Theme.TEXT : Theme.MUTED);
		hits.add(new Hit(x, y, w, 16, k -> press.run()));
	}

	/** A picture's size inside a box: its own shape, never larger than the box. */
	private static int[] fit(dev.zenith.feature.ChatPictures.Picture p, int w, int h) {
		if (p.width == 0) return new int[]{96, 54};
		float s = Math.min(w / (float) p.width, h / (float) p.height);
		return new int[]{Math.max(8, Math.round(p.width * s)) + 8, Math.max(8, Math.round(p.height * s))};
	}

	private void picture(GuiGraphicsExtractor g, String id, int x, int y, int w, int h) {
		var p = dev.zenith.feature.ChatPictures.picture(id);
		if (p.width == 0) {
			Draw.textCentered(g, font, p.gone ? "picture gone" : "…", x + w / 2, y + h / 2 - 4, Theme.FAINT);
			return;
		}
		float s = Math.min(w / (float) p.width, h / (float) p.height);
		int dw = Math.max(1, Math.round(p.width * s)), dh = Math.max(1, Math.round(p.height * s));
		g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, p.id, x + (w - dw) / 2, y + (h - dh) / 2, 0f, 0f, dw, dh, dw, dh);
	}

	/** The picture large, with copy: a click anywhere else closes it. */
	private void drawZoomed(GuiGraphicsExtractor g) {
		if (zoomed == null) return;
		g.nextStratum();
		hits.clear();
		Draw.rect(g, 0, 0, width, height, 0xE6000000);
		picture(g, zoomed, 24, 24, width - 48, height - 64);
		String id = zoomed;
		hits.add(new Hit(0, 0, width, height, k -> zoomed = null));
		small(g, width / 2 - 32, height - 30, 64, "Copy", () -> dev.zenith.feature.Screenshots.copy(dev.zenith.feature.ChatPictures.file(id)));
	}

	private static boolean shiftHeld() {
		var w = net.minecraft.client.Minecraft.getInstance().getWindow();
		return com.mojang.blaze3d.platform.InputConstants.isKeyDown(w, GLFW.GLFW_KEY_LEFT_SHIFT) || com.mojang.blaze3d.platform.InputConstants.isKeyDown(w, GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	private void field(GuiGraphicsExtractor g, int x, int y, int w, TextField tf, String hint, boolean focused) {
		Draw.round(g, x, y, w, 16, 6, focused ? dev.zenith.ui.Anim.lerpColor(FriendsScreen.cardColor(), 0xFFFFFFFF, 0.07f) : FriendsScreen.cardColor());
		if (focused) Draw.roundOutline(g, x, y, w, 16, 6, accent(x, y));
		if (tf.isEmpty() && !focused) Draw.text(g, font, Draw.fit(font, hint, w - 12), x + 6, y + 4, Theme.FAINT);
		else tf.draw(g, font, x, y, w, Theme.TEXT, focused);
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
		String name = addF.text().trim();
		if (name.isEmpty()) return;
		note = "Sending…";
		ZenithFriends.request(name, r -> {
			note = r.equals("ok") ? "Request sent to " + name : r;
			if (r.equals("ok")) addF.clear();
		});
	}

	private void sendChat() {
		String text = chatF.text().trim();
		final String to = selected;
		if (to.isEmpty()) return;
		if (pending != null && to.equals(pendingFor)) {
			java.io.File file = pending;
			pending = null;
			chatF.clear();
			note = "Sending…";
			dev.zenith.feature.ChatPictures.send(to, file, result -> {
				sent(result);
				// The words follow the picture, so they arrive under it.
				if (result.equals("ok") && !text.isEmpty()) ZenithFriends.send(to, text, r -> note = r.equals("ok") ? "" : r);
				else if (!result.equals("ok")) {
					// Kept, to try again.
					attach(to, file);
					chatF.set(text);
					note = result;
				}
			});
			return;
		}
		if (text.isEmpty()) return;
		chatF.clear();
		ZenithFriends.send(to, text, r -> {
			if (!r.equals("ok")) {
				note = r;
				// Kept to try again, unless something new is already being typed.
				if (chatF.isEmpty()) chatF.set(text);
			} else note = "";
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
		if (zoomed != null) {
			zoomed = null;
			return true;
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
			if (zoomed != null) {
				zoomed = null;
				return true;
			}
			if (pending != null) {
				pending = null;
				return true;
			}
			if (typing && (addFocused ? !addF.isEmpty() : !chatF.isEmpty())) {
				if (addFocused) addF.clear();
				else chatF.clear();
				return true;
			}
			onClose();
			return true;
		}
		if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
			if (addFocused) addFriend();
			else if (chatFocused) sendChat();
			return true;
		}
		if (event.hasControlDown() && key == GLFW.GLFW_KEY_V && chatFocused && !selected.isEmpty()) {
			String clip = net.minecraft.client.Minecraft.getInstance().keyboardHandler.getClipboard();
			// Nothing but a picture on the clipboard: it goes in as an attachment.
			if (clip == null || clip.isEmpty()) {
				pasteFor(selected);
				return true;
			}
		}
		if (addFocused && addF.key(event)) return true;
		if (chatFocused && !selected.isEmpty() && chatF.key(event)) return true;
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
		if (addFocused) addF.type(s);
		else if (chatFocused && !selected.isEmpty()) chatF.type(s);
	}
}
