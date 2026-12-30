package dev.zenith.feature;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.zenith.Zenith;
import dev.zenith.Config;
import dev.zenith.feature.starfall.OrionMob;
import dev.zenith.feature.starfall.OrionSpam;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.DragSimOnly;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.feature.price.OrionProfit;
import dev.zenith.feature.starfall.Starfall;
import dev.zenith.setting.ActionSetting;
import dev.zenith.ui.Hud;
import dev.zenith.ui.PopupScreen;
import dev.zenith.ui.StarfallArt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Observe assembled title pairs. Only presentation changes, never the packets or chat that trackers read. */
public final class PopupEditor extends Feature {
	public interface Source { Title zenith$popup(); }
	public record Title(Component title, Component subtitle, int left, int total) {}
	public enum Mode { DEFAULT, ZENITH, HIDDEN }
	public record Rule(Mode mode, String heading, String detail, int percent) {}
	public static final Rule DEFAULT = new Rule(Mode.DEFAULT, "", "", 100);
	public static final String COMPLETE = "CONSTELLATION COMPLETE";
	private static final String HINT = "Right-click your pick to read the sky again";
	private static final int LIFE = 3200, LIMIT = 200;
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith/popups.json");
	private static PopupEditor instance;
	private static class Library {
		LinkedHashMap<String, String> samples = new LinkedHashMap<>();
		Map<String, Rule> rules = new LinkedHashMap<>();
	}
	private Library library = new Library();
	private long completed, saveAt;
	private Component lastTitle, lastSubtitle;
	private String key = "", detail = "";
	private boolean phase;
	private OrionMob spawn;
	private long spawned;
	private static final String WOKE = "has woken from the stars";
	private static final String OPHION = "Ophion, the World Serpent";
	/** Ophion's abilities name no boss in their subtitle, so they are known by their titles. */
	private static final java.util.Set<String> ATTACKS = java.util.Set.of("WORLDROAR", "SERPENT SWOOP", "WORLD'S END", "STARFIRE", "SKYFALL");
	private static final String SLAIN = "OPHION SLAIN";
	/** How long a dead boss's leftover titles stay off the screen. */
	private static final long LINGER = 8000;
	private final Map<String, Long> fallen = new java.util.HashMap<>();

	public PopupEditor() {
		super("popupScanner", "Popup Scanner", "Save recent DragSim titles locally for /z popups. Existing edits work even when scanning is off.", Category.VISUAL, true);
		add(new ActionSetting("edit", "Text popups", "Edit captured titles or resize their banners.", "Open", PopupScreen::open));
		instance = this;
	}

	public static PopupEditor get() { return instance; }
	@Override public void init() {
		try {
			if (Files.exists(FILE)) {
				var data = GSON.fromJson(Files.readString(FILE), Library.class);
				if (data != null && data.samples != null && data.rules != null) library = data;
			}
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Could not read popup settings", e);
		}
		library.samples.putIfAbsent(COMPLETE, HINT);
		library.samples.putIfAbsent("DELPHI'S FUMES", "Python of Delphi - Phase II of II");
		for (var mob : OrionMob.ALL) library.samples.putIfAbsent(mob.title(), WOKE);
		Hud.register(new Banners());
		dev.zenith.core.Chat.listen(line -> {
			if (!Area.inEnd() || DragSimOnly.hidden()) return;
			String message = line.text().strip();
			var match = OrionSpam.ENCOUNTER.matcher(message);
			if (match.matches() && !"You defeated ".equals(match.group(2))) {
				announce(OrionMob.find(match.group(1) == null ? match.group(3) : match.group(1)));
			} else if (match.matches()) {
				slain(match.group(3));
			} else if (message.startsWith("✦ OPHION, THE WORLD SERPENT HAS FALLEN")) {
				slain(OPHION);
			} else if (message.startsWith("✦ OPHION, THE WORLD SERPENT descends at ")) {
				announce(OrionMob.find("Ophion, the World Serpent"));
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> save());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			completed = spawned = 0;
			fallen.clear();
			lastTitle = lastSubtitle = scannedTitle = scannedSubtitle = null;
			save();
		});
	}

	private static Title current() {
		return Minecraft.getInstance().gui instanceof Source source ? source.zenith$popup() : null;
	}

	private void read(Title title) {
		if (lastTitle == title.title && lastSubtitle == title.subtitle) return;
		lastTitle = title.title;
		lastSubtitle = title.subtitle;
		key = Text.plain(lastTitle);
		detail = Text.plain(lastSubtitle);
		if (COMPLETE.equalsIgnoreCase(key)) key = COMPLETE;
		phase = phase(detail);
		if (Area.inEnd()) {
			if (SLAIN.equals(key)) slain(OPHION);
			if (phase) spawned = 0;
			else {
				var mob = OrionMob.find(key);
				if (mob != null) {
					key = mob.title();
					announce(mob);
				}
			}
		}
	}

	// Some creatures only send chat. A title arriving alongside it must not restart the animation.
	private void announce(OrionMob mob) {
		long now = System.currentTimeMillis();
		if (mob == null || mob == spawn && now - spawned < 900) return;
		fallen.remove(shortName(mob.name()));
		completed = 0;
		spawned = now;
		spawn = mob;
	}

	private static String shortName(String boss) {
		int comma = boss.indexOf(',');
		return comma < 0 ? boss : boss.substring(0, comma);
	}

	/** Its abilities and spawn banner go the moment it dies, not when the server's title runs out. */
	public static void slain(String boss) {
		if (instance == null || boss == null) return;
		String name = shortName(boss);
		instance.fallen.put(name, System.currentTimeMillis());
		if (instance.spawn != null && shortName(instance.spawn.name()).equals(name)) instance.spawned = 0;
	}

	private boolean leftover(String title, String subtitle) {
		String boss;
		if (ATTACKS.contains(title)) boss = OPHION;
		else if (phase(subtitle)) boss = subtitle.substring(0, subtitle.indexOf(" - Phase "));
		else {
			var mob = OrionMob.find(title);
			if (mob == null) return false;
			boss = mob.name();
		}
		Long at = fallen.get(shortName(boss));
		return at != null && System.currentTimeMillis() - at < LINGER;
	}

	public static boolean phase(String subtitle) {
		int split = subtitle.indexOf(" - Phase ");
		if (split < 1) return false;
		String boss = subtitle.substring(0, split);
		return OrionProfit.MOBS.stream().anyMatch(name -> name.equals(boss) || name.startsWith(boss + ","));
	}

	private Component scannedTitle, scannedSubtitle;
	private void tick(Minecraft mc) {
		if (saveAt != 0 && System.currentTimeMillis() >= saveAt) save();
		if (!enabled() || mc.level == null) return;
		Title t = current();
		if (t == null || t.title == scannedTitle && t.subtitle == scannedSubtitle) return;
		var server = mc.getCurrentServer();
		if (server == null || !DragSimOnly.isDragSim(server.ip)) return;
		scannedTitle = t.title;
		scannedSubtitle = t.subtitle;
		read(t);
		remember(key, detail);
	}

	public void remember(String heading, String hint) {
		if (heading.isBlank() || heading.length() > 120 || hint.length() > 240 || heading.equals(COMPLETE)) return;
		var history = library.samples;
		if (hint.equals(history.get(heading))) return;
		history.remove(heading);
		history.put(heading, hint);
		if (history.size() > LIMIT) {
			var oldest = history.keySet().stream().filter(k -> !k.equals(COMPLETE) && OrionMob.find(k) == null && !library.rules.containsKey(k)).findFirst();
			oldest.ifPresent(history::remove);
		}
		if (saveAt == 0) saveAt = System.currentTimeMillis() + 3000;
	}

	public List<String> titles() { return List.copyOf(library.samples.keySet()).reversed(); }
	public String sample(String title) {
		var mob = OrionMob.find(title);
		return mob == null ? library.samples.getOrDefault(title, "") : mob.tier().label;
	}

	public void showSpawn(OrionMob mob, boolean show) {
		var r = rule(mob.title());
		apply(mob.title(), new Rule(show ? Mode.ZENITH : Mode.HIDDEN, r.heading, r.detail, r.percent));
	}
	public Rule rule(String title) { return library.rules.getOrDefault(title, DEFAULT); }
	public void apply(String title, Rule rule) {
		if (rule.equals(DEFAULT)) library.rules.remove(title);
		else library.rules.put(title, rule);
		saveAt = 1;
		save();
	}

	private void save() {
		if (saveAt == 0) return;
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, GSON.toJson(library));
			saveAt = 0;
		} catch (IOException e) {
			saveAt = System.currentTimeMillis() + 30000;
			Zenith.LOG.warn("Could not save popup settings", e);
		}
	}

	private static boolean orion() {
		return Starfall.get() != null && Starfall.get().enabled() && Area.inEnd();
	}

	public static boolean complete() {
		if (instance == null || instance.rule(COMPLETE).mode == Mode.HIDDEN) return false;
		instance.spawned = 0;
		instance.completed = System.currentTimeMillis();
		return true;
	}

	public static void clearCompletion() {
		if (instance != null) instance.completed = 0;
	}

	/** The server sends this title at block break. Only StarfallBook can start the replacement. */
	public static boolean replaces(Title t) {
		if (instance == null || t == null || DragSimOnly.hidden()) return false;
		instance.read(t);
		return instance.rule(instance.key).mode != Mode.DEFAULT
				|| (instance.phase || ability(instance.key) || OrionMob.find(instance.key) != null) && Area.inEnd()
				|| instance.key.equals(COMPLETE) && orion();
	}

	private static boolean ability(String title) {
		return ATTACKS.contains(title) || SLAIN.equals(title);
	}

	public static String heading(String name, Rule rule, boolean phase) {
		if (!rule.heading.isBlank()) return rule.heading;
		OrionMob mob = OrionMob.find(name);
		if (mob != null) return mob.name();
		if (name.equals(COMPLETE)) return "Constellation complete";
		if ((phase || ability(name)) && !name.isEmpty()) return name.substring(0, 1) + name.substring(1).toLowerCase(Locale.ROOT);
		return name;
	}

	public static String hint(String detail, Rule rule) {
		return rule.detail.isBlank() ? detail : rule.detail;
	}

	private final class Banners implements Hud.PreparedElement {
		@Override public String id() { return "textPopups"; }
		@Override public String name() { return "Text Popups"; }
		@Override public float defaultX() {
			int width = Minecraft.getInstance().getWindow().getGuiScaledWidth();
			// Keep clear of the session tracker while leaving enough room for the full title.
			return Math.clamp(.23f + 310f / Math.max(1, width), .5f, .75f);
		}
		@Override public float defaultY() { return .09f; }
		@Override public boolean centered() { return true; }
		@Override public boolean keepInEditor() { return true; }

		@Override public Hud.Layout prepare(boolean sample) {
			long age = System.currentTimeMillis() - completed, life = LIFE;
			String name = COMPLETE, sub = HINT;
			boolean warning = false;
			if (sample) age = 1400;
			else if (completed == 0 || age >= LIFE || !orion()) {
				Title t = current();
				boolean replace = replaces(t);
				long duration = spawn == null ? 0 : 1550 + 250L * spawn.tier().ordinal();
				if (spawned != 0 && Area.inEnd() && System.currentTimeMillis() - spawned < duration) {
					name = spawn.title();
					sub = spawn.tier().label;
					life = duration;
					age = System.currentTimeMillis() - spawned;
				} else {
					if (!replace || key.equals(COMPLETE) && orion() || OrionMob.find(key) != null && Area.inEnd()) return null;
					if (phase && Area.inEnd() && (!Config.get().orionPhases || orion() && Starfall.get().book().ready())) return null;
					name = key;
					sub = detail;
					warning = phase || ATTACKS.contains(key);
					life = Math.max(t.left, t.total) * 50L;
					age = Math.max(0, life - t.left * 50L);
				}
			}
			Rule rule = rule(name);
			if (!sample && (rule.mode == Mode.HIDDEN || leftover(name, sub))) return null;
			var mc = Minecraft.getInstance();
			float maxWidth = (mc.getWindow().getGuiScaledWidth() - 8) / Hud.scale(this);
			return StarfallArt.banner(mc.font, heading(name, rule, warning), hint(sub, rule), warning,
					age, life, rule.percent / 100f, maxWidth, OrionMob.find(ability(name) ? OPHION : name));
		}
	}
}
