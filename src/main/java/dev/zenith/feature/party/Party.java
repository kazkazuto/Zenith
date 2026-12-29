package dev.zenith.feature.party;

import dev.zenith.core.*;
import dev.zenith.feature.Friends;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.*;
import net.minecraft.util.Util;

import java.util.*;
import java.util.regex.*;

/**
 * Who is in your party, from what the server says: joins, leaves, transfers and the /p list. Anything about the party it
 * doesn't recognize makes it ask for the list again, quietly, so it never stays wrong for long.
 */
public final class Party {
	public record Member(String name, String rank, int rankColor, int nameColor, boolean online, boolean leader) {
		Member with(boolean leads) {
			return new Member(name, rank, rankColor, nameColor, online, leads);
		}
	}

	private static final String WHO = "(?:\\[([^\\]]{1,20})] )?(\\w{1,16})(?: [^\\w\\s\\[●]{1,3})?";
	private static final Pattern RULE = Pattern.compile("[-=▬]{10,}"), HEADER = Pattern.compile("Party Members \\((\\d+)\\)"),
		ROLE = Pattern.compile("Party (Leader|Moderators?|Members?): (.*)"), LISTED = Pattern.compile(WHO + " ?●"),
		JOINED = Pattern.compile(WHO + " joined the party\\."), LEFT = Pattern.compile(WHO + " (?:has left|left|has been (?:removed|kicked) from|was (?:removed|kicked) from) the party\\b.*"),
		GONE = Pattern.compile("You (?:left the party\\.|(?:have been|were) (?:kicked|removed) from the party\\b.*|are not in a party\\.)|(?:" + WHO + "|The party) (?:has disbanded the party|was disbanded|has been disbanded)\\b.*"),
		MOVED = Pattern.compile("The party was transferred to " + WHO + " (?:by|because) .*"),
		INVITED = Pattern.compile(WHO + " invited " + WHO + " to the party! They have (\\d+) seconds to accept\\."),
		INVITE = Pattern.compile(WHO + " has invited you to join their party!");

	private static final List<Member> MEMBERS = new ArrayList<>();
	private static final Map<String, Long> WAITING = new LinkedHashMap<>();
	private static final List<Member> LIST = new ArrayList<>();
	private static final Pattern CHANNEL = Pattern.compile("(?:You are now (?:chatting in|in the) (\\w+)(?: channel)?\\.?|(Party|Global|Guild|Instance) chat enabled\\..*)");
	/** Whether what you type goes to the party, as far as the server has said. */
	private static boolean partyChat;
	private static long switchedAt;
	private static boolean listing, quiet;
	private static long askedAt = -60_000, refreshAt;

	private Party() {
	}

	static void init() {
		Chat.listen(l -> read(l.component(), l.text()));
		Chat.hide(l -> {
			if (!quiet) return false;
			if (Util.getMillis() - askedAt > 4000) return quiet = false;
			boolean ours = l.text().contains("Party Members (") || l.text().strip().equals("You are not in a party.");
			if (ours) quiet = false;
			return ours;
		});
	}

	public static List<Member> members() {
		return MEMBERS;
	}

	public static boolean in() {
		return !MEMBERS.isEmpty();
	}

	/** You count as one before anybody has joined. */
	public static int size() {
		return Math.max(1, MEMBERS.size());
	}

	public static boolean has(String name) {
		return find(name) != null;
	}

	public static Member find(String name) {
		for (Member m : MEMBERS) if (m.name.equalsIgnoreCase(name)) return m;
		return null;
	}

	/** Whether you could invite: the leader, or in no party yet. */
	public static boolean leads() {
		Member me = find(me());
		return !in() || me != null && me.leader;
	}

	public static String leader() {
		for (Member m : MEMBERS) if (m.leader) return m.name;
		return "";
	}

	/** Players invited who haven't answered yet. */
	public static Collection<String> waiting() {
		WAITING.values().removeIf(until -> until < Util.getMillis());
		return WAITING.keySet();
	}

	/** Sends what you type to the party from here on. /pc switches back and forth, so a switch the wrong way is put right. */
	static void chatHere() {
		if (partyChat || switchedAt > 0 && Util.getMillis() - switchedAt < 8000) return;
		switchedAt = Util.getMillis();
		Outbox.send("/pc");
	}

	private static void channel(String text) {
		Matcher m = CHANNEL.matcher(text.strip());
		if (!m.matches()) return;
		partyChat = (m.group(1) == null ? m.group(2) : m.group(1)).equalsIgnoreCase("party");
		boolean ours = switchedAt > 0 && Util.getMillis() - switchedAt < 8000;
		switchedAt = 0;
		// It was on already, from before the game said so.
		if (ours && !partyChat && in()) Outbox.send("/pc");
	}

	static String me() {
		return Players.me();
	}

	/** Asks the server who's in the party, keeping the answer out of chat. */
	public static void refresh() {
		refreshAt = Util.getMillis();
	}

	static void tick(Minecraft mc) {
		if (refreshAt == 0 || Util.getMillis() < refreshAt || mc.getConnection() == null) return;
		if (Util.getMillis() - askedAt < 2500) return;
		refreshAt = 0;
		askedAt = Util.getMillis();
		quiet = true;
		mc.getConnection().sendCommand("p list");
	}

	static void clear() {
		MEMBERS.clear();
		WAITING.clear();
		LIST.clear();
		listing = quiet = partyChat = false;
		refreshAt = switchedAt = 0;
	}

	static void read(Component component, String text) {
		channel(text);
		boolean block = text.indexOf('\n') >= 0 || listing;
		if (!block && !text.contains("arty")) return;
		Colors colors = new Colors(component);
		boolean ruled = false, known = false, party = false;
		int from = 0;
		for (String raw : text.split("\n")) {
			int at = from;
			from += raw.length() + 1;
			String line = raw.strip();
			if (line.isEmpty()) continue;
			if (RULE.matcher(line).matches()) {
				ruled = true;
				if (listing && !LIST.isEmpty()) finish();
				continue;
			}
			party |= line.contains("party");
			known |= line(line, at + raw.indexOf(line), colors);
		}
		if (listing && !LIST.isEmpty() && text.indexOf('\n') >= 0) finish();
		// The server said something new about the party.
		if (ruled && party && !known) refreshAt = Util.getMillis() + 600;
	}

	private static boolean line(String t, int at, Colors colors) {
		Matcher m = HEADER.matcher(t);
		if (m.matches()) {
			listing = true;
			LIST.clear();
			return true;
		}
		if ((m = ROLE.matcher(t)).matches() && listing) {
			boolean leader = m.group(1).equals("Leader");
			Matcher who = LISTED.matcher(m.group(2));
			while (who.find()) LIST.add(member(who, 1, at + m.start(2), colors, leader, colors.online(at + m.start(2) + who.end() - 1)));
			return true;
		}
		if ((m = JOINED.matcher(t)).matches()) {
			String name = m.group(2);
			WAITING.keySet().removeIf(name::equalsIgnoreCase);
			if (name.equalsIgnoreCase(me())) {
				MEMBERS.clear();
				// Yours alone until the list says who else is here.
				refreshAt = Util.getMillis() + 400;
				PartyFinder.youJoined();
			} else if (!has(name)) {
				if (!in() && !me().isEmpty()) {
					MEMBERS.add(new Member(me(), "", 0xFFFFFFFF, 0xFFFFFFFF, true, true));
					refreshAt = Util.getMillis() + 600;
				}
				MEMBERS.add(member(m, 1, at, colors, false, true));
			}
			PartyFinder.joined(name);
			return true;
		}
		if (GONE.matcher(t).matches()) {
			MEMBERS.clear();
			WAITING.clear();
			PartyFinder.partyGone(t.startsWith("You are"));
			return true;
		}
		if ((m = LEFT.matcher(t)).matches()) {
			String name = m.group(2);
			if (name.equalsIgnoreCase(me())) MEMBERS.clear();
			else MEMBERS.removeIf(x -> x.name.equalsIgnoreCase(name));
			return true;
		}
		if ((m = MOVED.matcher(t)).matches()) {
			String name = m.group(2);
			MEMBERS.replaceAll(x -> x.with(x.name.equalsIgnoreCase(name)));
			if (!has(name) || t.contains(" because ")) refreshAt = Util.getMillis() + 600;
			return true;
		}
		if ((m = INVITED.matcher(t)).matches()) {
			WAITING.put(m.group(4), Util.getMillis() + Integer.parseInt(m.group(5)) * 1000L);
			return true;
		}
		if ((m = INVITE.matcher(t)).matches()) {
			PartyFinder.invited(m.group(2));
			return true;
		}
		return t.startsWith("You have ") && t.contains(" seconds to accept") || t.contains(" warped the party to ") || t.contains("Party Leader, ");
	}

	private static void finish() {
		listing = false;
		LIST.sort(Comparator.comparing(m -> !m.leader));
		MEMBERS.clear();
		MEMBERS.addAll(LIST);
		LIST.clear();
	}

	private static Member member(Matcher m, int group, int at, Colors colors, boolean leader, boolean online) {
		String rank = m.group(group) == null ? "" : m.group(group);
		return new Member(m.group(group + 1), rank, rank.isEmpty() ? 0xFFFFFFFF : Friends.readable(colors.at(at + m.start(group))),
			Friends.readable(colors.at(at + m.start(group + 1))), online, leader);
	}

	/** The color of each part of a line. */
	private static final class Colors {
		private final List<int[]> spans = new ArrayList<>();
		private int length;
		/** Spaces in front, which the plain words come without. */
		private final int lead;

		Colors(Component line) {
			line.visit((style, text) -> {
				// Old color codes inside the text aren't in the plain words, so they are walked over here.
				int rgb = style.getColor() == null ? 0xFFFFFF : style.getColor().getValue();
				int start = length;
				for (int i = 0; i < text.length(); i++) {
					if (text.charAt(i) == '§' && i + 1 < text.length()) {
						if (length > start) spans.add(new int[]{start, length, rgb});
						start = length;
						var code = net.minecraft.ChatFormatting.getByCode(text.charAt(++i));
						if (code != null && code.getColor() != null) rgb = code.getColor();
						else if (code == net.minecraft.ChatFormatting.RESET) rgb = 0xFFFFFF;
					} else length++;
				}
				if (length > start) spans.add(new int[]{start, length, rgb});
				return Optional.empty();
			}, Style.EMPTY);
			String words = line.getString().replaceAll("§.", "");
			lead = words.length() - words.stripLeading().length();
		}

		int at(int index) {
			index += lead;
			for (int[] s : spans) if (index >= s[0] && index < s[1]) return s[2];
			return 0xFFFFFF;
		}

		/** The dot after a name is red or gray for somebody who's offline. */
		boolean online(int index) {
			int c = at(index), r = c >> 16 & 255, g = c >> 8 & 255;
			return g > r || g > 200;
		}
	}
}
