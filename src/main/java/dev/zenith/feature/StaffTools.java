package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.Outbox;
import dev.zenith.core.Staff;
import dev.zenith.core.Text;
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
 * <li>Macro check: runs /macrocheck classic when you join an instance that isn't the hub, unless the server has
 * already said patrol menus open as chests (it remembers across instance swaps). If a run turns it off instead, it's
 * run once more. Forgotten on disconnect. Earlier: once each time you join an instance that isn't the hub (the End, the
 * Rift, the Crypts, a dungeon...).</li>
 * </ul>
 */
public final class StaffTools {
	public static final String VANISHED = "You are now vanished. Only staff can see you.";
	/** Said when you log in still vanished from last time. */
	/** Admin vanish (/supervanish). */
	public static final String SUPERVANISHED = "You are now supervanished. Only Admins and above can see you.";
	private static boolean superVanish;
	public static final String VANISHED_PERSISTED = "You are vanished (persisted from last session)";

	private static boolean vanished;
	/** /nick: "You are now nicked as [VIP] name! Use /nick reset to go back." */
	private static final java.util.regex.Pattern NICKED = java.util.regex.Pattern.compile("^You are now nicked as (?:\\[([A-Z+]+)\\] )?(\\S+?)! Use /nick reset to go back\\.?$");
	private static String nickRank, nickName;
	private static int nickColor = 0xFFAAAAAA;
	private static long nickedAt;

	public static boolean nicked() {
		return nickName != null;
	}
	private static long vanishedAt;
	/** The world last checked for a macro check, so each instance gets one. */
	private static Object checkedLevel;
	/** Whether the server has said patrol menus open as chests (TRUE), full screen (FALSE), or not yet (null). */
	private static Boolean classic;
	/** When Zenith last ran /macrocheck classic itself, and whether it has already re-run it to undo a toggle off. */
	private static long sentAt = -60_000;
	private static boolean retried;
	static final String CLASSIC_ON = "Patrol menus now open as chest menus.", CLASSIC_OFF = "Patrol menus now open full screen.";
	private static Object joinedLevel;
	private static long joinedAt;

	private StaffTools() {
	}

	/** The nick you go by, or null. */
	public static String nickName() {
		return nickName;
	}

	public static boolean vanished() {
		return vanished;
	}

	public static void init() {
		Chat.listen(line -> {
			if (!Staff.is()) return;
			String t = line.text().trim();
			if (t.equals(CLASSIC_ON)) {
				classic = true;
				return;
			}
			// Newer server: on a client without the 1.21.11 pack it saves full screen but keeps showing chests.
			if (t.equals(CLASSIC_OFF) || t.startsWith("Full screen is saved as your choice")) {
				classic = false;
				// Zenith's own run turned it off (it was already on): run it once more to turn it back on.
				if (Util.getMillis() - sentAt < 8000 && !retried) {
					retried = true;
					sentAt = Util.getMillis();
					Outbox.send("/macrocheck classic");
				}
				return;
			}
			var nick = NICKED.matcher(t);
			if (nick.matches() && !Chat.fromPlayer(t)) {
				nickRank = nick.group(1);
				nickName = nick.group(2);
				nickColor = rankColor(line.component(), nickRank);
				nickedAt = Util.getMillis();
				Toasts.show("§bNicked as " + (nickRank == null ? "" : "[" + nickRank + "] ") + nickName, 0xFF67E8F9);
				return;
			}
			String lower = t.toLowerCase(Locale.ROOT);
			if (nickName != null && !Chat.fromPlayer(t) && lower.contains("nick") && (lower.contains("reset") || lower.contains("no longer") || lower.contains("removed") || lower.contains("cleared"))
					&& !lower.startsWith("you are now nicked")) {
				nickName = null;
				nickRank = null;
				Toasts.show("§7No longer nicked", false);
				return;
			}
			boolean sup = t.trim().equals(SUPERVANISHED);
			if (Chat.fromPlayer(t) && !t.equals(VANISHED) && !sup && !t.startsWith(VANISHED_PERSISTED)) return; // a player typing it doesn't count
			if (t.equals(VANISHED) || sup || t.startsWith(VANISHED_PERSISTED)) {
				if (!vanished || superVanish != sup) Toasts.show(sup ? "§cSupervanished" : "§dVanished", sup ? 0xFFF87171 : 0xFFE879F9);
				if (!vanished) vanishedAt = Util.getMillis();
				vanished = true;
				superVanish = sup;
				return;
			}
			String l = t.toLowerCase(Locale.ROOT);
			if (vanished && (l.startsWith("you are no longer vanished") || l.startsWith("you are now visible") || l.startsWith("you are now unvanished")
					|| l.startsWith("you are no longer in vanish") || l.startsWith("you have unvanished"))) {
				vanished = false;
				superVanish = false;
				Toasts.show("§7No longer vanished", false);
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			vanished = false;
			nickName = null;
			nickRank = null;
			superVanish = false;
			checkedLevel = null;
			joinedLevel = null;
			classic = null; // the server may have forgotten it; check again after reconnecting
		});
		ClientTickEvents.END_CLIENT_TICK.register(StaffTools::tick);
		Hud.register(new VanishHud());
		Hud.register(new NickHud());
	}

	/** The rank's colour as the server wrote it in the message, or the usual colour for that rank. */
	private static int rankColor(net.minecraft.network.chat.Component c, String rank) {
		int fallback = rank == null ? 0xFFAAAAAA : switch (rank) {
			case "VIP", "VIP+" -> 0xFF55FF55;
			case "MVP", "MVP+" -> 0xFF55FFFF;
			case "DRAGON" -> 0xFFFF55FF;
			default -> 0xFFFFAA00;
		};
		if (rank == null || c == null) return fallback;
		int[] found = {0};
		c.visit((style, text) -> {
			if (found[0] == 0 && text.contains(rank) && style.getColor() != null) found[0] = style.getColor().getValue() | 0xFF000000;
			return java.util.Optional.empty();
		}, net.minecraft.network.chat.Style.EMPTY);
		return found[0] != 0 ? found[0] : fallback;
	}

	/** "NICKED" and who you're nicked as, while you're nicked. */
	private static final class NickHud implements Hud.Element {
		@Override
		public String id() {
			return "nick";
		}

		@Override
		public String name() {
			return "Nick status";
		}

		@Override
		public float defaultX() {
			return 0.40f;
		}

		@Override
		public float defaultY() {
			return 0.13f;
		}

		@Override
		public boolean available() {
			return Staff.is();
		}

		private boolean shows(boolean sample) {
			Minecraft mc = Minecraft.getInstance();
			if (sample) return Staff.is();
			return nickName != null && Config.get().nickHud && Staff.is() && !mc.options.hideGui && !(mc.screen instanceof HudEditorScreen);
		}

		private String who(boolean sample) {
			if (sample) return "[VIP] ieatgooddonuts";
			return (nickRank == null ? "" : "[" + nickRank + "] ") + nickName;
		}

		private String time(boolean sample) {
			long secs = sample ? 83 : (Util.getMillis() - nickedAt) / 1000;
			return String.format("%d:%02d", secs / 60, secs % 60);
		}

		@Override
		public int[] size(boolean sample) {
			if (!shows(sample)) return null;
			Font font = Minecraft.getInstance().font;
			return new int[]{Math.round(font.width("NICKED") * 1.25f) + font.width(who(sample)) + font.width(time(sample)) + 40, 20};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			int[] s = size(sample);
			if (s == null) return;
			Font font = Minecraft.getInstance().font;
			int cyan = 0xFF67E8F9, rank = sample ? 0xFF55FF55 : nickColor;
			Draw.round(g, x, y, s[0], s[1], 6, 0xD90A141A);
			Draw.roundOutline(g, x, y, s[0], s[1], 6, cyan);
			long since = sample ? Util.getMillis() : Util.getMillis() - nickedAt;
			float t = (since % 1000) / 1000f;
			Draw.circle(g, x + 9, y + 10, 3, dev.zenith.ui.Anim.withAlpha(cyan, 0.3f + 0.7f * (1f - t) * (1f - t)));
			Draw.textScaled(g, font, "NICKED", x + 16, y + 5, 1.25f, cyan);
			int wx = x + 16 + Math.round(font.width("NICKED") * 1.25f) + 6;
			Draw.text(g, font, who(sample), wx, y + 6, rank);
			Draw.text(g, font, time(sample), x + s[0] - 8 - font.width(time(sample)), y + 6, Theme.MUTED);
		}
	}

	/** Once the area of a newly joined world is known: a macro check, unless it's the hub. */
	private static final java.util.regex.Pattern NICK_LINE = java.util.regex.Pattern.compile("(?i)^\\s*nick(?:name|ed)?(?: as)?\\s*[:»\\-]?\\s+(?:\\[[A-Z+]+\\] )?(\\w{1,16})\\s*$");
	private static int nickCheck;

	/**
	 * Nicked or not, read from what the server shows (so it's right after rejoining too, when no chat line says so):
	 * your own name in the tab list, a "Nick: …" line on the scoreboard, and the staff status menu while it's open.
	 */
	private static void checkNick(Minecraft mc) {
		if (mc.player == null || mc.getConnection() == null || ++nickCheck % 40 != 0) return;
		String real = mc.getUser().getName();
		String seen = null;
		boolean saysNone = false;
		java.util.List<String> lines = new java.util.ArrayList<>(Area.sidebar());
		if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> cs)
			for (var slot : cs.getMenu().slots) {
				if (slot.getItem().isEmpty()) continue;
				var lore = slot.getItem().get(net.minecraft.core.component.DataComponents.LORE);
				if (lore != null) for (var l : lore.lines()) lines.add(Text.plain(l));
			}
		for (String line : lines) {
			var m = NICK_LINE.matcher(Text.plain(line).trim());
			if (!m.find()) continue;
			if (m.group(1).equalsIgnoreCase("none") || m.group(1).equalsIgnoreCase("off") || m.group(1).equalsIgnoreCase("no")) saysNone = true;
			else seen = m.group(1);
		}
		// The tab list: the server lists you under your nick while you're nicked.
		if (seen == null && !saysNone) {
			var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
			if (info != null) {
				String listed = info.getProfile().name();
				if (listed != null && !listed.equalsIgnoreCase(real)) seen = listed;
				else if (info.getTabListDisplayName() != null) {
					String shown = Text.plain(info.getTabListDisplayName());
					if (!shown.toLowerCase(Locale.ROOT).contains(real.toLowerCase(Locale.ROOT))) {
						var w = java.util.regex.Pattern.compile("(\\w{3,16})\\s*$").matcher(shown.trim());
						if (w.find()) seen = w.group(1);
					}
				}
			}
		}
		if (seen != null && !seen.equalsIgnoreCase(real) && !seen.equals(nickName)) {
			nickName = seen;
			if (nickedAt == 0 || Util.getMillis() - nickedAt > 5_000) nickedAt = Util.getMillis();
		} else if (saysNone && nickName != null) {
			nickName = null;
			nickRank = null;
		}
	}

	private static void tick(Minecraft mc) {
		if (Staff.is()) checkNick(mc);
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
		// The server remembers it across instance swaps: once it's said chest menus are on, there's nothing to do.
		if (Boolean.TRUE.equals(classic)) return;
		retried = false;
		sentAt = Util.getMillis();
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

		private String label(boolean sample) {
			return superVanish && !sample ? "SUPERVANISHED" : "VANISHED";
		}

		private String line(boolean sample) {
			long secs = sample ? 83 : (Util.getMillis() - vanishedAt) / 1000;
			return String.format("%d:%02d", secs / 60, secs % 60);
		}

		@Override
		public int[] size(boolean sample) {
			if (!shows(sample)) return null;
			Font font = Minecraft.getInstance().font;
			return new int[]{Math.round(font.width(label(sample)) * 1.25f) + font.width(line(sample)) + 30, 20};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			int[] s = size(sample);
			if (s == null) return;
			Font font = Minecraft.getInstance().font;
			int pink = superVanish && !sample ? 0xFFF87171 : 0xFFE879F9;
			Draw.round(g, x, y, s[0], s[1], 6, 0xD9140A1A);
			Draw.roundOutline(g, x, y, s[0], s[1], 6, pink);
			// The dot flashes with the timer: bright as each second ticks over, fading through the second.
			long since = sample ? Util.getMillis() : Util.getMillis() - vanishedAt;
			float t = (since % 1000) / 1000f;
			float pulse = 0.3f + 0.7f * (1f - t) * (1f - t);
			Draw.circle(g, x + 9, y + 10, 3, dev.zenith.ui.Anim.withAlpha(pink, pulse));
			Draw.textScaled(g, font, label(sample), x + 16, y + 5, 1.25f, pink);
			Draw.text(g, font, line(sample), x + s[0] - 8 - font.width(line(sample)), y + 6, Theme.MUTED);
		}
	}
}
