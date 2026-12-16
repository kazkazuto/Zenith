package dev.zenith.cape;

import dev.zenith.Config;
import dev.zenith.Zenith;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The Lunar cloaks. The jar only holds the list; a cloak's picture is downloaded from Lunar the first time someone
 * wears it (you, someone near you, or a card in the menu), checked, and kept up to a size limit.
 */
public final class LunarCapes {
	private static final String PREFIX = "lc_";
	private static final String CDN = "https://textures.lunarclientcdn.com/file/";
	/** A cape is small on screen: wider pictures are shrunk, which keeps animated ones light in memory. */
	private static final int MAX_WIDTH = 160;
	/** How much decoded animation is held before the longest unused is let go. */
	private static final long MEMORY_LIMIT = 96L << 20;
	private static final long MAX_DOWNLOAD = 16L << 20;

	/** One cloak in the list. {@code frameW} is 0 for a still picture. */
	public record Cloak(String id, String name, String category, boolean animated, String sha, int frameW, int frameH, int frameTicks) {
	}

	private static final Map<String, Cloak> ALL = new LinkedHashMap<>();
	private static List<Cloak> byName = List.of();
	private static List<String> categories = List.of();

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
	private static final ExecutorService WORKERS = Executors.newFixedThreadPool(2, r -> {
		Thread t = new Thread(r, "Zenith Lunar cloaks");
		t.setDaemon(true);
		return t;
	});
	/** Guarded by itself; in the order last used. */
	private static final LinkedHashMap<String, Frames> LOADED = new LinkedHashMap<>(32, 0.75f, true);
	private static final Map<String, Long> WAITING = new ConcurrentHashMap<>();
	private static volatile long cachedBytes = -1;

	private LunarCapes() {
	}

	// ------------------------------------------------------------------ the list

	public static synchronized void init() {
		if (!ALL.isEmpty()) return;
		try (InputStream in = LunarCapes.class.getResourceAsStream("/assets/zenith/lunar_capes.txt")) {
			if (in == null) return;
			for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
				String[] p = line.split("\t");
				if (p.length < 7) continue;
				int w = Integer.parseInt(p[2]);
				Cloak c = new Cloak(PREFIX + p[0], p[6], title(p[5]), w > 0, p[1], w, Integer.parseInt(p[3]), Integer.parseInt(p[4]));
				ALL.put(c.id(), c);
			}
		} catch (Exception e) {
			Zenith.LOG.warn("Couldn't read the Lunar cloak list", e);
		}
		byName = ALL.values().stream().sorted(Comparator.comparing(c -> c.name().toLowerCase())).toList();
		Map<String, Integer> counts = new java.util.HashMap<>();
		for (Cloak c : byName) counts.merge(c.category(), 1, Integer::sum);
		categories = counts.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).map(Map.Entry::getKey).toList();
		// Asked for: nothing left behind. Done again here in case the game didn't close cleanly last time.
		if (Config.get().lunarCapeDeleteOnClose) clear();
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (Config.get().lunarCapeDeleteOnClose) clear();
		});
	}

	private static String title(String tag) {
		if (tag.isEmpty()) return "Other";
		if (tag.equals("8_BIT")) return "8-bit";
		String s = tag.replace('_', ' ').toLowerCase();
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	public static boolean is(String id) {
		return id != null && id.startsWith(PREFIX);
	}

	public static Cloak find(String id) {
		return ALL.get(id);
	}

	/** Biggest first. */
	public static List<String> categories() {
		return categories;
	}

	/** The cloaks matching a search, a category (null for all) and, if asked, only the moving ones. By name. */
	public static List<Cloak> matching(String search, String category, boolean animatedOnly, boolean logoOnly) {
		List<Cloak> all = matching(search, category, animatedOnly);
		return logoOnly ? all.stream().filter(c -> c.name().toLowerCase().contains("lunar")).toList() : all;
	}

	public static List<Cloak> matching(String search, String category, boolean animatedOnly) {
		String q = search == null ? "" : search.trim().toLowerCase();
		List<Cloak> out = new ArrayList<>();
		for (Cloak c : byName) {
			if (category != null && !category.equals(c.category())) continue;
			if (animatedOnly && !c.animated()) continue;
			if (!q.isEmpty() && !c.name().toLowerCase().contains(q) && !c.id().contains(q.replace(" ", ""))) continue;
			out.add(c);
		}
		return out;
	}

	// ------------------------------------------------------------------ pictures

	private static final class Frames implements CapeSource {
		final int w, h, ms;
		final int[][] frames;
		volatile long used = System.currentTimeMillis();

		Frames(int w, int h, int ms, int[][] frames) {
			this.w = w;
			this.h = h;
			this.ms = ms;
			this.frames = frames;
		}

		public int frames() {
			return frames.length;
		}

		public int durationMs(int frame) {
			return ms;
		}

		public int frameAt(long clock) {
			return frames.length <= 1 ? 0 : (int) (clock / ms % frames.length);
		}

		public int[] frame(boolean longShape, int frame) {
			return frames[frame];
		}

		public int width() {
			return w;
		}

		public int heightOf(boolean longShape) {
			return h;
		}

		long bytes() {
			return (long) w * h * 4 * frames.length;
		}
	}

	/** The pictures of a cloak, or null while they're still on their way (or if they can't be had). */
	static CapeSource source(String id) {
		Frames f;
		synchronized (LOADED) {
			f = LOADED.get(id);
		}
		if (f != null) {
			f.used = System.currentTimeMillis();
			return f;
		}
		Cloak c = ALL.get(id);
		if (c == null) return null;
		Long retryAt = WAITING.get(id);
		if (retryAt != null && System.currentTimeMillis() < retryAt) return null;
		WAITING.put(id, Long.MAX_VALUE);
		WORKERS.execute(() -> load(c));
		return null;
	}

	private static void load(Cloak c) {
		try {
			Frames f = read(c, Webp.decode(file(c)));
			synchronized (LOADED) {
				LOADED.put(c.id(), f);
				long total = 0;
				for (Frames x : LOADED.values()) total += x.bytes();
				long now = System.currentTimeMillis();
				for (var it = LOADED.values().iterator(); total > MEMORY_LIMIT && it.hasNext(); ) {
					Frames x = it.next();
					// Anything drawn in the last few seconds stays, or it would only load again.
					if (now - x.used < 3000) continue;
					total -= x.bytes();
					it.remove();
				}
			}
			WAITING.remove(c.id());
		} catch (Exception e) {
			Zenith.LOG.debug("Couldn't load Lunar cloak {}", c.id(), e);
			// Try again later rather than never.
			WAITING.put(c.id(), System.currentTimeMillis() + 60_000);
		}
	}

	/** Cuts the back of the cloak out of every frame. A frame is a 22 by 17 sheet, and its back is 10 by 16 at (1, 1). */
	private static Frames read(Cloak c, Webp.Image img) throws IOException {
		int frameW = c.animated() ? c.frameW() : img.width(), frameH = c.animated() ? c.frameH() : img.height();
		if (frameW < 22 || frameH < 17 || frameW > img.width() || frameH > img.height()) throw new IOException("Odd picture size");
		int x0 = Math.round(frameW / 22f), y0 = Math.round(frameH / 17f);
		int cw = Math.round(frameW * 10 / 22f), ch = Math.round(frameH * 16 / 17f);
		int shrink = Math.max(1, (cw + MAX_WIDTH - 1) / MAX_WIDTH);
		int w = cw / shrink, h = ch / shrink;
		int[][] frames = new int[img.height() / frameH][w * h];
		for (int f = 0; f < frames.length; f++) {
			for (int y = 0; y < h; y++) {
				for (int x = 0; x < w; x++) {
					int a = 0, r = 0, g = 0, b = 0;
					for (int dy = 0; dy < shrink; dy++) {
						int row = (f * frameH + y0 + y * shrink + dy) * img.width() + x0 + x * shrink;
						for (int dx = 0; dx < shrink; dx++) {
							int p = img.argb()[row + dx];
							int al = p >>> 24;
							a += al;
							r += ((p >> 16) & 0xFF) * al;
							g += ((p >> 8) & 0xFF) * al;
							b += (p & 0xFF) * al;
						}
					}
					if (a > 0) frames[f][y * w + x] = a / (shrink * shrink) << 24 | (b / a) << 16 | (g / a) << 8 | (r / a);
				}
			}
		}
		return new Frames(w, h, Math.max(1, c.frameTicks()) * 50, frames);
	}

	// ------------------------------------------------------------------ the files kept on disk

	private static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("lunarcapes");
	}

	private static byte[] file(Cloak c) throws Exception {
		Path path = dir().resolve(c.sha() + ".webp");
		if (Files.isRegularFile(path)) {
			byte[] kept = Files.readAllBytes(path);
			if (sha1(kept).equals(c.sha())) {
				Files.setLastModifiedTime(path, FileTime.fromMillis(System.currentTimeMillis()));
				return kept;
			}
		}
		HttpResponse<InputStream> r = HTTP.send(HttpRequest.newBuilder(URI.create(CDN + c.sha())).timeout(Duration.ofSeconds(30)).header("User-Agent", "Zenith").GET().build(),
				HttpResponse.BodyHandlers.ofInputStream());
		byte[] data;
		try (InputStream in = r.body()) {
			if (r.statusCode() != 200) throw new IOException("HTTP " + r.statusCode());
			data = in.readNBytes((int) MAX_DOWNLOAD);
		}
		if (!sha1(data).equals(c.sha())) throw new IOException("Download didn't match its checksum");
		synchronized (LunarCapes.class) {
			Files.createDirectories(dir());
			Path part = dir().resolve(c.sha() + ".part");
			Files.write(part, data);
			Files.move(part, path, StandardCopyOption.REPLACE_EXISTING);
			trim();
		}
		return data;
	}

	/** Over the limit, the ones not used for longest go. Your own stays. */
	public static synchronized void trim() {
		Cloak mine = ALL.get(Config.get().capeId);
		String keep = mine == null ? "" : mine.sha() + ".webp";
		record Kept(Path path, long size, long used) {
		}
		List<Kept> files = new ArrayList<>();
		long total = 0;
		try (var list = Files.newDirectoryStream(dir())) {
			for (Path p : list) {
				Kept k = new Kept(p, Files.size(p), Files.getLastModifiedTime(p).toMillis());
				files.add(k);
				total += k.size;
			}
		} catch (IOException e) {
			return;
		}
		long limit = (long) Config.get().lunarCapeCacheMb << 20;
		files.sort(Comparator.comparingLong(Kept::used));
		for (Kept k : files) {
			if (total <= limit) break;
			if (k.path.getFileName().toString().equals(keep)) continue;
			try {
				Files.delete(k.path);
				total -= k.size;
			} catch (IOException ignored) {
			}
		}
		cachedBytes = total;
	}

	/** How much disk the kept cloaks take. */
	public static long cacheBytes() {
		if (cachedBytes < 0) {
			long total = 0;
			try (var list = Files.newDirectoryStream(dir())) {
				for (Path p : list) total += Files.size(p);
			} catch (IOException ignored) {
			}
			cachedBytes = total;
		}
		return cachedBytes;
	}

	/** Deletes every kept cloak. They download again when next seen. */
	public static synchronized void clear() {
		try (var list = Files.newDirectoryStream(dir())) {
			for (Path p : list) Files.deleteIfExists(p);
		} catch (IOException ignored) {
		}
		cachedBytes = -1;
		synchronized (LOADED) {
			LOADED.clear();
		}
		WAITING.clear();
	}

	private static String sha1(byte[] data) throws Exception {
		return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
	}
}
