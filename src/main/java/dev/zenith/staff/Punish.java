package dev.zenith.staff;

import dev.zenith.Config;
import dev.zenith.core.Area;
import dev.zenith.core.Staff;
import dev.zenith.feature.PlayerEsp;
import net.minecraft.client.Minecraft;

import java.util.Arrays;
import java.util.List;

/**
 * Punishing and handling a player: the actions staff take on someone, the punishment ladder they follow, and opening
 * the punish menu ({@code /punish <player>}).
 */
public final class Punish {
	/** DragSim's ban ladder (1 Nov 2026). */
	public static final String BAN_RULES = "1.0 Cheating Through Unfair Advantages: 7d/30d/90d/1y; 1.1 Dishonest Trading: 30d/90d/365d; 1.2 Mass Rule Breaking: set; "
			+ "1.3 Punishment Evasion: set; 1.4 Alt Abuse: 14d/90d/1y; 1.5 Bug Abuse: 30d/1y; 1.6 Duping: perm; 2.3 Advertising: perm";
	public static final String MUTE_RULES = "2.0 Chat Abuse: 30m/12h/7d; 2.1 Begging: 30m/12h/7d; 2.2 Provocation: 6h/24h/30d; 2.4 Harassing: set; 2.5 Extreme Behavior: 7d/30d/90d";

	/** Where an action sits in the menu. */
	public enum Group {
		PUNISH("Punish"), TELEPORT("Teleport"), SERVER("Server"), CHECK("Check"), MORE("More");

		public final String title;

		Group(String title) {
			this.title = title;
		}
	}

	/**
	 * One action on a player: its label, group and command ({@code %p} the player, {@code %me} you, {@code %s} your
	 * server, {@code %d} the duration, {@code %r} the reason; empty for what Zenith does itself), and what it asks for.
	 */
	public enum Action {
		BAN("Ban", Group.PUNISH, "ban %p %d %r", true, true),
		MUTE("Mute", Group.PUNISH, "mute %p %d %r", true, true),
		KICK("Kick", Group.PUNISH, "kick %p %r", false, true),
		WARN("Warn", Group.PUNISH, "warn %p %r", false, true),
		TP_TO("To them", Group.TELEPORT, "tp %p", false, false),
		TP_HERE("Here", Group.TELEPORT, "tp %p %me", false, false),
		TUNNEL("Tunnel", Group.SERVER, "join %p", false, false),
		SEND_HERE("To mine", Group.SERVER, "send %p %s", false, false),
		LIMBO("Limbo", Group.SERVER, "send %p limbo", false, false),
		CAPTCHA("Captcha", Group.CHECK, "captcha %p", false, false),
		HISTORY("History", Group.CHECK, "history %p", false, false),
		ALTS("Alts", Group.CHECK, "alts %p", false, false),
		REFUND("Refund", Group.CHECK, "refund %p", false, false),
		WATCH("Watch", Group.MORE, "", false, false),
		PROFILE("Profile", Group.MORE, "", false, false),
		COPY("Copy name", Group.MORE, "", false, false);

		public final String label, command;
		public final Group group;
		public final boolean duration, reason;

		Action(String label, Group group, String command, boolean duration, boolean reason) {
			this.label = label;
			this.group = group;
			this.command = command;
			this.duration = duration;
			this.reason = reason;
		}

		public boolean punish() {
			return group == Group.PUNISH;
		}

		/** The card the action opens: the ban ladder, the mute ladder, or reasons only. */
		public PunishCard.Kind kind() {
			return this == BAN ? PunishCard.Kind.BAN : this == MUTE ? PunishCard.Kind.MUTE : PunishCard.Kind.OTHER;
		}

		/** The command for a player, with what the card asked filled in; no leading slash. */
		public String fill(String player, String duration, String reason, boolean ip) {
			Minecraft mc = Minecraft.getInstance();
			String me = mc.player == null ? "" : mc.player.getName().getString();
			String server = Area.server();
			String cmd = command;
			if (ip && (this == BAN || this == MUTE)) cmd = "ip" + cmd;
			return cmd.replace("%p", player).replace("%me", me).replace("%s", server == null ? "" : server)
					.replace("%d", duration).replace("%r", reason).replaceAll(" +", " ").trim();
		}
	}

	private Punish() {
	}

	public static List<String> durations() {
		return chips(Config.get().staffDurations);
	}

	public static List<String> reasons() {
		return chips(Config.get().staffReasons);
	}

	public static List<Ladder.Rule> banRules() {
		return Ladder.parse(Config.get().staffBanRules);
	}

	public static List<Ladder.Rule> muteRules() {
		return Ladder.parse(Config.get().staffMuteRules);
	}

	private static List<String> chips(String s) {
		return Arrays.stream(s.split(",")).map(String::trim).filter(c -> !c.isEmpty()).toList();
	}

	/** A fresh punishment card for a screen. */
	public static PunishCard card(net.minecraft.client.gui.Font font, dev.zenith.ui.Anim hover, PunishCard.Hits hits) {
		return new PunishCard(font, hover, hits, durations(), reasons(), banRules(), muteRules());
	}

	/** Opens the punish menu on a player (staff only). */
	public static void open(String player) {
		if (!Staff.is()) return;
		if (player == null || !player.matches("\\w{1,16}")) {
			PlayerEsp.say("§cThat isn't a player name.");
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		// Opened from a click in chat, the chat screen is still closing: open once it has.
		mc.execute(() -> mc.setScreen(new PunishScreen(player)));
	}

	/** Sends an action's command (no slash) and follows the server's reply. */
	public static void run(String label, String command, String player) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || command.isEmpty()) return;
		if (command.startsWith("send ") && command.split(" ").length < 3) {
			Outcome.failed(label, "Can't tell which server you're on from the sidebar.");
			return;
		}
		dev.zenith.core.ServerCommand.send(command);
		Outcome.sent(label, command, player);
		if (label.equals("Ban") || label.equals("Mute") || label.equals("Kick") || label.equals("Warn")) Reports.handled(player);
	}
}
