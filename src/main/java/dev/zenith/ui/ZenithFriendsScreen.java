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
	private final TextField addF = new TextField(16), chatF = new TextField(400).emojis().free();
	private String note = "";
	private boolean addFocused, chatFocused = true;
	private float listScroll, chatScroll = 1e9f;
	private int listContent, chatContent, listTop, listBottom, chatTop, chatBottom;
	private boolean confirmRemove;
	private int lastCount = -1;
	private record Bubble(Msg message, boolean mine, List<String> lines, int width, int height, String heading, String picture) {}
	private final List<Bubble> bubbles = new ArrayList<>();
	private List<Msg> snapshot = List.of();
	private int bubbleWidth, measuredHeight;
	private java.time.LocalDate measuredDay;
	private boolean loadingPictures;
	private final Anim motion = new Anim();
	private String showing;
	private Msg context;
	private int menuX, menuY;
	private long arrivedAt;
	private int firstNew;
	private static final String[] REACTIONS = {"♥", "👍", "😂", "!!", "?"};
	private boolean showEmoji;
	private int emojiX, emojiY;

	private void emojiPicker(GuiGraphicsExtractor g) {
		if (!showEmoji || selected.isEmpty()) return;
		g.nextStratum();
		hits.clear();
		hits.add(new Hit(0, 0, width, height, k -> showEmoji = false));
		int x = Math.clamp(emojiX - 80, 4, width - 184), y = Math.max(4, emojiY - 120);
		Draw.round(g, x - 2, y + 2, 184, 116, 10, 0x60000000);
		Draw.round(g, x, y, 180, 114, 8, FriendsScreen.cardColor());
		Draw.roundOutline(g, x, y, 180, 114, 8, 0x42FFFFFF);
		String label = "Emoji";
		for (int i = 0; i < SocialEmoji.NAMES.length; i++) {
			int bx = x + 6 + i % 8 * 21, by = y + 5 + i / 8 * 21;
			boolean hover = Draw.inside(mouseX, mouseY, bx, by, 21, 21);
			if (hover) {
				label = ":" + SocialEmoji.NAMES[i] + ":";
				Draw.round(g, bx, by, 21, 21, 5, 0x36FFFFFF);
			}
			SocialEmoji.icon(g, i, bx + (hover ? 1 : 2), by + (hover ? 1 : 2), hover ? 19 : 17);
			String symbol = SocialEmoji.symbol(i);
			hits.add(new Hit(bx, by, 21, 21, k -> {
				chatF.type(symbol);
				chatFocused = true;
				addFocused = showEmoji = false;
			}));
		}
		Draw.rect(g, x + 8, y + 92, 164, 1, 0x28FFFFFF);
		Draw.text(g, font, label, x + 10, y + 99, Theme.TEXT);
		Draw.textRight(g, font, "Esc", x + 170, y + 99, Theme.MUTED);
	}

	// Reactions travel through the ordinary authenticated conversation, readable on older clients.
	private static final java.util.regex.Pattern REACTION = java.util.regex.Pattern.compile("Reacted (♥|👍|😂|!!|[?]|–) to message #([1-9][0-9]{0,17})");
	private final java.util.Map<Long, int[]> reactions = new java.util.HashMap<>();

	private boolean reaction(Msg m) {
		if (!m.text().startsWith("Reacted ")) return false;
		var match = REACTION.matcher(m.text());
		if (!match.matches()) return false;
		long target = Long.parseLong(match.group(2));
		if (m.id() > 0 && target >= m.id()) return false;
		int[] pair = reactions.computeIfAbsent(target, id -> new int[]{-1, -1});
		pair[m.from().equals(ZenithFriends.myUuid()) ? 0 : 1] = java.util.Arrays.asList(REACTIONS).indexOf(match.group(1));
		return true;
	}

	private void menu(GuiGraphicsExtractor g) {
		if (context == null) return;
		g.nextStratum();
		hits.clear();
		hits.add(new Hit(0, 0, width, height, k -> context = null));
		Msg target = context;
		int x = menuX, y = menuY;
		Draw.round(g, x - 1, y + 2, 112, 47, 8, 0x60000000);
		Draw.round(g, x, y, 110, 46, 7, FriendsScreen.cardColor());
		Draw.roundOutline(g, x, y, 110, 46, 7, 0x40FFFFFF);
		int[] pair = reactions.get(target.id());
		for (int i = 0; i < REACTIONS.length; i++) {
			int bx = x + 5 + i * 20;
			boolean on = pair != null && pair[0] == i;
			boolean over = Draw.inside(mouseX, mouseY, bx, y + 4, 20, 19);
			if (over || on) Draw.round(g, bx, y + 4, 20, 19, 6, on ? 0x42FFFFFF : 0x23FFFFFF);
			SocialEmoji.icon(g, i, bx + 2, y + (over ? 4 : 5), 16);
			String symbol = on ? "–" : REACTIONS[i];
			hits.add(new Hit(bx, y + 4, 20, 19, k -> {
				context = null;
				if (target.id() < 0) {
					Toasts.show("Wait for delivery to react", false);
					return;
				}
				ZenithFriends.send(selected, "Reacted " + symbol + " to message #" + target.id(), r -> minecraft.execute(() -> sent(r)));
			}));
		}
		String pic = dev.zenith.feature.ChatPictures.idOf(target.text());
		boolean over = Draw.inside(mouseX, mouseY, x + 4, y + 25, 102, 17);
		Draw.round(g, x + 4, y + 25, 102, 17, 4, over ? 0x30FFFFFF : 0x14FFFFFF);
		Draw.textCentered(g, font, pic == null ? "Copy message" : "Copy image", x + 55, y + 30, Theme.TEXT);
		hits.add(new Hit(x + 4, y + 25, 102, 17, k -> {
			if (pic == null) minecraft.keyboardHandler.setClipboard(target.text());
			else dev.zenith.feature.Screenshots.copy(dev.zenith.feature.ChatPictures.file(pic));
			context = null;
		}));
	}

	private final Screen parent;

	public ZenithFriendsScreen() {
		this(null);
	}

	ZenithFriendsScreen(Screen parent) {
		super(Component.literal("Zenith friends"));
		this.parent = parent;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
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
		motion.frame();
		hits.clear();
		mouseX = mx;
		mouseY = my;
		pw = Math.min(574, width - 16);
		ph = Math.min(356, height - 16);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		Draw.rect(g, 0, 0, width, height, 0x68030712);
		FriendsScreen.panel(g, px, py, pw, ph);
		FriendsSettingsScreen.tabs(g, font, px + 10, py + 6, pw - 20, mx, my, 1, parent,
				(x, y, w, h, run) -> hits.add(new Hit(x, y, w, h, k -> run.run())));
		if (!ZenithFriends.enabled()) {
			intro(g);
			return;
		}
		ZenithFriends.viewing(true, selected);
		int leftW = Math.min(190, pw / 3);
		left(g, px + 10, py + 42, leftW - 10, ph - 52);
		Draw.round(g, px + leftW + 8, py + 38, pw - leftW - 16, ph - 46, 8, 0x62030813);
		right(g, px + leftW + 16, py + 46, pw - leftW - 32, ph - 62);
		menu(g);
		emojiPicker(g);
		drawZoomed(g);
	}

	private void intro(GuiGraphicsExtractor g) {
		int cx = px + pw / 2, y = py + ph / 2 - 44;
		Draw.textCentered(g, font, "Zenith friends", cx, y, accent(cx, y));
		y += 20;
		for (String line : Draw.wrap(font, "Chat privately with other Zenith users. Messages go through Zenith, outside Minecraft chat. Zenith receives your Minecraft name and online status. You can turn this off in Social.", Math.min(300, pw - 36))) {
			Draw.textCentered(g, font, line, cx, y, Theme.MUTED);
			y += 11;
		}
		int bw = font.width("Turn on Zenith friends") + 24, bx = cx - bw / 2, by = y + 14;
		boolean over = Draw.inside(mouseX, mouseY, bx, by, bw, 20);
		Draw.round(g, bx, by, bw, 20, 6, over ? accent(bx, by) : Anim.withAlpha(accent(bx, by), 0.85f));
		Draw.textCentered(g, font, "Turn on Zenith friends", cx, by + 6, 0xFF111111);
		hits.add(new Hit(bx, by, bw, 20, k -> ZenithFriends.enable()));
	}

	private void left(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (w >= 134) Draw.text(g, font, "Chats", x + 2, y + 2, Theme.TEXT);
		String s = ZenithFriends.connected() ? ZenithFriends.friends().stream().filter(Person::online).count() + " online" : "Connecting...";
		Draw.textRight(g, font, s, x + w - 2, y + 2, accent(x, y));
		// the add box at the bottom
		int addY = y + h - 16;
		field(g, x, addY, w - 36, addF, w < 140 ? "Name" : "Minecraft name", addFocused);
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
			Draw.round(g, x, ry, w, 38, 5, FriendsScreen.cardColor());
			Heads.draw(g, p.name(), x + 4, ry + 4, 14, FriendsScreen.cardColor());
			Draw.text(g, font, Draw.fit(font, p.name(), w - 26), x + 22, ry + 4, Theme.TEXT);
			int half = (w - 10) / 2;
			button(g, x + 3, ry + 34, half, "Accept", true, () -> ZenithFriends.respond(p.uuid(), true));
			button(g, x + 7 + half, ry + 34, half, "Decline", false, () -> ZenithFriends.respond(p.uuid(), false));
			ry += 42;
		}
		for (Person p : ZenithFriends.friends()) {
			boolean sel = p.uuid().equals(selected), over = Draw.inside(mouseX, mouseY, x, ry, w, 30) && mouseY >= listTop && mouseY < listBottom;
			Draw.round(g, x, ry, w, 30, 6, sel ? Anim.withAlpha(accent(x, ry), .2f) : over ? 0x22FFFFFF : 0x3008101D);
			if (sel) Draw.roundOutline(g, x, ry, w, 30, 6, Anim.withAlpha(accent(x, ry), .65f));
			FriendsScreen.avatar(g, p.name(), p.online(), x + 6, ry + 7, 16);
			Draw.text(g, font, Draw.fit(font, p.name(), w - 36), x + 30, ry + 5, Theme.TEXT);
			int un = ZenithFriends.unread(p.uuid());
			String status = un > 0 && !sel ? un + " new" : p.online() ? "Online" : "Offline";
			Draw.text(g, font, Draw.fit(font, status, w - 34), x + 30, ry + 17, un > 0 && !sel ? accent(x, ry) : Theme.MUTED);
			final String id = p.uuid();
			int top = Math.max(ry, listTop), bottom = Math.min(ry + 30, listBottom);
			if (bottom > top) hits.add(new Hit(x, top, w, bottom - top, k -> {
				selected = id;
				confirmRemove = false;
				chatFocused = true;
				addFocused = false;
				chatScroll = 1e9f;
				ZenithFriends.loadHistory(id);
				ZenithFriends.markRead(id);
			}));
			ry += 34;
		}
		if (!ZenithFriends.outgoing().isEmpty()) {
			Draw.text(g, font, "Pending", x + 2, ry + 2, Theme.FAINT);
			ry += 14;
			for (Person p : ZenithFriends.outgoing()) {
				Draw.text(g, font, Draw.fit(font, p.name(), w - 10), x + 6, ry, Theme.FAINT);
				ry += 11;
			}
		}
		if (ZenithFriends.friends().isEmpty() && ZenithFriends.incoming().isEmpty() && ZenithFriends.connected()) {
			Draw.text(g, font, "Add a friend", x + 2, ry + 4, Theme.MUTED);
			ry += 28;
		}
		listContent = ry - start;
		g.disableScissor();
		Scrollbar.draw(g, x + w + 3, listTop, listBottom - listTop, listContent, listScroll, v -> listScroll=v);
	}

	private void right(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Person who = null;
		for (Person p : ZenithFriends.friends()) if (p.uuid().equals(selected)) who = p;
		if (who == null) {
			context = null;
			showing = null;
			Draw.textCentered(g, font, "Pick a friend to chat", x + w / 2, y + h / 2 - 8, Theme.MUTED);
			Draw.textCentered(g, font, "Zenith friends only", x + w / 2, y + h / 2 + 4, Theme.FAINT);
			return;
		}
		Heads.draw(g, who.name(), x, y, 16, FriendsScreen.panelColor() | 0xFF000000);
		Draw.text(g, font, Draw.fit(font, who.name(), w - 84), x + 22, y, Theme.TEXT);
		Draw.text(g, font, who.online() ? "online" : "offline", x + 22, y + 10, who.online() ? Theme.GOOD : Theme.FAINT);
		String rm = confirmRemove ? "Confirm" : "Remove";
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
		boolean compact = w < 225;
		int actionW = compact ? 19 : 34;
		int fieldW = w - 72 - actionW * 2;
		field(g, x, inY, fieldW, chatF, "Message " + who.name(), chatFocused);
		emojiX = x + fieldW + 2;
		emojiY = inY;
		boolean overEmoji = Draw.inside(mouseX, mouseY, emojiX, inY, 18, 16);
		if (overEmoji || showEmoji) Draw.round(g, emojiX, inY, 18, 16, 5, 0x33FFFFFF);
		SocialEmoji.icon(g, 6, emojiX + 2, inY + 1, 14);
		hits.add(new Hit(emojiX, inY, 18, 16, k -> showEmoji = true));
		small(g, x + fieldW + 24, inY, actionW, compact ? "+" : "Paste", () -> pasteFor(whoId));
		small(g, x + fieldW + 28 + actionW, inY, actionW, compact ? "▣" : "Shots", () -> minecraft.setScreen(new ScreenshotGallery(this, file -> attach(whoId, file))));
		if (compact && !showEmoji && Draw.inside(mouseX, mouseY, x + fieldW + 24, inY, 42, 16))
			MenuTooltip.panel(g, font, mouseX < x + fieldW + 45 ? "Paste image" : "Screenshots", mouseX, mouseY, width, height);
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

		Draw.rect(g, x, y + 23, w, 1, 0x1EFFFFFF);
		chatTop = y + 29;
		chatBottom = attached ? cardY - 4 : inY - 6;
		measureChat((int) (w * 0.78f));
		int total = measuredHeight;
		// At the bottom before this frame's height (a picture finishing loading grows it) means staying there.
		boolean atBottom = chatScroll >= chatContent - (chatBottom - chatTop) - 2;
		boolean grew = total != chatContent;
		chatContent = total;
		int view = chatBottom - chatTop;
		long now = net.minecraft.util.Util.getMillis();
		boolean switched = !selected.equals(showing);
		if (switched) {
			showing = selected;
			firstNew = Integer.MAX_VALUE;
			chatScroll = 1e9f;
		} else if (bubbles.size() > lastCount && (atBottom || bubbles.getLast().mine)) {
			firstNew = lastCount;
			arrivedAt = now;
			chatScroll = 1e9f;
		}
		if (grew && atBottom) chatScroll = 1e9f;
		lastCount = bubbles.size();
		chatScroll = Math.clamp(chatScroll, 0, Math.max(0, chatContent - view));
		float offset = Math.max(0, view - chatContent) - chatScroll;
		float shown = motion.to("offset", offset, 19f);
		if (switched || Math.abs(offset - shown) > view) {
			motion.set("offset", offset);
			shown = offset;
		}
		int ry = chatTop + Math.round(shown);
		g.enableScissor(x, chatTop, x + w, chatBottom);
		int index = 0;
		for (Bubble row : bubbles) {
			Msg m = row.message;
			boolean mine = row.mine;
			int bw = row.width, bh = row.height;
			if (row.heading != null) {
				Draw.textCentered(g, font, row.heading, x + w / 2, ry + 2, Theme.MUTED);
				ry += 14;
			}
			int baseY = ry;
			float progress = index < firstNew ? 1f : Anim.clamp01((now - arrivedAt - Math.min(4, index - firstNew) * 55) / 310f);
			index++;
			if (ry + bh + 20 < chatTop || ry > chatBottom) {
				ry += bh + rowGap(m);
				continue;
			}
			float slide = (1 - progress) * (1 - progress) * (1 - 1.7f * progress);
			int bx = (mine ? x + w - bw - 4 : x + 2) + Math.round((mine ? 16 : -16) * slide);
			ry += Math.round(slide * 17);
			if (mine) FriendsScreen.gradient(g, bx, ry, bw, bh, 6, accent(bx, ry), accent(bx, ry + bh + 36));
			else Draw.round(g, bx, ry, bw, bh, 6, 0x21FFFFFF);
			String pic = row.picture;
			if (pic != null) {
				picture(g, pic, bx + 4, ry + 4, bw - 8, bh - 8);
			}
			int top = Math.max(ry, chatTop), bottom = Math.min(ry + bh, chatBottom);
			if (bottom > top) hits.add(new Hit(bx, top, bw, bottom - top, k -> {
				if (k == 1) {
					context = m;
					menuX = Math.clamp(mouseX - 55, 4, width - 114);
					menuY = mouseY > 56 ? mouseY - 50 : mouseY + 4;
				} else if (k == 0 && pic != null) zoomed = pic;
			}));
			int ty = ry + 4;
			for (String l : row.lines) {
				SocialEmoji.draw(g, font, l, bx + 6, ty, mine ? 0xFF111111 : Theme.TEXT);
				ty += 10;
			}
			String t = Clock.time(Instant.ofEpochMilli(m.ts()).atZone(ZoneId.systemDefault()));
			int[] pair = reactions.get(m.id());
			int ax = mine ? bx + bw : bx;
			if (pair != null) for (int reaction : pair) {
				if (reaction < 0) continue;
				int xx = mine ? ax - 17 : ax;
				Draw.round(g, xx, ry + bh - 2, 17, 14, 6, 0xFF242536);
				SocialEmoji.icon(g, reaction, xx + 2, ry + bh - 1, 12);
				ax += mine ? -18 : 18;
			}
			Draw.text(g, font, t, mine ? ax - font.width(t) : ax, ry + bh + 2, Theme.MUTED);
			ry = baseY + bh + rowGap(m);
		}
		if (bubbles.isEmpty()) Draw.textCentered(g, font, "Say hi", x + w / 2, chatTop + 20, Theme.MUTED);
		g.disableScissor();
		Scrollbar.draw(g, x + w + 3, chatTop, view, total, chatScroll, v -> chatScroll=v);
	}

	/** Reflow only when history, width, dates or incoming picture dimensions change. */
	private void measureChat(int width) {
		var history = ZenithFriends.chat(selected);
		var today = java.time.LocalDate.now();
		if (!loadingPictures && width == bubbleWidth && today.equals(measuredDay) && history.equals(snapshot)) return;
		snapshot = new ArrayList<>(history);
		bubbleWidth = width;
		measuredDay = today;
		measuredHeight = 0;
		loadingPictures = false;
		bubbles.clear();
		reactions.clear();
		java.time.LocalDate last = null;
		for (Msg m : snapshot) {
			if (reaction(m)) continue;
			String pic = dev.zenith.feature.ChatPictures.idOf(m.text());
			List<String> lines = pic == null ? wrapMessage(m.text(), width - 12) : List.of();
			int bw = 0, bh = lines.size() * 10 + 8;
			for (String line : lines) bw = Math.max(bw, SocialEmoji.width(font, line));
			if (pic != null) {
				var image = dev.zenith.feature.ChatPictures.picture(pic);
				loadingPictures |= image.width == 0 && !image.gone;
				int[] size = fit(image, Math.min(160, width - 16), 90);
				bw = size[0];
				bh = size[1] + 8;
			}
			var date = Instant.ofEpochMilli(m.ts()).atZone(ZoneId.systemDefault()).toLocalDate();
			String head = date.equals(last) ? null : day(date, today);
			last = date;
			bubbles.add(new Bubble(m, m.from().equals(ZenithFriends.myUuid()), lines, bw + 12, bh, head, pic));
		}
		for (Bubble b : bubbles) measuredHeight += b.height + rowGap(b.message) + (b.heading == null ? 0 : 14);
	}

	private int rowGap(Msg m) {
		int[] pair = reactions.get(m.id());
		return pair != null && (pair[0] >= 0 || pair[1] >= 0) ? 18 : 14;
	}

	/** Prefer a space, but keep every character of long URLs and unbroken messages. */
	private List<String> wrapMessage(String text, int width) {
		List<String> lines = new ArrayList<>();
		for (String line : text.split("\\R", -1)) {
			while (SocialEmoji.width(font, line) > width) {
				int end = SocialEmoji.fitEnd(font, line, width);
				if (end == 0) end = line.offsetByCodePoints(0, 1);
				int space = line.lastIndexOf(' ', end);
				if (space > 0) end = space;
				lines.add(line.substring(0, end));
				line = line.substring(end + (space > 0 ? 1 : 0));
			}
			lines.add(line);
		}
		return lines;
	}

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
		if (p.width == 0) return new int[]{Math.min(w, 96), 54};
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
		int top = Math.max(by, listTop), bottom = Math.min(by + 12, listBottom);
		if (bottom > top) hits.add(new Hit(x, top, w, bottom - top, k -> press.run()));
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
				if (result.equals("ok") && !text.isEmpty()) ZenithFriends.send(to, text, r -> minecraft.execute(() -> sent(r)));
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
		ZenithFriends.send(to, text, r -> minecraft.execute(() -> {
			if (!r.equals("ok")) {
				note = r;
				// Kept to try again, unless something new is already being typed.
				if (to.equals(selected) && chatF.isEmpty()) chatF.set(text);
			} else note = "";
		}));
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
		context = null;
		if (mx < px + leftW) listScroll -= (float) dy * 20;
		else chatScroll -= (float) dy * 28;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		boolean typing = addFocused || chatFocused;
		if (showEmoji) {
			showEmoji = false;
			if (key == GLFW.GLFW_KEY_ESCAPE) return true;
		}
		if (context != null) {
			context = null;
			if (key == GLFW.GLFW_KEY_ESCAPE) return true;
		}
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
