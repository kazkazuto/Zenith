package dev.zenith.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;

import java.awt.Color;
import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * The color popup: a box of shades for the hue picked (white to the color across, down to black), a hue bar under it and
 * the hex code, which can be typed. Any color can be made. Kept as hue, saturation and brightness while open, so the hue
 * stays put when you drag into grey or black.
 */
public final class ColorPicker {
	public static final int WIDTH = 176, HEIGHT = 154, BOX_H = 100, PAD = 8;

	final String owner;
	final int x, y;
	private final IntConsumer set;
	private final float[] hsb = new float[3];
	private int color;
	/** What's typed in the hex box, while it isn't the color's own code. */
	private String typed;
	/** 1 while dragging in the shade box, 2 on the hue bar. */
	private int dragging;

	private final TextField hexField = new TextField(7).only(c -> "0123456789abcdefABCDEF#".indexOf(c) >= 0);
	private boolean editing;

	/** Shared standalone picker for the social screens, including keyboard and clipboard input. */
	public void drawEditable(GuiGraphicsExtractor g, Font font) {
		g.nextStratum();
		draw(g);
		int hx = x + PAD + 22, hw = WIDTH - PAD * 2 - 22;
		Draw.round(g, hx, hexY(), hw, 16, 5, 0x50000000);
		if (editing) {
			Draw.roundOutline(g, hx, hexY(), hw, 16, 5, parse(hexField.text()) == null ? Theme.BAD : 0x60FFFFFF);
			hexField.draw(g, font, hx, hexY(), hw, Theme.TEXT, true);
		} else Draw.text(g, font, hex(color), hx + 6, hexY() + 4, Theme.TEXT);
	}

	public void clickEditable(Font font, double mx, double my) {
		if (overHex(mx, my)) {
			if (!editing) {
				hexField.set(hex(color));
				hexField.selectAll();
			} else hexField.click(font, x + PAD + 22, WIDTH - PAD * 2 - 22, mx, TextField.shiftHeld());
			editing = true;
		} else {
			editing = false;
			stopTyping();
			press(mx, my);
		}
	}

	public void key(KeyEvent event) {
		if (editing && hexField.key(event)) type(hexField.text());
	}

	public void input(String text) {
		if (!editing) return;
		hexField.type(text);
		type(hexField.text());
	}

	public ColorPicker(String owner, int x, int y, int current, IntConsumer set) {
		this.owner = owner;
		this.x = x;
		this.y = y;
		this.set = set;
		show(current);
	}

	private void show(int c) {
		color = 0xFF000000 | c;
		Color.RGBtoHSB(color >> 16 & 0xFF, color >> 8 & 0xFF, color & 0xFF, hsb);
	}

	public static String hex(int color) {
		return String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF);
	}

	/** The color a typed code stands for ("#FCBA03", "fcba03" or "#FB0"), or null. */
	static Integer parse(String text) {
		String s = text.trim();
		if (s.startsWith("#")) s = s.substring(1);
		if (!s.matches("[0-9a-fA-F]{3}|[0-9a-fA-F]{6}")) return null;
		if (s.length() == 3) s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
		return 0xFF000000 | Integer.parseInt(s, 16);
	}

	String text() {
		return typed != null ? typed : hex(color);
	}

	void type(String text) {
		typed = text;
		Integer c = parse(text);
		if (c == null) return;
		show(c);
		set.accept(color);
	}

	void stopTyping() {
		typed = null;
	}

	int hexY() {
		return y + HEIGHT - PAD - 16;
	}

	public boolean over(double mx, double my) {
		return Draw.inside(mx, my, x, y, WIDTH, HEIGHT);
	}

	boolean overHex(double mx, double my) {
		return Draw.inside(mx, my, x + PAD + 22, hexY(), WIDTH - PAD * 2 - 22, 16);
	}

	void press(double mx, double my) {
		int barY = y + PAD + BOX_H + 7;
		if (Draw.inside(mx, my, x + PAD - 3, y + PAD - 3, WIDTH - PAD * 2 + 6, BOX_H + 5)) dragging = 1;
		else if (Draw.inside(mx, my, x + PAD - 3, barY - 3, WIDTH - PAD * 2 + 6, 13)) dragging = 2;
		else dragging = 0;
		drag(mx, my);
	}

	public void drag(double mx, double my) {
		if (dragging == 0) return;
		int w = WIDTH - PAD * 2;
		float across = (float) Math.clamp((mx - x - PAD) / (double) w, 0, 1);
		if (dragging == 1) {
			hsb[1] = across;
			hsb[2] = 1f - (float) Math.clamp((my - y - PAD) / (double) BOX_H, 0, 1);
		} else hsb[0] = Math.min(across, 0.999f);
		color = 0xFF000000 | Color.HSBtoRGB(hsb[0], hsb[1], hsb[2]);
		typed = null;
		set.accept(color);
	}

	public void release() {
		dragging = 0;
	}

	/** Everything but the hex box, which the menu draws as one of its own text boxes. */
	void draw(GuiGraphicsExtractor g) {
		int w = WIDTH - PAD * 2, bx = x + PAD, by = y + PAD;
		Draw.round(g, x - 2, y - 1, WIDTH + 4, HEIGHT + 4, 9, 0x50000000);
		Draw.round(g, x, y, WIDTH, HEIGHT, 8, 0xFF16181F);
		Draw.roundOutline(g, x, y, WIDTH, HEIGHT, 8, 0x30FFFFFF);
		for (int i = 0; i < w; i++)
			g.fillGradient(bx + i, by, bx + i + 1, by + BOX_H, 0xFF000000 | Color.HSBtoRGB(hsb[0], i / (float) (w - 1), 1f), 0xFF000000);
		int barY = by + BOX_H + 7;
		for (int i = 0; i < w; i++) Draw.rect(g, bx + i, barY, 1, 7, 0xFF000000 | Color.HSBtoRGB(i / (float) w, 1f, 1f));
		int sx = bx + Math.round(hsb[1] * (w - 1)), sy = by + Math.round((1f - hsb[2]) * (BOX_H - 1));
		Draw.circle(g, sx, sy, 5, 0xFFFFFFFF);
		Draw.circle(g, sx, sy, 3, color);
		int hx = bx + Math.round(hsb[0] * (w - 1));
		Draw.circle(g, hx, barY + 3, 6, 0xFFFFFFFF);
		Draw.circle(g, hx, barY + 3, 4, 0xFF000000 | Color.HSBtoRGB(hsb[0], 1f, 1f));
		Draw.round(g, bx, hexY(), 16, 16, 5, color);
	}
}
