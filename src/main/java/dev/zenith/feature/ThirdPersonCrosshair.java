package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Anim;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Your own crosshair: in third person, where the game draws none, and in place of the game's in first person. */
public final class ThirdPersonCrosshair extends Feature {
	private static ThirdPersonCrosshair instance;

	enum Style {
		MINECRAFT(5, 2, 1, 0xFFFFFFFF), THIN_CROSS(5, 2, 1, 0xFFFFFFFF), BOLD_CROSS(7, 1, 3, 0xFFFFFFFF), DOT(5, 0, 3, 0xFFFFFFFF), GAP_CROSS(4, 4, 1, 0xFF55FFFF),
		RING(5, 2, 1, 0xFFFFFFFF), CUSTOM(5, 2, 1, 0xFFFFFFFF);

		final int size, gap, thickness, color;

		Style(int size, int gap, int thickness, int color) {
			this.size = size;
			this.gap = gap;
			this.thickness = thickness;
			this.color = color;
		}
	}

	private final ChoiceSetting<Style> style = add(new ChoiceSetting<>("style", "Style", "Minecraft's own crosshair or a shape to start from. Picking one fills in the settings below, which you can then change.", Style.MINECRAFT));
	private final ColorSetting color = add(new ColorSetting("color", "Color", "The crosshair's color.", 0xFFFFFFFF));
	private final IntSetting size = add(new IntSetting("size", "Size", "How long each arm is, or how big the ring is.", 5, 2, 20, "px"));
	private final IntSetting gap = add(new IntSetting("gap", "Gap", "The empty space in the middle of a cross.", 2, 0, 10, "px"));
	private final IntSetting thickness = add(new IntSetting("thickness", "Thickness", "How thick the lines or the dot are. Below 1 makes them thinner than the game's own, down to one pixel of your screen.", 10, 2, 60, "px").tenths());
	private final IntSetting opacity = add(new IntSetting("opacity", "Opacity", "How solid the crosshair is.", 100, 10, 100, "%"));
	private final BoolSetting edge = add(new BoolSetting("edge", "Dark edge", "A thin dark border so it shows on any background.", true));
	private final BoolSetting first = add(new BoolSetting("first", "Show in first person", "Use this crosshair in first person too, in place of the game's own.", false));
	private final BoolSetting back = add(new BoolSetting("back", "Show from behind", "Show the crosshair in the rear third-person view.", true));
	private final BoolSetting front = add(new BoolSetting("front", "Show when facing you", "Show the crosshair in the front-facing third-person view.", false));

	public ThirdPersonCrosshair() {
		super("thirdPersonCrosshair", "Crosshair", "Your own crosshair, with a style, color, size and opacity. It shows in third person (F5), where the game has none, and can replace the game's in first person.", Category.VISUAL, false);
		instance = this;
	}

	@Override
	public void init() {
	}

	private Style lastStyle;
	private int lastNumbers;

	private int numbers() {
		return Objects.hash(color.argb(), size.get(), gap.get(), thickness.get(), edge.on());
	}

	/**
	 * Keeps the style and the settings together: a style that was just picked fills in the settings, and a change to the
	 * settings of Minecraft's own crosshair, which has none, turns it into a custom one.
	 */
	void sync() {
		Style now = style.get();
		if (now != lastStyle) {
			// On the first look at a saved crosshair, only one from before styles filled in the settings is filled in.
			boolean old = size.get() == Style.CUSTOM.size && gap.get() == Style.CUSTOM.gap && thickness.get() == Style.CUSTOM.thickness * 10 && color.argb() == Style.CUSTOM.color;
			if (now != Style.CUSTOM && now != Style.MINECRAFT && (lastStyle != null || old)) {
				size.set(now.size);
				gap.set(now.gap);
				thickness.set(now.thickness * 10);
				color.set(now.color);
				edge.set(true);
			}
			lastStyle = now;
		} else if (now == Style.MINECRAFT && numbers() != lastNumbers) {
			style.set(lastStyle = Style.CUSTOM);
		}
		lastNumbers = numbers();
	}

	public static void draw(GuiGraphicsExtractor g) {
		ThirdPersonCrosshair c = instance;
		Minecraft mc = Minecraft.getInstance();
		if (c == null || !c.enabled() || mc.player == null || mc.options.hideGui || mc.screen != null) return;
		var camera = mc.options.getCameraType();
		if (camera.isFirstPerson()) return;
		if (camera == CameraType.THIRD_PERSON_FRONT ? !c.front.on() : !c.back.on()) return;
		c.paint(g, g.guiWidth(), g.guiHeight());
	}

	/** Draws yours where the game was about to draw its own in first person; false to leave the game's. */
	public static boolean replace(GuiGraphicsExtractor g) {
		if (!replaces()) return false;
		instance.paint(g, g.guiWidth(), g.guiHeight());
		return true;
	}

	/** Whether yours stands in for the game's crosshair in first person. */
	public static boolean replaces() {
		if (instance == null || !instance.enabled() || !instance.first.on()) return false;
		instance.sync();
		return instance.style.get() != Style.MINECRAFT;
	}

	public void paint(GuiGraphicsExtractor g, int width, int height) {
		paint(g, width, height, 1);
	}

	/** Draws it in the middle of an area this big, that many times its size. */
	public void paint(GuiGraphicsExtractor g, int width, int height, int zoom) {
		sync();
		if (style.get() == Style.MINECRAFT) {
			g.blitSprite(RenderPipelines.CROSSHAIR, Identifier.withDefaultNamespace("hud/crosshair"), (width - 15 * zoom) / 2, (height - 15 * zoom) / 2, 15 * zoom, 15 * zoom);
			return;
		}
		Shape shape = shape();
		// Drawn in the screen's own pixels, which are finer than the menu's.
		int fine = scale(), x = (width * fine / zoom - shape.side) / 2, y = (height * fine / zoom - shape.side) / 2;
		g.pose().pushMatrix();
		g.pose().scale(zoom / (float) fine, zoom / (float) fine);
		float solid = opacity.get() / 100f;
		int fill = Anim.withAlpha(color.argb(), (color.argb() >>> 24) / 255f * solid), dark = Anim.withAlpha(0xFF000000, solid);
		for (Bar b : shape.bars) if (!b.edge || edge.on()) g.fill(x + b.x0, y + b.y0, x + b.x1, y + b.y1, b.edge ? dark : fill);
		g.pose().popMatrix();
	}

	private static int scale() {
		return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
	}

	/** How many of the menu's pixels wide it is. */
	public float across() {
		return style.get() == Style.MINECRAFT ? 15 : shape().side / (float) scale();
	}

	record Bar(int x0, int y0, int x1, int y1, boolean edge) {
	}

	/** The crosshair in rectangles that never overlap, so a faint one is as faint everywhere. */
	record Shape(int of, int side, List<Bar> bars) {
	}

	private Shape shape;

	private Shape shape() {
		int fine = scale(), of = Objects.hash(style.get(), size.get(), gap.get(), thickness.get(), fine);
		if (shape == null || shape.of != of) {
			int thick = Math.max(1, Math.round(thickness.get() * fine / 10f));
			// A dark edge thicker than the line it's around would be all you see.
			shape = shape(style.get(), size.get() * fine, gap.get() * fine, thick, Math.min(fine, thick), of);
		}
		return shape;
	}

	static Shape shape(Style style, int arm, int gap, int thick, int rim, int of) {
		// The middle is as wide as the lines are thick, and everything else is measured out from it, so all sides match.
		int reach = style == Style.DOT ? 0 : style == Style.RING ? arm + thick : gap + arm, side = thick + 2 * (reach + rim), from = reach + rim, to = from + thick;
		boolean[][] on = new boolean[side][side];
		double middle = side / 2.0;
		for (int y = 0; y < side; y++) {
			for (int x = 0; x < side; x++) {
				// How far this pixel is outside the middle, each way; 0 within it.
				int dx = x < from ? from - x : x >= to ? x - to + 1 : 0, dy = y < from ? from - y : y >= to ? y - to + 1 : 0;
				on[y][x] = switch (style) {
					case DOT -> dx == 0 && dy == 0;
					case RING -> Math.abs(Math.hypot(x + 0.5 - middle, y + 0.5 - middle) - arm) <= thick / 2.0;
					default -> dx == 0 && dy == 0 ? gap == 0 : (dx == 0 || dy == 0) && dx + dy > gap && dx + dy <= gap + arm;
				};
			}
		}
		boolean[][] wide = widened(on, rim);
		List<Bar> bars = new ArrayList<>();
		for (boolean edge : new boolean[]{true, false}) {
			boolean[][] left = new boolean[side][side];
			for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) left[y][x] = edge ? !on[y][x] && wide[y][x] : on[y][x];
			for (int y = 0; y < side; y++) {
				for (int x = 0; x < side; x++) {
					if (!left[y][x]) continue;
					int x1 = x, y1 = y + 1;
					while (x1 < side && left[y][x1]) x1++;
					while (y1 < side && whole(left[y1], x, x1)) y1++;
					for (int cy = y; cy < y1; cy++) java.util.Arrays.fill(left[cy], x, x1, false);
					bars.add(new Bar(x, y, x1, y1, edge));
				}
			}
		}
		return new Shape(of, side, bars);
	}

	private static boolean whole(boolean[] row, int from, int to) {
		for (int x = from; x < to; x++) if (!row[x]) return false;
		return true;
	}

	/** The shape grown by this many pixels every way: along the rows first, then down the columns. */
	private static boolean[][] widened(boolean[][] on, int by) {
		int n = on.length;
		boolean[][] rows = new boolean[n][n], out = new boolean[n][n];
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) if (on[y][x]) java.util.Arrays.fill(rows[y], Math.max(0, x - by), Math.min(n, x + by + 1), true);
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) if (rows[y][x]) for (int d = Math.max(0, y - by); d <= Math.min(n - 1, y + by); d++) out[d][x] = true;
		return out;
	}
}
