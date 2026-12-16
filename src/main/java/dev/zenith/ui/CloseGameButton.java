package dev.zenith.ui;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

/** A "Close game" button at the top right of the pause menu. It asks first, then shuts down the normal way. */
public final class CloseGameButton {
	private CloseGameButton() {
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			// The pause menu proper, not the bare "game paused" screen.
			if (!(screen instanceof PauseScreen pause) || !pause.showsPauseMenu()) return;
			Screens.getWidgets(screen).add(Button.builder(Component.literal("Close game"), b -> mc.setScreen(new ConfirmScreen(yes -> {
				if (yes) mc.stop();
				else mc.setScreen(screen);
			}, Component.literal("Close the game?"), Component.literal("Minecraft saves and shuts down."))))
					.bounds(width - 90, 8, 82, 20).build());
		});
	}
}
