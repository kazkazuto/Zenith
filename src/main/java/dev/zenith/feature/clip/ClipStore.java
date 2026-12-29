package dev.zenith.feature.clip;

import com.google.gson.*;
import dev.zenith.Zenith;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.stream.Stream;

/** The saved clips and what is known about each. Only ever used on the clip thread, apart from the finished list. */
public final class ClipStore {
	private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

	/** What Zenith remembers about a clip. Missing for a video somebody else put in the folder. */
	public static final class About {
		public String trigger = "", item = "", tier = "", source = "";
		public double value, seconds;
		public int width, height;
		public boolean star, test;
		/** Your microphone is in it and can be taken out; and it is out now. */
		public boolean voice, muted;
	}

	public record Clip(Path file, long date, long size, About about) {
		public String name() {
			String n = file.getFileName().toString();
			return n.substring(0, n.length() - 4);
		}

		public Path picture() {
			return file.resolveSibling(".zenith").resolve(name() + ".png");
		}
	}

	/** The clip's sound kept on its own: "game" without your microphone, "both" as it was recorded. Never part of the video itself, so it can't be shared by accident. */
	static Path sound(Path clip, String kind) {
		return clip.resolveSibling(".zenith").resolve(stem(clip) + "." + kind + ".m4a");
	}

	private static final List<String> SOUNDS = List.of("game", "both");

	private static Path folder;
	private static Map<String, About> known = new LinkedHashMap<>();
	private static volatile List<Clip> all = List.of();
	/** Lets the owner's test see a full drive. */
	static volatile boolean pretendFull;

	private ClipStore() {
	}

	/** Every clip, newest first. */
	public static List<Clip> all() {
		return all;
	}

	static Path folder() {
		return folder;
	}

	static long used() {
		return all.stream().mapToLong(Clip::size).sum();
	}

	static void open(Path at) throws IOException {
		if (!at.equals(folder)) {
			folder = at;
			known = new LinkedHashMap<>();
			Path index = index();
			if (Files.isRegularFile(index)) try {
				JsonObject read = JsonParser.parseString(Files.readString(index)).getAsJsonObject();
				for (var e : read.entrySet()) {
					About a = JSON.fromJson(e.getValue(), About.class);
					if (a != null) known.put(e.getKey(), a);
				}
			} catch (RuntimeException e) {
				// The videos are what matters; only their notes are lost.
				Zenith.LOG.warn("Clip notes were damaged, so they start over", e);
				Files.move(index, index.resolveSibling("clips.damaged.json"), StandardCopyOption.REPLACE_EXISTING);
			}
		}
		refresh();
	}

	private static Path index() {
		return folder.resolve(".zenith").resolve("clips.json");
	}

	static void refresh() throws IOException {
		List<Clip> found = new ArrayList<>();
		if (folder != null && Files.isDirectory(folder)) try (Stream<Path> files = Files.list(folder)) {
			for (Path f : (Iterable<Path>) files::iterator) {
				if (!f.toString().toLowerCase(Locale.ROOT).endsWith(".mp4")) continue;
				try {
					var a = Files.readAttributes(f, BasicFileAttributes.class);
					if (a.isRegularFile()) found.add(new Clip(f, a.lastModifiedTime().toMillis(), a.size(), known.getOrDefault(f.getFileName().toString(), new About())));
				} catch (IOException e) {
					Zenith.LOG.debug("Skipped {}", f, e);
				}
			}
		}
		found.sort(Comparator.comparingLong(Clip::date).reversed());
		all = List.copyOf(found);
	}

	private static void save() throws IOException {
		Path index = index(), temp = index.resolveSibling("clips.json.tmp");
		Files.createDirectories(index.getParent());
		Files.writeString(temp, JSON.toJson(known));
		move(temp, index);
	}

	/** Moves a file, waiting for whatever else has it open: virus scanners look at every new file. */
	static void move(Path from, Path to) throws IOException {
		patient(() -> Files.move(from, to, StandardCopyOption.REPLACE_EXISTING));
	}

	interface Step {
		void run() throws IOException;
	}

	static void patient(Step step) throws IOException {
		for (int turn = 0; ; turn++) {
			try {
				step.run();
				return;
			} catch (NoSuchFileException | DirectoryNotEmptyException | FileAlreadyExistsException e) {
				throw e;
			} catch (FileSystemException e) {
				if (turn >= 40) throw e;
				try {
					Thread.sleep(Math.min(250, 20L << Math.min(turn, 4)));
				} catch (InterruptedException stop) {
					Thread.currentThread().interrupt();
					throw e;
				}
			}
		}
	}

	/** Clears away work files. One that is still in use is written over by the next clip. */
	static void clear(Collection<Path> files) {
		for (Path p : files) {
			try {
				Files.deleteIfExists(p);
			} catch (IOException e) {
				Zenith.LOG.debug("Left {} for later", p, e);
			}
		}
	}

	static Clip add(Path file, About about) throws IOException {
		known.put(file.getFileName().toString(), about);
		save();
		refresh();
		return all.stream().filter(c -> c.file.equals(file)).findFirst().orElseThrow(() -> new IOException("The clip is missing"));
	}

	static void star(Clip c, boolean on) throws IOException {
		c.about.star = on;
		known.put(c.file.getFileName().toString(), c.about);
		save();
	}

	static void delete(Clip c) throws IOException {
		patient(() -> Files.deleteIfExists(c.file));
		Files.deleteIfExists(c.picture());
		for (String kind : SOUNDS) Files.deleteIfExists(sound(c.file, kind));
		known.remove(c.file.getFileName().toString());
		save();
		refresh();
	}

	static Clip rename(Clip c, String name) throws IOException {
		Path to = free(name);
		move(c.file, to);
		if (Files.exists(c.picture())) move(c.picture(), to.resolveSibling(".zenith").resolve(stem(to) + ".png"));
		for (String kind : SOUNDS) if (Files.exists(sound(c.file, kind))) move(sound(c.file, kind), sound(to, kind));
		known.remove(c.file.getFileName().toString());
		return add(to, c.about);
	}

	private static String stem(Path p) {
		String n = p.getFileName().toString();
		return n.substring(0, n.length() - 4);
	}

	/** A file name anything accepts. */
	static String clean(String name) {
		String out = name.replaceAll("§.", "").replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").replaceAll("\\s+", " ").strip();
		if (out.length() > 90) out = out.substring(0, 90).strip();
		out = out.replaceAll("[. ]+$", "").replaceAll("^\\.+", "");
		if (out.isEmpty() || out.matches("(?i)(con|prn|aux|nul|com\\d|lpt\\d)(\\..*)?")) out = "Clip " + out;
		return out.strip();
	}

	/** A name nothing uses yet. */
	static Path free(String name) {
		String base = clean(name);
		Path p = folder.resolve(base + ".mp4");
		for (int i = 2; Files.exists(p); i++) p = folder.resolve(base + " (" + i + ").mp4");
		return p;
	}

	static long space() {
		if (pretendFull) return 0;
		try {
			Path at = folder;
			while (at != null && !Files.exists(at)) at = at.getParent();
			return at == null ? Long.MAX_VALUE : Files.getFileStore(at).getUsableSpace();
		} catch (IOException e) {
			return Long.MAX_VALUE;
		}
	}

	/** Makes room for {@code more} bytes under the limit by deleting the oldest without a star; false when that isn't enough. */
	static boolean room(long more, long limit, boolean delete) throws IOException {
		if (used() + more <= limit) return true;
		if (!delete) return false;
		List<Clip> old = new ArrayList<>(all.reversed());
		old.removeIf(c -> c.about.star || !known.containsKey(c.file.getFileName().toString()));
		long free = old.stream().mapToLong(Clip::size).sum();
		if (used() - free + more > limit) return false;
		while (used() + more > limit) delete(old.removeFirst());
		return true;
	}

	/** Deletes Zenith's own unstarred clips older than this many days. */
	static void expire(int days) throws IOException {
		if (days <= 0) return;
		long before = System.currentTimeMillis() - days * 86_400_000L;
		for (Clip c : all) if (c.date < before && !c.about.star && known.containsKey(c.file.getFileName().toString())) delete(c);
	}

	/** Clears what a crashed game left behind, but not the recording of one that is still running. */
	static void sweep(Path folder) {
		Path hidden = folder.resolve(".zenith");
		if (!Files.isDirectory(hidden)) return;
		try (Stream<Path> files = Files.list(hidden)) {
			for (Path f : files.toList()) {
				String n = f.getFileName().toString();
				if (!n.matches("(buffer|work)-\\d+(-\\d+)?")) continue;
				long pid = Long.parseLong(n.split("-")[1]);
				if (pid != ProcessHandle.current().pid() && ProcessHandle.of(pid).map(p -> p.info().command().orElse("java").toLowerCase(Locale.ROOT).contains("java")).orElse(false)) continue;
				if (pid == ProcessHandle.current().pid()) continue;
				Fetch.clean(f);
			}
		} catch (IOException e) {
			Zenith.LOG.warn("Couldn't clear an old recording", e);
		}
	}
}
