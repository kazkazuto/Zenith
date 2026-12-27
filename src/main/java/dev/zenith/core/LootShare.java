package dev.zenith.core;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import dev.zenith.Config;
import dev.zenith.setting.*;
import net.fabricmc.loader.api.FabricLoader;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Portable Loot & Drops settings. No account data, pickup history, tracker data or executable actions. */
public final class LootShare {
	private static final String PREFIX = "Zenith-Loot-1.";
	private static final int MAX_CODE = 512 * 1024, MAX_JSON = 1024 * 1024;
	private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
	private static final Set<String> FEATURES = Set.of("dropAlerts", "hideDrops", "closeMisses", "debugMessages", "gamble");

	private record Scenes(boolean enabled, boolean sounds, boolean media, boolean necron, boolean phoenix,
						  boolean egg, boolean voidCore, boolean heart, boolean judgement, boolean frozen, boolean warden) {}
	private record Snapshot(boolean defaults, Map<String, LootPreferences.Rule> rules, Map<String, Boolean> shown,
							Map<String, Boolean> misses, Map<String, Boolean> debug, Map<String, Boolean> alerts,
							Scenes scenes, Map<String, JsonElement> settings) {}

	private final Snapshot data;

	private LootShare(Snapshot data) { this.data = data; }

	private static Map<String, Setting<?>> settings() {
		Map<String, Setting<?>> out = new LinkedHashMap<>();
		for (Feature f : Features.all()) if (FEATURES.contains(f.id)) {
			out.put(f.id + ".enabled", f.enabledSetting());
			for (Setting<?> s : f.settings()) if (!s.staff() && !(s instanceof ActionSetting)) out.put(f.id + "." + s.key, s);
		}
		return out;
	}

	public static LootShare capture() {
		return DragSimOnly.withReal(() -> {
			Config c = Config.get();
			Map<String, JsonElement> values = new LinkedHashMap<>();
			settings().forEach((key, setting) -> values.put(key, setting.save().deepCopy()));
			return new LootShare(new Snapshot(c.lootDefaults, new HashMap<>(c.lootRules), new HashMap<>(c.shownDrops),
					new HashMap<>(c.missPicks), new HashMap<>(c.debugPicks), new LinkedHashMap<>(c.dropPicks),
					new Scenes(c.dropScenes, c.dropSceneSounds, c.sceneMedia, c.sceneNecron, c.scenePhoenix, c.sceneEgg,
							c.sceneVoid, c.sceneHeart, c.sceneJudgement, c.sceneFrozen, c.sceneWarden), values));
		});
	}

	public int itemCount() {
		var names = new HashSet<String>();
		for (var map : List.of(data.rules, data.shown, data.misses, data.debug, data.alerts))
			map.keySet().forEach(name -> names.add(ChatPicks.key(name)));
		return names.size();
	}

	public boolean pausesMedia() { return data.scenes.enabled && data.scenes.media; }

	public String code() throws IOException {
		byte[] raw = JSON.toJson(data).getBytes(StandardCharsets.UTF_8);
		if (raw.length > MAX_JSON) throw new IOException("Loot settings too large");
		var bytes = new ByteArrayOutputStream();
		try (var gzip = new GZIPOutputStream(bytes)) { gzip.write(raw); }
		String code = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
		if (code.length() > MAX_CODE) throw new IOException("Loot code too large");
		return code;
	}

	public static Path writeFile(String code) throws IOException {
		Path folder = FabricLoader.getInstance().getConfigDir().resolve("zenith/loot");
		Files.createDirectories(folder);
		String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS"));
		return Files.writeString(folder.resolve("Zenith-Loot-" + stamp + ".txt"), code, StandardOpenOption.CREATE_NEW);
	}

	public static LootShare readFile(Path file) throws IOException {
		if (!file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".txt") || !Files.isRegularFile(file))
			throw new IOException("Expected a loot text file");
		try (var input = Files.newInputStream(file)) {
			return read(new String(input.readNBytes(MAX_CODE + 1), StandardCharsets.UTF_8));
		}
	}

	/** Parse and validate the complete payload before touching any live settings. */
	public static LootShare read(String text) throws IOException {
		if (text == null || text.length() > MAX_CODE) throw new IOException("Invalid loot code length");
		String code = text.strip();
		if (!code.startsWith(PREFIX)) throw new IOException("Unknown loot code");
		try {
			byte[] bytes = Base64.getUrlDecoder().decode(code.substring(PREFIX.length()));
			try (var gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
				byte[] raw = gzip.readNBytes(MAX_JSON + 1);
				if (raw.length > MAX_JSON) throw new IOException("Loot settings too large");
				var reader = JSON.newJsonReader(new StringReader(new String(raw, StandardCharsets.UTF_8)));
				reader.setNestingLimit(8);
				JsonObject root = JSON.fromJson(reader, JsonObject.class);
				Snapshot snapshot = JSON.fromJson(root, Snapshot.class);
				// Reject missing fields, unknown enums and values Gson would silently coerce.
				if (reader.peek() != JsonToken.END_DOCUMENT || snapshot == null || !JSON.toJsonTree(snapshot).equals(root))
					throw new IOException("Wrong loot settings format");
				validate(snapshot);
				return new LootShare(snapshot);
			}
		} catch (RuntimeException e) {
			throw new IOException("Invalid loot settings", e);
		}
	}

	private static void validate(Snapshot data) throws IOException {
		Objects.requireNonNull(data.scenes);
		for (var map : List.of(data.rules, data.shown, data.misses, data.debug, data.alerts)) {
			for (var entry : map.entrySet()) {
				String key = entry.getKey();
				if (!clean(key, 256) || key.isBlank() || entry.getValue() == null) throw new IOException("Invalid drop");
			}
		}
		for (var rule : data.rules.values())
			if (rule.preset() == null || rule.chat() == null || rule.debug() == null || rule.alert() == null || rule.gamble() == null)
				throw new IOException("Incomplete item rule");
		var fields = settings();
		if (!fields.keySet().equals(data.settings.keySet())) throw new IOException("Different loot settings version");
		for (var entry : fields.entrySet()) {
			JsonPrimitive value = data.settings.get(entry.getKey()).getAsJsonPrimitive();
			boolean valid = switch (entry.getValue()) {
				case BoolSetting b -> value.isBoolean();
				case TextSetting t -> value.isString() && clean(value.getAsString(), t.maxLength);
				case ChoiceSetting<?> c -> value.isString() && Arrays.stream(c.get().getDeclaringClass().getEnumConstants())
						.anyMatch(e -> e.name().equals(value.getAsString()));
				case IntSetting i -> value.isNumber() && value.getAsDouble() == value.getAsInt()
						&& value.getAsInt() >= i.min && value.getAsInt() <= i.max;
				case DecimalSetting d -> value.isNumber() && value.getAsDouble() >= d.min && value.getAsDouble() <= d.max;
				default -> false;
			};
			if (!valid) throw new IOException("Invalid value for " + entry.getKey());
		}
	}

	private static boolean clean(String text, int max) {
		return text.length() <= max && text.chars().noneMatch(Character::isISOControl);
	}

	public void apply() {
		DragSimOnly.withReal(() -> {
			Config c = Config.get();
			c.lootDefaults = data.defaults;
			c.lootRules = new HashMap<>(data.rules);
			c.shownDrops = new HashMap<>(data.shown);
			c.missPicks = new HashMap<>(data.misses);
			c.debugPicks = new HashMap<>(data.debug);
			c.dropPicks = new LinkedHashMap<>(data.alerts);
			Scenes scenes = data.scenes;
			c.dropScenes = scenes.enabled;
			c.dropSceneSounds = scenes.sounds;
			c.sceneMedia = scenes.media;
			c.sceneNecron = scenes.necron;
			c.scenePhoenix = scenes.phoenix;
			c.sceneEgg = scenes.egg;
			c.sceneVoid = scenes.voidCore;
			c.sceneHeart = scenes.heart;
			c.sceneJudgement = scenes.judgement;
			c.sceneFrozen = scenes.frozen;
			c.sceneWarden = scenes.warden;
			settings().forEach((key, setting) -> setting.load(data.settings.get(key)));
			return null;
		});
		Config.save();
		Features.save();
	}
}
