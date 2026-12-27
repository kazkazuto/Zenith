package dev.zenith.feature.pack;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.zenith.Config;
import dev.zenith.Zenith;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Moving textures from resource packs, in the widely used {@code optifine/anim} format: a strip of frames is played onto
 * part of any texture (chests and other menus, mobs, armor, chest blocks, menu icons). Blocks and items already have the
 * game's own .mcmeta animations. Frames are painted straight onto the loaded texture, so everything that draws with it
 * shows them, and only while something does.
 */
public final class AnimatedTextures {
	private static final String[] FOLDERS = {"optifine", "mcpatcher"};
	/** Another mod doing the same job would paint over ours. */
	private static final boolean ELSEWHERE = FabricLoader.getInstance().isModLoaded("animatica");
	private static final int NEVER = Integer.MIN_VALUE;

	private static List<Animation> animations = List.of();
	private static Set<Identifier> targets = Set.of();
	/** When each animated texture was last asked for, in ticks. */
	private static final Map<Identifier, Integer> used = new ConcurrentHashMap<>();
	private static volatile boolean watched;
	private static int ticks;
	private static boolean playing, looking;

	/** One frame of the order they play in: which one, for how many ticks. */
	public record Step(int frame, int ticks) {
	}

	/** A strip of frames and where on the texture it goes. */
	private static final class Animation {
		final Identifier file, target;
		final int x, y, w, h;
		/** One of these: every frame in one tall picture, or packed. */
		final NativeImage strip;
		final Film film;
		final List<Step> steps;
		final boolean blend;
		final int length;
		NativeImage mixed;
		GpuTexture painted;
		int shown = NEVER;

		Animation(Identifier file, Identifier target, int x, int y, int w, int h, NativeImage strip, Film film, List<Step> steps, boolean blend) {
			this.file = file;
			this.target = target;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.strip = strip;
			this.film = film;
			this.steps = steps;
			this.blend = blend;
			length = steps.stream().mapToInt(Step::ticks).sum();
		}

		void close() {
			if (strip != null) strip.close();
			if (film != null) film.close();
			if (mixed != null) mixed.close();
			mixed = null;
		}
	}

	private AnimatedTextures() {
	}

	public static void init() {
		ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(Identifier.fromNamespaceAndPath(Zenith.ID, "animated_textures"), new SimplePreparableReloadListener<List<Animation>>() {
			@Override
			protected List<Animation> prepare(ResourceManager resources, ProfilerFiller profiler) {
				return load(resources);
			}

			@Override
			protected void apply(List<Animation> found, ResourceManager resources, ProfilerFiller profiler) {
				animations.forEach(Animation::close);
				animations = found;
				Set<Identifier> ids = new HashSet<>();
				for (Animation a : found) ids.add(a.target);
				targets = ids;
				used.clear();
				if (!found.isEmpty()) Zenith.LOG.info("{} animated textures from resource packs", found.size());
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(AnimatedTextures::tick);
	}

	/** Whether another mod is already animating pack textures. */
	public static boolean elsewhere() {
		return ELSEWHERE;
	}

	/** How many the packs you're using have. */
	public static int count() {
		return (int) animations.stream().filter(a -> a.film == null).count();
	}

	/** Called whenever the game picks up a texture to draw with. */
	public static void uses(Identifier id) {
		if (looking) return;
		watched = true;
		if (targets.contains(id)) used.put(id, ticks);
	}

	// ------------------------------------------------------------------ playing

	private static void tick(Minecraft mc) {
		boolean on = Config.get().packAnimations;
		if (!on && playing) for (Animation a : animations) if (a.film == null) restore(mc, a.target);
		playing = on;
		if (animations.isEmpty()) return;
		ticks++;
		for (Animation a : animations) {
			// The packed ones are Animated Inventory's, which has its own switch.
			if (!on && a.film == null) continue;
			boolean sprite = sprite(a.target) != null;
			if (!sprite && watched && ticks - used.getOrDefault(a.target, -100) > 3) continue;
			try {
				play(mc, a);
			} catch (RuntimeException e) {
				Zenith.LOG.warn("Stopped the animated texture {}", a.file, e);
				List<Animation> rest = new ArrayList<>(animations);
				rest.remove(a);
				a.close();
				animations = rest;
				return;
			}
		}
	}

	private static void play(Minecraft mc, Animation a) {
		if (a.film != null) {
			roll(mc, a);
			return;
		}
		int at = ticks % a.length, step = 0;
		while (at >= a.steps.get(step).ticks) at -= a.steps.get(step++).ticks;
		Step now = a.steps.get(step), next = a.steps.get((step + 1) % a.steps.size());
		boolean mix = a.blend && at > 0 && next.frame != now.frame;
		int showing = mix ? step * 100_000 + at + 100_000 : -1 - now.frame;
		Spot spot = spot(mc, a.target);
		if (spot == null || spot.texture == a.painted && showing == a.shown) return;
		// The part of the frame that fits on the texture.
		int w = Math.min(a.w, spot.w - a.x), h = Math.min(a.h, spot.h - a.y);
		if (w <= 0 || h <= 0) return;
		NativeImage from = a.strip;
		int top = now.frame * a.h;
		if (mix) {
			if (a.mixed == null) a.mixed = new NativeImage(a.w, a.h, false);
			blend(a.strip, top, next.frame * a.h, at * 256 / now.ticks, a.mixed);
			from = a.mixed;
			top = 0;
		}
		RenderSystem.getDevice().createCommandEncoder().writeToTexture(spot.texture, from, 0, 0, spot.x + a.x, spot.y + a.y, w, h, 0, top);
		a.painted = spot.texture;
		a.shown = showing;
	}

	/** Shows the packed frame that's ready, and starts on the one for the next tick. */
	private static void roll(Minecraft mc, Animation a) {
		NativeImage frame = a.film.ready();
		if (frame != null) {
			Spot spot = spot(mc, a.target);
			if (spot == null) return;
			int w = Math.min(a.w, spot.w - a.x), h = Math.min(a.h, spot.h - a.y);
			if (w > 0 && h > 0) RenderSystem.getDevice().createCommandEncoder().writeToTexture(spot.texture, frame, 0, 0, spot.x + a.x, spot.y + a.y, w, h, 0, 0);
		}
		int at = (ticks + 1) % a.length, step = 0;
		while (at >= a.steps.get(step).ticks) at -= a.steps.get(step++).ticks;
		a.film.next(a.steps.get(step).frame);
	}

	/** Between two frames, {@code by} of 256 toward the second. See-through pixels don't darken the ones beside them. */
	private static void blend(NativeImage strip, int first, int second, int by, NativeImage out) {
		for (int y = 0; y < out.getHeight(); y++) for (int x = 0; x < out.getWidth(); x++) out.setPixel(x, y, mix(strip.getPixel(x, first + y), strip.getPixel(x, second + y), by));
	}

	public static int mix(int a, int b, int by) {
		if (a == b) return a;
		int left = (a >>> 24) * (256 - by), right = (b >>> 24) * by, alpha = left + right;
		if (alpha == 0) return 0;
		int out = alpha >> 8 << 24;
		for (int shift = 0; shift <= 16; shift += 8) out |= (int) (((long) (a >> shift & 255) * left + (long) (b >> shift & 255) * right) / alpha) << shift;
		return out;
	}

	/** A texture as it's loaded now: the whole of one, or a menu icon's place on the sheet they share. */
	private record Spot(GpuTexture texture, int x, int y, int w, int h) {
	}

	private static Spot spot(Minecraft mc, Identifier target) {
		Identifier icon = sprite(target);
		if (icon == null) {
			// Looking it up ourselves doesn't count as someone drawing with it.
			looking = true;
			GpuTexture whole;
			try {
				whole = mc.getTextureManager().getTexture(target).getTexture();
			} finally {
				looking = false;
			}
			return new Spot(whole, 0, 0, whole.getWidth(0), whole.getHeight(0));
		}
		TextureAtlas atlas = mc.getAtlasManager().getAtlasOrThrow(AtlasIds.GUI);
		TextureAtlasSprite sprite = atlas.getSprite(icon);
		if (sprite == atlas.missingSprite()) return null;
		GpuTexture sheet = atlas.getTexture();
		return new Spot(sheet, Math.round(sprite.getU0() * sheet.getWidth(0)), Math.round(sprite.getV0() * sheet.getHeight(0)), sprite.contents().width(), sprite.contents().height());
	}

	/** The name of the menu icon a texture is, or null when it's a texture of its own. */
	private static Identifier sprite(Identifier texture) {
		String path = texture.getPath(), folder = "textures/gui/sprites/";
		return path.startsWith(folder) && path.endsWith(".png") ? texture.withPath(path.substring(folder.length(), path.length() - 4)) : null;
	}

	/** Puts a texture back as the pack drew it, for when this is switched off. */
	private static void restore(Minecraft mc, Identifier target) {
		for (Animation a : animations) if (a.target.equals(target)) a.shown = NEVER;
		Resource file = mc.getResourceManager().getResource(target).orElse(null);
		Spot spot = file == null ? null : spot(mc, target);
		if (spot == null) return;
		try (InputStream in = file.open(); NativeImage image = NativeImage.read(in)) {
			RenderSystem.getDevice().createCommandEncoder().writeToTexture(spot.texture, image, 0, 0, spot.x, spot.y, Math.min(spot.w, image.getWidth()), Math.min(spot.h, image.getHeight()), 0, 0);
		} catch (IOException | RuntimeException e) {
			Zenith.LOG.warn("Couldn't put back {}", target, e);
		}
	}

	// ------------------------------------------------------------------ reading packs

	private static List<Animation> load(ResourceManager resources) {
		List<Animation> out = new ArrayList<>();
		// Higher packs come later in this list.
		Map<String, Integer> order = new HashMap<>();
		resources.listPacks().forEach(p -> order.put(p.packId(), order.size()));
		for (String root : FOLDERS) {
			Map<Identifier, Resource> files = new TreeMap<>(resources.listResources(root + "/anim", id -> id.getPath().endsWith(".properties")));
			files.forEach((id, file) -> {
				try {
					Animation a = read(resources, order, root, id, file);
					if (a != null) out.add(a);
				} catch (IOException | RuntimeException e) {
					// One bad file never costs the others, or the pack.
					Zenith.LOG.warn("Skipped the animated texture {} in {}: {}", id, file.sourcePackId(), e.toString());
				}
			});
		}
		return out;
	}

	private static Animation read(ResourceManager resources, Map<String, Integer> order, String root, Identifier id, Resource file) throws IOException {
		Properties p = new Properties();
		try (Reader in = file.openAsReader()) {
			p.load(in);
		}
		Identifier from = path(id, root, need(p, "from")), to = path(id, root, need(p, "to"));
		if (ELSEWHERE && !from.getPath().endsWith(".frames")) return null;
		Resource strip = resources.getResource(from).orElseThrow(() -> new IOException("there's no " + from));
		Resource under = resources.getResource(to).orElse(null);
		if (under == null) return null;
		// A pack above this one has its own version of the texture: these frames were drawn for another.
		if (order.getOrDefault(under.sourcePackId(), 0) > order.getOrDefault(file.sourcePackId(), 0)) return null;
		if (to.getPath().startsWith("textures/block/") || to.getPath().startsWith("textures/item/")) throw new IOException("blocks and items are animated with .mcmeta files");
		int x = number(p, "x", 0), y = number(p, "y", 0), w = number(p, "w", 0), h = number(p, "h", 0);
		if (x < 0 || y < 0 || w < 1 || h < 1 || w > 8192 || h > 8192) throw new IOException("x, y, w and h don't make a place on the texture");
		boolean blend = "true".equalsIgnoreCase(p.getProperty("interpolate", "").trim());
		if (from.getPath().endsWith(".frames")) {
			Film film;
			try (InputStream in = strip.open()) {
				film = new Film(in, file.sourcePackId().startsWith("zenith/inventory/") && to.getPath().equals("textures/gui/container/inventory.png") && x == 0 && y == 0);
			}
			if (film.width != w || film.height != h) {
				film.close();
				throw new IOException("its frames are another size");
			}
			return new Animation(id, to, x, y, w, h, null, film, steps(p, film.count), false);
		}
		NativeImage image;
		try (InputStream in = strip.open()) {
			image = NativeImage.read(in);
		}
		try {
			int frames = Math.max(1, (int) Math.round((double) image.getHeight() * w / image.getWidth() / h));
			// Drawn at another size than the place it goes: made to fit.
			if (image.getWidth() != w || image.getHeight() < frames * h) {
				NativeImage fitted = new NativeImage(w, frames * h, false);
				for (int py = 0; py < frames * h; py++) for (int px = 0; px < w; px++)
					fitted.setPixel(px, py, image.getPixel(px * image.getWidth() / w, (int) ((long) py * image.getHeight() / (frames * h))));
				image.close();
				image = fitted;
			}
			return new Animation(id, to, x, y, w, h, image, null, steps(p, frames), blend);
		} catch (RuntimeException e) {
			image.close();
			throw e;
		}
	}

	/** The order the frames play in: the pack's own ({@code tile.N} and {@code duration.N}), or each from top to bottom. */
	public static List<Step> steps(Properties p, int frames) {
		int usual = Math.max(1, number(p, "duration", 1)), skip = number(p, "skip", -1);
		TreeMap<Integer, Integer> tiles = new TreeMap<>();
		for (String key : p.stringPropertyNames()) if (key.matches("tile\\.\\d{1,6}")) tiles.put(Integer.parseInt(key.substring(5)), number(p, key, 0));
		if (tiles.isEmpty()) for (int i = 0; i < frames; i++) tiles.put(i, i);
		List<Step> out = new ArrayList<>();
		tiles.forEach((n, frame) -> {
			if (frame >= 0 && frame < frames && frame != skip) out.add(new Step(frame, Math.clamp(number(p, "duration." + n, usual), 1, 1_000_000)));
		});
		return out.isEmpty() ? List.of(new Step(0, usual)) : out;
	}

	private static String need(Properties p, String key) throws IOException {
		String value = p.getProperty(key, "").trim();
		if (value.isEmpty()) throw new IOException("it has no \"" + key + "\"");
		return value;
	}

	private static int number(Properties p, String key, int otherwise) {
		try {
			return Integer.parseInt(p.getProperty(key, "").trim());
		} catch (NumberFormatException e) {
			return otherwise;
		}
	}

	/**
	 * Where a path in a pack's file leads: {@code ./} is the file's own folder, {@code ~/} the {@code optifine} folder,
	 * {@code name:} another namespace, {@code textures/} the game's textures, and anything else is from {@code optifine}.
	 */
	public static Identifier path(Identifier file, String root, String written) throws IOException {
		String path = written.replace('\\', '/'), space = "minecraft", at = file.getPath(), here = at.substring(0, at.lastIndexOf('/') + 1);
		if (path.startsWith("/")) path = path.substring(1);
		if (path.startsWith("assets/")) {
			String[] parts = path.split("/", 3);
			if (parts.length < 3) throw new IOException("\"" + written + "\" isn't a file");
			space = parts[1];
			path = parts[2];
		} else if (path.startsWith("./") || path.startsWith("../")) {
			space = file.getNamespace();
			path = here + path;
		} else if (path.startsWith("~/")) path = root + path.substring(1);
		else if (path.indexOf(':') > 0) {
			space = path.substring(0, path.indexOf(':'));
			path = path.substring(path.indexOf(':') + 1);
		} else if (!path.startsWith("textures/") && !path.startsWith("optifine/") && !path.startsWith("mcpatcher/")) path = root + "/" + path;
		List<String> clean = new ArrayList<>();
		for (String part : Arrays.asList(path.split("/"))) {
			if (part.equals("..")) {
				if (!clean.isEmpty()) clean.removeLast();
			} else if (!part.isEmpty() && !part.equals(".")) clean.add(part);
		}
		path = String.join("/", clean);
		if (!path.endsWith(".png") && !path.endsWith(".frames")) path += ".png";
		Identifier id = Identifier.tryBuild(space, path);
		if (id == null) throw new IOException("\"" + written + "\" has letters a pack can't use (only a-z, 0-9, _, - and . work)");
		return id;
	}
}
