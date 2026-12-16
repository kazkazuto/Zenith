package dev.zenith.feature.fun;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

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
import java.util.zip.ZipFile;

/**
 * A full-screen overlay animation, downloaded once: a zip of frames, each a colour JPEG (premultiplied on black) and
 * an alpha JPEG. Plays once from the start; decoded on its own thread so the game doesn't stutter.
 */
public final class FxVideo {
	private static volatile String base = "https://raw.githubusercontent.com/kazkazuto/zenith-data/main/fx/";
	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();

	private final String file;
	private final int w, h, fps;
	private volatile List<byte[]> color, alpha;
	private volatile boolean loading, failed;
	private volatile int[] pending;
	private volatile int pendingFrame = -1, wanted = -1;
	private Thread worker;
	private DynamicTexture texture;
	private Identifier id;
	private int shown = -1;

	FxVideo(String file, int w, int h, int fps) {
		this.file = file;
		this.w = w;
		this.h = h;
		this.fps = fps;
	}

	/** For testing new overlays before they go live. */
	public static void useBase(String b) {
		base = b.endsWith("/") ? b : b + "/";
	}

	public boolean ready() {
		if (color == null && !loading && !failed) load();
		return color != null;
	}

	public int frames() {
		return color == null ? 0 : color.size();
	}

	public long lengthMs() {
		return frames() * 1000L / fps;
	}

	/** Draws the frame {@code ms} into the animation over the whole screen; {@code sync} decodes it here and now. */
	public void draw(GuiGraphicsExtractor g, long ms, int alphaTint, boolean sync) {
		List<byte[]> c = color;
		if (c == null) return;
		int n = (int) Math.min(c.size() - 1, Math.max(0, ms * fps / 1000));
		if (texture == null) {
			id = Identifier.fromNamespaceAndPath("zenith", "fx/" + file.replace('.', '_'));
			texture = new DynamicTexture(() -> "Zenith overlay", w, h, true);
			Minecraft.getInstance().getTextureManager().register(id, texture);
		}
		if (sync) {
			if (n != shown) upload(decode(n), n);
		} else {
			wanted = n;
			ensureWorker();
			int[] px = pending;
			if (px != null && pendingFrame != shown) upload(px, pendingFrame);
		}
		if (shown < 0) return;
		int sw = g.guiWidth(), sh = g.guiHeight();
		// Cover the screen, keeping the picture's shape.
		float s = Math.max(sw / (float) w, sh / (float) h);
		int dw = Math.round(w * s), dh = Math.round(h * s);
		g.blit(RenderPipelines.GUI_TEXTURED, id, (sw - dw) / 2, (sh - dh) / 2, 0f, 0f, dw, dh, w, h, w, h, alphaTint << 24 | 0xFFFFFF);
	}

	private void upload(int[] px, int frame) {
		NativeImage image = texture.getPixels();
		if (image == null || px == null) return;
		MemoryUtil.memIntBuffer(image.getPointer(), w * h).put(px, 0, w * h);
		texture.upload();
		shown = frame;
	}

	public void reset() {
		shown = -1;
		pending = null;
		pendingFrame = -1;
		wanted = -1;
	}

	private void ensureWorker() {
		if (worker != null && worker.isAlive()) return;
		worker = new Thread(() -> {
			int last = -1;
			while (true) {
				int n = wanted;
				if (n >= 0 && n != last) {
					try {
						pending = decode(n);
						pendingFrame = n;
					} catch (Throwable ignored) {
					}
					last = n;
				}
				try {
					Thread.sleep(5);
				} catch (InterruptedException e) {
					return;
				}
			}
		}, "Zenith overlay");
		worker.setDaemon(true);
		worker.start();
	}

	/** One frame as ABGR pixels: the colour un-premultiplied by its alpha. */
	private int[] decode(int n) {
		int[] c = rgba(color.get(n)), a = rgba(alpha.get(n));
		int[] out = new int[w * h];
		if (c == null || a == null) return out;
		for (int i = 0; i < out.length; i++) {
			int al = a[i] & 0xFF;
			if (al < 3) continue;
			int p = c[i];
			int r = Math.min(255, (p & 0xFF) * 255 / al), gg = Math.min(255, (p >> 8 & 0xFF) * 255 / al), b = Math.min(255, (p >> 16 & 0xFF) * 255 / al);
			out[i] = al << 24 | b << 16 | gg << 8 | r;
		}
		return out;
	}

	private int[] rgba(byte[] bytes) {
		ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
		try (MemoryStack stack = MemoryStack.stackPush()) {
			data.put(bytes).flip();
			IntBuffer bw = stack.mallocInt(1), bh = stack.mallocInt(1), bc = stack.mallocInt(1);
			ByteBuffer img = STBImage.stbi_load_from_memory(data, bw, bh, bc, 4);
			if (img == null) return null;
			try {
				if (bw.get(0) != w || bh.get(0) != h) return null;
				int[] out = new int[w * h];
				img.order(java.nio.ByteOrder.nativeOrder()).asIntBuffer().get(out);
				return out;
			} finally {
				STBImage.stbi_image_free(img);
			}
		} finally {
			MemoryUtil.memFree(data);
		}
	}

	private void load() {
		loading = true;
		Thread t = new Thread(() -> {
			try {
				Path dir = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("fx");
				Files.createDirectories(dir);
				Path local = dir.resolve(file);
				if (!Files.isRegularFile(local)) {
					HttpResponse<byte[]> r = HTTP.send(HttpRequest.newBuilder(URI.create(base + file)).timeout(Duration.ofSeconds(180)).header("User-Agent", "Zenith").GET().build(),
							HttpResponse.BodyHandlers.ofByteArray());
					if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
					Path tmp = dir.resolve(file + ".part");
					Files.write(tmp, r.body());
					Files.move(tmp, local, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
				}
				try (ZipFile z = new ZipFile(local.toFile())) {
					List<String> cs = new ArrayList<>(), as = new ArrayList<>();
					z.stream().map(java.util.zip.ZipEntry::getName).sorted().forEach(n -> {
						if (n.startsWith("c") && n.endsWith(".jpg")) cs.add(n);
						else if (n.startsWith("a") && n.endsWith(".jpg")) as.add(n);
					});
					if (cs.isEmpty() || cs.size() != as.size()) throw new IllegalStateException("bad overlay");
					List<byte[]> c = new ArrayList<>(), a = new ArrayList<>();
					for (int i = 0; i < cs.size(); i++) {
						try (var in = z.getInputStream(z.getEntry(cs.get(i)))) { c.add(in.readAllBytes()); }
						try (var in = z.getInputStream(z.getEntry(as.get(i)))) { a.add(in.readAllBytes()); }
					}
					alpha = a;
					color = c;
				}
			} catch (Throwable e) {
				failed = true;
				dev.zenith.Zenith.LOG.debug("Overlay {} unavailable", file, e);
			} finally {
				loading = false;
			}
		}, "Zenith overlay download");
		t.setDaemon(true);
		t.start();
	}
}
