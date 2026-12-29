package dev.zenith.ui;

import dev.zenith.feature.ZenithFriends;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

/** Friends, Screenshots and Clips buttons beside the pause menu's main column; Friends carries the unread count. */
public final class PauseButtons {
	private PauseButtons() {
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (!(screen instanceof PauseScreen pause) || !pause.showsPauseMenu()) return;
			// The topmost wide button is Back to Game.
			var main = Screens.getWidgets(screen).stream().filter(w -> w.getWidth() >= 150)
					.min(java.util.Comparator.comparingInt(net.minecraft.client.gui.components.AbstractWidget::getY)).orElse(null);
			int left = main == null ? width - 90 : Math.min(width - 86, main.getX() + main.getWidth() + 4), top = main == null ? 32 : main.getY();
			Screens.getWidgets(screen).add(Button.builder(Component.literal("Friends"), b -> ZenithFriendsScreen.open())
					.bounds(left, top, 82, 20).build());
			Screens.getWidgets(screen).add(Button.builder(Component.literal("Screenshots"), b -> mc.setScreen(new ScreenshotGallery(screen)))
					.bounds(left, top + 24, 82, 20).build());
			Screens.getWidgets(screen).add(Button.builder(Component.literal("Clips"), b -> dev.zenith.feature.clip.ClipGallery.open())
					.bounds(left, top + 48, 82, 20).build());
			ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, delta) -> {
				int unread = ZenithFriends.unreadTotal();
				if (unread == 0) return;
				String text = unread > 99 ? "99+" : String.valueOf(unread);
				int w = Math.max(12, mc.font.width(text) + 6), x = left + 82 - w + 4, y = top - 4;
				g.nextStratum();
				Draw.round(g, x, y, w, 12, 6, 0xFFE5484D);
				Draw.textCentered(g, mc.font, text, x + w / 2, y + 2, 0xFFFFFFFF);
			});
		});
	}
}
