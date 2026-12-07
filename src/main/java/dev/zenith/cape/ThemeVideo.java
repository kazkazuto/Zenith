package dev.zenith.cape;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.system.MemoryUtil;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * An animated menu background that is downloaded (not bundled): a zip of numbered JPEG frames. It is fetched once into
 * the config folder, decoded on its own thread and uploaded to one texture, so the menu never waits on it.
 */
public final class ThemeVideo {
	private static String base = "https://raw.githubusercontent.com/kazkazuto/zenith-data/main/themes/";

	/** Tests point this at another branch of zenith-data. */
	public static void useBase(String url) {
		base = url;
	}
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();

	private static final ThemeVideo AKALI = new ThemeVideo("akali.zip", 1280, 692, 12, 2);
	/** Elysia: "Herrscher of Human: Ego" and "Hi♪ Love Elf❤". */
	private static final ThemeVideo ELYSIA_EGO = new ThemeVideo("elysia_ego.zip", 854, 480, 20, 1);
	private static final ThemeVideo ELYSIA_ELF = new ThemeVideo("elysia_elf.zip", 854, 480, 20, 1);

	public static ThemeVideo akali() {
		return AKALI;
	}

	public static ThemeVideo elysia(int variant) {
		return variant == 1 ? ELYSIA_ELF : ELYSIA_EGO;
	}

	/** Whether it's been downloaded and read, so the menu can say "downloading" until then. */
	public boolean ready() {
		return frames != null;
	}

	public boolean failed() {
		return failed;
	}

	private final int W, H, FPS, revision;

	private final String file;
	private volatile List<byte[]> frames;
	private volatile boolean loading, failed;
	private volatile long lastUsed;
	private volatile int[] pending;
	private volatile int pendingFrame = -1;
	private Thread worker;
	private DynamicTexture texture;
	private Identifier id;
	private int shown = -1;

	private ThemeVideo(String file, int w, int h, int fps, int revision) {
		this.file = file;
		this.W = w;
		this.H = h;
		this.FPS = fps;
		this.revision = revision;
	}

	/** Draws the current frame to cover the box. Returns false while there is nothing to show (not downloaded, still loading). */
	public boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		return draw(g, x, y, w, h, 0, color);
	}

	/** As {@link #draw(GuiGraphicsExtractor, int, int, int, int, int)}, with the corners rounded to radius {@code r}. */
	public boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
		lastUsed = Util.getMillis();
		List<byte[]> f = frames;
		if (f == null) {
			if (!loading && !failed) load();
			return false;
		}
		ensureWorker();
		if (texture == null) {
			id = Identifier.fromNamespaceAndPath("zenith", "themevideo/" + file.replace('.', '_'));
			texture = new DynamicTexture(() -> "Zenith theme video", W, H, true);
			Minecraft.getInstance().getTextureManager().register(id, texture);
		}
		int[] px = pending;
		int pf = pendingFrame;
		if (px != null && pf != shown) {
			NativeImage image = texture.getPixels();
			if (image != null) {
				MemoryUtil.memIntBuffer(image.getPointer(), W * H).put(px, 0, W * H);
				texture.upload();
				shown = pf;
			}
		}
		if (shown < 0) return false;
		// Cover-fit: the biggest centred part of the picture with the box's shape.
		float boxAspect = w / (float) h, picAspect = W / (float) H;
		int rw = W, rh = H;
		if (boxAspect > picAspect) rh = Math.round(W / boxAspect); else rw = Math.round(H * boxAspect);
		int u = (W - rw) / 2, v = (H - rh) / 2;
		if (r <= 0) {
			g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, (float) u, (float) v, w, h, rw, rh, W, H, color);
			return true;
		}
		// Rounded corners: the middle in one piece, the rows near the top and bottom narrowed one by one.
		float sx = rw / (float) w, sy = rh / (float) h;
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y + r, (float) u, v + r * sy, w, h - 2 * r, rw, Math.max(1, Math.round((h - 2 * r) * sy)), W, H, color);
		for (int dy = 0; dy < r; dy++) {
			double dyc = r - dy - 0.5;
			int inset = (int) Math.round(r - Math.sqrt(Math.max(0, (double) r * r - dyc * dyc)));
			int rowW = w - 2 * inset;
			if (rowW <= 0) continue;
			int uw = Math.max(1, Math.round(rowW * sx));
			int vh = Math.max(1, Math.round(sy));
			g.blit(RenderPipelines.GUI_TEXTURED, id, x + inset, y + dy, u + inset * sx, v + dy * sy, rowW, 1, uw, vh, W, H, color);
			g.blit(RenderPipelines.GUI_TEXTURED, id, x + inset, y + h - 1 - dy, u + inset * sx, v + (h - 1 - dy) * sy, rowW, 1, uw, vh, W, H, color);
		}
		return true;
	}

	private void ensureWorker() {
		if (worker != null && worker.isAlive()) return;
		worker = new Thread(this::run, "Zenith theme video");
		worker.setDaemon(true);
		worker.start();
	}

	/**
	 * Plays on its own thread: each frame is decoded before its time comes (the next one is always ready), so a frame
	 * never shows late and the clip never stutters.
	 */
	private void run() {
		int shownIdx = -1, aheadIdx = -1;
		int[] ahead = null;
		long frameMs = 1000L / FPS;
		while (Util.getMillis() - lastUsed < 1500) {
			List<byte[]> f = frames;
			if (f == null || f.isEmpty()) return;
			long now = Util.getMillis();
			int n = (int) ((now / frameMs) % f.size());
			try {
				if (n != shownIdx) {
					pending = ahead != null && aheadIdx == n ? ahead : ZipSource.decode(f.get(n), W, H);
					pendingFrame = n;
					shownIdx = n;
					ahead = null;
				}
				int next = (n + 1) % f.size();
				if (ahead == null || aheadIdx != next) {
					ahead = ZipSource.decode(f.get(next), W, H);
					aheadIdx = next;
				}
			} catch (Throwable ignored) {
			}
			long wait = frameMs - (Util.getMillis() % frameMs);
			try {
				Thread.sleep(Math.max(1, Math.min(wait, 15)));
			} catch (InterruptedException e) {
				return;
			}
		}
	}

	private void load() {
		loading = true;
		Thread t = new Thread(() -> {
			try {
				Path dir = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("themes");
				Files.createDirectories(dir);
				// A revision in the cached name, so a corrected file on the server replaces an older copy already downloaded.
				Path local = dir.resolve(file.replace(".zip", "-r" + revision + ".zip"));
				Files.deleteIfExists(dir.resolve(file));
				if (!Files.isRegularFile(local)) {
					HttpResponse<byte[]> r = HTTP.send(HttpRequest.newBuilder(URI.create(base + file)).timeout(Duration.ofSeconds(120)).header("User-Agent", "Zenith").GET().build(),
							HttpResponse.BodyHandlers.ofByteArray());
					if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
					Path tmp = dir.resolve(file + ".part");
					Files.write(tmp, r.body());
					Files.move(tmp, local, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				}
				List<String> names = new ArrayList<>();
				try (ZipFile z = new ZipFile(local.toFile())) {
					z.stream().filter(e -> !e.isDirectory() && e.getName().toLowerCase().endsWith(".jpg")).map(ZipEntry::getName).sorted().forEach(names::add);
					List<byte[]> out = new ArrayList<>();
					for (String n : names) try (var in = z.getInputStream(z.getEntry(n))) {
						out.add(in.readAllBytes());
					}
					if (out.isEmpty()) throw new IllegalStateException("no frames");
					frames = out;
				}
			} catch (Throwable e) {
				failed = true;
			} finally {
				loading = false;
			}
		}, "Zenith theme download");
		t.setDaemon(true);
		t.start();
	}
}
