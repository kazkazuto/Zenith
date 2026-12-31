package dev.zenith.feature.dungeon;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.World;
import dev.zenith.feature.Panel;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Livid fight: the glass or wool in the arena's ceiling takes the real one's color. It's boxed, and the fakes can
 * be taken off your screen altogether.
 */
public final class LividHighlight extends Panel {
	private record Shade(String name, char code, int rgb) {
	}

	private static final Shade[] SHADES = {new Shade("Vendetta", 'f', 0xFFFFFF), new Shade("Crossed", 'd', 0xFF55FF), new Shade("Hockey", 'c', 0xFF5555),
			new Shade("Doctor", '7', 0xAAAAAA), new Shade("Frog", '2', 0x00AA00), new Shade("Smile", 'a', 0x55FF55),
			new Shade("Scream", '9', 0x5555FF), new Shade("Purple", '5', 0xAA00AA), new Shade("Arcade", 'e', 0xFFFF55)};
	private static final Pattern LABEL = Pattern.compile("^[﴾\\s]*(?:(vendetta|crossed|hockey|doctor|frog|smile|scream|purple|arcade)\\s+)?livid[\\s﴿0-9.,/kmb❤♥hp%+−-]*$", Pattern.CASE_INSENSITIVE);
	/** Ceiling dyes, in the order of the shades; pink and light gray go with Crossed and Doctor. */
	private static final String[] DYES = {"white", "magenta", "red", "gray", "green", "lime", "blue", "purple", "yellow", "pink", "light_gray"};
	private static final int ARENA_X = 1005, ARENA_Z = 42;

	private static LividHighlight instance;

	private final BoolSetting tracer = add(new BoolSetting("tracer", "Line to the real one", "A line from you to the real Livid.", true));
	private final BoolSetting hide = add(new BoolSetting("hideFakes", "Hide the fake Livids", "Stops drawing the fakes and their name tags.", true));
	private final BoolSetting walls = add(new BoolSetting("throughWalls", "Through walls", "Keep the box visible behind the scenery.", true));

	private final Set<Integer> fakes = new HashSet<>();
	private Entity target;
	private Shade real;
	private boolean fight;
	private int ticks;

	public LividHighlight() {
		super("lividHighlight", "Livid Highlight", "Marks the real Livid and hides the fakes.", Category.DUNGEONS, true, 0.45f, 0.12f);
		instance = this;
	}

	/** Whether this is a fake Livid, or a fake's name tag, to leave off the screen. */
	public static boolean hidden(Entity e) {
		return instance != null && instance.enabled() && !instance.fakes.isEmpty() && instance.hide.on() && instance.fakes.contains(e.getId());
	}

	@Override
	public void init() {
		super.init();
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		World.paintFrame(this::paint);
	}

	private void paint() {
		if (!enabled() || target == null || !target.isAlive()) return;
		int c = 0xFF000000 | real.rgb();
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
		var box = target.getBoundingBox().move(target.getPosition(partial).subtract(target.position())).inflate(.07);
		World.box(box, c, true, true, walls.on());
		if (tracer.on()) World.tracer(box.getCenter(), c);
	}

	private void clear() {
		fakes.clear();
		target = null;
		real = null;
		fight = false;
	}

	private static Shade shade(Component label) {
		if (label == null) return null;
		String raw = label.getString();
		Matcher m = LABEL.matcher(raw.replaceAll("§.", "").strip());
		if (!m.matches()) return null;
		if (m.group(1) != null) for (Shade s : SHADES) if (s.name().equalsIgnoreCase(m.group(1))) return s;
		// Otherwise the color of the word itself says which one it is.
		Shade found = null;
		int end = raw.toLowerCase(Locale.ROOT).indexOf("livid");
		for (int i = 0; i + 1 < end; i++) {
			if (raw.charAt(i) != '§') continue;
			char code = Character.toLowerCase(raw.charAt(++i));
			for (Shade s : SHADES) if (s.code() == code) found = s;
		}
		if (found != null) return found;
		Integer styled = label.visit((style, text) -> text.toLowerCase(Locale.ROOT).contains("livid") && style.getColor() != null
				? Optional.of(style.getColor().getValue()) : Optional.<Integer>empty(), Style.EMPTY).orElse(null);
		if (styled != null) for (Shade s : SHADES) if (s.rgb() == (styled & 0xFFFFFF)) return s;
		return null;
	}

	private static Shade ceiling(Minecraft mc) {
		for (int radius = 0; radius <= 2; radius++)
			for (int dx = -radius; dx <= radius; dx++)
				for (int dz = -radius; dz <= radius; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
					for (int y = 108; y <= 112; y++) {
						var block = mc.level.getBlockState(new BlockPos(ARENA_X + dx, y, ARENA_Z + dz)).getBlock();
						Identifier id = BuiltInRegistries.BLOCK.getKey(block);
						String path = id.getPath();
						for (int i = 0; i < DYES.length; i++)
							if (path.equals(DYES[i] + "_wool") || path.equals(DYES[i] + "_stained_glass") || path.equals(DYES[i] + "_stained_glass_pane"))
								return SHADES[i < SHADES.length ? i : i == 9 ? 1 : 3];
					}
				}
		return null;
	}

	private void tick(Minecraft mc) {
		if (++ticks % 4 != 0) return;
		if (!enabled() || mc.level == null || mc.player == null || !Area.inDungeon()
				|| Math.abs(mc.player.getX() - ARENA_X) > 64 || Math.abs(mc.player.getZ() - ARENA_Z) > 64) {
			clear();
			return;
		}
		Map<Entity, Shade> bodies = new HashMap<>();
		List<Entity> labels = new ArrayList<>(), plain = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e == mc.player || !e.isAlive() || e.distanceToSqr(mc.player) > 48 * 48) continue;
			if (e instanceof LivingEntity body && !(body instanceof ArmorStand)) {
				Shade s = shade(body.getCustomName() != null ? body.getCustomName() : body.getName());
				if (s != null) bodies.put(body, s);
				else plain.add(body);
			} else {
				Component label = e instanceof Display.TextDisplay d ? d.getText() : e.getCustomName();
				if (shade(label) != null) labels.add(e);
			}
		}
		// A name floating over a body names that body.
		Map<Entity, Entity> tagged = new HashMap<>();
		for (Entity tag : labels) {
			Entity under = null;
			double best = 2.25;
			List<Entity> all = new ArrayList<>(plain);
			all.addAll(bodies.keySet());
			for (Entity body : all) {
				double dx = tag.getX() - body.getX(), dz = tag.getZ() - body.getZ(), dy = tag.getY() - body.getY(), sq = dx * dx + dz * dz;
				if (dy < 0 || dy > 4 || sq >= best) continue;
				best = sq;
				under = body;
			}
			if (under == null) continue;
			Component label = tag instanceof Display.TextDisplay d ? d.getText() : tag.getCustomName();
			bodies.put(under, shade(label));
			tagged.put(tag, under);
		}
		if (bodies.values().stream().distinct().limit(2).count() >= 2) fight = true;
		fakes.clear();
		target = null;
		real = fight ? ceiling(mc) : null;
		if (real == null) return;
		List<Entity> matches = bodies.entrySet().stream().filter(e -> e.getValue() == real).map(Map.Entry::getKey).toList();
		// Two of the same color: no telling, so nothing is marked or hidden.
		if (matches.size() != 1) return;
		target = matches.getFirst();
		bodies.keySet().forEach(e -> {
			if (e != target) fakes.add(e.getId());
		});
		tagged.forEach((tag, body) -> {
			if (body != target) fakes.add(tag.getId());
		});
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("Real one", "Crossed", 0xFFFF55FF));
		return target == null ? List.of() : List.of(new Row("Real one", real.name(), 0xFF000000 | real.rgb()));
	}
}
