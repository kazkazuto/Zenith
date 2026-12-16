package dev.zenith.cape;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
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

	private static final ThemeVideo AKALI = new ThemeVideo("akali_hd", "akali", 2560, 1088, 24);
	/** Elysia: "Herrscher of Human: Ego" and "Hi♪ Love Elf❤". */
	private static final ThemeVideo ELYSIA_EGO = new ThemeVideo("elysia_ego_hd", "elysia_ego", 1920, 1080, 24);
	private static final ThemeVideo ELYSIA_ELF = new ThemeVideo("elysia_elf_hd", "elysia_elf", 1920, 1080, 24);
	/** Tests set this to draw the clip as it is at that moment; -1 plays it by the clock. */
	public static volatile long testTime = -1;
	/** How long the last frame took to decode and to upload, and how many have gone up: for checking it doesn't cost the game. */
	public static volatile long decodeNanos, uploadNanos, uploads;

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

	/** Whether the frame on screen is the one for {@link #testTime}. */
	public boolean caughtUp() {
		List<String> f = frames;
		return f != null && shown == frameAt(testTime, f.size());
	}

	private int frameAt(long time, int count) {
		return (int) (time * FPS / 1000 % count);
	}

	private final int W, H, FPS;
	private final String name, older;

	/** The frames' names in the zip; each is read as it's needed, so the clip isn't held in memory. */
	private volatile List<String> frames;
	private volatile ZipFile zip;
	private volatile boolean loading, failed;
	private volatile long lastUsed;
	/** The next frame's pixels, straight from the decoder. Whoever takes it out frees it. */
	private final AtomicReference<Frame> pending = new AtomicReference<>();
	private Thread worker;
	private DynamicTexture texture;
	private Identifier id;
	private volatile int shown = -1;

	private record Frame(int index, ByteBuffer pixels) {
		void free() {
			STBImage.stbi_image_free(pixels);
		}
	}

	private ThemeVideo(String name, String older, int w, int h, int fps) {
		this.name = name;
		this.older = older;
		this.W = w;
		this.H = h;
		this.FPS = fps;
	}

	/** Draws the current frame to cover the box. Returns false while there is nothing to show (not downloaded, still loading). */
	public boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		return draw(g, x, y, w, h, 0, color);
	}

	/** As {@link #draw(GuiGraphicsExtractor, int, int, int, int, int)}, with the corners rounded to radius {@code r}. */
	public boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
		lastUsed = Util.getMillis();
		if (frames == null) {
			if (!loading && !failed) load();
			return false;
		}
		ensureWorker();
		if (texture == null) {
			id = Identifier.fromNamespaceAndPath("zenith", "themevideo/" + name);
			// Smooth scaling: the game's default for a texture like this is nearest pixel, which looks blocky.
			texture = new DynamicTexture(() -> "Zenith theme video", W, H, true) {
				{
					sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
				}
			};
			Minecraft.getInstance().getTextureManager().register(id, texture);
		}
		Frame next = pending.getAndSet(null);
		if (next != null) {
			NativeImage image = texture.getPixels();
			if (image != null) {
				long from = System.nanoTime();
				MemoryUtil.memCopy(MemoryUtil.memAddress(next.pixels()), image.getPointer(), W * H * 4L);
				texture.upload();
				shown = next.index();
				uploadNanos = System.nanoTime() - from;
				uploads++;
			}
			next.free();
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
		int handed = -1;
		Frame ahead = null;
		long frameMs = 1000L / FPS;
		try {
			while (Util.getMillis() - lastUsed < 1500) {
				List<String> f = frames;
				if (f == null || f.isEmpty()) return;
				long now = testTime >= 0 ? testTime : Util.getMillis();
				int n = frameAt(now, f.size());
				try {
					if (n != handed) {
						Frame frame = ahead != null && ahead.index() == n ? ahead : decode(f, n);
						if (frame == ahead) ahead = null;
						Frame dropped = pending.getAndSet(frame);
						if (dropped != null) dropped.free();
						handed = n;
					}
					int after = (n + 1) % f.size();
					if (testTime < 0 && (ahead == null || ahead.index() != after)) {
						if (ahead != null) ahead.free();
						ahead = null;
						ahead = decode(f, after);
					}
				} catch (Throwable ignored) {
				}
				try {
					Thread.sleep(4);
				} catch (InterruptedException e) {
					return;
				}
			}
		} finally {
			if (ahead != null) ahead.free();
		}
	}

	private Frame decode(List<String> names, int index) throws IOException {
		long from = System.nanoTime();
		byte[] bytes;
		try (var in = zip.getInputStream(zip.getEntry(names.get(index)))) {
			bytes = in.readAllBytes();
		}
		ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			data.put(bytes).flip();
			IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), channels = stack.mallocInt(1);
			ByteBuffer pixels = STBImage.stbi_load_from_memory(data, w, h, channels, 4);
			if (pixels == null) throw new IOException("bad frame");
			if (w.get(0) != W || h.get(0) != H) {
				STBImage.stbi_image_free(pixels);
				throw new IOException("frame is " + w.get(0) + "x" + h.get(0));
			}
			decodeNanos = System.nanoTime() - from;
			return new Frame(index, pixels);
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	private void load() {
		loading = true;
		Thread t = new Thread(() -> {
			try {
				Path dir = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("themes");
				Files.createDirectories(dir);
				Path local = dir.resolve(name + ".zip");
				if (!Files.isRegularFile(local)) {
					Path tmp = dir.resolve(name + ".part");
					HttpResponse<Path> r = HTTP.send(HttpRequest.newBuilder(URI.create(base + name + ".zip")).timeout(Duration.ofMinutes(10)).header("User-Agent", "Zenith").GET().build(),
							HttpResponse.BodyHandlers.ofFile(tmp));
					if (r.statusCode() != 200) {
						Files.deleteIfExists(tmp);
						throw new IllegalStateException("HTTP " + r.statusCode());
					}
					Files.move(tmp, local, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				}
				ZipFile z = new ZipFile(local.toFile());
				List<String> names = new ArrayList<>(z.stream().filter(e -> !e.isDirectory() && e.getName().toLowerCase().endsWith(".jpg")).map(ZipEntry::getName).sorted().toList());
				if (names.isEmpty()) {
					z.close();
					Files.delete(local);
					throw new IllegalStateException("no frames");
				}
				zip = z;
				frames = names;
				// The small clips earlier versions downloaded aren't used any more.
				for (String old : new String[]{older + ".zip", older + "-r1.zip", older + "-r2.zip"}) Files.deleteIfExists(dir.resolve(old));
			} catch (Throwable e) {
				failed = true;
				dev.zenith.Zenith.LOG.warn("Couldn't load the {} clip", name, e);
			} finally {
				loading = false;
			}
		}, "Zenith theme download");
		t.setDaemon(true);
		t.start();
	}
}
