package dev.zenith.feature;

import dev.zenith.Zenith;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.ActionSetting;
import dev.zenith.ui.ScreenshotGallery;
import dev.zenith.ui.ScreenshotPreview;
import dev.zenith.ui.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Puts each screenshot you take on the clipboard, ready to paste. The gallery of them all is {@link ScreenshotGallery}.
 *
 * The game runs without Java's desktop classes, so the computer's own tool does the copying: PowerShell on Windows,
 * osascript on a Mac, wl-copy or xclip on Linux.
 */
public final class Screenshots extends Feature {
	private static Screenshots instance;

	public enum Corner { BOTTOM_RIGHT, BOTTOM_LEFT, TOP_RIGHT, TOP_LEFT }

	private final dev.zenith.setting.ChoiceSetting<Corner> corner = add(new dev.zenith.setting.ChoiceSetting<>("corner", "Preview corner", "Where the picture of your new screenshot shows.", Corner.BOTTOM_RIGHT));

	public static Corner corner() {
		return instance == null ? Corner.BOTTOM_RIGHT : instance.corner.get();
	}

	public Screenshots() {
		super("screenshots", "Copy Screenshots", "Every screenshot you take goes straight to the clipboard, ready to paste.", Category.UTILITY, true);
		instance = this;
		add(new ActionSetting("gallery", "Screenshot gallery", "All your screenshots: look, copy or delete. Also /z shots and the pause menu.", "Open",
				() -> Minecraft.getInstance().setScreen(new ScreenshotGallery(Minecraft.getInstance().screen))));
	}

	@Override
	public void init() {
		ScreenshotPreview.init();
	}

	public static File folder() {
		return new File(Minecraft.getInstance().gameDirectory, "screenshots");
	}

	/** Every screenshot, newest first. */
	public static List<File> all() {
		File[] files = folder().listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".png"));
		List<File> out = new ArrayList<>(files == null ? List.of() : List.of(files));
		out.sort(java.util.Comparator.comparingLong(File::lastModified).reversed());
		return out;
	}

	/**
	 * Called with the game's word on a screenshot. True when Zenith's preview takes the place of the chat line;
	 * a failure is left for the game to report.
	 */
	public static boolean taken(Component message) {
		if (instance == null || !instance.enabled() || !(message.getContents() instanceof TranslatableContents said)
				|| !"screenshot.success".equals(said.getKey())) return false;
		Minecraft.getInstance().execute(() -> {
			List<File> all = all();
			if (all.isEmpty()) return;
			File file = all.getFirst();
			ScreenshotPreview.show(file);
			copy(file, ok -> ScreenshotPreview.copied(file, ok));
		});
		return true;
	}

	/** Copies the picture itself (not the file) off the game thread, and says how it went. */
	public static void copy(File file) {
		copy(file, ok -> Toasts.show(ok ? "Screenshot copied" : "Couldn't copy the screenshot", ok));
	}

	private static void copy(File file, java.util.function.Consumer<Boolean> done) {
		Thread thread = new Thread(() -> {
			boolean ok = run(file.getAbsoluteFile());
			Minecraft.getInstance().execute(() -> done.accept(ok));
		}, "Zenith screenshot copy");
		thread.setDaemon(true);
		thread.start();
	}

	/** Writes the picture on the clipboard into {@code file}; false when there isn't one. Not for the game thread. */
	static boolean clipboardTo(File file) {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT), path = file.getAbsolutePath();
		List<ProcessBuilder> tries = new ArrayList<>();
		if (os.startsWith("windows")) {
			// A copied picture, or a copied picture file.
			String script = "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; $c = [System.Windows.Forms.Clipboard]; "
					+ "$i = $c::GetImage(); if (-not $i -and $c::ContainsFileDropList()) { $i = [System.Drawing.Image]::FromFile($c::GetFileDropList()[0]) }; "
					+ "if (-not $i) { exit 1 }; $i.Save('" + path.replace("'", "''") + "', [System.Drawing.Imaging.ImageFormat]::Png); $i.Dispose()";
			tries.add(new ProcessBuilder("powershell", "-NoProfile", "-STA", "-EncodedCommand",
					Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE))));
		} else if (os.startsWith("mac")) {
			tries.add(new ProcessBuilder("osascript", "-e", "on run argv", "-e", "set png to (the clipboard as \u00abclass PNGf\u00bb)", "-e",
					"set out to open for access (POSIX file (item 1 of argv)) with write permission", "-e", "write png to out", "-e", "close access out", "-e", "end run", path));
		} else {
			tries.add(new ProcessBuilder("wl-paste", "--type", "image/png").redirectOutput(file));
			tries.add(new ProcessBuilder("xclip", "-selection", "clipboard", "-t", "image/png", "-o").redirectOutput(file));
		}
		return attempt(tries) && file.length() > 0;
	}

	/** Runs each in turn until one works. */
	private static boolean attempt(List<ProcessBuilder> tries) {
		try {
			for (ProcessBuilder p : tries) {
				try {
					if (p.redirectOutput() == ProcessBuilder.Redirect.PIPE) p.redirectOutput(ProcessBuilder.Redirect.DISCARD);
					Process process = p.redirectError(ProcessBuilder.Redirect.DISCARD).start();
					if (process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS) && process.exitValue() == 0) return true;
					process.destroy();
				} catch (java.io.IOException e) {
					Zenith.LOG.debug("No {} for the clipboard", p.command().getFirst(), e);
				}
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return false;
	}

	private static boolean run(File file) {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT), path = file.getPath();
		List<ProcessBuilder> tries = new ArrayList<>();
		if (os.startsWith("windows")) {
			// Handed over encoded, so no character in the path is read as part of the command.
			String script = "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; $i = [System.Drawing.Image]::FromFile('"
					+ path.replace("'", "''") + "'); [System.Windows.Forms.Clipboard]::SetImage($i); $i.Dispose()";
			tries.add(new ProcessBuilder("powershell", "-NoProfile", "-STA", "-EncodedCommand",
					Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE))));
		} else if (os.startsWith("mac")) {
			tries.add(new ProcessBuilder("osascript", "-e", "on run argv", "-e",
					"set the clipboard to (read (POSIX file (item 1 of argv)) as \u00abclass PNGf\u00bb)", "-e", "end run", path));
		} else {
			tries.add(new ProcessBuilder("wl-copy", "--type", "image/png").redirectInput(file));
			tries.add(new ProcessBuilder("xclip", "-selection", "clipboard", "-t", "image/png", "-i", path));
		}
		return attempt(tries);
	}
}
