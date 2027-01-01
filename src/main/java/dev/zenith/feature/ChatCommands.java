package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Area;
import dev.zenith.core.Chat;
import dev.zenith.core.Outbox;
import dev.zenith.core.ServerStats;
import dev.zenith.core.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Commands anyone can run in chat with a "!" prefix ("!ping", "!8ball will I get a core?"), answered by you
 * automatically in the same chat they were typed in. Each can be switched off, and so can each chat it answers in.
 * Your own messages count too, so you can run them yourself.
 */
public final class ChatCommands {
	/** Where a command was typed, and so where the answer goes. */
	public enum Channel {
		PARTY("pc "), GUILD("guildchat "), PRIVATE("msg "), PUBLIC("");

		final String reply;

		Channel(String reply) {
			this.reply = reply;
		}
	}

	/** A command: its name, how it's typed, what it does (shown on hover in the menu), and its answer given (sender, argument). */
	public record Command(String name, String usage, String description, BiFunction<String, String, String> answer) {
	}

	private static final Random RANDOM = new Random();

	private static final String[] EIGHT_BALL = {
			"It is certain.", "It is decidedly so.", "Without a doubt.", "Yes, definitely.", "You may rely on it.",
			"As I see it, yes.", "Most likely.", "Outlook good.", "Yes.", "Signs point to yes.",
			"Reply hazy, try again.", "Ask again later.", "Better not tell you now.", "Cannot predict now.", "Concentrate and ask again.",
			"Don't count on it.", "My reply is no.", "My sources say no.", "Outlook not so good.", "Very doubtful."
	};

	private static final String DIG = "ahhh to be a pro digger like myself, one must first embrace THE MINES...! only then can we get the resources"
			+ " to enter THE NETHERRR, so go out there be a digger. and have some fun!";

	public static final List<Command> COMMANDS = List.of(
			new Command("gay", "!gay [name]", "Says how gay someone is, from 0 to 100%: whoever typed it, or the name given.",
					(from, arg) -> who(from, arg) + " is " + RANDOM.nextInt(101) + "% gay"),
			new Command("racism", "!racism [name]", "Says how racist someone is, from 0 to 100%, and reminds everyone racism is not cool.",
					(from, arg) -> who(from, arg) + " is " + RANDOM.nextInt(101) + "% racist, racism is not cool!"),
			new Command("time", "!time", "Says your current local time.",
					(from, arg) -> "Current time is " + LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)) + " "
							+ ZoneId.systemDefault().getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + "!"),
			new Command("ping", "!ping", "Says your ping to the server, measured live.",
					(from, arg) -> {
						int ms = ServerStats.ping();
						return ms < 0 ? me() + "'s ping isn't measured yet" : me() + "'s ping is " + ms + "ms";
					}),
			new Command("dt", "!dt [reason]", "Says the person who typed it needs downtime, with their reason.",
					(from, arg) -> from + " needs dt!" + (arg.isEmpty() ? "" : " " + arg)),
			new Command("invite", "!invite <name>", "Invites that player to your party (/p invite).",
					(from, arg) -> null),
			new Command("8ball", "!8ball <question>", "Shakes the magic 8 ball and gives one of its 20 classic answers.",
					(from, arg) -> "Magic 8 ball: " + EIGHT_BALL[RANDOM.nextInt(EIGHT_BALL.length)]),
			new Command("tps", "!tps", "Says the server's ticks per second (20 is perfect).",
					(from, arg) -> "Server TPS is " + String.format(Locale.ROOT, "%.1f", ServerStats.tps())),
			new Command("coords", "!coords", "Sends your coordinates. Everyone with Zenith who sees them gets a waypoint there.",
					(from, arg) -> {
						var p = Minecraft.getInstance().player;
						return p == null ? null : me() + " is at X: " + p.getBlockX() + ", Y: " + p.getBlockY() + ", Z: " + p.getBlockZ();
					}),
			new Command("holding", "!holding", "Says the name of the item in your main hand.",
					(from, arg) -> {
						var p = Minecraft.getInstance().player;
						if (p == null) return null;
						ItemStack held = p.getMainHandItem();
						return held.isEmpty() ? me() + " isn't holding anything" : me() + " is holding " + Text.plain(held.getHoverName());
					}),
			new Command("location", "!location", "Says where you are: the End, the Crypts, the Rift, a dungeon...",
					(from, arg) -> me() + " is in " + location()),
			new Command("cf", "!cf", "Flips a coin: heads or tails.",
					(from, arg) -> from + " flipped a coin: " + (RANDOM.nextBoolean() ? "Heads!" : "Tails!")),
			new Command("dig", "!dig", "", (from, arg) -> DIG)
	);


	/**
	 * Party and guild lines, in the shapes servers write them: "Party > [MVP+] Steve: hi", "P > Steve: hi",
	 * "[Party] Steve: hi", "(Party) Steve: hi", "Party: Steve: hi", with any symbols or ranks around the name.
	 */
	private static final Pattern PARTY = channel("Party|P");
	private static final Pattern GUILD = channel("Guild|G");

	private static Pattern channel(String names) {
		return Pattern.compile("^[^\\p{L}\\[(]*[\\[(]?(?:" + names + ")\\b[\\])]?\\s*[>»:\\-|]?\\s*(?:\\[[^\\]]{1,20}]\\s*)*[^\\w\\s]*\\s*(\\w{1,16})(?:\\s*\\[[^\\]]{1,20}])?(?:\\s*[^\\w\\s:»>]{1,3})*\\s*[:»>]\\s*(.*)$",
				Pattern.CASE_INSENSITIVE);
	}
	/** "From [MVP+] Steve: !ping", and "To Steve: !ping" for one you sent. */
	private static final Pattern PRIVATE = Pattern.compile("^(From|To) (?:\\[[^\\]]{1,20}] )?(\\w{1,16})(?: [^\\w\\s]{1,3})*: (.*)$");

	private static final long COOLDOWN_MS = 2500;
	private static long lastAnswered;

	private ChatCommands() {
	}

	public static void init() {
		Chat.listen(line -> read(line.text()));
	}

	static void read(String text) {
		Config c = Config.get();
		if (!c.chatCommandsEnabled || dev.zenith.api.Ext.quiet("chat")) return;
		String from, said, privateWith = null;
		Channel channel;
		Matcher m;
		if ((m = PARTY.matcher(text)).matches()) {
			channel = Channel.PARTY;
			from = m.group(1);
			said = m.group(2);
		} else if ((m = GUILD.matcher(text)).matches()) {
			channel = Channel.GUILD;
			from = m.group(1);
			said = m.group(2);
		} else if ((m = PRIVATE.matcher(text)).matches()) {
			channel = Channel.PRIVATE;
			privateWith = m.group(2);
			from = m.group(1).equals("To") ? me() : privateWith;
			said = m.group(3);
		} else {
			Chat.Speaker s = Chat.speaker(text);
			if (s == null || s.staffChat()) return;
			channel = Channel.PUBLIC;
			from = s.name();
			said = s.message();
		}
		if (!answers(channel)) return;
		// "how do you dig?" gets the same answer as !dig.
		if (!said.startsWith("!") && said.toLowerCase(Locale.ROOT).contains("how do you dig")) said = "!dig";
		if (!said.startsWith("!")) return;

		String body = said.substring(1).trim();
		int space = body.indexOf(' ');
		String name = (space < 0 ? body : body.substring(0, space)).toLowerCase(Locale.ROOT);
		String arg = space < 0 ? "" : body.substring(space + 1).trim();
		Command cmd = COMMANDS.stream().filter(k -> k.name.equals(name)).findFirst().orElse(null);
		if (cmd == null) cmd = custom(name);
		if (cmd == null || !c.commandOn(cmd.name)) return;

		long now = Util.getMillis();
		if (now - lastAnswered < COOLDOWN_MS) return;
		lastAnswered = now;

		if (cmd.name.equals("invite")) {
			String who = arg.split("\\s+")[0];
			if (who.matches("\\w{1,16}")) Outbox.send("/p invite " + who);
			return;
		}
		String answer = cmd.answer.apply(from, arg);
		if (answer == null || answer.isBlank()) return;
		answer = answer.replace('§', ' ');
		// An answer is never a command: nobody can make you run one by what they type after a command.
		answer = answer.replaceFirst("^[\\s/]+", "");
		if (answer.isBlank()) return;
		if (answer.length() > 240) answer = answer.substring(0, 240);
		String line = switch (channel) {
			case PARTY, GUILD -> "/" + channel.reply + answer;
			case PRIVATE -> "/msg " + privateWith + " " + answer;
			case PUBLIC -> answer;
		};
		// Someone else's command answered in public chat waits for your OK (unless you turned that off).
		if (channel == Channel.PUBLIC && c.askBeforePublicReply && !from.equalsIgnoreCase(me())) {
			PublicChatGuard.askToAnswer(from, "!" + name, line);
			return;
		}
		// Guild chat blocks messages sent too soon after another, so guild answers wait a moment.
		Outbox.sendAfter(line, channel == Channel.GUILD ? c.guildReplyDelay * 500L : 0);
	}

	/** The chat a line of your own showed up in (party, guild or public), or null if it isn't a line from you. */
	static Channel channelOfOwn(String text) {
		String me = me();
		Matcher m;
		if ((m = PARTY.matcher(text)).matches()) return m.group(1).equalsIgnoreCase(me) ? Channel.PARTY : null;
		if ((m = GUILD.matcher(text)).matches()) return m.group(1).equalsIgnoreCase(me) ? Channel.GUILD : null;
		if (PRIVATE.matcher(text).matches()) return null;
		Chat.Speaker s = Chat.speaker(text);
		return s != null && !s.staffChat() && s.name().equalsIgnoreCase(me) ? Channel.PUBLIC : null;
	}

	/** Whether a line you typed is one of the chat commands Zenith answers (including "how do you dig"). */
	public static boolean isCommandText(String message) {
		String said = message.trim();
		if (said.toLowerCase(Locale.ROOT).contains("how do you dig")) return Config.get().commandOn("dig");
		if (!said.startsWith("!")) return false;
		String body = said.substring(1).trim();
		int space = body.indexOf(' ');
		String name = (space < 0 ? body : body.substring(0, space)).toLowerCase(Locale.ROOT);
		Command cmd = COMMANDS.stream().filter(k -> k.name.equals(name)).findFirst().orElse(null);
		if (cmd == null) cmd = custom(name);
		return cmd != null && Config.get().commandOn(cmd.name);
	}

	/** One of your own commands with this name, if it's on and has an answer. */
	private static Command custom(String name) {
		for (Config.CustomCommand cc : Config.get().customCommands) {
			if (!cc.on || cc.name == null || cc.reply == null || cc.reply.isBlank()) continue;
			if (!cc.name.trim().equalsIgnoreCase(name)) continue;
			String reply = cc.reply.trim();
			return new Command(name, "!" + name, "", (from, arg) -> reply.replace("{sender}", from).replace("{me}", me()).replace("{arg}", arg).trim());
		}
		return null;
	}

	/** Names of your own commands that are on, for /z help. */
	public static List<String> customNames() {
		return Config.get().customCommands.stream().filter(cc -> cc.on && cc.name != null && !cc.name.isBlank() && cc.reply != null && !cc.reply.isBlank())
				.map(cc -> cc.name.trim().toLowerCase(Locale.ROOT)).filter(n -> COMMANDS.stream().noneMatch(k -> k.name.equals(n))).toList();
	}

	private static boolean answers(Channel channel) {
		Config c = Config.get();
		return switch (channel) {
			case PARTY -> c.replyParty;
			case GUILD -> c.replyGuild;
			case PRIVATE -> c.replyPrivate;
			case PUBLIC -> c.replyPublic;
		};
	}

	/** The name given, if it's a name, else whoever typed the command. */
	private static String who(String from, String arg) {
		String first = arg.split("\\s+")[0];
		return first.matches("\\w{1,16}") ? first : from;
	}

	private static String me() {
		var p = Minecraft.getInstance().player;
		return p == null ? "I" : p.getGameProfile().name();
	}

	private static String location() {
		return switch (Area.place()) {
			case END -> "the End";
			case VOID_SEPULTURE -> "the Void Sepulture";
			case CRYPTS -> "the Crypts";
			case DUNGEON -> "a Dungeon";
			case HUB -> "the Hub";
			case RUINS -> "the Ruins";
			case RIFT -> "the Rift";
			case UNKNOWN -> "somewhere unknown";
		};
	}
}
