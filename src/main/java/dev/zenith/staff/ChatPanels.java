package dev.zenith.staff;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.core.Staff;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudEditorScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Staff chat and chat spy on their own HUD panels, where public chat can't push them away. Every line that starts
 * "Staff >" is staff chat, whoever sent it and whatever rank (dev, owner, anyone); "[Spy DM] A → B: text" is a spied
 * DM. Each panel keeps the last hundred: opening the chat box shows the latest even after they've faded, and the
 * wheel over a panel scrolls it back.
 */
public final class ChatPanels {
	private static final int KEPT = 100;
	/** "Staff > [MANAGER] DragSim: hi": the rest after "Staff >" read as an optional rank, a name, and the message. */
	private static final Pattern STAFF = Pattern.compile("^Staff\\s*>\\s*(.*)$");
	private static final Pattern SPEAKER = Pattern.compile("^(?:\\[([^\\]]{1,24})\\]\\s*)?([^:\\s]{1,24}(?:\\s+[^\\w\\s:]{1,3})*)\\s*:\\s?(.*)$");
	private static final Pattern SPY = Pattern.compile("^\\[Spy DM]\\s+(\\S+)\\s+→\\s+(\\S+?):\\s?(.*)$");
	private static final long SOUND_GAP_MS = 1000;

	/** One line: its row as shown (with colours), who said it, and when. */
	record Line(String row, String name, long at) {
	}

	private static final ArrayDeque<Line> STAFF_LINES = new ArrayDeque<>(), SPY_LINES = new ArrayDeque<>();
	private static int staffScroll, spyScroll;
	private static long lastSound;
	private static final Panel STAFF_PANEL = new Panel("staffChat", "Staff chat", "§d§lStaff", 0.01f, 0.52f, true);
	private static final Panel SPY_PANEL = new Panel("chatSpy", "Chat spy", "§5§lSpy", 0.01f, 0.30f, false);

	private ChatPanels() {
	}

	public static void init() {
		Chat.hide(line -> {
			Config c = Config.get();
			if (!Staff.is()) return false;
			String t = line.text().trim();
			if (c.staffChatPanel) {
				Line l = staff(Colours.legacy(line.component()).trim(), t);
				if (l != null) {
					add(STAFF_LINES, l);
					Minecraft mc = Minecraft.getInstance();
					String me = mc.getUser() == null ? "" : mc.getUser().getName();
					if (c.staffChatOwnSound || !l.name().equalsIgnoreCase(me)) chime();
					return c.staffChatHide;
				}
			}
			if (c.chatSpyPanel) {
				Matcher m = SPY.matcher(t);
				if (m.matches()) {
					add(SPY_LINES, new Line("§f" + m.group(1) + " §7→ §f" + m.group(2) + "§7: §f" + m.group(3), m.group(1), Util.getMillis()));
					return c.chatSpyHide;
				}
			}
			return false;
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, dx, dy) -> {
				if (STAFF_PANEL.over(mx, my)) {
					staffScroll = Math.clamp(staffScroll + (int) Math.signum(dy), 0, Math.max(0, STAFF_LINES.size() - openLines()));
					return false;
				}
				if (SPY_PANEL.over(mx, my)) {
					spyScroll = Math.clamp(spyScroll + (int) Math.signum(dy), 0, Math.max(0, SPY_LINES.size() - openLines()));
					return false;
				}
				return true;
			});
			ScreenEvents.remove(screen).register(s -> {
				staffScroll = 0;
				spyScroll = 0;
			});
		});
		Hud.register(STAFF_PANEL);
		Hud.register(SPY_PANEL);
	}

	/** The staff chat line a chat line is, or null: anything starting "Staff >". */
	static Line staff(String coloured, String plain) {
		Matcher m = STAFF.matcher(plain);
		if (!m.matches()) return null;
		String rest = m.group(1).trim();
		Matcher s = SPEAKER.matcher(rest);
		long now = Util.getMillis();
		// Keep the server's own colours when it sent them; take off the "Staff >" in front.
		String row = coloured.replaceFirst("^(?:§#[0-9a-fA-F]{6}|§.)*Staff\\s*(?:§#[0-9a-fA-F]{6}|§.)*>\\s*", "");
		if (row.isBlank()) row = "§f" + rest;
		if (s.matches()) {
			String rank = s.group(1), name = s.group(2).replaceAll("\\s+[^\\w\\s].*$", "").trim();
			if (!row.contains("§")) {
				String tag = rank == null ? null : RankColours.tag(rank);
				row = (rank == null ? "" : (tag == null ? "§5" + rank : tag) + " ") + "§f" + name + "§7: §f" + s.group(3);
			}
			return new Line(row, name, now);
		}
		return new Line(row, "", now);
	}

	private static void add(ArrayDeque<Line> to, Line l) {
		to.addLast(l);
		while (to.size() > KEPT) to.pollFirst();
	}

	private static void chime() {
		Minecraft mc = Minecraft.getInstance();
		SoundEvent s = switch (Config.get().staffChatSound) {
			case 0 -> SoundEvents.NOTE_BLOCK_PLING.value();
			case 1 -> SoundEvents.NOTE_BLOCK_BELL.value();
			case 2 -> SoundEvents.NOTE_BLOCK_CHIME.value();
			default -> null;
		};
		long now = Util.getMillis();
		if (s == null || mc.player == null || now - lastSound < SOUND_GAP_MS) return;
		lastSound = now;
		mc.player.playSound(s, 0.7f, 1.4f);
	}

	private static int openLines() {
		return 10;
	}

	/** The lines on a panel: the newest that haven't faded, or, with the chat box open, a window of everything kept. */
	private static List<Line> shown(ArrayDeque<Line> all, int scroll) {
		List<Line> list = new ArrayList<>(all);
		if (Minecraft.getInstance().screen instanceof ChatScreen) {
			int end = Math.max(0, list.size() - scroll), start = Math.max(0, end - openLines());
			return new ArrayList<>(list.subList(start, end));
		}
		List<Line> out = new ArrayList<>();
		long now = Util.getMillis();
		for (Line l : list) if (now - l.at() < Config.get().staffChatSeconds * 1000L) out.add(l);
		while (out.size() > Config.get().staffChatLines) out.removeFirst();
		return out;
	}

	/** One of the two panels. */
	private static final class Panel implements Hud.Element {
		private final String id, name, title;
		private final float dx, dy;
		private final boolean staff;
		private int lastX, lastY, lastW, lastH;

		Panel(String id, String name, String title, float dx, float dy, boolean staff) {
			this.id = id;
			this.name = name;
			this.title = title;
			this.dx = dx;
			this.dy = dy;
			this.staff = staff;
		}

		@Override
		public String id() {
			return id;
		}

		@Override
		public String name() {
			return name;
		}

		@Override
		public float defaultX() {
			return dx;
		}

		@Override
		public float defaultY() {
			return dy;
		}

		@Override
		public boolean available() {
			return Staff.is() && (staff ? Config.get().staffChatPanel : Config.get().chatSpyPanel);
		}

		/** Whether the mouse is over the panel where the HUD put it (at its place and size). */
		boolean over(double mx, double my) {
			Minecraft mc = Minecraft.getInstance();
			int[] b = dev.zenith.ui.Hud.box(this, false, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
			return b != null && Draw.inside(mx, my, b[0], b[1], b[2], b[3]);
		}

		private List<String> rows(boolean sample) {
			List<String> rows = new ArrayList<>();
			int scroll = staff ? staffScroll : spyScroll;
			rows.add(scroll > 0 ? title + " §r§7↑ " + scroll : title);
			if (sample) {
				if (staff) {
					rows.add("§9OWNER §fDragSim§7: §fanyone free for a captcha?");
					rows.add("§1DEV §fSteve§7: §fon it");
					rows.add("§#ff0000[§#ff3300M§#ff6600A§#ff9900N§#ffcc00A§#ffff00G§#ccff00E§#99ff00R§#66ff00] §#ff0000rabauke12§7: §fperm?");
				} else rows.add("§fSteve §7→ §fAlex§7: §fselling a hype?");
				return rows;
			}
			for (Line l : shown(staff ? STAFF_LINES : SPY_LINES, scroll)) rows.add(l.row());
			return rows;
		}

		/** Each row as the game draws it (hex gradients included), wrapped to the panel's width. */
		private List<net.minecraft.util.FormattedCharSequence> wrapped(boolean sample) {
			Font font = Minecraft.getInstance().font;
			List<net.minecraft.util.FormattedCharSequence> out = new ArrayList<>();
			for (String r : rows(sample)) out.addAll(font.split(Colours.component(r), Config.get().staffChatWidth - 10));
			return out;
		}

		private boolean shows(boolean sample) {
			Minecraft mc = Minecraft.getInstance();
			if (!available() || mc.options.hideGui) return false;
			if (sample) return true;
			if (mc.screen instanceof HudEditorScreen) return false;
			return rows(false).size() > 1;
		}

		@Override
		public int[] size(boolean sample) {
			if (!shows(sample)) return null;
			Font font = Minecraft.getInstance().font;
			int w = 0;
			var rows = wrapped(sample);
			for (var r : rows) w = Math.max(w, font.width(r));
			return new int[]{w + 10, rows.size() * 10 + 6};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			int[] s = size(sample);
			if (s == null) return;
			lastX = x;
			lastY = y;
			lastW = s[0];
			lastH = s[1];
			Font font = Minecraft.getInstance().font;
			Draw.round(g, x, y, s[0], s[1], 3, 0x90000000);
			int ly = y + 4;
			for (var r : wrapped(sample)) {
				g.text(font, r, x + 5, ly, 0xFFFFFFFF, true);
				ly += 10;
			}
		}
	}
}
