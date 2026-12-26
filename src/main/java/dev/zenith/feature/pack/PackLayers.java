package dev.zenith.feature.pack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.Config;
import dev.zenith.Zenith;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What Zenith puts on top of every resource pack, the server's included. A server's pack always loads above yours, and
 * DragSim's has a plain hotbar, experience bar and crosshair in it, so a pack's own never showed there.
 */
public final class PackLayers {
	private static final String HUD = "textures/gui/sprites/hud/";
	/** What was asked for when the packs were last loaded. */
	private static String loaded = "";
	private static int waited;

	private PackLayers() {
	}

	/** What the layers depend on: when it changes, the packs are loaded again. */
	private static String wanted() {
		return Config.get().keepHud + " " + AnimatedInventory.wanted();
	}

	/** Loads the packs again shortly after a setting here changes, once, however many were changed. */
	static void tick(Minecraft mc) {
		if (wanted().equals(loaded)) waited = 0;
		else if (++waited > 10 && mc.getOverlay() == null) {
			waited = 0;
			// Remembered here too, so a load that fails isn't tried forever.
			loaded = wanted();
			mc.reloadResourcePacks();
		}
	}

	/** The packs about to be loaded, lowest first, with Zenith's own layers on top. */
	public static List<PackResources> over(List<PackResources> packs) {
		loaded = wanted();
		List<PackResources> out = new ArrayList<>(packs);
		try {
			Map<Identifier, IoSupplier<InputStream>> server = new HashMap<>();
			for (PackResources p : packs) if (p.packId().startsWith("server/")) p.listResources(PackType.CLIENT_RESOURCES, "minecraft", HUD.substring(0, HUD.length() - 1), (id, file) -> {
				if (id.getPath().endsWith(".png")) server.put(id, file);
			});
			if (Config.get().keepHud && !server.isEmpty()) for (PackResources p : packs) {
				if (!p.packId().startsWith("file/")) continue;
				Set<Identifier> kept = new HashSet<>();
				for (Identifier id : server.keySet()) if (p.getResource(PackType.CLIENT_RESOURCES, id) != null) {
					kept.add(id);
					kept.add(id.withSuffix(".mcmeta"));
				}
				if (!kept.isEmpty()) out.add(new Layer(p, "zenith/hud/" + p.packId(), kept::contains, server, false));
			}
			PackResources look = AnimatedInventory.pack();
			if (look != null) out.add(new Layer(look, "zenith/" + look.packId(), AnimatedInventory::uses, server, true));
		} catch (RuntimeException e) {
			Zenith.LOG.warn("Couldn't put Zenith's textures over the packs", e);
			return packs;
		}
		return out;
	}

	/** Part of a pack, by name. */
	private record Layer(PackResources from, String id, Predicate<Identifier> has, Map<Identifier, IoSupplier<InputStream>> server, boolean own) implements PackResources {
		@Override
		public IoSupplier<InputStream> getRootResource(String... path) {
			return null;
		}

		@Override
		public IoSupplier<InputStream> getResource(PackType type, Identifier id) {
			if (type != PackType.CLIENT_RESOURCES || !has.test(id)) return null;
			IoSupplier<InputStream> file = from.getResource(type, id);
			return file == null ? null : marked(id, file);
		}

		@Override
		public void listResources(PackType type, String space, String folder, ResourceOutput out) {
			if (type == PackType.CLIENT_RESOURCES) from.listResources(type, space, folder, (id, file) -> {
				if (has.test(id)) out.accept(id, marked(id, file));
			});
		}

		private IoSupplier<InputStream> marked(Identifier id, IoSupplier<InputStream> file) {
			IoSupplier<InputStream> theirs = server.get(id);
			return theirs == null ? file : () -> mark(file, theirs, from.getResource(PackType.CLIENT_RESOURCES, id.withSuffix(".mcmeta")));
		}

		@Override
		public Set<String> getNamespaces(PackType type) {
			return from.getNamespaces(type);
		}

		@Override
		public <T> T getMetadataSection(MetadataSectionType<T> type) {
			return null;
		}

		@Override
		public PackLocationInfo location() {
			return new PackLocationInfo(id, Component.literal("Zenith"), PackSource.BUILT_IN, Optional.empty());
		}

		/** A pack of yours is closed by the game. */
		@Override
		public void close() {
			if (own) from.close();
		}
	}

	// ------------------------------------------------------------------ the server's marks

	/**
	 * DragSim marks the corners of its HUD pictures with colors its shaders look for, to hide them while one of its full
	 * screen menus is open and to draw the corners right the rest of the time. The same marks go on yours, on every frame.
	 */
	private static InputStream mark(IoSupplier<InputStream> mine, IoSupplier<InputStream> theirs, IoSupplier<InputStream> meta) throws IOException {
		byte[] data;
		try (InputStream in = mine.get()) {
			data = in.readAllBytes();
		}
		try {
			BufferedImage server, image;
			try (InputStream in = theirs.get()) {
				server = ImageIO.read(in);
			}
			if (server == null || !marked(server.getRGB(0, 0))) return new ByteArrayInputStream(data);
			image = ImageIO.read(new ByteArrayInputStream(data));
			BufferedImage out = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
			for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) out.setRGB(x, y, image.getRGB(x, y));
			int w = out.getWidth(), h = out.getHeight();
			if (meta != null) try (var in = new InputStreamReader(meta.get())) {
				JsonObject a = JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("animation");
				if (a != null) {
					int square = Math.min(w, h);
					if (a.has("width") || a.has("height")) {
						w = a.has("width") ? a.get("width").getAsInt() : w;
						h = a.has("height") ? a.get("height").getAsInt() : h;
					} else w = h = square;
				}
			}
			for (int y = 0; y + h <= out.getHeight(); y += h) for (int x = 0; x + w <= out.getWidth(); x += w)
				for (int[] c : new int[][]{{x, y}, {x + w - 1, y}, {x, y + h - 1}, {x + w - 1, y + h - 1}})
					// 240 is drawn as nothing and 241 as black: whichever is closer to what was there.
					out.setRGB(c[0], c[1], out.getRGB(c[0], c[1]) >>> 24 < 128 ? 0xFFF901F0 : 0xFFF901F1);
			ByteArrayOutputStream bytes = new ByteArrayOutputStream(data.length);
			ImageIO.write(out, "png", bytes);
			return new ByteArrayInputStream(bytes.toByteArray());
		} catch (RuntimeException e) {
			Zenith.LOG.warn("Couldn't mark a HUD texture for the server's menus", e);
			return new ByteArrayInputStream(data);
		}
	}

	private static boolean marked(int argb) {
		return (argb >> 8 & 0xFFFF) == 0xF901 && (argb & 255) >= 240 && (argb & 255) <= 242;
	}
}
