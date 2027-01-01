package dev.zenith.feature.custom;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Zenith;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The skins and dyes there are to pick from, read once from Zenith's own resources. */
final class SkinData {
	/** A head skin: one texture, or several that take turns. {@code applies} is the item it was made for, "" for none. */
	record Head(String id, String name, String applies, List<String> textures, int ticks) {
	}

	/** A weapon or tool skin of one color set. */
	record Colorway(String id, String name, String model) {
	}

	/** A dye: one color, or several that take turns. */
	record Dye(String id, String name, int[] colors) {
	}

	/** A dye of your own that moves through its colors, kept in a look as "anim:speed:smooth:#AABBCC,#DDEEFF". */
	record Blend(int speed, boolean smooth, int[] colors) {
		static final String START = "anim:";
		static final int MOST = 8;
		private static final Map<String, Blend> READ = new java.util.HashMap<>();
		private static final Blend NONE = new Blend(1, true, new int[0]);

		/** The one a look's dye stands for, or null when it isn't one of these. */
		static Blend of(String dye) {
			if (!dye.startsWith(START)) return null;
			// A color being dragged makes a new one every frame, so old ones don't pile up.
			if (READ.size() > 200) READ.clear();
			Blend b = READ.computeIfAbsent(dye, Blend::read);
			return b == NONE ? null : b;
		}

		private static Blend read(String dye) {
			String[] parts = dye.split(":");
			if (parts.length != 4 || !parts[1].matches("\\d{1,2}")) return NONE;
			String[] codes = parts[3].split(",");
			if (codes.length > MOST) return NONE;
			int[] colors = new int[codes.length];
			for (int i = 0; i < colors.length; i++) if (!codes[i].matches("#[0-9a-fA-F]{6}") || (colors[i] = hex(codes[i])) < 0) return NONE;
			return new Blend(Math.clamp(Integer.parseInt(parts[1]), 1, 10), !parts[2].equals("steps"), colors);
		}

		String text() {
			StringBuilder out = new StringBuilder(START).append(speed).append(smooth ? ":smooth:" : ":steps:");
			for (int i = 0; i < colors.length; i++) out.append(i == 0 ? "" : ",").append(String.format(java.util.Locale.ROOT, "#%06X", colors[i] & 0xFFFFFF));
			return out.toString();
		}

		/** How long it stays with each color: three seconds at speed 1, down to a fifth of one at 10. */
		double each() {
			return 3000 * Math.pow(200 / 3000.0, (speed - 1) / 9.0);
		}

		/** Its color {@code ms} in. The last color goes on to the first. */
		int at(double ms) {
			double where = ms / each() % colors.length;
			int from = (int) where, a = colors[from], b = colors[(from + 1) % colors.length];
			if (!smooth) return a;
			double part = where - from;
			int out = 0;
			for (int shift = 0; shift <= 16; shift += 8) out |= (int) Math.round((a >> shift & 255) + ((b >> shift & 255) - (a >> shift & 255)) * part) << shift;
			return out;
		}
	}

	/** The frames of the head skins that move: by the skin's own id, and by any texture among them. */
	private record Moving(List<String> textures, int ticks) {
	}

	private static Map<String, Moving> moving;

	private static Map<String, Moving> moving() {
		if (moving != null) return moving;
		moving = new java.util.HashMap<>();
		Map<String, Moving> byTexture = new java.util.HashMap<>();
		for (var e : read("skull_frames.json").entrySet()) {
			JsonObject o = e.getValue().getAsJsonObject();
			List<String> frames = new ArrayList<>();
			for (JsonElement f : o.getAsJsonArray("frames")) frames.add(texture(f.getAsString()));
			Moving m = new Moving(frames, o.get("ticks").getAsInt());
			moving.put(e.getKey(), m);
			for (JsonElement f : o.getAsJsonArray("frames")) byTexture.putIfAbsent(f.getAsString(), m);
		}
		moving.putAll(byTexture);
		return moving;
	}

	private static Map<String, String> looks;

	/** Which look a head's picture belongs to: a moving skin's pictures all count as its first one. */
	static String look(String texture) {
		if (looks == null) {
			looks = new java.util.HashMap<>();
			var pets = read("pet_skins.json").getAsJsonArray("skins");
			if (pets != null) for (JsonElement e : pets) {
				JsonArray frames = e.getAsJsonObject().getAsJsonArray("frames");
				if (frames.size() > 1) for (JsonElement f : frames) looks.putIfAbsent(f.getAsString(), frames.get(0).getAsString());
			}
			for (Moving m : moving().values()) for (String t : m.textures) looks.putIfAbsent(hash(t), hash(m.textures.getFirst()));
		}
		String hash = hash(texture);
		return looks.getOrDefault(hash, hash);
	}

	static String texture(String hash) {
		String url = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + hash + "\"}}}";
		return Base64.getEncoder().encodeToString(url.getBytes(StandardCharsets.UTF_8));
	}

	private static final java.util.regex.Pattern HASH = java.util.regex.Pattern.compile("/texture/([0-9a-f]+)");
	private static final Map<String, String> HASHES = new java.util.HashMap<>();

	/** Which picture a head's texture value points at; the values themselves are written in different ways. */
	static String hash(String texture) {
		return HASHES.computeIfAbsent(texture, t -> {
			try {
				var m = HASH.matcher(new String(Base64.getDecoder().decode(t), StandardCharsets.UTF_8));
				return m.find() ? m.group(1) : t;
			} catch (IllegalArgumentException e) {
				return t;
			}
		});
	}

	/** A skin known by one texture, with the rest of its frames when it's one that moves. */
	private static Head still(String id, String catalogId, String name, String applies, String texture) {
		Moving m = moving().get(catalogId.toUpperCase(java.util.Locale.ROOT));
		if (m == null || m.textures.stream().noneMatch(t -> hash(t).equals(hash(texture)))) m = moving().get(hash(texture));
		return m == null ? new Head(id, name, applies, List.of(texture), 1) : new Head(id, name, applies, m.textures, m.ticks);
	}

	/**
	 * The heads without the ones that would look the same as another in the list: same frames, one still of a skin that is
	 * also there moving, or a skin the server's pack has under the same name. {@code keep} is never dropped.
	 * A color of its own, like "(Cactus)", stays: some moving skins run through all the colors there are.
	 */
	static List<Head> distinct(List<Head> all, List<Colorway> pack, String keep) {
		java.util.Set<String> packed = new java.util.HashSet<>(), seen = new java.util.HashSet<>(), moves = new java.util.HashSet<>();
		for (Colorway c : pack) packed.add(plain(c.name()));
		for (Head h : all) if (h.textures().size() > 1) for (String t : h.textures()) moves.add(hash(t));
		List<Head> out = new ArrayList<>();
		for (Head h : all) {
			java.util.Set<String> frames = new java.util.TreeSet<>();
			for (String t : h.textures()) frames.add(hash(t));
			boolean twin = !seen.add(String.join(",", frames)) || frames.size() == 1 && !h.name().endsWith(")") && moves.contains(frames.iterator().next()) || packed.contains(plain(h.name()));
			if (!twin || h.id().equals(keep)) out.add(h);
		}
		return out;
	}

	private static String plain(String name) {
		return name.toLowerCase(java.util.Locale.ROOT).replace("(furfsky)", "").replaceAll("\\bskin\\b|[^a-z0-9]", "");
	}

	private static Map<String, Head> heads;
	private static Map<String, Dye> dyes;
	private static JsonObject colorways;

	private SkinData() {
	}

	static JsonObject read(String file) {
		try (InputStream in = SkinData.class.getResourceAsStream("/assets/zenith_skins/" + file)) {
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (Exception e) {
			Zenith.LOG.error("Couldn't read {}", file, e);
			return new JsonObject();
		}
	}

	static Map<String, Head> heads() {
		if (heads != null) return heads;
		heads = new LinkedHashMap<>();
		JsonObject variants = read("skin_variants.json").getAsJsonObject("skins");
		if (variants != null) for (var e : variants.entrySet()) {
			JsonObject skin = e.getValue().getAsJsonObject();
			String title = skin.get("title").getAsString();
			for (JsonElement v : skin.getAsJsonArray("variants")) {
				JsonObject o = v.getAsJsonObject();
				List<String> frames = new ArrayList<>();
				for (JsonElement f : o.getAsJsonArray("frames")) frames.add(texture(f.getAsString()));
				String id = e.getKey() + ":" + o.get("name").getAsString();
				heads.put(id, new Head(id, title + " (" + o.get("name").getAsString() + ")", "", frames, Math.max(1, o.get("ticks").getAsInt())));
			}
		}
		JsonArray plain = read("skyblock_skins.json").getAsJsonArray("skins");
		if (plain != null) for (JsonElement e : plain) {
			JsonObject o = e.getAsJsonObject();
			String id = o.get("id").getAsString();
			String applies = o.has("applies") && !o.get("applies").isJsonNull() ? o.get("applies").getAsString() : "";
			heads.put(id, still(id, id, o.get("name").getAsString(), applies, o.get("texture").getAsString()));
		}
		return heads;
	}

	/** DragSim's own head skins (True Warden and the rest), from its item catalog, which can arrive after startup. */
	static List<Head> dragsim() {
		List<Head> out = new ArrayList<>();
		for (var item : dev.zenith.profile.Catalog.all()) {
			if (item.skin() == null || item.skin().isEmpty() || !item.name().endsWith(" Skin")) continue;
			if ((item.id() + item.name()).toLowerCase(java.util.Locale.ROOT).contains("atelier")) continue;
			String applies = "";
			for (String line : item.description()) {
				String plain = line.replaceAll("§.", "").trim();
				if (plain.startsWith("Fits ")) applies = plain.substring(5).replace(".", "");
			}
			// Each dragon has its own Baby and Shimmer skin under the same name.
			String name = item.name().equals("Baby Skin") || item.name().equals("Shimmer Skin")
					? applies.replaceFirst(" Dragon Helmet.*", " ") + item.name() : item.name();
			out.add(still("ds:" + item.id(), item.id(), name, applies, item.skin()));
		}
		out.sort(java.util.Comparator.comparing(Head::name));
		return out;
	}

	private static Map<String, Head> dragsim = Map.of();
	private static int dragsimOf = -1;

	/** A head skin by its id, DragSim's or one of the SkyBlock ones; null when there is none. */
	static Head head(String id) {
		if (!id.startsWith("ds:")) return heads().get(id);
		// Asked for every frame while one is worn, so the catalog is only read again after it changed.
		var catalog = dev.zenith.profile.Catalog.all();
		if (catalog.size() != dragsimOf) {
			dragsimOf = catalog.size();
			dragsim = new java.util.HashMap<>();
			for (Head h : dragsim()) dragsim.put(h.id(), h);
		}
		return dragsim.get(id);
	}

	/** The weapon and armor skins drawn by the server's resource pack, while it's loaded. */
	static List<Colorway> packSkins() {
		List<Colorway> out = new ArrayList<>();
		var found = net.minecraft.client.Minecraft.getInstance().getResourceManager().listResources("items", id -> id.getPath().endsWith(".json")
				&& (id.getNamespace().equals("skeleton_em")
				|| id.getNamespace().equals("dragsim") && (id.getPath().startsWith("items/cosmetics/") || id.getPath().startsWith("items/furfsky/"))));
		for (var file : found.keySet()) {
			String path = file.getPath().substring("items/".length(), file.getPath().length() - ".json".length());
			// The Colossus folder holds its crafting materials too.
			if (path.contains("atelier") || path.matches("items/.*|.*(_core|_sigil|_shard)|trident_skeleton_em")) continue;
			String name = pretty(path.substring(path.lastIndexOf('/') + 1)) + (path.startsWith("furfsky/") ? " (FurfSky)" : "");
			String model = file.getNamespace() + ":" + path;
			out.add(new Colorway("pack:" + model, name, model));
		}
		out.sort(java.util.Comparator.comparing(Colorway::name));
		return out;
	}

	static Map<String, Dye> dyes() {
		if (dyes != null) return dyes;
		dyes = new LinkedHashMap<>();
		JsonObject all = read("skyblock_dyes.json");
		for (String kind : new String[]{"static", "animated"}) {
			JsonObject o = all.getAsJsonObject(kind);
			if (o == null) continue;
			for (var e : o.entrySet()) {
				JsonElement v = e.getValue();
				JsonArray list = v.isJsonArray() ? v.getAsJsonArray() : null;
				int[] colors = new int[list == null ? 1 : list.size()];
				for (int i = 0; i < colors.length; i++) colors[i] = hex((list == null ? v : list.get(i)).getAsString());
				dyes.put(e.getKey(), new Dye(e.getKey(), pretty(e.getKey()), colors));
			}
		}
		return dyes;
	}

	/** The color sets made for a DragSim item, by its id. */
	static List<Colorway> colorways(String entry) {
		if (colorways == null) colorways = read("colours.json");
		List<Colorway> out = new ArrayList<>();
		JsonObject items = colorways.getAsJsonObject("items");
		if (items == null || !items.has(entry)) return out;
		for (JsonElement c : items.getAsJsonObject(entry).getAsJsonArray("colours")) {
			String id = c.getAsString();
			out.add(new Colorway("model:" + id + "/" + entry, pretty(id), id + "/" + entry));
		}
		return out;
	}

	/** "#RRGGBB" or "RRGGBB" as a number; -1 when it isn't a color. */
	static int hex(String s) {
		String h = s.trim().replace("#", "");
		if (!h.matches("[0-9a-fA-F]{6}")) return -1;
		return Integer.parseInt(h, 16);
	}

	static String pretty(String id) {
		StringBuilder b = new StringBuilder();
		for (String w : id.replace("DYE_", "").replace("_DYE", "").split("_")) {
			if (w.isEmpty()) continue;
			if (!b.isEmpty()) b.append(' ');
			b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1).toLowerCase(java.util.Locale.ROOT));
		}
		return b.toString();
	}
}
