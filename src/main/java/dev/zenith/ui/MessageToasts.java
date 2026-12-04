package dev.zenith.ui;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/**
 * Cards in the bottom right when a Zenith friend messages you. They show in the game and over any menu; wherever the
 * mouse is free (a menu, or chat open) clicking one opens that chat.
 */
public final class MessageToasts {
	private static final long SHOW_MS = 6000, IN_MS = 240, OUT_MS = 300;
	private static final int W = 178, H = 38, GAP = 6, MARGIN = 10, MAX = 3;

	private record Toast(String uuid, String name, String text, long at) {
	}

	private static final List<Toast> TOASTS = new ArrayList<>();

	private MessageToasts() {
	}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> draw(g, mx, my, true));
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> !click(s.width, s.height, event.x(), event.y()));
		});
	}

	public static void push(String uuid, String name, String text) {
		synchronized (TOASTS) {
			TOASTS.removeIf(t -> t.uuid.equals(uuid));
			TOASTS.add(new Toast(uuid, name, text, Util.getMillis()));
			while (TOASTS.size() > MAX) TOASTS.remove(0);
		}
	}

	/** Chat and menus both free the mouse; this is the game HUD's draw, without a pointer. */
	public static void drawHud(GuiGraphicsExtractor g) {
		if (Minecraft.getInstance().screen != null) return; // screens draw their own copy
		draw(g, -1, -1, false);
	}

	private static float life(Toast t) {
		long age = Util.getMillis() - t.at;
		if (age < IN_MS) return Anim.out(age / (float) IN_MS);
		if (age > SHOW_MS) return Math.max(0f, 1f - (age - SHOW_MS) / (float) OUT_MS);
		return 1f;
	}

	private static void draw(GuiGraphicsExtractor g, int mx, int my, boolean mouse) {
		Font font = Minecraft.getInstance().font;
		long now = Util.getMillis();
		synchronized (TOASTS) {
			TOASTS.removeIf(t -> now - t.at > SHOW_MS + OUT_MS);
			int y = g.guiHeight() - MARGIN - H;
			float before = Draw.alpha;
			for (int i = TOASTS.size() - 1; i >= 0; i--) {
				Toast t = TOASTS.get(i);
				float k = life(t);
				int x = g.guiWidth() - MARGIN - W + Math.round((1f - k) * 40);
				boolean hover = mouse && Draw.inside(mx, my, x, y, W, H);
				Draw.alpha = k;
				Draw.round(g, x + 1, y + 2, W, H, 9, 0x40000000);
				Draw.round(g, x, y, W, H, 9, hover ? 0xF2262338 : 0xEE15141F);
				Draw.roundOutline(g, x, y, W, H, 9, hover ? 0x90E879F9 : 0x38FFFFFF);
				// A round badge with the first letter, in the friends' pink.
				Draw.circle(g, x + 20, y + H / 2, 12, 0xFFB44FD6);
				Draw.circle(g, x + 20, y + H / 2, 10, 0xFFE879F9);
				String initial = t.name.isEmpty() ? "?" : t.name.substring(0, 1).toUpperCase();
				Draw.text(g, font, initial, x + 20 - font.width(initial) / 2, y + H / 2 - 4, 0xFF2A0F36);
				Draw.text(g, font, Draw.fit(font, t.name, W - 92), x + 38, y + 7, Theme.TEXT);
				Draw.textRight(g, font, "Zenith", x + W - 8, y + 7, 0xFFE879F9);
				String preview = t.text.replace('\n', ' ');
				Draw.text(g, font, Draw.fit(font, preview, W - 50), x + 38, y + 20, 0xFFA9A8BC);
				// A thin bar that runs out as the card is about to go.
				long age = now - t.at;
				float left = Math.max(0f, 1f - age / (float) SHOW_MS);
				Draw.rect(g, x + 10, y + H - 3, Math.round((W - 20) * left), 1, 0x80E879F9);
				y -= H + GAP;
			}
			Draw.alpha = before;
		}
	}

	private static boolean click(int w, int h, double mx, double my) {
		synchronized (TOASTS) {
			int y = h - MARGIN - H;
			for (int i = TOASTS.size() - 1; i >= 0; i--) {
				Toast t = TOASTS.get(i);
				int x = w - MARGIN - W;
				if (life(t) > 0.5f && Draw.inside((int) mx, (int) my, x, y, W, H)) {
					TOASTS.remove(i);
					ZenithFriendsScreen.openChat(t.uuid);
					return true;
				}
				y -= H + GAP;
			}
		}
		return false;
	}
}
