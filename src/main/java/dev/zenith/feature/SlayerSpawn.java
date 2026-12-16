package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.Particles;
import dev.zenith.core.World;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * An alert when your slayer boss starts spawning, and a marker on the ground where it will appear. The server sends no
 * position for it, but right after the warning it throws a burst of enchant, portal and witch particles over the spot,
 * so the marker goes to the middle of the thickest place where all three land together.
 */
public final class SlayerSpawn extends Feature {
	private static final Pattern SPAWNING = Pattern.compile("^\\W*SLAYER BOSS SPAWNING");
	private static final Pattern OVER = Pattern.compile("^\\W*(?:NICE! SLAYER BOSS SLAIN|SLAYER QUEST FAILED|Slayer quest cancelled)");
	private static final List<String> BURST = List.of("minecraft:enchant", "minecraft:portal", "minecraft:witch");

	/** How long after the warning particles still count, when the spot is first worked out, and when it's given up. */
	private static final long WINDOW_MS = 150, SETTLE_MS = 35, GIVE_UP_MS = 220;
	/** From the warning to the boss appearing, and how long the marker takes to fade after that. */
	private static final long SPAWN_MS = 1300, FADE_MS = 250;

	private record Sample(int type, double x, double y, double z) {
	}

	private final BoolSetting alert = add(new BoolSetting("alert", "Spawn alert", "A message under your crosshair and a ping when your slayer boss starts spawning.", true));
	private final BoolSetting marker = add(new BoolSetting("marker", "Spawn marker", "A ring and a countdown on the ground where the boss will appear.", true));
	private final BoolSetting clearView = add(new BoolSetting("hideParticles", "Hide spawn particles", "Keeps the spawn burst from covering the marker.", true));
	private final BoolSetting walls = add(new BoolSetting("throughWalls", "Through walls", "Show the marker even when something is in the way.", true));
	private final ColorSetting color = add(new ColorSetting("color", "Marker color", "The color of the ring, the beam and the countdown.", 0xFF55FFFF));
	private final BoolSetting rgb = add(new BoolSetting("rgb", "RGB marker", "A moving rainbow marker instead of that color.", false));

	private final List<Sample> samples = new ArrayList<>();
	private long warnedAt, spotAt;
	private Vec3 spot;
	private Object level;

	public SlayerSpawn() {
		super("slayerSpawn", "Slayer Spawn Marker", "An alert when your slayer boss starts spawning, and a marker where it will appear.", Category.TRACKERS, true);
	}

	@Override
	public void init() {
		Chat.listen(l -> {
			if (!enabled()) return;
			for (String raw : l.text().split("\\R")) {
				String line = raw.trim();
				if (SPAWNING.matcher(line).find()) spawning();
				else if (OVER.matcher(line).find()) clear();
			}
		});
		Particles.register(this::particle);
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		World.paint(this::paint);
	}

	private void spawning() {
		Minecraft mc = Minecraft.getInstance();
		clear();
		level = mc.level;
		if (marker.on()) warnedAt = System.currentTimeMillis();
		if (!alert.on() || mc.player == null) return;
		mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1.6f);
		mc.gui.setTimes(3, 30, 8);
		mc.gui.setSubtitle(Component.literal("§7spawning"));
		mc.gui.setTitle(Component.literal("SLAYER BOSS").withColor(0xAA3344));
	}

	private void clear() {
		samples.clear();
		warnedAt = 0;
		spot = null;
	}

	/** Watches the burst to find the spot, and hides it from around the marker. */
	private boolean particle(ParticleOptions particle, double x, double y, double z) {
		if (!enabled() || (warnedAt == 0 && spot == null)) return false;
		int type = BURST.indexOf(String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(particle.getType())));
		var player = Minecraft.getInstance().player;
		if (type < 0 || player == null || player.distanceToSqr(x, y, z) > 900) return false;
		boolean finding = warnedAt != 0 && System.currentTimeMillis() - warnedAt <= WINDOW_MS;
		if (finding && samples.size() < 384) samples.add(new Sample(type, x, y, z));
		if (!clearView.on()) return false;
		if (finding) return true;
		return spot != null && (x - spot.x) * (x - spot.x) + (z - spot.z) * (z - spot.z) <= 7.84 && Math.abs(y - spot.y) <= 3.5;
	}

	private void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			clear();
			return;
		}
		if (mc.level == null) return;
		long now = System.currentTimeMillis();
		if (warnedAt != 0 && now - warnedAt >= SETTLE_MS) {
			Vec3 found = densest();
			if (found != null) {
				spot = found;
				spotAt = warnedAt;
			}
			if (found != null || now - warnedAt > GIVE_UP_MS) {
				warnedAt = 0;
				samples.clear();
			}
		}
		if (spot != null && (now - spotAt > SPAWN_MS + FADE_MS || arrived(mc))) spot = null;
	}

	/** The middle of the most crowded spot that has at least a few of each of the three particles. */
	private Vec3 densest() {
		Vec3 best = null;
		int most = 11;
		for (Sample s : samples) {
			int[] kinds = new int[3];
			int n = 0;
			double x = 0, y = 0, z = 0;
			for (Sample o : samples) {
				double dx = o.x - s.x, dz = o.z - s.z;
				if (dx * dx + dz * dz > 5.29 || Math.abs(o.y - s.y) > 2.5) continue;
				kinds[o.type]++;
				n++;
				x += o.x;
				y += o.y;
				z += o.z;
			}
			if (n > most && kinds[0] >= 3 && kinds[1] >= 3 && kinds[2] >= 3) {
				most = n;
				// The burst is centred about a block above the ground.
				best = new Vec3(x / n, Math.round(y / n - 1), z / n);
			}
		}
		return best;
	}

	private boolean arrived(Minecraft mc) {
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.distanceToSqr(spot) > 9) continue;
			String name = e instanceof Display.TextDisplay t ? t.getText().getString()
					: e.getCustomName() == null ? "" : e.getCustomName().getString();
			if (name.contains("Horror") || name.contains("Seraph")) return true;
		}
		return false;
	}

	private void paint() {
		if (!enabled() || !marker.on() || spot == null) return;
		long age = System.currentTimeMillis() - spotAt;
		double fade = age <= SPAWN_MS ? 1 : Math.max(0, 1 - (age - SPAWN_MS) / (double) FADE_MS);
		double left = Math.max(0, 1 - age / (double) SPAWN_MS);
		int argb = ((int) (255 * fade) << 24) | (color.argb() & 0x00FFFFFF);
		int white = ((int) (255 * fade) << 24) | 0x00FFFFFF;
		// With RGB on every part takes its color from the rainbow, by how far round or up it is.
		Shade main = rgb.on() ? at -> rainbow(at, fade) : at -> argb;
		Shade timer = rgb.on() ? at -> rainbow(at + 0.5, fade) : at -> white;
		boolean through = walls.on();
		Vec3 base = spot.add(0, 0.04, 0);

		// The outer ring stays; the inner one empties as the boss gets closer.
		arc(base, 1.15, 1, main, 3f, through);
		arc(base, 0.85, left, timer, 5f, through);
		// Corner brackets.
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sz = -1; sz <= 1; sz += 2) {
				Vec3 corner = base.add(sx * 1.35, 0, sz * 1.35);
				int tint = main.at(Math.atan2(sx, -sz) / (Math.PI * 2));
				World.line(corner, corner.add(-sx * 0.45, 0, 0), tint, 3f, through);
				World.line(corner, corner.add(0, 0, -sz * 0.45), tint, 3f, through);
			}
		}
		// A thin beam with a diamond on top.
		Vec3 top = base.add(0, 2.4, 0);
		for (int i = 0; i < 8; i++) World.line(base.lerp(top, i / 8.0), base.lerp(top, (i + 1) / 8.0), main.at(i / 8.0), 2f, through);
		Vec3 low = top, high = top.add(0, 0.5, 0), mid = top.add(0, 0.25, 0);
		Vec3[] sides = {new Vec3(0.18, 0, 0), new Vec3(-0.18, 0, 0), new Vec3(0, 0, 0.18), new Vec3(0, 0, -0.18)};
		for (int i = 0; i < sides.length; i++) {
			World.line(low, mid.add(sides[i]), main.at(i / 4.0), 2f, through);
			World.line(mid.add(sides[i]), high, main.at(i / 4.0 + 0.125), 2f, through);
		}
		if (left > 0) World.text(base.add(0, 1.4, 0), String.format(java.util.Locale.ROOT, "Boss in %.1fs", left * SPAWN_MS / 1000), timer.at(0));
	}

	/** The color of a part of the marker, by its place on it (1 is once round). */
	private interface Shade {
		int at(double place);
	}

	/** The rainbow at this place, flowing round once every two seconds. */
	private static int rainbow(double place, double fade) {
		double hue = place + System.currentTimeMillis() % 2000 / 2000.0;
		return ((int) (255 * fade) << 24) | (java.awt.Color.HSBtoRGB((float) (hue - Math.floor(hue)), 0.8f, 1f) & 0x00FFFFFF);
	}

	/** Part of a flat circle, this much of the way round. */
	private static void arc(Vec3 middle, double radius, double share, Shade shade, float width, boolean through) {
		int steps = 40, drawn = (int) Math.ceil(steps * share);
		Vec3 last = middle.add(0, 0, -radius);
		for (int i = 1; i <= drawn; i++) {
			double a = Math.PI * 2 * Math.min(share, i / (double) steps);
			Vec3 next = middle.add(Math.sin(a) * radius, 0, -Math.cos(a) * radius);
			World.line(last, next, shade.at(i / (double) steps), width, through);
			last = next;
		}
	}
}
