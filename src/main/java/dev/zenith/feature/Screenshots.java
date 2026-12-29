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
			return awtRead(file);
		} else if (os.startsWith("mac")) {
			tries.add(new ProcessBuilder("osascript", "-e", "on run argv", "-e", "set png to (the clipboard as \u00abclass PNGf\u00bb)", "-e",
					"set out to open for access (POSIX file (item 1 of argv)) with write permission", "-e", "write png to out", "-e", "close access out", "-e", "end run", path));
		} else {
			tries.add(new ProcessBuilder("wl-paste", "--type", "image/png").redirectOutput(file));
			tries.add(new ProcessBuilder("xclip", "-selection", "clipboard", "-t", "image/png", "-o").redirectOutput(file));
		}
		return attempt(tries) && file.length() > 0;
	}

	/** Windows: the clipboard through Java's own AWT, in this process, so no other program has to be started. */
	private static boolean awtRead(File file) {
		try {
			var clipboard = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard();
			java.awt.image.BufferedImage image = null;
			if (clipboard.isDataFlavorAvailable(java.awt.datatransfer.DataFlavor.imageFlavor)) {
				var data = clipboard.getData(java.awt.datatransfer.DataFlavor.imageFlavor);
				if (data instanceof java.awt.Image img) {
					image = new java.awt.image.BufferedImage(img.getWidth(null), img.getHeight(null), java.awt.image.BufferedImage.TYPE_INT_ARGB);
					var g = image.createGraphics();
					g.drawImage(img, 0, 0, null);
					g.dispose();
				}
			} else if (clipboard.isDataFlavorAvailable(java.awt.datatransfer.DataFlavor.javaFileListFlavor)) {
				var files = (List<?>) clipboard.getData(java.awt.datatransfer.DataFlavor.javaFileListFlavor);
				if (!files.isEmpty() && files.getFirst() instanceof File f) image = javax.imageio.ImageIO.read(f);
			}
			return image != null && javax.imageio.ImageIO.write(image, "png", file) && file.length() > 0;
		} catch (Exception | java.awt.AWTError e) {
			Zenith.LOG.debug("Couldn't read the clipboard picture", e);
			return false;
		}
	}

	private static volatile Throwable awtProblem;

	private static boolean awtWrite(File file) {
		try {
			var image = javax.imageio.ImageIO.read(file);
			if (image == null) return false;
			java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.Transferable() {
				@Override
				public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() {
					return new java.awt.datatransfer.DataFlavor[]{java.awt.datatransfer.DataFlavor.imageFlavor};
				}

				@Override
				public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor flavor) {
					return java.awt.datatransfer.DataFlavor.imageFlavor.equals(flavor);
				}

				@Override
				public Object getTransferData(java.awt.datatransfer.DataFlavor flavor) throws java.awt.datatransfer.UnsupportedFlavorException {
					if (!isDataFlavorSupported(flavor)) throw new java.awt.datatransfer.UnsupportedFlavorException(flavor);
					return image;
				}
			}, null);
			return true;
		} catch (Exception | java.awt.AWTError | LinkageError e) {
			// Some launchers run the game with a Java that can't do this, or tell it not to.
			awtProblem = e;
			return false;
		}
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

	/** Puts a picture on the clipboard and says whether it worked. Not for the game thread. */
	public static boolean toClipboard(File file) {
		return run(file.getAbsoluteFile());
	}

	/** Puts the file itself on the clipboard, for pasting into a chat or a folder. Not for the game thread. */
	public static boolean fileToClipboard(File file) {
		return filesToClipboard(List.of(file));
	}

	/** Files as Explorer copies them, so they can be pasted into a folder or a chat. Off the game thread. */
	public static boolean filesToClipboard(List<File> several) {
		File file = several.getFirst();
		List<File> wholes = several.stream().map(File::getAbsoluteFile).filter(File::isFile).toList();
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		File whole = file.getAbsoluteFile();
		if (!whole.isFile()) return false;
		if (os.startsWith("windows")) {
			try {
				java.awt.Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.Transferable() {
					private final java.awt.datatransfer.DataFlavor files = java.awt.datatransfer.DataFlavor.javaFileListFlavor;

					@Override
					public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() {
						return new java.awt.datatransfer.DataFlavor[]{files};
					}

					@Override
					public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor flavor) {
						return files.equals(flavor);
					}

					@Override
					public Object getTransferData(java.awt.datatransfer.DataFlavor flavor) throws java.awt.datatransfer.UnsupportedFlavorException {
						if (!isDataFlavorSupported(flavor)) throw new java.awt.datatransfer.UnsupportedFlavorException(flavor);
						return wholes;
					}
				}, null);
				return true;
			} catch (Exception | java.awt.AWTError e) {
				Zenith.LOG.debug("Couldn't put the file on the clipboard", e);
				return false;
			}
		}
		if (os.startsWith("mac")) return attempt(List.of(new ProcessBuilder("osascript", "-e", "on run argv", "-e", "set the clipboard to (POSIX file (item 1 of argv))", "-e", "end run", whole.getPath())));
		try {
			File list = File.createTempFile("zenith-clip", ".txt");
			try {
				java.nio.file.Files.writeString(list.toPath(), whole.toURI().toASCIIString().replaceFirst("^file:/+", "file:///") + "\n");
				return attempt(List.of(new ProcessBuilder("wl-copy", "--type", "text/uri-list").redirectInput(list),
						new ProcessBuilder("xclip", "-selection", "clipboard", "-t", "text/uri-list", "-i", list.getPath())));
			} finally {
				list.delete();
			}
		} catch (java.io.IOException e) {
			return false;
		}
	}

	private static boolean run(File file) {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT), path = file.getPath();
		List<ProcessBuilder> tries = new ArrayList<>();
		if (os.startsWith("windows")) {
			for (int i = 0; i < 4; i++) {
				if (awtWrite(file)) return true;
				if (WindowsClipboard.write(file)) return true;
				// Another program may be holding the clipboard, usually only for a moment.
				try {
					Thread.sleep(150L << i);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					return false;
				}
			}
			Zenith.LOG.warn("Couldn't copy the screenshot; clipboard: {}, headless: {}", WindowsClipboard.problem, System.getProperty("java.awt.headless"), awtProblem);
			return false;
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
