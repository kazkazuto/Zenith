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
	private static boolean announced;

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
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> mc.execute(Updater::announce));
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
				state = State.UNAVAILABLE;
				error = e != null ? e.getClass().getSimpleName() : "HTTP " + response.statusCode();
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
				if (jarUrl.isEmpty() || newer(tag, Changelog.VERSION) <= 0) {
					state = State.UP_TO_DATE;
					return;
				}
				if (digest.isEmpty() && !sumUrl.isEmpty()) digest = fetchText(sumUrl).trim().split("\\s+")[0];
				latest = tag;
				url = jarUrl;
				sha256 = digest.toLowerCase(Locale.ROOT);
				state = State.AVAILABLE;
				Minecraft.getInstance().execute(Updater::announce);
			} catch (Exception ex) {
				state = State.UNAVAILABLE;
				error = "couldn't read the release";
				Zenith.LOG.warn("Update check failed", ex);
			}
		});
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

	/** The chat message with an Update button, once per game, when there's an update and you're in a world. */
	private static void announce() {
		Minecraft mc = Minecraft.getInstance();
		if (announced || state != State.AVAILABLE || mc.player == null || !Config.get().updateNotice) return;
		announced = true;
		Component button = Component.literal("§a§l[Update]").withStyle(s -> s
				.withClickEvent(new ClickEvent.RunCommand("/z update"))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Downloads v" + latest + " now.\n§7It installs when you close Minecraft."))));
		mc.player.sendSystemMessage(Component.literal("§5§lZenith §r§7v§f" + latest + " §7is out (you have v" + Changelog.VERSION + "). ")
				.append(button).append(Component.literal(" §8or /z update")));
	}

	/** The Update button: downloads the new jar, checks it, and sets it to install when the game closes. */
	public static void update() {
		Minecraft mc = Minecraft.getInstance();
		if (state == State.READY) {
			say("§7v" + latest + " is downloaded. §fClose Minecraft§7 and it installs; the next launch runs it.");
			return;
		}
		if (state == State.FAILED && !url.isEmpty()) state = State.AVAILABLE; // try again
		if (state != State.AVAILABLE) {
			say(state == State.UP_TO_DATE ? "§7You're on the newest version (v" + Changelog.VERSION + ")." : "§7No update to install right now.");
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
					say("§aDownloaded v" + latest + ". §7It installs when you close Minecraft; the next launch runs it.");
				});
			} catch (Throwable t) {
				state = State.FAILED;
				error = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
				Zenith.LOG.warn("Update failed", t);
				mc.execute(() -> say("§cThe update failed: " + error + ". §7Try again with /z update."));
			}
		});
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
		new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(updateFolder().resolve("helper.log").toFile()).start();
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
