package dev.zenith.feature.mining;

import dev.zenith.Zenith;
import dev.zenith.core.Area;
import dev.zenith.core.Entities;
import dev.zenith.feature.Waypoints;
import dev.zenith.feature.rift.Rift;
import dev.zenith.ui.Quads;
import dev.zenith.ui.Toasts;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Hud;
import dev.zenith.ui.HudStyle;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.function.DoubleToIntFunction;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Finding your way round a wormhole. Breadcrumbs follow where you've walked and turn a tunnel red once you've backed
 * out of it; the map fills in, a layer at a time, with what has been in front of you. Nothing is read through walls.
 */
public final class WormholeExplorer extends Feature implements Hud.Element {
	/** Blocks in one layer of the map, top to bottom. */
	static final int LAYER = 8;
	private static final byte OPEN = 1, WALL = 2, CRYSTAL = 3;
	private static final int SIZE = 128;

	private final BoolSetting crumbs = add(new BoolSetting("crumbs", "Breadcrumbs", "The path you've walked, dead ends in red.", true));
	private final BoolSetting map = add(new BoolSetting("map", "Map", "A map of what you've seen, on a panel you can move.", true));
	private final IntSetting zoom = add(new IntSetting("zoom", "Map zoom", "Pixels to a block.", 2, 1, 4, "x"));

	enum Kind {
		FLAG("Flag", 0xFF67E8F9), CRYSTAL("Crystal", 0xFFE879F9), EXIT("Exit", 0xFF5CE65C), DANGER("Danger", 0xFFFF4D4D);

		final String label;
		final int color;

		Kind(String label, int color) {
			this.label = label;
			this.color = color;
		}
	}

	record Flag(Kind kind, String name, Vec3 at) {
		String label() {
			return name.isEmpty() ? kind.label : name;
		}
	}

	private final BoolSetting spawnAlert = add(new BoolSetting("spawnAlert", "Wormhole pop-up", "A pop-up and a chime when a wormhole opens near you.", true));
	final List<Flag> flags = new ArrayList<>();
	private final Set<Integer> announced = new HashSet<>();
	private long enteredAt, alertedAt;
	/** The rift's clock has been up since you came in, and for how many ticks it's been missing. */
	private boolean hadClock;
	private int noClock;
	private final Trail trail = new Trail();
	/** Per layer, what's known of each column. */
	private final Map<Integer, Map<Long, Byte>> layers = new HashMap<>();
	private Object level;
	private boolean entered;
	private static WormholeExplorer instance;

	/** Whether you're in a wormhole, as far as can be told. */
	static boolean inside() {
		if (instance != null && instance.entered) return true;
		for (String line : Area.sidebar()) {
			String area = line.toLowerCase(Locale.ROOT).replaceAll("^[^a-z]+", "");
			if (area.startsWith("wormhole") && area.indexOf(':') < 0) return true;
		}
		return false;
	}
	private Vec3 last;
	private int ticks;

	public WormholeExplorer() {
		super("wormholeExplorer", "Wormhole Map", "Breadcrumbs that mark dead ends, and a map that fills in as you explore.", Category.MINING, true);
		instance = this;
		add(new ActionSetting("clear", "Clear", "Forget this wormhole's trail and map.", "Clear", this::clear));
	}

	@Override
	public void init() {
		Hud.register(this);
		Chat.listen(l -> {
			String t = l.text().trim();
			if (Chat.fromPlayer(t)) return;
			// What the server says as you arrive in a cave.
			if (t.startsWith("Return Portal • Walk into") || t.startsWith("Shatter the core in")) {
				clear();
				entered = true;
				enteredAt = Util.getMillis();
				hadClock = false;
				noClock = 0;
			} else if (t.startsWith("Opened a wormhole")) {
				opened();
			} else if (t.startsWith("WORMHOLE RUN •")) {
				entered = false;
				clear();
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		World.paint(this::paint);
	}

	private void clear() {
		trail.clear();
		layers.clear();
		flags.clear();
		last = null;
	}

	private void opened() {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || !spawnAlert.on() || mc.player == null || Util.getMillis() - alertedAt < 20_000) return;
		alertedAt = Util.getMillis();
		Toasts.show("§d◆ §fWormhole opened! §7Step in before it closes", 0xFFD84DFF);
		mc.player.playSound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 1f, 1.8f);
	}

	/** The label over a wormhole keeps its "Step in · closes in" line whatever its glitching title says. */
	private void watch(Minecraft mc) {
		for (Entity e : mc.level.entitiesForRendering()) {
			String name = Entities.name(e).toLowerCase(Locale.ROOT);
			if (name.contains("step in") && name.contains("closes in") && announced.add(e.getId())) opened();
		}
	}

	private boolean active() {
		if (!enabled()) return false;
		if (entered) return true;
		// A sidebar line naming the area, not one that only counts wormholes.
		for (String line : Area.sidebar()) {
			String area = line.toLowerCase(Locale.ROOT).replaceAll("^[^a-z]+", "");
			if (area.startsWith("wormhole") && area.indexOf(':') < 0) return true;
		}
		return false;
	}

	private void tick(Minecraft mc) {
		if (mc.level != level) {
			// The cave's arrival line can come just before its world does.
			level = mc.level;
			trail.clear();
			layers.clear();
			flags.clear();
			announced.clear();
			last = null;
			// A new world well after arriving: you're out.
			if (Util.getMillis() - enteredAt > 10_000) entered = false;
		}
		boolean open = false;
		while (Zenith.WORMHOLE_MAP_KEY.consumeClick()) open = true;
		if (mc.level == null || mc.player == null) return;
		if (++ticks % 10 == 0 && enabled()) watch(mc);
		if (entered) {
			// The rift's clock going away means you've left the rift.
			if (Rift.clock() != null) {
				hadClock = true;
				noClock = 0;
			} else if (hadClock && ++noClock > 100) {
				entered = false;
				clear();
			}
		}
		if (open) {
			if (active()) mc.setScreen(new WormholeMapScreen(this));
			else Toasts.show("§7The wormhole map only opens in a wormhole", false);
		}
		if (!active()) return;
		Vec3 at = mc.player.position();
		// Carried far off at once: you've left the cave.
		if (last != null && last.distanceTo(at) > 150) {
			entered = false;
			clear();
			return;
		}
		last = at;
		if (ticks % 2 != 0) return;
		trail.step(at);
		int layer = layer(at.y);
		mark(layer, BlockPos.containing(at).getX(), BlockPos.containing(at).getZ(), OPEN);
		if (map.on()) look(mc);
	}

	static int layer(double y) {
		return Math.floorDiv((int) Math.floor(y), LAYER);
	}

	private static long key(int x, int z) {
		return ((long) x << 32) | (z & 0xFFFFFFFFL);
	}

	private void mark(int layer, int x, int z, byte what) {
		Map<Long, Byte> cells = layers.computeIfAbsent(layer, k -> new HashMap<>());
		Byte had = cells.get(key(x, z));
		// A crystal stays marked; open ground is never drawn over by a wall seen at another height.
		if (had != null && (had == CRYSTAL || had == OPEN && what == WALL)) return;
		cells.put(key(x, z), what);
	}

	/** A spread of rays across the view, a different slice of it each time; what they cross and hit is now known. */
	private void look(Minecraft mc) {
		Vec3 eye = mc.player.getEyePosition();
		int phase = (ticks / 2) % 4;
		for (int i = -6; i <= 6; i++) {
			for (int j = -3; j <= 3; j++) {
				float yaw = mc.player.getYRot() + i * 8f + phase * 2f;
				float pitch = Math.clamp(mc.player.getXRot() + j * 9f + phase * 1.5f, -89f, 89f);
				Vec3 dir = Vec3.directionFromRotation(pitch, yaw);
				BlockHitResult hit = mc.level.clip(new ClipContext(eye, eye.add(dir.scale(32)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
				double reach = hit.getType() == HitResult.Type.MISS ? 32 : hit.getLocation().distanceTo(eye);
				for (double d = 1; d < reach - 0.5; d += 1) {
					Vec3 p = eye.add(dir.scale(d));
					mark(layer(p.y), (int) Math.floor(p.x), (int) Math.floor(p.z), OPEN);
				}
				if (hit.getType() == HitResult.Type.MISS) continue;
				BlockPos pos = hit.getBlockPos();
				mark(layer(pos.getY()), pos.getX(), pos.getZ(), crystal(mc.level.getBlockState(pos)) ? CRYSTAL : WALL);
			}
		}
	}

	/** Gemstones are built of the see-through, glittering blocks. */
	private static boolean crystal(BlockState state) {
		String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		return id.contains("amethyst") || id.contains("stained_glass");
	}

	private void paint() {
		if (!active()) return;
		for (Flag f : flags) Waypoints.mark(Minecraft.getInstance(), f.at(), f.label(), f.kind().color);
		if (!crumbs.on() || trail.points.size() < 2) return;
		boolean[] dead = trail.dead();
		Vec3 lift = new Vec3(0, 0.15, 0);
		for (int[] e : trail.edges) {
			int color = dead[e[0]] || dead[e[1]] ? 0xFFFF4D4D : 0xFF5CE65C;
			World.line(trail.points.get(e[0]).add(lift), trail.points.get(e[1]).add(lift), color, 3f, false);
		}
	}

	/** One layer's known blocks, {@code cols} by {@code rows} of them from the block at ({@code fromX}, {@code fromZ}). */
	void cells(GuiGraphicsExtractor g, int layer, int fromX, int fromZ, int cols, int rows, int z, int left, int top) {
		Map<Long, Byte> here = layers.getOrDefault(layer, Map.of());
		Quads q = new Quads();
		for (int row = 0; row < rows; row++) {
			// Runs of one kind are drawn as one bar.
			int start = 0;
			byte run = 0;
			for (int col = 0; col <= cols; col++) {
				byte v = col == cols ? 0 : here.getOrDefault(key(fromX + col, fromZ + row), (byte) 0);
				if (col < cols && v == run) continue;
				if (run != 0) {
					int color = run == OPEN ? 0xFF5A6070 : run == WALL ? 0xFFC9CDD8 : 0xFFE879F9;
					q.add(left + start * z, top + row * z, left + col * z, top + (row + 1) * z, color);
				}
				start = col;
				run = v;
			}
		}
		q.draw(g);
	}

	/** Your trail on one layer. */
	void dots(GuiGraphicsExtractor g, int layer, DoubleToIntFunction x, DoubleToIntFunction z, int size) {
		boolean[] dead = trail.dead();
		Quads q = new Quads();
		for (int i = 0; i < trail.points.size(); i++) {
			Vec3 p = trail.points.get(i);
			if (layer(p.y) != layer) continue;
			int px = x.applyAsInt(p.x), pz = z.applyAsInt(p.z);
			q.add(px, pz, px + size, pz + size, dead[i] ? 0xFFFF4D4D : 0xFF5CE65C);
		}
		q.draw(g);
	}

	List<Integer> layerList() {
		return new ArrayList<>(layers.keySet());
	}

	void flag(Kind kind, String name, Vec3 at) {
		flags.add(new Flag(kind, name.trim(), at));
	}

	@Override
	public String id() {
		return "wormholemap";
	}

	@Override
	public String name() {
		return "Wormhole map";
	}

	@Override
	public float defaultX() {
		return .8f;
	}

	@Override
	public float defaultY() {
		return .25f;
	}

	@Override
	public int[] size(boolean sample) {
		if (!sample && (!map.on() || !active())) return null;
		return new int[]{SIZE, SIZE + 14};
	}

	@Override
	public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		if (size(sample) == null) return;
		Minecraft mc = Minecraft.getInstance();
		HudStyle.panel(g, x, y, SIZE, SIZE + 14);
		Vec3 at = mc.player == null ? Vec3.ZERO : mc.player.position();
		int layer = layer(at.y), z = zoom.get();
		Draw.text(g, mc.font, "Layer " + layer + (layers.containsKey(layer + 1) ? " §a▲" : "") + (layers.containsKey(layer - 1) ? " §b▼" : ""),
				x + 6, y + 4, 0xFFFFFFFF);
		int left = x + 4, top = y + 14, span = SIZE - 8;
		int cells = span / z, fromX = (int) Math.floor(at.x) - cells / 2, fromZ = (int) Math.floor(at.z) - cells / 2;
		cells(g, layer, fromX, fromZ, cells, cells, z, left, top);
		g.enableScissor(left, top, left + cells * z, top + cells * z);
		dots(g, layer, wx -> left + ((int) Math.floor(wx) - fromX) * z, wz -> top + ((int) Math.floor(wz) - fromZ) * z, 2);
		for (Flag f : flags)
			if (layer(f.at().y) == layer) Draw.circle(g, left + ((int) Math.floor(f.at().x) - fromX) * z, top + ((int) Math.floor(f.at().z) - fromZ) * z, 3, f.kind().color);
		g.disableScissor();
		if (mc.player != null) {
			int cx = left + cells / 2 * z, cy = top + cells / 2 * z;
			Draw.circle(g, cx, cy, 3, 0xFFFFD84D);
			// A dot ahead shows which way you face.
			Vec3 dir = Vec3.directionFromRotation(0, mc.player.getYRot());
			Draw.rect(g, cx + (int) Math.round(dir.x * 6) - 1, cy + (int) Math.round(dir.z * 6) - 1, 2, 2, 0xFFFFD84D);
		}
	}
}
