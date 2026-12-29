package dev.zenith.feature.clip;

import dev.zenith.Zenith;

import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.zip.*;

/**
 * One download the player agreed to: fetched, checked against the exact file Zenith was tested with, and unpacked. Kept
 * in the user folder so every game instance shares it. Nothing is used until the whole thing is in place.
 */
final class Fetch {
	/** What one of these is, said in full before anything is downloaded. */
	record Part(String url, long size, String sha256) {
	}

	/** Where downloads are kept. */
	static Path home() {
		return Path.of(System.getProperty("zenith.clip.home", Path.of(System.getProperty("user.home"), ".zenith").toString()));
	}

	private volatile float progress = -1;
	private volatile String error = "";
	private volatile boolean stop;

	float progress() {
		return progress;
	}

	boolean running() {
		return progress >= 0;
	}

	String error() {
		return error;
	}

	void cancel() {
		stop = true;
	}

	/** Downloads each part into {@code to}, keeping the files {@code keep} wants, then runs {@code then} on that thread. */
	void start(Path to, Predicate<String> keep, Runnable then, Part... parts) {
		if (running()) return;
		progress = 0;
		error = "";
		stop = false;
		Thread.ofPlatform().daemon().name("Zenith clip download").start(() -> {
			Path work = to.resolveSibling(to.getFileName() + ".part-" + ProcessHandle.current().pid());
			try {
				clean(work);
				Files.createDirectories(work);
				long all = 0, before = 0;
				for (Part p : parts) all += p.size;
				if (Files.getFileStore(work).getUsableSpace() < all * 5) throw new IOException("There isn't enough free space on " + work.getRoot());
				for (Part p : parts) {
					Path zip = work.resolve("download.tmp");
					download(p, zip, before, all);
					before += p.size;
					unpack(zip, work, keep);
					Files.delete(zip);
				}
				clean(to);
				Files.move(work, to);
				then.run();
			} catch (Exception e) {
				error = stop ? "" : e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException ? "Couldn't reach the download" : String.valueOf(e.getMessage());
				if (!stop) Zenith.LOG.warn("Clip download failed", e);
				try {
					clean(work);
				} catch (IOException again) {
					Zenith.LOG.debug("Couldn't clear {}", work, again);
				}
			} finally {
				progress = -1;
			}
		});
	}

	private void download(Part p, Path to, long before, long all) throws IOException, GeneralSecurityException {
		MessageDigest hash = MessageDigest.getInstance("SHA-256");
		var connection = URI.create(System.getProperty("zenith.clip.from", "").isEmpty() ? p.url : System.getProperty("zenith.clip.from") + p.url.substring(p.url.lastIndexOf('/') + 1)).toURL().openConnection();
		connection.setConnectTimeout(15_000);
		connection.setReadTimeout(30_000);
		connection.setRequestProperty("User-Agent", "Zenith");
		try (InputStream in = connection.getInputStream(); OutputStream out = Files.newOutputStream(to)) {
			byte[] buffer = new byte[1 << 16];
			long got = 0;
			for (int n; (n = in.read(buffer)) > 0; ) {
				if (stop) throw new IOException("Stopped");
				got += n;
				if (got > p.size) break;
				hash.update(buffer, 0, n);
				out.write(buffer, 0, n);
				progress = Math.min(.97f, (before + got) / (float) all);
			}
			if (got != p.size || !HexFormat.of().formatHex(hash.digest()).equals(p.sha256))
				throw new IOException("The file isn't the one Zenith expects, so it was thrown away");
		}
	}

	/** Takes the wanted files out of an archive by their own names, so nothing can land outside the folder. */
	private static void unpack(Path zip, Path to, Predicate<String> keep) throws IOException {
		try (ZipFile z = new ZipFile(zip.toFile())) {
			for (var e : (Iterable<ZipEntry>) z.stream().map(x -> (ZipEntry) x)::iterator) {
				if (e.isDirectory() || !keep.test(e.getName())) continue;
				String name = e.getName().startsWith("vosk-model") ? "model/" + e.getName().substring(e.getName().indexOf('/') + 1)
						: e.getName().substring(e.getName().lastIndexOf('/') + 1);
				Path file = to.resolve(name).normalize();
				if (!file.startsWith(to)) throw new IOException("Bad name in the archive");
				Files.createDirectories(file.getParent());
				try (InputStream in = z.getInputStream(e)) {
					Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}

	static void clean(Path folder) throws IOException {
		if (!Files.exists(folder)) return;
		try (Stream<Path> all = Files.walk(folder)) {
			for (Path p : all.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
		}
	}
}
