package dev.zenith.staff;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.zenith.Config;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.Staff;
import dev.zenith.core.Text;
import dev.zenith.feature.PlayerEsp;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudEditorScreen;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The staff tools' smaller pieces, for DragSim staff only ({@link Staff}): the punish menu's command and names in chat
 * that open it, staying in staff chat across servers, nick reveal, the status panel, captcha results as toasts, the
 * report inbox and watch list commands, server hopping, and the marks on names in the tab list and over heads.
 */
public final class StaffFeatures {
	/** "[Captcha] Lauchy passed the check Lauchy sent, in 8s." */
	private static final Pattern CAPTCHA = Pattern.compile("^\\[Captcha\\]\\s+(\\w{1,16}) (passed|failed) the check (\\w{1,16}) sent(?:,? in (\\d+)s)?\\.?$");
	private static final Pattern CHANNEL = Pattern.compile("(?i)^You are now (?:in|chatting in|talking in) the (\\S+) channel");
	private static final List<String> SERVERS = List.of("hub", "end", "rift", "dungeons", "crypts", "limbo");

	private StaffFeatures() {
	}

	public static void init() {
		Outcome.init();
		Nicks.init();
		WatchList.init();
		Reports.init();
		ChatPanels.init();
		RankColours.init();
		LobbyStaff.init();
		CheckAlts.init();
		StaffCommandsMenu.init();
		Hud.register(new StatusPanel());
		keepStaffChat();
		Chat.listen(line -> {
			if (!Staff.is()) return;
			String t = line.text().trim();
			Matcher m = CHANNEL.matcher(t);
			if (m.find() && Chat.speaker(t) == null) channel = m.group(1).toUpperCase(Locale.ROOT);
			if (Config.get().staffCaptchaToasts) {
				Matcher c = CAPTCHA.matcher(t);
				if (c.matches()) {
					boolean passed = c.group(2).equals("passed");
					Toasts.show((passed ? "§a" : "§c") + c.group(1) + " " + c.group(2) + " the captcha" + (c.group(4) == null ? "" : " §7in " + c.group(4) + "s"),
							passed ? 0xFF4ADE80 : 0xFFF87171);
				}
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || mc.player == null || !Staff.is() || !Config.get().staffNickReveal) return;
			if (++ticks % 20 == 0 && Nicks.sinceAsked() > 5 * 60_000L && !Reply.busy()) Nicks.refresh();
		});
		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> {
			if (overlay || !Staff.is()) return message;
			Config c = Config.get();
			String plain = Text.plain(message);
			Chat.Speaker who = Chat.speaker(plain);
			if (who == null) return message;
			Component out = message;
			if (c.staffNickReveal) {
				String real = Nicks.realName(who.name());
				if (real != null) out = Component.empty().append(out).append(Component.literal(" (" + real + ")").withColor(0x8C8C9A));
			}
			if (c.staffClickNames) {
				String me = Minecraft.getInstance().getUser() == null ? "" : Minecraft.getInstance().getUser().getName();
				if (!who.name().equalsIgnoreCase(me)) out = clickableName(out, who.name());
			}
			return out;
		});
	}

	private static int ticks;
	/** The chat channel the server last said you're in, "" before it has. */
	private static String channel = "";

	// ------------------------------------------------------------------ commands

	@SuppressWarnings("unchecked")
	public static void commands(CommandDispatcher<FabricClientCommandSource> d) {
		if (!Staff.is()) return;
		StaffCommandsMenu.register(d);
		d.register(ClientCommands.literal("punish").then(ClientCommands.argument("player", StringArgumentType.word()).suggests(dev.zenith.core.CommandFix.names())
				.executes(ctx -> {
					Punish.open(StringArgumentType.getString(ctx, "player"));
					return 1;
				})));
		d.register(ClientCommands.literal("watch").executes(ctx -> {
			WatchList.show();
			return 1;
		}).then(ClientCommands.literal("list").executes(ctx -> {
			WatchList.show();
			return 1;
		})).then(ClientCommands.literal("add").then(ClientCommands.argument("player", StringArgumentType.word()).suggests(dev.zenith.core.CommandFix.names()).executes(ctx -> {
			WatchList.add(StringArgumentType.getString(ctx, "player"), "");
			return 1;
		}).then(ClientCommands.argument("note", StringArgumentType.greedyString()).executes(ctx -> {
			WatchList.add(StringArgumentType.getString(ctx, "player"), StringArgumentType.getString(ctx, "note"));
			return 1;
		})))).then(ClientCommands.literal("remove").then(ClientCommands.argument("player", StringArgumentType.word()).executes(ctx -> {
			WatchList.remove(StringArgumentType.getString(ctx, "player"));
			return 1;
		}))));
		d.register(ClientCommands.literal("reports").executes(ctx -> {
			Minecraft mc = Minecraft.getInstance();
			mc.execute(() -> mc.setScreen(new ReportsScreen()));
			return 1;
		}).then(ClientCommands.literal("done").then(ClientCommands.argument("id", IntegerArgumentType.integer(0)).executes(ctx -> {
			Reports.done(IntegerArgumentType.getInteger(ctx, "id"));
			PlayerEsp.say("§aReport closed.");
			return 1;
		}))).then(ClientCommands.literal("clear").executes(ctx -> {
			Reports.clear();
			PlayerEsp.say("§aEvery report closed.");
			return 1;
		})));
		d.register(ClientCommands.literal("hop").executes(ctx -> {
			hopCard();
			return 1;
		}).then(ClientCommands.argument("server", StringArgumentType.word()).executes(ctx -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player != null) dev.zenith.core.ServerCommand.send("send " + mc.player.getName().getString() + " " + StringArgumentType.getString(ctx, "server"));
			return 1;
		})));
		d.register(ClientCommands.literal("nicks").executes(ctx -> {
			var all = Nicks.all();
			PlayerEsp.say(all.isEmpty() ? "§7Nobody is nicked" + (Nicks.answered() ? "." : ", as far as the server has said.") : "§f" + all.size() + " nicked: §7" + String.join("§8, §7", all));
			Nicks.refresh();
			return 1;
		}));
	}

	private static void hopCard() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		String here = Area.server(), me = mc.player.getName().getString();
		MutableComponent m = Component.literal("§5[Zenith] §fGo to  ");
		for (String s : SERVERS) {
			if (s.equalsIgnoreCase(here)) m.append(Component.literal("§8" + s + " (here)  "));
			else m.append(WatchList.button("§d[" + s + "]", "/send " + me + " " + s)).append(Component.literal(" "));
		}
		mc.player.sendSystemMessage(m);
	}

	/** The speaker's name in a chat line made a link to the punish menu, looking as it did. */
	private static Component clickableName(Component message, String name) {
		MutableComponent out = Component.empty();
		boolean[] done = {false};
		message.visit((s, text) -> {
			if (done[0]) {
				out.append(Component.literal(text).withStyle(s));
				return Optional.empty();
			}
			Matcher m = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])").matcher(text);
			if (!m.find()) {
				out.append(Component.literal(text).withStyle(s));
				return Optional.empty();
			}
			done[0] = true;
			if (m.start() > 0) out.append(Component.literal(text.substring(0, m.start())).withStyle(s));
			out.append(Component.literal(m.group()).withStyle(s.withClickEvent(new ClickEvent.RunCommand("/punish " + name))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Click for staff options on §f" + name)))));
			if (m.end() < text.length()) out.append(Component.literal(text.substring(m.end())).withStyle(s));
			return Optional.empty();
		}, Style.EMPTY);
		return done[0] ? out : message;
	}

	// ------------------------------------------------------------------ names in the tab list and over heads

	/** A watched player's ⚠ and a nicked player's real name, after their name in the tab list and on name tags. */
	public static Component decorate(Component name) {
		if (name == null || !Staff.is()) return name;
		String plain = Text.plain(name);
		Component out = name;
		if (WatchList.marksNames() && WatchList.namedIn(plain) != null) out = Component.empty().append(out).append(Component.literal(WatchList.MARK).withColor(0xFF5555));
		if (Config.get().staffNickReveal) {
			Matcher m = Pattern.compile("\\w{3,16}").matcher(plain);
			while (m.find()) {
				String real = Nicks.realName(m.group());
				if (real != null) {
					out = Component.empty().append(out).append(Component.literal(" (" + real + ")").withColor(0x8C8C9A));
					break;
				}
			}
		}
		return out;
	}

	// ------------------------------------------------------------------ staying in staff chat

	private static boolean inStaff, sending;
	private static ClientLevel level;
	private static String server;
	private static int sendIn, answerIn;
	private static boolean resent;

	/**
	 * Staff chat mode that follows you between DragSim's servers: each server forgets your channel, so when you were in
	 * staff chat, /sc is sent again soon after you arrive (the server's "You are now in the STAFF channel" says which
	 * channel you're in). If the server had kept you in staff chat and the switch took you out, it's sent once more.
	 */
	private static void keepStaffChat() {
		ClientSendMessageEvents.ALLOW_COMMAND.register(command -> {
			if (!sending && command.trim().equalsIgnoreCase("sc")) inStaff = !inStaff;
			return true;
		});
		Chat.listen(line -> {
			if (!Staff.is() || !Config.get().staffChatKeep) return;
			String t = line.text().trim();
			if (Chat.speaker(t) != null) return;
			Matcher m = CHANNEL.matcher(t);
			if (!m.find()) return;
			boolean staff = m.group(1).equalsIgnoreCase("STAFF");
			if (!staff && answerIn > 0 && !resent) {
				resent = true;
				answerIn = 0;
				sendSc(Minecraft.getInstance());
				return;
			}
			inStaff = staff;
			if (staff) answerIn = 0;
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			level = null;
			server = null;
			sendIn = 0;
			answerIn = 0;
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null || mc.level == null) return;
			if (answerIn > 0) answerIn--;
			boolean arrived = false;
			if (mc.level != level) {
				arrived = true;
				level = mc.level;
				channel = "";
			}
			String now = Area.server();
			if (now != null && !now.equals(server)) {
				arrived |= server != null;
				server = now;
			}
			if (arrived && inStaff && Staff.is() && Config.get().staffChatKeep) sendIn = 40;
			if (sendIn > 0 && --sendIn == 0 && inStaff && Staff.is() && Config.get().staffChatKeep) {
				resent = false;
				sendSc(mc);
			}
		});
	}

	private static void sendSc(Minecraft mc) {
		if (mc.player == null) return;
		sending = true;
		try {
			dev.zenith.core.ServerCommand.send("sc");
			answerIn = 100;
		} finally {
			sending = false;
		}
	}

	// ------------------------------------------------------------------ status panel

	/** A small panel: whether you're vanished, your nick, your chat channel, staff online and open reports. */
	private static final class StatusPanel implements Hud.Element {
		@Override
		public String id() {
			return "staffStatus";
		}

		@Override
		public String name() {
			return "Staff status";
		}

		@Override
		public float defaultX() {
			return 0.80f;
		}

		@Override
		public float defaultY() {
			return 0.06f;
		}

		@Override
		public boolean available() {
			return Staff.is() && Config.get().staffStatusPanel;
		}

		private List<String> rows(boolean sample) {
			List<String> out = new ArrayList<>();
			out.add("§d§lStaff");
			if (sample) {
				out.add("§7Vanished  §aYes");
				out.add("§7Nick  §7[VIP] §eGhostRogue56");
				out.add("§7Chat  §bStaff");
				out.add("§7Staff online  §f3 §8(1 vanished)");
				out.add(" §9OWNER §fDragSim");
				out.add(" §1§lDEV §ffcxxv §8vanished");
				out.add(" §2MOD §fFexous §7as §ePetsek");
				out.add("§7Open reports  §e1");
				return out;
			}
			out.add("§7Vanished  " + (dev.zenith.feature.StaffTools.vanished() ? "§aYes" : "§cNo"));
			String nick = dev.zenith.feature.StaffTools.nickName();
			out.add("§7Nick  " + (nick == null ? "§fNone" : "§e" + nick));
			if (!channel.isEmpty()) out.add("§7Chat  " + (channel.equals("STAFF") ? "§bStaff" : "§f" + channel.charAt(0) + channel.substring(1).toLowerCase(Locale.ROOT)));
			var members = LobbyStaff.members();
			int v = LobbyStaff.vanishedCount();
			out.add("§7Staff online  §f" + members.size() + (v > 0 ? " §8(" + v + " vanished)" : ""));
			for (int i = 0; i < Math.min(8, members.size()); i++) out.add(LobbyStaff.row(members.get(i)));
			if (members.size() > 8) out.add(" §8+" + (members.size() - 8) + " more");
			int n = Reports.open().size();
			out.add("§7Open reports  " + (n > 0 ? "§e" : "§a") + n);
			return out;
		}

		private boolean shows(boolean sample) {
			Minecraft mc = Minecraft.getInstance();
			if (!available() || mc.options.hideGui) return false;
			return sample || !(mc.screen instanceof HudEditorScreen);
		}

		@Override
		public int[] size(boolean sample) {
			if (!shows(sample)) return null;
			Font font = Minecraft.getInstance().font;
			int w = 0;
			List<String> rows = rows(sample);
			for (String r : rows) w = Math.max(w, font.width(r));
			return new int[]{w + 10, rows.size() * 10 + 6};
		}

		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			int[] s = size(sample);
			if (s == null) return;
			Font font = Minecraft.getInstance().font;
			Draw.round(g, x, y, s[0], s[1], 3, 0x90000000);
			int ly = y + 4;
			for (String r : rows(sample)) {
				Draw.text(g, font, r, x + 5, ly, 0xFFFFFFFF);
				ly += 10;
			}
		}
	}

	static long now() {
		return Util.getMillis();
	}
}
