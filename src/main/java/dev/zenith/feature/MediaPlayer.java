package dev.zenith.feature;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.Quads;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * A media player on the HUD, like Lunar's: the song or video playing on your computer (Spotify, YouTube in a browser,
 * or anything else that shows in the system's media controls), its cover, a progress bar, and previous, play/pause and
 * next buttons. The buttons can be clicked while chat is open, and have keys of their own.
 *
 * Windows: a small PowerShell helper reads Windows' own media controls (the ones in its volume pop-up).
 * macOS: AppleScript asks Spotify or Music. Linux: playerctl.
 */
public final class MediaPlayer {
	/** What's playing; null when nothing is. */
	public record Track(String title, String artist, String app, boolean playing, long pos, long dur, String art, boolean canPrev, boolean canNext, long at) {
		/** Where it is now, counting on from when it was read while it plays. */
		long now() {
			long p = playing ? pos + (Util.getMillis() - at) : pos;
			return dur > 0 ? Math.min(p, dur) : p;
		}
	}

	private static volatile Track track;
	private static volatile String status = "";
	/** The player app's volume, 0 to 100; -1 when it can't be read, which hides the bar. */
	private static volatile int volume = -1;
	private static long volumeSetAt, volumeSentAt;
	private static boolean draggingVolume;
	private static Process helper;
	private static Writer helperIn;
	private static Thread poller;
	private static volatile boolean running;
	private static String artLoaded = "";
	private static Identifier artId;
	private static final Identifier ART = Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "media_art");
	private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);

	private MediaPlayer() {
	}

	public static void init() {
		Hud.register(new Widget());
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			boolean want = Config.get().mediaPlayer;
			if (want && !running) start();
			else if (!want && running) stop();
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> stop());
		// The buttons work while chat is open (the mouse is free then).
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof ChatScreen)) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> !click(click.x(), click.y(), s.width, s.height));
			ScreenMouseEvents.allowMouseDrag(screen).register((s, click, dx, dy) -> !drag(click.x(), s.width, s.height));
			ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> !release());
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, horizontal, vertical) -> !scroll(mx, my, vertical, s.width, s.height));
		});
	}

	public static Track track() {
		return track;
	}

	/** A short note for the menu: what it's reading from, or why it can't. */
	public static String status() {
		return status;
	}

	// ------------------------------------------------------------------ reading what's playing

	private static synchronized void start() {
		running = true;
		status = "Starting…";
		if (OS.contains("win")) startWindows();
		else {
			poller = new Thread(MediaPlayer::pollLoop, "Zenith media");
			poller.setDaemon(true);
			poller.start();
		}
	}

	private static synchronized void stop() {
		running = false;
		track = null;
		if (helper != null) {
			helper.destroy();
			helper = null;
			helperIn = null;
		}
		if (poller != null) {
			poller.interrupt();
			poller = null;
		}
	}

	private static void startWindows() {
		try {
			Path script = Files.createTempFile("zenith-media", ".ps1");
			try (var in = MediaPlayer.class.getResourceAsStream("/assets/zenith/media/smtc.ps1")) {
				Files.write(script, in.readAllBytes());
			}
			script.toFile().deleteOnExit();
			helper = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", script.toString())
					.redirectErrorStream(false).start();
			helperIn = new OutputStreamWriter(helper.getOutputStream(), StandardCharsets.UTF_8);
			Process p = helper;
			Thread reader = new Thread(() -> {
				try (var r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
					String line;
					while ((line = r.readLine()) != null) {
						if (!line.startsWith("{")) continue;
						read(JsonParser.parseString(line).getAsJsonObject());
					}
				} catch (Exception ignored) {
				}
				if (running && helper == p) {
					status = "The Windows media reader stopped; switch the player off and on to restart it.";
					track = null;
				}
			}, "Zenith media");
			reader.setDaemon(true);
			reader.start();
			// Its errors go nowhere, but must be read so it never blocks.
			Thread err = new Thread(() -> {
				try {
					p.getErrorStream().transferTo(java.io.OutputStream.nullOutputStream());
				} catch (Exception ignored) {
				}
			}, "Zenith media errors");
			err.setDaemon(true);
			err.start();
			status = "Reading Windows' media controls (Spotify, browsers and other apps).";
		} catch (Exception e) {
			status = "Couldn't start the Windows media reader: " + e.getMessage();
		}
	}

	/** Why the last cover couldn't be read, if it couldn't (shown in the menu). */
	private static volatile String artError = "";

	public static String artError() {
		return artError;
	}

	private static void read(JsonObject o) {
		artError = str(o, "artError");
		// Not while you're changing it, or the bar would jump back to an older reading.
		if (!draggingVolume && Util.getMillis() - volumeSetAt > 1200) volume = o.has("vol") ? o.get("vol").getAsInt() : -1;
		if (o.has("none")) {
			track = null;
			return;
		}
		String title = str(o, "title");
		if (title.isEmpty()) {
			track = null;
			return;
		}
		String art = str(o, "art");
		if (art.isEmpty()) art = online(title, str(o, "artist"), str(o, "app"));
		track = new Track(title, str(o, "artist"), str(o, "app"), o.has("playing") && o.get("playing").getAsBoolean(),
				o.has("pos") ? o.get("pos").getAsLong() : 0, o.has("dur") ? o.get("dur").getAsLong() : 0, art,
				!o.has("canPrev") || o.get("canPrev").getAsBoolean(), !o.has("canNext") || o.get("canNext").getAsBoolean(), Util.getMillis());
	}

	/** Covers looked up online, by "title|artist": the saved file, "" while looking, or "-" when none was found. */
	private static final java.util.Map<String, String> ONLINE = new java.util.concurrent.ConcurrentHashMap<>();

	private static final java.net.http.HttpClient WEB = java.net.http.HttpClient.newBuilder().followRedirects(java.net.http.HttpClient.Redirect.NORMAL).connectTimeout(java.time.Duration.ofSeconds(5)).build();
	private static final java.util.regex.Pattern VIDEO = java.util.regex.Pattern.compile("\"videoId\":\"([\\w-]{11})\"");

	/**
	 * When the app doesn't share its cover (or it can't be read), one is looked up by title and artist: the video's
	 * thumbnail from YouTube or the song's cover from Apple's public music search. Browsers are tried on YouTube
	 * first, players on Apple first. Returns the saved file once it's ready, "" until then.
	 */
	private static String online(String title, String artist, String app) {
		if (title.isBlank()) return "";
		String key = title + "|" + artist;
		String got = ONLINE.get(key);
		if (got != null) return got.equals("-") ? "" : got;
		ONLINE.put(key, "");
		String a = app.toLowerCase(Locale.ROOT);
		boolean browser = a.matches("[0-9a-f]{16}") || a.matches(".*(chrome|edge|firefox|brave|opera|vivaldi|youtube|308046b0af4a39cb).*");
		Thread t = new Thread(() -> {
			String words = (artist + " " + title).trim();
			String url = browser ? youtube(words) : apple(words);
			if (url == null) url = browser ? apple(words) : youtube(words);
			try {
				var img = url == null ? null : javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(fetch(url)));
				if (img == null) {
					ONLINE.put(key, "-");
					return;
				}
				// A thumbnail is wide; the middle square of it is kept.
				int side = Math.min(img.getWidth(), img.getHeight());
				Path dir = Path.of(System.getProperty("java.io.tmpdir"), "zenith-media");
				Files.createDirectories(dir);
				Path file = dir.resolve("online-" + Integer.toHexString(key.hashCode()) + ".png");
				javax.imageio.ImageIO.write(img.getSubimage((img.getWidth() - side) / 2, (img.getHeight() - side) / 2, side, side), "png", file.toFile());
				ONLINE.put(key, file.toString());
			} catch (Exception e) {
				ONLINE.put(key, "-");
			}
		}, "Zenith cover lookup");
		t.setDaemon(true);
		t.start();
		return "";
	}

	private static byte[] fetch(String url) throws Exception {
		var res = WEB.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).timeout(java.time.Duration.ofSeconds(8))
				.header("User-Agent", "Mozilla/5.0").header("Accept-Language", "en").build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray());
		if (res.statusCode() != 200) throw new java.io.IOException("HTTP " + res.statusCode());
		return res.body();
	}

	/** The thumbnail of the first video a YouTube search finds, or null. */
	private static String youtube(String words) {
		try {
			var m = VIDEO.matcher(new String(fetch("https://www.youtube.com/results?search_query=" + java.net.URLEncoder.encode(words, StandardCharsets.UTF_8)), StandardCharsets.UTF_8));
			return m.find() ? "https://i.ytimg.com/vi/" + m.group(1) + "/mqdefault.jpg" : null;
		} catch (Exception e) {
			return null;
		}
	}

	private static String apple(String words) {
		try {
			var results = JsonParser.parseString(new String(fetch("https://itunes.apple.com/search?media=music&entity=song&limit=1&term=" + java.net.URLEncoder.encode(words, StandardCharsets.UTF_8)), StandardCharsets.UTF_8))
					.getAsJsonObject().getAsJsonArray("results");
			return results == null || results.isEmpty() ? null : results.get(0).getAsJsonObject().get("artworkUrl100").getAsString().replace("100x100bb", "300x300bb");
		} catch (Exception e) {
			return null;
		}
	}

	private static String str(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
	}

	/** macOS and Linux: ask every second. */
	private static void pollLoop() {
		status = OS.contains("mac") ? "Reading Spotify or Music." : "Reading media players through playerctl.";
		while (running) {
			try {
				Track t = OS.contains("mac") ? pollMac() : pollLinux();
				track = t;
				Thread.sleep(1000);
			} catch (InterruptedException e) {
				return;
			} catch (Exception e) {
				track = null;
				try {
					Thread.sleep(3000);
				} catch (InterruptedException ie) {
					return;
				}
			}
		}
	}

	private static String run(String... cmd) throws Exception {
		Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
		String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
		p.waitFor();
		return out;
	}

	private static Track pollMac() throws Exception {
		for (String app : new String[]{"Spotify", "Music"}) {
			String script = "if application \"" + app + "\" is running then tell application \"" + app + "\" to return (name of current track) & \"\\t\" & (artist of current track) & \"\\t\" & (player state as string) & \"\\t\" & (player position) & \"\\t\" & (duration of current track) & \"\\t\" & (sound volume)";
			String out = run("osascript", "-e", script);
			String[] f = out.split("\t");
			if (f.length < 5 || f[0].isBlank()) continue;
			double dur = parse(f[4]);
			if (!draggingVolume && Util.getMillis() - volumeSetAt > 1200) volume = f.length > 5 ? (int) parse(f[5]) : -1;
			if (app.equals("Spotify")) dur /= 1000.0;
			return new Track(f[0], f[1], app, f[2].contains("playing"), (long) (parse(f[3]) * 1000), (long) (dur * 1000), macArt(app, f[0] + "|" + f[1]), true, true, Util.getMillis());
		}
		return null;
	}

	private static String macArtKey = "", macArtPath = "";
	private static int macArtTries;

	/**
	 * The cover on macOS, saved to a file once per song: Spotify gives a link to it (downloaded here), Music its
	 * picture's bytes (written out by AppleScript).
	 */
	private static String macArt(String app, String key) {
		if (!key.equals(macArtKey)) {
			macArtKey = key;
			macArtPath = "";
			macArtTries = 0;
		}
		if (!macArtPath.isEmpty() || macArtTries++ > 5) return macArtPath;
		try {
			Path dir = Path.of(System.getProperty("java.io.tmpdir"), "zenith-media");
			Files.createDirectories(dir);
			Path file = dir.resolve("art-" + Integer.toHexString(key.hashCode()) + (app.equals("Spotify") ? ".img" : ".dat"));
			if (app.equals("Spotify")) {
				String url = run("osascript", "-e", "tell application \"Spotify\" to return artwork url of current track").trim();
				if (!url.startsWith("http")) {
					artError = "Spotify gave no cover";
					return "";
				}
				var client = java.net.http.HttpClient.newBuilder().followRedirects(java.net.http.HttpClient.Redirect.NORMAL).connectTimeout(java.time.Duration.ofSeconds(5)).build();
				var res = client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).timeout(java.time.Duration.ofSeconds(8)).build(), java.net.http.HttpResponse.BodyHandlers.ofFile(file));
				if (res.statusCode() != 200) {
					artError = "the cover download failed (" + res.statusCode() + ")";
					return "";
				}
			} else {
				String posix = file.toString().replace("\"", "");
				String out = run("osascript", "-e", "tell application \"Music\" to set d to raw data of artwork 1 of current track", "-e",
						"set f to open for access (POSIX file \"" + posix + "\") with write permission", "-e", "set eof of f to 0", "-e", "write d to f", "-e", "close access f");
				if (!Files.exists(file) || Files.size(file) == 0) {
					artError = "Music gave no cover" + (out.isBlank() ? "" : ": " + out);
					return "";
				}
			}
			artError = "";
			macArtPath = file.toString();
		} catch (Exception e) {
			artError = "couldn't get the cover: " + e.getMessage();
		}
		return macArtPath;
	}

	private static Track pollLinux() throws Exception {
		String out = run("playerctl", "metadata", "--format", "{{title}}\t{{artist}}\t{{status}}\t{{position}}\t{{mpris:length}}\t{{playerName}}\t{{volume}}");
		String[] f = out.split("\t");
		if (f.length < 6 || f[0].isBlank() || out.startsWith("No players")) return null;
		if (!draggingVolume && Util.getMillis() - volumeSetAt > 1200) volume = f.length > 6 && !f[6].isBlank() ? (int) Math.round(parse(f[6]) * 100) : -1;
		return new Track(f[0], f[1], f[5], f[2].equalsIgnoreCase("Playing"), (long) (parse(f[3]) / 1000), (long) (parse(f[4]) / 1000), "", true, true, Util.getMillis());
	}

	private static double parse(String s) {
		try {
			return Double.parseDouble(s.trim().replace(',', '.'));
		} catch (Exception e) {
			return 0;
		}
	}

	// ------------------------------------------------------------------ controls

	/** "toggle", "next" or "prev". */
	public static void command(String what) {
		Track t = track;
		if (t != null && what.equals("toggle"))
			track = new Track(t.title, t.artist, t.app, !t.playing, t.now(), t.dur, t.art, t.canPrev, t.canNext, Util.getMillis());
		Util.ioPool().execute(() -> {
			try {
				if (helperIn != null) {
					synchronized (MediaPlayer.class) {
						helperIn.write(what + "\n");
						helperIn.flush();
					}
				} else if (OS.contains("mac")) {
					String app = t != null && t.app.equals("Music") ? "Music" : "Spotify";
					String verb = switch (what) {
						case "next" -> "next track";
						case "prev" -> "previous track";
						default -> "playpause";
					};
					if (what.startsWith("vol ")) verb = "set sound volume to " + what.substring(4);
					run("osascript", "-e", "tell application \"" + app + "\" to " + verb);
				} else if (!OS.contains("win") && what.startsWith("vol ")) {
					run("playerctl", "volume", String.valueOf(Integer.parseInt(what.substring(4)) / 100.0));
				} else if (!OS.contains("win")) {
					run("playerctl", switch (what) {
						case "next" -> "next";
						case "prev" -> "previous";
						default -> "play-pause";
					});
				}
			} catch (Exception ignored) {
			}
		});
	}

	// ------------------------------------------------------------------ the widget

	private static final int W = 190, H = 50, ART_SIZE = 38;

	/** Chat open: a click on one of the widget's buttons. Returns true when it was one. */
	private static boolean click(double mx, double my, int sw, int sh) {
		if (!Config.get().mediaPlayer || track == null) return false;
		Hud.Element e = null;
		for (Hud.Element el : Hud.elements()) if (el.id().equals("media")) e = el;
		if (e == null) return false;
		int[] b = Hud.box(e, false, sw, sh);
		if (b == null) return false;
		float sc = Hud.scale(e);
		double lx = (mx - b[0]) / sc, ly = (my - b[1]) / sc;
		if (volume >= 0 && lx >= volumeX() - 11 && lx < volumeX() + volumeWidth(track) + 3 && ly >= 27 && ly < 39) {
			draggingVolume = true;
			setVolume((int) Math.round((lx - volumeX()) * 100.0 / volumeWidth(track)), true);
			return true;
		}
		for (int i = 0; i < 3; i++) {
			int[] r = button(i);
			if (lx >= r[0] && lx < r[0] + r[2] && ly >= r[1] && ly < r[1] + r[3]) {
				command(i == 0 ? "prev" : i == 1 ? "toggle" : "next");
				return true;
			}
		}
		return false;
	}

	/** The volume bar: from just right of the buttons to just before the app's name. */
	private static int volumeX() {
		return textX() + 58;
	}

	private static int volumeWidth(Track t) {
		int name = Config.get().mediaShowApp && t != null ? Minecraft.getInstance().font.width(appName(t.app)) + 7 : 0;
		return Math.max(20, W - 8 - name - volumeX());
	}

	private static void setVolume(int to, boolean sendNow) {
		volume = Math.clamp(to, 0, 100);
		volumeSetAt = Util.getMillis();
		// While dragging, only so often: the helper takes one command at a time.
		if (sendNow || volumeSetAt - volumeSentAt > 120) {
			volumeSentAt = volumeSetAt;
			command("vol " + volume);
		}
	}

	/** Chat open: dragging the bar. */
	private static boolean drag(double mx, int sw, int sh) {
		if (!draggingVolume) return false;
		for (Hud.Element e : Hud.elements()) {
			if (!e.id().equals("media")) continue;
			int[] b = Hud.box(e, false, sw, sh);
			if (b != null) setVolume((int) Math.round(((mx - b[0]) / Hud.scale(e) - volumeX()) * 100.0 / volumeWidth(track)), false);
		}
		return true;
	}

	private static boolean release() {
		if (!draggingVolume) return false;
		draggingVolume = false;
		setVolume(volume, true);
		return true;
	}

	/** Chat open: the wheel over the player turns it up or down. */
	private static boolean scroll(double mx, double my, double amount, int sw, int sh) {
		if (!Config.get().mediaPlayer || track == null || volume < 0 || amount == 0) return false;
		for (Hud.Element e : Hud.elements()) {
			if (!e.id().equals("media")) continue;
			int[] b = Hud.box(e, false, sw, sh);
			if (b == null || mx < b[0] || my < b[1] || mx >= b[0] + b[2] || my >= b[1] + b[3]) return false;
			setVolume(volume + (amount > 0 ? 5 : -5), true);
			return true;
		}
		return false;
	}

	/** Button i's box inside the widget: previous, play/pause, next. */
	private static int[] button(int i) {
		int x0 = textX();
		return new int[]{x0 - 2 + i * 16, 27, 14, 12};
	}

	private static int textX() {
		return Config.get().mediaArt ? 8 + ART_SIZE : 8;
	}

	private static String time(long ms) {
		long s = Math.max(0, ms / 1000);
		return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format("%d:%02d", s / 60, s % 60);
	}

	private static String appName(String app) {
		String a = app.toLowerCase(Locale.ROOT);
		if (a.contains("spotify")) return "Spotify";
		if (a.contains("chrome")) return "Chrome";
		if (a.contains("msedge") || a.contains("edge")) return "Edge";
		if (a.contains("firefox")) return "Firefox";
		if (a.contains("opera")) return "Opera";
		if (a.contains("brave")) return "Brave";
		if (a.contains("music")) return "Music";
		int dot = app.lastIndexOf('.');
		String n = dot >= 0 && dot < app.length() - 1 ? app.substring(dot + 1) : app;
		return n.endsWith(".exe") ? n.substring(0, n.length() - 4) : n.length() > 14 ? n.substring(0, 14) : n;
	}

	/** The cover's main color (its average, brightened a little), for the "From the cover" theme. */
	private static int coverColor = 0xFF8A5CFF;

	/** Loads a new cover into a texture (on the render thread). */
	private static Identifier art(String path) {
		if (path == null || path.isEmpty()) return null;
		if (path.equals(artLoaded)) return artId;
		artLoaded = path;
		artId = null;
		try {
			var img = readImage(Path.of(path));
			long r = 0, gr = 0, b = 0, n = 0;
			for (int yy = 0; yy < img.getHeight(); yy += 4)
				for (int xx = 0; xx < img.getWidth(); xx += 4) {
					int px = img.getPixel(xx, yy);
					r += px >> 16 & 0xFF;
					gr += px >> 8 & 0xFF;
					b += px & 0xFF;
					n++;
				}
			if (n > 0) coverColor = vivid((int) (r / n), (int) (gr / n), (int) (b / n));
			var tex = new net.minecraft.client.renderer.texture.DynamicTexture(() -> "Zenith media art", img);
			Minecraft.getInstance().getTextureManager().register(ART, tex);
			artId = ART;
		} catch (Exception e) {
			artError = "couldn't load the cover: " + e.getMessage();
		}
		return artId;
	}

	/** A PNG straight in; anything else (JPEG, say) through Java's own decoder. */
	private static com.mojang.blaze3d.platform.NativeImage readImage(Path file) throws java.io.IOException {
		byte[] bytes = Files.readAllBytes(file);
		try {
			return com.mojang.blaze3d.platform.NativeImage.read(new java.io.ByteArrayInputStream(bytes));
		} catch (Exception notPng) {
			var bi = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
			if (bi == null) throw new java.io.IOException("not an image Zenith can read");
			var img = new com.mojang.blaze3d.platform.NativeImage(bi.getWidth(), bi.getHeight(), false);
			for (int y = 0; y < bi.getHeight(); y++)
				for (int x = 0; x < bi.getWidth(); x++) img.setPixel(x, y, bi.getRGB(x, y) | 0xFF000000);
			return img;
		}
	}

	/** A colour with the cover's hue, bright and saturated enough to read on a dark card. */
	private static int vivid(int r, int g, int b) {
		float[] hsv = java.awt.Color.RGBtoHSB(r, g, b, null);
		return 0xFF000000 | (java.awt.Color.HSBtoRGB(hsv[0], Math.max(0.45f, hsv[1]), Math.max(0.85f, hsv[2])) & 0xFFFFFF);
	}

	/** The menu's previews use this. */
	public static int themeColor(float place, int x, int y) {
		return color(place, x, y);
	}

	/** The theme's colour at a place along the widget (0 to 1). */
	static int color(float place, int x, int y) {
		Config c = Config.get();
		if (c.mediaTheme.equals("COVER")) return coverColor;
		Config.ArrayTheme t;
		try {
			t = Config.ArrayTheme.valueOf(c.mediaTheme);
		} catch (Exception e) {
			t = Config.ArrayTheme.ACCENT;
		}
		if (t == Config.ArrayTheme.CUSTOM) {
			float p = place - Util.getMillis() / 1000f * 0.3f;
			float f = p - (float) Math.floor(p);
			float k = f < 0.5f ? f * 2 : 2 - f * 2;
			return Anim.lerpColor(c.mediaColorA, c.mediaColorB, k * k * (3 - 2 * k));
		}
		return dev.zenith.ui.ArrayListHud.color(t, place, x, y);
	}

	private static final class Widget implements Hud.Element {
		@Override
		public boolean switchedOn() {
			return Config.get().mediaPlayer;
		}

		public String id() {
			return "media";
		}

		public String name() {
			return "Media player";
		}

		public float defaultX() {
			return 0.77f;
		}

		public float defaultY() {
			return 0.42f;
		}

		public int[] size(boolean sample) {
			Config c = Config.get();
			if (sample) return new int[]{W, H};
			if (!c.mediaPlayer || track == null || Minecraft.getInstance().options.hideGui) return null;
			if (c.mediaHidePaused && !track.playing) return null;
			return new int[]{W, H};
		}


		@Override
		public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
			Config c = Config.get();
			Track t = sample && track == null ? new Track("Song title", "Artist", "Spotify", true, 83_000, 211_000, "", true, true, Util.getMillis()) : track;
			if (t == null) return;
			Font font = Minecraft.getInstance().font;
			int acc = color(0f, x, y);
			float op = c.mediaOpacity / 100f;
			// The card: plain dark, tinted with the theme's colours, or glass.
			switch (c.mediaStyle) {
				case 1 -> {
					Draw.round(g, x, y, W, H, 7, Anim.withAlpha(0xFF0C0C12, op));
					// The tint covers the whole card, inside its ring: narrow strips at the rounded ends, wider between.
					Quads tint = new Quads(W / 4 + 12);
					for (int k = 1; k < W - 1; ) {
						int step = k < 7 || k >= W - 7 ? 1 : Math.min(4, W - 7 - k);
						int inset = Math.max(1, Draw.corner(7, Math.min(6, Math.min(k, W - 1 - k))));
						int col = color(k / (float) W * 0.6f, x + k, y);
						Draw.rect(tint, x + k, y + inset, step, H - inset * 2, Anim.withAlpha(col, 0.16f * op));
						k += step;
					}
					tint.draw(g);
				}
				case 2 -> {
					// Smoky glass: see-through, but dark enough for white text over a bright sky, with a light sheen on top.
					Draw.round(g, x, y, W, H, 7, Anim.withAlpha(0xFF14141C, 0.42f * op + 0.08f));
					Quads sheen = new Quads(6);
					for (int k = 0; k < 6; k++) Draw.rect(sheen, x + 4, y + 1 + k, W - 8, 1, Anim.withAlpha(0xFFFFFFFF, 0.10f - k * 0.016f));
					sheen.draw(g);
				}
				default -> Draw.round(g, x, y, W, H, 7, Anim.withAlpha(0xFF0C0C12, op));
			}
			if (c.mediaOutline) {
				// A ring in the theme's colours, flowing round, curving at the corners as the card does.
				Draw.outline(g, x, y, W, H, 7, (px, py) -> {
					// The nearest edge says how far round this is: corner pixels then sit between their neighbors.
					int top = py - y, bottom = y + H - py, left = px - x, right = x + W - px;
					int near = Math.min(Math.min(top, bottom), Math.min(left, right));
					int along = near == top ? px - x : near == right ? W + py - y : near == bottom ? W + H + x + W - px : 2 * W + H + y + H - py;
					return color(along / (float) (2 * (W + H)), px, py);
				});
			}
			// The cover (or a note where there's none).
			int tx = x + textX(), tw = W - textX() - 8;
			if (c.mediaArt) {
				Identifier id = sample ? null : art(t.art);
				if (id != null) g.blit(RenderPipelines.GUI_TEXTURED, id, x + 6, y + 6, 0f, 0f, ART_SIZE, ART_SIZE, 96, 96, 96, 96);
				else {
					Draw.round(g, x + 6, y + 6, ART_SIZE, ART_SIZE, 5, Anim.withAlpha(acc, 0.25f));
					Draw.textCentered(g, font, "♪", x + 6 + ART_SIZE / 2, y + 6 + ART_SIZE / 2 - 4, acc);
				}
			}
			String sub = t.artist.isEmpty() ? appName(t.app) : t.artist;
			String song = t.title + "\n" + sub;
			if (!song.equals(scrolled)) {
				scrolled = song;
				scrolledAt = Util.getMillis();
			}
			marquee(g, font, t.title, tx, y + 6, tw, Theme.TEXT);
			marquee(g, font, sub, tx, y + 17, tw, Theme.MUTED);
			// Previous, play/pause, next.
			boolean chat = Minecraft.getInstance().screen instanceof ChatScreen;
			double mx = Minecraft.getInstance().mouseHandler.xpos() * g.guiWidth() / Math.max(1, Minecraft.getInstance().getWindow().getScreenWidth());
			double my = Minecraft.getInstance().mouseHandler.ypos() * g.guiHeight() / Math.max(1, Minecraft.getInstance().getWindow().getScreenHeight());
			Quads controls = new Quads(20);
			for (int i = 0; i < 3; i++) {
				int[] r = button(i);
				int bx = x + r[0], by = y + r[1];
				boolean enabled = i == 1 || (i == 0 ? t.canPrev : t.canNext);
				boolean over = chat && local(mx, my, bx, by, r[2], r[3], g);
				if (over && enabled) Draw.round(g, bx, by, r[2], r[3], 3, 0x30FFFFFF);
				int col = !enabled ? Theme.FAINT : over ? acc : Theme.TEXT;
				icon(controls, i == 1 ? (t.playing ? 3 : 1) : i == 0 ? 0 : 2, bx + r[2] / 2, by + r[3] / 2, col);
			}
			if (c.mediaShowApp) {
				String app = appName(t.app);
				Draw.text(g, font, app, x + W - 8 - font.width(app), y + 29, Theme.FAINT);
			}
			// Volume: a speaker and a thin bar with a knob.
			int vol = sample && volume < 0 ? 60 : volume;
			if (vol >= 0) {
				int vx = x + volumeX(), vw = volumeWidth(t), mid = y + 33;
				int ink = draggingVolume ? Theme.TEXT : Theme.FAINT;
				Draw.rect(controls, vx - 10, mid - 1, 2, 3, ink);
				for (int q = 0; q < 3; q++) Draw.rect(controls, vx - 8 + q, mid - 2 - q, 1, 5 + q * 2, ink);
				if (vol == 0) Draw.rect(controls, vx - 4, mid, 2, 1, ink);
				Draw.round(g, vx, mid - 1, vw, 3, 1, 0x40FFFFFF);
				int filled = Math.round(vw * vol / 100f);
				strip(g, vx, mid, vw, filled);
				Draw.round(g, vx + Math.clamp(filled - 2, 0, vw - 4), mid - 2, 4, 5, 2, 0xFFFFFFFF);
			}
			controls.draw(g);
			// Progress.
			long now = t.now();
			int bx = tx, bw = tw, by = y + H - 7;
			if (t.dur > 0) {
				String a = time(now), b = time(t.dur);
				float k = Math.clamp(now / (float) t.dur, 0f, 1f);
				int timesW = font.width(a) + font.width(b) + 8;
				Draw.textScaled(g, font, a, bx, by - 3, 0.75f, Theme.FAINT);
				Draw.textScaled(g, font, b, bx + bw - Math.round(font.width(b) * 0.75f), by - 3, 0.75f, Theme.FAINT);
				int px = bx + Math.round(font.width(a) * 0.75f) + 4, pw = bw - Math.round(timesW * 0.75f) - 4;
				Draw.round(g, px, by - 1, pw, 3, 1, 0x40FFFFFF);
				int fill = Math.max(3, Math.round(pw * k));
				strip(g, px, by, pw, fill);
			}
		}

		private static void strip(GuiGraphicsExtractor g, int x, int y, int width, int fill) {
			if (fill <= 0) return;
			Quads strip = new Quads((fill + 1) / 2);
			for (int q = 0; q < fill; q += 2) {
				Draw.rect(strip, x + q, y - 1, Math.min(2, fill - q), 3, color(q / (float) width * 0.5f, x + q, y));
			}
			strip.draw(g);
		}

		private String scrolled = "";
		private long scrolledAt;

		/** Text in a space {@code w} wide: still if it fits, else it waits, scrolls to its end, waits, and starts over. */
		private void marquee(GuiGraphicsExtractor g, Font font, String text, int x, int y, int w, int color) {
			int over = font.width(text) - w;
			if (over <= 0) {
				Draw.text(g, font, text, x, y, color);
				return;
			}
			long wait = 1_600, run = over * 45L, hold = 1_600;
			long at = (Util.getMillis() - scrolledAt) % (wait + run + hold);
			float shift = at < wait ? 0 : at < wait + run ? over * (at - wait) / (float) run : over;
			g.enableScissor(x, y - 1, x + w, y + 10);
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(-shift, 0);
			Draw.text(g, font, text, x, y, color);
			pose.popMatrix();
			g.disableScissor();
		}

		/** Whether the mouse (in GUI pixels) is over a box drawn at (x, y) inside the scaled widget. */
		private boolean local(double mx, double my, int x, int y, int w, int h, GuiGraphicsExtractor g) {
			var m = new org.joml.Matrix3x2f(g.pose());
			var p = m.transformPosition(new org.joml.Vector2f(x, y));
			var q = m.transformPosition(new org.joml.Vector2f(x + w, y + h));
			return mx >= p.x && mx < q.x && my >= p.y && my < q.y;
		}
	}

	/** 0 previous, 1 play, 2 next, 3 pause: small shapes centered on (cx, cy). */
	private static void icon(Quads g, int kind, int cx, int cy, int col) {
		switch (kind) {
			case 1 -> triangle(g, cx - 2, cy, 5, true, col);
			case 3 -> {
				Draw.rect(g, cx - 3, cy - 3, 2, 7, col);
				Draw.rect(g, cx + 1, cy - 3, 2, 7, col);
			}
			case 2 -> {
				triangle(g, cx - 3, cy, 4, true, col);
				Draw.rect(g, cx + 2, cy - 3, 1, 7, col);
			}
			default -> {
				Draw.rect(g, cx - 3, cy - 3, 1, 7, col);
				triangle(g, cx + 2, cy, 4, false, col);
			}
		}
	}

	/** A pixel triangle pointing right (or left), its flat side at x0, size columns wide. */
	private static void triangle(Quads g, int x0, int cy, int size, boolean right, int col) {
		for (int i = 0; i < size; i++) {
			int half = size - 1 - i;
			int x = right ? x0 + i : x0 - i;
			Draw.rect(g, x, cy - half, 1, half * 2 + 1, col);
		}
	}
}
