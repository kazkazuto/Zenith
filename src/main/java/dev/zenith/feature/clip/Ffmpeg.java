package dev.zenith.feature.clip;

import dev.zenith.Zenith;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** The separate FFmpeg program that does the encoding: where it is, what it can use here, and running it. */
public final class Ffmpeg {
	static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
	private static final boolean MAC = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("mac");
	/** An LGPL build of FFmpeg 9.1, the last of November 2026, which its maker keeps for two years. */
	static final Fetch.Part BUILD = new Fetch.Part("https://github.com/BtbN/FFmpeg-Builds/releases/download/autobuild-2026-11-30-12-45/ffmpeg-n9.1-7-gb19b76de55-win64-lgpl-shared-9.1.zip",
			82_792_900L, "6a8af335105d39a89a4314b03d913e5e2d37a54301ba3c88e9d4a02b04fdced7");
	static final Fetch FETCH = new Fetch();

	/** An encoder to try, best first. */
	public enum Encoder {
		NVIDIA("NVIDIA graphics card", "h264_nvenc", "-preset", "p4", "-tune", "ll", "-rc", "vbr", "-forced-idr", "1"),
		AMD("AMD graphics card", "h264_amf", "-usage", "lowlatency_high_quality", "-quality", "balanced", "-forced_idr", "1"),
		INTEL("Intel graphics", "h264_qsv", "-preset", "faster", "-async_depth", "2", "-forced_idr", "1"),
		APPLE("Apple hardware", "h264_videotoolbox", "-realtime", "1"),
		WINDOWS("Windows, on the graphics card", "h264_mf", "-hw_encoding", "1"),
		SOFTWARE("Windows, on the processor", "h264_mf", "-hw_encoding", "0"),
		X264("x264, on the processor", "libx264", "-preset", "veryfast", "-tune", "zerolatency");

		final String label, codec;
		private final List<String> extra;

		Encoder(String label, String codec, String... extra) {
			this.label = label;
			this.codec = codec;
			this.extra = List.of(extra);
		}

		boolean here() {
			return switch (this) {
				case APPLE -> MAC;
				case WINDOWS, SOFTWARE -> Ffmpeg.WINDOWS;
				case AMD, INTEL, NVIDIA -> !MAC;
				default -> true;
			};
		}

		List<String> options(long bits, int gop) {
			List<String> out = new ArrayList<>(List.of("-c:v", codec));
			out.addAll(extra);
			out.addAll(List.of("-b:v", "" + bits, "-maxrate", "" + bits * 3 / 2, "-bufsize", "" + bits * 2, "-g", "" + gop, "-bf", "0"));
			return out;
		}
	}

	record Ran(int code, String said) {
		boolean ok() {
			return code == 0;
		}
	}

	private static volatile Path own;
	/** Lets the owner's test see a PC where no encoder works. */
	static volatile boolean pretendMissing;

	private Ffmpeg() {
	}

	static boolean canDownload() {
		return WINDOWS && !System.getProperty("os.arch", "").contains("aarch64");
	}

	/** The player's own copy, used instead of the downloaded one when it is set. */
	static void own(String path) {
		own = path.isBlank() ? null : Path.of(path);
	}

	static Path program() {
		Path mine = own;
		return mine != null ? mine : folder().resolve("ffmpeg.exe");
	}

	static boolean ready() {
		return Files.isRegularFile(program());
	}

	static Path folder() {
		return Fetch.home().resolve("ffmpeg-n9.1-7");
	}

	static void download(Runnable then) {
		FETCH.start(folder(), n -> n.endsWith("/LICENSE.txt") || n.contains("/bin/") && !n.endsWith("ffplay.exe") && !n.endsWith("ffprobe.exe"), then, BUILD);
	}

	static ProcessBuilder command(List<String> args) {
		List<String> all = new ArrayList<>(List.of(program().toString(), "-hide_banner", "-loglevel", "error", "-nostats"));
		all.addAll(args);
		ProcessBuilder p = new ProcessBuilder(all);
		Path folder = program().toAbsolutePath().getParent();
		if (folder != null && Files.isDirectory(folder)) p.directory(folder.toFile());
		return p;
	}

	/** Runs it to the end and says how it went. Never on the game thread. */
	static Ran run(int seconds, List<String> args) throws IOException, InterruptedException {
		Process p = command(args).redirectErrorStream(true).start();
		p.getOutputStream().close();
		lower(p);
		StringBuilder said = new StringBuilder();
		Thread reader = Thread.ofVirtual().start(() -> {
			try (var in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
				for (String line; (line = in.readLine()) != null; ) if (said.length() < 2000) said.append(line).append('\n');
			} catch (IOException ignored) {
			}
		});
		try {
			if (!p.waitFor(seconds, TimeUnit.SECONDS)) {
				p.destroyForcibly();
				return new Ran(-1, "It took too long");
			}
		} catch (InterruptedException e) {
			p.destroyForcibly();
			throw e;
		}
		reader.join(1000);
		return new Ran(p.exitValue(), said.toString().strip());
	}

	static void run(int seconds, String what, List<String> args) throws IOException, InterruptedException {
		Ran ran = run(seconds, args);
		if (!ran.ok()) throw new IOException(what + ": " + (ran.said.isEmpty() ? "FFmpeg stopped with " + ran.code : ran.said));
	}

	/** Lets the game go first when the processor is busy. */
	static void lower(Process p) {
		if (!WINDOWS) return;
		try {
			var kernel = com.sun.jna.platform.win32.Kernel32.INSTANCE;
			var handle = kernel.OpenProcess(0x0200, false, (int) p.pid());
			if (handle == null) return;
			com.sun.jna.Function.getFunction("kernel32", "SetPriorityClass").invokeInt(new Object[]{handle, 0x4000});
			kernel.CloseHandle(handle);
		} catch (Throwable e) {
			Zenith.LOG.debug("FFmpeg keeps its priority", e);
		}
	}

	/** Really encodes a moment of video with it; anything less can't tell a driver that is there from one that works. */
	static boolean works(Encoder e, int width, int height, int fps) throws InterruptedException {
		if (!e.here() || pretendMissing) return false;
		List<String> args = new ArrayList<>(List.of("-f", "lavfi", "-i", "testsrc2=s=" + width + "x" + height + ":r=" + fps + ":d=0.4", "-pix_fmt", "nv12"));
		args.addAll(e.options(6_000_000, fps));
		args.addAll(List.of("-f", "null", "-"));
		try {
			Ran ran = run(12, args);
			if (!ran.ok()) Zenith.LOG.info("Clips: {} isn't available here ({})", e.codec, ran.said.lines().findFirst().orElse("no reason given"));
			return ran.ok();
		} catch (IOException x) {
			Zenith.LOG.warn("FFmpeg didn't start", x);
			return false;
		}
	}

	/** The first encoder that works at this size, starting with the one asked for; null when none does. */
	static Encoder pick(Encoder wanted, Set<Encoder> not, int width, int height, int fps) throws InterruptedException {
		List<Encoder> order = new ArrayList<>(List.of(Encoder.values()));
		if (wanted != null && order.remove(wanted)) order.addFirst(wanted);
		for (Encoder e : order) if (!not.contains(e) && works(e, width, height, fps)) return e;
		return null;
	}
}
