package dev.zenith.ui;

import dev.zenith.Config;
import dev.zenith.core.ServerStats;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.Util;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

/** Small one-line HUD elements, each with its own switch and movable in the HUD editor: ping/TPS, coordinates, clock, session time. */
public final class InfoHuds {
	private static long joinedAt = -1;

	private InfoHuds() {
	}

	public static void init() {
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> joinedAt = Util.getMillis());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> joinedAt = -1);
		Hud.register(new Line("ping", "Ping / TPS", 0.005f, 0.30f, () -> Config.get().hudPing, sample -> {
			int ping = sample ? 42 : ServerStats.ping();
			double tps = sample ? 19.9 : ServerStats.tps();
			String tpsColour = tps < 17 ? "§c" : tps < 19.5 ? "§e" : "§a";
			return "§7Ping §f" + (ping < 0 ? "-" : ping + "ms") + "  §7TPS " + tpsColour + String.format(Locale.ROOT, "%.1f", tps);
		}));
		Hud.register(new Line("coords", "Coordinates", 0.005f, 0.35f, () -> Config.get().hudCoords, sample -> {
			var p = Minecraft.getInstance().player;
			if (sample || p == null) return "§7XYZ §f12 §864 §f-340  §7Facing §fNorth";
			return "§7XYZ §f" + p.getBlockX() + " §8" + p.getBlockY() + " §f" + p.getBlockZ() + "  §7Facing §f" + facing(p.getYRot());
		}));
		Hud.register(new Line("clock", "Clock", 0.005f, 0.40f, () -> Config.get().hudClock, sample -> {
			String pattern = Config.get().hudClockSeconds ? "h:mm:ss a" : "h:mm a";
			return "§7⌚ §f" + LocalTime.now().format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH));
		}));
		Hud.register(new Line("session", "Session time", 0.005f, 0.45f, () -> Config.get().hudSession, sample -> {
			long secs = sample || joinedAt < 0 ? 3725 : (Util.getMillis() - joinedAt) / 1000;
			return "§7Session §f" + (secs >= 3600 ? String.format("%d:%02d:%02d", secs / 3600, secs / 60 % 60, secs % 60)
					: String.format("%d:%02d", secs / 60, secs % 60));
		}));
	}

	/** North, North-East... from a yaw, Minecraft-style (0 faces south). */
	static String facing(float yaw) {
		String[] dirs = {"South", "South-West", "West", "North-West", "North", "North-East", "East", "South-East"};
		int i = Math.floorMod(Math.round(yaw / 45f), 8);
		return dirs[i];
	}

	/** One line of text on a soft pill. */
	private record Line(String id, String name, float defaultX, float defaultY, BooleanSupplier on, Function<Boolean, String> text) implements Hud.Element {
		private boolean shows(boolean sample) {
			if (sample) return true;
			Minecraft mc = Minecraft.getInstance();
			return on.getAsBoolean() && mc.player != null && !mc.options.hideGui && !(mc.screen instanceof HudEditorScreen);
		}

		@Override
		public int[] size(boolean sample) {
			if (!shows(sample)) return null;
			Font font = Minecraft.getInstance().font;
			return new int[]{font.width(text.apply(sample)) + 12, 13};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			int[] s = size(sample);
			if (s == null) return;
			Draw.round(g, x, y, s[0], s[1], 6, 0xC0111319);
			Draw.text(g, Minecraft.getInstance().font, text.apply(sample), x + 6, y + 3, Theme.TEXT);
		}
	}
}
