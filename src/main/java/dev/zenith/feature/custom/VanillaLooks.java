package dev.zenith.feature.custom;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The default weapons and tools again, under Zenith's own names, drawn as your own resource packs (or the game) draw
 * them. A server's resource pack repaints "minecraft:diamond_sword"; it can't repaint these.
 */
public final class VanillaLooks implements PackResources {
	private static final String NAMESPACE = "zenith_skins";
	static final List<String> ITEMS = items();
	private static final Pattern MODEL = Pattern.compile("\"model\"\\s*:\\s*\"(?:minecraft:)?item/([a-z0-9_]+)\"");
	private Map<Identifier, IoSupplier<InputStream>> files;
	/** The packs being loaded, lowest first. */
	private final List<PackResources> packs;

	public VanillaLooks(List<PackResources> packs) {
		this.packs = List.copyOf(packs);
	}

	private static List<String> items() {
		List<String> out = new ArrayList<>();
		for (String kind : new String[]{"sword", "pickaxe", "axe", "shovel", "hoe", "spear"})
			for (String tier : new String[]{"wooden", "stone", "copper", "iron", "golden", "diamond", "netherite"}) out.add(tier + "_" + kind);
		out.addAll(List.of("bow", "crossbow", "trident", "mace", "fishing_rod", "shears", "flint_and_steel"));
		return List.copyOf(out);
	}

	/** A file from the highest of your own packs that has it (the server's skipped), else the game's. */
	private Found find(String path) {
		Identifier id = Identifier.withDefaultNamespace(path);
		for (int i = packs.size() - 1; i >= 0; i--) {
			PackResources pack = packs.get(i);
			if (pack.location().source() == PackSource.SERVER) continue;
			var from = pack.getResource(PackType.CLIENT_RESOURCES, id);
			if (from != null) return new Found(pack, read(from));
		}
		var vanilla = Minecraft.getInstance().getVanillaPackResources();
		var from = vanilla.getResource(PackType.CLIENT_RESOURCES, id);
		return from == null ? null : new Found(vanilla, read(from));
	}

	private record Found(PackResources pack, byte[] bytes) {
	}

	private static byte[] read(IoSupplier<InputStream> from) {
		try (InputStream in = from.get()) {
			return in.readAllBytes();
		} catch (IOException e) {
			return new byte[0];
		}
	}

	private static void put(Map<Identifier, IoSupplier<InputStream>> out, String path, byte[] bytes) {
		out.put(Identifier.fromNamespaceAndPath(NAMESPACE, path), () -> new ByteArrayInputStream(bytes));
	}

	/** Copies a model, the models it builds on and their textures under Zenith's names; returns the new name. */
	private String model(Map<Identifier, IoSupplier<InputStream>> out, String name, int depth) {
		Identifier id = Identifier.tryParse(name);
		if (id == null || depth > 8 || !id.getNamespace().equals("minecraft") || id.getPath().startsWith("builtin/")
				|| id.getPath().equals("item/generated") || id.getPath().equals("item/handheld")) return name;
		Found found = find("models/" + id.getPath() + ".json");
		if (found == null) return name;
		String copy = "item/vanilla/" + id.getPath().replace('/', '_');
		String renamed = NAMESPACE + ":" + copy;
		if (out.containsKey(Identifier.fromNamespaceAndPath(NAMESPACE, "models/" + copy + ".json"))) return renamed;
		try {
			JsonObject json = JsonParser.parseString(new String(found.bytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			if (json.has("parent")) json.addProperty("parent", model(out, json.get("parent").getAsString(), depth + 1));
			if (json.get("textures") instanceof JsonObject textures)
				for (String key : List.copyOf(textures.keySet())) {
					if (!textures.get(key).isJsonPrimitive()) continue;
					String texture = textures.get(key).getAsString();
					if (!texture.startsWith("#")) textures.addProperty(key, texture(out, texture));
				}
			put(out, "models/" + copy + ".json", json.toString().getBytes(StandardCharsets.UTF_8));
		} catch (RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't copy the model {}", name, e);
			return name;
		}
		return renamed;
	}

	/** Copies one texture (and its animation, from the same pack); returns the new name. */
	private String texture(Map<Identifier, IoSupplier<InputStream>> out, String name) {
		Identifier id = Identifier.tryParse(name);
		if (id == null || !id.getNamespace().equals("minecraft")) return name;
		Found found = find("textures/" + id.getPath() + ".png");
		if (found == null) return name;
		String copy = "item/vanilla/" + id.getPath().replace('/', '_');
		put(out, "textures/" + copy + ".png", found.bytes());
		var animation = found.pack().getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace("textures/" + id.getPath() + ".png.mcmeta"));
		if (animation != null) put(out, "textures/" + copy + ".png.mcmeta", read(animation));
		return NAMESPACE + ":" + copy;
	}

	/** Each item's definition (the game's), with the models and textures it names as your packs draw them. */
	private synchronized Map<Identifier, IoSupplier<InputStream>> files() {
		if (files != null) return files;
		Map<Identifier, IoSupplier<InputStream>> out = new LinkedHashMap<>();
		var vanilla = Minecraft.getInstance().getVanillaPackResources();
		for (String item : ITEMS) {
			var definition = vanilla.getResource(PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace("items/" + item + ".json"));
			if (definition == null) continue;
			Matcher models = MODEL.matcher(new String(read(definition), StandardCharsets.UTF_8));
			StringBuilder renamed = new StringBuilder();
			while (models.find())
				models.appendReplacement(renamed, Matcher.quoteReplacement("\"model\":\"" + model(out, "minecraft:item/" + models.group(1), 0) + "\""));
			models.appendTail(renamed);
			put(out, "items/vanilla/" + item + ".json", renamed.toString().getBytes(StandardCharsets.UTF_8));
		}
		return files = out;
	}

	@Override
	public IoSupplier<InputStream> getRootResource(String... path) {
		return null;
	}

	@Override
	public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
		return type == PackType.CLIENT_RESOURCES && id.getNamespace().equals(NAMESPACE) ? files().get(id) : null;
	}

	@Override
	public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
		if (type != PackType.CLIENT_RESOURCES || !namespace.equals(NAMESPACE)) return;
		files().forEach((id, data) -> {
			if (id.getPath().startsWith(path + "/")) output.accept(id, data);
		});
	}

	@Override
	public Set<String> getNamespaces(PackType type) {
		return type == PackType.CLIENT_RESOURCES ? Set.of(NAMESPACE) : Set.of();
	}

	@Override
	public <T> T getMetadataSection(MetadataSectionType<T> type) {
		return null;
	}

	@Override
	public PackLocationInfo location() {
		return new PackLocationInfo("zenith_vanilla_looks", Component.literal("Zenith default item looks"), PackSource.BUILT_IN, Optional.empty());
	}

	@Override
	public void close() {
	}
}
