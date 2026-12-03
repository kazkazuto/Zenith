package dev.zenith.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** A small "are you sure" box over the game: a title, a few lines, and two buttons. */
public final class WarnScreen extends Screen {
	private final String heading, yes, no;
	private final List<String> lines;
	private final Runnable onYes;
	private int bx, by, bw = 250, bh;

	public WarnScreen(String heading, List<String> lines, String yes, String no, Runnable onYes) {
		super(Component.literal(heading));
		this.heading = heading;
		this.lines = lines;
		this.yes = yes;
		this.no = no;
		this.onYes = onYes;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		super.extractRenderState(g, mx, my, partialTick);
		List<String> seqs = new java.util.ArrayList<>();
		for (String l : lines) seqs.addAll(wrap(l, bw - 28));
		bh = 56 + seqs.size() * 11 + 14;
		bx = (width - bw) / 2;
		by = (height - bh) / 2;
		Draw.round(g, bx, by, bw, bh, 8, Theme.PANEL);
		Draw.roundOutline(g, bx, by, bw, bh, 8, Theme.accent(bx, by));
		Draw.text(g, font, heading, bx + 14, by + 12, Theme.TEXT);
		int y = by + 28;
		for (String s : seqs) {
			Draw.text(g, font, s, bx + 14, y, Theme.MUTED);
			y += 11;
		}
		int bwid = (bw - 14 * 2 - 6) / 2, byy = by + bh - 28;
		button(g, mx, my, bx + 14, byy, bwid, no, false);
		button(g, mx, my, bx + 14 + bwid + 6, byy, bwid, yes, true);
	}

	private List<String> wrap(String text, int w) {
		List<String> out = new java.util.ArrayList<>();
		StringBuilder cur = new StringBuilder();
		for (String word : text.split(" ")) {
			String next = cur.length() == 0 ? word : cur + " " + word;
			if (font.width(next) > w && cur.length() > 0) {
				out.add(cur.toString());
				cur = new StringBuilder(word);
			} else cur = new StringBuilder(next);
		}
		out.add(cur.toString());
		return out;
	}

	private void button(GuiGraphicsExtractor g, int mx, int my, int x, int y, int w, String label, boolean primary) {
		boolean hover = Draw.inside(mx, my, x, y, w, 18);
		int base = primary ? Theme.accent(x, y) : Theme.FIELD;
		Draw.round(g, x, y, w, 18, 5, hover ? (primary ? Anim.lerpColor(base, 0xFFFFFFFF, 0.2f) : Theme.FIELD_HOVER) : base);
		Draw.textCentered(g, font, label, x + w / 2, y + 5, primary || hover ? 0xFFFFFFFF : Theme.MUTED);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int bwid = (bw - 14 * 2 - 6) / 2, byy = by + bh - 28;
		if (Draw.inside(event.x(), event.y(), bx + 14 + bwid + 6, byy, bwid, 18)) {
			onClose();
			onYes.run();
			return true;
		}
		if (Draw.inside(event.x(), event.y(), bx + 14, byy, bwid, 18)) {
			onClose();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) {
			onClose();
			onYes.run();
			return true;
		}
		return super.keyPressed(event);
	}
}
