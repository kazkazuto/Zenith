package dev.zenith.ui;

import dev.zenith.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Drag Zenith's HUD elements where you want them and scroll over one to resize it. Right-click one to put it back as it started. */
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
		Draw.textCentered(g, font, "Drag to move · scroll to resize · right-click to reset · Esc when done", width / 2, height / 2 - 4, Theme.MUTED);

		for (Hud.Element e : Hud.elements()) {
			if (!e.available()) continue;
			int[] b = Hud.draw(g, e, true);
			if (b == null) continue;
			boolean over = dragging == e || Draw.inside(mouseX, mouseY, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4);
			Draw.roundOutline(g, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4, 3, over ? Theme.accent(b[0], b[1]) : 0x60FFFFFF);
			String label = e.name() + (Math.abs(Hud.scale(e) - 1f) > 0.001f ? " · " + Math.round(Hud.scale(e) * 100) + "%" : "");
			Draw.text(g, font, label, b[0], b[1] + b[3] + 4 > height - 10 ? b[1] - 12 : b[1] + b[3] + 4, over ? Theme.TEXT : Theme.FAINT);
		}
	}

	private Hud.Element under(double mx, double my) {
		for (Hud.Element e : Hud.elements()) {
			if (!e.available()) continue;
			int[] b = Hud.box(e, true, width, height);
			if (b != null && Draw.inside(mx, my, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4)) return e;
		}
		return null;
	}

	/** Scrolling over an element makes it bigger (up) or smaller (down). */
	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		Hud.Element e = under(mx, my);
		if (e == null || dy == 0) return super.mouseScrolled(mx, my, dx, dy);
		Hud.resize(e, dy > 0 ? 1 : -1);
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		Hud.Element e = under(event.x(), event.y());
		if (e == null) return super.mouseClicked(event, doubleClick);
		if (event.button() == 1) {
			Hud.reset(e);
			return true;
		}
		int[] b = Hud.box(e, true, width, height);
		dragging = e;
		grabX = (int) event.x() - b[0];
		grabY = (int) event.y() - b[1];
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
