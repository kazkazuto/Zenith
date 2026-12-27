package dev.zenith.ui;

import dev.zenith.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * What sits where on the Top or Bottom Bar: the bar's own parts and any HUD pieces dropped onto it, each on the left or
 * the right side, in the order you left them. The bar asks for the order when it draws and reports where everything
 * landed, which is what the HUD editor drags.
 */
public final class BarLayout {
	/** A part of a bar: how wide it is and how to draw it from {@code x}. */
	public record Segment(String id, int width, IntConsumer paint) {
	}

	/** Where a part landed, in screen pixels. */
	public record Placed(String id, boolean right, float x, float width) {
		float middle() {
			return x + width / 2;
		}
	}

	/** What the bar drew last: its name, its box, its parts and how to draw it again. */
	private static String bar;
	private static int top, height;
	private static long drawnAt;
	private static final List<Placed> placed = new ArrayList<>();
	private static Consumer<GuiGraphicsExtractor> again;

	private BarLayout() {
	}

	/** Whether a bar is up, so pieces dropped on it belong to it just now. */
	public static boolean active() {
		return bar != null && System.currentTimeMillis() - drawnAt < 500;
	}

	public static boolean docked(Hud.Element e) {
		return Config.get().hudDocked.contains(e.id());
	}

	/**
	 * This bar's two sides in your order: {@code left} and {@code right} are its own parts as they come, and the docked
	 * pieces are added to them.
	 */
	public static List<List<Segment>> arrange(String name, List<Segment> left, List<Segment> right, GuiGraphicsExtractor g, int barY, int barHeight) {
		List<Segment> all = new ArrayList<>(left);
		all.addAll(right);
		boolean editing = Hud.editing();
		for (String id : Config.get().hudDocked) {
			Hud.Element e = Hud.byId(id);
			if (e == null || !e.available() || !e.switchedOn()) continue;
			int[] size = e.size(editing);
			if (size == null) continue;
			float scale = Math.min(1f, (barHeight - 3f) / size[1]);
			float down = barY + (float) Math.floor((barHeight - size[1] * scale) / 2f);
			all.add(new Segment("el:" + id, (int) Math.ceil((size[0] - 2 * e.inset()) * scale), x -> Hud.paintDocked(g, e, x, down, scale, editing)));
		}
		List<String> savedLeft = Config.get().barOrder.getOrDefault(name + ".left", List.of());
		List<String> savedRight = Config.get().barOrder.getOrDefault(name + ".right", List.of());
		List<Segment> onLeft = new ArrayList<>(), onRight = new ArrayList<>();
		for (int i = 0; i < all.size(); i++) {
			Segment s = all.get(i);
			boolean originallyRight = i >= left.size() && i < left.size() + right.size();
			boolean toRight = savedRight.contains(s.id()) || originallyRight && !savedLeft.contains(s.id());
			(toRight ? onRight : onLeft).add(s);
		}
		sort(onLeft, savedLeft);
		sort(onRight, savedRight);
		return List.of(onLeft, onRight);
	}

	/** Saved parts in their saved order; ones never moved keep where they came. */
	private static void sort(List<Segment> side, List<String> saved) {
		if (saved.isEmpty() || side.size() < 2) return;
		side.sort(java.util.Comparator.comparingInt(s -> {
			int index = saved.indexOf(s.id());
			return index < 0 ? saved.size() : index;
		}));
	}

	/** Starts a bar's report of a frame; {@code draw} draws the whole bar again. */
	public static void begin(String name, int barY, int barHeight, Consumer<GuiGraphicsExtractor> draw) {
		bar = name;
		top = barY;
		height = barHeight;
		again = draw;
		drawnAt = System.currentTimeMillis();
		placed.clear();
	}

	/** A bar that is only out of the way for a moment (chat open) still holds its pieces. */
	public static void keep(String name) {
		if (name.equals(bar)) drawnAt = System.currentTimeMillis();
	}

	public static void place(String id, boolean right, float x, float width) {
		placed.add(new Placed(id, right, x, width));
	}

	static void redraw(GuiGraphicsExtractor g) {
		if (active() && again != null) again.accept(g);
	}

	static int top() {
		return top;
	}

	static int height() {
		return height;
	}

	static String name() {
		return top == 0 ? "Top Bar" : "Bottom Bar";
	}

	/** Whether a point is on the bar, or near enough to drop onto it. */
	static boolean over(double y) {
		return active() && y >= top - 6 && y <= top + height + 6;
	}

	static Placed at(double x, double y) {
		if (!active() || y < top || y > top + height) return null;
		for (Placed p : placed) if (x >= p.x - 2 && x <= p.x + p.width + 2) return p;
		return null;
	}

	/** Where a part dropped at {@code x} would go: {side (0 left, 1 right), place in that side, the line's x}. */
	static int[] slot(String moving, double x, int screen) {
		boolean right = x >= screen / 2.0;
		List<Placed> side = side(right, moving);
		int index = 0;
		while (index < side.size() && side.get(index).middle() < x) index++;
		float line = side.isEmpty() ? right ? screen - 4 : 4
				: index < side.size() ? side.get(index).x - 3 : side.getLast().x + side.getLast().width + 3;
		return new int[]{right ? 1 : 0, index, Math.round(line)};
	}

	private static List<Placed> side(boolean right, String without) {
		List<Placed> out = new ArrayList<>();
		for (Placed p : placed) if (p.right == right && !p.id.equals(without)) out.add(p);
		out.sort(java.util.Comparator.comparingDouble(Placed::x));
		return out;
	}

	/** Puts {@code id} where {@link #slot} said. */
	static void drop(String id, int[] slot) {
		List<List<String>> sides = new ArrayList<>();
		for (boolean right : new boolean[]{false, true}) {
			List<String> ids = new ArrayList<>();
			for (Placed p : side(right, id)) ids.add(p.id);
			sides.add(ids);
		}
		List<String> into = sides.get(slot[0]);
		into.add(Math.min(slot[1], into.size()), id);
		for (int i = 0; i < 2; i++) {
			String key = bar + (i == 0 ? ".left" : ".right");
			List<String> next = new ArrayList<>(sides.get(i));
			// Parts not on show just now (gems in a dungeon) keep their place in the list.
			for (String old : Config.get().barOrder.getOrDefault(key, List.of())) {
				if (!old.equals(id) && !next.contains(old) && !sides.get(1 - i).contains(old)) next.add(old);
			}
			Config.get().barOrder.put(key, next);
		}
		if (id.startsWith("el:") && !Config.get().hudDocked.contains(id.substring(3))) Config.get().hudDocked.add(id.substring(3));
	}

	static void undock(String id) {
		Config.get().hudDocked.remove(id);
		for (List<String> order : Config.get().barOrder.values()) order.remove("el:" + id);
	}

	/** The bar's own order back as it started. */
	static void resetOrder() {
		Config.get().barOrder.remove(bar + ".left");
		Config.get().barOrder.remove(bar + ".right");
	}
}
