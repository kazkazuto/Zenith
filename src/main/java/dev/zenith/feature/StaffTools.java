package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.Outbox;
import dev.zenith.core.Staff;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudEditorScreen;
import dev.zenith.ui.Theme;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

import java.util.Locale;

/**
 * Tools for DragSim staff (see {@link Staff}); nothing here runs for anyone else.
 * <ul>
 * <li>Vanish status: "VANISHED" on screen while you're vanished, movable in the HUD editor. Set by the server's
 * "You are now vanished. Only staff can see you." and cleared when it says you're visible again.</li>
 * <li>Macro check: runs /macrocheck classic once each time you join an instance that isn't the hub (the End, the
 * Rift, the Crypts, a dungeon...).</li>
 * </ul>
 */
public final class StaffTools {
	public static final String VANISHED = "You are now vanished. Only staff can see you.";

	private static boolean vanished;
	private static long vanishedAt;
	/** The world last checked for a macro check, so each instance gets one. */
	private static Object checkedLevel;
	private static Object joinedLevel;
	private static long joinedAt;

	private StaffTools() {
	}

	public static boolean vanished() {
		return vanished;
	}

	public static void init() {
		Chat.listen(line -> {
			if (!Staff.is()) return;
			String t = line.text().trim();
			if (Chat.fromPlayer(t) && !t.equals(VANISHED)) return; // a player typing it doesn't count
			if (t.equals(VANISHED)) {
				if (!vanished) Toasts.show("§dVanished", 0xFFE879F9);
				vanished = true;
				vanishedAt = Util.getMillis();
				return;
			}
			String l = t.toLowerCase(Locale.ROOT);
			if (vanished && (l.startsWith("you are no longer vanished") || l.startsWith("you are now visible") || l.startsWith("you are now unvanished")
					|| l.startsWith("you are no longer in vanish") || l.startsWith("you have unvanished"))) {
				vanished = false;
				Toasts.show("§7No longer vanished", false);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			vanished = false;
			checkedLevel = null;
			joinedLevel = null;
		});
		ClientTickEvents.END_CLIENT_TICK.register(StaffTools::tick);
		Hud.register(new VanishHud());
	}

	/** Once the area of a newly joined world is known: a macro check, unless it's the hub. */
	private static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null) return;
		if (mc.level != joinedLevel) {
			joinedLevel = mc.level;
			joinedAt = Util.getMillis();
		}
		if (!Config.get().macroCheck || !Staff.is() || checkedLevel == mc.level) return;
		Area.Place place = Area.place();
		// The sidebar takes a moment to arrive; give up on a world that never says where it is.
		if (place == Area.Place.UNKNOWN) {
			if (Util.getMillis() - joinedAt > 15_000) checkedLevel = mc.level;
			return;
		}
		checkedLevel = mc.level;
		if (place == Area.Place.HUB) return;
		Outbox.send("/macrocheck classic");
	}

	/** "VANISHED", with how long for. */
	private static final class VanishHud implements Hud.Element {
		@Override
		public String id() {
			return "vanish";
		}

		@Override
		public String name() {
			return "Vanish status";
		}

		@Override
		public float defaultX() {
			return 0.43f;
		}

		@Override
		public float defaultY() {
			return 0.08f;
		}

		@Override
		public boolean available() {
			return Staff.is();
		}

		private boolean shows(boolean sample) {
			Minecraft mc = Minecraft.getInstance();
			if (sample) return Staff.is();
			return vanished && Config.get().vanishHud && Staff.is() && !mc.options.hideGui && !(mc.screen instanceof HudEditorScreen);
		}

		private String line(boolean sample) {
			long secs = sample ? 83 : (Util.getMillis() - vanishedAt) / 1000;
			return String.format("%d:%02d", secs / 60, secs % 60);
		}

		@Override
		public int[] size(boolean sample) {
			if (!shows(sample)) return null;
			if (!sample && dev.zenith.ui.ArrayListHud.shows("vanish")) return null; // the array list shows it instead
			Font font = Minecraft.getInstance().font;
			return new int[]{Math.round(font.width("VANISHED") * 1.25f) + font.width(line(sample)) + 30, 20};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			int[] s = size(sample);
			if (s == null) return;
			Font font = Minecraft.getInstance().font;
			int pink = 0xFFE879F9;
			Draw.round(g, x, y, s[0], s[1], 6, 0xD9140A1A);
			Draw.roundOutline(g, x, y, s[0], s[1], 6, pink);
			// The dot flashes with the timer: bright as each second ticks over, fading through the second.
			long since = sample ? Util.getMillis() : Util.getMillis() - vanishedAt;
			float t = (since % 1000) / 1000f;
			float pulse = 0.3f + 0.7f * (1f - t) * (1f - t);
			Draw.circle(g, x + 9, y + 10, 3, dev.zenith.ui.Anim.withAlpha(pink, pulse));
			Draw.textScaled(g, font, "VANISHED", x + 16, y + 5, 1.25f, pink);
			Draw.text(g, font, line(sample), x + s[0] - 8 - font.width(line(sample)), y + 6, Theme.MUTED);
		}
	}
}
