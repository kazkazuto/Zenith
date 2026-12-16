package dev.zenith.feature.mining;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Where you've walked, as points joined by the steps between them. A dead end is a branch with a loose tip that
 * you've since walked away from: it can only have been left the way it was entered.
 */
final class Trail {
	private static final double STEP = 3, SAME = 2.2, FAR = 30;

	final List<Vec3> points = new ArrayList<>();
	final List<int[]> edges = new ArrayList<>();
	private final List<List<Integer>> near = new ArrayList<>();
	private int current = -1;
	private boolean[] dead = new boolean[0];
	private boolean changed = true;

	void clear() {
		points.clear();
		edges.clear();
		near.clear();
		current = -1;
		changed = true;
	}

	void step(Vec3 at) {
		if (current >= 0 && points.get(current).distanceTo(at) < STEP) return;
		int found = -1;
		double best = SAME;
		for (int i = 0; i < points.size(); i++) {
			double d = points.get(i).distanceTo(at);
			if (d < best) {
				best = d;
				found = i;
			}
		}
		if (found == current && found >= 0) return;
		if (found < 0) {
			found = points.size();
			points.add(at);
			near.add(new ArrayList<>());
		}
		// A long jump (a warp) leaves no path to join.
		if (current >= 0 && points.get(current).distanceTo(points.get(found)) <= FAR && !near.get(current).contains(found)) {
			near.get(current).add(found);
			near.get(found).add(current);
			edges.add(new int[]{current, found});
		}
		current = found;
		changed = true;
	}

	/** Which points are on a dead end: loose tips peeled back to where the path forks, never past where you are. */
	boolean[] dead() {
		if (!changed) return dead;
		changed = false;
		dead = new boolean[points.size()];
		int[] degree = new int[points.size()];
		for (int i = 0; i < degree.length; i++) degree[i] = near.get(i).size();
		int[] queue = new int[points.size()];
		int tail = 0;
		// The first point is where you came in, not a tunnel's end.
		for (int i = 1; i < degree.length; i++) if (degree[i] == 1 && i != current) queue[tail++] = i;
		for (int head = 0; head < tail; head++) {
			int p = queue[head];
			dead[p] = true;
			for (int q : near.get(p)) {
				if (dead[q]) continue;
				if (--degree[q] == 1 && q != current && q != 0) queue[tail++] = q;
			}
		}
		return dead;
	}

	@Override
	public String toString() {
		return points.size() + " points, dead " + Arrays.toString(dead());
	}
}
