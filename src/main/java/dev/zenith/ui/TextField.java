package dev.zenith.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

/**
 * The text and cursor of a one-line text box Zenith draws itself: the arrow keys (with Ctrl for a word at a time,
 * Home and End), Shift to select, Ctrl+A to select everything, Ctrl+C, Ctrl+X and Ctrl+V, Delete and Backspace.
 * The screen passes it the keys and the typed characters and draws it with {@link #draw}.
 */
public final class TextField {
	private final int max;
	private String text = "";
	private int caret, anchor;
	/** The first character shown, so the cursor stays in view in a box too narrow for everything. */
	private int scroll;
	private boolean emoji;

	/** When it last changed, until its text has been looked at. */
	private long changed;
	/** Private messages: whatever is typed stays. */
	private boolean free;

	TextField free() {
		free = true;
		return this;
	}

	TextField emojis() {
		emoji = true;
		return this;
	}

	private int width(Font font, String value) {
		return emoji ? SocialEmoji.width(font, value) : font.width(value);
	}

	private int next(int pos) {
		return pos == text.length() ? pos : text.offsetByCodePoints(pos, 1);
	}

	private static String limit(String value, int room) {
		if (value.length() <= room) return value;
		if (room > 0 && Character.isHighSurrogate(value.charAt(room - 1))) room--;
		return value.substring(0, room);
	}

	public TextField(int max) {
		this.max = max;
	}

	/** Whether Shift is held now, for a click that extends the selection. */
	public static boolean shiftHeld() {
		var w = Minecraft.getInstance().getWindow();
		return com.mojang.blaze3d.platform.InputConstants.isKeyDown(w, GLFW.GLFW_KEY_LEFT_SHIFT) || com.mojang.blaze3d.platform.InputConstants.isKeyDown(w, GLFW.GLFW_KEY_RIGHT_SHIFT);
	}

	/** Only characters this allows are typed or pasted; null allows everything. */
	private java.util.function.IntPredicate allowed;
	/** Lower-cases what is typed, for a search box that ignores case. */
	private boolean lower;

	public TextField only(java.util.function.IntPredicate allowed) {
		this.allowed = allowed;
		return this;
	}

	public TextField lowerCase() {
		this.lower = true;
		return this;
	}

	public String text() {
		return text;
	}

	public boolean isEmpty() {
		return text.isEmpty();
	}

	public void set(String s) {
		text = limit(s, max);
		caret = anchor = text.length();
		scroll = 0;
	}

	public void clear() {
		set("");
	}

	public void selectAll() {
		anchor = 0;
		caret = text.length();
	}

	private boolean selecting() {
		return caret != anchor;
	}

	private int from() {
		return Math.min(caret, anchor);
	}

	private int to() {
		return Math.max(caret, anchor);
	}

	int room() {
		return max - (text.length() - (to() - from()));
	}

	/** Types text at the cursor, in place of what's selected. Line breaks and control characters become spaces. */
	public void type(String s) {
		StringBuilder clean = new StringBuilder();
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '§') continue;
			if (allowed != null && !allowed.test(c)) continue;
			if (lower) c = Character.toLowerCase(c);
			clean.append(c < 32 || c == 127 ? ' ' : c);
		}
		String in = clean.toString();
		int room = room();
		if (room <= 0 || in.isEmpty()) return;
		in = limit(in, room);
		if (in.isEmpty()) return;
		text = text.substring(0, from()) + in + text.substring(to());
		caret = anchor = from() + in.length();
		if (emoji && in.indexOf(':') >= 0) {
			String prefix = SocialEmoji.expand(text.substring(0, caret));
			if (prefix.length() <= caret) {
				text = prefix + text.substring(caret);
				caret = anchor = prefix.length();
			}
		}
		// Once a word is finished, not while "spicy" is still four letters long.
		if (s.isBlank() || s.length() > 2) tidy();
		else changed = net.minecraft.util.Util.getMillis();
		scroll = Math.min(scroll, caret);
	}

	private void tidy() {
		changed = 0;
		if (free) return;
		String kept = dev.zenith.core.Slurs.clean(text);
		if (kept == text) return;
		set(kept);
		Toasts.show("Slurs can get you blacklisted from Zenith", false);
	}

	/** Handles an editing key; false when it isn't one (Enter, Escape and the like are the screen's). */
	public boolean key(KeyEvent event) {
		int key = event.key();
		boolean ctrl = event.hasControlDown(), shift = event.hasShiftDown();
		Minecraft mc = Minecraft.getInstance();
		if (ctrl) {
			switch (key) {
				case GLFW.GLFW_KEY_A -> {
					anchor = 0;
					caret = text.length();
					return true;
				}
				case GLFW.GLFW_KEY_C -> {
					if (selecting()) mc.keyboardHandler.setClipboard(text.substring(from(), to()));
					return true;
				}
				case GLFW.GLFW_KEY_X -> {
					if (selecting()) {
						mc.keyboardHandler.setClipboard(text.substring(from(), to()));
						erase();
					}
					return true;
				}
				case GLFW.GLFW_KEY_V -> {
					String clip = mc.keyboardHandler.getClipboard();
					if (clip != null && !clip.isEmpty()) type(clip);
					return true;
				}
				default -> {
				}
			}
		}
		switch (key) {
			case GLFW.GLFW_KEY_LEFT -> {
				if (selecting() && !shift && !ctrl) caret = anchor = from();
				else move(ctrl ? wordBack(caret) : caret == 0 ? 0 : text.offsetByCodePoints(caret, -1), shift);
				return true;
			}
			case GLFW.GLFW_KEY_RIGHT -> {
				if (selecting() && !shift && !ctrl) caret = anchor = to();
				else move(ctrl ? wordForward(caret) : next(caret), shift);
				return true;
			}
			case GLFW.GLFW_KEY_HOME -> {
				move(0, shift);
				return true;
			}
			case GLFW.GLFW_KEY_END -> {
				move(text.length(), shift);
				return true;
			}
			case GLFW.GLFW_KEY_BACKSPACE -> {
				if (!selecting() && caret > 0) anchor = ctrl ? wordBack(caret) : text.offsetByCodePoints(caret, -1);
				erase();
				return true;
			}
			case GLFW.GLFW_KEY_DELETE -> {
				if (!selecting() && caret < text.length()) anchor = ctrl ? wordForward(caret) : next(caret);
				erase();
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	private void erase() {
		if (!selecting()) return;
		int a = from();
		text = text.substring(0, a) + text.substring(to());
		caret = anchor = a;
		changed = net.minecraft.util.Util.getMillis();
	}

	private void move(int to, boolean keepAnchor) {
		caret = to;
		if (!keepAnchor) anchor = to;
	}

	private int wordBack(int i) {
		while (i > 0 && text.charAt(i - 1) == ' ') i--;
		while (i > 0 && text.charAt(i - 1) != ' ') i--;
		return i;
	}

	private int wordForward(int i) {
		while (i < text.length() && text.charAt(i) == ' ') i++;
		while (i < text.length() && text.charAt(i) != ' ') i++;
		return i;
	}

	/** Puts the cursor where a click at this x landed, for a box drawn from boxX with this width. */
	public void click(Font font, int boxX, int boxW, double mouseX, boolean shift) {
		double rel = mouseX - (boxX + 6);
		int i = scroll, end = visibleEnd(font, boxW);
		while (i < end && width(font, text.substring(scroll, next(i))) - width(font, text.substring(i, next(i))) / 2f < rel) i = next(i);
		move(i, shift);
	}

	private int visibleEnd(Font font, int boxW) {
		int end = scroll;
		while (end < text.length() && width(font, text.substring(scroll, next(end))) <= boxW - 14) end = next(end);
		return end;
	}

	/** The box's text with its selection and blinking cursor. Call with the box's inside width, 6 pixels in from x. */
	public void draw(net.minecraft.client.gui.GuiGraphicsExtractor g, Font font, int x, int y, int boxW, int color, boolean focused) {
		if (changed != 0 && (!focused || net.minecraft.util.Util.getMillis() - changed > 600)) tidy();
		if (caret < scroll) scroll = caret;
		while (scroll < caret && width(font, text.substring(scroll, caret)) > boxW - 14) scroll = next(scroll);
		int end = visibleEnd(font, boxW);
		if (focused && selecting()) {
			int a = Math.max(from(), scroll), b = Math.min(to(), end);
			if (b > a) {
				int sx = x + 6 + width(font, text.substring(scroll, a)), ex = x + 6 + width(font, text.substring(scroll, b));
				Draw.rect(g, sx, y + 2, ex - sx, 11, 0x663399FF);
			}
		}
		if (emoji) SocialEmoji.draw(g, font, text.substring(scroll, end), x + 6, y + 4, color);
		else Draw.text(g, font, text.substring(scroll, end), x + 6, y + 4, color);
		if (focused && !selecting() && net.minecraft.util.Util.getMillis() / 500 % 2 == 0)
			Draw.rect(g, x + 6 + width(font, text.substring(scroll, Math.min(caret, end))), y + 3, 1, 9, color);
	}
}
