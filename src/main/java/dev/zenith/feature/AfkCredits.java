package dev.zenith.feature;

import com.google.gson.Gson;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.Chat;
import dev.zenith.feature.price.Tracker;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.ui.Draw;
import dev.zenith.ui.FriendsScreen;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The Dragon Loot Credits /afk has paid out, by dragon, since the game started and in all. Listed beside the /afk menu. */
public final class AfkCredits {
	private static final Pattern REWARD = Pattern.compile("^AFK REWARD! You earned ([\\d,]+) (.+?) Dragon Loot Credits?!");
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith/afk-credits.json");
	private static final Gson GSON = new Gson();
	private static final int WIDEST = 132, NARROWEST = 100, ROW = 12;
	/** The list's width, and whether dragons without a credit are listed too: a small window has no room for either. */
	private static int W = WIDEST;
	private static boolean all = true;

	/** What was earned over some time AFK. */
	static final class Tally {
		Map<String, Integer> credits = new LinkedHashMap<>();
		long ms;

		int total() {
			return credits.values().stream().mapToInt(Integer::intValue).sum();
		}
	}

	/** The dragons a credit is known to come from, in the order they're listed; any other is added below when it's earned. */
	private enum Dragon {
		YOUNG("Young", 0xFFE8E8F0), OLD("Old", 0xFFD8C8A0), PROTECTOR("Protector", 0xFF9AA0AE), STRONG("Strong", 0xFFFF6B6B), WISE("Wise", 0xFF62D8F2),
		UNSTABLE("Unstable", 0xFFB06BFF), SUPERIOR("Superior", 0xFFFFD34D), BERSERK("Berserk", 0xFFFF8A3D), ARCANE("Arcane", 0xFFFF7AD9), GOLDEN("Golden", 0xFFFFAA00);

		final String shown;
		final int color;

		Dragon(String shown, int color) {
			this.shown = shown;
			this.color = color;
		}
	}

	private static final Tally session = new Tally();
	private static Tally lifetime = new Tally();
	private static boolean showLifetime, dirty;
	private static long lastTick, saveAt;

	private AfkCredits() {
	}

	static void init() {
		load();
		Chat.listen(line -> {
			if (!Chat.fromPlayer(line.text())) heard(line.text());
		});
		ClientTickEvents.END_CLIENT_TICK.register(AfkCredits::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> save());
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!Afk.isMenu(screen)) return;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (Config.get().afkCredits) draw(g, place(s)[0], place(s)[1], mx, my);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) ->
					!Config.get().afkCredits || !click(place(s)[0], place(s)[1], click.x(), click.y()));
		});
	}

	static boolean heard(String text) {
		Matcher m = REWARD.matcher(text);
		if (!m.find()) return false;
		int count = Integer.parseInt(m.group(1).replace(",", ""));
		session.credits.merge(m.group(2), count, Integer::sum);
		lifetime.credits.merge(m.group(2), count, Integer::sum);
		dirty = true;
		save();
		return true;
	}

	/** Only time with the /afk menu open counts, as that's all the server pays for. */
	private static void tick(Minecraft mc) {
		long now = System.currentTimeMillis();
		long passed = lastTick == 0 ? 0 : Math.clamp(now - lastTick, 0, 5_000);
		lastTick = now;
		if (mc.player == null || !Afk.isMenu(mc.screen)) {
			if (dirty) save();
			return;
		}
		session.ms += passed;
		lifetime.ms += passed;
		dirty = true;
		if (now >= saveAt) save();
	}

	private static void load() {
		if (!Files.exists(FILE)) return;
		try {
			Tally saved = GSON.fromJson(Files.readString(FILE), Tally.class);
			if (saved != null && saved.credits != null) {
				saved.credits.values().removeIf(n -> n == null || n < 0);
				saved.ms = Math.max(0, saved.ms);
				lifetime = saved;
			}
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Couldn't read {}", FILE, e);
		}
	}

	private static void save() {
		saveAt = System.currentTimeMillis() + 60_000;
		if (!dirty || dev.zenith.testmode.TestMode.running()) return;
		dirty = false;
		try {
			Tracker.writeSaved(FILE, GSON.toJson(lifetime));
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't save {}", FILE, e);
		}
	}

	// ── the list ──────────────────────────────────────────────────────────────

	private static Tally shown() {
		return showLifetime ? lifetime : session;
	}

	private static List<String> names() {
		List<String> out = new ArrayList<>();
		for (Dragon d : Dragon.values()) if (all || shown().credits.containsKey(d.shown)) out.add(d.shown);
		for (String other : shown().credits.keySet()) if (!out.contains(other)) out.add(other);
		return out;
	}

	private static int height() {
		return 42 + names().size() * ROW + 34;
	}

	/** Left of the menu, as wide as there's room for. */
	private static int[] place(Screen screen) {
		int left = ((ContainerScreenAccess) screen).zenith$leftPos();
		W = Math.clamp(left - 10, NARROWEST, WIDEST);
		all = screen.height >= 300;
		int x = Math.max(2, left - W - 6);
		return new int[]{x, Math.max(2, (screen.height - height()) / 2)};
	}

	private static void draw(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
		Font font = Minecraft.getInstance().font;
		int h = height();
		FriendsScreen.sidePanel(g, x, y, W, h, false);
		int accent = FriendsScreen.accent(x, y);
		Draw.text(g, font, "Dragon credits", x + 8, y + 8, Theme.TEXT);
		int half = (W - 20) / 2;
		for (int i = 0; i < 2; i++) {
			boolean on = showLifetime == (i == 1);
			int tx = x + 8 + i * (half + 4);
			Draw.round(g, tx, y + 21, half, 15, 5, on ? accent : Draw.inside(mx, my, tx, y + 21, half, 15) ? 0x45FFFFFF : 0x6607101E);
			Draw.textCentered(g, font, i == 0 ? "Session" : "Lifetime", tx + half / 2, y + 25, on ? 0xFF101424 : Theme.TEXT);
		}
		Tally tally = shown();
		int at = y + 42;
		for (String name : names()) {
			int count = tally.credits.getOrDefault(name, 0);
			int color = 0xFFFFFFFF;
			for (Dragon d : Dragon.values()) if (d.shown.equals(name)) color = d.color;
			Draw.round(g, x + 9, at + 1, 5, 5, 2, color);
			Draw.text(g, font, Draw.fit(font, name, W - 60), x + 19, at, count > 0 ? Theme.TEXT : Theme.MUTED);
			Draw.textRight(g, font, String.format(java.util.Locale.ROOT, "%,d", count), x + W - 9, at, count > 0 ? color : Theme.MUTED);
			at += ROW;
		}
		Draw.rect(g, x + 8, at + 2, W - 16, 1, 0x38FFFFFF);
		Draw.text(g, font, "Total", x + 9, at + 8, Theme.TEXT);
		Draw.textRight(g, font, String.format(java.util.Locale.ROOT, "%,d", tally.total()), x + W - 9, at + 8, accent);
		Draw.text(g, font, "Time AFK", x + 9, at + 20, Theme.MUTED);
		Draw.textRight(g, font, time(tally.ms), x + W - 9, at + 20, Theme.TEXT);
	}

	private static boolean click(int x, int y, double mx, double my) {
		if (!Draw.inside(mx, my, x, y, W, height())) return false;
		if (my >= y + 21 && my < y + 36) showLifetime = mx >= x + W / 2.0;
		return true;
	}

	static String time(long ms) {
		long minutes = ms / 60_000;
		if (minutes < 1) return ms / 1000 + "s";
		if (minutes < 60) return minutes + "m";
		return minutes / 60 + "h " + (minutes % 60 < 10 ? "0" : "") + minutes % 60 + "m";
	}

	/** The same list on its own, for when you aren't AFK. */
	public static void open(Screen parent) {
		Minecraft.getInstance().setScreen(new ListScreen(parent));
	}

	private static final class ListScreen extends Screen {
		private final Screen parent;

		ListScreen(Screen parent) {
			super(Component.literal("Dragon credits"));
			this.parent = parent;
		}

		@Override
		protected void init() {
			W = WIDEST;
			all = height >= 230;
		}

		@Override
		public boolean isPauseScreen() {
			return false;
		}

		@Override
		public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float tick) {
			super.extractRenderState(g, mx, my, tick);
			Theme.refresh();
			draw(g, (width - W) / 2, Math.max(2, (height - height()) / 2), mx, my);
		}

		// Screen has its own height field, so the list's is asked for by name.
		private static int height() {
			return AfkCredits.height();
		}

		@Override
		public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
			return click((width - W) / 2, Math.max(2, (height - height()) / 2), event.x(), event.y()) || super.mouseClicked(event, twice);
		}

		@Override
		public void onClose() {
			minecraft.setScreen(parent);
		}
	}
}
