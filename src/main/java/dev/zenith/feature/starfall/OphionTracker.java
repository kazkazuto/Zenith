package dev.zenith.feature.starfall;

import dev.zenith.Zenith;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.core.World;
import dev.zenith.feature.mining.StarfallTrail;
import dev.zenith.mixin.BossBarAccess;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Anim;
import dev.zenith.ui.Hud;
import dev.zenith.ui.StarfallArt;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * Where Ophion is, seen through blocks. It has no mob or name of its own: it's about eighty item displays that all sit
 * on one spot and are drawn around it, so that spot is followed, and only while Ophion's boss bar is up, since other
 * dragons are built from the same models.
 */
public final class OphionTracker extends Feature {
	private static final String MODEL = "mineral_dragon/";
	private static final Pattern CALLED = Pattern.compile("^✦ OPHION, THE WORLD SERPENT descends at (\\w{1,16})'s call!");
	/** The model's pieces from the tip of the tail, through the body, to the head. */
	private static final int[] SPINE = {28, 27, 26, 25, 24, 23, 22, 21, 20, 19, 18, 17, 1, 2, 3, 4, 5, 6, 7};
	private static final int CHEST = 1, FEWEST = 8;
	/** The bar can be a moment late after the call, and blinks out when it changes phase. */
	private static final long CALL_LASTS = 20_000, BAR_GRACE = 5_000;

	private final BoolSetting tag = add(new BoolSetting("tag", "Marker", "Its name and distance over it, seen through blocks. When it's out of view, its last seen spot is marked.", true));
	private final IntSetting tagSize = add(new IntSetting("tagSize", "Marker size", "How big the marker is.", 100, 60, 180, "%").under(tag));
	private final BoolSetting body = add(new BoolSetting("body", "Body line", "A line from its head to its tail, seen through blocks.", true));
	private final BoolSetting direction = add(new BoolSetting("direction", "Direction arrow", "An arrow and the shortest turn to Ophion. Move it in Edit HUD.", true));
	private final ColorSetting color = add(new ColorSetting("color", "Color", "The color of the marker, line and arrow.", 0xFF6CF6FF));

	/** Its pieces by their number in the model. */
	private Map<Integer, Display.ItemDisplay> parts = Map.of();
	private Vec3 last;
	private long seenAt, barAt, calledAt;
	private Object level;
	private int ticks;

	public OphionTracker() {
		super("ophionTracker", "Ophion Tracker", "Shows where Ophion is through blocks, with an arrow that points to it.", Category.MINING, true);
	}

	@Override
	public void init() {
		Chat.listen(line -> {
			String text = line.text().strip();
			if (text.startsWith("✦ OPHION, THE WORLD SERPENT HAS FALLEN")) forget();
			var called = CALLED.matcher(text);
			if (called.find()) called(called.group(1));
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> forget());
		World.paintFrame(this::line);
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(Zenith.ID, "ophion_marker"), (g, delta) -> marker(g));
		Hud.register(new Arrow());
	}

	private void forget() {
		parts = Map.of();
		last = null;
		seenAt = barAt = calledAt = 0;
	}

	/** It lands by whoever woke it, so their spot is marked until Ophion itself is in view. */
	private void called(String name) {
		Minecraft mc = Minecraft.getInstance();
		forget();
		if (mc.level == null) return;
		calledAt = System.currentTimeMillis();
		for (var player : mc.level.players())
			if (player.getGameProfile().name().equals(name)) last = player.position();
	}

	private static boolean bar(Minecraft mc) {
		for (var event : ((BossBarAccess) mc.gui.getBossOverlay()).zenith$events().values())
			if (Text.plain(event.getName()).contains("Ophion, the World Serpent")) return true;
		return false;
	}

	private void tick(Minecraft mc) {
		if (level != mc.level) {
			level = mc.level;
			forget();
		}
		if (!enabled() || mc.level == null || mc.player == null) {
			if (last != null || !parts.isEmpty()) forget();
			return;
		}
		long now = System.currentTimeMillis();
		if (bar(mc)) barAt = now;
		if (now - barAt > BAR_GRACE && now - calledAt > CALL_LASTS) {
			if (last != null || !parts.isEmpty()) forget();
			return;
		}
		var chest = parts.get(CHEST);
		if (!parts.isEmpty() && (chest == null || chest.isRemoved())) parts = Map.of();
		if (++ticks % 5 == 0 && parts.isEmpty() && now - barAt <= BAR_GRACE) parts = find(mc);
		if (parts.isEmpty()) return;
		last = middle(1);
		seenAt = now;
	}

	private static int number(Entity e) {
		if (!(e instanceof Display.ItemDisplay d)) return -1;
		var model = d.getItemStack().get(DataComponents.ITEM_MODEL);
		if (model == null) return -1;
		String path = model.getPath();
		int at = path.indexOf(MODEL);
		if (at < 0) return -1;
		try {
			return Integer.parseInt(path.substring(at + MODEL.length()));
		} catch (NumberFormatException e2) {
			return -1;
		}
	}

	/** The pieces that share one spot. With two such creatures about, the one nearest where Ophion last was. */
	private Map<Integer, Display.ItemDisplay> find(Minecraft mc) {
		Map<Vec3, Map<Integer, Display.ItemDisplay>> spots = new HashMap<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			int number = number(e);
			if (number < 0) continue;
			var display = (Display.ItemDisplay) e;
			// Pieces can be a step apart while it flies.
			Vec3 near = spots.keySet().stream().filter(v -> v.distanceToSqr(e.position()) < 16).findFirst().orElse(e.position());
			spots.computeIfAbsent(near, v -> new TreeMap<>()).putIfAbsent(number, display);
		}
		Vec3 from = last == null ? mc.player.position() : last;
		return spots.entrySet().stream().filter(s -> s.getValue().size() >= FEWEST && s.getValue().containsKey(CHEST))
				.min(java.util.Comparator.comparingDouble(s -> s.getKey().distanceToSqr(from))).map(Map.Entry::getValue).orElse(Map.of());
	}

	/** Where a piece is drawn: the shared spot, moved by the piece's own offset. */
	private static Vec3 drawn(Display.ItemDisplay part, float partial) {
		Vec3 at = part.getPosition(partial);
		var state = part.renderState();
		if (state == null) return at;
		var move = state.transformation().get(part.calculateInterpolationProgress(partial)).translation();
		return at.add(move.x(), move.y(), move.z());
	}

	private Vec3 middle(float partial) {
		var chest = parts.get(CHEST);
		return chest == null ? last : drawn(chest, partial);
	}

	private boolean live() {
		return !parts.isEmpty();
	}

	/** Its place now, else the last one known; null when there's nothing to point at. */
	public Vec3 place() {
		return enabled() ? last : null;
	}

	/** Whether it's in view now, instead of only remembered. */
	public boolean seen() {
		return enabled() && live();
	}

	/** Its line in this frame, from the tail to the head. */
	public List<Vec3> shape(float partial) {
		List<Vec3> out = new ArrayList<>();
		for (int number : SPINE) {
			var part = parts.get(number);
			if (part != null && !part.isRemoved()) out.add(drawn(part, partial));
		}
		return out;
	}

	private static float partial() {
		return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
	}

	private void line() {
		if (!enabled() || last == null) return;
		int argb = color.argb();
		if (!live()) {
			if (tag.on()) StarfallTrail.beacon(last, Anim.withAlpha(argb, .6f));
			return;
		}
		if (!body.on()) return;
		var points = shape(partial());
		for (int i = 1; i < points.size(); i++) {
			World.line(points.get(i - 1), points.get(i), Anim.withAlpha(argb, .28f), 9, true);
			World.line(points.get(i - 1), points.get(i), argb, 3, true);
		}
	}

	private String name() {
		if (live()) return "Ophion";
		return seenAt == 0 ? "Ophion called here" : "Ophion last seen";
	}

	private void marker(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || !tag.on() || last == null || mc.player == null || mc.options.hideGui) return;
		Vec3 at = live() ? middle(partial()) : last;
		float[] screen = Starfall.onScreen(g, at.add(0, 2.5, 0));
		if (screen == null) return;
		String away = Math.round(mc.player.position().distanceTo(at)) + "m";
		if (!live() && seenAt != 0) away += " · " + Math.max(0, (System.currentTimeMillis() - seenAt) / 1000) + "s ago";
		StarfallArt.mark(g, mc.font, screen[0], screen[1], name(), away, color.argb(), tagSize.get() / 100f);
	}

	private final class Arrow implements Hud.PreparedElement {
		public String id() { return "ophionDirection"; }
		public String name() { return "Ophion Direction"; }
		public float defaultX() { return .5f; }
		public float defaultY() { return .44f; }
		public boolean centered() { return true; }
		public boolean switchedOn() { return enabled() && direction.on(); }

		public Hud.Layout prepare(boolean sample) {
			if (!sample && (!switchedOn() || last == null)) return null;
			var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
			Vec3 delta = sample || last == null ? new Vec3(-18, 6, 14) : (live() ? middle(partial()) : last).subtract(camera.position());
			return StarfallTrail.arrow(this, delta, sample ? 0 : camera.yRot(), sample ? "Ophion" : OphionTracker.this.name(), color.argb());
		}
	}
}
