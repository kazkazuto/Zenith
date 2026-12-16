package dev.zenith.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Changelog;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Updates from inside the game, only when you ask. On start Zenith asks GitHub for the newest release of
 * kazkazuto/Zenith; if it's newer, a chat message with an Update button appears when you join a server, and the
 * What's New page shows one too. Clicking it (or /z update) downloads the new jar, checks it against the checksum
 * published with the release, and starts a small helper ({@link Swapper}) that swaps the jars once Minecraft closes.
 * The next launch runs the new version. Nothing is downloaded or installed without the click.
 */
public final class Updater {
	public static final String REPO = "kazkazuto/Zenith";
	private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";

	public enum State {CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY, FAILED, UNAVAILABLE}

	private static volatile State state = State.CHECKING;
	private static volatile String latest = "", url = "", sha256 = "", error = "";
	private static final String LATEST_PAGE = "https://github.com/" + REPO + "/releases/latest";
	/** How often to look for a new release while playing. */
	private static final long POLL_MS = 60_000;
	/** The last tag GitHub's latest-release page pointed at, so the full check only runs when it changes. */
	private static volatile String seenTag = "";
	private static long lastPoll, lastReminder = -1, snoozedUntil;
	private static boolean remindedThisSession;
	/** Set when you asked for a check (/z update), so a result with nothing new is still said. */
	private static volatile boolean announce;
	private static int polls;
	private static Object lastLevel;

	private Updater() {
	}

	public static State state() {
		return state;
	}

	public static String latest() {
		return latest;
	}

	public static String error() {
		return error;
	}

	public static boolean available() {
		return state == State.AVAILABLE;
	}

	public static void init() {
		cleanOldDownloads();
		check();
		lastPoll = Util.getMillis();
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> mc.execute(() -> remind(true)));
		ClientTickEvents.END_CLIENT_TICK.register(Updater::tick);
	}

	/**
	 * Every minute, asks github.com which release is newest (one tiny request: the page's redirect, not the API).
	 * When that changes to a newer version, the full check confirms its jar is up and tells you. Also reminds you,
	 * as often as you've chosen, until you update.
	 */
	private static void tick(Minecraft mc) {
		// Once per version: a download that fails, or a copy that can't be swapped, isn't retried over and over.
		if (Config.get().updateAuto && state == State.AVAILABLE && !latest.equals(autoTried)) {
			autoTried = latest;
			update();
		}
		long now = Util.getMillis();
		if (now - lastPoll >= POLL_MS && state != State.DOWNLOADING && state != State.READY && state != State.CHECKING) {
			lastPoll = now;
			poll();
			// A backstop: the quick look above only sees a new tag, so every 5 minutes ask for the full answer too.
			if (++polls % 5 == 0 && (state == State.UP_TO_DATE || state == State.UNAVAILABLE)) check();
		}
		if (mc.level != lastLevel) {
			boolean changed = lastLevel != null && mc.level != null;
			lastLevel = mc.level;
			if (changed && Config.get().updateRemind == Config.UpdateRemind.LOBBY) remind(false);
		}
		if (Config.get().updateRemind == Config.UpdateRemind.HALF_HOUR && lastReminder >= 0 && now - lastReminder > 30 * 60_000) remind(false);
	}

	private static void poll() {
		HttpClient noRedirects = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
		HttpRequest request = HttpRequest.newBuilder(URI.create(LATEST_PAGE)).timeout(Duration.ofSeconds(10))
				.header("User-Agent", "Zenith/" + Changelog.VERSION).method("HEAD", HttpRequest.BodyPublishers.noBody()).build();
		noRedirects.sendAsync(request, HttpResponse.BodyHandlers.discarding()).whenComplete((response, e) -> {
			if (e != null || response == null) return;
			String where = response.headers().firstValue("location").orElse("");
			int at = where.lastIndexOf("/tag/");
			if (at < 0) return;
			String tag = where.substring(at + 5).replaceFirst("^[vV]", "");
			if (tag.equals(seenTag)) return;
			if (newer(tag, Changelog.VERSION) > 0 && !(state == State.AVAILABLE && tag.equals(latest))) check();
			else seenTag = tag;
		});
	}

	private static HttpClient client() {
		return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
	}

	/** Asks GitHub for the newest release, in the background. */
	public static void check() {
		if (state == State.DOWNLOADING || state == State.READY) return;
		state = State.CHECKING;
		HttpRequest request = HttpRequest.newBuilder(URI.create(API)).timeout(Duration.ofSeconds(10))
				.header("Accept", "application/vnd.github+json").header("User-Agent", "Zenith/" + Changelog.VERSION).GET().build();
		client().sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, e) -> {
			if (e != null || response.statusCode() != 200) {
				String why = e != null ? e.getClass().getSimpleName() : "HTTP " + response.statusCode();
				// The API can be rate limited or blocked on some networks; the plain release page and download links usually still work.
				if (viaReleasePage()) return;
				state = State.UNAVAILABLE;
				error = why;
				if (announce) {
					announce = false;
					Minecraft.getInstance().execute(() -> say("§cCouldn't reach GitHub (" + error + ")."));
				}
				return;
			}
			try {
				JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
				String tag = release.get("tag_name").getAsString().replaceFirst("^[vV]", "");
				String jarUrl = "", digest = "", sumUrl = "";
				for (JsonElement el : release.getAsJsonArray("assets")) {
					JsonObject a = el.getAsJsonObject();
					String name = a.get("name").getAsString();
					if (name.endsWith(".jar") && !name.contains("-sources")) {
						jarUrl = a.get("browser_download_url").getAsString();
						if (a.has("digest") && !a.get("digest").isJsonNull()) digest = a.get("digest").getAsString().replaceFirst("^sha256:", "");
					} else if (name.endsWith(".jar.sha256")) {
						sumUrl = a.get("browser_download_url").getAsString();
					}
				}
				if (newer(tag, Changelog.VERSION) <= 0 || jarUrl.isEmpty()) {
					// Up to date, or a release whose jar isn't attached yet (looked at again soon).
					if (newer(tag, Changelog.VERSION) <= 0) seenTag = tag;
					state = State.UP_TO_DATE;
					if (announce) {
						announce = false;
						Minecraft.getInstance().execute(() -> say("§7You're on the newest version (v" + Changelog.VERSION + ")."));
					}
					return;
				}
				announce = false;
				seenTag = tag;
				boolean fresh = !tag.equals(latest);
				if (digest.isEmpty() && !sumUrl.isEmpty()) digest = fetchText(sumUrl).trim().split("\\s+")[0];
				latest = tag;
				url = jarUrl;
				sha256 = digest.toLowerCase(Locale.ROOT);
				state = State.AVAILABLE;
				Minecraft.getInstance().execute(() -> {
					if (fresh) {
						remindedThisSession = false;
						snoozedUntil = 0;
						Toasts.show("§dZenith v" + latest + " is out", 0xFF8B6CFF);
					}
					remind(true);
				});
			} catch (Exception ex) {
				if (viaReleasePage()) return;
				state = State.UNAVAILABLE;
				error = "couldn't read the release";
				Zenith.LOG.warn("Update check failed", ex);
			}
		});
	}

	/** The fallback check: reads the newest tag from the release page's redirect and builds the download links from it. */
	private static boolean viaReleasePage() {
		try {
			HttpClient noRedirects = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();
			HttpRequest request = HttpRequest.newBuilder(URI.create(LATEST_PAGE)).timeout(Duration.ofSeconds(10))
					.header("User-Agent", "Zenith/" + Changelog.VERSION).GET().build();
			HttpResponse<Void> r = noRedirects.send(request, HttpResponse.BodyHandlers.discarding());
			String where = r.headers().firstValue("location").orElse("");
			int at = where.lastIndexOf("/tag/");
			if (at < 0) return false;
			String tag = where.substring(at + 5).replaceFirst("^[vV]", "");
			if (newer(tag, Changelog.VERSION) <= 0) {
				seenTag = tag;
				state = State.UP_TO_DATE;
				if (announce) {
					announce = false;
					Minecraft.getInstance().execute(() -> say("§7You're on the newest version (v" + Changelog.VERSION + ")."));
				}
				return true;
			}
			String base = "https://github.com/" + REPO + "/releases/download/v" + tag + "/zenith-" + tag + ".jar";
			String digest = "";
			try {
				digest = fetchText(base + ".sha256").trim().split("\\s+")[0];
				if (digest.length() != 64) return false; // not a checksum, so the release isn't ready
			} catch (Exception ex) {
				return false;
			}
			announce = false;
			boolean fresh = !tag.equals(latest);
			seenTag = tag;
			latest = tag;
			url = base;
			sha256 = digest.toLowerCase(Locale.ROOT);
			state = State.AVAILABLE;
			Minecraft.getInstance().execute(() -> {
				if (fresh) {
					remindedThisSession = false;
					snoozedUntil = 0;
					Toasts.show("§dZenith v" + latest + " is out", 0xFF8B6CFF);
				}
				remind(true);
			});
			return true;
		} catch (Exception ex) {
			return false;
		}
	}

	private static String fetchText(String address) throws Exception {
		HttpRequest r = HttpRequest.newBuilder(URI.create(address)).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build();
		return client().send(r, HttpResponse.BodyHandlers.ofString()).body();
	}

	/** Compares versions like 1.4.0 and 1.10.2 number by number: above 0 when {@code a} is newer. */
	public static int newer(String a, String b) {
		String[] x = a.split("[.-]"), y = b.split("[.-]");
		for (int i = 0; i < Math.max(x.length, y.length); i++) {
			int p = i < x.length ? number(x[i]) : 0, q = i < y.length ? number(y[i]) : 0;
			if (p != q) return Integer.compare(p, q);
		}
		return 0;
	}

	private static int number(String s) {
		try {
			return Integer.parseInt(s.replaceAll("\\D", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	/**
	 * The chat message: "Zenith v1.6.1 is out [Update] [Changelog] [Later]". {@code first} is the first time for a
	 * version (or joining a server); after that it comes back as often as you've chosen, unless you clicked Later.
	 */
	private static void remind(boolean first) {
		Minecraft mc = Minecraft.getInstance();
		Config c = Config.get();
		if (state != State.AVAILABLE || mc.player == null || !c.updateNotice) return;
		if (c.updateAuto && !latest.equals(autoTried)) return; // about to download by itself
		long now = Util.getMillis();
		if (now < snoozedUntil) return;
		if (!first) {
			if (c.updateRemind == Config.UpdateRemind.NEVER || c.updateRemind == Config.UpdateRemind.SESSION) return;
			if (lastReminder >= 0 && now - lastReminder < 60_000) return;
		} else if (remindedThisSession && (c.updateRemind == Config.UpdateRemind.SESSION || c.updateRemind == Config.UpdateRemind.NEVER)) {
			return;
		}
		remindedThisSession = true;
		lastReminder = now;
		String page = "https://github.com/" + REPO + "/releases/tag/v" + latest;
		Component update = Component.literal("§a§l[Update]").withStyle(s -> s
				.withClickEvent(new ClickEvent.RunCommand("/z update"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Downloads v" + latest + " now.\n§7It installs when you close Minecraft."))));
		Component changelog = Component.literal("§b[Changelog]").withStyle(s -> s
				.withClickEvent(new ClickEvent.OpenUrl(URI.create(page)))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7What's new in v" + latest + ", on GitHub"))));
		Component later = Component.literal("§8[Later]").withStyle(s -> s
				.withClickEvent(new ClickEvent.RunCommand("/z update later"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7No reminders for 30 minutes"))));
		mc.player.sendSystemMessage(Component.literal("§5§lZenith §r§7v§f" + latest + " §7is out (you have v" + Changelog.VERSION + "). ")
				.append(update).append(Component.literal(" ")).append(changelog).append(Component.literal(" ")).append(later));
	}

	/** "Later": no reminders for half an hour. */
	public static void later() {
		snoozedUntil = Util.getMillis() + 30 * 60_000;
		say("§7Okay, I'll remind you in 30 minutes. §8/z update installs it any time.");
	}

	/** The version automatic installing has already started on. */
	private static String autoTried = "";

	/** The Update button: downloads the new jar, checks it, and sets it to install when the game closes. */
	public static void update() {
		Minecraft mc = Minecraft.getInstance();
		if (state == State.READY) {
			readyMessage();
			return;
		}
		if (state == State.FAILED && !url.isEmpty()) state = State.AVAILABLE; // try again
		if (state != State.AVAILABLE) {
			if (state == State.UP_TO_DATE || state == State.UNAVAILABLE) {
				// Look again rather than repeating the last answer; the result is said when it comes in.
				say("§7Checking for updates…");
				announce = true;
				check();
			} else say("§7Still checking, one moment…");
			return;
		}
		Optional<Path> current = ownJar();
		if (current.isEmpty()) {
			say("§cCan't update this copy of Zenith: it isn't running from a jar in the mods folder.");
			return;
		}
		state = State.DOWNLOADING;
		Toasts.show("§7Downloading Zenith v" + latest + "…", 0xFF8B6CFF);
		Path folder = updateFolder();
		Path target = folder.resolve("zenith-" + latest + ".jar");
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(2)).header("User-Agent", "Zenith").GET().build();
		client().sendAsync(request, HttpResponse.BodyHandlers.ofInputStream()).whenComplete((response, e) -> {
			try {
				if (e != null) throw e;
				if (response.statusCode() != 200) throw new IllegalStateException("HTTP " + response.statusCode());
				Files.createDirectories(folder);
				Path part = folder.resolve(target.getFileName() + ".part");
				try (InputStream in = response.body()) {
					Files.copy(in, part, StandardCopyOption.REPLACE_EXISTING);
				}
				if (!sha256.isEmpty() && !sha256.equals(hash(part))) {
					Files.deleteIfExists(part);
					throw new IllegalStateException("the download didn't match its checksum");
				}
				Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
				startSwapper(current.get(), target);
				state = State.READY;
				mc.execute(() -> {
					Toasts.show("§aZenith v" + latest + " ready", 0xFF4ADE80);
					readyMessage();
				});
			} catch (Throwable t) {
				state = State.FAILED;
				error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
				Zenith.LOG.warn("Update failed", t);
				mc.execute(() -> say("§cThe update failed: " + error + ". §7Try again with /z update."));
			}
		});
	}

	/** "Downloaded: [Restart now] [Close game]". The new version installs when the game closes either way. */
	private static void readyMessage() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Component restart = Component.literal("§a§l[Restart now]").withStyle(s -> s
				.withClickEvent(new ClickEvent.RunCommand("/z update restart"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Closes Minecraft safely, installs v" + latest + " and opens the game again."))));
		Component close = Component.literal("§e[Close game]").withStyle(s -> s
				.withClickEvent(new ClickEvent.RunCommand("/z update close"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Closes Minecraft safely and installs v" + latest + ".\n§7You open it yourself."))));
		mc.player.sendSystemMessage(Component.literal("§5[Zenith] §r§aDownloaded v" + latest + ". §7It installs when Minecraft closes. ")
				.append(restart).append(Component.literal(" ")).append(close));
	}

	/** The helper from the download, kept so a restart can tell it how to reopen the game. */
	private static Process helper;

	/** Closes the game safely so the helper installs the update, and opens the game again if it can. */
	public static void restart() {
		if (state != State.READY || helper == null || !helper.isAlive()) {
			say("§cNothing is ready to install. Use the Update button first.");
			return;
		}
		ProcessHandle.Info info = ProcessHandle.current().info();
		Optional<String> command = info.command();
		Optional<String[]> args = info.arguments();
		boolean can = command.isPresent() && args.isPresent() && args.get().length > 0;
		if (can) {
			try {
				var b64 = java.util.Base64.getEncoder();
				var out = new java.io.PrintWriter(new java.io.OutputStreamWriter(helper.getOutputStream(), java.nio.charset.StandardCharsets.UTF_8));
				out.println("RESTART");
				out.println(b64.encodeToString(System.getProperty("user.dir").getBytes(java.nio.charset.StandardCharsets.UTF_8)));
				out.println(b64.encodeToString(command.get().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
				for (String a : args.get()) out.println(b64.encodeToString(a.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
				out.flush();
				out.close();
			} catch (Exception e) {
				Zenith.LOG.warn("Couldn't pass the restart to the helper", e);
				can = false;
			}
		}
		if (!can) say("§7This launcher doesn't let Zenith reopen the game, so it will just close. Open it again to run v" + latest + ".");
		Minecraft mc = Minecraft.getInstance();
		mc.execute(mc::stop);
	}

	/** Closes the game safely so the update installs; you open it again yourself. */
	public static void close() {
		if (state != State.READY) {
			say("§cNothing is ready to install. Use the Update button first.");
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		mc.execute(mc::stop);
	}

	private static void say(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§5[Zenith] §r" + text));
	}

	private static String hash(Path file) throws Exception {
		MessageDigest md = MessageDigest.getInstance("SHA-256");
		try (InputStream in = Files.newInputStream(file)) {
			byte[] buf = new byte[65536];
			for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
		}
		return HexFormat.of().formatHex(md.digest());
	}

	/** Starts the helper from the new jar; it waits for this game to close, then swaps the jars. */
	private static void startSwapper(Path oldJar, Path newJar) throws Exception {
		String java = ProcessHandle.current().info().command()
				.orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString());
		List<String> cmd = new ArrayList<>(List.of(java, "-Xmx32m", "-cp", newJar.toString(), Swapper.class.getName(),
				String.valueOf(ProcessHandle.current().pid()), oldJar.toString(), newJar.toString(), oldJar.getParent().toString()));
		helper = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(updateFolder().resolve("helper.log").toFile()).start();
	}

	private static Path updateFolder() {
		return FabricLoader.getInstance().getGameDir().resolve("zenith-update");
	}

	/** The jar this copy of Zenith runs from, when it runs from one. */
	private static Optional<Path> ownJar() {
		return FabricLoader.getInstance().getModContainer(Zenith.ID).map(ModContainer::getOrigin)
				.filter(o -> o.getKind() == ModOrigin.Kind.PATH)
				.flatMap(o -> o.getPaths().stream().filter(p -> p.toString().endsWith(".jar")).findFirst());
	}

	/** Downloads from before this version was installed are no longer needed. */
	private static void cleanOldDownloads() {
		Path folder = updateFolder();
		if (!Files.isDirectory(folder)) return;
		try (var files = Files.list(folder)) {
			files.filter(p -> p.getFileName().toString().matches("zenith-.*\\.jar(\\.part)?")).forEach(p -> {
				String v = p.getFileName().toString().replaceAll("^zenith-|\\.jar(\\.part)?$", "");
				if (newer(v, Changelog.VERSION) <= 0 || p.toString().endsWith(".part")) {
					try {
						Files.deleteIfExists(p);
					} catch (Exception ignored) {
						// tried next time
					}
				}
			});
		} catch (Exception ignored) {
			// nothing to clean
		}
	}
}
