package dev.zenith.cape;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * A cape that matches your armour: the chestplate's colour (a leather chestplate's dye included), or the whole
 * set as a gradient from chestplate down through leggings to boots. A still picture; it's made again when a colour changes.
 */
final class ArmorSource implements CapeSource {
	private final int[] stops;
	private final boolean fullSet;
	final long key;
	private final int[][] cache = new int[2][];

	ArmorSource(int[] rgbStops, boolean fullSet) {
		this.stops = rgbStops;
		this.fullSet = fullSet;
		long k = fullSet ? 1 : 0;
		for (int s : rgbStops) k = k * 31 + s;
		this.key = k;
	}

	/** The colour of one armour piece (0xRRGGBB), or -1 for none. */
	static int colourOf(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return -1;
		String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
		if (path.contains("leather") || stack.get(DataComponents.DYED_COLOR) != null) return DyedItemColor.getOrDefault(stack, 0xA06540) & 0xFFFFFF;
		if (path.contains("netherite")) return 0x4A4450;
		if (path.contains("diamond")) return 0x4AE0D4;
		if (path.contains("golden") || path.contains("gold")) return 0xF5D246;
		if (path.contains("iron")) return 0xD4D4D4;
		if (path.contains("chainmail")) return 0x969AA6;
		if (path.contains("copper")) return 0xC46E50;
		if (path.contains("turtle")) return 0x46A03C;
		if (path.contains("elytra")) return 0x8C8C9A;
		return 0x888888;
	}

	/** The stops for a player's armour: just the chestplate, or chestplate, leggings and boots. Null if wearing none. */
	static ArmorSource of(ItemStack chest, ItemStack legs, ItemStack feet, boolean fullSet) {
		int c = colourOf(chest), l = colourOf(legs), f = colourOf(feet);
		if (fullSet) {
			if (c < 0 && l < 0 && f < 0) return null;
			int first = c >= 0 ? c : l >= 0 ? l : f;
			int second = l >= 0 ? l : first, third = f >= 0 ? f : second;
			return new ArmorSource(new int[]{first, first, second, third}, true);
		}
		if (c < 0) return null;
		return new ArmorSource(new int[]{c}, false);
	}

	@Override
	public int frames() {
		return 1;
	}

	@Override
	public int durationMs(int frame) {
		return 1000;
	}

	@Override
	public synchronized int[] frame(boolean longShape, int f) {
		int s = longShape ? 1 : 0;
		if (cache[s] == null) cache[s] = build(WIDTH, CapeSource.height(longShape));
		return cache[s];
	}

	private int[] build(int w, int h) {
		int[] o = new int[w * h];
		for (int y = 0; y < h; y++) {
			double v = y / (double) h;
			double pos = v * (stops.length - 1);
			int i = Math.min(stops.length - 2, (int) pos);
			double t = stops.length == 1 ? 0 : pos - i;
			int a = stops[Math.max(0, i)], b = stops[Math.min(stops.length - 1, Math.max(0, i) + 1)];
			double r = lerp((a >> 16) & 255, (b >> 16) & 255, t), g = lerp((a >> 8) & 255, (b >> 8) & 255, t), bl = lerp(a & 255, b & 255, t);
			for (int x = 0; x < w; x++) {
				// A faint weave, a darker hem at the bottom and a trim down each side.
				double weave = ((x / 5 + y / 5) % 2 == 0) ? 1.0 : 0.94;
				double shade = weave * (1 - 0.30 * Math.pow(v, 4));
				boolean edge = x < 5 || x >= w - 5 || y >= h - 6;
				double k = edge ? 0.62 : shade;
				o[y * w + x] = abgr(r * k, g * k, bl * k);
			}
		}
		return o;
	}

	private static double lerp(double a, double b, double t) {
		return a + (b - a) * t;
	}

	static int abgr(double r, double g, double b) {
		int ri = (int) Math.max(0, Math.min(255, r)), gi = (int) Math.max(0, Math.min(255, g)), bi = (int) Math.max(0, Math.min(255, b));
		return 0xFF000000 | bi << 16 | gi << 8 | ri;
	}
}
