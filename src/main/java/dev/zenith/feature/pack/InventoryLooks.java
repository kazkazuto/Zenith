package dev.zenith.feature.pack;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Zenith;
import dev.zenith.cape.Capes;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The animated inventories there are. The list and the looks are on Zenith's server, so the mod stays small and new ones
 * show up without an update. A look downloads once, when it's picked, and is kept in the config folder.
 */
public final class InventoryLooks {
	/** One look in the list. */
	public record Look(String id, String name, String by, String file, long size, String sha256, byte[] picture) {
	}

	private static final class Download {
		volatile long done;
		volatile long failedAt;
	}

	private static final long MOST = 60_000_000, RETRY = 60_000;
	private static volatile String base = Capes.WORKER + "/files/";
	private static volatile List<Look> looks = List.of();
	/** The files already here, by look. */
	private static volatile Map<String, Path> here = Map.of();
	private static final Map<String, Download> DOWNLOADS = new ConcurrentHashMap<>();
	private static final Map<String, Identifier> PICTURES = new HashMap<>();
	private static volatile boolean read, listing, listed;
	private static volatile long listFailedAt;

	private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Zenith animated inventories");
		t.setDaemon(true);
		return t;
	});

	private InventoryLooks() {
	}

	private static Path folder() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("animated_inventories");
	}

	/** Reads what an earlier session left, once. */
	private static synchronized void open() {
		if (read) return;
		read = true;
		Path list = folder().resolve("inventories.json");
		if (Files.isRegularFile(list)) try {
			looks = parse(Files.readString(list));
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Couldn't read the saved list of animated inventories", e);
		}
		scan();
	}

	/** Looks at which files are here. Of an old and a new one of the same look, the list's counts. */
	private static synchronized void scan() {
		Map<String, Path> found = new HashMap<>();
		if (Files.isDirectory(folder())) try (var files = Files.newDirectoryStream(folder(), "*.zip")) {
			for (Path p : files) {
				String name = p.getFileName().toString();
				if (!name.matches("[a-z0-9_]+-[0-9a-f]{10}\\.zip")) continue;
				String id = name.substring(0, name.lastIndexOf('-'));
				Look look = find(id);
				if (look != null && look.file().equals(name)) found.put(id, p);
				else found.putIfAbsent(id, p);
			}
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't look through the animated inventories", e);
		}
		here = Map.copyOf(found);
	}

	private static List<Look> parse(String text) {
		List<Look> out = new ArrayList<>();
		for (JsonElement e : JsonParser.parseString(text).getAsJsonObject().getAsJsonArray("looks")) {
			JsonObject o = e.getAsJsonObject();
			Look l = new Look(o.get("id").getAsString(), o.get("name").getAsString(), o.get("by").getAsString(), o.get("file").getAsString(), o.get("size").getAsLong(),
					o.get("sha256").getAsString(), Base64.getDecoder().decode(o.get("picture").getAsString()));
			// The file's name ends in the start of its hash, and becomes a path here: nothing else will do.
			if (l.id().matches("[a-z0-9_]+") && l.sha256().matches("[0-9a-f]{64}") && l.file().equals(l.id() + "-" + l.sha256().substring(0, 10) + ".zip") && l.size() > 0 && l.size() <= MOST) out.add(l);
		}
		return List.copyOf(out);
	}

	// ------------------------------------------------------------------ the list

	public static List<Look> all() {
		open();
		return looks;
	}

	public static Look find(String id) {
		for (Look l : looks) if (l.id().equals(id)) return l;
		return null;
	}

	/** Gets the newest list, once a game; after a failure, again a minute later. */
	public static void refresh() {
		open();
		if (listed || listing || System.currentTimeMillis() - listFailedAt < RETRY) return;
		listing = true;
		THREAD.execute(() -> {
			try {
				byte[] data = fetch("inventories.json", 4_000_000, null);
				List<Look> now = parse(new String(data, StandardCharsets.UTF_8));
				if (now.isEmpty()) throw new IOException("the list is empty");
				save("inventories.json", data);
				looks = now;
				listed = true;
				scan();
			} catch (IOException | RuntimeException e) {
				Zenith.LOG.debug("Couldn't get the list of animated inventories", e);
				listFailedAt = System.currentTimeMillis();
			}
			listing = false;
		});
	}

	/** Whether the list couldn't be had and there's no saved one either. */
	public static boolean unreachable() {
		return looks.isEmpty() && !listing && listFailedAt != 0;
	}

	public static void retryList() {
		listFailedAt = 0;
		refresh();
	}

	// ------------------------------------------------------------------ the looks

	/** Where a look is on this computer, or null. */
	static Path file(String id) {
		open();
		return here.get(id);
	}

	public static boolean has(String id) {
		return file(id) != null;
	}

	/** How much of a look has arrived, 0 to 100, or -1 when it isn't downloading. */
	public static int progress(Look look) {
		Download d = DOWNLOADS.get(look.file());
		return d == null || d.failedAt != 0 ? -1 : (int) Math.min(100, d.done * 100 / look.size());
	}

	public static boolean failed(Look look) {
		Download d = DOWNLOADS.get(look.file());
		return d != null && d.failedAt != 0;
	}

	/** Downloads a look unless the newest one is here. After a failure it waits a minute, unless it's asked for by hand. */
	public static void get(String id, boolean asked) {
		open();
		Look look = find(id);
		if (look == null) return;
		Path now = here.get(id);
		if (now != null && now.getFileName().toString().equals(look.file())) return;
		Download old = DOWNLOADS.get(look.file());
		if (old != null && (old.failedAt == 0 || !asked && System.currentTimeMillis() - old.failedAt < RETRY)) return;
		Download d = new Download();
		DOWNLOADS.put(look.file(), d);
		THREAD.execute(() -> {
			try {
				byte[] data = fetch(look.file(), (int) look.size(), d);
				if (data.length != look.size() || !hash(data).equals(look.sha256())) throw new IOException("it didn't arrive whole");
				save(look.file(), data);
				scan();
				DOWNLOADS.remove(look.file());
			} catch (IOException | RuntimeException e) {
				Zenith.LOG.warn("Couldn't download the animated inventory {}: {}", look.name(), e.toString());
				d.failedAt = System.currentTimeMillis();
			}
		});
	}

	/** Whether a file is still what was downloaded. One that isn't is removed, to be downloaded again. */
	static boolean whole(Path file) {
		String name = file.getFileName().toString();
		try {
			if (hash(Files.readAllBytes(file)).startsWith(name.substring(name.lastIndexOf('-') + 1, name.length() - 4))) return true;
			Zenith.LOG.warn("The animated inventory {} is damaged, so it's downloaded again", name);
			Files.deleteIfExists(file);
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't read the animated inventory {}", name, e);
		}
		scan();
		return false;
	}

	/** Removes older versions of looks whose new one is here. Called before any is in use. */
	static void tidy() {
		open();
		if (Files.isDirectory(folder())) try (var files = Files.newDirectoryStream(folder(), "*.zip")) {
			for (Path p : files) {
				String name = p.getFileName().toString();
				Look look = name.indexOf('-') < 0 ? null : find(name.substring(0, name.lastIndexOf('-')));
				if (look != null && !look.file().equals(name) && Files.isRegularFile(folder().resolve(look.file()))) Files.deleteIfExists(p);
			}
		} catch (IOException e) {
			Zenith.LOG.debug("Couldn't tidy the animated inventories", e);
		}
	}

	private static byte[] fetch(String name, int most, Download progress) throws IOException {
		HttpURLConnection c = (HttpURLConnection) URI.create(base + name).toURL().openConnection();
		c.setConnectTimeout(8_000);
		c.setReadTimeout(20_000);
		c.setRequestProperty("User-Agent", "Zenith");
		try {
			if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
			var out = new java.io.ByteArrayOutputStream(progress == null ? 65_536 : most);
			try (InputStream in = c.getInputStream()) {
				byte[] part = new byte[65_536];
				for (int n; (n = in.read(part)) >= 0; ) {
					out.write(part, 0, n);
					if (out.size() > most) throw new IOException("it's bigger than it should be");
					if (progress != null) progress.done = out.size();
				}
			}
			return out.toByteArray();
		} finally {
			c.disconnect();
		}
	}

	/** Written beside it first, so a file that's here is always a whole one. */
	private static void save(String name, byte[] data) throws IOException {
		Files.createDirectories(folder());
		Path part = folder().resolve(name + ".part");
		try (OutputStream out = Files.newOutputStream(part)) {
			out.write(data);
		}
		Files.move(part, folder().resolve(name), StandardCopyOption.REPLACE_EXISTING);
	}

	private static String hash(byte[] data) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	// ------------------------------------------------------------------ pictures for the menu

	public static final int PICTURE_W = 220, PICTURE_H = 208;

	/** The small picture of a look, or null if it can't be read. */
	public static Identifier picture(Look look) {
		return PICTURES.computeIfAbsent(look.file(), k -> {
			Identifier id = Identifier.fromNamespaceAndPath("zenith", "inventorylook/" + k);
			try {
				BufferedImage from = ImageIO.read(new ByteArrayInputStream(look.picture()));
				if (from == null) throw new IOException("not a picture");
				NativeImage image = new NativeImage(PICTURE_W, PICTURE_H, false);
				for (int y = 0; y < PICTURE_H; y++) for (int x = 0; x < PICTURE_W; x++)
					image.setPixel(x, y, 0xFF000000 | from.getRGB(x * from.getWidth() / PICTURE_W, y * from.getHeight() / PICTURE_H));
				Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "Zenith animated inventory", image));
			} catch (IOException | RuntimeException e) {
				Zenith.LOG.warn("Couldn't read the picture of {}", look.name(), e);
			}
			return id;
		});
	}

	/** Tests: another server, and everything forgotten as if the game had just started. */
	public static synchronized void startOver(String server) {
		base = server;
		looks = List.of();
		here = Map.of();
		DOWNLOADS.clear();
		read = listing = listed = false;
		listFailedAt = 0;
	}
}
