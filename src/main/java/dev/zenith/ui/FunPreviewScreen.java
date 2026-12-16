package dev.zenith.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The menu steps aside so a joke plays over the game; click to play it again, Esc to go back. */
public final class FunPreviewScreen extends Screen {
	private final Screen parent;
	private final Runnable play, stop;
	private boolean started;

	public FunPreviewScreen(Screen parent, Runnable play, Runnable stop) {
		super(Component.literal("Preview"));
		this.parent = parent;
		this.play = play;
		this.stop = stop;
	}

	@Override
	protected void init() {
		if (!started) {
			started = true;
			play.run();
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		String hint = "Click: play again   ·   Esc: back to menu";
		int w = font.width(hint) + 16, x = (width - w) / 2, y = height - 22;
		Draw.round(g, x, y, w, 16, 5, 0xB0101014);
		Draw.textCentered(g, font, hint, width / 2, y + 4, 0xFFE6E6EE);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		play.run();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 256) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		stop.run();
		minecraft.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
