package dev.zenith.feature.dungeon.puzzle;

import dev.zenith.core.World;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The puzzles read from the room's blocks: Creeper Beams, Ice Fill and Ice Path. */
final class BuiltSolvers {
	private static final int[] COLORS = {0xFF55FF55, 0xFFFFFF55, 0xFFFF55FF, 0xFF55FFFF, 0xFFFFAA00, 0xFFFF5555};

	private int ticks;
	private Entity creeper;
	private List<BlockPos[]> beams = List.of();
	private List<Vec3> fill = List.of(), path = List.of();
	private Set<Long> filled = Set.of();

	void reset() {
		creeper = null;
		beams = List.of();
		fill = path = List.of();
		filled = Set.of();
	}

	// ------------------------------------------------------------------ Creeper Beams

	void creeper(Minecraft mc) {
		if (ticks % 20 != 0) return;
		Entity found = null;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.getType() == EntityType.CREEPER && e.distanceToSqr(mc.player) < 576) found = e;
		}
		if (found == null) {
			creeper = null;
			beams = List.of();
			return;
		}
		if (found == creeper && !beams.isEmpty()) return;
		creeper = found;
		Vec3 heart = found.getBoundingBox().getCenter();
		BlockPos at = BlockPos.containing(heart);
		List<BlockPos> lamps = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-16, -12, -16), at.offset(16, 12, 16))) {
			BlockState s = mc.level.getBlockState(p);
			if ((s.is(Blocks.SEA_LANTERN) || s.is(Blocks.PRISMARINE)) && exposed(mc, p)) lamps.add(p.immutable());
		}
		if (lamps.size() < 4 || lamps.size() > 200) {
			beams = List.of();
			return;
		}
		// Pairs whose line runs through the creeper, the closest to its heart first, each lantern used once.
		record Candidate(BlockPos a, BlockPos b, double off) {
		}
		List<Candidate> all = new ArrayList<>();
		for (int i = 0; i < lamps.size(); i++) {
			for (int j = i + 1; j < lamps.size(); j++) {
				Vec3 a = Vec3.atCenterOf(lamps.get(i)), ab = Vec3.atCenterOf(lamps.get(j)).subtract(a);
				if (ab.lengthSqr() < 4) continue;
				double t = heart.subtract(a).dot(ab) / ab.lengthSqr();
				double off = a.add(ab.scale(t)).distanceTo(heart);
				if (t >= 0.25 && t <= 0.75 && off <= 1.2) all.add(new Candidate(lamps.get(i), lamps.get(j), off));
			}
		}
		all.sort(Comparator.comparingDouble(Candidate::off));
		Set<BlockPos> used = new HashSet<>();
		List<BlockPos[]> out = new ArrayList<>();
		for (Candidate c : all) {
			if (used.contains(c.a) || used.contains(c.b)) continue;
			used.add(c.a);
			used.add(c.b);
			out.add(new BlockPos[]{c.a, c.b});
		}
		beams = out;
	}

	private static boolean exposed(Minecraft mc, BlockPos p) {
		for (var side : net.minecraft.core.Direction.values()) if (mc.level.getBlockState(p.relative(side)).isAir()) return true;
		return false;
	}

	// ------------------------------------------------------------------ Ice Fill

	/** A path over every unstepped ice block, from where you stand or the nearest one you could start on. */
	void iceFill(Minecraft mc) {
		if (ticks % 10 != 0) return;
		BlockPos at = mc.player.blockPosition();
		BlockPos nearest = null;
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-10, -3, -10), at.offset(10, 1, 10))) {
			if (!mc.level.getBlockState(p).is(Blocks.ICE) || !mc.level.getBlockState(p.above()).isAir()) continue;
			if (nearest == null || p.distSqr(at) < nearest.distSqr(at)) nearest = p.immutable();
		}
		if (nearest == null) {
			fill = List.of();
			filled = Set.of();
			return;
		}
		// The sheet this belongs to: ice not yet stepped on, and the packed ice already crossed.
		Set<Long> fresh = new HashSet<>(), seen = new HashSet<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(nearest));
		seen.add(cell(nearest));
		while (!queue.isEmpty() && seen.size() <= 80) {
			BlockPos p = queue.removeFirst();
			if (mc.level.getBlockState(p).is(Blocks.ICE)) fresh.add(cell(p));
			for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
				BlockPos n = p.relative(side);
				BlockState s = mc.level.getBlockState(n);
				if ((s.is(Blocks.ICE) || s.is(Blocks.PACKED_ICE)) && mc.level.getBlockState(n.above()).isAir() && seen.add(cell(n))) queue.add(n);
			}
		}
		BlockPos under = BlockPos.containing(mc.player.getX(), nearest.getY() + 0.5, mc.player.getZ());
		boolean standing = seen.contains(cell(under)) && Math.abs(mc.player.getY() - (nearest.getY() + 1)) < 0.6;
		if (fresh.equals(filled) && !fill.isEmpty()) return;
		filled = fresh;
		int y = nearest.getY();
		List<Long> starts = new ArrayList<>(standing ? List.of(cell(under)) : fresh);
		starts.sort(Comparator.comparingDouble(c -> mc.player.distanceToSqr((int) (c >> 32) + 0.5, y + 1, (int) (long) c + 0.5)));
		for (long start : starts.subList(0, Math.min(8, starts.size()))) {
			Set<Long> left = new HashSet<>(fresh);
			left.remove(start);
			List<Long> route = new ArrayList<>(List.of(start));
			if (walk(start, left, route, new int[]{200_000})) {
				fill = route.stream().map(c -> new Vec3((int) (c >> 32) + 0.5, y + 1.06, (int) (long) c + 0.5)).toList();
				return;
			}
		}
		fill = List.of();
	}

	private static long cell(BlockPos p) {
		return ((long) p.getX() << 32) | (p.getZ() & 0xFFFFFFFFL);
	}

	private static List<Long> next(long c, Set<Long> left) {
		int x = (int) (c >> 32), z = (int) c;
		List<Long> out = new ArrayList<>(4);
		for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			long n = ((long) (x + d[0]) << 32) | ((z + d[1]) & 0xFFFFFFFFL);
			if (left.contains(n)) out.add(n);
		}
		return out;
	}

	private static boolean walk(long from, Set<Long> left, List<Long> route, int[] budget) {
		if (left.isEmpty()) return true;
		if (budget[0]-- <= 0) return false;
		List<Long> options = next(from, left);
		// The most cornered block first; it is the one that gets stranded.
		options.sort(Comparator.comparingInt(o -> next(o, left).size()));
		for (long o : options) {
			left.remove(o);
			route.add(o);
			if (connected(o, left) && walk(o, left, route, budget)) return true;
			route.removeLast();
			left.add(o);
		}
		return false;
	}

	/** Whether everything still to cross can be reached from here. */
	private static boolean connected(long from, Set<Long> left) {
		Set<Long> seen = new HashSet<>();
		ArrayDeque<Long> queue = new ArrayDeque<>(List.of(from));
		while (!queue.isEmpty()) {
			for (long n : next(queue.removeFirst(), left)) if (seen.add(n)) queue.add(n);
		}
		return seen.size() == left.size();
	}

	// ------------------------------------------------------------------ Ice Path

	/** The slides that take the silverfish to the chest. */
	void icePath(Minecraft mc) {
		if (ticks % 5 != 0) return;
		Entity fish = null;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e.getType() == EntityType.SILVERFISH && e.distanceToSqr(mc.player) < 1600
					&& mc.level.getBlockState(e.blockPosition().below()).is(Blocks.PACKED_ICE)) fish = e;
		}
		if (fish == null) {
			path = List.of();
			return;
		}
		BlockPos start = fish.blockPosition();
		int y = start.getY() - 1;
		Set<Long> open = new HashSet<>();
		Long goal = null;
		for (BlockPos p : BlockPos.betweenClosed(new BlockPos(start.getX() - 24, y, start.getZ() - 24), new BlockPos(start.getX() + 24, y, start.getZ() + 24))) {
			if (!mc.level.getBlockState(p).is(Blocks.PACKED_ICE)) continue;
			BlockPos above = p.above();
			BlockState s = mc.level.getBlockState(above);
			if (s.is(Blocks.CHEST) || s.is(Blocks.TRAPPED_CHEST)) goal = cell(above);
			else if (s.getCollisionShape(mc.level, above).isEmpty()) open.add(cell(above));
		}
		if (goal == null) {
			path = List.of();
			return;
		}
		open.add(goal);
		Map<Long, Long> came = new HashMap<>();
		ArrayDeque<Long> queue = new ArrayDeque<>(List.of(cell(start)));
		came.put(cell(start), cell(start));
		while (!queue.isEmpty() && !came.containsKey(goal)) {
			long from = queue.removeFirst();
			for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				long at = from;
				// It slides until the next block is closed, or it reaches the chest.
				while (at != goal) {
					long n = ((long) ((int) (at >> 32) + d[0]) << 32) | (((int) at + d[1]) & 0xFFFFFFFFL);
					if (!open.contains(n)) break;
					at = n;
				}
				if (at != from && !came.containsKey(at)) {
					came.put(at, from);
					queue.add(at);
				}
			}
		}
		List<Vec3> out = new ArrayList<>();
		if (came.containsKey(goal)) {
			long at = goal;
			while (true) {
				out.add(new Vec3((int) (at >> 32) + 0.5, start.getY() + 0.1, (int) at + 0.5));
				if (at == cell(start)) break;
				at = came.get(at);
			}
			java.util.Collections.reverse(out);
		}
		path = out;
	}

	void advance() {
		ticks++;
	}

	void paint(Minecraft mc) {
		for (int i = 0; i < beams.size(); i++) {
			BlockPos a = beams.get(i)[0], b = beams.get(i)[1];
			// Both lanterns already turned: that beam is done.
			if (mc.level.getBlockState(a).is(Blocks.PRISMARINE) && mc.level.getBlockState(b).is(Blocks.PRISMARINE)) continue;
			int color = COLORS[i % COLORS.length];
			World.line(Vec3.atCenterOf(a), Vec3.atCenterOf(b), color, 3f, true);
			World.block(a, color, true, true);
			World.block(b, color, true, true);
		}
		for (int i = 1; i < fill.size(); i++) World.line(fill.get(i - 1), fill.get(i), i == 1 ? 0xFF5CE65C : 0xFF55FFFF, i == 1 ? 6f : 3f, true);
		for (int i = 1; i < path.size(); i++) World.line(path.get(i - 1), path.get(i), i == 1 ? 0xFF5CE65C : 0xFFFFD84D, i == 1 ? 6f : 3f, true);
	}
}
