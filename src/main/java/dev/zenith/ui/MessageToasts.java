package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.feature.Heads;
import dev.zenith.feature.TopBar;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Cards in a corner of your choosing when a Zenith friend messages you. They show in the game and over any menu; wherever the
 * mouse is free (a menu, or chat open) clicking one opens that chat.
 */
public final class MessageToasts {
	private static final long SHOW_MS = 6000, IN_MS = 240, OUT_MS = 300;
	private static final int W = 172, H = 36, GAP = 5, MARGIN = 8, MAX = 3;
	private static final SoundEvent SOUND = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "friend_message"));

	private record Toast(String uuid, String name, String text, long at) {
	}

	private static final List<Toast> TOASTS = new ArrayList<>();

	private record Pending(String uuid, String name, String text) {}
	private static final ArrayDeque<Pending> pending = new ArrayDeque<>();
	private static long nextAt;

	private MessageToasts() {
	}

	public static void init() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> advance(Util.getMillis()));
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> draw(g, mx, my, true));
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> !click(s.width, s.height, event.x(), event.y()));
		});
	}

	/** The worker returns a batch in ID order. Schedule the sound with each card, even for the same sender. */
	public static void push(String uuid, String name, String text) {
		Minecraft.getInstance().execute(() -> {
			Config c = Config.get();
			if (c.friendMessageToasts || c.friendMessageSound) pending.addLast(new Pending(uuid, name, text));
		});
	}

	private static void advance(long now) {
		Config c = Config.get();
		TOASTS.removeIf(t -> now - t.at >= SHOW_MS + OUT_MS);
		if (!c.zenithFriends) {
			pending.clear();
			TOASTS.removeIf(t -> !t.uuid.equals("preview"));
			return;
		}
		if (pending.isEmpty() || now < nextAt || (c.friendMessageToasts && TOASTS.size() >= MAX)) return;
		Pending msg = pending.removeFirst();
		if (c.friendMessageToasts) TOASTS.add(new Toast(msg.uuid, msg.name, msg.text, now));
		sound();
		nextAt = now + 950;
	}

	static void preview() {
		TOASTS.removeIf(t -> t.uuid.equals("preview"));
		TOASTS.add(new Toast("preview", myName(), "Pop-ups show here", Util.getMillis()));
	}

	/** For the preview card: your own name, and so your own head. */
	static String myName() {
		return Minecraft.getInstance().getUser().getName();
	}

	/** The sound of a message arriving, at your volume. */
	public static void sound() {
		Config c = Config.get();
		if (!c.friendMessageSound || c.friendSoundVolume <= 0) return;
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.getSoundManager().play(SimpleSoundInstance.forUI(SOUND, 1f, Math.min(1f, c.friendSoundVolume / 100f))));
	}

	/** Chat and menus both free the mouse; this is the game HUD's draw, without a pointer. */
	public static void drawHud(GuiGraphicsExtractor g) {
		if (Minecraft.getInstance().screen != null) return; // screens draw their own copy
		draw(g, -1, -1, false);
	}

	/** How far in a card is: 0 off the screen, 1 in its place. */
	private static float shown(Toast t) {
		long age = Util.getMillis() - t.at;
		if (age < IN_MS) return Anim.out(age / (float) IN_MS);
		if (age > SHOW_MS) return Math.max(0f, 1f - (age - SHOW_MS) / (float) OUT_MS);
		return 1f;
	}

	/** Where the {@code n}th card from the newest goes on a screen this size: {x, y}. */
	private static int[] spot(int screenW, int screenH, int n, float in) {
		int corner = Config.get().friendToastCorner;
		boolean left = corner == 1 || corner == 3, top = corner >= 2;
		int away = Math.round((1f - in) * (W + MARGIN + 4));
		int x = left ? MARGIN - away : screenW - MARGIN - W + away;
		int y = top ? MARGIN + (TopBar.atTop() ? TopBar.height() : 0) + n * (H + GAP)
				: screenH - MARGIN - H - (TopBar.atBottom() ? TopBar.height() : 0) - n * (H + GAP);
		return new int[]{x, y};
	}

	private static void draw(GuiGraphicsExtractor g, int mx, int my, boolean mouse) {
		if (dev.zenith.feature.Afk.quiet()) return;
		Font font = Minecraft.getInstance().font;
		if (!TOASTS.isEmpty()) g.nextStratum();
		for (int n = 0; n < TOASTS.size(); n++) {
			Toast t = TOASTS.get(TOASTS.size() - 1 - n);
			int[] at = spot(g.guiWidth(), g.guiHeight(), n, shown(t));
			int x = at[0], y = at[1];
			boolean hover = mouse && Draw.inside(mx, my, x, y, W, H);
			Draw.round(g, x + 1, y + 2, W, H, 7, 0x50000000);
			Draw.round(g, x, y, W, H, 7, hover ? 0xFF25232F : 0xF5181720);
			Heads.draw(g, t.name, x + 7, y + 7, H - 14, 0xFFB44FD6);
			int tx = x + H + 1, room = W - H - 8;
			Draw.text(g, font, Draw.fit(font, t.name, room), tx, y + 8, Theme.TEXT);
			SocialEmoji.draw(g, font, SocialEmoji.fit(font, t.text.replace('\n', ' '), room), tx, y + 19, 0xFFA9A8BC);
		}
	}

	private static boolean click(int w, int h, double mx, double my) {
		for (int n = 0; n < TOASTS.size(); n++) {
			Toast t = TOASTS.get(TOASTS.size() - 1 - n);
			int[] at = spot(w, h, n, 1f);
			if (shown(t) > 0.5f && Draw.inside((int) mx, (int) my, at[0], at[1], W, H)) {
				TOASTS.remove(t);
				if (!t.uuid.equals("preview")) ZenithFriendsScreen.openChat(t.uuid);
				return true;
			}
		}
		return false;
	}
}
