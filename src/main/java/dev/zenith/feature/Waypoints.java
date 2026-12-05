package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Chat;
import dev.zenith.core.World;
import dev.zenith.ui.Toasts;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Short-lived waypoints from coordinates posted in chat by !coords ("Steve is at X: 12, Y: 64, Z: -30"): a beam
 * and a label with the name and distance, seen through walls, for a minute or as long as you set.
 */
public final class Waypoints {
	public record Waypoint(String name, Vec3 at, long until) {
	}

	/** "Steve is at X: 12, Y: 64, Z: -30" anywhere in a line, so it's found in party, guild or private chat alike. */
	private static final Pattern COORDS = Pattern.compile("(\\w{1,16})(?: [^\\w\\s]{1,3})* is at X: (-?\\d+), Y: (-?\\d+), Z: (-?\\d+)");

	private static final List<Waypoint> POINTS = new ArrayList<>();

	private Waypoints() {
	}

	public static void init() {
		Chat.listen(line -> {
			Matcher m = COORDS.matcher(line.text());
			if (!m.find()) return;
			add(m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)));
		});
		World.paint(Waypoints::draw);
	}

	public static void add(String name, int x, int y, int z) {
		POINTS.removeIf(w -> w.name.equalsIgnoreCase(name));
		POINTS.add(new Waypoint(name, new Vec3(x + 0.5, y, z + 0.5), Util.getMillis() + Config.get().waypointSeconds * 1000L));
		Toasts.show("§7Waypoint: §f" + name + " §8(" + x + ", " + y + ", " + z + ")", 0xFF5BD3FF);
	}

	public static int count() {
		POINTS.removeIf(w -> Util.getMillis() > w.until);
		return POINTS.size();
	}

	public static void clear() {
		POINTS.clear();
	}

	private static void draw() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		long now = Util.getMillis();
		POINTS.removeIf(w -> now > w.until);
		for (Waypoint w : POINTS) {
			int color = 0xFF5BD3FF;
			Vec3 a = w.at;
			World.box(new AABB(a.x - 0.5, a.y, a.z - 0.5, a.x + 0.5, a.y + 1, a.z + 0.5), color, true, true, true);
			World.line(a.add(0, 1, 0), a.add(0, 60, 0), color, 4f, true);
			int dist = (int) Math.round(mc.player.position().distanceTo(a));
			World.text(a.add(0, 2.2, 0), w.name + " §7" + dist + "m", 0xFFFFFFFF);
		}
	}
}
