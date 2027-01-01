package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Particles;
import dev.zenith.core.Sounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.util.Util;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Hides the Frozen and Glacial Scythe's trail and sounds, from anyone's scythe. Which particles and sounds count
 * are lists in its settings; {@code /z effects} lists the ones playing near you for a few seconds, each with a Hide
 * button that adds it. With "Beam as a line" on, the hidden particles of each tick are drawn as one thin line from
 * end to end instead, when they lie along one ({@link BeamLine}).
 */
public final class ScytheEffects {
	private static final long LISTEN_MS = 5_000;
	private static final double NEAR = 16, NEAR_LINE = 64;
	private static final int LINE_MS = 300, LINE_COLOR = 0xFFA8E4FF;

	/** What a scythe's shot is made of. Only hidden in a scythe's path, since other things use them too. */
	private static final Set<String> BEAM_ONLY = Set.of("minecraft:cloud", "minecraft:entity.firework_rocket.launch", "minecraft:snowflake", "minecraft:item_snowball", "minecraft:dust", "minecraft:white_smoke");

	private static long listenUntil;
	private static final Set<String> named = new LinkedHashSet<>();
	private static final List<double[]> hiddenAt = new ArrayList<>();

	private ScytheEffects() {
	}

	public static void init() {
		Particles.register((p, x, y, z) -> {
			String id = String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(p.getType()));
			heard("particle", id, x, y, z);
			Config c = Config.get();
			// The scythe's own particles are only hidden in a scythe's path (bosses use them too); anything else you list is hidden everywhere.
			boolean hide = c.scytheEffects && c.scytheHideParticles && listed(c.scytheParticles, id) && icy(p) && (!BEAM_ONLY.contains(id) || inBeam(x, y, z));
			if (hide && c.scytheLine && hiddenAt.size() < BeamLine.MAX_POINTS) hiddenAt.add(new double[]{x, y, z});
			return hide;
		});
		ClientTickEvents.END_CLIENT_TICK.register(ScytheEffects::aim);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (Util.getMillis() > listenUntil || mc.level == null || mc.player == null) return;
			for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
				if (e == mc.player || e instanceof net.minecraft.world.entity.player.Player || e.distanceToSqr(mc.player) > NEAR * NEAR) continue;
				heard("entity", String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())), e.getX(), e.getY(), e.getZ());
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (hiddenAt.isEmpty()) return;
			double[][] ends = BeamLine.ends(hiddenAt);
			hiddenAt.clear();
			if (ends == null || mc.player == null || mc.player.distanceToSqr(ends[0][0], ends[0][1], ends[0][2]) > NEAR_LINE * NEAR_LINE) return;
			try {
				Gizmos.line(new Vec3(ends[0][0], ends[0][1], ends[0][2]), new Vec3(ends[1][0], ends[1][1], ends[1][2]), LINE_COLOR, 2f)
						.persistForMillis(LINE_MS).fadeOut();
			} catch (IllegalStateException e) {
				// no gizmo collector open this tick: skip this beam
			}
		});
		Sounds.register((id, x, y, z) -> {
			heard("sound", id, x, y, z);
			Config c = Config.get();
			return c.scytheEffects && c.scytheHideSounds && listed(c.scytheSounds, id) && (!BEAM_ONLY.contains(id) || inBeam(x, y, z));
		});
	}

	private record Ray(java.util.UUID who, Vec3 from, Vec3 dir, long at) {
	}

	/** Where scythes have been pointed lately: the trail hangs in the air a moment after the player looks away. */
	private static final List<Ray> RAYS = new ArrayList<>();
	private static final long RAY_MS = 2500;
	private static final double REACH = 48, WIDE = 2.5;
	/** Two looks further apart than this are filled in between, or a quick turn leaves a gap the trail shows through. */
	private static final double SWEEP_STEP = Math.toRadians(3);

	private static void aim(Minecraft mc) {
		long now = Util.getMillis();
		RAYS.removeIf(r -> now - r.at > RAY_MS);
		if (mc.level == null) return;
		for (var p : mc.level.players()) {
			if (isScythe(p.getMainHandItem().getHoverName().getString())) RAYS.add(new Ray(p.getUUID(), p.getEyePosition(), p.getViewVector(1f), now));
		}
	}

	static boolean isScythe(String itemName) {
		String n = itemName.toLowerCase(Locale.ROOT);
		return n.contains("frozen scythe") || n.contains("glacial scythe");
	}

	private static boolean inBeam(double x, double y, double z) {
		Vec3 at = new Vec3(x, y, z);
		java.util.Map<java.util.UUID, Ray> last = new java.util.HashMap<>();
		for (Ray r : RAYS) {
			if (distance(at, r.from, r.dir, REACH) <= WIDE) return true;
			Ray before = last.put(r.who, r);
			if (before == null || r.at - before.at > 200) continue;
			double turned = Math.acos(Math.clamp(before.dir.dot(r.dir), -1, 1));
			int steps = (int) Math.min(40, turned / SWEEP_STEP);
			for (int i = 1; i <= steps; i++) {
				double k = i / (steps + 1.0);
				Vec3 dir = before.dir.lerp(r.dir, k).normalize();
				if (distance(at, before.from.lerp(r.from, k), dir, REACH) <= WIDE) return true;
			}
		}
		return false;
	}

	/** How far a point is from the first {@code reach} blocks of a ray. */
	static double distance(Vec3 p, Vec3 from, Vec3 dir, double reach) {
		double along = Math.clamp(p.subtract(from).dot(dir), 0, reach);
		return p.distanceTo(from.add(dir.scale(along)));
	}

	/** Colored dust only counts when it's white or ice blue; every other kind of particle has one look. */
	private static boolean icy(net.minecraft.core.particles.ParticleOptions p) {
		if (!(p instanceof net.minecraft.core.particles.DustParticleOptions dust)) return true;
		var c = dust.getColor();
		return c.z() > 0.75f && c.y() > 0.55f;
	}

	/** {@code /z effects}: lists every particle and sound near you for five seconds. */
	public static void listen() {
		named.clear();
		listenUntil = Util.getMillis() + LISTEN_MS;
		say(Component.literal("§5[Zenith] §7Listening for 5 seconds. Swing your scythe now."));
	}

	/** While listening, names each new particle or sound near you once, with a button to hide it. */
	private static void heard(String kind, String id, double x, double y, double z) {
		if (Util.getMillis() > listenUntil || !named.add(kind + " " + id)) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.player.distanceToSqr(x, y, z) > NEAR * NEAR) {
			named.remove(kind + " " + id);
			return;
		}
		Config c = Config.get();
		boolean hidden = listed(kind.equals("sound") ? c.scytheSounds : kind.equals("entity") ? c.scytheEntities : c.scytheParticles, id);
		mc.execute(() -> {
			var line = Component.literal("§5[Zenith] §7" + kind + " §f" + id);
			if (hidden) line.append(Component.literal(" §8· hidden"));
			else line.append(Component.literal(" §b[Hide]").withStyle(s -> s
					.withClickEvent(new ClickEvent.RunCommand("/z effects hide " + kind + " " + id))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("§7Add it to the scythe effects you hide")))));
			say(line);
		});
	}

	/** Adds an id to the hidden particles or muted sounds (from the Hide buttons). */
	public static void hide(String kind, String id) {
		Config c = Config.get();
		boolean sound = kind.equalsIgnoreCase("sound"), entity = kind.equalsIgnoreCase("entity");
		String list = sound ? c.scytheSounds : entity ? c.scytheEntities : c.scytheParticles;
		if (!listed(list, id)) {
			String next = list.isBlank() ? id : list + ", " + id;
			if (sound) c.scytheSounds = next;
			else if (entity) c.scytheEntities = next;
			else c.scytheParticles = next;
			Config.save();
		}
		say(Component.literal("§5[Zenith] §f" + id + " §7is hidden now."));
	}

	/** Whether an entity of a type you listed should not be drawn. */
	public static boolean entityHidden(net.minecraft.world.entity.Entity e) {
		Config c = Config.get();
		if (!c.scytheEffects || c.scytheEntities == null || c.scytheEntities.isBlank() || e instanceof net.minecraft.world.entity.player.Player) return false;
		return listed(c.scytheEntities, String.valueOf(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())));
	}

	/** Whether an id ("minecraft:snowflake") is in a comma separated list; entries without a namespace are Minecraft's. */
	static boolean listed(String list, String id) {
		String full = id.toLowerCase(Locale.ROOT);
		return Arrays.stream(list.split(","))
				.map(s -> s.trim().toLowerCase(Locale.ROOT))
				.filter(s -> !s.isEmpty())
				.anyMatch(s -> full.equals(s.contains(":") ? s : "minecraft:" + s));
	}

	private static void say(Component line) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(line);
	}
}
