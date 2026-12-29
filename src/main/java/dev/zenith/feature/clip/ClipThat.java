package dev.zenith.feature.clip;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.*;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.price.DropBook;
import dev.zenith.feature.price.PriceMath;
import dev.zenith.feature.price.Tracker;
import dev.zenith.feature.scene.Gamble;
import dev.zenith.setting.*;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;

import java.io.IOException;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

/**
 * Zenith Clip That: the last stretch of play is always held, and becomes a video when something good happens or you ask.
 * The game thread only decides; copying, encoding, sound and files each happen elsewhere.
 */
public final class ClipThat extends Feature implements Hud.Element {
	static ClipThat instance;

	public enum Preset { LIGHT, BALANCED, HIGH, DISCORD, CUSTOM }
	public enum Size { P720, P1080, NATIVE }
	public enum Rate { FPS_30, FPS_60 }
	public enum With { AUTO, NVIDIA, AMD, INTEL, WINDOWS, PROCESSOR }
	public enum Hold { DISK, MEMORY }
	public enum Sound { MINECRAFT_ONLY, ALL_PC_SOUND, OFF }
	public enum Full { STOP_AND_TELL_ME, DELETE_THE_OLDEST }
	public enum Where { DRAGSIM, EVERYWHERE }

	/** Something worth a clip. {@code auto} ones wait out the cooldown; asking for one never does. */
	public record Trigger(String kind, String item, String tier, String source, double value, long since, long at, boolean auto, boolean test) {
		static Trigger asked(String how) {
			return new Trigger(how, "", "", "", 0, -1, System.currentTimeMillis(), false, false);
		}

		String title() {
			return item.isEmpty() ? source.isEmpty() ? "Clip" : source : item;
		}
	}

	/** What one saved clip took, for the owner's test. */
	public record Report(String title, String encoder, int frames, int dropped, boolean game, boolean mic, double soundOff, double seconds, long size, long took, String problem) {
	}

	public enum Rule { RARITY_OR_PRICE, RARITY, PRICE, RARITY_AND_PRICE, ONLY_MY_FILTERS }

	private static final class Pending {
		final long from;
		long to;
		final List<Trigger> triggers = new ArrayList<>();

		Pending(long from, long to) {
			this.from = from;
			this.to = to;
		}
	}

	private final IntSetting before = add(new IntSetting("before", "Seconds before", "How much of what came before is in the clip.", 25, 5, 120, "s"));
	private final IntSetting after = add(new IntSetting("after", "Seconds after", "How long it keeps going. A Drop Gamble always finishes first.", 8, 0, 30, "s"));
	private final ChoiceSetting<Where> where = add(new ChoiceSetting<>("where", "Record on", "DragSim only, or any world and server.", Where.DRAGSIM));

	private final ChoiceSetting<Preset> preset = add(new ChoiceSetting<>("preset", "Quality", "Light, Balanced and High set the four below. Discord also keeps every clip under 10 MB.", Preset.BALANCED).preview(() -> apply()));
	private final ChoiceSetting<Size> size = add(new ChoiceSetting<>("size", "Resolution", "Never larger than your window.", Size.P1080).under(preset));
	private final ChoiceSetting<Rate> rate = add(new ChoiceSetting<>("rate", "Frame rate", "60 is smoother, 30 is lighter.", Rate.FPS_60).under(preset));
	private final IntSetting megabits = add(new IntSetting("bits", "Bitrate", "Higher looks better and makes larger files.", 12, 1, 60, " Mbps").under(preset));
	private final ChoiceSetting<With> with = add(new ChoiceSetting<>("encoder", "Encoder", "Auto tries each and keeps the first that works on this PC.", With.AUTO).under(preset));

	private final ChoiceSetting<Sound> sound = add(new ChoiceSetting<>("sound", "Game sound", "Minecraft only needs Windows 11. All PC sound also records calls and music.", Sound.MINECRAFT_ONLY));
	private final IntSetting gameVolume = add(new IntSetting("gameVolume", "Game volume in clips", "", 100, 0, 200, "%").preview(() -> hear(instance.gameVolume.get())).under(sound));
	private final BoolSetting mic = add(new BoolSetting("mic", "Record my microphone", "Adds your voice to clips. You can mute it in a clip before you share it. The microphone is open while clips are recording.", false));
	private final IntSetting micVolume = add(new IntSetting("micVolume", "Microphone volume in clips", "", 100, 0, 300, "%").preview(() -> hear(instance.micVolume.get())).under(mic));

	private final ChoiceSetting<Rule> rule = add(new ChoiceSetting<>("rule", "Clip drops by", "What a drop needs to be clipped.", Rule.RARITY_OR_PRICE));
	private final ChoiceSetting<DropAlerts.From> tier = add(new ChoiceSetting<>("tier", "Lowest rarity", "Used when drops are clipped by rarity.", DropAlerts.From.LEGENDARY).under(rule));
	private final IntSetting value = add(new IntSetting("value", "Lowest price", "What one is worth, in millions. Used when drops are clipped by price.", 50, 0, 5000, "M").under(rule));
	private final BoolSetting filters = add(new BoolSetting("filters", "Follow my loot filters", "Drops you hide or set to Routine are never clipped. Notable, Jackpot and drops you picked for alerts always are.", true).under(rule));
	private final TextSetting items = add(new TextSetting("items", "Always clip these", "Item names, separated by commas. Wins over everything else.", "", 300).under(rule));
	private final TextSetting never = add(new TextSetting("never", "Never clip these", "Item names, separated by commas.", "", 300).under(rule));
	private final BoolSetting first = add(new BoolSetting("first", "First finds", "The first time an item joins your Collection Log.", false).under(rule));
	private final DecimalSetting miss = add(new DecimalSetting("miss", "Close misses within (pts)", "How close a missed roll has to be. 0 is off.", 0, 0, 5).under(rule));
	private final BoolSetting achievements = add(new BoolSetting("achievements", "Achievements", "Save a clip for a newly earned achievement.", false));
	private final BoolSetting bests = add(new BoolSetting("bests", "Boss personal bests", "When you beat your fastest time.", true));
	private final BoolSetting deaths = add(new BoolSetting("deaths", "Deaths", "When you die.", false));
	private final IntSetting cooldown = add(new IntSetting("cooldown", "Cooldown", "The least time between clips Zenith makes by itself.", 10, 0, 300, "s"));

	private final BoolSetting toast = add(new BoolSetting("toast", "\"Clipped!\" note", "A small note in the corner. It is never in the video.", true));
	private final IntSetting chime = add(new IntSetting("chime", "Saved sound", "Plays once the clip has finished, so it isn't in it. 0% is silent.", 50, 0, 100, "%").preview(() -> chime()));
	private final BoolSetting panel = add(new BoolSetting("panel", "Status panel", "Shows whether clips are recording. Move it in Edit HUD. The microphone sign always shows while voice is listening.", false));

	private final IntSetting total = add(new IntSetting("total", "Space for clips", "All saved clips together.", 5, 1, 200, " GB"));
	private final ChoiceSetting<Full> full = add(new ChoiceSetting<>("full", "When that is full", "Starred clips are never deleted.", Full.STOP_AND_TELL_ME).under(total));
	private final IntSetting days = add(new IntSetting("days", "Delete after", "Days to keep a clip without a star. 0 keeps them.", 0, 0, 365, " days").under(total));
	private final IntSetting spare = add(new IntSetting("spare", "Leave free on the drive", "Recording stops when less than this is left.", 5, 1, 100, " GB").under(total));
	private final ChoiceSetting<Hold> hold = add(new ChoiceSetting<>("hold", "Keep the recording in", "Disk writes all the time. Memory never does, but holds at most 400 MB.", Hold.DISK));

	private final TextSetting naming = add(new TextSetting("naming", "File names", "Use {item} {boss} {value} {trigger} {date} {time}.", "{item} {date} {time}", 80));
	private final BoolSetting caption = add(new BoolSetting("caption", "Caption on drop clips", "The drop, its value, its source and kills since the last one. Saving takes longer.", false));
	private final BoolSetting captionName = add(new BoolSetting("captionName", "My name in the caption", "", false).under(caption));
	private final BoolSetting mark = add(new BoolSetting("mark", "Zenith mark", "A small logo in the corner of clips.", false));

	/** Starts and stops recording. */
	private static final ExecutorService LIVE = worker("Zenith clip control");
	/** Saves and edits clips, one at a time. */
	private static final ExecutorService WORK = worker("Zenith clips");

	private static ExecutorService worker(String name) {
		return Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name(name).factory());
	}

	private Recorder recorder;
	private Footage footage;
	private Track gameTrack, micTrack;
	private GameSound gameSound;
	private Microphone.Ear micEar;
	private Pending pending;
	private boolean starting, was, ready;
	private int saving, crashes, turn;
	private long retryAt, startedAt, cooledAt, gambleFrom, gambleOver, changedAt, checkAt;
	private String running = "", trouble = "";
	private volatile boolean low;
	private final Set<Ffmpeg.Encoder> bad = EnumSet.noneOf(Ffmpeg.Encoder.class);
	private Ffmpeg.Encoder chosen;
	private String chosenFor = "";
	private volatile Report report;
	private boolean dead;
	private static final Pattern DIED = Pattern.compile("^\\W*You (?:died|were killed|were slain|fell|burned|drowned|suffocated|starved|froze)\\b.*");

	public ClipThat() {
		super("clipThat", "Zenith Clip That", "Always holds the last moments of play and saves them as a video when something good happens, or when you ask.", Category.UTILITY, false);
		instance = this;
		add(new ActionSetting("gallery", "My clips", "Watch, trim, shrink for Discord, star and delete. Also /z clips.", "Open", ClipGallery::open));
		add(new ActionSetting("setup", "Setup and storage", "FFmpeg, the folder, and how much space it all takes.", "Open", ClipSetupScreen::open));
		add(new ActionSetting("now", "Clip now", "Saves the last moments right away. Also /z clip and the clip key.", "Clip", () -> ask("Menu")));
	}

	@Override
	public void init() {
		Hud.register(this);
		was = enabled();
		Ffmpeg.own(Config.get().clipFfmpeg);
		Microphone.use(Config.get().clipMic);
		LIVE.execute(this::openFolder);
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		Chat.listen(line -> {
			if (deaths.on() && enabled() && DIED.matcher(line.text()).matches()) died();
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			finish(System.nanoTime());
			stop();
			ClipVoice.instance.stop();
			LIVE.shutdown();
			WORK.shutdown();
			try {
				// A clip being saved gets a moment to finish.
				WORK.awaitTermination(8, TimeUnit.SECONDS);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			Path mine = buffers();
			try {
				if (mine.getParent() != null && Files.isDirectory(mine.getParent())) try (var left = Files.list(mine.getParent())) {
					for (Path p : left.filter(p -> p.getFileName().toString().matches("(buffer|work)-" + ProcessHandle.current().pid() + "(-\\d+)?")).toList()) Fetch.clean(p);
				}
			} catch (IOException e) {
				Zenith.LOG.warn("Couldn't clear the recording", e);
			}
		});
	}

	// ---- settings ----

	private static void apply() {
		var c = instance;
		if (c == null) return;
		switch (c.preset.get()) {
			case LIGHT -> c.quality(Size.P720, Rate.FPS_30, 5);
			case BALANCED -> c.quality(Size.P1080, Rate.FPS_60, 12);
			case HIGH -> c.quality(Size.NATIVE, Rate.FPS_60, 30);
			case DISCORD -> c.quality(Size.P720, Rate.FPS_30, 2);
			case CUSTOM -> {
			}
		}
	}

	private void quality(Size s, Rate r, int mbps) {
		size.set(s);
		rate.set(r);
		megabits.set(mbps);
	}

	/** Changing one of the parts by hand makes the preset Custom. */
	private void notice() {
		boolean same = switch (preset.get()) {
			case LIGHT -> size.get() == Size.P720 && rate.get() == Rate.FPS_30 && megabits.get() == 5;
			case BALANCED -> size.get() == Size.P1080 && rate.get() == Rate.FPS_60 && megabits.get() == 12;
			case HIGH -> size.get() == Size.NATIVE && rate.get() == Rate.FPS_60 && megabits.get() == 30;
			case DISCORD -> size.get() == Size.P720 && rate.get() == Rate.FPS_30 && megabits.get() == 2;
			case CUSTOM -> true;
		};
		if (!same) preset.set(Preset.CUSTOM);
	}

	private int fps() {
		return rate.get() == Rate.FPS_30 ? 30 : 60;
	}

	private long bits() {
		return megabits.get() * 1_000_000L;
	}

	private Ffmpeg.Encoder wanted() {
		return switch (with.get()) {
			case AUTO -> null;
			case NVIDIA -> Ffmpeg.Encoder.NVIDIA;
			case AMD -> Ffmpeg.Encoder.AMD;
			case INTEL -> Ffmpeg.Encoder.INTEL;
			case WINDOWS -> Ffmpeg.Encoder.WINDOWS;
			case PROCESSOR -> Ffmpeg.WINDOWS ? Ffmpeg.Encoder.SOFTWARE : Ffmpeg.Encoder.X264;
		};
	}

	/** The most the recording may take: what the longest wait needs, with room for busy scenes, and never past the cap. */
	private long limit() {
		long need = (before.get() + after.get() + 45L) * bits() / 8 * 3 / 2 + 8_000_000;
		return Math.min(need, hold.get() == Hold.MEMORY ? 400_000_000L : 2_000_000_000L);
	}

	public static Path folder() {
		String set = Config.get().clipFolder;
		return set.isBlank() ? Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize().resolve("clips") : Path.of(set);
	}

	private Path buffers() {
		return folder().resolve(".zenith").resolve("buffer-" + ProcessHandle.current().pid());
	}

	private void openFolder() {
		Path at = folder();
		try {
			ClipStore.sweep(at);
			ClipStore.open(at);
			ClipStore.expire(days.get());
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't read the clips folder", e);
		}
	}

	/** Moves to another folder. Clips already saved stay where they are. */
	public static void folder(Path to) {
		Config.get().clipFolder = to == null ? "" : to.toString();
		Config.save();
		instance.finish(System.nanoTime());
		instance.stop();
		WORK.execute(instance::openFolder);
	}

	/** What the settings mean in space, for reading before turning it on. */
	public static List<String> estimate() {
		var c = instance;
		double second = c.bits() / 8d + 20_000, clip = Math.min(second * (c.before.get() + c.after.get()), c.preset.get() == Preset.DISCORD ? ClipMaker.DISCORD : Double.MAX_VALUE);
		long sound = (long) (c.before.get() + c.after.get() + 75) * Track.RATE * ((c.sound.get() == Sound.OFF ? 0 : 4) + (c.mic.on() ? 2 : 0));
		String held = bytes(Math.round(c.bits() / 8d * (c.before.get() + 6)));
		return List.of("One clip: about " + bytes(Math.round(clip)) + ", " + (c.before.get() + c.after.get()) + " seconds",
				c.hold.get() == Hold.DISK ? "While playing: about " + held + " on the drive, never over " + bytes(c.limit()) : "While playing: about " + held + " of memory, never over " + bytes(c.limit()),
				c.hold.get() == Hold.DISK ? "Written over and over: about " + bytes(Math.round(c.bits() / 8d * 3600)) + " an hour" : "Nothing is written until a clip is saved",
				"Memory for sound: " + bytes(sound));
	}

	public static String bytes(long n) {
		return n >= 1_000_000_000 ? String.format(Locale.US, "%.1f GB", n / 1e9) : n >= 10_000_000 ? Math.round(n / 1e6) + " MB" : String.format(Locale.US, "%.1f MB", n / 1e6);
	}

	// ---- recording ----

	private static boolean onDragSim() {
		var server = Minecraft.getInstance().getCurrentServer();
		return ZenithChannel.on() || server != null && DragSimOnly.isDragSim(server.ip);
	}

	/** Recording stands still while the owner's test measures the frame rate without it. */
	static boolean rest;

	private boolean wants(Minecraft mc) {
		return !rest && enabled() && mc.level != null && mc.player != null && (where.get() == Where.EVERYWHERE || onDragSim()) && !DragSimOnly.hidden();
	}

	private void tick(Minecraft mc) {
		long now = System.nanoTime();
		if (Owner.is()) ClipTestScreen.watch();
		if (++turn % 20 == 0) notice();
		if (enabled() && !was) {
			trouble = "";
			crashes = 0;
			bad.clear();
			retryAt = 0;
			if (!Ffmpeg.ready()) ClipSetupScreen.open();
		}
		was = enabled();
		ClipVoice.instance.tick(mc, recorder != null);
		if (!enabled() && recorder == null && !starting) return;
		if (turn % 20 == 0) {
			// Looked up here once a second, not every frame.
			ready = Ffmpeg.ready();
			if (now >= checkAt) {
				checkAt = now + 5_000_000_000L;
				long keep = spare.get() * 1_000_000_000L;
				LIVE.execute(() -> low = ClipStore.space() < keep + (low ? 300_000_000L : 0));
			}
		}
		boolean want = wants(mc) && ready && trouble.isEmpty();
		if (want && low) {
			if (recorder != null) say("Clips stopped: the drive is nearly full", false);
			want = false;
		}
		if (!want) {
			if (recorder != null) {
				finish(now);
				stop();
			}
			return;
		}
		if (recorder == null) {
			if (!starting && now >= retryAt) start(mc);
			return;
		}
		String failed = recorder.failure();
		if (failed != null) {
			crashed(failed, now);
			return;
		}
		if (crashes > 0 && now - startedAt > 120_000_000_000L) crashes = 0;
		// New settings, or a window that has kept another shape for a while: begin again once nothing is being clipped.
		if (running.equals(signature(mc))) changedAt = 0;
		else if (changedAt == 0) changedAt = now;
		else if (now - changedAt > 3_000_000_000L && pending == null) {
			stop();
			retryAt = 0;
			return;
		}
		if (Gamble.hidesHistory()) {
			if (gambleFrom == 0) gambleFrom = now - (before.get() + 6) * 1_000_000_000L;
		} else if (gambleFrom != 0 && pending == null && now - gambleOver > 4_000_000_000L) gambleFrom = 0;
		if (Gamble.hidesHistory()) gambleOver = now;
		long keep = now - (before.get() + 6) * 1_000_000_000L;
		if (gambleFrom != 0) keep = Math.min(keep, gambleFrom);
		if (pending != null) keep = Math.min(keep, pending.from);
		footage.keepFrom(keep);
		boolean down = mc.player.isDeadOrDying();
		if (down && !dead && deaths.on()) died();
		dead = down;
		if (pending != null && now >= pending.to) {
			if (Gamble.hidesHistory() && now - pending.from < 200_000_000_000L) pending.to = now + after.get() * 1_000_000_000L;
			else finish(pending.to);
		}
	}

	/** The video's size for this window: the height asked for, never enlarged, in steps the encoder accepts. */
	private int[] shape(Minecraft mc) {
		var target = mc.getMainRenderTarget();
		int w = target.width, h = target.height, tall = size.get() == Size.P720 ? 720 : size.get() == Size.P1080 ? 1080 : h;
		if (h > tall) {
			w = Math.round(w * (tall / (float) h));
			h = tall;
		}
		if (w > 4096) {
			h = Math.round(h * (4096f / w));
			w = 4096;
		}
		return new int[]{Math.max(160, w / 4 * 4), Math.max(96, h / 2 * 2)};
	}

	private String signature(Minecraft mc) {
		int[] s = shape(mc);
		return s[0] + "x" + s[1] + " " + fps() + " " + bits() + " " + with.get() + " " + hold.get() + " " + sound.get() + " " + mic.on() + " " + before.get() + " " + after.get() + " " + Ffmpeg.program();
	}

	private void start(Minecraft mc) {
		var target = mc.getMainRenderTarget();
		if (target.width < 160 || target.height < 96) return;
		starting = true;
		int[] s = shape(mc);
		int fps = fps();
		long bits = bits(), limit = limit();
		String what = signature(mc), tested = s[0] + "x" + s[1] + " " + fps + " " + with.get() + " " + Ffmpeg.program();
		Ffmpeg.Encoder ask = wanted();
		Path disk = hold.get() == Hold.DISK ? buffers().resolveSibling(buffers().getFileName() + "-" + System.nanoTime() / 1_000_000 % 1_000_000) : null;
		LIVE.execute(() -> {
			Recorder made = null;
			Footage film = null;
			String problem = null;
			try {
				if (chosen == null || bad.contains(chosen) || !tested.equals(chosenFor)) {
					chosen = Ffmpeg.pick(ask, bad, s[0], s[1], fps);
					chosenFor = tested;
				}
				if (chosen == null) problem = "No video encoder works on this PC, so clips are off";
				else {
					film = new Footage(disk, limit);
					made = new Recorder(chosen, s[0], s[1], fps, bits, film);
					Zenith.LOG.info("Clips: {}x{} at {} with {}", s[0], s[1], fps, chosen.codec);
				}
			} catch (IOException e) {
				Zenith.LOG.warn("Clips couldn't start", e);
				problem = "Clips couldn't start. Check FFmpeg in Setup and storage";
				if (film != null) film.clear();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
			Recorder done = made;
			Footage reel = film;
			String wrong = problem;
			mc.execute(() -> started(mc, what, done, reel, wrong));
		});
	}

	private void started(Minecraft mc, String what, Recorder made, Footage film, String problem) {
		starting = false;
		if (made == null) {
			if (problem != null) {
				trouble = problem;
				say(problem, false);
			}
			return;
		}
		if (!wants(mc)) {
			made.close();
			WORK.execute(film::clear);
			return;
		}
		recorder = made;
		footage = film;
		running = what;
		startedAt = System.nanoTime();
		changedAt = 0;
		footage.keepFrom(startedAt);
		int seconds = before.get() + after.get() + 75;
		gameTrack = micTrack = null;
		if (sound.get() != Sound.OFF && GameSound.supported() && (sound.get() == Sound.ALL_PC_SOUND || GameSound.canBeAlone())) {
			gameTrack = new Track(2, seconds);
			gameSound = new GameSound(gameTrack, sound.get() == Sound.MINECRAFT_ONLY);
		}
		if (mic.on()) {
			Track track = micTrack = new Track(1, seconds);
			micEar = (data, count, time) -> track.add(data, count, time);
			Microphone.listen(micEar);
		}
		FrameTap.to(recorder);
	}

	private void stop() {
		if (recorder == null) return;
		FrameTap.to(null);
		recorder.close();
		if (gameSound != null) gameSound.close();
		if (micEar != null) Microphone.stop(micEar);
		gameSound = null;
		micEar = null;
		gameTrack = micTrack = null;
		recorder = null;
		gambleFrom = 0;
		// After any clip still being saved from it.
		WORK.execute(footage::clear);
		footage = null;
	}

	/** Forgets what went wrong and starts over, trying the encoders again. */
	void again() {
		finish(System.nanoTime());
		stop();
		trouble = "";
		crashes = 0;
		bad.clear();
		retryAt = 0;
		LIVE.execute(() -> chosen = null);
	}

	private void crashed(String why, long now) {
		Zenith.LOG.warn("The clip encoder stopped: {}", why);
		var encoder = recorder.encoder;
		boolean early = now - startedAt < 10_000_000_000L;
		finish(now);
		stop();
		crashes++;
		if (early) bad.add(encoder);
		retryAt = now + 2_000_000_000L * crashes;
		if (crashes == 1) say("Clips stopped for a moment and are starting again", false);
		if (crashes >= 4) {
			trouble = "FFmpeg keeps stopping, so clips are off for now";
			say(trouble, false);
		}
	}

	/** The screen can't be copied here at all. */
	static void failed(String why) {
		Minecraft.getInstance().execute(() -> {
			instance.stop();
			instance.trouble = why;
			say(why, false);
		});
	}

	// ---- what sets it off ----

	private static boolean real() {
		return instance != null && instance.enabled() && !TestMode.running() && !Tracker.trial();
	}

	/** Whether drops have to be followed for clips even with the Collection Log off. */
	public static boolean wantsDrops() {
		return instance != null && instance.enabled();
	}

	public static boolean timing() {
		return wantsDrops() && instance.bests.on();
	}

	/** A drop that landed, after any Drop Gamble has shown it. */
	public static void found(DropBook.Find f, boolean firstEver) {
		if (!real()) return;
		String why = instance.why(f.item(), f.tier(), f.count() > 0 ? f.value() / f.count() : 0, firstEver);
		if (why != null) instance.trigger(new Trigger(why, f.item(), f.tier() == null ? "" : f.tier(), f.source(), Double.isFinite(f.value()) ? f.value() : 0, f.gap(), f.time(), true, false));
	}

	/** Why this drop is worth a clip, or null. */
	String why(String item, String rarity, double each, boolean firstEver) {
		if (listed(item, items)) return "Drop";
		if (listed(item, never)) return null;
		if (first.on() && firstEver) return "First find";
		if (filters.on()) {
			if (quiet(item)) return null;
			var preset = LootPreferences.get(item).preset();
			if (preset == LootPreferences.Preset.NOTABLE || preset == LootPreferences.Preset.JACKPOT || Boolean.TRUE.equals(DropAlerts.pick(item))) return "Drop";
		}
		boolean rare = tier.get() != DropAlerts.From.NEVER && Drops.tierRank(rarity) >= Drops.tierRank(tier.get().name());
		boolean dear = value.get() > 0 && each >= value.get() * 1e6;
		return switch (rule.get()) {
			case RARITY_OR_PRICE -> rare || dear;
			case RARITY -> rare;
			case PRICE -> dear;
			case RARITY_AND_PRICE -> rare && dear;
			case ONLY_MY_FILTERS -> false;
		} ? "Drop" : null;
	}

	private static boolean listed(String item, TextSetting list) {
		String name = item.toLowerCase(Locale.ROOT);
		for (String want : list.get().toLowerCase(Locale.ROOT).split(",")) if (!want.isBlank() && name.contains(want.strip())) return true;
		return false;
	}

	/** The player's loot filters keep this one out of sight. */
	private static boolean quiet(String item) {
		return DropAlerts.neverAlerts(item) || dev.zenith.feature.chat.HideDrops.hidden(item);
	}

	public static void achievement(String name,long at) {
		if (real() && instance.achievements.on())
			instance.trigger(new Trigger("Achievement", name, "", "", 0, -1, at, true, false));
	}

	public static void missed(String item, String source, double points, long at) {
		if (real() && instance.miss.get() > 0 && points <= instance.miss.get() && !listed(item, instance.never) && !(instance.filters.on() && quiet(item)))
			instance.trigger(new Trigger("Close miss", item, "", source, 0, -1, at, true, false));
	}

	private Map<String, Long> fastest;
	private UUID fastestOf;

	/** A boss you killed and how long it took. The first time of each only sets the mark. */
	public static void timed(String boss, long ms) {
		if (real() && timing()) instance.time(boss, ms);
	}

	private void time(String boss, long ms) {
		var player = Minecraft.getInstance().player;
		if (player == null || ms <= 0) return;
		Path file = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("zenith/clip-bests").resolve(player.getUUID() + ".json");
		long at = System.currentTimeMillis();
		UUID who = player.getUUID();
		LIVE.execute(() -> {
			try {
				if (!who.equals(fastestOf)) {
					fastest = new TreeMap<>();
					fastestOf = who;
					if (Files.isRegularFile(file)) try {
						com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject().entrySet().forEach(e -> fastest.put(e.getKey(), e.getValue().getAsLong()));
					} catch (RuntimeException e) {
						Zenith.LOG.warn("Boss times were damaged, so they start over", e);
					}
				}
				Long old = fastest.get(boss);
				if (old != null && old <= ms) return;
				fastest.put(boss, ms);
				Files.createDirectories(file.getParent());
				Path temp = file.resolveSibling(file.getFileName() + ".tmp");
				Files.writeString(temp, new com.google.gson.Gson().toJson(fastest));
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
				if (old != null) Minecraft.getInstance().execute(() -> trigger(new Trigger("Personal best", String.format(Locale.US, "%s in %.1fs", boss, ms / 1000d), "", boss, 0, -1, at, true, false)));
			} catch (IOException e) {
				Zenith.LOG.warn("Couldn't save boss times", e);
			}
		});
	}

	private void died() {
		if (real()) trigger(new Trigger("Death", "Death", "", "", 0, -1, System.currentTimeMillis(), true, false));
	}

	static void voice() {
		if (real()) instance.trigger(Trigger.asked("Voice"));
	}

	/** Clips because the player said so: a key, a button or a command. */
	public static void ask(String how) {
		if (!instance.enabled()) {
			say("Turn on Zenith Clip That first", false);
			return;
		}
		instance.trigger(Trigger.asked(how));
	}

	/** Starts a clip, or stretches the one under way. False when it was left out. */
	boolean trigger(Trigger t) {
		long now = System.nanoTime(), wall = System.currentTimeMillis();
		if (recorder == null) {
			if (!t.auto) say(state(), false);
			return false;
		}
		long at = now - Math.clamp(wall - t.at, 0, 300_000) * 1_000_000L, until = now + after.get() * 1_000_000_000L;
		if (pending != null) {
			// Two at once make one clip, up to a length that stays sensible.
			pending.to = Math.max(pending.to, Math.min(until, pending.from + (before.get() + after.get() + 180) * 1_000_000_000L));
			pending.triggers.add(t);
			return true;
		}
		if (t.auto && now < cooledAt) return false;
		pending = new Pending(at - before.get() * 1_000_000_000L, until);
		pending.triggers.add(t);
		if (toast.on()) note("Clipped!", t.item.isEmpty() ? "Saving the last " + before.get() + " seconds" : t.item + (t.value > 0 ? " · " + PriceMath.coins(t.value) : ""), Theme.GOOD);
		return true;
	}

	/** Ends the clip under way at this moment and hands it over to be saved. */
	private void finish(long to) {
		if (pending == null || recorder == null) {
			pending = null;
			return;
		}
		Pending p = pending;
		pending = null;
		cooledAt = to + cooldown.get() * 1_000_000_000L;
		Trigger best = p.triggers.stream().max(Comparator.comparingDouble((Trigger t) -> t.value).thenComparing(t -> !t.item.isEmpty())).orElseThrow();
		var about = new ClipStore.About();
		about.trigger = best.kind;
		about.item = String.join(", ", p.triggers.stream().map(Trigger::item).filter(i -> !i.isEmpty()).distinct().limit(4).toList());
		about.tier = best.tier;
		about.source = best.source;
		about.value = p.triggers.stream().mapToDouble(Trigger::value).sum();
		about.test = p.triggers.stream().anyMatch(Trigger::test);
		List<String> lines = new ArrayList<>();
		if (caption.on() && !best.item.isEmpty()) {
			lines.add(best.item + (best.value > 0 ? "  ·  " + PriceMath.coins(best.value) : ""));
			List<String> more = new ArrayList<>();
			if (!best.source.isEmpty() && !best.item.startsWith(best.source)) more.add(best.source);
			if (best.since > 0) more.add(String.format(Locale.US, "%,d kills since the last", best.since));
			if (captionName.on()) more.add(Minecraft.getInstance().getUser().getName());
			if (!more.isEmpty()) lines.add(String.join("  ·  ", more));
		}
		Recorder from = recorder;
		var order = new ClipMaker.Order(p.from, to, from.width, from.height, footage, gameTrack, micTrack, gameVolume.get(), micVolume.get(), name(best, about, new Date()), about, lines,
				best.at, mark.on(), preset.get() == Preset.DISCORD, from.encoder, from.bits, total.get() * 1_000_000_000L, full.get() == Full.DELETE_THE_OLDEST, days.get());
		int dropped = from.dropped.get();
		saving++;
		WORK.execute(() -> {
			ClipMaker.Made made = null;
			String problem = null;
			try {
				// The last pictures may still be with the encoder.
				for (int i = 0; i < 40 && order.footage().newest() < to && from.failure() == null; i++) Thread.sleep(50);
				made = ClipMaker.make(order);
			} catch (ClipMaker.Problem e) {
				problem = e.getMessage();
			} catch (IOException | RuntimeException e) {
				Zenith.LOG.error("Couldn't save the clip", e);
				problem = "Couldn't save the clip";
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				problem = "The clip was interrupted";
			}
			var done = made;
			String wrong = problem;
			report = done == null ? new Report(order.name(), from.encoder.label, 0, dropped, false, false, 0, 0, 0, 0, wrong)
					: new Report(order.name(), from.encoder.label, done.frames(), dropped, done.game(), done.mic(), done.soundOff(), about.seconds, done.clip().size(), done.took(), "");
			Minecraft.getInstance().execute(() -> {
				saving--;
				if (wrong != null) {
					say(wrong, false);
					return;
				}
				if (toast.on()) note("Clip saved", Math.round(about.seconds) + " seconds · " + bytes(done.clip().size()), Theme.GOOD);
				chime();
			});
		});
	}

	private String name(Trigger t, ClipStore.About about, Date now) {
		return name(naming.get(), t.kind, about.item.isEmpty() ? t.title() : about.item, t.source, about.value, now);
	}

	static String name(String pattern, String kind, String item, String source, double worth, Date now) {
		String out = pattern.replace("{item}", item).replace("{boss}", source).replace("{value}", worth > 0 ? PriceMath.coins(worth) : "").replace("{trigger}", kind)
				.replace("{date}", new SimpleDateFormat("yyyy-MM-dd").format(now)).replace("{time}", new SimpleDateFormat("HH.mm.ss").format(now));
		return ClipStore.clean(out);
	}

	// ---- telling the player ----

	static void say(String text, boolean good) {
		note(text, "", good ? Theme.GOOD : Theme.BAD);
	}

	/** Drawn away from the game thread, and shown only on screen. */
	static void note(String title, String line, int color) {
		int scale = Minecraft.getInstance().getWindow().getGuiScale();
		Thread.ofVirtual().start(() -> {
			var image = ClipArt.toast(title, line, color, scale);
			Minecraft.getInstance().execute(() -> FrameTap.toast(image));
		});
	}

	private static void chime() {
		if (instance != null) play(instance.chime.get() / 100f);
	}

	/** A volume in clips, heard as it would be there. */
	private static void hear(int percent) {
		play(Math.min(1, percent / 100f));
	}

	private static void play(float volume) {
		if (volume > 0) Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6f, volume));
	}

	/** One line on what it is doing. */
	public static String state() {
		var c = instance;
		if (!c.enabled()) return "Clips are off";
		if (!Ffmpeg.ready()) return "Clips need FFmpeg. Open Setup and storage";
		if (!c.trouble.isEmpty()) return c.trouble;
		if (c.low) return "Clips stopped: the drive is nearly full";
		if (c.pending != null) return "Clipping";
		if (c.saving > 0) return "Saving a clip";
		if (c.recorder != null) return "Clips ready";
		return c.starting ? "Clips are starting" : c.where.get() == Where.DRAGSIM && !onDragSim() ? "Clips record on DragSim" : "Clips are waiting";
	}

	/** What is being recorded and held right now, for the setup page. */
	public static List<String> now() {
		var c = instance;
		if (c.recorder == null) return List.of(state());
		Recorder r = c.recorder;
		return List.of("Recording " + r.width + "×" + r.height + " at " + r.fps + " with " + r.encoder.label,
				"Holding " + bytes(c.footage.bytes()) + ", " + Math.max(0, (c.footage.newest() - c.footage.oldest()) / 1_000_000_000L) + " seconds, in " + (c.footage.onDisk() ? "a folder on the drive" : "memory"),
				"Sound: " + (c.gameSound == null ? c.sound.get() == Sound.OFF ? "off" : "not available on this system" : !c.gameSound.error().isEmpty() ? c.gameSound.error() : c.sound.get() == Sound.MINECRAFT_ONLY ? "Minecraft only" : "everything the PC plays")
						+ (c.micTrack != null ? Microphone.error().isEmpty() ? " and your microphone" : ". " + Microphone.error() : ""));
	}

	/** Minecraft's own sound was asked for on a Windows that can't give it. */
	public static boolean soundTooOld() {
		return GameSound.supported() && !GameSound.canBeAlone();
	}

	// ---- the panel ----

	@Override
	public String id() {
		return id;
	}

	@Override
	public String name() {
		return "Clip status";
	}

	@Override
	public float defaultX() {
		return .98f;
	}

	@Override
	public float defaultY() {
		return .3f;
	}

	@Override
	public void turnOff() {
		panel.set(false);
	}

	private List<String> lines = List.of();

	@Override
	public int[] size(boolean sample) {
		List<String> out = new ArrayList<>();
		if (sample || panel.on() && enabled()) out.add(sample ? "Clips ready" : state());
		if (sample || ClipVoice.listening()) out.add("Microphone on");
		lines = out;
		if (out.isEmpty()) return null;
		var font = Minecraft.getInstance().font;
		return new int[]{out.stream().mapToInt(font::width).max().orElse(0) + 23, out.size() * 11 + 7};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		if (lines.isEmpty()) return;
		var font = Minecraft.getInstance().font;
		HudStyle.panel(g, x, y, lines.stream().mapToInt(font::width).max().orElse(0) + 23, lines.size() * 11 + 7);
		for (int i = 0; i < lines.size(); i++) {
			boolean voice = lines.get(i).equals("Microphone on");
			int row = y + 4 + i * 11, color = voice ? 0xFFFF5B6E : pending != null ? 0xFFFFD385 : recorder != null || sample ? Theme.GOOD : Theme.FAINT;
			Draw.circle(g, x + 9, row + 4, 3, color);
			Draw.text(g, font, lines.get(i), x + 17, row, HudStyle.text());
		}
	}

	// ---- for the gallery and the test page ----

	/** Runs an edit on the clip thread, then tells the game thread how it went (null when it worked). */
	public static void work(java.util.concurrent.Callable<?> job, java.util.function.Consumer<String> then) {
		WORK.execute(() -> {
			String problem = null;
			try {
				job.call();
			} catch (ClipMaker.Problem e) {
				problem = e.getMessage();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				problem = "It was interrupted";
			} catch (Exception e) {
				Zenith.LOG.warn("Clip edit failed", e);
				problem = "That didn't work. The log has the reason";
			}
			String said = problem;
			Minecraft.getInstance().execute(() -> then.accept(said));
		});
	}

	/** An encoder for edits, found once. Only on the clip thread. */
	static Ffmpeg.Encoder editor() throws IOException, InterruptedException {
		if (!Ffmpeg.ready()) throw new ClipMaker.Problem("This needs FFmpeg. Open Setup and storage");
		Ffmpeg.Encoder known = instance.chosen;
		if (known == null) known = Ffmpeg.pick(null, Set.of(), 1280, 720, 60);
		if (known == null) throw new ClipMaker.Problem("No video encoder works on this PC");
		return known;
	}

	static Report report() {
		return instance.report;
	}

	static Recorder recorder() {
		return instance.recorder;
	}

	static Footage footage() {
		return instance.footage;
	}

	static boolean busy() {
		return instance.pending != null || instance.saving > 0;
	}
}
