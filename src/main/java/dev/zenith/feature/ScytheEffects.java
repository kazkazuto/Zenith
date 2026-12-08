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
 * Hides the Frozen and Glacial Scythe's ice trail and sounds, from anyone's scythe. Which particles and sounds count
 * are lists in its settings; {@code /z effects} lists the ones playing near you for a few seconds, each with a Hide
 * button that adds it. With "Beam as a line" on, the hidden particles of each tick are drawn as one thin line from
 * end to end instead, when they lie along one ({@link BeamLine}).
 */
public final class ScytheEffects {
	private static final long LISTEN_MS = 5_000;
	private static final double NEAR = 16, NEAR_LINE = 64;
	private static final int LINE_MS = 300, LINE_COLOR = 0xFFA8E4FF;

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
			boolean hide = c.scytheEffects && c.scytheHideParticles && listed(c.scytheParticles, id);
			if (hide && c.scytheLine && hiddenAt.size() < BeamLine.MAX_POINTS) hiddenAt.add(new double[]{x, y, z});
			return hide;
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
			return c.scytheEffects && c.scytheHideSounds && listed(c.scytheSounds, id);
		});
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
		boolean hidden = listed(kind.equals("sound") ? c.scytheSounds : c.scytheParticles, id);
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
		boolean sound = kind.equalsIgnoreCase("sound");
		String list = sound ? c.scytheSounds : c.scytheParticles;
		if (!listed(list, id)) {
			String next = list.isBlank() ? id : list + ", " + id;
			if (sound) c.scytheSounds = next;
			else c.scytheParticles = next;
			Config.save();
		}
		say(Component.literal("§5[Zenith] §f" + id + " §7is hidden now."));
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
