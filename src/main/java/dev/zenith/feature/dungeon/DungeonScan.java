package dev.zenith.feature.dungeon;

import dev.zenith.core.Area;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the dungeon straight from the world (staff only): every grid cell with a room built in it, and how each joins
 * the next (the same room carried on, a door, or nothing), as soon as the server has sent those chunks. The map then
 * shows every room before anyone has been in it. Also gives each room's "core", a fingerprint of the blocks down the
 * middle of a cell, so a room is known again in a later run whichever way it's turned.
 */
public final class DungeonScan {
	public enum Link {NONE, DOOR, ROOM}

	/** One grid cell with a room in it, and what joins it to the cells east and south. */
	public record Cell(int gx, int gy, int top, Link east, Link south) {
	}

	/** A known dungeon room: its name, kind and shape. */
	public record Room(String name, String type, String shape) {
	}

	private static List<Cell> cells = List.of();
	private static java.util.Map<Integer, Room> byCore;
	/** Each cell's room once recognized ("gx,gy" → room), and when an unrecognized one was last tried. */
	private static final java.util.Map<String, Room> named = new java.util.HashMap<>();
	private static final java.util.Map<String, Integer> tried = new java.util.HashMap<>();
	private static boolean ready;
	private static int ticks;

	private DungeonScan() {
	}

	static void init() {
		if (ready) return;
		ready = true;
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || !Area.inDungeon() || DungeonMap.INSTANCE == null || !DungeonMap.INSTANCE.scanning()) {
				cells = List.of();
				named.clear();
				tried.clear();
				return;
			}
			if (++ticks % 10 == 0) scan(mc.level);
		});
	}

	/** Forgets the run: called whenever the dungeon changes, so one run's rooms never carry into the next. */
	static void reset() {
		cells = List.of();
		named.clear();
		tried.clear();
	}

	public static List<Cell> cells() {
		return cells;
	}

	/** The room recognized in a cell, or null. */
	public static Room room(int gx, int gy) {
		return named.get(gx + "," + gy);
	}

	private static java.util.Map<Integer, Room> rooms() {
		if (byCore != null) return byCore;
		byCore = new java.util.HashMap<>();
		try (var in = DungeonScan.class.getResourceAsStream("/assets/zenith/dungeon/rooms.json")) {
			var arr = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonArray();
			for (var e : arr) {
				var o = e.getAsJsonObject();
				Room r = new Room(o.get("name").getAsString(), o.get("type").getAsString(), o.has("shape") ? o.get("shape").getAsString() : "1x1");
				for (var c : o.getAsJsonArray("cores")) byCore.put(c.getAsInt(), r);
			}
		} catch (Exception ignored) {
		}
		// Rooms learned in earlier runs (DragSim's own, or ones missing from the list).
		try {
			if (java.nio.file.Files.exists(LEARNED)) {
				var o = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(LEARNED)).getAsJsonObject();
				for (var e : o.entrySet()) {
					var v = e.getValue().getAsJsonObject();
					String name = v.get("name").getAsString(), type = v.get("type").getAsString(), shape = v.get("shape").getAsString();
					Room r = learnedRooms.computeIfAbsent(name + "|" + type + "|" + shape + "|" + v.get("group").getAsString(), k -> new Room(name, type, shape));
					byCore.putIfAbsent(Integer.parseInt(e.getKey()), r);
				}
			}
		} catch (Exception ignored) {
		}
		return byCore;
	}

	private static final java.nio.file.Path LEARNED = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("dungeon-rooms.json");
	private static final java.util.Map<String, Room> learnedRooms = new java.util.HashMap<>();

	/**
	 * Learning rooms the list doesn't know: once a room is opened, the server's map shows its kind and shape, so its
	 * cells' cores are saved with them. The next run with that room shows it right away. Puzzles also get their name.
	 */
	private static void learn(ClientLevel level, DungeonLayout l, MapFit fit) {
		rooms();
		for (DungeonLayout.Room r : l.rooms) {
			if (r.state() == DungeonLayout.State.UNSEEN) continue;
			boolean unknown = false;
			for (int[] c : r.cells()) if (room(c[0], c[1]) == null) unknown = true;
			if (!unknown) continue;
			String type = switch (l.kindOf(r)) {
				case ENTRANCE -> "ENTRANCE";
				case PUZZLE -> "PUZZLE";
				case MINIBOSS -> "CHAMPION";
				case TRAP -> "TRAP";
				case FAIRY -> "FAIRY";
				case BLOOD -> "BLOOD";
				default -> "NORMAL";
			};
			String name = Dungeon.puzzle(r);
			if (name == null) name = "";
			String shape = shapeOf(r.cells());
			String group = Dungeon.key(r) + "@" + System.currentTimeMillis();
			Room made = new Room(name, type, shape);
			com.google.gson.JsonObject file;
			try {
				file = java.nio.file.Files.exists(LEARNED) ? com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(LEARNED)).getAsJsonObject() : new com.google.gson.JsonObject();
			} catch (Exception e) {
				file = new com.google.gson.JsonObject();
			}
			boolean wrote = false;
			for (int[] c : r.cells()) {
				double px = l.originX + c[0] * l.pitch + l.roomSize / 2.0, py = l.originY + c[1] * l.pitch + l.roomSize / 2.0;
				int cx = Mth.floor(fit.worldX(px)), cz = Mth.floor(fit.worldZ(py));
				int gx = Math.round((cx + 185) / 32f) * 32 - 185, gz = Math.round((cz + 185) / 32f) * 32 - 185;
				int x = Math.abs(gx - cx) <= 8 && Math.abs(gz - cz) <= 8 ? gx : cx, z = Math.abs(gx - cx) <= 8 && Math.abs(gz - cz) <= 8 ? gz : cz;
				if (!level.hasChunk(x >> 4, z >> 4)) return;
				int core = roomCore(level, x, z);
				if (byCore.containsKey(core)) continue;
				byCore.put(core, made);
				named.put(c[0] + "," + c[1], made);
				var v = new com.google.gson.JsonObject();
				v.addProperty("name", name);
				v.addProperty("type", type);
				v.addProperty("shape", shape);
				v.addProperty("group", group);
				file.add(String.valueOf(core), v);
				wrote = true;
			}
			if (wrote) try {
				java.nio.file.Files.createDirectories(LEARNED.getParent());
				java.nio.file.Files.writeString(LEARNED, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(file));
			} catch (Exception ignored) {
			}
		}
	}

	private static String shapeOf(List<int[]> cells) {
		int n = cells.size();
		if (n <= 1) return "1x1";
		int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y0 = Integer.MAX_VALUE, y1 = Integer.MIN_VALUE;
		for (int[] c : cells) {
			x0 = Math.min(x0, c[0]);
			x1 = Math.max(x1, c[0]);
			y0 = Math.min(y0, c[1]);
			y1 = Math.max(y1, c[1]);
		}
		boolean line = x0 == x1 || y0 == y1;
		return switch (n) {
			case 2 -> "1x2";
			case 3 -> line ? "1x3" : "L";
			default -> line ? "1x4" : "2x2";
		};
	}

	/**
	 * Which known room is built in a cell: the blocks down its middle column, read the way every dungeon map mod
	 * reads them, matched against the list of rooms. The exact middle isn't known to the block, so the spots around
	 * where the map puts it are tried too.
	 */
	private static void identify(ClientLevel level, DungeonLayout l, MapFit fit, int gx, int gy) {
		String key = gx + "," + gy;
		if (named.containsKey(key) || ticks - tried.getOrDefault(key, -1000) < 40) return;
		tried.put(key, ticks);
		double px = l.originX + gx * l.pitch + l.roomSize / 2.0, py = l.originY + gy * l.pitch + l.roomSize / 2.0;
		int cx = Mth.floor(fit.worldX(px)), cz = Mth.floor(fit.worldZ(py));
		var known = rooms();
		// Dungeons are built on a fixed grid (room middles 32 blocks apart, at -185 + 32n): that spot first.
		int gridX = Math.round((cx + 185) / 32f) * 32 - 185, gridZ = Math.round((cz + 185) / 32f) * 32 - 185;
		if (Math.abs(gridX - cx) <= 8 && Math.abs(gridZ - cz) <= 8) {
			if (!level.hasChunk(gridX >> 4, gridZ >> 4)) return;
			Room room = known.get(roomCore(level, gridX, gridZ));
			if (room != null) {
				named.put(key, room);
				return;
			}
		}
		for (int r = 0; r <= 5; r++)
			for (int dx = -r; dx <= r; dx++)
				for (int dz = -r; dz <= r; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
					int x = cx + dx, z = cz + dz;
					if (!level.hasChunk(x >> 4, z >> 4)) return;
					Room room = known.get(roomCore(level, x, z));
					if (room != null) {
						named.put(key, room);
						return;
					}
				}
	}

	/** For staff: every cell the scan couldn't recognize, with its middle's core, copied to the clipboard to send in. */
	public static void unknownCores() {
		Minecraft mc = Minecraft.getInstance();
		DungeonLayout l = Dungeon.layout();
		if (mc.level == null || l == null || !Dungeon.fit().ready()) return;
		StringBuilder out = new StringBuilder();
		int count = 0;
		for (Cell c : cells) {
			if (room(c.gx(), c.gy()) != null) continue;
			double px = l.originX + c.gx() * l.pitch + l.roomSize / 2.0, py = l.originY + c.gy() * l.pitch + l.roomSize / 2.0;
			int cx = Mth.floor(Dungeon.fit().worldX(px)), cz = Mth.floor(Dungeon.fit().worldZ(py));
			int gridX = Math.round((cx + 185) / 32f) * 32 - 185, gridZ = Math.round((cz + 185) / 32f) * 32 - 185;
			out.append(c.gx()).append(',').append(c.gy()).append(" at ").append(gridX).append(',').append(gridZ)
					.append(" core ").append(roomCore(mc.level, gridX, gridZ)).append(" (map middle ").append(cx).append(',').append(cz).append(")\n");
			count++;
		}
		mc.keyboardHandler.setClipboard(out.toString());
		mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§8[§dZenith§8] §7" + count + " unrecognized cell" + (count == 1 ? "" : "s") + "; copied to your clipboard."));
	}

	/** For staff checking the scan: the room under you, and the fingerprint of the column you stand on. */
	public static void debugHere() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		int x = mc.player.getBlockX(), z = mc.player.getBlockZ();
		int core = roomCore(mc.level, x, z);
		Room r = rooms().get(core);
		DungeonLayout l = Dungeon.layout();
		String cell = "?";
		if (l != null && Dungeon.fit().ready()) {
			int gx = (int) Math.floor((Dungeon.fit().mapX(x) - l.originX) / l.pitch), gy = (int) Math.floor((Dungeon.fit().mapY(z) - l.originY) / l.pitch);
			Room n = room(gx, gy);
			cell = gx + "," + gy + (n == null ? " (not recognized)" : " = " + n.name());
		}
		mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§8[§dZenith§8] §7Cell " + cell + " · column " + x + "," + z + " core §f" + core + (r == null ? " §7(no room has it)" : " §a= " + r.name())));
	}

	/** The room fingerprint dungeon map mods share: each block's name from the first solid block down, with a few blocks that vary from run to run left out. */
	static int roomCore(ClientLevel level, int x, int z) {
		StringBuilder sb = new StringBuilder(1024);
		boolean found = false;
		int bedrock = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 0, z);
		for (int y = 140; y >= 12; y--) {
			p.setY(y);
			BlockState st = level.getBlockState(p);
			if (!found) {
				if (!st.isAir() && st.getBlock() != net.minecraft.world.level.block.Blocks.GOLD_BLOCK) found = true;
				else sb.append('0');
			}
			if (found) {
				if (st.isAir() && bedrock >= 2 && y < 69) {
					sb.append("0".repeat(y - 11));
					break;
				}
				if (st.getBlock() == net.minecraft.world.level.block.Blocks.BEDROCK) bedrock++;
				else {
					bedrock = 0;
					var b = st.getBlock();
					if (b == net.minecraft.world.level.block.Blocks.OAK_PLANKS || b == net.minecraft.world.level.block.Blocks.TRAPPED_CHEST || b == net.minecraft.world.level.block.Blocks.CHEST) continue;
				}
				sb.append(st.getBlock());
			}
		}
		return sb.toString().hashCode();
	}

	/** The grid, as many cells as fit on the map from the layout's origin. */
	private static void scan(ClientLevel level) {
		DungeonLayout l = Dungeon.layout();
		MapFit fit = Dungeon.fit();
		if (l == null || !fit.ready()) return;
		int n = Math.min(6, (DungeonLayout.SIZE - l.originX) / l.pitch + 1), m = Math.min(6, (DungeonLayout.SIZE - l.originY) / l.pitch + 1);
		int[][] tops = new int[n][m];
		for (int gx = 0; gx < n; gx++)
			for (int gy = 0; gy < m; gy++) {
				double px = l.originX + gx * l.pitch + l.roomSize / 2.0, py = l.originY + gy * l.pitch + l.roomSize / 2.0;
				tops[gx][gy] = top(level, Mth.floor(fit.worldX(px)), Mth.floor(fit.worldZ(py)));
			}
		List<Cell> out = new ArrayList<>();
		for (int gx = 0; gx < n; gx++)
			for (int gy = 0; gy < m; gy++) {
				if (tops[gx][gy] == NONE) continue;
				identify(level, l, fit, gx, gy);
				Link east = gx + 1 < n && tops[gx + 1][gy] != NONE ? link(level, l, fit, gx, gy, true, tops[gx][gy]) : Link.NONE;
				Link south = gy + 1 < m && tops[gx][gy + 1] != NONE ? link(level, l, fit, gx, gy, false, tops[gx][gy]) : Link.NONE;
				// A shut door (coal, the blood door, bars) can't be walked through, so it isn't an opening: it's read from its blocks.
				if (east == Link.NONE && gx + 1 < n && tops[gx + 1][gy] != NONE) east = shut(level, l, fit, gx, gy, true, tops[gx][gy]);
				if (south == Link.NONE && gy + 1 < m && tops[gx][gy + 1] != NONE) south = shut(level, l, fit, gx, gy, false, tops[gx][gy]);
				// Recognized rooms decide for themselves: cells join only when they're the same room.
				east = settle(east, gx, gy, gx + 1, gy);
				south = settle(south, gx, gy, gx, gy + 1);
				out.add(new Cell(gx, gy, tops[gx][gy], east, south));
			}
		cells = ours(oneWayIn(out, l, level, fit), l);
		learn(level, l, fit);
	}

	private static final int NONE = Integer.MIN_VALUE;

	private static boolean fits(Room r) {
		// The list's shapes don't always match DragSim's (its Layers is a 2x2, listed as an L), so any room of more
		// than one cell may take up to four.
		int size = r.shape().equals("1x1") ? 1 : 4;
		int n = 0;
		for (Room o : named.values()) if (o == r) n++;
		return n <= size;
	}

	/**
	 * Only the cells of this dungeon: those reachable from the rooms the server's map shows, through doors or a room
	 * carrying on. DragSim runs several dungeons side by side, and the one next door must not show up on your map.
	 */
	private static List<Cell> ours(List<Cell> in, DungeonLayout l) {
		java.util.Map<String, Cell> at = new java.util.HashMap<>();
		for (Cell c : in) at.put(c.gx() + "," + c.gy(), c);
		java.util.ArrayDeque<String> q = new java.util.ArrayDeque<>();
		java.util.Set<String> keep = new java.util.HashSet<>();
		for (DungeonLayout.Room r : l.rooms) for (int[] c : r.cells()) {
			String k = c[0] + "," + c[1];
			if (keep.add(k)) q.add(k);
		}
		while (!q.isEmpty()) {
			String k = q.poll();
			String[] p = k.split(",");
			int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]);
			Cell c = at.get(k), w = at.get((x - 1) + "," + y), n = at.get(x + "," + (y - 1));
			List<String> next = new ArrayList<>();
			if (c != null && c.east() != Link.NONE) next.add((x + 1) + "," + y);
			if (c != null && c.south() != Link.NONE) next.add(x + "," + (y + 1));
			if (w != null && w.east() != Link.NONE) next.add((x - 1) + "," + y);
			if (n != null && n.south() != Link.NONE) next.add(x + "," + (y - 1));
			for (String o : next) if (at.containsKey(o) && keep.add(o)) q.add(o);
		}
		List<Cell> out = new ArrayList<>();
		for (Cell c : in) if (keep.contains(c.gx() + "," + c.gy())) out.add(c);
		return out;
	}

	/**
	 * What stands for a dead-end room at a cell: the room the scan recognized, or else the room the server's map draws in a
	 * puzzle, mini boss, trap or fairy color (a room the scan hasn't recognized yet is still one way in). Null for any other.
	 */
	private static Object deadKey(DungeonLayout l, int gx, int gy) {
		Room r = room(gx, gy);
		if (deadEnd(r)) return r;
		DungeonLayout.Room m = l.roomAt(l.originX + gx * l.pitch + l.roomSize / 2.0, l.originY + gy * l.pitch + l.roomSize / 2.0);
		if (m == null) return null;
		return switch (l.kindOf(m)) {
			case PUZZLE, MINIBOSS, TRAP, FAIRY, BLOOD, ENTRANCE -> "map" + m.id();
			default -> null;
		};
	}

	private static boolean deadEnd(Room r) {
		return r != null && (r.type().equals("PUZZLE") || r.type().equals("TRAP") || r.type().equals("CHAMPION") || r.type().equals("BLOOD") || r.type().equals("ENTRANCE"));
	}

	/**
	 * Puzzles, traps, minibosses and the blood room have a single way in: when the scan sees more than one door,
	 * only one is kept. The map's own door wins if it shows one; otherwise the door from a plain room.
	 */
	private static List<Cell> oneWayIn(List<Cell> in, DungeonLayout l, ClientLevel level, MapFit fit) {
		java.util.Map<String, Cell> at = new java.util.HashMap<>();
		for (Cell c : in) at.put(c.gx() + "," + c.gy(), c);
		// Doors as {west/north cell x, y, east?}.
		java.util.Set<String> drop = new java.util.HashSet<>();
		java.util.Set<Object> seen = new java.util.HashSet<>();
		for (Cell c : in) {
			Object r = deadKey(l, c.gx(), c.gy());
			if (r == null || !seen.add(r)) continue;
			List<int[]> doors = new ArrayList<>();
			for (Cell o : in) {
				if (!r.equals(deadKey(l, o.gx(), o.gy()))) continue;
				int x = o.gx(), y = o.gy();
				if (o.east() == Link.DOOR) doors.add(new int[]{x, y, 1, x + 1, y});
				if (o.south() == Link.DOOR) doors.add(new int[]{x, y, 0, x, y + 1});
				Cell w = at.get((x - 1) + "," + y), n = at.get(x + "," + (y - 1));
				if (w != null && w.east() == Link.DOOR) doors.add(new int[]{x - 1, y, 1, x - 1, y});
				if (n != null && n.south() == Link.DOOR) doors.add(new int[]{x, y - 1, 0, x, y - 1});
			}
			if (doors.size() <= 1) continue;
			int[] keep = null;
			for (int[] d : doors) if (mapDoor(l, d)) keep = d;
			// The blocks: a doorway that's really there beats one the scan only half saw.
			List<int[]> pool = new ArrayList<>();
			if (keep == null) for (int[] d : doors) {
				Cell at0 = at.get(d[0] + "," + d[1]);
				int[] m = middleOf(l, fit, d[0], d[1]);
				if (at0 != null && doorAt(level, m[0], m[1], d[2] == 1, at0.top())) pool.add(d);
			}
			if (pool.isEmpty()) pool = doors;
			if (keep == null && pool.size() == 1) keep = pool.getFirst();
			if (keep == null) for (int[] d : pool) {
				boolean mine = r.equals(deadKey(l, d[0], d[1]));
				int ox = d[2] == 1 ? (mine ? d[0] + 1 : d[0]) : d[0], oy = d[2] == 0 ? (mine ? d[1] + 1 : d[1]) : d[1];
				Room other = room(ox, oy);
				if (deadKey(l, ox, oy) == null && (other == null || !other.type().equals("ENTRANCE"))) {
					keep = d;
					break;
				}
			}
			if (keep == null) keep = pool.getFirst();
			for (int[] d : doors) if (d != keep) drop.add(d[0] + "," + d[1] + "," + d[2]);
		}
		if (drop.isEmpty()) return in;
		List<Cell> out = new ArrayList<>();
		for (Cell c : in) {
			Link e = drop.contains(c.gx() + "," + c.gy() + ",1") ? Link.NONE : c.east();
			Link s = drop.contains(c.gx() + "," + c.gy() + ",0") ? Link.NONE : c.south();
			out.add(new Cell(c.gx(), c.gy(), c.top(), e, s));
		}
		return out;
	}

	/** Whether the server's map draws a door in this gap. */
	static boolean mapDoor(DungeonLayout l, int[] d) {
		double x = d[2] == 1 ? l.originX + d[0] * l.pitch + l.roomSize + (l.pitch - l.roomSize) / 2.0 : l.originX + d[0] * l.pitch + l.roomSize / 2.0;
		double y = d[2] == 0 ? l.originY + d[1] * l.pitch + l.roomSize + (l.pitch - l.roomSize) / 2.0 : l.originY + d[1] * l.pitch + l.roomSize / 2.0;
		for (DungeonLayout.Door door : l.doors) if (Math.abs(door.x() - x) < 2.5 && Math.abs(door.y() - y) < 2.5) return true;
		return false;
	}

	private static Link settle(Link seen, int ax, int ay, int bx, int by) {
		Room a = room(ax, ay), b = room(bx, by);
		if (a == null && b == null) return seen;
		// A room recognized in more cells than it has was misread somewhere: don't join on it.
		if (a != null && b != null) return a == b && !a.shape().equals("1x1") && fits(a) ? Link.ROOM : seen == Link.ROOM ? Link.DOOR : seen;
		// One side known, the other not: every cell of a known room is recognized by itself, so an unknown cell is never part of it.
		return seen == Link.ROOM ? Link.DOOR : seen;
	}

	// ------------------------------------------------------------------ doors from the blocks

	/** The middle of a cell's room in the world, snapped to the dungeon's fixed grid (room middles 32 blocks apart, at -185 + 32n). */
	private static int[] middleOf(DungeonLayout l, MapFit fit, int gx, int gy) {
		double px = l.originX + gx * l.pitch + l.roomSize / 2.0, py = l.originY + gy * l.pitch + l.roomSize / 2.0;
		int cx = Mth.floor(fit.worldX(px)), cz = Mth.floor(fit.worldZ(py));
		int gridX = Math.round((cx + 185) / 32f) * 32 - 185, gridZ = Math.round((cz + 185) / 32f) * 32 - 185;
		return Math.abs(gridX - cx) <= 8 && Math.abs(gridZ - cz) <= 8 ? new int[]{gridX, gridZ} : new int[]{cx, cz};
	}

	private static boolean standing(ClientLevel level, BlockPos.MutableBlockPos p, int x, int y, int z) {
		p.set(x, y - 1, z);
		if (!level.getBlockState(p).blocksMotion()) return false;
		p.set(x, y, z);
		if (level.getBlockState(p).blocksMotion()) return false;
		p.set(x, y + 1, z);
		return !level.getBlockState(p).blocksMotion();
	}

	private static boolean wall(ClientLevel level, BlockPos.MutableBlockPos p, int x, int y, int z) {
		p.set(x, y, z);
		if (!level.getBlockState(p).blocksMotion()) return false;
		p.set(x, y + 1, z);
		return level.getBlockState(p).blocksMotion();
	}

	/**
	 * Whether the gap between a room and the next (east or south of the room whose middle is mx,mz) holds a door, read from
	 * its blocks alone. A door sits in the one-block gap, in the middle of the room's side: either a shut one (a three-wide,
	 * three-high patch of iron bars, coal or red terracotta) or an open doorway, a spot to stand with a wall block either
	 * side of it and the same floor a few blocks on in both rooms. Only the gap's own middle is looked at, so a ledge or
	 * window elsewhere along the wall isn't taken for a door.
	 */
	private static boolean doorAt(ClientLevel level, int mx, int mz, boolean east, int roof) {
		return doorKind(level, mx, mz, east, roof) != 0;
	}

	/** 0 for no door in the gap, 1 an open doorway, 2 a shut wither door (coal), 3 the blood door (red terracotta), 4 a shut door of iron bars. */
	private static int doorKind(ClientLevel level, int mx, int mz, boolean east, int roof) {
		int gx = east ? mx + 16 : mx, gz = east ? mz : mz + 16;
		int sx = east ? 0 : 1, sz = east ? 1 : 0, tx = east ? 1 : 0, tz = east ? 0 : 1;
		for (int d = -3; d <= 3; d += 3)
			if (!level.hasChunk((gx + d * tx + d * sx) >> 4, (gz + d * tz + d * sz) >> 4)) return 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int low = Math.max(level.getMinY(), roof - 60);
		for (int y = roof - 1; y > low; y--) {
			p.set(gx, y, gz);
			var block = level.getBlockState(p).getBlock();
			if (block == net.minecraft.world.level.block.Blocks.IRON_BARS || block == net.minecraft.world.level.block.Blocks.COAL_BLOCK || block == net.minecraft.world.level.block.Blocks.RED_TERRACOTTA) {
				boolean all = true;
				for (int o = -1; o <= 1 && all; o++)
					for (int h = 0; h < 3 && all; h++) {
						p.set(gx + o * sx, y + h, gz + o * sz);
						all = level.getBlockState(p).getBlock() == block;
					}
				if (all) return block == net.minecraft.world.level.block.Blocks.COAL_BLOCK ? 2 : block == net.minecraft.world.level.block.Blocks.RED_TERRACOTTA ? 3 : 4;
			}
			if (standing(level, p, gx, y, gz) && standing(level, p, gx - 3 * tx, y, gz - 3 * tz) && standing(level, p, gx + 3 * tx, y, gz + 3 * tz)
					&& wall(level, p, gx + 2 * sx, y, gz + 2 * sz) && wall(level, p, gx - 2 * sx, y, gz - 2 * sz)) return 1;
		}
		return 0;
	}

	/** What the gap east or south of a scanned cell holds, by its blocks (see doorKind); 0 when nothing can be read. */
	public static int doorKind(Cell c, boolean east) {
		Minecraft mc = Minecraft.getInstance();
		DungeonLayout l = Dungeon.layout();
		MapFit fit = Dungeon.fit();
		if (mc.level == null || l == null || !fit.ready()) return 0;
		int[] m = middleOf(l, fit, c.gx(), c.gy());
		return doorKind(mc.level, m[0], m[1], east, c.top());
	}

	/** A shut door in the gap, which no one can walk through, so the walking test never sees it: found by its own blocks. */
	private static Link shut(ClientLevel level, DungeonLayout l, MapFit fit, int gx, int gy, boolean east, int roof) {
		int[] m = middleOf(l, fit, gx, gy);
		return doorKind(level, m[0], m[1], east, roof) >= 2 ? Link.DOOR : Link.NONE;
	}

	private static DungeonLayout.Room mapRoomAt(DungeonLayout l, int gx, int gy) {
		return l.roomAt(l.originX + gx * l.pitch + l.roomSize / 2.0, l.originY + gy * l.pitch + l.roomSize / 2.0);
	}

	/**
	 * For staff: how the scan's doors compare with the server's map, over every pair of neighboring rooms the map has opened
	 * (it draws all of an opened room's doors, so it's the truth there). Says how often the scan, and the door test on the
	 * blocks alone, get each right, lists the ones they don't, and flags rooms that can only have one door but show more.
	 * Copied to the clipboard.
	 */
	public static void check() {
		Minecraft mc = Minecraft.getInstance();
		DungeonLayout l = Dungeon.layout();
		MapFit fit = Dungeon.fit();
		if (mc.level == null || mc.player == null || l == null || !fit.ready()) return;
		int pairs = 0, scanRight = 0, blocksRight = 0;
		List<String> wrong = new ArrayList<>();
		for (Cell c : cells) {
			for (int side = 0; side < 2; side++) {
				boolean east = side == 0;
				int bx = east ? c.gx() + 1 : c.gx(), by = east ? c.gy() : c.gy() + 1;
				DungeonLayout.Room ra = mapRoomAt(l, c.gx(), c.gy()), rb = mapRoomAt(l, bx, by);
				if (ra == null || rb == null || ra == rb) continue;
				if (ra.state() == DungeonLayout.State.UNSEEN || rb.state() == DungeonLayout.State.UNSEEN) continue;
				pairs++;
				boolean truth = mapDoor(l, new int[]{c.gx(), c.gy(), east ? 1 : 0, bx, by});
				boolean scan = (east ? c.east() : c.south()) == Link.DOOR;
				int[] m = middleOf(l, fit, c.gx(), c.gy());
				boolean blocks = doorAt(mc.level, m[0], m[1], east, c.top());
				if (scan == truth) scanRight++;
				if (blocks == truth) blocksRight++;
				if (scan != truth || blocks != truth)
					wrong.add(c.gx() + "," + c.gy() + " " + (east ? "east" : "south") + " to " + bx + "," + by + ": map " + (truth ? "door" : "wall") + ", scan " + (scan ? "door" : "wall")
							+ ", blocks " + (blocks ? "door" : "wall") + " (gap at " + (east ? m[0] + 16 : m[0]) + "," + (east ? m[1] : m[1] + 16) + ")");
			}
		}
		StringBuilder out = new StringBuilder();
		out.append("Pairs of opened rooms: ").append(pairs).append("; scan right ").append(scanRight).append(", blocks alone right ").append(blocksRight).append('\n');
		for (String w : wrong) out.append(w).append('\n');
		int crowded = 0;
		for (DungeonLayout.Room r : l.rooms) {
			switch (l.kindOf(r)) {
				case PUZZLE, MINIBOSS, TRAP, FAIRY -> {
				}
				default -> {
					continue;
				}
			}
			int n = 0;
			for (DungeonLayout.Door d : l.doors) if (d.a() == r.id() || d.b() == r.id()) n++;
			if (n > 1) {
				crowded++;
				int[] at = r.cells().getFirst();
				out.append("one-way-in room ").append(l.kindOf(r)).append(" at ").append(at[0]).append(',').append(at[1]).append(" shows ").append(n).append(" doors on the map\n");
			}
		}
		int unknown = 0;
		for (Cell c : cells) if (room(c.gx(), c.gy()) == null) unknown++;
		out.append("Unrecognized cells: ").append(unknown).append('\n');
		mc.keyboardHandler.setClipboard(out.toString());
		mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§8[§dZenith§8] §7" + pairs + " door gaps checked: scan right " + scanRight + ", blocks alone right " + blocksRight
				+ ", " + wrong.size() + " to look at, " + crowded + " one-way room" + (crowded == 1 ? "" : "s") + " with extra doors, " + unknown + " unrecognized. Copied to your clipboard."));
	}

	/** For staff: the blocks across the doorway nearest you (seven columns along the wall, and the floor a few blocks either side), copied to the clipboard. */
	public static void doorDump() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		int px = mc.player.getBlockX(), pz = mc.player.getBlockZ(), py = mc.player.getBlockY();
		int mx = Math.round((px + 185) / 32f) * 32 - 185, mz = Math.round((pz + 185) / 32f) * 32 - 185;
		int[][] gaps = {{mx + 16, mz, 1}, {mx - 16, mz, 1}, {mx, mz + 16, 0}, {mx, mz - 16, 0}};
		int[] best = gaps[0];
		for (int[] g : gaps) if (Math.pow(g[0] - px, 2) + Math.pow(g[1] - pz, 2) < Math.pow(best[0] - px, 2) + Math.pow(best[1] - pz, 2)) best = g;
		boolean east = best[2] == 1;
		int sx = east ? 0 : 1, sz = east ? 1 : 0, tx = east ? 1 : 0, tz = east ? 0 : 1;
		StringBuilder out = new StringBuilder("Doorway at " + best[0] + "," + best[1] + (east ? " (east-west)" : " (north-south)") + ", you at " + px + "," + py + "," + pz + "; blocks from y" + (py - 2) + " up\n");
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int o = -3; o <= 3; o++) out.append("along ").append(o).append(": ").append(column(mc.level, p, best[0] + o * sx, best[1] + o * sz, py - 2, py + 6)).append('\n');
		for (int t : new int[]{-3, -2, -1, 1, 2, 3}) out.append("through ").append(t).append(": ").append(column(mc.level, p, best[0] + t * tx, best[1] + t * tz, py - 2, py + 6)).append('\n');
		mc.keyboardHandler.setClipboard(out.toString());
		mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§8[§dZenith§8] §7Blocks across the doorway at " + best[0] + "," + best[1] + " copied to your clipboard."));
	}

	/** A column of blocks, bottom to top, repeats counted: "stone_bricks x2, air x4". */
	private static String column(ClientLevel level, BlockPos.MutableBlockPos p, int x, int z, int y0, int y1) {
		StringBuilder sb = new StringBuilder();
		String last = null;
		int n = 0;
		for (int y = y0; y <= y1; y++) {
			p.set(x, y, z);
			String name = BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock()).getPath();
			if (name.equals(last)) {
				n++;
				continue;
			}
			if (last != null) sb.append(last).append(n > 1 ? " x" + n : "").append(", ");
			last = name;
			n = 1;
		}
		if (last != null) sb.append(last).append(n > 1 ? " x" + n : "");
		return sb.toString();
	}

	/**
	 * For staff: what's on the dungeon's roof, the flat layer seen from above in freecam. Reads the top block of every column
	 * within 192 blocks of the camera (you, unless freecam is on) (the whole dungeon from anywhere in it), says which block makes up the layer and lists every column that isn't it (the markers drawn on
	 * it), and every entity up there (name tags, item frames, displays). Written to config/zenith/roof-dump.txt and copied.
	 */
	public static void roofDump() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		ClientLevel level = mc.level;
		BlockPos camera = mc.gameRenderer.getMainCamera().blockPosition();
		int px = camera.getX(), pz = camera.getZ(), r = 192;
		java.util.Map<String, Integer> names = new java.util.HashMap<>();
		java.util.Map<Integer, Integer> heights = new java.util.HashMap<>();
		java.util.List<int[]> hits = new ArrayList<>();
		java.util.List<String> hitNames = new ArrayList<>();
		for (int x = px - r; x <= px + r; x++)
			for (int z = pz - r; z <= pz + r; z++) {
				int y = top(level, x, z);
				if (y == NONE) continue;
				String n = BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(x, y, z)).getBlock()).getPath();
				names.merge(n, 1, Integer::sum);
				heights.merge(y, 1, Integer::sum);
				hits.add(new int[]{x, y, z});
				hitNames.add(n);
			}
		if (hits.isEmpty()) {
			mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§8[§dZenith§8] §7No loaded blocks around you."));
			return;
		}
		String base = names.entrySet().stream().max(java.util.Map.Entry.comparingByValue()).get().getKey();
		int roof = heights.entrySet().stream().max(java.util.Map.Entry.comparingByValue()).get().getKey();
		StringBuilder out = new StringBuilder("Around " + px + "," + pz + " (" + (2 * r + 1) + " x " + (2 * r + 1) + "): the top layer is mostly " + base + " at y" + roof + "\nTop block counts:\n");
		names.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(30).forEach(e -> out.append("  ").append(e.getKey()).append(' ').append(e.getValue()).append('\n'));
		out.append("Top layer heights: ");
		heights.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(8).forEach(e -> out.append("y").append(e.getKey()).append(" x").append(e.getValue()).append("  "));
		out.append("\nColumns that aren't the base block, by block (spots, up to 300 each):\n");
		java.util.Map<String, List<String>> spots = new java.util.TreeMap<>();
		for (int i = 0; i < hits.size(); i++) {
			if (hitNames.get(i).equals(base) && hits.get(i)[1] == roof) continue;
			var l = spots.computeIfAbsent(hitNames.get(i), k -> new ArrayList<>());
			if (l.size() < 300) l.add(hits.get(i)[0] + "," + hits.get(i)[1] + "," + hits.get(i)[2]);
		}
		spots.forEach((k, v) -> out.append("  ").append(k).append(" (").append(names.get(k)).append("): ").append(String.join("  ", v)).append('\n'));
		out.append("Entities at or above y").append(roof - 3).append(" within the area:\n");
		java.util.Map<String, Integer> kinds = new java.util.TreeMap<>();
		int listed = 0;
		for (net.minecraft.world.entity.Entity e : level.entitiesForRendering()) {
			if (Math.abs(e.getX() - px) > r || Math.abs(e.getZ() - pz) > r || e.getY() < roof - 3) continue;
			String type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
			kinds.merge(type, 1, Integer::sum);
			if (listed++ >= 120) continue;
			String extra = "";
			if (e instanceof net.minecraft.world.entity.item.ItemEntity ie) extra = " item=" + dev.zenith.core.Text.plain(ie.getItem().getHoverName());
			String nm = dev.zenith.core.Entities.name(e);
			out.append(String.format("  %s at %.1f,%.1f,%.1f%s%s%n", type, e.getX(), e.getY(), e.getZ(), nm.isEmpty() ? "" : " name=\"" + nm + "\"", extra));
		}
		out.append("Entity kinds up there: ").append(kinds).append('\n');
		String text = out.toString();
		mc.keyboardHandler.setClipboard(text);
		try {
			java.nio.file.Path f = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("roof-dump.txt");
			java.nio.file.Files.createDirectories(f.getParent());
			java.nio.file.Files.writeString(f, text, java.nio.charset.StandardCharsets.UTF_8);
		} catch (Exception ignored) {
		}
		mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§8[§dZenith§8] §7Roof read: mostly " + base + " at y" + roof + ", " + spots.size() + " other block kind" + (spots.size() == 1 ? "" : "s")
				+ ", " + kinds.values().stream().mapToInt(Integer::intValue).sum() + " entities up there. Copied, and saved to config/zenith/roof-dump.txt."));
	}

	/**
	 * For staff: a close look at the roof under the camera (your freecam, when it's on): a 31 x 31 square of its top blocks, one
	 * letter for each kind, with what each letter is and how high. For reading one marker, like a doorway's white block and the
	 * colored squares in it, exactly. Written to config/zenith/roof-patch.txt and copied.
	 */
	public static void roofPatch() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		ClientLevel level = mc.level;
		BlockPos at = mc.gameRenderer.getMainCamera().blockPosition();
		int r = 15;
		java.util.Map<String, Character> letters = new java.util.LinkedHashMap<>();
		java.util.Map<String, Integer> counts = new java.util.HashMap<>();
		java.util.Map<String, java.util.TreeSet<Integer>> ys = new java.util.HashMap<>();
		String alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
		StringBuilder grid = new StringBuilder();
		for (int z = at.getZ() - r; z <= at.getZ() + r; z++) {
			for (int x = at.getX() - r; x <= at.getX() + r; x++) {
				int y = top(level, x, z);
				if (y == NONE) {
					grid.append('?');
					continue;
				}
				String n = BuiltInRegistries.BLOCK.getKey(level.getBlockState(new BlockPos(x, y, z)).getBlock()).getPath();
				Character c = letters.get(n);
				if (c == null) {
					c = letters.size() < alphabet.length() ? alphabet.charAt(letters.size()) : '#';
					letters.put(n, c);
				}
				counts.merge(n, 1, Integer::sum);
				ys.computeIfAbsent(n, k -> new java.util.TreeSet<>()).add(y);
				grid.append(c);
			}
			grid.append("   z").append(z).append('\n');
		}
		StringBuilder out = new StringBuilder("Roof under the camera at " + at.getX() + "," + at.getY() + "," + at.getZ() + ": x runs left to right from " + (at.getX() - r) + ", z down from " + (at.getZ() - r) + "\n");
		out.append(grid).append("Key (letter = top block, how many, at which y):\n");
		letters.forEach((n, c) -> out.append("  ").append(c).append(" = ").append(n).append(" x").append(counts.get(n)).append(" at y").append(ys.get(n)).append('\n'));
		String text = out.toString();
		mc.keyboardHandler.setClipboard(text);
		try {
			java.nio.file.Path f = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("roof-patch.txt");
			java.nio.file.Files.createDirectories(f.getParent());
			java.nio.file.Files.writeString(f, text, java.nio.charset.StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
		} catch (Exception ignored) {
		}
		mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal("§8[§dZenith§8] §7Roof patch at " + at.getX() + "," + at.getZ() + ": " + letters.size() + " block kind" + (letters.size() == 1 ? "" : "s") + ". Copied, and added to config/zenith/roof-patch.txt."));
	}

	/** The highest block in a column, or NONE when the column is empty or its chunk isn't loaded yet. */
	static int top(ClientLevel level, int x, int z) {
		if (!level.hasChunk(x >> 4, z >> 4)) return NONE;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 0, z);
		for (int y = Math.min(level.getMaxY(), 200); y > level.getMinY(); y--) {
			p.setY(y);
			if (!level.getBlockState(p).isAir()) return y;
		}
		return NONE;
	}

	/**
	 * How a cell joins the next, read along the whole line between them at walking height: a spot is open when it
	 * has a floor with two blocks of room above it. Open along most of the line, it's one room carried on; open in a
	 * short stretch, a door; never open, a wall (or nothing at all).
	 */
	private static Link link(ClientLevel level, DungeonLayout l, MapFit fit, int gx, int gy, boolean east, int roof) {
		int open = 0, run = 0, best = 0, total = 0, mid = l.roomSize / 2;
		boolean middleOpen = false;
		for (int k = 2; k < l.roomSize - 2; k++) {
			double px, py;
			if (east) {
				px = l.originX + gx * l.pitch + l.roomSize + (l.pitch - l.roomSize) / 2.0;
				py = l.originY + gy * l.pitch + k + 0.5;
			} else {
				px = l.originX + gx * l.pitch + k + 0.5;
				py = l.originY + gy * l.pitch + l.roomSize + (l.pitch - l.roomSize) / 2.0;
			}
			// One map pixel is about a block, but a cell is 31 blocks: step through every block of the line.
			double wx0 = fit.worldX(px), wz0 = fit.worldZ(py);
			int x = Mth.floor(wx0), z = Mth.floor(wz0);
			total++;
			if (walkable(level, x, z, roof)) {
				if (Math.abs(k - mid) <= 1) middleOpen = true;
				open++;
				run++;
				best = Math.max(best, run);
			} else run = 0;
		}
		// The line in map pixels is a cell long; scaled up it covers the cell's 31 blocks a pixel at a time.
		if (total == 0 || best == 0) return Link.NONE;
		if (open >= total * 0.75f) return Link.ROOM;
		// Doors sit in the middle of the wall: an opening anywhere else is a window or a gap, not a way through.
		return middleOpen ? Link.DOOR : Link.NONE;
	}

	/** Whether a column has somewhere to stand below the roof: a solid block with two free blocks above it. */
	private static boolean walkable(ClientLevel level, int x, int z, int roof) {
		if (!level.hasChunk(x >> 4, z >> 4)) return false;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 0, z);
		boolean free1 = false, free2 = false;
		for (int y = roof - 1; y > Math.max(level.getMinY(), roof - 60); y--) {
			p.setY(y);
			BlockState s = level.getBlockState(p);
			boolean free = s.isAir() || !s.blocksMotion();
			if (!free && free1 && free2) return true;
			free2 = free1;
			free1 = free;
		}
		return false;
	}

	/** A fingerprint of a column of blocks: which blocks, top to bottom. Air is skipped. */
	static int core(ClientLevel level, int x, int z) {
		if (!level.hasChunk(x >> 4, z >> 4)) return 0;
		int h = 1;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, 0, z);
		for (int y = Math.min(level.getMaxY(), 200); y > level.getMinY(); y--) {
			p.setY(y);
			BlockState s = level.getBlockState(p);
			if (s.isAir()) continue;
			h = h * 31 + BuiltInRegistries.BLOCK.getKey(s.getBlock()).hashCode() + y * 7;
		}
		return h;
	}
}
