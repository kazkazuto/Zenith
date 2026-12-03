package dev.zenith.ui;

import dev.zenith.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag Zenith's HUD elements where you want them. Right-click one to put it back where it started. */
public final class HudEditorScreen extends Screen {
	private final Screen parent;
	private Hud.Element dragging;
	private int grabX, grabY;

	public HudEditorScreen(Screen parent) {
		super(Component.literal("Zenith HUD"));
		this.parent = parent;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		Draw.rect(g, 0, 0, width, height, 0x66000000);
		// A faint grid, to line things up by.
		for (int x = 0; x < width; x += 20) Draw.rect(g, x, 0, 1, height, 0x10FFFFFF);
		for (int y = 0; y < height; y += 20) Draw.rect(g, 0, y, width, 1, 0x10FFFFFF);
		Draw.textCentered(g, font, "Drag to move · right-click to reset · Esc when done", width / 2, height / 2 - 4, Theme.MUTED);

		for (Hud.Element e : Hud.elements()) {
			if (!e.available()) continue;
			int[] s = e.size(true);
			if (s == null) continue;
			int[] at = Hud.place(e, s[0], s[1], width, height);
			e.draw(g, at[0], at[1], true);
			boolean over = dragging == e || Draw.inside(mouseX, mouseY, at[0] - 2, at[1] - 2, s[0] + 4, s[1] + 4);
			Draw.roundOutline(g, at[0] - 2, at[1] - 2, s[0] + 4, s[1] + 4, 3, over ? Theme.accent(at[0], at[1]) : 0x60FFFFFF);
			Draw.text(g, font, e.name(), at[0], at[1] + s[1] + 4 > height - 10 ? at[1] - 12 : at[1] + s[1] + 4, over ? Theme.TEXT : Theme.FAINT);
		}
	}

	private Hud.Element under(double mx, double my) {
		for (Hud.Element e : Hud.elements()) {
			if (!e.available()) continue;
			int[] s = e.size(true);
			if (s == null) continue;
			int[] at = Hud.place(e, s[0], s[1], width, height);
			if (Draw.inside(mx, my, at[0] - 2, at[1] - 2, s[0] + 4, s[1] + 4)) return e;
		}
		return null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		Hud.Element e = under(event.x(), event.y());
		if (e == null) return super.mouseClicked(event, doubleClick);
		if (event.button() == 1) {
			Hud.reset(e);
			return true;
		}
		int[] s = e.size(true);
		int[] at = Hud.place(e, s[0], s[1], width, height);
		dragging = e;
		grabX = (int) event.x() - at[0];
		grabY = (int) event.y() - at[1];
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging == null) return super.mouseDragged(event, dx, dy);
		Hud.move(dragging, (int) event.x() - grabX, (int) event.y() - grabY, width, height);
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		dragging = null;
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		Config.save();
		if (minecraft != null) minecraft.setScreen(parent);
	}
}
