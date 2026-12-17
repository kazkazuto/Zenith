package dev.zenith.feature;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.Chat;
import dev.zenith.core.Entities;
import dev.zenith.core.Text;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudEditorScreen;
import dev.zenith.ui.Theme;
import dev.zenith.ui.ZenithScreen;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DragSim Advent Calendar quests. Opening the calendar reads every present's quests and progress from its tooltip
 * (the server's own numbers). Between visits Zenith counts your kills itself, the way Lazarus counts zealots: a mob the
 * server says you hurt (or you hit) that dies or vanishes near you soon after is yours. Bosses count from their
 * "... DOWN!" box. Opening the calendar again always puts the server's numbers back.
 */
public final class Advent {
	public static final class Quest {
		public String name;
		public int cur, target;

		Quest(String name, int cur, int target) {
			this.name = name;
			this.cur = cur;
			this.target = target;
		}

		public boolean done() {
			return cur >= target;
		}
	}

	public static final class Present {
		public String key, title, type = "", deadline = "";
		/** "December 14": the last day the gift can be claimed. Empty for a locked day. */
		public String claimBy = "";
		public int day;
		public boolean claimed;
		/** On the "today" paper: how many days' presents you've claimed, of how many. */
		public int daysDone, daysTotal;
		public List<Quest> quests = new ArrayList<>();
		public long readAt;

		public boolean done() {
			if (claimed) return true;
			// The "today" paper with no quests left on it has nothing to do.
			if (quests.isEmpty()) return daysTotal > 0;
			// The month's own counter, "Quest days completed", only fills on the last day: it never holds today back.
			boolean other = false;
			for (Quest q : quests) {
				if (q.name.equalsIgnoreCase("Quest days completed")) continue;
				other = true;
				if (!q.done()) return false;
			}
			return other || daysTotal > 0 || quests.stream().allMatch(Quest::done);
		}
	}

	private static final Pattern PROGRESS = Pattern.compile("^(.*?[A-Za-z)])[^A-Za-z0-9]*?\\s*([\\d,]+)\\s*/\\s*([\\d,]+)\\s*$");
	/** A quest named on a line of its own has its progress under it: "20/100 ●●○○ 20%". */
	private static final Pattern BAR = Pattern.compile("^([\\d,]+)\\s*/\\s*([\\d,]+)[^A-Za-z0-9]*?\\s*\\d{1,3}%$");
	private static final Pattern CLAIM_BY = Pattern.compile("(?:Claim|Open your present) through ([A-Z][a-z]+ \\d{1,2})");

	/** The last day the gift can be claimed (it lapses at the midnight that ends it, by your clock), or null. */
	static java.time.LocalDate due(Present p) {
		if (p.claimed || p.claimBy == null || p.claimBy.isEmpty()) return null;
		try {
			java.time.LocalDate today = java.time.LocalDate.now();
			String[] parts = p.claimBy.split(" ");
			var date = java.time.LocalDate.of(today.getYear(), java.time.Month.valueOf(parts[0].toUpperCase(Locale.ROOT)), Integer.parseInt(parts[1]));
			// Read in December and looked at in January, or the other way about.
			if (date.isBefore(today.minusMonths(6))) return date.plusYears(1);
			return date.isAfter(today.plusMonths(6)) ? date.minusYears(1) : date;
		} catch (RuntimeException e) {
			return null;
		}
	}

	/** "due Dec 14", redder the sooner it is; "" when there's nothing to claim by. */
	static String dueLabel(Present p) {
		var date = due(p);
		if (date == null) return "";
		long left = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), date);
		if (left < 0) return "§8gift expired";
		if (left == 0) {
			// The last day: what's left until midnight by your clock, worked out each time it's drawn.
			long minutes = (java.time.Duration.between(java.time.LocalDateTime.now(), date.plusDays(1).atStartOfDay()).getSeconds() + 59) / 60;
			return "§cdue in " + (minutes >= 60 ? minutes / 60 + "h " + minutes % 60 + "m" : Math.max(1, minutes) + "m");
		}
		String when = date.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, Locale.US) + " " + date.getDayOfMonth();
		return (left == 1 ? "§6" : left <= 3 ? "§e" : "§a") + "due " + when;
	}

	private static final Pattern DAY = Pattern.compile("Day (\\d{1,2})");
	private static final Pattern DAYS = Pattern.compile("(\\d{1,3})\\s*/\\s*(\\d{1,3})");
	private static final Pattern LEVEL = Pattern.compile("\\[[^\\]]*]");
	private static final Pattern DOWN = Pattern.compile("(?:THE )?([A-Z][A-Z ]+?) DOWN!");
	/** A boss's DOWN! box waiting for its "Your Damage:" line, which means the kill counts for you. */
	private static String pendingBoss;
	private static long pendingAt;
	private static final long HURT_MS = 5_000;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Every present read, in calendar order ("today" first). */
	private static Map<String, Present> presents = new LinkedHashMap<>();
	private static final Map<Integer, Long> hurtByMe = new HashMap<>();
	/** The mobs you hit, kept so a kill can still be counted if the server removes the mob with no death animation (it does in the Rift). */
	private static final Map<Integer, Entity> hurtMobs = new HashMap<>();
	/** Each hurt mob's name, kept from while its tag was still there. */
	private static final Map<Integer, String> names = new HashMap<>();
	private static final Map<Integer, Long> counted = new HashMap<>();
	private static final Set<Integer> specialsSeen = new HashSet<>();
	private static long lastZealotKill = -60_000;

	/**
	 * Something you did that can explain deaths near a line for a moment, like Lazarus's zealot tracker: a right-click
	 * ability (scythes and other ranged weapons) aimed along where you looked, or an arrow of yours in flight.
	 */
	private static final class Strike {
		final long at;
		final Vec3 a, b;
		final double radius;
		int credits;

		Strike(long at, Vec3 a, Vec3 b, double radius, int credits) {
			this.at = at;
			this.a = a;
			this.b = b;
			this.radius = radius;
			this.credits = credits;
		}

		/** How long after it a death still counts: longer for abilities, whose blasts land a moment later and whose victims fade out after. */
		long window = STRIKE_MS;

		boolean explains(Vec3 p, long now) {
			return credits > 0 && now - at <= window && distance(p, a, b) <= radius;
		}
	}

	private static final long STRIKE_MS = 1_500;
	private static final List<Strike> strikes = new ArrayList<>();
	private static Strike lastCast;
	/** Where you were when you used an ability, to follow you for a moment (teleport abilities blast where you arrive). */
	private static Vec3 castFrom;
	private static long castAt = -1;
	private static final Pattern ABILITY_HIT = Pattern.compile("^Your (.+?) hit ([\\d,]+) enem(?:y|ies)");
	private static final Map<Integer, Strike> arrows = new HashMap<>();
	private static final Map<Integer, Vec3> arrowWas = new HashMap<>();
	private static final Set<Integer> spentArrows = new HashSet<>();
	/** Names of mobs near you, kept every tick while something you did is in the air, for when one dies untagged. */
	private static final Map<Integer, String> nearNames = new HashMap<>();

	static double distance(Vec3 p, Vec3 a, Vec3 b) {
		Vec3 ab = b.subtract(a);
		double len = ab.lengthSqr();
		double t = len == 0 ? 0 : Math.clamp(p.subtract(a).dot(ab) / len, 0, 1);
		return p.distanceTo(a.add(ab.scale(t)));
	}

	private static boolean credit(Iterable<Strike> from, Vec3 p, long now) {
		for (Strike st : from) {
			if (!st.explains(p, now)) continue;
			st.credits--;
			return true;
		}
		return false;
	}

	private static boolean mob(Entity e) {
		return e instanceof LivingEntity && !(e instanceof Player) && !(e instanceof ArmorStand);
	}
	private static boolean dirty;
	private static long savedAt;

	private Advent() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("advent.json");
	}

	public static void init() {
		load();
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			if (!Text.plain(screen.getTitle()).toLowerCase(Locale.ROOT).contains("advent calendar")) return;
			// The items arrive a moment after the window opens, and update while it's open.
			int[] ticks = {0};
			ScreenEvents.afterTick(screen).register(s -> {
				if (ticks[0]++ % 10 == 0) read(container);
			});
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() && mob(entity)) {
				hurt(entity);
				if (tracking()) strikes.add(new Strike(Util.getMillis(), entity.position(), entity.position(), 4, 3));
			}
			return InteractionResult.PASS;
		});
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level.isClientSide() && tracking() && hasAbility(player)) {
				Vec3 eye = player.getEyePosition();
				// Along where you looked (scythe beams, Implosion) and wide (Wither Impact blows up around where you land).
				lastCast = new Strike(Util.getMillis(), eye, player.pick(30, 1f, false).getLocation(), 7, 12);
				lastCast.window = 3_000;
				strikes.add(lastCast);
				castFrom = player.position();
				castAt = Util.getMillis();
			}
			return InteractionResult.PASS;
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> gone(entity));
		ClientTickEvents.END_CLIENT_TICK.register(Advent::tick);
		// A warp that stays in the same world shows only as this line.
		dev.zenith.core.Chat.listen(l -> {
			String t = l.text().replaceAll("§.", "").trim();
			if (!dev.zenith.core.Chat.fromPlayer(t) && (t.startsWith("Warping to ") || t.startsWith("Sending you to "))) swapped(Util.getMillis());
		});
		Chat.listen(line -> chat(line.text()));
		Hud.register(new AdventHud());
	}

	public static Map<String, Present> presents() {
		return presents;
	}

	public static void clear() {
		presents = new LinkedHashMap<>();
		dirty = true;
	}

	// ------------------------------------------------------------------ reading the calendar

	private static List<String> lore(ItemStack stack) {
		List<String> out = new ArrayList<>();
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) for (Component c : lore.lines()) out.add(Text.plain(c).trim());
		return out;
	}

	private static void read(AbstractContainerScreen<?> screen) {
		List<ItemStack> items = new ArrayList<>();
		for (Slot sl : screen.getMenu().slots) items.add(sl.getItem());
		read(items);
	}

	/** Reads the calendar's own slots (everything but your 36 inventory slots at the end). */
	private static void read(List<ItemStack> slots) {
		int own = slots.size() - 36;
		boolean any = false;
		for (int i = 0; i < own; i++) {
			ItemStack stack = slots.get(i);
			if (stack.isEmpty()) continue;
			String name = Text.plain(stack.getHoverName()).trim();
			List<String> lore = lore(stack);
			Present p = parse(name, lore);
			if (p == null) continue;
			// A quest the server now shows as done that wasn't before (one Zenith hadn't counted to the end) celebrates too.
			Present was = presents.get(p.key);
			if (was != null && !p.claimed) for (Quest q : p.quests) {
				if (!q.done()) continue;
				for (Quest o : was.quests) if (o.name.equals(q.name) && !o.done()) completed(p.day, q.name);
			}
			presents.put(p.key, p);
			any = true;
		}
		if (any) {
			sort();
			dirty = true;
		}
	}

	/** A present (or the "today" paper) from its name and tooltip, or null if it has no quests to track. */
	public static Present parse(String name, List<String> lore) {
		String lowerName = name.toLowerCase(Locale.ROOT);
		boolean today = lowerName.startsWith("next day in");
		if (!today && !lowerName.contains("present")) return null;
		Present p = new Present();
		p.readAt = System.currentTimeMillis();
		if (today) {
			p.key = "today";
			p.title = "Today";
			p.day = 0;
		} else {
			Matcher d = DAY.matcher(name);
			boolean hasDay = d.find();
			p.day = hasDay ? Integer.parseInt(d.group(1)) : 99;
			p.key = hasDay ? "day" + p.day : name.toLowerCase(Locale.ROOT);
			p.title = name;
		}
		// The last line that could be a quest's name: not a sentence of its description.
		String heading = "";
		for (String line : lore) {
			String l = line.toLowerCase(Locale.ROOT);
			Matcher by = CLAIM_BY.matcher(line);
			if (by.find()) p.claimBy = by.group(1);
			if (l.contains("medium reward pool")) p.type = "medium";
			else if (l.contains("special reward pool")) p.type = "special";
			if (l.endsWith("present") && (l.startsWith("daily") || l.startsWith("medium") || l.startsWith("special"))) p.type = line.substring(0, line.indexOf(' ')).toLowerCase(Locale.ROOT);
			if ((l.startsWith("complete all") || l.startsWith("finish all")) && l.contains(" by ")) p.deadline = line.substring(l.indexOf(" by ") + 4).replace(".", "").trim();
			// "PRESENT OPENED" and "This present is already yours." mean it is done: it leaves the overlay.
			// "Quests completed" and "Reward expired" in a present's lore: nothing left to do, so it leaves the overlay.
			if (l.contains("quests completed") || l.contains("reward expired")) p.claimed = true;
			if (l.contains("claimed") && !l.startsWith("presents claimed") || l.contains("already opened") || l.contains("you opened")
					|| l.contains("present opened") || l.contains("already yours")) p.claimed = true;
			if (l.startsWith("presents claimed")) {
				Matcher days = DAYS.matcher(l);
				if (days.find()) {
					p.daysDone = Integer.parseInt(days.group(1));
					p.daysTotal = Integer.parseInt(days.group(2));
				}
				continue;
			}
			Matcher bar = BAR.matcher(line);
			if (bar.matches()) {
				int cur = (int) Text.number(bar.group(1)), target = (int) Text.number(bar.group(2));
				if (target > 0 && !heading.isEmpty()) p.quests.add(new Quest(heading, cur, target));
				heading = "";
				continue;
			}
			Matcher m = PROGRESS.matcher(line);
			if (!m.matches()) {
				if (!line.isEmpty() && !line.endsWith(".")) heading = line;
				continue;
			}
			String qn = m.group(1).trim();
			int cur = (int) Text.number(m.group(2)), target = (int) Text.number(m.group(3));
			if (target <= 0 || qn.isEmpty()) continue;
			p.quests.add(new Quest(qn, cur, target));
		}
		if (p.type.isEmpty()) {
			if (lowerName.contains("medium")) p.type = "medium";
			else if (lowerName.contains("special")) p.type = "special";
			else if (!today) p.type = "daily";
		}
		return p.quests.isEmpty() && !p.claimed && p.daysTotal == 0 ? null : p;
	}

	private static void sort() {
		List<Present> list = new ArrayList<>(presents.values());
		list.sort((a, b) -> a.day != b.day ? Integer.compare(a.day, b.day) : a.key.compareTo(b.key));
		Map<String, Present> m = new LinkedHashMap<>();
		for (Present p : list) m.put(p.key, p);
		presents = m;
	}

	// ------------------------------------------------------------------ counting kills

	/** Called for every damage event: the server says entityId was hurt by causeId (directly by directId). */
	public static void onDamage(int entityId, int causeId, int directId) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		int me = mc.player.getId();
		if (causeId != me && directId != me) return;
		Entity e = mc.level.getEntity(entityId);
		if (e instanceof LivingEntity && !(e instanceof Player)) hurt(e);
	}

	private static void hurt(Entity e) {
		if (!tracking()) return;
		hurtByMe.put(e.getId(), Util.getMillis());
		hurtMobs.put(e.getId(), e);
		String n = mobName(e);
		if (!n.isEmpty()) names.put(e.getId(), n);
	}

	/** Kills are watched while advent quests need them, or while something else listens for your kills (the pirate token). */
	private static boolean tracking() {
		return active() || !KILL_LISTENERS.isEmpty() && Config.get().pirateToken || NAMED.stream().anyMatch(w -> w.wanted().getAsBoolean());
	}

	private static final java.util.List<java.util.function.Consumer<Entity>> KILL_LISTENERS = new java.util.ArrayList<>();

	private record Watcher(java.util.function.BooleanSupplier wanted, java.util.function.Consumer<String> killed) {
	}

	private static final java.util.List<Watcher> NAMED = new java.util.ArrayList<>();

	/** Like {@link #onKill}, with the mob's name; kills are watched whenever {@code wanted} says so. */
	public static void watchKills(java.util.function.BooleanSupplier wanted, java.util.function.Consumer<String> killed) {
		NAMED.add(new Watcher(wanted, killed));
	}

	/** Called for every mob Zenith counts as killed by you (melee, arrows and abilities alike). */
	public static void onKill(java.util.function.Consumer<Entity> listener) {
		KILL_LISTENERS.add(listener);
	}

	private static boolean active() {
		if (!Config.get().adventTracker) return false;
		for (Present p : presents.values()) if (!p.done()) return true;
		return false;
	}

	/** "[Lv55] Zealot 13000/13000" → "Zealot". */
	public static String clean(String tag) {
		// In the Rift names are written backwards ("0003/0003 toleaZ ]55vL[" for "[Lv55] Zealot 3000/3000").
		if (reversed(tag)) tag = new StringBuilder(tag).reverse().toString();
		String s = LEVEL.matcher(tag).replaceAll(" ");
		s = s.replaceAll("[^A-Za-z' ]", " ").replaceAll("\\s+", " ").trim();
		// In the Rift only the name itself is backwards ("[Lv55] rednefeD naidisbO 10000/10000").
		String back = new StringBuilder(s).reverse().toString();
		if (!known(s) && (known(back) || dev.zenith.core.Area.place() == dev.zenith.core.Area.Place.RIFT)) return back;
		return s;
	}

	private static final String[] KNOWN = {"zealot", "bruiser", "enderman", "watcher", "obsidian defender", "warden", "endstone protector", "dragon", "voidling", "seraph"};

	/** Whether a cleaned name is one of the End's mobs (forwards). */
	private static boolean known(String name) {
		String l = name.toLowerCase(Locale.ROOT);
		for (String k : KNOWN) if (l.contains(k)) return true;
		return false;
	}

	/** Whether a name tag is written backwards: a level bracket the wrong way round, or a known mob name reversed. */
	static boolean reversed(String tag) {
		int close = tag.indexOf(']'), open = tag.indexOf('[');
		if (close >= 0 && open > close) return true;
		if (open >= 0 && close > open) return false;
		String l = tag.toLowerCase(Locale.ROOT);
		for (String w : new String[]{"tolaez", "namredne", "rehctaw", "rednefed naidisbo", "nedraw", "nogard", "rotcetorp enotsdne", "resiurb"})
			if (l.contains(w)) return true;
		return false;
	}

	/** The name of the upside-down mobs, "Dinnerbone", which says nothing about the mob; the Rift's cleaning turns it round to "enobrennid". */
	private static boolean flipped(String n) {
		return n.equalsIgnoreCase("Dinnerbone") || n.equalsIgnoreCase("enobrennid");
	}

	private static String mobName(Entity e) {
		String n = clean(Entities.name(e));
		if (!n.isEmpty() && !flipped(n)) return n;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return "";
		// The tag can be its own entity riding the mob or floating over it, with the name and the health on separate
		// lines or separate entities; the health alone cleans to nothing and is passed over.
		List<Entity> tags = new ArrayList<>(e.getPassengers());
		tags.addAll(mc.level.getEntities(e, e.getBoundingBox().inflate(0.6, 1.5, 0.6)));
		for (Entity t : tags) {
			if (t instanceof LivingEntity && !(t instanceof ArmorStand)) continue;
			String s = clean(Entities.name(t));
			if (!s.isEmpty() && !flipped(s)) return s;
		}
		return byLook(e);
	}

	/**
	 * A mob whose name tag came off (it happens in the Rift), told by what it is: wither skeletons are Obsidian
	 * Defenders, skeletons are Watchers and endermen are Zealots.
	 */
	private static String byLook(Entity e) {
		if (e instanceof net.minecraft.world.entity.monster.skeleton.WitherSkeleton) return "Obsidian Defender";
		if (e instanceof net.minecraft.world.entity.monster.skeleton.Skeleton) return "Watcher";
		if (e instanceof net.minecraft.world.entity.monster.EnderMan) return "Zealot";
		if (e instanceof net.minecraft.world.entity.monster.Slime && dev.zenith.core.Area.place() == dev.zenith.core.Area.Place.RIFT) return "Rift Slime";
		return "";
	}

	// ------------------------------------------------------------------ silent sync

	/** When we last asked the server for the calendar without showing it (-1 for not waiting), and its window. */
	private static long syncAskedAt = -1, lastSync, killSince = -1;
	private static int syncWindow = -1;

	/** Now and then (and soon after kills), asks for /advent in the background and reads the exact numbers without opening it. */
	/** When a screen (any) and a sign editor were last open: the check waits a moment after both. */
	private static long lastScreenAt, lastSignAt;

	/** The world you were last in, and when you arrived in it: a check is due soon after every swap. */
	private static net.minecraft.client.multiplayer.ClientLevel syncLevel;
	private static long swappedAt;
	private static boolean swapCheck;
	/** How long to let a new world settle before asking. */
	private static final long SETTLE_AFTER_SWAP = 3_000;
	/** And when to ask again, in case the new server wasn't up to date the first time. */
	private static final long ASK_AGAIN_AFTER_SWAP = 12_000;
	private static long askAgainAt;
	/** The hidden calendar as it stands, held open until the server has finished filling it. */
	private static List<ItemStack> syncItems;
	private static int syncTop;
	private static long syncReadAt;
	private static final long FILL_WAIT = 700, ANSWER_WAIT = 6_000;

	/** You warped or changed lobbies: the calendar is checked again, soon and once more a little later. */
	private static void swapped(long now) {
		swappedAt = now;
		askAgainAt = now + ASK_AGAIN_AFTER_SWAP;
		swapCheck = !presents.isEmpty() && Config.get().adventTracker;
	}

	private static void syncTick(Minecraft mc, long now) {
		Config c = Config.get();
		if (syncAskedAt > 0 && syncWindow < 0 && now - syncAskedAt > ANSWER_WAIT) syncAskedAt = -1;
		if (mc.screen != null) lastScreenAt = now;
		noteMining(mc, now);
		if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen) lastSignAt = now;
		// Never while a sign is open, or just after one: the server would close the sign to open the calendar. And not
		// in the gap between two menus (a menu that hands over to a sign closes first), so wait for the screen to stay shut.
		if (now - lastSignAt < 5000 || now - lastScreenAt < 2500) return;
		if (swapCheck && now - swappedAt < SETTLE_AFTER_SWAP) return;
		if (dev.zenith.feature.price.SackCheck.busy()) return;
		if (!c.adventSync || Afk.active() || syncAskedAt > 0 || mc.screen != null || mc.getConnection() == null || dev.zenith.core.Area.server() == null && !(swapCheck && now - swappedAt > 8_000)) return;
		// Nothing on screen or in chat counts a mined block, so while you're mining for a quest the calendar is asked far more.
		long every = now - minedAt < MINING_LINGERS && miningQuest() ? MINING_EVERY : Math.max(15, c.adventSyncSecs) * 1000L;
		boolean afterKills = killSince > 0 && now - killSince > 6000 && now - lastSync > 15_000;
		if (!swapCheck && !afterKills && now - lastSync < every) return;
		swapCheck = false;
		lastSync = now;
		killSince = -1;
		syncAskedAt = now;
		mc.getConnection().sendCommand("advent");
	}

	private static final long MINING_EVERY = 8_000, MINING_LINGERS = 12_000;
	/** When you were last digging end stone or obsidian. */
	private static long minedAt = -MINING_LINGERS;

	private static void noteMining(Minecraft mc, long now) {
		if (mc.level == null || mc.screen != null || !mc.options.keyAttack.isDown() || !(mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit)) return;
		var state = mc.level.getBlockState(hit.getBlockPos());
		// A mined-out node turns to sandstone or black concrete while you're still on it.
		if (state.is(net.minecraft.world.level.block.Blocks.END_STONE) || state.is(net.minecraft.world.level.block.Blocks.OBSIDIAN)) minedAt = now;
	}

	private static boolean miningQuest() {
		for (Present p : presents.values()) {
			if (p.claimed) continue;
			for (Quest q : p.quests) {
				String name = q.name.toLowerCase(Locale.ROOT);
				if (!q.done() && (name.contains("excavator") || name.contains("node") || name.startsWith("mine"))) return true;
			}
		}
		return false;
	}

	/** Whether the background check is waiting for the calendar right now. */
	public static boolean checking() {
		return syncAskedAt > 0 && (syncWindow >= 0 || Util.getMillis() - syncAskedAt < ANSWER_WAIT);
	}

	/** A window is opening; true to keep it hidden, when it's the calendar we asked for in the background. */
	public static boolean syncOpen(int containerId, Component title, int slots) {
		if (syncWindow >= 0 && !Text.plain(title).toLowerCase(Locale.ROOT).contains("advent")) {
			// Another window took its place: the server has already dropped ours, so there is nothing to close.
			syncFinish(false);
			return false;
		}
		if (syncAskedAt < 0 || Util.getMillis() - syncAskedAt > ANSWER_WAIT) return false;
		if (Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen) return false;
		if (!Text.plain(title).toLowerCase(Locale.ROOT).contains("advent")) return false;
		syncWindow = containerId;
		syncTop = slots;
		return true;
	}

	/** The hidden calendar's items: read them, close it on the server, and keep it all off screen. */
	public static boolean syncContent(int containerId, List<ItemStack> items) {
		if (containerId != syncWindow || syncWindow < 0) return false;
		// The menu's own slots, then 36 blanks where reading expects your inventory, however much the server sent.
		syncItems = new ArrayList<>(java.util.Collections.nCopies(syncTop + 36, ItemStack.EMPTY));
		for (int i = 0; i < Math.min(items.size(), syncTop); i++) syncItems.set(i, items.get(i));
		syncReadAt = Util.getMillis() + FILL_WAIT;
		return true;
	}

	/** Reads the hidden calendar as it now stands and, unless another window replaced it, closes it. */
	private static void syncFinish(boolean close) {
		if (syncItems != null) read(syncItems);
		Minecraft mc = Minecraft.getInstance();
		if (close && syncWindow >= 0 && mc.getConnection() != null) mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundContainerClosePacket(syncWindow));
		syncItems = null;
		syncWindow = -1;
		syncAskedAt = -1;
		syncClosedAt = Util.getMillis();
	}

	/** When the hidden calendar was last closed, so sounds the server plays for opening it can be kept quiet. */
	private static long syncClosedAt = -1;

	/** True while a sound from the server would give away the hidden /advent check (opening it, or just after). */
	public static boolean syncMuting() {
		long now = Util.getMillis();
		return syncAskedAt > 0 && now - syncAskedAt < ANSWER_WAIT || syncClosedAt > 0 && now - syncClosedAt < 800;
	}

	/** A slot of the hidden calendar filling in or changing; true when the window is ours. */
	public static boolean syncSlot(int containerId, int slot, ItemStack stack) {
		if (syncWindow < 0 || containerId != syncWindow) return false;
		if (syncItems != null && slot >= 0 && slot < syncItems.size()) {
			syncItems.set(slot, stack);
			syncReadAt = Util.getMillis() + FILL_WAIT;
		}
		return true;
	}

	private static void tick(Minecraft mc) {
		long now = Util.getMillis();
		hurtByMe.values().removeIf(t -> now - t > HURT_MS);
		hurtMobs.keySet().retainAll(hurtByMe.keySet());
		names.keySet().retainAll(hurtByMe.keySet());
		counted.values().removeIf(t -> now - t > 15_000);
		if (dirty && now - savedAt > 3000) save();
		if (mc.level == null || mc.player == null) return;
		// Counted kills can be a little off what the server has: ask it again in the new world.
		if (mc.level != syncLevel) {
			syncLevel = mc.level;
			swapped(now);
		}
		if (syncWindow >= 0 && now >= syncReadAt) syncFinish(true);
		if (askAgainAt > 0 && now >= askAgainAt && !swapCheck && syncAskedAt < 0) {
			askAgainAt = 0;
			swapCheck = !presents.isEmpty() && Config.get().adventTracker;
			swappedAt = now - SETTLE_AFTER_SWAP;
		}
		if (swapCheck) syncTick(mc, now);
		if (!tracking()) return;
		if (active()) syncTick(mc, now);
		strikes.removeIf(st -> now - st.at > st.window || st.credits <= 0);
		// For half a second after an ability, the blast area follows you, from where you cast it to where you are now.
		if (castAt > 0 && now - castAt < 500 && castFrom != null) {
			Vec3 here = mc.player.position();
			if (here.distanceToSqr(castFrom) > 1) {
				Strike follow = new Strike(now, castFrom, here, 7, 12);
				follow.window = 3_000;
				strikes.add(follow);
				castFrom = here;
			}
		}
		arrows.values().removeIf(st -> now - st.at > STRIKE_MS);
		arrowWas.keySet().retainAll(arrows.keySet());
		if (arrows.isEmpty()) spentArrows.clear();
		trackArrows(mc, now);
		if (!strikes.isEmpty() || !arrows.isEmpty()) {
			// Something you did is in the air: keep nearby mobs' names, and count the ones dying where it explains.
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!mob(e) || e.distanceToSqr(mc.player) > 40 * 40) continue;
				String n = mobName(e);
				if (!n.isEmpty()) nearNames.put(e.getId(), n);
				if (((LivingEntity) e).isDeadOrDying() && !counted.containsKey(e.getId()) && !hurtByMe.containsKey(e.getId())
						&& (credit(strikes, e.position(), now) || credit(arrows.values(), e.position(), now))) killed(e);
			}
		} else if (!nearNames.isEmpty()) {
			nearNames.clear();
		}
		// Names can show up late; refresh them while the mob is alive and tagged.
		for (Integer id : new ArrayList<>(hurtByMe.keySet())) {
			Entity e = mc.level.getEntity(id);
			if (e == null) {
				// Gone within moments of your hit, close by, in the Rift: it was killed.
				Entity gone = hurtMobs.get(id);
				if (gone != null && dev.zenith.core.Area.place() == dev.zenith.core.Area.Place.RIFT && now - hurtByMe.get(id) > 150
						&& gone.distanceToSqr(mc.player) < 30 * 30) killed(gone);
				continue;
			}
			String n = mobName(e);
			if (!n.isEmpty()) names.put(id, n);
			if (e instanceof LivingEntity le && le.isDeadOrDying()) killed(e);
		}
		// A Special Zealot appearing right after you killed a zealot is one you spawned.
		if (now - lastZealotKill < 4000) {
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!(e instanceof Display.TextDisplay || e instanceof ArmorStand || e instanceof LivingEntity) || e instanceof Player) continue;
				if (specialsSeen.contains(e.getId()) || e.distanceToSqr(mc.player) > 16 * 16) continue;
				if (!Entities.name(e).contains("Special Zealot")) continue;
				specialsSeen.add(e.getId());
				event("special zealot", true);
			}
		}
		if (specialsSeen.size() > 200) specialsSeen.clear();
	}

	private static void gone(Entity e) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !mob(e) || counted.containsKey(e.getId()) || e.distanceToSqr(mc.player) > 32 * 32) return;
		long now = Util.getMillis();
		Long hurt = hurtByMe.get(e.getId());
		boolean mine = hurt != null && now - hurt <= HURT_MS || credit(strikes, e.position(), now) || credit(arrows.values(), e.position(), now);
		if (mine) killed(e);
	}

	/** Your arrows and other shots, each remembered as the stretch it covered last tick (they vanish when they hit). */
	private static void trackArrows(Minecraft mc, long now) {
		if (!tracking()) return;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof Projectile shot) || shot.getOwner() != mc.player) continue;
			int id = e.getId();
			Vec3 at = e.position(), was = arrowWas.getOrDefault(id, at);
			arrowWas.put(id, at);
			Strike old = arrows.get(id);
			if (spentArrows.contains(id) || old != null && old.credits <= 0) {
				spentArrows.add(id);
				continue;
			}
			arrows.put(id, new Strike(now, was, at, 2.5, 1));
		}
	}

	private static void killed(Entity e) {
		int id = e.getId();
		if (counted.containsKey(id)) return;
		counted.put(id, Util.getMillis());
		hurtByMe.remove(id);
		for (var l : KILL_LISTENERS) l.accept(e);
		String name = names.getOrDefault(id, nearNames.getOrDefault(id, mobName(e)));
		names.remove(id);
		nearNames.remove(id);
		if (name.isEmpty()) return;
		for (Watcher w : NAMED) w.killed().accept(name);
		if (isBoss(name)) return; // bosses count from their DOWN! box
		if (name.toLowerCase(Locale.ROOT).contains("zealot")) lastZealotKill = Util.getMillis();
		event(name, false);
		if (killSince < 0) killSince = Util.getMillis();
	}

	private static boolean hasAbility(Player player) {
		for (String line : lore(player.getMainHandItem())) if (line.toUpperCase(Locale.ROOT).contains("RIGHT CLICK")) return true;
		return false;
	}

	private static boolean isBoss(String name) {
		String l = name.toLowerCase(Locale.ROOT);
		// The Warden's nameplate can carry more than its name (a level, its health): any name with it in counts as the boss.
		return l.contains("endstone protector") || l.contains("dragon") || l.contains("warden");
	}

	private static final Pattern SLAYER_SLAIN = Pattern.compile("(?i)NICE!\\s*SLAYER BOSS SLAIN!");
	/** The server's own word that a quest is done: "❄ Advent quest complete: Wardens slain (Day 3)". It starts the line, where a player's would have their name. */
	private static final Pattern QUEST_DONE = Pattern.compile("(?i)^[^\\p{L}\\p{N}\\[\\]:]*Advent quest complete[d!]*:?\\s*(.+?)(?:\\s*\\(Day (\\d{1,2})\\))?\\s*$");

	private static void chat(String text) {
		String t = text.trim();
		Matcher done = QUEST_DONE.matcher(t);
		// The server's own line counts even before the calendar has been read.
		if (done.find() && Config.get().adventTracker) {
			String quest = done.group(1).trim();
			int day = done.group(2) == null ? -1 : Integer.parseInt(done.group(2));
			boolean known = false;
			for (Present p : presents.values()) {
				if (day > 0 && p.day != day) continue;
				// The server's line is exact: it finishes the quest (and celebrates) even when Zenith's own count is behind.
				for (Quest q : p.quests)
					if (sameQuest(q.name, quest)) {
						known = true;
						if (q.done()) continue;
						q.cur = q.target;
						dirty = true;
						completed(p.day, q.name);
					}
			}
			// A quest Zenith hasn't read off the calendar yet still gets its celebration.
			if (!known) completed(day, quest);
			return;
		}
		if (!active()) return;
		// "☠ NICE! SLAYER BOSS SLAIN!" for each slayer boss you kill. A chat mod may stack repeats as "(x6)", but
		// lines arrive here from the server one at a time, before any stacking, so each counts once.
		if (SLAYER_SLAIN.matcher(t).find()) {
			event("slayer boss", true);
			return;
		}
		if (t.startsWith("This ability is on cooldown")) {
			if (lastCast != null && Util.getMillis() - lastCast.at < 400) lastCast.credits = 0;
			castAt = -1;
			return;
		}
		// "Your Implosion hit 7 enemies for ..." says how many the blast reached: that many may die from it.
		Matcher hitM = ABILITY_HIT.matcher(t);
		if (hitM.find() && lastCast != null && Util.getMillis() - lastCast.at < 2_000) {
			try {
				lastCast.credits = Math.max(lastCast.credits, Integer.parseInt(hitM.group(2).replace(",", "")));
			} catch (NumberFormatException ignored) {
			}
		}
		Matcher m = DOWN.matcher(t);
		if (m.find()) {
			pendingBoss = title(m.group(1));
			pendingAt = Util.getMillis();
		}
		// "Your Damage: …" in the box means you took part, so the kill is yours (the box may be one message or several lines).
		if (pendingBoss != null && t.contains("Your Damage:")) {
			if (Util.getMillis() - pendingAt < 5000) event(pendingBoss, false);
			pendingBoss = null;
			return;
		}
		if (m.find(0)) return;
		String l = t.toLowerCase(Locale.ROOT);
		for (String end : Config.get().adventRunEnd.split(",")) {
			String e = end.trim().toLowerCase(Locale.ROOT);
			if (!e.isEmpty() && l.contains(e)) {
				event("dungeon run", true);
				return;
			}
		}
	}

	private static String title(String upper) {
		StringBuilder b = new StringBuilder();
		for (String w : upper.trim().toLowerCase(Locale.ROOT).split(" ")) {
			if (w.isEmpty()) continue;
			if (!b.isEmpty()) b.append(' ');
			b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
		}
		return b.toString();
	}

	/** What a quest counts: "Watchers slain" → "watcher", "Zealot kills" → "zealot". Special quests return a fixed key. */
	public static String target(String quest) {
		String l = quest.toLowerCase(Locale.ROOT).trim();
		if (l.contains("spawned") && l.contains("special zealot")) return "#special zealot";
		if (l.contains("dungeon") && (l.contains("run") || l.contains("complet"))) return "#dungeon run";
		if (l.contains("slayer") && l.contains("boss")) return "#slayer boss";
		l = l.replaceAll("\\b(slain|kills|killed|defeated|killed by you)\\b", "").trim();
		StringBuilder b = new StringBuilder();
		for (String w : l.split("\\s+")) {
			if (w.isEmpty()) continue;
			if (w.endsWith("s") && !w.endsWith("ss") && w.length() > 3) w = w.substring(0, w.length() - 1);
			if (!b.isEmpty()) b.append(' ');
			b.append(w);
		}
		return b.toString();
	}

	/** Whether killing mob {@code w} counts for quest target {@code t}. Zealots and Bruisers are endermen too. */
	private static boolean counts(String t, String w) {
		if ((" " + w + " ").contains(" " + t + " ")) return true;
		return t.equals("enderman") && (w.contains("zealot") || w.contains("bruiser"));
	}

	/** One kill (or special event) of {@code what}: every unfinished quest that counts it goes up by one. */
	private static void event(String what, boolean special) {
		String w = what.toLowerCase(Locale.ROOT);
		boolean hit = false;
		for (Present p : presents.values()) {
			if (p.claimed) continue;
			for (Quest q : p.quests) {
				if (q.done()) continue;
				String t = target(q.name);
				boolean matches = special ? t.equals("#" + w) : !t.startsWith("#") && !t.isEmpty() && counts(t, w);
				if (!matches) continue;
				// The last one is left to the server: its "Advent quest complete" line (or the calendar) finishes the quest,
				// so a kill counted twice by mistake can't celebrate early and then jump back.
				if (q.cur + 1 >= q.target) continue;
				q.cur++;
				hit = true;
			}
		}
		if (hit) dirty = true;
		if (Config.get().adventDebug) {
			var mc = Minecraft.getInstance();
			if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§5[Advent] §7" + what + (hit ? " §acounted" : " §8(no quest)")));
		}
	}

	/** Whether the server's quest name and the calendar's are the same quest (letter case and stray marks aside). */
	static boolean sameQuest(String calendar, String said) {
		String a = calendar.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim(), b = said.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").trim();
		return !a.isEmpty() && !b.isEmpty() && (a.equals(b) || a.startsWith(b) || b.startsWith(a));
	}

	/** A quest just reached its goal: the pop-up and confetti, each if switched on. */
	private static void completed(int day, String quest) {
		Config c = Config.get();
		if (c.adventToasts) dev.zenith.ui.Toasts.show("§b❄ §fAdvent quest complete: §a" + quest + (day > 0 ? " §7(Day " + day + ")" : ""), 0xFF7DD3FC);
		if (c.adventConfetti) {
			dev.zenith.feature.Social.confetti();
			Minecraft mc = Minecraft.getInstance();
			dev.zenith.core.Meow.orPlay(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 0.7f, 1.6f);
		}
	}

	// ------------------------------------------------------------------ saving

	private static void load() {
		try {
			Path f = file();
			if (!Files.exists(f)) return;
			Map<String, Present> m = GSON.fromJson(Files.readString(f), new TypeToken<LinkedHashMap<String, Present>>() {
			}.getType());
			if (m != null) presents = m;
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read advent.json", e);
		}
	}

	private static void save() {
		dirty = false;
		savedAt = Util.getMillis();
		try {
			Path f = file();
			Files.createDirectories(f.getParent());
			Files.writeString(f, GSON.toJson(presents));
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't save advent.json", e);
		}
	}

	// ------------------------------------------------------------------ the on-screen list

	/** The presents the list shows. */
	public static List<Present> shown() {
		Config c = Config.get();
		List<Present> out = new ArrayList<>();
		for (Present p : presents.values()) {
			if (p.done() && c.adventHideDone) continue;
			if (c.adventHidden.contains(p.key)) continue;
			if (p.key.equals("today") && sameAsADay(p)) continue;
			out.add(p);
		}
		if (c.adventSortDue) {
			// What lapses soonest first; locked and lapsed days keep their order at the end. Today's own gift can be
			// claimed through tomorrow, so anything due tonight goes above it.
			var today = java.time.LocalDate.now();
			out.sort(java.util.Comparator.comparing((Present p) -> {
				var date = p.key.equals("today") ? today.plusDays(1) : due(p);
				return date == null || date.isBefore(today) ? java.time.LocalDate.MAX : date;
			}));
		}
		return out;
	}

	/** Whether today's quests are also a present's (today's own present), so they aren't listed twice. */
	private static boolean sameAsADay(Present today) {
		Set<String> t = new HashSet<>();
		for (Quest q : today.quests) t.add(q.name.toLowerCase(Locale.ROOT));
		for (Present p : presents.values()) {
			if (p == today || p.quests.size() != t.size()) continue;
			Set<String> o = new HashSet<>();
			for (Quest q : p.quests) o.add(q.name.toLowerCase(Locale.ROOT));
			if (o.equals(t)) return true;
		}
		return false;
	}

	static String label(Present p) {
		if (p.key.equals("today")) return "Today";
		String type = p.type.isEmpty() || p.type.equals("daily") ? "" : " §7(" + p.type + ")";
		return (p.day < 99 ? "Day " + p.day : p.title) + type;
	}

	public static String menuLabel(Present p) {
		String due = dueLabel(p);
		return Text.plain(label(p)) + (p.deadline.isEmpty() ? "" : " · by " + p.deadline) + (due.isEmpty() ? "" : " · " + Text.plain(Component.literal(due)));
	}

	private static final class AdventHud implements Hud.Element {
		@Override
		public boolean switchedOn() {
			return dev.zenith.Config.get().adventHud;
		}

		public String id() {
			return "advent";
		}

		public String name() {
			return "Advent quests";
		}

		public float defaultX() {
			return 0.005f;
		}

		public float defaultY() {
			return 0.5f;
		}

		private record Row(String left, String right, boolean head) {
		}

		private List<Row> rows(boolean sample) {
			List<Row> rows = new ArrayList<>();
			if (sample) {
				rows.add(new Row("§6Day 2", "§edue Dec 7", true));
				rows.add(new Row("§fEnderman slain", "§e11§7/3,000", false));
				rows.add(new Row("§aSpecial Zealots spawned", "§a5 ✔", false));
				return rows;
			}
			Minecraft mc = Minecraft.getInstance();
			Config c = Config.get();
			if (!c.adventTracker || !c.adventHud || mc.options.hideGui || mc.player == null || mc.screen instanceof ZenithScreen || mc.screen instanceof HudEditorScreen) return rows;
			Present today = presents.get("today");
			boolean days = today != null && today.daysTotal > 0 && !shown().isEmpty();
			if (days)
				rows.add(new Row("§bDays completed", "§e" + today.daysDone + "§7/" + today.daysTotal, true));
			for (Present p : shown()) {
				rows.add(new Row((p.done() ? "§a" : p.type.equals("special") ? "§d" : p.type.equals("medium") ? "§9" : "§6") + label(p) + (p.done() ? " §a✔" : ""),
						!dueLabel(p).isEmpty() ? dueLabel(p) : p.deadline.isEmpty() ? "" : "§7by " + p.deadline.replace("December ", "Dec "), true));
				if (p.claimed) continue;
				for (Quest q : p.quests) {
					if (q.done() && c.adventHideDoneQuests) continue;
					// The same number as the "Days completed" row at the top.
					if (days && q.name.equalsIgnoreCase("Quest days completed")) continue;
					rows.add(new Row((q.done() ? "§a" : "§f") + q.name, q.done() ? "§a" + num(q.target) + " ✔" : "§e" + num(q.cur) + "§7/" + num(q.target), false));
				}
			}
			if (allDone(c)) {
				if (rows.isEmpty() && today != null && today.daysTotal > 0)
					rows.add(new Row("§bDays completed", "§e" + today.daysDone + "§7/" + today.daysTotal, true));
				rows.add(new Row("§aAll quests completed for now!", "", false));
			}
			return rows;
		}

		/** Whether the calendar has been read and nothing you're tracking on it is left to do. */
		private static boolean allDone(Config c) {
			return !presents.isEmpty() && presents.values().stream().filter(p -> !c.adventHidden.contains(p.key)).allMatch(Present::done);
		}

		private static String num(int n) {
			return String.format(Locale.ROOT, "%,d", n);
		}

		public int[] size(boolean sample) {
			List<Row> rows = rows(sample);
			if (rows.isEmpty()) return null;
			Font font = Minecraft.getInstance().font;
			int w = font.width("❄ Advent Calendar");
			for (Row r : rows) w = Math.max(w, font.width(r.left()) + font.width(r.right()) + 18);
			return new int[]{w + 12, 16 + rows.size() * 10 + 4};
		}

		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			int[] s = size(sample);
			if (s == null) return;
			Font font = Minecraft.getInstance().font;
			dev.zenith.ui.HudStyle.panel(g, x, y, s[0], s[1]);
			Draw.text(g, font, "❄ Advent Calendar", x + 6, y + 5, dev.zenith.ui.HudStyle.accent(x, y));
			int ry = y + 17;
			for (Row r : rows(sample)) {
				Draw.text(g, font, r.left(), x + (r.head() ? 6 : 10), ry, Theme.TEXT);
				Draw.text(g, font, r.right(), x + s[0] - 6 - font.width(r.right()), ry, Theme.TEXT);
				ry += 10;
			}
		}
	}
}
