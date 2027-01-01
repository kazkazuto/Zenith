package dev.zenith.feature.party;

import java.util.*;

/** One party on the board, or a saved setup for one. The names match what the relay sends. */
public final class Listing {
	/** The parts of the game a party can be in. The relay calls this the region. */
	public static final List<String> AREAS = List.of("The End", "The Rift", "Wormhole", "Void Sepulture", "Crypts", "Hub", "Anywhere");
	/** What can be asked for, in the order the host page goes through them. */
	public static final List<String> NEEDS = List.of("", "skill:combat", "skill:mining", "slayer:enderman", "slayer:zombie", "slayer:wolf", "skill:catacombs", "skill:taming", "skill:fishing");

	public String id = "", host = "", title = "", note = "", region = "", need = "";
	public PartyType type = PartyType.DRAGONS;
	public List<String> tags = new ArrayList<>();
	/** Who is in it, the host first. Older games and boards don't say. */
	public List<String> names = new ArrayList<>();
	public int size = 3, members = 1, level;
	public boolean auto = true;
	public long since;

	public static Listing of(PartyType type) {
		Listing l = new Listing();
		l.type(type);
		return l;
	}

	/** Switches the type, with its usual size and place. */
	public void type(PartyType to) {
		type = to;
		size = to.size;
		region = to.region;
		tags.removeIf(t -> !PartyTags.fits(t, to));
	}

	public Listing copy() {
		Listing l = new Listing();
		l.id = id;
		l.host = host;
		l.title = title;
		l.note = note;
		l.region = region;
		l.need = need;
		l.type = type;
		l.tags = new ArrayList<>(tags);
		l.names = new ArrayList<>(names);
		l.size = size;
		l.members = members;
		l.level = level;
		l.auto = auto;
		l.since = since;
		return l;
	}

	public String name() {
		return title.isBlank() ? type.label : title;
	}

	public boolean full() {
		return members >= size;
	}

	/** Whatever a file or somebody's game says, made safe to draw. */
	public Listing clean() {
		if (type == null) type = PartyType.DRAGONS;
		title = dev.zenith.core.Slurs.clean(words(title, 32));
		note = dev.zenith.core.Slurs.clean(words(note, 90));
		region = words(region, 20);
		host = words(host, 16);
		id = id == null ? "" : id;
		size = Math.clamp(size, 2, 10);
		members = Math.clamp(members, 1, size);
		if (need == null || !need.matches("(skill|slayer):[a-z_]{1,20}")) need = "";
		level = need.isEmpty() ? 0 : Math.clamp(level, 1, most(need));
		List<String> kept = new ArrayList<>();
		if (tags != null) for (String t : tags) if (PartyTags.valid(t) && !kept.contains(t) && kept.size() < PartyTags.MOST) kept.add(t);
		tags = kept;
		List<String> who = new ArrayList<>();
		if (names != null) for (String n : names) if (n != null && n.matches("\\w{1,16}") && !who.contains(n) && who.size() < members) who.add(n);
		names = who;
		return this;
	}

	static String words(String s, int most) {
		if (s == null) return "";
		s = s.replaceAll("§.?|\\p{Cntrl}|\\p{Cf}", "").strip();
		return s.length() > most ? s.substring(0, most) : s;
	}

	public static int most(String need) {
		return need.startsWith("slayer:") ? 9 : need.equals("skill:combat") ? 60 : 50;
	}

	public static String needName(String need) {
		return switch (need) {
			case "" -> "Anyone";
			case "slayer:enderman" -> "Voidgloom";
			case "slayer:zombie" -> "Revenant";
			case "slayer:wolf" -> "Sven";
			default -> {
				String n = need.substring(need.indexOf(':') + 1).replace('_', ' ');
				yield Character.toUpperCase(n.charAt(0)) + n.substring(1);
			}
		};
	}

	public String asks() {
		return need.isEmpty() ? "Anyone" : needName(need) + " " + level;
	}
}
