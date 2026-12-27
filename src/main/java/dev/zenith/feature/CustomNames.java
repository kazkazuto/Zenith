package dev.zenith.feature;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Custom names, like Pizza Client's: chosen players show with a different name in chat, the tab list and name tags,
 * in an animated rainbow (or a colour), for everyone who has Zenith. The list lives in one JSON file on GitHub, which
 * every copy of Zenith downloads on start and every five minutes, so editing that file changes it for everyone:
 * <pre>
 * {
 *   "names": {
 *     "dragsim": { "name": "DragSim", "rainbow": true },
 *     "fcxxv":   { "name": "fc", "color": "#FFC53D" }
 *   },
 *   "emojis": { "dragon": "🐉" }
 * }
 * </pre>
 * The key is the player's real IGN (any capitals). "rainbow" defaults to true; "color" is used when it's false.
 * "emojis" is optional and adds to (or changes) the emoji list. The last list downloaded is kept on disk, so names
 * still show when GitHub can't be reached.
 */
public final class CustomNames {
	/** Change this to your own repository's raw file before building, so every copy of Zenith reads your list. */
	public static final String DEFAULT_URL = "https://raw.githubusercontent.com/kazkazuto/zenith-data/main/names.json";

	/** What a name becomes: the new text, and its colour (rainbow, or a fixed RGB). */
	public record Custom(String name, boolean rainbow, int rgb, boolean gold) {
		public Custom(String name, boolean rainbow, int rgb) {
			this(name, rainbow, rgb, false);
		}
	}

	/**
	 * Marks the text of a replaced name, so chat can be recoloured each frame as it's drawn. It rides on the
	 * shift-click insertion (which inserts the real IGN, as clicking a name should) with a zero-width space after it.
	 */
	private static final char MARK = '\u200B';

	static String originalName(Style style) {
		String insertion = style.getInsertion();
		return insertion != null && insertion.endsWith(String.valueOf(MARK)) ? insertion.substring(0, insertion.length() - 1) : null;
	}
	private static final long REFRESH_MS = 5 * 60_000;
	/** A rank in brackets right before a name: "[dragon] ", "[mvp+] ". */
	private static final Pattern RANK = Pattern.compile("\\[[^\\[\\]]{1,20}]\\s?$");

	/** Set while the top bar draws your name, which has its own speed for gold and rainbow. */
	static Integer speed;

	private static volatile Map<String, Custom> names = Map.of();
	private static volatile String status = "Not loaded yet";
	private static long lastFetch = -REFRESH_MS;
	private static boolean fetching;

	private CustomNames() {
	}

	public static void init() {
		readCache();
		ClientTickEvents.END_CLIENT_TICK.register(dev.zenith.share.RainbowNames::tick);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!fetching && Util.getMillis() - lastFetch >= REFRESH_MS) fetch();
		});
		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? message : apply(message, false));
	}

	public static String status() {
		return status;
	}

	public static int count() {
		return names.size();
	}

	public static String url() {
		String own = Config.get().dataUrl;
		return own == null || own.isBlank() ? DEFAULT_URL : own.trim();
	}

	/** Downloads the list in the background. */
	public static void fetch() {
		String url = url();
		lastFetch = Util.getMillis();
		if (url.contains("YOUR_GITHUB_NAME")) {
			status = "No list address set yet";
			return;
		}
		fetching = true;
		HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
		HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).header("User-Agent", "Zenith").GET().build();
		client.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)).whenComplete((response, error) -> {
			fetching = false;
			if (error != null || response.statusCode() != 200) {
				status = "Couldn't download (" + (error != null ? error.getClass().getSimpleName() : "HTTP " + response.statusCode()) + ")";
				return;
			}
			if (read(response.body())) {
				status = "Loaded " + names.size() + " name" + (names.size() == 1 ? "" : "s");
				writeCache(response.body());
			}
		});
	}

	/** Reads the JSON; false when it isn't valid, keeping the names already loaded. */
	private static boolean read(String json) {
		try {
			JsonObject root = JsonParser.parseString(json).getAsJsonObject();
			Map<String, Custom> read = new HashMap<>();
			if (root.has("names") && root.get("names").isJsonObject()) {
				for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("names").entrySet()) {
					String ign = e.getKey().trim();
					if (!ign.matches("\\w{1,16}") || !e.getValue().isJsonObject()) continue;
					JsonObject o = e.getValue().getAsJsonObject();
					String name = o.has("name") ? o.get("name").getAsString() : ign;
					// Plain text only, short, and no colour codes: a name can't pretend to be a whole chat line.
					name = name.replace("§", "").replace("\n", " ").trim();
					if (name.isEmpty() || name.length() > 24) continue;
					boolean rainbow = !o.has("rainbow") || o.get("rainbow").getAsBoolean();
					int rgb = 0xFFFFFF;
					if (o.has("color")) {
						try {
							rgb = Integer.parseInt(o.get("color").getAsString().replace("#", ""), 16) & 0xFFFFFF;
						} catch (NumberFormatException ignored) {
							// keep white
						}
					}
					read.put(ign.toLowerCase(Locale.ROOT), new Custom(name, rainbow, rgb));
				}
			}
			names = Map.copyOf(read);
			if (root.has("emojis") && root.get("emojis").isJsonObject()) Emojis.add(root.getAsJsonObject("emojis"));
			return true;
		} catch (Exception e) {
			status = "The list isn't valid JSON";
			Zenith.LOG.warn("Couldn't read the custom names list", e);
			return false;
		}
	}

	private static Path cache() {
		return FabricLoader.getInstance().getConfigDir().resolve("zenith-names-cache.json");
	}

	private static void readCache() {
		try {
			if (Files.exists(cache()) && read(Files.readString(cache()))) status = "Using the saved list (" + names.size() + ")";
		} catch (Exception ignored) {
			// fetched fresh soon anyway
		}
	}

	private static void writeCache(String json) {
		try {
			Files.writeString(cache(), json);
		} catch (Exception ignored) {
			// only a cache
		}
	}

	// ------------------------------------------------------------------ replacing names

	public static boolean hasRainbow(String ign) {
		Custom custom = names.get(ign.toLowerCase(Locale.ROOT));
		return custom != null && custom.rainbow;
	}

	private static boolean listOn() {
		return Config.get().customNamesEnabled && !names.isEmpty();
	}

	private static boolean on() {
		return listOn() || !Cosmetics.goldNames().isEmpty();
	}

	/**
	 * What a name (lower case) becomes: its custom name from the list, turned gold if they've unlocked and switched on
	 * the gold name; or just gold. Null for neither.
	 */
	private static Custom get(String lower) {
		Custom c = listOn() ? names.get(lower) : null;
		if (c != null && c.rainbow && dev.zenith.share.RainbowNames.hidden(lower)) c = null;
		boolean gold = Cosmetics.goldNames().contains(lower);
		if (!gold) return c;
		return new Custom(c == null ? null : c.name, false, 0xFFC93D, true);
	}

	private static final Pattern LINK = Pattern.compile("://|^www\\.|[\\w-]\\.(?:com|co|net|org|gg|io|me|uk|tv|xyz|store|shop)(?![a-z0-9])");

	/** Whether the word at {@code at} is part of a web address (DragSim.co/store), where a name in it isn't someone's name. */
	private static boolean inLink(String line, int at) {
		int from = at, to = at;
		while (from > 0 && !Character.isWhitespace(line.charAt(from - 1))) from--;
		while (to < line.length() && !Character.isWhitespace(line.charAt(to))) to++;
		return LINK.matcher(line.substring(from, to)).find();
	}

	/**
	 * {@code message} with each listed IGN (a whole word, any capitals) swapped for its custom name, every other
	 * style, click and hover kept. Found across pieces too, so a name the server colours letter by letter is
	 * caught. With {@code colourNow} the rainbow is painted in straight away (tab list and name tags, built every
	 * frame); without it the name is only marked, and chat paints it as it draws ({@link #animate}).
	 */
	public static Component apply(Component message, boolean colourNow) {
		if (message == null || !on()) return message;
		List<String> texts = new ArrayList<>();
		List<Style> styles = new ArrayList<>();
		message.visit((s, text) -> {
			texts.add(text);
			styles.add(s);
			return Optional.empty();
		}, Style.EMPTY);
		String all = String.join("", texts);
		// Names already swapped (marked) are left alone, so nothing is ever swapped twice.
		StringBuilder find = new StringBuilder();
		for (int k = 0; k < texts.size(); k++) {
			String ins = styles.get(k).getInsertion();
			boolean done = ins != null && !ins.isEmpty() && ins.charAt(ins.length() - 1) == MARK;
			find.append(done ? " ".repeat(texts.get(k).length()) : texts.get(k));
		}
		String lower = find.toString().toLowerCase(Locale.ROOT);

		// Every listed name's whole-word places in the line, in order.
		List<int[]> hits = new ArrayList<>();
		int i = 0;
		while (i < lower.length()) {
			if (!wordStart(lower, i)) {
				i++;
				continue;
			}
			int end = i;
			while (end < lower.length() && wordChar(lower.charAt(end))) end++;
			if (end > i && get(lower.substring(i, end)) != null && !inLink(lower, i)) {
				// With Rainbow Rank on, a rank right before the name ("[DRAGON] ") joins it in the rainbow.
				int start = i;
				if (Config.get().rainbowRank) {
					Matcher rank = RANK.matcher(lower.substring(Math.max(0, i - 26), i));
					if (rank.find()) start = i - (rank.end() - rank.start());
				}
				hits.add(new int[]{start, end, i});
			}
			i = Math.max(end, i + 1);
		}
		if (hits.isEmpty()) return message;

		MutableComponent out = Component.empty();
		int pos = 0, hit = 0;
		for (int k = 0; k < texts.size(); k++) {
			String text = texts.get(k);
			Style s = styles.get(k);
			int from = pos, to = pos + text.length();
			pos = to;
			int at = from;
			while (at < to) {
				if (hit < hits.size() && at >= hits.get(hit)[1]) {
					hit++;
					continue;
				}
				if (hit < hits.size() && at >= hits.get(hit)[0]) {
					// Inside a name: written once, at its first letter, in the style that letter had.
					int[] h = hits.get(hit);
					if (at == h[0]) {
						String ign = all.substring(h[2], h[1]);
						out.append(named(all.substring(h[0], h[2]), ign, get(ign.toLowerCase(Locale.ROOT)), s, colourNow));
					}
					at = Math.min(to, h[1]);
					continue;
				}
				int stop = hit < hits.size() ? Math.min(to, hits.get(hit)[0]) : to;
				out.append(Component.literal(text.substring(at - from, stop - from)).setStyle(s));
				at = stop;
			}
		}
		return out;
	}

	/** The custom name (after the rank, when the rank is painted too), in the base style, marked. */
	private static Component named(String rank, String ign, Custom custom, Style base, boolean colourNow) {
		Style marked = base.withInsertion(ign + MARK);
		String text = rank + (custom.name == null ? ign : custom.name);
		if (custom.gold) {
			if (!colourNow) return Component.literal(text).setStyle(marked.withBold(false));
			MutableComponent out = Component.empty();
			int n = 0;
			for (int cp : text.codePoints().toArray())
				out.append(Component.literal(new String(Character.toChars(cp))).setStyle(marked.withColor(TextColor.fromRgb(gold(n++) & 0xFFFFFF))));
			return out;
		}
		if (!custom.rainbow) return Component.literal(text).setStyle(marked.withColor(TextColor.fromRgb(custom.rgb)));
		if (!colourNow) return Component.literal(text).setStyle(marked);
		MutableComponent out = Component.empty();
		int n = 0;
		for (int cp : text.codePoints().toArray()) {
			out.append(Component.literal(new String(Character.toChars(cp))).setStyle(marked.withColor(TextColor.fromRgb(rainbow(n++) & 0xFFFFFF))));
		}
		return out;
	}

	/** A player's custom name, or null when they don't have one (or custom names are off). */
	public static Custom lookup(String ign) {
		return on() && ign != null ? get(ign.toLowerCase(Locale.ROOT)) : null;
	}

	/** The gold name at a letter, now: deep gold with a bright shine sweeping along it. */
	public static int gold(int letter) {
		double t = Util.getMillis() / 1000.0 * (speed == null ? 1 : speed / 3.0);
		double shine = Math.pow(Math.max(0, Math.cos((t * 1.4 - letter * 0.18) % (Math.PI * 2) / 2)), 24);
		double base = 0.5 + 0.5 * Math.sin(t * 2.2 - letter * 0.45);
		int r = 255, g = (int) (150 + 60 * base + 45 * shine), b = (int) (20 + 40 * base + 200 * shine);
		return 0xFF000000 | r << 16 | Math.min(255, g) << 8 | Math.min(255, b);
	}

	/** The rainbow at a letter, now: it flows along the name. */
	public static int rainbow(int letter) {
		float cyclesPerSecond = (speed == null ? Config.get().customNameSpeed : speed) * 0.11f;
		return Theme.hsv(Util.getMillis() / 1000f * cyclesPerSecond * (Config.get().rainbowReverse ? -1f : 1f) - letter * 0.07f, 0.6f, 1f);
	}

	/** A chat line as it's drawn: marked rainbow names get this frame's colours. */
	public static FormattedCharSequence animate(FormattedCharSequence line) {
		if (line == null || !on()) return line;
		return sink -> {
			int[] letter = {0};
			return line.accept((index, style, cp) -> {
				String ins = style.getInsertion();
				if (ins != null && !ins.isEmpty() && ins.charAt(ins.length() - 1) == MARK) {
					Custom c = get(ins.substring(0, ins.length() - 1).toLowerCase(Locale.ROOT));
					if (c != null && c.gold) return sink.accept(index, style.withColor(TextColor.fromRgb(gold(letter[0]++) & 0xFFFFFF)), cp);
					if (c != null && c.rainbow) return sink.accept(index, style.withColor(TextColor.fromRgb(rainbow(letter[0]++) & 0xFFFFFF)), cp);
				} else {
					letter[0] = 0;
				}
				return sink.accept(index, style, cp);
			});
		};
	}

	private static boolean wordStart(String s, int i) {
		return wordChar(s.charAt(i)) && (i == 0 || !wordChar(s.charAt(i - 1)));
	}

	private static boolean wordChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}
}
