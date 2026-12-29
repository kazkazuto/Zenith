package dev.zenith.feature.clip;

import dev.zenith.Zenith;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Turns recorded footage into a finished file, and edits finished files. All of it on the clip thread. */
final class ClipMaker {
	/** What to do with the footage, settled on the game thread. */
	record Order(long from, long to, int width, int height, Footage footage, Track game, Track mic, int gameVolume, int micVolume,
				 String name, ClipStore.About about, List<String> caption, long captionAt, boolean mark, boolean discord, Ffmpeg.Encoder encoder, long bits,
				 long total, boolean deleteOldest, int days) {
	}

	record Made(ClipStore.Clip clip, int frames, boolean game, boolean mic, long took, double soundOff) {
	}

	/** Said to the player as it is. */
	static final class Problem extends IOException {
		Problem(String said) {
			super(said);
		}
	}

	static final long DISCORD = 10_000_000;

	private ClipMaker() {
	}

	private static Path work(Path folder) throws IOException {
		return Files.createDirectories(folder.resolve(".zenith").resolve("work-" + ProcessHandle.current().pid()));
	}

	static Made make(Order o) throws IOException, InterruptedException {
		long began = System.nanoTime();
		Path folder = ClipStore.folder(), work = work(folder);
		Path video = work.resolve("video.mp4"), game = work.resolve("game.pcm"), mic = work.resolve("mic.pcm"), done = work.resolve("done.mp4"), caption = work.resolve("caption.png"), apart = work.resolve("apart.m4a");
		try {
			ClipStore.expire(o.days);
			Mp4.Result shot;
			try (Footage.Cut cut = o.footage.cut(o.from, o.to)) {
				long size = cut.pieces.stream().mapToLong(p -> p.bytes).sum();
				if (ClipStore.space() < size * 2 + 50_000_000) throw new Problem("The drive is full, so the clip wasn't saved");
				if (!ClipStore.room(size, o.total, o.deleteOldest)) throw new Problem("Your clips have reached their size limit, so this one wasn't saved");
				shot = Mp4.write(o.footage, cut, o.to, o.width, o.height, video);
			}
			long end = shot.start() + Math.round(shot.seconds() * 1e9);
			// The rest of the sound for the last moment is still on its way.
			for (int i = 0; o.game != null && i < 15 && o.game.newest() < end + GameSound.LATE; i++) Thread.sleep(20);
			boolean hasGame = o.game != null && o.game.write(shot.start() + GameSound.LATE, end + GameSound.LATE, game), hasMic = o.mic != null && o.mic.write(shot.start(), end, mic);
			// How far the end of the sound is from the end of the picture.
			double off = o.game == null ? 0 : Math.min(0, (o.game.newest() - GameSound.LATE - end) / 1e9);
			boolean draw = !o.caption.isEmpty() || o.mark;
			if (draw) javax.imageio.ImageIO.write(ClipArt.caption(o.caption, o.mark, o.width, o.height), "png", caption.toFile());

			List<String> args = new ArrayList<>(List.of("-y", "-i", video.toString()));
			int input = 1, g = 0, m = 0;
			if (hasGame) {
				args.addAll(List.of("-f", "s16le", "-ar", "48000", "-ac", "2", "-i", game.toString()));
				g = input++;
			}
			if (hasMic) {
				args.addAll(List.of("-f", "s16le", "-ar", "48000", "-ac", "1", "-i", mic.toString()));
				m = input++;
			}
			List<String> filters = new ArrayList<>();
			String sound = hasGame && hasMic ? "[both]" : hasGame ? "[g]" : hasMic ? "[m]" : null;
			if (hasGame) filters.add("[" + g + ":a]volume=" + o.gameVolume / 100f + "[g]");
			if (hasMic) filters.add("[" + m + ":a]pan=stereo|c0=c0|c1=c0,volume=" + o.micVolume / 100f + "[m]");
			if (hasGame && hasMic) filters.add("[g][m]amix=inputs=2:duration=longest:normalize=0,alimiter=limit=0.97:level=0[both]");
			if (draw) {
				args.addAll(List.of("-i", caption.toString()));
				filters.add("[0:v][" + input + ":v]overlay=0:0:format=yuv420,format=yuv420p[v]");
			}
			if (!filters.isEmpty()) args.addAll(List.of("-filter_complex", String.join(";", filters)));
			args.addAll(List.of("-map", draw ? "[v]" : "0:v"));
			if (sound != null) args.addAll(List.of("-map", sound, "-c:a", "aac", "-b:a", "160k"));
			if (draw) {
				args.addAll(o.encoder.options(o.bits, 60));
				args.addAll(List.of("-fps_mode", "passthrough", "-enc_time_base", "demux", "-video_track_timescale", "90000"));
			} else args.addAll(List.of("-c:v", "copy"));
			args.addAll(List.of("-movflags", "+faststart", done.toString()));
			Ffmpeg.run(180, "Couldn't finish the clip", args);
			o.about.seconds = shot.seconds();
			o.about.width = o.width;
			o.about.height = o.height;
			if (o.discord && Files.size(done) > DISCORD) {
				Path small = work.resolve("small.mp4");
				squeeze(done, small, o.about, 0, shot.seconds(), o.encoder);
				ClipStore.move(small, done);
			}
			if (hasMic) o.about.voice = apart(hasGame ? game : null, apart, o.gameVolume, shot.seconds(), o.discord ? 96_000 : 160_000);
			ClipStore.Clip clip = keep(done, o.name, o.about, o.about.voice ? Map.of("game", apart) : Map.of());
			return new Made(clip, shot.frames(), hasGame, hasMic, (System.nanoTime() - began) / 1_000_000, off);
		} finally {
			ClipStore.clear(List.of(video, game, mic, done, caption, apart, work.resolve("small.mp4")));
		}
	}

	/** The game's sound on its own, for taking the microphone out later. The clip is fine without it. */
	private static boolean apart(Path game, Path to, int volume, double seconds, int bits) throws InterruptedException {
		List<String> args = new ArrayList<>(List.of("-y", "-f"));
		if (game != null) args.addAll(List.of("s16le", "-ar", "48000", "-ac", "2", "-i", game.toString(), "-af", "volume=" + volume / 100f));
		else args.addAll(List.of("lavfi", "-t", seconds(seconds), "-i", "anullsrc=r=48000:cl=stereo"));
		args.addAll(List.of("-c:a", "aac", "-b:a", "" + bits, to.toString()));
		try {
			Ffmpeg.run(60, "Couldn't keep the game's sound", args);
			return true;
		} catch (IOException e) {
			Zenith.LOG.warn("The microphone can't be taken out of this clip later", e);
			return false;
		}
	}

	/** Takes your microphone out of a clip, or puts it back. The picture isn't touched. */
	static void mute(ClipStore.Clip c, boolean on) throws IOException, InterruptedException {
		if (!c.about().voice || c.about().muted == on) return;
		Path game = ClipStore.sound(c.file(), "game"), both = ClipStore.sound(c.file(), "both"), work = work(ClipStore.folder()), done = work.resolve("mute.mp4"), was = work.resolve("both.m4a");
		if (!Files.exists(on ? game : both)) throw new Problem("Its separate sound is missing");
		try {
			if (on && !Files.exists(both)) {
				Ffmpeg.run(60, "Couldn't keep the clip's sound", List.of("-y", "-i", c.file().toString(), "-vn", "-c:a", "copy", was.toString()));
				ClipStore.move(was, both);
			}
			Ffmpeg.run(120, "Couldn't change the sound", List.of("-y", "-i", c.file().toString(), "-i", (on ? game : both).toString(), "-map", "0:v", "-map", "1:a", "-c", "copy", "-movflags", "+faststart", done.toString()));
			Files.setLastModifiedTime(done, java.nio.file.attribute.FileTime.fromMillis(c.date()));
			ClipStore.move(done, c.file());
			c.about().muted = on;
			ClipStore.add(c.file(), c.about());
		} finally {
			ClipStore.clear(List.of(done, was));
		}
	}

	/** The separate sounds of a clip, cut to the same part. */
	private static Map<String, Path> sounds(ClipStore.Clip c, double from, double seconds, long bits) throws IOException, InterruptedException {
		Map<String, Path> out = new LinkedHashMap<>();
		if (c.about().voice) for (String kind : List.of("game", "both")) {
			Path in = ClipStore.sound(c.file(), kind), to = work(ClipStore.folder()).resolve("part-" + kind + ".m4a");
			if (!Files.exists(in)) continue;
			Ffmpeg.run(60, "Couldn't cut the clip's sound", List.of("-y", "-ss", seconds(from), "-t", seconds(seconds), "-i", in.toString(), "-c:a", "aac", "-b:a", "" + bits, to.toString()));
			out.put(kind, to);
		}
		return out;
	}

	private static ClipStore.Clip keep(Path done, String name, ClipStore.About about, Map<String, Path> sounds) throws IOException, InterruptedException {
		Path to = ClipStore.free(name);
		Files.createDirectories(to.resolveSibling(".zenith"));
		try {
			for (var e : sounds.entrySet()) ClipStore.move(e.getValue(), ClipStore.sound(to, e.getKey()));
		} catch (IOException e) {
			// The clip matters more than muting it later.
			Zenith.LOG.warn("The microphone can't be taken out of this clip later", e);
			about.voice = false;
		}
		ClipStore.move(done, to);
		picture(to, about.seconds);
		return ClipStore.add(to, about);
	}

	/** A small still from the middle, for the gallery. The clip is fine without one. */
	static void picture(Path clip, double seconds) throws InterruptedException {
		String name = clip.getFileName().toString();
		Path to = clip.resolveSibling(".zenith").resolve(name.substring(0, name.length() - 4) + ".png");
		try {
			Files.createDirectories(to.getParent());
			Ffmpeg.Ran ran = Ffmpeg.run(30, List.of("-y", "-ss", seconds(seconds * .6), "-i", clip.toString(), "-frames:v", "1", "-vf", "scale=480:-2", to.toString()));
			if (!ran.ok()) Zenith.LOG.debug("No picture for {}: {}", clip, ran.said());
		} catch (IOException e) {
			Zenith.LOG.debug("No picture for {}", clip, e);
		}
	}

	private static String seconds(double s) {
		return String.format(Locale.ROOT, "%.3f", Math.max(0, s));
	}

	/** Pictures along the whole clip, side by side, for trimming. */
	static Path strip(ClipStore.Clip c, int count) throws IOException, InterruptedException {
		Path to = work(ClipStore.folder()).resolve("strip-" + Integer.toHexString(c.file().hashCode()) + ".png");
		double length = length(c);
		Ffmpeg.run(60, "Couldn't read the clip", List.of("-y", "-skip_frame", "nokey", "-i", c.file().toString(), "-an", "-frames:v", "1", "-vf",
				"fps=" + String.format(Locale.ROOT, "%.5f", count / length) + ":round=up,scale=160:90:force_original_aspect_ratio=decrease,pad=160:90:-1:-1,tile=" + count + "x1", to.toString()));
		return to;
	}

	/** One picture from a moment in the clip. */
	static Path still(ClipStore.Clip c, double at) throws IOException, InterruptedException {
		Path to = work(ClipStore.folder()).resolve("still.png");
		Ffmpeg.run(30, "Couldn't read the clip", List.of("-y", "-ss", seconds(Math.min(at, length(c) - .1)), "-i", c.file().toString(), "-frames:v", "1", "-vf", "scale=960:-2", to.toString()));
		return to;
	}

	/** A clip's length, asked of the file when Zenith didn't make it. */
	static double length(ClipStore.Clip c) throws IOException, InterruptedException {
		if (c.about().seconds > 0) return c.about().seconds;
		Process p = new ProcessBuilder(Ffmpeg.program().toString(), "-hide_banner", "-i", c.file().toString()).redirectErrorStream(true).start();
		String said = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		p.waitFor();
		var m = java.util.regex.Pattern.compile("Duration: (\\d+):(\\d+):([\\d.]+)").matcher(said);
		if (!m.find()) throw new IOException("Couldn't read the clip");
		return c.about().seconds = Integer.parseInt(m.group(1)) * 3600 + Integer.parseInt(m.group(2)) * 60 + Double.parseDouble(m.group(3));
	}

	private static ClipStore.About copy(ClipStore.About a, double seconds) {
		ClipStore.About b = new ClipStore.About();
		b.trigger = a.trigger;
		b.item = a.item;
		b.tier = a.tier;
		b.source = a.source;
		b.value = a.value;
		b.test = a.test;
		b.voice = a.voice;
		b.muted = a.muted;
		b.width = a.width;
		b.height = a.height;
		b.seconds = seconds;
		return b;
	}

	/** A new clip holding only this part, cut to the exact moment. The original is left alone. */
	static ClipStore.Clip trim(ClipStore.Clip c, double from, double to, Ffmpeg.Encoder encoder) throws IOException, InterruptedException {
		Path done = work(ClipStore.folder()).resolve("trim.mp4");
		try {
			long bits = Math.clamp((long) (c.size() * 8 / length(c)), 2_000_000, 50_000_000);
			List<String> args = new ArrayList<>(List.of("-y", "-ss", seconds(from), "-t", seconds(to - from), "-i", c.file().toString(), "-pix_fmt", "yuv420p"));
			args.addAll(encoder.options(bits, 60));
			args.addAll(List.of("-fps_mode", "passthrough", "-enc_time_base", "demux", "-video_track_timescale", "90000", "-c:a", "aac", "-b:a", "160k", "-movflags", "+faststart", done.toString()));
			Ffmpeg.run(300, "Couldn't trim the clip", args);
			return keep(done, c.name() + " trimmed", copy(c.about(), to - from), sounds(c, from, to - from, 160_000));
		} finally {
			ClipStore.clear(List.of(done));
		}
	}

	/** A new copy small enough for Discord's free upload limit. */
	static ClipStore.Clip shrink(ClipStore.Clip c, Ffmpeg.Encoder encoder) throws IOException, InterruptedException {
		if (c.size() <= DISCORD) throw new Problem("It already fits Discord");
		Path done = work(ClipStore.folder()).resolve("shrink.mp4");
		try {
			squeeze(c.file(), done, c.about(), 0, length(c), encoder);
			return keep(done, c.name() + " for Discord", copy(c.about(), length(c)), sounds(c, 0, length(c), length(c) > 60 ? 64_000 : 96_000));
		} finally {
			ClipStore.clear(List.of(done));
		}
	}

	private static void squeeze(Path in, Path out, ClipStore.About about, double from, double seconds, Ffmpeg.Encoder encoder) throws IOException, InterruptedException {
		double share = .93;
		for (int tries = 0; tries < 4; tries++) {
			long audio = seconds > 60 ? 64_000 : 96_000, bits = (long) (DISCORD * 8 * share / seconds) - audio;
			if (bits < 150_000) throw new Problem("It's too long to fit Discord. Trim it first");
			int tall = bits > 3_500_000 ? 1080 : bits > 1_200_000 ? 720 : bits > 600_000 ? 540 : 360;
			List<String> args = new ArrayList<>(List.of("-y", "-i", in.toString(), "-vf", "scale=-4:'min(" + tall + ",ih)'" + (bits < 2_500_000 ? ",fps=30" : ""), "-pix_fmt", "yuv420p"));
			List<String> options = encoder.options(bits, 120);
			options.set(options.indexOf("-maxrate") + 1, "" + bits * 11 / 10);
			args.addAll(options);
			args.addAll(List.of("-c:a", "aac", "-b:a", "" + audio, "-movflags", "+faststart", out.toString()));
			Ffmpeg.run(600, "Couldn't shrink the clip", args);
			long size = Files.size(out);
			if (size <= DISCORD) return;
			share *= Math.min(.92, DISCORD * .95 / size);
		}
		throw new Problem("It couldn't be made small enough. Trim it first");
	}
}
