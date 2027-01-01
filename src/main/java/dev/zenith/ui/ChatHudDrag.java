package dev.zenith.ui;

import dev.zenith.Config;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Moves the HUDs on screen while chat is open. A click still does what it always did in chat: only pulling a HUD a few
 * pixels picks it up.
 */
public final class ChatHudDrag {
	private static final int START = 3;

	private static Hud.Element held;
	private static boolean moving;
	private static double pressX, pressY;
	private static int grabX, grabY, guideX = -1, guideY = -1;

	private ChatHudDrag() {
	}

	/** Registered after everything else that takes clicks in chat, so tabs, emojis and buttons come first. */
	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			letGo();
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
				press(click);
				return true;
			});
			ScreenMouseEvents.allowMouseDrag(screen).register((s, click, dx, dy) -> !drag(s, click));
			ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> !letGo());
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> draw(s, g, mx, my));
			ScreenEvents.remove(screen).register(s -> letGo());
		});
	}

	private static void press(MouseButtonEvent click) {
		letGo();
		if (!Config.get().hudChatDrag || click.button() != 0) return;
		held = at(click.x(), click.y());
		if (held == null) return;
		int[] b = Hud.drawn().get(held);
		pressX = click.x();
		pressY = click.y();
		grabX = (int) pressX - b[0];
		grabY = (int) pressY - b[1];
	}

	private static boolean drag(Screen s, MouseButtonEvent click) {
		int[] b = held == null ? null : Hud.drawn().get(held);
		if (b == null) return moving;
		if (!moving && Math.abs(click.x() - pressX) < START && Math.abs(click.y() - pressY) < START) return false;
		moving = true;
		int x = (int) click.x() - grabX, y = (int) click.y() - grabY;
		guideX = guideY = -1;
		if (!click.hasShiftDown()) {
			List<int[]> others = new ArrayList<>();
			for (Map.Entry<Hud.Element, int[]> e : Hud.drawn().entrySet()) if (e.getKey() != held) others.add(e.getValue());
			int[] to = HudEditorScreen.snapped(x, y, b[2], b[3], s.width, s.height, others);
			x = to[0];
			guideX = to[1];
			y = to[2];
			guideY = to[3];
		}
		Hud.move(held, x, y, b[2], b[3], s.width, s.height);
		return true;
	}

	/** Puts it down; whether one had been moved. */
	private static boolean letGo() {
		boolean moved = moving;
		held = null;
		moving = false;
		guideX = guideY = -1;
		if (moved) Config.save();
		return moved;
	}

	private static void draw(Screen s, GuiGraphicsExtractor g, int mx, int my) {
		if (!Config.get().hudChatDrag) return;
		Hud.Element e = moving ? held : at(mx, my);
		int[] b = e == null ? null : Hud.drawn().get(e);
		if (b == null) return;
		int accent = Theme.accent(b[0], b[1]);
		if (guideX >= 0) Draw.rect(g, Math.min(guideX, s.width - 1), 0, 1, s.height, accent);
		if (guideY >= 0) Draw.rect(g, 0, Math.min(guideY, s.height - 1), s.width, 1, accent);
		Draw.roundOutline(g, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4, 3, moving ? accent : accent & 0xFFFFFF | 0x80000000);
	}

	/** The one drawn on top there. */
	private static Hud.Element at(double mx, double my) {
		Hud.Element found = null;
		for (Map.Entry<Hud.Element, int[]> e : Hud.drawn().entrySet()) {
			int[] b = e.getValue();
			if (Draw.inside(mx, my, b[0], b[1], b[2], b[3])) found = e.getKey();
		}
		return found;
	}
}
