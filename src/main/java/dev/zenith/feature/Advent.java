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
		public int day;
		public boolean claimed;
		public List<Quest> quests = new ArrayList<>();
		public long readAt;

		public boolean done() {
			if (claimed) return true;
			if (quests.isEmpty()) return false;
			for (Quest q : quests) if (!q.done()) return false;
			return true;
		}
	}

	private static final Pattern PROGRESS = Pattern.compile("^(.*?[A-Za-z)])[^A-Za-z0-9]*?\\s*([\\d,]+)\\s*/\\s*([\\d,]+)\\s*$");
	private static final Pattern DAY = Pattern.compile("Day (\\d{1,2})");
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
	/** Each hurt mob's name, kept from while its tag was still there. */
	private static final Map<Integer, String> names = new HashMap<>();
	private static final Map<Integer, Long> counted = new HashMap<>();
	private static final Set<Integer> specialsSeen = new HashSet<>();
	private static long lastZealotKill = -60_000;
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
			if (level.isClientSide() && entity instanceof LivingEntity && !(entity instanceof Player)) hurt(entity);
			return InteractionResult.PASS;
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> gone(entity));
		ClientTickEvents.END_CLIENT_TICK.register(Advent::tick);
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
		List<Slot> slots = screen.getMenu().slots;
		int own = slots.size() - 36;
		boolean any = false;
		for (int i = 0; i < own; i++) {
			ItemStack stack = slots.get(i).getItem();
			if (stack.isEmpty()) continue;
			String name = Text.plain(stack.getHoverName()).trim();
			List<String> lore = lore(stack);
			Present p = parse(name, lore);
			if (p == null) continue;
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
		for (String line : lore) {
			String l = line.toLowerCase(Locale.ROOT);
			if (l.endsWith("present") && (l.startsWith("daily") || l.startsWith("medium") || l.startsWith("special"))) p.type = line.substring(0, line.indexOf(' ')).toLowerCase(Locale.ROOT);
			if (l.startsWith("complete all") && l.contains(" by ")) p.deadline = line.substring(l.indexOf(" by ") + 4).replace(".", "").trim();
			if (l.contains("claimed") && !l.startsWith("presents claimed") || l.contains("already opened") || l.contains("you opened")) p.claimed = true;
			if (l.startsWith("presents claimed")) continue;
			Matcher m = PROGRESS.matcher(line);
			if (!m.matches()) continue;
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
		return p.quests.isEmpty() && !p.claimed ? null : p;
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
		if (!active()) return;
		hurtByMe.put(e.getId(), Util.getMillis());
		String n = mobName(e);
		if (!n.isEmpty()) names.put(e.getId(), n);
	}

	private static boolean active() {
		if (!Config.get().adventTracker) return false;
		for (Present p : presents.values()) if (!p.done()) return true;
		return false;
	}

	/** "[Lv55] Zealot 13000/13000" → "Zealot". */
	public static String clean(String tag) {
		String s = LEVEL.matcher(tag).replaceAll(" ");
		s = s.replaceAll("[^A-Za-z' ]", " ").replaceAll("\\s+", " ").trim();
		return s;
	}

	private static String mobName(Entity e) {
		String n = clean(Entities.name(e));
		if (!n.isEmpty()) return n;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return "";
		for (Entity t : mc.level.getEntities(e, e.getBoundingBox().inflate(0.6, 1.5, 0.6))) {
			if (t instanceof LivingEntity && !(t instanceof ArmorStand)) continue;
			String s = clean(Entities.name(t));
			if (!s.isEmpty()) return s;
		}
		return "";
	}

	private static void tick(Minecraft mc) {
		long now = Util.getMillis();
		hurtByMe.values().removeIf(t -> now - t > HURT_MS);
		names.keySet().retainAll(hurtByMe.keySet());
		counted.values().removeIf(t -> now - t > 15_000);
		if (dirty && now - savedAt > 3000) save();
		if (mc.level == null || mc.player == null || !active()) return;
		// Names can show up late; refresh them while the mob is alive and tagged.
		for (Integer id : new ArrayList<>(hurtByMe.keySet())) {
			Entity e = mc.level.getEntity(id);
			if (e == null) continue;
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
		Long hurt = hurtByMe.get(e.getId());
		if (hurt == null || mc.player == null || Util.getMillis() - hurt > HURT_MS) return;
		if (e.distanceToSqr(mc.player) > 32 * 32) return;
		killed(e);
	}

	private static void killed(Entity e) {
		int id = e.getId();
		if (counted.containsKey(id)) return;
		counted.put(id, Util.getMillis());
		hurtByMe.remove(id);
		String name = names.getOrDefault(id, mobName(e));
		names.remove(id);
		if (name.isEmpty()) return;
		if (isBoss(name)) return; // bosses count from their DOWN! box
		if (name.toLowerCase(Locale.ROOT).contains("zealot")) lastZealotKill = Util.getMillis();
		event(name, false);
	}

	private static boolean isBoss(String name) {
		String l = name.toLowerCase(Locale.ROOT);
		return l.contains("endstone protector") || l.contains("dragon") || l.equals("warden") || l.equals("the warden");
	}

	private static void chat(String text) {
		if (!active()) return;
		String t = text.trim();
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
				q.cur++;
				hit = true;
				if (q.done() && Config.get().adventToasts) dev.zenith.ui.Toasts.show("§a✔ §f" + q.name + " §7done", 0xFF4ADE80);
			}
		}
		if (hit) dirty = true;
		if (Config.get().adventDebug) {
			var mc = Minecraft.getInstance();
			if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§5[Advent] §7" + what + (hit ? " §acounted" : " §8(no quest)")));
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
		return Text.plain(label(p)) + (p.deadline.isEmpty() ? "" : " · by " + p.deadline);
	}

	private static final class AdventHud implements Hud.Element {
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
				rows.add(new Row("§6Day 2", "§7by Dec 7", true));
				rows.add(new Row("§fEnderman slain", "§e11§7/3,000", false));
				rows.add(new Row("§aSpecial Zealots spawned", "§a5 ✔", false));
				return rows;
			}
			Minecraft mc = Minecraft.getInstance();
			Config c = Config.get();
			if (!c.adventTracker || !c.adventHud || mc.options.hideGui || mc.player == null || mc.screen instanceof ZenithScreen || mc.screen instanceof HudEditorScreen) return rows;
			for (Present p : shown()) {
				rows.add(new Row((p.done() ? "§a" : p.type.equals("special") ? "§d" : p.type.equals("medium") ? "§9" : "§6") + label(p) + (p.done() ? " §a✔" : ""),
						p.deadline.isEmpty() ? "" : "§7by " + p.deadline.replace("December ", "Dec "), true));
				if (p.claimed) continue;
				for (Quest q : p.quests) {
					if (q.done() && c.adventHideDoneQuests) continue;
					rows.add(new Row((q.done() ? "§a" : "§f") + q.name, q.done() ? "§a" + num(q.target) + " ✔" : "§e" + num(q.cur) + "§7/" + num(q.target), false));
				}
			}
			return rows;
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
			Draw.round(g, x, y, s[0], s[1], 6, 0xC8101016);
			Draw.text(g, font, "§b❄ §fAdvent Calendar", x + 6, y + 5, Theme.TEXT);
			int ry = y + 17;
			for (Row r : rows(sample)) {
				Draw.text(g, font, r.left(), x + (r.head() ? 6 : 10), ry, Theme.TEXT);
				Draw.text(g, font, r.right(), x + s[0] - 6 - font.width(r.right()), ry, Theme.TEXT);
				ry += 10;
			}
		}
	}
}
