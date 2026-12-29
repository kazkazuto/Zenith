package dev.zenith.feature.clip;

import com.sun.jna.Memory;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import dev.zenith.Zenith;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Listens for one phrase with Vosk, a speech engine that runs on this computer. Sound goes from the microphone to the
 * engine and is gone; nothing is written or sent.
 */
final class Voice implements Microphone.Ear {
	static final Fetch.Part ENGINE = new Fetch.Part("https://repo1.maven.org/maven2/com/alphacephei/vosk/0.3.45/vosk-0.3.45.jar",
			25_861_916L, "9e38e96e4448a41d889bb254b2f8424945554945c6e77e1cd97a3d8633fac2ba");
	static final Fetch.Part MODEL = new Fetch.Part("https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
			41_205_931L, "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498");
	static final Fetch FETCH = new Fetch();
	private static final int RATE = 16_000;
	/** Words that sound close to the phrase. Without them the engine squeezes ordinary talk into it. */
	private static final List<String> OTHERS = List.of("the", "a", "is", "in", "i", "and", "to", "of", "you", "see", "send it", "skip", "seen it", "senate", "flip", "click", "quit", "split", "any");

	/** What it made of the last thing said. */
	record Heard(String text, double sure, boolean match, long time) {
	}

	private final Consumer<Heard> tell;
	private final BlockingQueue<short[]> waiting = new ArrayBlockingQueue<>(60);
	private volatile boolean open = true;
	private volatile String error = "";
	private volatile String phrase;
	private volatile double least;
	private volatile boolean ready;
	/** Time spent recognizing, for the owner's test. */
	volatile long busyNanos;

	Voice(String phrase, int sensitivity, Consumer<Heard> tell) {
		this.phrase = tidy(phrase);
		this.least = least(sensitivity);
		this.tell = tell;
		Thread.ofPlatform().daemon().name("Zenith voice").priority(Thread.MIN_PRIORITY).start(this::run);
	}

	static boolean supported() {
		return Ffmpeg.canDownload();
	}

	static boolean installed() {
		return Files.isRegularFile(folder().resolve("libvosk.dll")) && Files.isDirectory(folder().resolve("model/graph"));
	}

	static Path folder() {
		return Fetch.home().resolve("voice-0.3.45");
	}

	static void download(Runnable then) {
		FETCH.start(folder(), n -> n.startsWith("win32-x86-64/") || n.startsWith("vosk-model"), then, ENGINE, MODEL);
	}

	static double least(int sensitivity) {
		return .9 - sensitivity * .008;
	}

	static String tidy(String phrase) {
		String out = phrase.toLowerCase(Locale.ROOT).replaceAll("[^a-z' ]", " ").replaceAll("\\s+", " ").strip();
		return out.isEmpty() ? "zenith clip that" : out;
	}

	/** The phrase and the ways people really say it. */
	static List<String> variants(String phrase) {
		Set<String> out = new LinkedHashSet<>(List.of(phrase));
		for (String p : List.copyOf(out)) {
			if (p.endsWith(" that")) out.add(p.substring(0, p.length() - 4) + "it");
			else if (p.endsWith(" it")) out.add(p.substring(0, p.length() - 2) + "that");
		}
		if (phrase.startsWith("zenith ")) for (String p : List.copyOf(out)) out.add(p.substring(7) + " zenith");
		if (phrase.equals("zenith clip that")) out.add("zenith save that");
		return List.copyOf(out);
	}

	static boolean matches(String said, List<String> variants) {
		String all = " " + said + " ";
		return variants.stream().anyMatch(v -> all.contains(" " + v + " "));
	}

	String error() {
		return error;
	}

	boolean ready() {
		return ready;
	}

	void sensitivity(int percent) {
		least = least(percent);
	}

	String phrase() {
		return phrase;
	}

	void close() {
		open = false;
		Microphone.stop(this);
		waiting.clear();
	}

	private int step;
	private float sum;

	@Override
	public void heard(short[] data, int count, long time) {
		// 48 kHz down to 16: three samples averaged into one.
		short[] out = new short[(count + step) / 3];
		int n = 0;
		for (int i = 0; i < count; i++) {
			sum += data[i];
			if (++step == 3) {
				out[n++] = (short) (sum / 3);
				step = 0;
				sum = 0;
			}
		}
		feed(out);
	}

	/** 16 kHz mono. Dropped rather than queued up when the engine can't keep pace. */
	void feed(short[] data) {
		if (open && data.length > 0) waiting.offer(data);
	}

	// ---- the engine ----

	private static NativeLibrary engine;
	private static Pointer model;

	private static synchronized Pointer model() {
		if (model != null) return model;
		if (!folder().toString().chars().allMatch(c -> c < 128)) throw new IllegalStateException("Voice can't load from a folder with special characters in its name: " + folder());
		for (String part : List.of("libwinpthread-1.dll", "libgcc_s_seh-1.dll", "libstdc++-6.dll")) NativeLibrary.getInstance(folder().resolve(part).toString());
		engine = NativeLibrary.getInstance(folder().resolve("libvosk.dll").toString());
		engine.getFunction("vosk_set_log_level").invokeVoid(new Object[]{-1});
		model = engine.getFunction("vosk_model_new").invokePointer(new Object[]{folder().resolve("model").toString()});
		if (model == null) throw new IllegalStateException("The voice files are damaged. Download them again");
		return model;
	}

	private static String text(String function, Pointer recognizer) {
		return engine.getFunction(function).invokePointer(new Object[]{recognizer}).getString(0, "UTF-8");
	}

	private void run() {
		Pointer recognizer = null;
		try {
			Pointer m = model();
			List<String> variants = variants(phrase);
			for (String w : phrase.split(" "))
				if (engine.getFunction("vosk_model_find_word").invokeInt(new Object[]{m, w}) < 0) throw new IllegalStateException("The voice engine doesn't know the word \"" + w + "\". Pick another phrase");
			List<String> all = new ArrayList<>(variants);
			for (String o : OTHERS) if (!all.contains(o)) all.add(o);
			all.add("[unk]");
			String grammar = new com.google.gson.Gson().toJson(all);
			recognizer = engine.getFunction("vosk_recognizer_new_grm").invokePointer(new Object[]{m, (float) RATE, grammar});
			if (recognizer == null) throw new IllegalStateException("The voice engine didn't start");
			engine.getFunction("vosk_recognizer_set_words").invokeVoid(new Object[]{recognizer, 1});
			ready = true;
			listen(recognizer, variants);
		} catch (InterruptedException ignored) {
		} catch (Throwable e) {
			error = e instanceof IllegalStateException ? e.getMessage() : "The voice engine couldn't start";
			Zenith.LOG.warn("Voice", e);
			Microphone.stop(this);
		} finally {
			ready = false;
			if (recognizer != null) engine.getFunction("vosk_recognizer_free").invokeVoid(new Object[]{recognizer});
		}
	}

	private void listen(Pointer recognizer, List<String> variants) throws InterruptedException {
		var accept = engine.getFunction("vosk_recognizer_accept_waveform_s");
		Memory buffer = new Memory(RATE);
		long loudAt = 0;
		String before = "";
		boolean fresh = true;
		int partials = 0;
		while (open) {
			short[] data = waiting.poll(200, TimeUnit.MILLISECONDS);
			if (data == null) continue;
			long now = System.nanoTime();
			int high = 0;
			for (short s : data) high = Math.max(high, Math.abs(s));
			if (high > 250) loudAt = now;
			// A silent room costs nothing. The second kept after a sound lets the engine hear where it ended.
			if (fresh && now - loudAt > 1_500_000_000L) continue;
			fresh = false;
			boolean ended = false;
			for (int at = 0; at < data.length; at += RATE / 2) {
				int n = Math.min(RATE / 2, data.length - at);
				buffer.write(0, data, at, n);
				ended |= accept.invokeInt(new Object[]{recognizer, buffer, n}) != 0;
				if (ended) break;
			}
			String result = null;
			if (ended) result = text("vosk_recognizer_result", recognizer);
			else {
				// The phrase standing unchanged for a moment is enough; no need to wait for a pause.
				String partial = field(text("vosk_recognizer_partial_result", recognizer));
				boolean hit = matches(partial, variants);
				partials = hit && partial.equals(before) ? partials + 1 : 0;
				before = partial;
				if (partials >= 3) result = text("vosk_recognizer_final_result", recognizer);
				else if (now - loudAt > 1_500_000_000L) result = text("vosk_recognizer_final_result", recognizer);
			}
			busyNanos += System.nanoTime() - now;
			if (result == null) continue;
			before = "";
			partials = 0;
			fresh = now - loudAt > 1_500_000_000L;
			Heard heard = judge(result, variants, least);
			if (heard != null) tell.accept(heard);
		}
	}

	private static final Pattern TEXT = Pattern.compile("\"(?:text|partial)\"\\s*:\\s*\"([^\"]*)\"");

	private static String field(String json) {
		var m = TEXT.matcher(json);
		return m.find() ? m.group(1) : "";
	}

	/** Reads one result: what was said, how sure of the phrase's own words, and whether that is enough. */
	static Heard judge(String json, List<String> variants, double least) {
		var read = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
		String said = read.has("text") ? read.get("text").getAsString() : "";
		if (said.isBlank()) return null;
		double best = 0;
		if (read.has("result")) {
			var words = read.getAsJsonArray("result").asList().stream().map(com.google.gson.JsonElement::getAsJsonObject).toList();
			for (String v : variants) {
				String[] parts = v.split(" ");
				for (int i = 0; i + parts.length <= words.size(); i++) {
					double sure = 1;
					for (int j = 0; j < parts.length && sure >= 0; j++)
						sure = words.get(i + j).get("word").getAsString().equals(parts[j]) ? Math.min(sure, words.get(i + j).get("conf").getAsDouble()) : -1;
					best = Math.max(best, sure);
				}
			}
		}
		return new Heard(said.replace("[unk]", "…"), best, matches(said, variants) && best >= least, System.currentTimeMillis());
	}
}
