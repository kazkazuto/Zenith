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
 * Waypoints: your own, saved with /z waypoint (name) and kept until you remove them; one that follows DragSim's return
 * portal in the wormholes; and short-lived waypoints from coordinates posted in chat by !coords ("Steve is at X: 12, Y: 64, Z: -30"): a beam
 * and a label with the name and distance, seen through walls, for a minute or as long as you set.
 */
public final class Waypoints {
	public record Waypoint(String name, Vec3 at, long until) {
	}

	/** "Steve is at X: 12, Y: 64, Z: -30" anywhere in a line, so it's found in party, guild or private chat alike. */
	private static final Pattern COORDS = Pattern.compile("(\\w{1,16})(?: [^\\w\\s]{1,3})* is at X: (-?\\d+), Y: (-?\\d+), Z: (-?\\d+)");

	private static final List<Waypoint> POINTS = new ArrayList<>();
	/** The return portal's spot while it's in view, found from its floating "RETURN PORTAL" label. */
	private static Vec3 portal;
	private static int scanTicks;
	private static String portalPlace = "";

	private Waypoints() {
	}

	public static void init() {
		Chat.listen(line -> {
			Matcher m = COORDS.matcher(line.text());
			if (!m.find()) return;
			add(m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)));
		});
		World.paint(Waypoints::draw);
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++scanTicks % 10 != 0) return;
			if (!Config.get().portalWaypoint || mc.level == null || mc.player == null) {
				portal = null;
				return;
			}
			// Kept after you walk out of the label's range, until you change world or area.
			String place = here() + "|" + dev.zenith.core.Area.server();
			if (!place.equals(portalPlace)) {
				portal = null;
				portalPlace = place;
			}
			// The label floats a few blocks above the portal itself.
			var label = dev.zenith.core.Entities.nearestNamed("", n -> n.toLowerCase(java.util.Locale.ROOT).contains("return portal"), 256);
			if (label != null) portal = label.position().add(0, -3, 0);
		});
	}

	/** Where saved waypoints belong: the server, its world (dimension), and DragSim's area when it's known. */
	private static String here() {
		Minecraft mc = Minecraft.getInstance();
		var server = mc.getCurrentServer();
		String host = server == null ? "singleplayer" : server.ip.toLowerCase(java.util.Locale.ROOT);
		String dim = mc.level == null ? "" : mc.level.dimension().toString();
		return host + "|" + dim;
	}

	/** Saves a waypoint where you stand; it stays (across restarts) until you remove it. */
	public static void save(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Config c = Config.get();
		c.savedWaypoints.removeIf(w -> w.name.equalsIgnoreCase(name) && w.where.equals(here()));
		var w = new Config.SavedWaypoint();
		w.name = name;
		w.x = mc.player.getBlockX();
		w.y = mc.player.getBlockY();
		w.z = mc.player.getBlockZ();
		w.where = here();
		w.area = dev.zenith.core.Area.server();
		c.savedWaypoints.add(w);
		Config.save();
		dev.zenith.core.Say.say("§7Waypoint §f" + name + " §7saved at §f" + w.x + ", " + w.y + ", " + w.z + "§7. §8/z waypoint remove " + name + " §7takes it away.");
	}

	public static boolean remove(String name) {
		boolean gone = Config.get().savedWaypoints.removeIf(w -> w.name.equalsIgnoreCase(name));
		POINTS.removeIf(w -> w.name.equalsIgnoreCase(name));
		if (gone) Config.save();
		return gone;
	}

	public static List<String> savedNames() {
		List<String> out = new ArrayList<>();
		for (var w : Config.get().savedWaypoints) out.add(w.name + " §8(" + w.x + ", " + w.y + ", " + w.z + ")");
		return out;
	}

	public static void add(String name, int x, int y, int z) {
		POINTS.removeIf(w -> w.name.equalsIgnoreCase(name));
		POINTS.add(new Waypoint(name, new Vec3(x + 0.5, y, z + 0.5), Util.getMillis() + Config.get().waypointSeconds * 1000L));
		Toasts.show("§7Waypoint: §f" + name + " §8(" + x + ", " + y + ", " + z + ")", 0xFF5BD3FF);
	}

	public static int count() {
		POINTS.removeIf(w -> Util.getMillis() > w.until);
		return POINTS.size() + Config.get().savedWaypoints.size();
	}

	public static void clear() {
		POINTS.clear();
		if (!Config.get().savedWaypoints.isEmpty()) {
			Config.get().savedWaypoints.clear();
			Config.save();
		}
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
		String here = here(), area = dev.zenith.core.Area.server();
		for (var w : Config.get().savedWaypoints) {
			if (!w.where.equals(here) || (w.area != null && area != null && !w.area.equals(area))) continue;
			mark(mc, new Vec3(w.x + 0.5, w.y, w.z + 0.5), w.name, 0xFFFFC857);
		}
		if (portal != null) mark(mc, portal, "Return Portal", 0xFFFF6BEF);
	}

	/** A beam, a box and a label with the distance, seen through walls. */
	public static void mark(Minecraft mc, Vec3 a, String name, int color) {
		World.box(new AABB(a.x - 0.5, a.y, a.z - 0.5, a.x + 0.5, a.y + 1, a.z + 0.5), color, true, true, true);
		World.line(a.add(0, 1, 0), a.add(0, 60, 0), color, 4f, true);
		int dist = (int) Math.round(mc.player.position().distanceTo(a));
		World.text(a.add(0, 2.2, 0), name + " §7" + dist + "m", 0xFFFFFFFF);
	}
}
