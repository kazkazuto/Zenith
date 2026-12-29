package dev.zenith.feature.clip;

import dev.zenith.Config;
import dev.zenith.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Util;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.nio.file.*;
import java.util.function.Consumer;

/** Getting FFmpeg, choosing the folder, and seeing what clips cost in space before turning them on. */
public final class ClipSetupScreen extends ClipPage {
	private final TextField own = new TextField(300);
	private boolean asking;
	private String wrong = "";

	private ClipSetupScreen(Screen back) {
		super("Clip setup", back, 470);
		own.set(Config.get().clipFfmpeg);
	}

	public static void open() {
		var mc = Minecraft.getInstance();
		if (!(mc.screen instanceof ClipSetupScreen)) mc.setScreen(new ClipSetupScreen(mc.screen));
	}

	@Override
	void draw(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		int right = x + w;
		int tx = x + button(g, x, y, "Done", false, null, this::onClose);
		Draw.text(g, font, "Zenith Clip That", tx + 3, y + 4, Theme.TEXT);
		int cw = font.width("My clips") + 12;
		button(g, right - cw, y, cw, "My clips", false, null, ClipGallery::open);
		y += 30;
		int top = y;
		g.enableScissor(px, y, px + pw, bottom);
		y -= scroll;
		w -= 6;

		y = section(g, "FFmpeg", x, y, w);
		if (Ffmpeg.FETCH.running()) {
			y = words(g, "Downloading. You can close this page.", x, y, w, Theme.TEXT) + 3;
			Draw.round(g, x, y, w - 60, 8, 4, 0x66000000);
			Draw.round(g, x, y, Math.max(8, Math.round((w - 60) * Ffmpeg.FETCH.progress())), 8, 4, FriendsScreen.accent(x, y));
			Draw.textRight(g, font, Math.round(Ffmpeg.FETCH.progress() * 100) + "%", x + w - 30, y, Theme.MUTED);
			y += 14;
			button(g, x, y, "Stop", false, null, Ffmpeg.FETCH::cancel);
			y += 22;
		} else if (Ffmpeg.ready()) {
			y = words(g, own.isEmpty() ? "Ready. FFmpeg 9.1 is a separate program that makes the videos." : "Ready, using your own copy.", x, y, w, Theme.TEXT) + 3;
			int bx = x;
			if (own.isEmpty()) bx += button(g, bx, y, "License", false, "FFmpeg is free software under the LGPL 3.0", () -> Util.getPlatform().openFile(Ffmpeg.folder().resolve("LICENSE.txt").toFile()));
			bx += button(g, bx, y, "Source", false, "ffmpeg.org, built by BtbN", () -> Util.getPlatform().openUri("https://github.com/BtbN/FFmpeg-Builds"));
			y += 22;
		} else {
			y = words(g, Ffmpeg.canDownload() ? "Clips are made by FFmpeg, a separate free program. Zenith doesn't include it. It downloads once for every Minecraft instance on this PC and takes about 180 MB on the drive."
					: "Clips are made by FFmpeg, a separate free program. Zenith can only download it on Windows. Install it yourself, then choose the program below.", x, y, w, Theme.TEXT) + 3;
			if (Ffmpeg.canDownload()) {
				y = words(g, "From github.com/BtbN/FFmpeg-Builds, version 9.1 under the LGPL 3.0. Zenith checks that it is exactly the file it was tested with.", x, y, w, Theme.MUTED) + 4;
				button(g, x, y, "Download FFmpeg, 83 MB", true, null, () -> Ffmpeg.download(() -> {
				}));
				y += 22;
			}
			if (!Ffmpeg.FETCH.error().isEmpty()) y = words(g, Ffmpeg.FETCH.error(), x, y, w, Theme.BAD) + 3;
		}
		Draw.text(g, font, "Or use your own copy", x, y + 1, Theme.MUTED);
		y += 13;
		int bw = font.width("Browse") + 12, uw = font.width("Use") + 12;
		box(g, own, Ffmpeg.WINDOWS ? "Path to ffmpeg.exe" : "Path to ffmpeg", x, y, w - bw - uw - 8);
		button(g, x + w - bw - uw - 4, y, bw, "Browse", false, null, () -> choose(false, p -> {
			own.set(p);
			entered();
		}));
		button(g, x + w - uw, y, uw, "Use", !own.text().equals(Config.get().clipFfmpeg), null, this::entered);
		y += 20;
		if (!wrong.isEmpty()) y = words(g, wrong, x, y, w, Theme.BAD) + 2;

		y = section(g, "Folder", x, y + 2, w);
		y = words(g, ClipThat.folder().toString(), x, y, w, Theme.TEXT) + 1;
		y = words(g, ClipThat.bytes(ClipStore.used()) + " of clips here, " + ClipThat.bytes(free()) + " free on the drive", x, y, w, Theme.MUTED) + 3;
		int bx = x + button(g, x, y, "Open", false, null, () -> {
			try {
				Files.createDirectories(ClipThat.folder());
			} catch (java.io.IOException ignored) {
			}
			Util.getPlatform().openFile(ClipThat.folder().toFile());
		});
		bx += button(g, bx, y, "Change", false, "Clips you already have stay where they are", () -> choose(true, p -> ClipThat.folder(Path.of(p))));
		if (!Config.get().clipFolder.isBlank()) button(g, bx, y, "Use the usual one", false, null, () -> ClipThat.folder((Path) null));
		y += 22;

		y = section(g, "Space with your settings", x, y + 2, w);
		for (String line : ClipThat.estimate()) y = words(g, line, x, y, w, Theme.TEXT) + 1;
		y = section(g, "Right now", x, y + 6, w);
		for (String line : ClipThat.now()) y = words(g, line, x, y, w, Theme.TEXT) + 1;
		if (ClipThat.soundTooOld()) y = words(g, "Recording only Minecraft's sound needs Windows 11. On this PC, choose All PC sound, which also records calls and music, or turn sound off.", x, y + 2, w, 0xFFFFD385);
		if (!Ffmpeg.WINDOWS) y = words(g, "Game sound and voice are only available on Windows.", x, y + 2, w, 0xFFFFD385);
		y = words(g, "Clips stay on this computer. Zenith never uploads them. They show everything on your screen, chat included.", x, y + 4, w, Theme.MUTED);
		g.disableScissor();
		int total = y + scroll - top + 4;
		limit = Math.max(0, total - (bottom - top));
		scroll = Math.clamp(scroll, 0, limit);
		dev.zenith.ui.Scrollbar.draw(g, right - 2, top, bottom - top, total, scroll, v -> scroll=v);
	}

	private long free, freeAt;

	private long free() {
		if (System.currentTimeMillis() > freeAt) {
			freeAt = System.currentTimeMillis() + 5000;
			ClipThat.work(() -> free = ClipStore.space(), w -> {
			});
		}
		return free;
	}

	/** The system's own picker, which waits on its own thread. */
	private void choose(boolean folder, Consumer<String> then) {
		if (asking) return;
		asking = true;
		Thread.ofPlatform().daemon().name("Zenith file picker").start(() -> {
			String picked = null;
			try {
				picked = folder ? TinyFileDialogs.tinyfd_selectFolderDialog("Folder for clips", ClipThat.folder().toString())
						: TinyFileDialogs.tinyfd_openFileDialog("FFmpeg", "", null, null, false);
			} catch (Throwable e) {
				dev.zenith.Zenith.LOG.warn("The file picker didn't open", e);
			}
			String chosen = picked;
			minecraft.execute(() -> {
				asking = false;
				if (chosen != null) then.accept(chosen);
			});
		});
	}

	@Override
	void entered() {
		typing = null;
		String path = own.text().strip().replace("\"", "");
		own.set(path);
		wrong = "";
		if (path.isEmpty()) {
			use("");
			return;
		}
		ClipThat.work(() -> {
			boolean ok = false;
			try {
				Path p = Path.of(path);
				if (Files.isRegularFile(p)) {
					Process run = new ProcessBuilder(path, "-version").redirectErrorStream(true).start();
					ok = new String(run.getInputStream().readNBytes(200), java.nio.charset.StandardCharsets.UTF_8).startsWith("ffmpeg version");
					run.destroy();
				}
			} catch (InvalidPathException | java.io.IOException ignored) {
			}
			boolean good = ok;
			minecraft.execute(() -> {
				if (good) use(path);
				else wrong = "That isn't a working FFmpeg program";
			});
			return null;
		}, w -> {
		});
	}

	private static void use(String path) {
		Config.get().clipFfmpeg = path;
		Config.save();
		Ffmpeg.own(path);
	}
}
