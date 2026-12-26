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
		text = s.length() > max ? s.substring(0, max) : s;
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
		int room = max - (text.length() - (to() - from()));
		if (room <= 0 || in.isEmpty()) return;
		if (in.length() > room) in = in.substring(0, room);
		text = text.substring(0, from()) + in + text.substring(to());
		caret = anchor = from() + in.length();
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
				else move(ctrl ? wordBack(caret) : Math.max(0, caret - 1), shift);
				return true;
			}
			case GLFW.GLFW_KEY_RIGHT -> {
				if (selecting() && !shift && !ctrl) caret = anchor = to();
				else move(ctrl ? wordForward(caret) : Math.min(text.length(), caret + 1), shift);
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
				if (!selecting() && caret > 0) anchor = ctrl ? wordBack(caret) : caret - 1;
				erase();
				return true;
			}
			case GLFW.GLFW_KEY_DELETE -> {
				if (!selecting() && caret < text.length()) anchor = ctrl ? wordForward(caret) : caret + 1;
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
		while (i < end && font.width(text.substring(scroll, i + 1)) - (font.width(text.substring(i, i + 1)) / 2f) < rel) i++;
		move(i, shift);
	}

	private int visibleEnd(Font font, int boxW) {
		int end = scroll;
		while (end < text.length() && font.width(text.substring(scroll, end + 1)) <= boxW - 14) end++;
		return end;
	}

	/** The box's text with its selection and blinking cursor. Call with the box's inside width, 6 pixels in from x. */
	public void draw(net.minecraft.client.gui.GuiGraphicsExtractor g, Font font, int x, int y, int boxW, int color, boolean focused) {
		if (caret < scroll) scroll = caret;
		while (scroll < caret && font.width(text.substring(scroll, caret)) > boxW - 14) scroll++;
		int end = visibleEnd(font, boxW);
		if (focused && selecting()) {
			int a = Math.max(from(), scroll), b = Math.min(to(), end);
			if (b > a) {
				int sx = x + 6 + font.width(text.substring(scroll, a)), ex = x + 6 + font.width(text.substring(scroll, b));
				Draw.rect(g, sx, y + 2, ex - sx, 11, 0x663399FF);
			}
		}
		Draw.text(g, font, text.substring(scroll, end), x + 6, y + 4, color);
		if (focused && !selecting() && net.minecraft.util.Util.getMillis() / 500 % 2 == 0)
			Draw.rect(g, x + 6 + font.width(text.substring(scroll, Math.min(caret, end))), y + 3, 1, 9, color);
	}
}
