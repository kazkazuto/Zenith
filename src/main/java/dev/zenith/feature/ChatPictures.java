package dev.zenith.feature;

import com.mojang.blaze3d.platform.NativeImage;
import dev.zenith.Zenith;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pictures in Zenith friends chats: shrinking and sending them, and fetching the ones to show. */
public final class ChatPictures {
	private static final Pattern MARK = Pattern.compile("^\\[picture:([0-9a-f]{32})]$");
	/** The server takes a little more than this. */
	private static final int MOST_BYTES = 900_000;
	private static final int[] WIDTHS = {1280, 960, 720, 540, 360};

	/** A picture to draw: width 0 while it loads, or for good when it's gone. */
	public static final class Picture {
		public Identifier id;
		public int width, height;
		public boolean gone;
	}

	private static final Map<String, Picture> LOADED = new HashMap<>();
	private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Zenith pictures");
		t.setDaemon(true);
		return t;
	});

	private ChatPictures() {
	}

	/** The picture a message stands for, or null for an ordinary message. */
	public static String idOf(String text) {
		Matcher m = MARK.matcher(text);
		return m.matches() ? m.group(1) : null;
	}

	/** Shrinks a PNG until it's small enough, and sends it. {@code done} hears "ok" or what went wrong, on the game thread. */
	public static void send(String to, File file, Consumer<String> done) {
		POOL.execute(() -> {
			byte[] png = shrink(file.toPath());
			if (png == null) report(done, "couldn't read that picture");
			else ZenithFriends.sendPicture(to, png, r -> report(done, r));
		});
	}

	/** The picture on the clipboard as a file of its own, or null when there isn't one. {@code done} hears on the game thread. */
	public static void fromClipboard(Consumer<File> done) {
		POOL.execute(() -> {
			File found = null;
			try {
				File temp = Files.createTempFile("zenith-clip", ".png").toFile();
				temp.deleteOnExit();
				if (Screenshots.clipboardTo(temp)) found = temp;
				else temp.delete();
			} catch (IOException e) {
				Zenith.LOG.debug("Couldn't read the clipboard", e);
			}
			File result = found;
			Minecraft.getInstance().execute(() -> done.accept(result));
		});
	}

	private static final Identifier PENDING = Identifier.fromNamespaceAndPath("zenith", "picture/pending");

	/** A picture about to be sent, to look at first. Loads in the background. */
	public static Picture preview(File file) {
		Picture p = new Picture();
		p.id = PENDING;
		POOL.execute(() -> {
			Minecraft mc = Minecraft.getInstance();
			try (InputStream in = Files.newInputStream(file.toPath())) {
				NativeImage image = NativeImage.read(in);
				mc.execute(() -> {
					mc.getTextureManager().register(PENDING, new DynamicTexture(() -> "zenith picture to send", image));
					p.width = image.getWidth();
					p.height = image.getHeight();
				});
			} catch (Exception e) {
				Zenith.LOG.debug("Couldn't show {}", file, e);
				mc.execute(() -> p.gone = true);
			}
		});
		return p;
	}

	private static void report(Consumer<String> done, String result) {
		Minecraft.getInstance().execute(() -> done.accept(result));
	}

	private static byte[] shrink(Path file) {
		Path temp = null;
		try (InputStream in = Files.newInputStream(file); NativeImage image = NativeImage.read(in)) {
			temp = Files.createTempFile("zenith-send", ".png");
			for (int most : WIDTHS) {
				int w = Math.min(most, image.getWidth()), h = Math.max(1, image.getHeight() * w / image.getWidth());
				try (NativeImage small = new NativeImage(w, h, false)) {
					image.resizeSubRectTo(0, 0, image.getWidth(), image.getHeight(), small);
					small.writeToFile(temp);
				}
				if (Files.size(temp) <= MOST_BYTES) return Files.readAllBytes(temp);
			}
			return null;
		} catch (Exception e) {
			Zenith.LOG.debug("Couldn't shrink {}", file, e);
			return null;
		} finally {
			if (temp != null) temp.toFile().delete();
		}
	}

	/** Where a fetched picture is kept, so it's asked for once. */
	public static File file(String id) {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("pictures").resolve(id + ".png").toFile();
	}

	/** Call on the game thread; loads in the background the first time. */
	public static Picture picture(String id) {
		return LOADED.computeIfAbsent(id, key -> {
			Picture p = new Picture();
			p.id = Identifier.fromNamespaceAndPath("zenith", "picture/" + key);
			POOL.execute(() -> load(key, p));
			return p;
		});
	}

	private static void load(String id, Picture p) {
		Minecraft mc = Minecraft.getInstance();
		try {
			Path file = file(id).toPath();
			if (!Files.exists(file)) {
				byte[] png = ZenithFriends.picture(id);
				if (png == null) {
					mc.execute(() -> p.gone = true);
					return;
				}
				Files.createDirectories(file.getParent());
				Files.write(file, png);
			}
			try (InputStream in = Files.newInputStream(file)) {
				NativeImage image = NativeImage.read(in);
				mc.execute(() -> {
					mc.getTextureManager().register(p.id, new DynamicTexture(() -> "zenith chat picture", image));
					p.width = image.getWidth();
					p.height = image.getHeight();
				});
			}
		} catch (Exception e) {
			Zenith.LOG.debug("Couldn't show picture {}", id, e);
			mc.execute(() -> p.gone = true);
		}
	}
}
