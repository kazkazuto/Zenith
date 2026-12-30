package dev.zenith.feature.party;

import com.google.gson.*;
import dev.zenith.core.*;
import dev.zenith.setting.*;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.*;
import net.minecraft.util.Util;

import java.util.*;

/**
 * The party finder: a live board of parties hosted by Zenith players. Hosting puts yours up; asking to join tells the
 * host at once, whose game sends the real /p invite, which yours then accepts.
 */
public final class PartyFinder extends Feature {
	public enum Ding {CHIME, BELL, PLING, LEVEL_UP, OFF}

	/** Somebody who wants in. */
	public static final class Request {
		public final String id, name;
		public final long at = Util.getMillis();
		private boolean told;

		Request(String id, String name) {
			this.id = id;
			this.name = name;
		}
	}

	static final Gson GSON = new Gson();
	private static final long ASK_MS = 90_000;
	static PartyFinder it;

	final BoolSetting accept = add(new BoolSetting("accept", "Join when invited", "Accepts the invite from a party you asked to join. Other invites are left to you.", true));
	final BoolSetting unmet = add(new BoolSetting("unmet", "Turn down who doesn't qualify", "Says no by itself when a player's level is below what your party asks for. Off, you decide.", false));
	final BoolSetting takeDown = add(new BoolSetting("takeDown", "Take down when full", "Removes your party from the board once it fills up. Off, it stays up as full and opens again if someone leaves.", false));
	final BoolSetting chatHost = add(new BoolSetting("chatHost", "Party chat when hosting", "Switches you to party chat (/pc) once somebody is in the party you're hosting.", false));
	final BoolSetting chatJoin = add(new BoolSetting("chatJoin", "Party chat when joining", "Switches you to party chat (/pc) when you join someone's party.", false));
	final IntSetting idle = add(new IntSetting("idle", "Take down after", "How long your party stays up without anybody joining or asking.", 30, 5, 120, " min"));
	final BoolSetting showNote = add(new BoolSetting("note", "Show notes", "The host's note on each party.", true));
	final BoolSetting showTags = add(new BoolSetting("tags", "Show tags", "The tags on each party.", true));
	final BoolSetting tint = add(new BoolSetting("tint", "Color by type", "Tints each party in the color of what it's for.", true));
	final IntSetting columns = add(new IntSetting("columns", "Columns", "The most parties side by side. It uses fewer when they don't fit.", 3, 1, 4, ""));
	final ChoiceSetting<Ding> ding = add(new ChoiceSetting<>("ding", "Sound", "Plays when someone asks to join, when you're let in, and for alerts.", Ding.CHIME)).preview(PartyFinder::ring);
	final BoolSetting alertFit = add(new BoolSetting("alertFit", "Only alert if I qualify", "Skips alerts for parties that ask for a higher level than yours.", true));
	private final Map<PartyType, BoolSetting> alerts = new EnumMap<>(PartyType.class);

	private static final Map<String, Listing> BOARD = new LinkedHashMap<>();
	private static final List<Request> REQUESTS = new ArrayList<>();
	private static final Map<String, Long> INVITED = new HashMap<>();
	private static String myId = "";
	private static Listing mine, asked;
	private static long askedAt, busyAt, clock, screenAt = -60_000, sentAt;
	private static boolean resend, samples, chatted;
	private static int ticks;

	public PartyFinder() {
		super("partyFinder", "Party Finder", "Find or host parties for dragons, wardens, the Disturbed and wormholes, live with every Zenith player on DragSim.", Category.SOCIAL, true);
		it = this;
		add(new ActionSetting("open", "Open the party finder", "/zpf and /z party open it too.", "Open", PartyScreen::open));
		for (PartyType t : PartyType.values())
			alerts.put(t, add(new BoolSetting("alert" + t.name(), "Alert: " + t.label, "Tells you when a new " + t.label + " party is listed, even with the party finder closed.", false)));
	}

	@Override
	public void init() {
		Party.init();
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> mc.execute(() -> {
			if ((enabled() || PartyPanel.on()) && !Party.in() && here()) Party.refresh();
		}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> {
			Party.clear();
			stop(null);
		}));
	}

	static boolean here() {
		var server = Minecraft.getInstance().getCurrentServer();
		return server != null && DragSimOnly.isDragSim(server.ip);
	}

	private void tick(Minecraft mc) {
		if (mc.player == null) {
			PartyRelay.tick(false);
			return;
		}
		if (++ticks % 5 != 0) return;
		Party.tick(mc);
		if (samples) return;
		long now = Util.getMillis();
		if (!enabled() && mine != null) stop(null);
		boolean alerting = here() && alerts.values().stream().anyMatch(BoolSetting::on);
		// A moment longer after the screen closes, so going back to it is instant.
		boolean wanted = enabled() && (here() || PartyRelay.testName != null) && (now - screenAt < 20_000 || mine != null || asked != null || alerting);
		PartyRelay.tick(wanted);
		if (!wanted && !BOARD.isEmpty()) BOARD.clear();
		if (asked != null && now - askedAt > ASK_MS) {
			Toasts.show("§7No answer from §f" + asked.host, false);
			cancel();
		}
		if (mine != null) hosting(now);
	}

	private void hosting(long now) {
		if (!Party.leads()) {
			stop("§7Your party was taken down: you're not its leader anymore");
			return;
		}
		INVITED.values().removeIf(at -> now - at > 60_000);
		if (chatHost.on() && !chatted && Party.size() > 1) {
			chatted = true;
			Party.chatHere();
		}
		List<String> names = names(mine);
		if (!names.equals(mine.names)) {
			mine.names = names;
			resend = true;
		}
		if (mine.members != Math.min(Party.size(), mine.size)) {
			mine.members = Math.min(Party.size(), mine.size);
			busyAt = now;
			resend = true;
			if (mine.full() && takeDown.on()) {
				stop("§aYour party is full §7and off the board");
				return;
			}
		}
		if (now - busyAt > idle.get() * 60_000L && !mine.full()) {
			stop("§7Your party was taken down after " + idle.get() + " quiet minutes");
			return;
		}
		if (resend && now - sentAt > 400 && live()) {
			resend = false;
			sentAt = now;
			PartyRelay.send("host", "party", mine);
		}
		for (Request r : List.copyOf(REQUESTS)) {
			if (Party.has(r.name) || now - r.at > ASK_MS) {
				REQUESTS.remove(r);
				continue;
			}
			Boolean fits = Levels.meets(r.name, mine);
			if (fits == null && Levels.of(r.name, mine.need) == -1 && now - r.at < 4000) continue;
			if (Boolean.FALSE.equals(fits) && unmet.on()) answer(r, false);
			else if (Boolean.TRUE.equals(fits) && mine.auto && room()) answer(r, true);
			else if (!r.told) {
				r.told = true;
				Toasts.show("§f" + r.name + " §7wants to join" + (Boolean.FALSE.equals(fits) ? " §c(" + Listing.needName(mine.need) + " " + Levels.of(r.name, mine.need) + ")" : ""), mine.type.color);
				ring();
			}
		}
	}

	/** Who's in your party, you first. */
	private static List<String> names(Listing l) {
		List<String> out = new ArrayList<>(List.of(Party.me()));
		for (Party.Member m : Party.members()) if (!m.name().equalsIgnoreCase(Party.me()) && out.size() < l.size) out.add(m.name());
		return out;
	}

	/** Those already invited have a place kept for them. */
	private static boolean room() {
		return Party.size() + INVITED.size() < mine.size;
	}

	static void ring() {
		SoundEvent s = switch (it.ding.get()) {
			case CHIME -> SoundEvents.NOTE_BLOCK_CHIME.value();
			case BELL -> SoundEvents.NOTE_BLOCK_BELL.value();
			case PLING -> SoundEvents.NOTE_BLOCK_PLING.value();
			case LEVEL_UP -> SoundEvents.PLAYER_LEVELUP;
			case OFF -> null;
		};
		var player = Minecraft.getInstance().player;
		if (s != null && player != null) player.playSound(s, .8f, 1.4f);
	}

	// ------------------------------------------------------------------ what the screen uses

	/** Called while the screen is open. */
	public static void watching() {
		screenAt = Util.getMillis();
	}

	public static PartyFinder feature() {
		return it;
	}

	public static boolean live() {
		return PartyRelay.state() == PartyRelay.State.LIVE;
	}

	public static String status() {
		if (!it.enabled()) return "The party finder is off";
		if (!here() && PartyRelay.testName == null) return "Join DragSim to see parties";
		return live() ? "" : PartyRelay.why().isEmpty() ? "Connecting…" : PartyRelay.why();
	}

	public static void retry() {
		PartyRelay.retry();
	}

	public static Collection<Listing> board() {
		return BOARD.values();
	}

	public static Listing mine() {
		return mine;
	}

	public static Listing asked() {
		return asked;
	}

	public static List<Request> requests() {
		return REQUESTS;
	}

	public static boolean isMine(Listing l) {
		return !myId.isEmpty() && myId.equals(l.id);
	}

	/** Whether it's the party you're in, yours or somebody else's. */
	public static boolean isIn(Listing l) {
		return isMine(l) || Party.in() && Party.has(l.host);
	}

	/** How long ago it was listed, in milliseconds, by the board's own clock. */
	public static long age(Listing l) {
		return Math.max(0, System.currentTimeMillis() + clock - l.since);
	}

	public boolean notes() { return showNote.on(); }
	public boolean tagged() { return showTags.on(); }
	public boolean tinted() { return tint.on(); }
	public int across() { return columns.get(); }

	/** Puts a party up, or changes the one that is. */
	public static boolean host(Listing from) {
		if (TestMode.blocks("a party on the board: " + from.name())) return false;
		if (!Party.leads()) {
			Toasts.show("§7Only §f" + Party.leader() + "§7, the party leader, can host", false);
			return false;
		}
		if (Party.size() >= from.size) {
			Toasts.show("§7Your party already has " + Party.size() + " players", false);
			return false;
		}
		boolean fresh = mine == null;
		if (asked != null) cancel();
		mine = from.copy().clean();
		mine.members = Party.size();
		mine.names = names(mine);
		if (fresh) chatted = false;
		busyAt = Util.getMillis();
		resend = true;
		Toasts.show(fresh ? "§aYour party is up: §f" + mine.name() : "§aYour party was updated", mine.type.color);
		return true;
	}

	/** Takes a deleted tag off the party that's up. */
	static void untag(String tag) {
		if (mine != null && mine.tags.remove(tag)) resend = true;
	}

	/** Takes your party down, saying why when there's something to say. */
	public static void stop(String why) {
		if (mine == null) return;
		mine = null;
		REQUESTS.clear();
		INVITED.clear();
		PartyRelay.send("close");
		if (why != null) Toasts.show(why, false);
	}

	public static void ask(Listing l) {
		if (TestMode.blocks("a request to join " + l.host)) return;
		if (!live() || l.full() || isIn(l)) return;
		if (mine != null) stop("§7Your own party was taken down");
		if (Party.in()) Outbox.send("/p leave");
		asked = l.copy();
		askedAt = Util.getMillis();
		PartyRelay.send("ask", "id", l.id);
	}

	public static void cancel() {
		if (asked == null) return;
		asked = null;
		PartyRelay.send("cancel");
	}

	public static void answer(Request r, boolean yes) {
		REQUESTS.remove(r);
		busyAt = Util.getMillis();
		if (yes) {
			INVITED.put(r.name.toLowerCase(Locale.ROOT), Util.getMillis());
			Outbox.send("/p invite " + r.name);
		}
		PartyRelay.send("answer", "id", r.id, "ok", yes, "why", yes ? "" : mine != null && Boolean.FALSE.equals(Levels.meets(r.name, mine)) ? "This party needs " + mine.asks() : "");
	}

	// ------------------------------------------------------------------ what the party and the board say

	static void joined(String name) {
		INVITED.remove(name.toLowerCase(Locale.ROOT));
		REQUESTS.removeIf(r -> r.name.equalsIgnoreCase(name));
	}

	static void youJoined() {
		if (it != null && it.enabled() && it.chatJoin.on()) Party.chatHere();
	}

	/** {@code only} when the server just said there is no party, which it also does before the first one. */
	static void partyGone(boolean only) {
		if (!only && mine != null) stop("§7Your party was taken down");
	}

	static void invited(String host) {
		if (asked == null || !asked.host.equalsIgnoreCase(host) || !it.accept.on()) return;
		Toasts.show("§aJoining §f" + host + "§a's party", asked.type.color);
		asked = null;
		ring();
		Outbox.send("/p accept " + host);
	}

	static void hear(JsonObject o) {
		try {
			switch (o.get("t").getAsString()) {
				case "hi" -> {
					myId = o.get("id").getAsString();
					clock = o.get("now").getAsLong() - System.currentTimeMillis();
					BOARD.clear();
					for (JsonElement e : o.getAsJsonArray("parties")) put(e);
					// Back after a dropped connection: say again what was going on.
					resend = mine != null;
					if (mine == null && BOARD.containsKey(myId)) PartyRelay.send("close");
					if (asked != null) PartyRelay.send("ask", "id", asked.id);
				}
				case "party" -> {
					String id = o.getAsJsonObject("party").get("id").getAsString();
					boolean fresh = !BOARD.containsKey(id);
					Listing l = put(o.get("party"));
					if (fresh && l != null) alert(l);
				}
				case "gone" -> BOARD.remove(o.get("id").getAsString());
				case "asked" -> asks(o.get("id").getAsString(), Listing.words(o.get("name").getAsString(), 16));
				case "unasked" -> {
					String id = o.get("id").getAsString();
					REQUESTS.removeIf(r -> r.id.equals(id));
				}
				case "answer" -> answered(o);
				case "error" -> Toasts.show("§7" + Listing.words(o.get("why").getAsString(), 80), false);
				default -> {
				}
			}
		} catch (RuntimeException e) {
			dev.zenith.Zenith.LOG.debug("Party finder message skipped: {}", o, e);
		}
	}

	private static Listing put(JsonElement e) {
		try {
			Listing l = GSON.fromJson(e, Listing.class);
			// A type or name this version can't show is left out.
			if (l == null || !e.getAsJsonObject().has("type") || GSON.fromJson(e.getAsJsonObject().get("type"), PartyType.class) == null) return null;
			l.clean();
			if (!Players.NAME.matcher(l.host).matches() || l.id.isEmpty()) return null;
			BOARD.put(l.id, l);
			return l;
		} catch (RuntimeException ex) {
			return null;
		}
	}

	private static void asks(String id, String name) {
		if (mine == null || !Players.NAME.matcher(name).matches()) return;
		if (PartyBook.get().hidden.contains(name)) {
			PartyRelay.send("answer", "id", id, "ok", false, "why", "");
			return;
		}
		REQUESTS.removeIf(r -> r.id.equals(id));
		REQUESTS.add(new Request(id, name));
		busyAt = Util.getMillis();
		Levels.of(name, mine.need);
		it.hosting(busyAt);
	}

	private static void answered(JsonObject o) {
		if (asked == null || !asked.id.equals(o.get("id").getAsString())) return;
		if (o.get("ok").getAsBoolean()) {
			// The invite itself comes through the server, and may already be here.
			Toasts.show("§f" + asked.host + " §alet you in", asked.type.color);
			askedAt = Util.getMillis();
			return;
		}
		String why = Listing.words(o.get("why").getAsString(), 80);
		Toasts.show("§f" + asked.host + "§7: " + (why.isEmpty() ? "Not this time" : why), false);
		asked = null;
	}

	private static void alert(Listing l) {
		if (isIn(l) || Party.in() || mine != null || !it.alerts.get(l.type).on() || PartyBook.get().hidden.contains(l.host)) return;
		if (Minecraft.getInstance().screen instanceof PartyScreen) return;
		if (it.alertFit.on() && Boolean.FALSE.equals(Levels.meets(Party.me(), l))) return;
		Toasts.show("§f" + l.host + " §7is hosting §f" + l.name() + " §7" + l.members + "/" + l.size, l.type.color);
		ring();
	}

	/** /zpf <words>: the saved setup that fits best, hosted at once. */
	public static void quick(String words) {
		String w = words.strip().toLowerCase(Locale.ROOT);
		Listing best = null;
		for (Listing l : PartyBook.get().presets) {
			String name = l.name().toLowerCase(Locale.ROOT);
			if (name.equals(w)) {
				best = l;
				break;
			}
			if (best == null && (name.contains(w) || l.type.label.toLowerCase(Locale.ROOT).contains(w))) best = l;
		}
		if (best == null) Say.say("§cNo saved party called §f" + words + "§c. /zpf shows them.");
		else if (!it.enabled()) Say.say("§cTurn on Party Finder in the Zenith menu first.");
		else host(best);
	}

	// ------------------------------------------------------------------ samples, for the preview and the tests

	static void sample(boolean hosting) {
		// Your own party goes down first, rather than being mixed up with these.
		if (!samples) stop(null);
		PartyRelay.tick(false);
		samples = true;
		BOARD.clear();
		REQUESTS.clear();
		mine = asked = null;
		myId = "me";
		long now = System.currentTimeMillis();
		clock = 0;
		Object[][] made = {
			{"Kamena", PartyType.GOLDEN, "Gdrags all night", "Eyes split three ways, loot is yours.", 3, 2, "skill:combat", 50, "dps,eyes_split,golden_droplet,terminator,back_to_back", 2},
			{"NightStary", PartyType.WARDEN, "Rift Wardens", "Killing wardens, bring something for the defenders.", 4, 2, "skill:combat", 55, "defender_killer,warden_heart,own_drops,hyperion", 5},
			{"Sarlikas", PartyType.CORE, "Core rush", "Mining for the wormhole now. We warp in, break the core and leave.", 3, 2, "", 0, "pleader,core_rush,everyone_leaves_after", 1},
			{"J3o8", PartyType.WORMHOLE, "Slayers in wormhole", "", 3, 1, "slayer:enderman", 7, "slayers,stay_together,chill,Goop hunting#4ade80", 9},
			{"Defungus", PartyType.DRAGONS, "Superior hunt", "Placing 4 eyes each.", 3, 3, "skill:combat", 45, "stacker,superior,bring_own_eyes,ready_now", 14},
			{"Arav05", PartyType.DISTURBED, "Disturbed", "Handle or nothing.", 4, 3, "skill:combat", 60, "handle_hunt,mob_clearer,experienced,voice_chat", 21},
			{"Kaz_Star", PartyType.ORION, "Ophion hunt", "Legendary Ladon or better.", 4, 2, "", 0, "need_legendary_ladon,ophion,share_hoard_spawns", 3},
			{"Finnzius", PartyType.ANCIENT, "Ancient drags", "First time is fine, I'll show you how it goes.", 3, 1, "", 0, "beginners_welcome,teaching,relaxed", 33}};
		for (Object[] m : made) {
			Listing l = Listing.of((PartyType) m[1]);
			l.id = l.host = (String) m[0];
			l.title = (String) m[2];
			l.note = (String) m[3];
			l.size = (int) m[4];
			l.members = (int) m[5];
			l.need = (String) m[6];
			l.level = (int) m[7];
			l.tags = new ArrayList<>(List.of(((String) m[8]).split(",")));
			l.names = new ArrayList<>(List.of(l.host, "Allvatar", "uwuRamen", "ImTrueMonkey").subList(0, l.members));
			l.since = now - (int) m[9] * 60_000L;
			BOARD.put(l.id, l.clean());
		}
		if (!hosting) return;
		mine = PartyBook.starters().getFirst();
		mine.id = "me";
		mine.members = 2;
		mine.names = new ArrayList<>(List.of(Party.me().isEmpty() ? "You" : Party.me(), "Kamena"));
		mine.auto = false;
		REQUESTS.add(new Request("a", "Allvatar"));
		REQUESTS.add(new Request("b", "uwuRamen"));
		REQUESTS.forEach(r -> r.told = true);
	}

	static void forget() {
		samples = false;
		BOARD.clear();
		REQUESTS.clear();
		INVITED.clear();
		mine = asked = null;
		myId = "";
	}
}
