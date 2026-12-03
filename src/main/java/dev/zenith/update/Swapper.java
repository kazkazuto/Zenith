package dev.zenith.update;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;

/**
 * Installs a downloaded Zenith update once Minecraft has closed. Run as its own small Java process (from the new jar),
 * because Windows keeps a running mod's jar locked: it waits for the game to exit, deletes the old jar from the mods
 * folder and copies the new one in, so the next launch loads the new version. Uses nothing from Minecraft.
 * <p>
 * Arguments: game process id, old jar, new jar, mods folder.
 */
public final class Swapper {
	private Swapper() {
	}

	public static void main(String[] args) {
		if (args.length < 4) return;
		Path oldJar = Path.of(args[1]), newJar = Path.of(args[2]), mods = Path.of(args[3]);
		Path log = newJar.getParent().resolve("update.log");
		try {
			long pid = Long.parseLong(args[0]);
			log(log, "Waiting for Minecraft (pid " + pid + ") to close to install " + newJar.getFileName());
			ProcessHandle.of(pid).ifPresent(p -> p.onExit().join());
			// The game can take a moment to let go of its files after it exits.
			boolean removed = false;
			for (int i = 0; i < 60 && !removed; i++) {
				try {
					Files.deleteIfExists(oldJar);
					removed = true;
				} catch (IOException e) {
					Thread.sleep(500);
				}
			}
			if (!removed) {
				log(log, "Couldn't remove " + oldJar + "; the update wasn't installed.");
				return;
			}
			Path target = mods.resolve(newJar.getFileName());
			Files.copy(newJar, target, StandardCopyOption.REPLACE_EXISTING);
			log(log, "Installed " + target);
		} catch (Exception e) {
			StringWriter out = new StringWriter();
			e.printStackTrace(new PrintWriter(out));
			log(log, "Update failed: " + out);
		}
	}

	private static void log(Path log, String line) {
		try {
			Files.writeString(log, LocalDateTime.now() + "  " + line + System.lineSeparator(), StandardCharsets.UTF_8,
					StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException ignored) {
			// nowhere else to say it
		}
	}
}
