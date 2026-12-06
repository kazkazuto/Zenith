package dev.zenith.arcade;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** One arcade game, drawn into a box and fed input by the arcade screen. */
public interface Game {
	String title();

	/** Draws a frame into the box (x, y, w, h). {@code dt} is seconds since the last frame. */
	void render(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, float dt);

	default boolean key(int key) {
		return false;
	}

	default boolean chr(int codePoint) {
		return false;
	}

	default boolean click(double mx, double my, int button) {
		return false;
	}

	default boolean release(double mx, double my, int button) {
		return false;
	}

	default boolean scroll(double mx, double my, double amount) {
		return false;
	}

	/** Leaving the game (saves progress). */
	default void close() {
	}
}
