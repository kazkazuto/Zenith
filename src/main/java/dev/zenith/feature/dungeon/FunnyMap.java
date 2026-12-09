package dev.zenith.feature.dungeon;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.zenith.core.Area;
import dev.zenith.core.Staff;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Funny Map edits (staff only): add or remove blocks in dungeon rooms, on your screen only. Edits are saved per room,
 * not per run: each room is recognized by the blocks down the middle of its cells, and which way it's turned is found
 * from a handful of marker columns, so the same edits come back in every run that has that room, however it's
 * rotated, and they survive lobby swaps and the server resending blocks.
 *
 * Edit mode: right-click places the chosen block, left-click removes a block, middle-click picks the block you're
 * looking at. The block picker (/z fmap blocks) chooses any block in the game by search.
 */
public final class FunnyMap {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("funnymap.json");
	/** Marker columns, in a room's own frame, that tell which way it's turned. Inside 31 blocks both ways. */
	private static final int[][] PROBES = {{3, 5}, {8, 2}, {13, 11}, {6, 20}, {22, 7}, {17, 26}, {27, 15}, {11, 28}, {25, 24}, {2, 14}};

	/** One saved room: its probe fingerprints (taken unturned) and its edited blocks ("x,y,z" in its own frame → block). */
	private static final class Saved {
		int[] probes;
		int w, d;
		Map<String, String> blocks = new LinkedHashMap<>();
	}

	/** Where a saved room sits this run: its world corner, size and turn. */
	private record Frame(int x0, int z0, int w, int d, int turn) {
		BlockPos world(int lx, int y, int lz) {
			return switch (turn) {
				case 1 -> new BlockPos(x0 + w - 1 - lz, y, z0 + lx);
				case 2 -> new BlockPos(x0 + w - 1 - lx, y, z0 + d - 1 - lz);
				case 3 -> new BlockPos(x0 + lz, y, z0 + d - 1 - lx);
				default -> new BlockPos(x0 + lx, y, z0 + lz);
			};
		}

		int[] local(BlockPos p) {
			int x = p.getX(), z = p.getZ();
			return switch (turn) {
				case 1 -> new int[]{z - z0, p.getY(), x0 + w - 1 - x};
				case 2 -> new int[]{x0 + w - 1 - x, p.getY(), z0 + d - 1 - z};
				case 3 -> new int[]{z0 + d - 1 - z, p.getY(), x - x0};
				default -> new int[]{x - x0, p.getY(), z - z0};
			};
		}

		Rotation rotation() {
			return switch (turn) {
				case 1 -> Rotation.CLOCKWISE_90;
				case 2 -> Rotation.CLOCKWISE_180;
				case 3 -> Rotation.COUNTERCLOCKWISE_90;
				default -> Rotation.NONE;
			};
		}
	}

	private static final Map<String, Saved> rooms = new HashMap<>();
	/** This run's rooms: their cells (as text) → their key and frame, once found. */
	private static final Map<String, Object[]> found = new HashMap<>();
	private static Object level;
	private static boolean edit;
	private static BlockState picked = Blocks.STONE.defaultBlockState();
	private static int ticks;
	private static boolean loaded;

	private FunnyMap() {
	}

	/** Whether edits show (staff with Funny Map on). */
	public static boolean on() {
		return DungeonMap.INSTANCE != null && DungeonMap.INSTANCE.funny() && Staff.is();
	}

	public static boolean editing() {
		return edit && on();
	}

	public static void toggleEdit() {
		setEdit(!edit);
	}

	public static void setEdit(boolean on) {
		if (on && !on()) {
			say("§cTurn on Funny Map edits in the Dungeon Map settings first.");
			return;
		}
		edit = on;
		say(edit ? "§aEdit mode on. §7Right-click places §f" + picked.getBlock().getName().getString() + "§7, left-click removes, middle-click picks a block. §f/z fmap blocks §7to choose any block, §f/z fmap off §7to stop."
				: "§7Edit mode off.");
	}

	private static final java.util.LinkedList<net.minecraft.world.level.block.Block> RECENT = new java.util.LinkedList<>();

	public static BlockState picked() {
		return picked;
	}

	/** The blocks placed lately, newest first. */
	public static List<net.minecraft.world.level.block.Block> recent() {
		return RECENT;
	}

	/** Chooses the block to place. */
	public static void choose(BlockState state) {
		picked = state;
		RECENT.remove(state.getBlock());
		RECENT.addFirst(state.getBlock());
		while (RECENT.size() > 18) RECENT.removeLast();
		say("§7Placing §f" + state.getBlock().getName().getString());
	}

	/** Chooses a block by its id or name, as typed in /z fmap block. */
	public static void chooseByName(String typed) {
		String q = typed.trim().toLowerCase(java.util.Locale.ROOT).replace("minecraft:", "");
		net.minecraft.world.level.block.Block exact = null, close = null;
		for (var b : BuiltInRegistries.BLOCK) {
			String id = BuiltInRegistries.BLOCK.getKey(b).getPath(), name = b.getName().getString().toLowerCase(java.util.Locale.ROOT);
			if (id.equals(q.replace(' ', '_')) || name.equals(q)) exact = b;
			else if (close == null && (id.contains(q.replace(' ', '_')) || name.contains(q))) close = b;
		}
		var b = exact != null ? exact : close;
		if (b == null || b.defaultBlockState().isAir()) {
			say("§cNo block called \"" + typed + "\".");
			return;
		}
		choose(b.defaultBlockState());
	}

	/** Opens the block picker. */
	public static void openPicker() {
		if (!Staff.is()) return;
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new BlockPickerScreen(mc.screen));
	}

	static void init() {
		load();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || !Area.inDungeon() || !on()) {
				found.clear();
				level = null;
				if (mc.level == null || !Area.inDungeon()) edit = false;
				return;
			}
			if (mc.level != level) {
				level = mc.level;
				found.clear();
			}
			if (++ticks % 2 == 0) apply(mc.level);
		});
		UseBlockCallback.EVENT.register((player, lvl, hand, hit) -> {
			if (!lvl.isClientSide() || !editing()) return InteractionResult.PASS;
			if (hand == net.minecraft.world.InteractionHand.MAIN_HAND) set(hit.getBlockPos().relative(hit.getDirection()), picked);
			return InteractionResult.FAIL;
		});
		AttackBlockCallback.EVENT.register((player, lvl, hand, pos, dir) -> {
			if (!lvl.isClientSide() || !editing()) return InteractionResult.PASS;
			set(pos, Blocks.AIR.defaultBlockState());
			return InteractionResult.FAIL;
		});
	}

	/** Middle-click in edit mode: the looked-at block becomes the one to place. Returns whether it was taken. */
	public static boolean pick() {
		if (!editing()) return false;
		Minecraft mc = Minecraft.getInstance();
		if (mc.hitResult instanceof BlockHitResult bh && bh.getType() == HitResult.Type.BLOCK && mc.level != null) {
			choose(mc.level.getBlockState(bh.getBlockPos()));
		}
		return true;
	}

	/** Called after the server changes blocks: puts edits straight back, so they don't flicker. */
	public static void serverChanged() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null && on() && Area.inDungeon()) apply(mc.level);
	}

	// ------------------------------------------------------------------ rooms

	/** The rooms of this run as cell lists: the map's, and (with the scan) the ones it hasn't shown yet. */
	private static List<List<int[]>> runRooms() {
		List<List<int[]>> out = new ArrayList<>();
		DungeonLayout l = Dungeon.layout();
		if (l == null) return out;
		for (DungeonLayout.Room r : l.rooms) out.add(r.cells());
		if (DungeonMap.INSTANCE != null && DungeonMap.INSTANCE.scanning()) {
			// Scanned cells not on the map, joined into rooms where the scan says they carry on.
			Map<String, DungeonScan.Cell> byPos = new HashMap<>();
			for (DungeonScan.Cell c : DungeonScan.cells())
				if (l.roomAt(l.originX + c.gx() * l.pitch + l.roomSize / 2.0, l.originY + c.gy() * l.pitch + l.roomSize / 2.0) == null)
					byPos.put(c.gx() + "," + c.gy(), c);
			java.util.Set<String> seen = new java.util.HashSet<>();
			for (String k : byPos.keySet()) {
				if (!seen.add(k)) continue;
				List<int[]> cells = new ArrayList<>();
				java.util.ArrayDeque<DungeonScan.Cell> q = new java.util.ArrayDeque<>(List.of(byPos.get(k)));
				while (!q.isEmpty()) {
					DungeonScan.Cell c = q.poll();
					cells.add(new int[]{c.gx(), c.gy()});
					for (String n : new String[]{(c.gx() + 1) + "," + c.gy(), c.gx() + "," + (c.gy() + 1), (c.gx() - 1) + "," + c.gy(), c.gx() + "," + (c.gy() - 1)}) {
						DungeonScan.Cell o = byPos.get(n);
						if (o == null || seen.contains(n)) continue;
						boolean joined = o.gx() == c.gx() + 1 && c.east() == DungeonScan.Link.ROOM || o.gy() == c.gy() + 1 && c.south() == DungeonScan.Link.ROOM
								|| o.gx() == c.gx() - 1 && o.east() == DungeonScan.Link.ROOM || o.gy() == c.gy() - 1 && o.south() == DungeonScan.Link.ROOM;
						if (joined) {
							seen.add(n);
							q.add(o);
						}
					}
				}
				out.add(cells);
			}
		}
		return out;
	}

	/** A room's world box: {x0, z0, w, d}, whole blocks. */
	private static int[] box(List<int[]> cells) {
		DungeonLayout l = Dungeon.layout();
		MapFit fit = Dungeon.fit();
		int gx0 = Integer.MAX_VALUE, gy0 = Integer.MAX_VALUE, gx1 = Integer.MIN_VALUE, gy1 = Integer.MIN_VALUE;
		for (int[] c : cells) {
			gx0 = Math.min(gx0, c[0]);
			gy0 = Math.min(gy0, c[1]);
			gx1 = Math.max(gx1, c[0]);
			gy1 = Math.max(gy1, c[1]);
		}
		int x0 = (int) Math.round(fit.worldX(l.originX + gx0 * l.pitch)), z0 = (int) Math.round(fit.worldZ(l.originY + gy0 * l.pitch));
		int step = (int) MapFit.CELL_BLOCKS;
		return new int[]{x0, z0, (gx1 - gx0) * step + step - 1, (gy1 - gy0) * step + step - 1};
	}

	/** A room's key, the same whichever way it's turned: its cells' middle columns, sorted. */
	private static String key(ClientLevel level, List<int[]> cells) {
		DungeonLayout l = Dungeon.layout();
		MapFit fit = Dungeon.fit();
		List<Integer> cores = new ArrayList<>();
		for (int[] c : cells) {
			int core = DungeonScan.core(level, (int) Math.floor(fit.worldX(l.originX + c[0] * l.pitch + l.roomSize / 2.0)),
					(int) Math.floor(fit.worldZ(l.originY + c[1] * l.pitch + l.roomSize / 2.0)));
			if (core == 0) return null;
			cores.add(core);
		}
		cores.sort(null);
		return cells.size() + ":" + cores.stream().map(Integer::toHexString).reduce((a, b) -> a + "-" + b).orElse("");
	}

	private static int[] probes(ClientLevel level, Frame f) {
		int[] out = new int[PROBES.length];
		for (int i = 0; i < PROBES.length; i++) {
			BlockPos p = f.world(PROBES[i][0], 0, PROBES[i][1]);
			out[i] = DungeonScan.core(level, p.getX(), p.getZ());
		}
		return out;
	}

	/**
	 * Which way a saved room is turned this run, and exactly where it sits: every turn and a couple of blocks' slack
	 * each way are tried against its marker columns, and the best fit wins (if it's good enough).
	 */
	private static Frame locate(ClientLevel level, int[] box, Saved s) {
		Frame best = null;
		int bestHits = 0;
		for (int turn = 0; turn < 4; turn++) {
			// A long room turned a quarter is as long the other way: only turns that fit its box.
			boolean swap = turn % 2 == 1;
			if ((swap ? box[3] : box[2]) != s.w || (swap ? box[2] : box[3]) != s.d) continue;
			for (int dx = -2; dx <= 2; dx++)
				for (int dz = -2; dz <= 2; dz++) {
					Frame f = new Frame(box[0] + dx, box[1] + dz, box[2], box[3], turn);
					int hits = 0;
					for (int i = 0; i < PROBES.length; i++) {
						BlockPos p = f.world(PROBES[i][0], 0, PROBES[i][1]);
						if (DungeonScan.core(level, p.getX(), p.getZ()) == s.probes[i]) hits++;
					}
					if (hits > bestHits) {
						bestHits = hits;
						best = f;
					}
				}
		}
		return bestHits >= PROBES.length * 7 / 10 ? best : null;
	}

	/** This run's frame for a room, found once. Null when it can't be told yet (chunks not in) or it has no edits. */
	private static Object[] room(ClientLevel level, List<int[]> cells, boolean create) {
		String id = cells.stream().map(c -> c[0] + "," + c[1]).sorted().reduce((a, b) -> a + ";" + b).orElse("");
		Object[] got = found.get(id);
		if (got != null && got[1] != null) return got;
		// Not found yet: tried again every couple of seconds, not every tick (it's a lot of blocks to read).
		if (got != null && !create && ticks - (int) got[2] < 40) return null;
		String key = got != null ? (String) got[0] : key(level, cells);
		if (key == null) return null;
		int[] box = box(cells);
		Saved s = rooms.get(key);
		if (s == null) {
			if (!create) {
				found.put(id, new Object[]{key, null, ticks});
				return null;
			}
			// First edit in this room: its frame as it stands is "unturned".
			s = new Saved();
			Frame f = new Frame(box[0], box[1], box[2], box[3], 0);
			s.probes = probes(level, f);
			s.w = box[2];
			s.d = box[3];
			rooms.put(key, s);
			Object[] made = {key, f, ticks};
			found.put(id, made);
			return made;
		}
		Frame f = locate(level, box, s);
		Object[] made = {key, f, ticks};
		found.put(id, made);
		return f == null ? null : made;
	}

	private static void apply(ClientLevel level) {
		if (rooms.isEmpty() || !Dungeon.placed()) return;
		for (List<int[]> cells : runRooms()) {
			Object[] r = room(level, cells, false);
			if (r == null) continue;
			Saved s = rooms.get((String) r[0]);
			Frame f = (Frame) r[1];
			if (s == null || f == null) continue;
			for (Map.Entry<String, String> e : s.blocks.entrySet()) {
				String[] p = e.getKey().split(",");
				BlockPos pos = f.world(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
				if (!level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) continue;
				BlockState want = parse(e.getValue());
				if (want == null) continue;
				want = want.rotate(f.rotation());
				if (level.getBlockState(pos) != want) level.setBlock(pos, want, 3);
			}
		}
	}

	/** An edit at a spot: saved to the room it's in (in that room's own frame), and shown at once. */
	private static void set(BlockPos pos, BlockState state) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || !Dungeon.placed()) return;
		DungeonLayout l = Dungeon.layout();
		MapFit fit = Dungeon.fit();
		DungeonLayout.Room here = l.roomAt(fit.mapX(pos.getX() + 0.5), fit.mapY(pos.getZ() + 0.5));
		List<int[]> cells = here != null ? here.cells() : null;
		if (cells == null) {
			say("§cThat spot isn't in a room the map knows yet.");
			return;
		}
		Object[] r = room(level, cells, true);
		if (r == null) {
			say("§cThis room's blocks haven't loaded yet; try again in a moment.");
			return;
		}
		Saved s = rooms.get((String) r[0]);
		Frame f = (Frame) r[1];
		int[] lp = f.local(pos);
		// Saved unturned, so it turns with the room next time.
		BlockState stored = state.rotate(switch (f.turn) {
			case 1 -> Rotation.COUNTERCLOCKWISE_90;
			case 2 -> Rotation.CLOCKWISE_180;
			case 3 -> Rotation.CLOCKWISE_90;
			default -> Rotation.NONE;
		});
		s.blocks.put(lp[0] + "," + lp[1] + "," + lp[2], BlockStateParser.serialize(stored));
		level.setBlock(pos, state, 3);
		save();
	}

	/** Removes every edit in the room you're standing in. */
	public static void clearHere() {
		Minecraft mc = Minecraft.getInstance();
		DungeonLayout.Room here = Dungeon.roomHere();
		if (mc.level == null || here == null) {
			say("§cStand in a dungeon room first.");
			return;
		}
		Object[] r = room(mc.level, here.cells(), false);
		if (r == null || rooms.remove((String) r[0]) == null) {
			say("§7This room has no edits.");
			return;
		}
		found.clear();
		save();
		say("§aCleared this room's edits. §7They go fully once its blocks are resent (leave and come back).");
	}

	private static BlockState parse(String s) {
		try {
			return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, s, false).blockState();
		} catch (Exception e) {
			return null;
		}
	}

	// ------------------------------------------------------------------ saving

	private static void load() {
		if (loaded) return;
		loaded = true;
		try {
			if (!Files.exists(FILE)) return;
			JsonObject root = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
			for (var e : root.entrySet()) {
				JsonObject o = e.getValue().getAsJsonObject();
				Saved s = new Saved();
				JsonArray pr = o.getAsJsonArray("probes");
				s.probes = new int[pr.size()];
				for (int i = 0; i < pr.size(); i++) s.probes[i] = pr.get(i).getAsInt();
				s.w = o.get("w").getAsInt();
				s.d = o.get("d").getAsInt();
				for (var b : o.getAsJsonObject("blocks").entrySet()) s.blocks.put(b.getKey(), b.getValue().getAsString());
				rooms.put(e.getKey(), s);
			}
		} catch (Exception ignored) {
		}
	}

	private static void save() {
		try {
			JsonObject root = new JsonObject();
			for (var e : rooms.entrySet()) {
				JsonObject o = new JsonObject();
				JsonArray pr = new JsonArray();
				for (int v : e.getValue().probes) pr.add(v);
				o.add("probes", pr);
				o.addProperty("w", e.getValue().w);
				o.addProperty("d", e.getValue().d);
				JsonObject b = new JsonObject();
				e.getValue().blocks.forEach(b::addProperty);
				o.add("blocks", b);
				root.add(e.getKey(), o);
			}
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, GSON.toJson(root));
		} catch (Exception ignored) {
		}
	}

	private static void say(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§8[§dZenith§8] §r" + text));
	}
}
