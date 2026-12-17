package dev.zenith.ui;

import dev.zenith.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Drag Zenith's HUD elements where you want them and scroll over one to resize it. Right-click one to put it back as it
 * started. A dragged element snaps to the screen's middle and edges and lines up with the others; hold Shift to place it freely.
 */
public final class HudEditorScreen extends Screen {
	private final Screen parent;
	private Hud.Element dragging;
	/** The stretch handle being pulled: whose, which side, and how things were when it was taken hold of. */
	private Hud.Element pulling;
	private int side, pullX, pullY;
	private int[] pullSize, pullBox;
	private static final int LEFT = 0, RIGHT = 1, TOP = 2, BOTTOM = 3;
	private int grabX, grabY;
	/** The part of the bar being dragged, and where it would land. */
	private String carried;
	private int[] slot;
	private int carriedX;
	/** The lines the dragged element has snapped to, -1 for none. */
	private int guideX = -1, guideY = -1;
	/** The elements picked out together, and the box being drawn round them: -1 when none is. */
	private final java.util.Set<Hud.Element> selected = new java.util.LinkedHashSet<>();
	private int boxX = -1, boxY = -1, boxToX, boxToY;
	/** How near, in screen pixels, snaps; and the gap it keeps from the screen's edges. */
	private static final int REACH = 5, MARGIN = 4, NEAR = 24, GAP = 1;

	public HudEditorScreen(Screen parent) {
		super(Component.literal("Zenith HUD"));
		this.parent = parent;
	}

	/** Whether the editor leaves out what has nothing on screen right now. */
	private boolean shown(Hud.Element e) {
		return e.available() && e.switchedOn() && (!Config.get().hudOnlyShown || e.keepInEditor() || e.size(false) != null);
	}

	private static String filterLabel() {
		return Config.get().hudOnlyShown ? "Show everything" : "Hide what's not on screen";
	}

	@Override
	protected void init() {
		addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.literal(filterLabel()), b -> {
			Config.get().hudOnlyShown = !Config.get().hudOnlyShown;
			b.setMessage(Component.literal(filterLabel()));
		}).bounds(width / 2 - 80, height / 2 + 10, 160, 20).build());
		addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.literal(gridLabel()), b -> {
			Config.get().hudGrid = !Config.get().hudGrid;
			b.setMessage(Component.literal(gridLabel()));
		}).bounds(width / 2 - 80, height / 2 + 58, 160, 20).build());
		if (dev.zenith.feature.StatBars.numbersOnBars() != null) {
			addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.literal(numbersLabel()), b -> {
				dev.zenith.feature.StatBars.toggleNumbersOnBars();
				b.setMessage(Component.literal(numbersLabel()));
			}).bounds(width / 2 - 80, height / 2 + 34, 160, 20).build());
		}
	}

	private static String gridLabel() {
		return "Grid: " + (Config.get().hudGrid ? "On" : "Off");
	}

	private static String numbersLabel() {
		return "Numbers on the bars: " + (Boolean.TRUE.equals(dev.zenith.feature.StatBars.numbersOnBars()) ? "On" : "Off");
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		Draw.rect(g, 0, 0, width, height, 0x66000000);
		// A faint grid, to line things up by.
		if (Config.get().hudGrid) {
			for (int x = 0; x < width; x += 20) Draw.rect(g, x, 0, 1, height, 0x10FFFFFF);
			for (int y = 0; y < height; y += 20) Draw.rect(g, 0, y, width, 1, 0x10FFFFFF);
		}
		Draw.textCentered(g, font, "Drag to move · scroll to resize · pull a bar's handles to stretch it · right-click to reset · Esc when done", width / 2, height / 2 - 14, Theme.MUTED);
		Draw.textCentered(g, font, "Drag across empty space to pick several and move them together", width / 2, height / 2 - 2, Theme.MUTED);

		if (BarLayout.active()) {
			// The bar again, on solid ground, so it's plain where things can go.
			int top = BarLayout.top(), tall = BarLayout.height();
			g.nextStratum();
			Draw.rect(g, 0, top, width, tall, 0xFF1D2130);
			BarLayout.redraw(g);
			Draw.rect(g, 0, top == 0 ? tall : top - 1, width, 1, Theme.accent());
			Draw.textCentered(g, font, BarLayout.name() + " · drop pieces here, drag to reorder", width / 2, top == 0 ? tall + 4 : top - 12, Theme.MUTED);
		}
		if (guideX >= 0) Draw.rect(g, Math.min(guideX, width - 1), 0, 1, height, Theme.accent(guideX, 0));
		if (guideY >= 0) Draw.rect(g, 0, Math.min(guideY, height - 1), width, 1, Theme.accent(0, guideY));

		Hud.Element named = null;
		for (Hud.Element e : Hud.elements()) {
			if (!shown(e) || BarLayout.active() && BarLayout.docked(e)) continue;
			int[] b = Hud.draw(g, e, true);
			if (b == null) continue;
			boolean over = dragging == e || selected.contains(e) || Draw.inside(mouseX, mouseY, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4);
			Draw.roundOutline(g, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4, 3, over ? Theme.accent(b[0], b[1]) : 0x60FFFFFF);
			// Names would cover each other: only the one you're on says what it is.
			if (dragging == e || dragging == null && boxX < 0 && Draw.inside(mouseX, mouseY, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4) && named == null) named = e;
		}
		if (named != null) {
			String label = named.name() + (Math.abs(Hud.scale(named) - 1f) > 0.001f ? " · " + Math.round(Hud.scale(named) * 100) + "%" : "")
					+ (named.fades() ? " · box " + Math.round(Hud.opacity(named) * 100) + "% · Ctrl+scroll" : "");
			int w = font.width(label) + 8;
			int x = Math.clamp(mouseX + 8, 2, Math.max(2, width - w - 2)), y = mouseY + 22 > height ? mouseY - 18 : mouseY + 10;
			g.nextStratum();
			Draw.round(g, x, y, w, 14, 4, 0xF0101014);
			Draw.text(g, font, label, x + 4, y + 3, Theme.TEXT);
		}
		Hud.Element held = pulling != null ? pulling : dragging == null && boxX < 0 ? handled(mouseX, mouseY) : null;
		if (held != null) {
			int[] b = Hud.box(held, true, width, height);
			if (b != null) {
				for (int i = 0; i < 4; i++) {
					int[] h = handle(b, i);
					boolean on = pulling != null ? side == i : Draw.inside(mouseX, mouseY, h[0] - 1, h[1] - 1, h[2] + 2, h[3] + 2);
					Draw.rect(g, h[0] - 1, h[1] - 1, h[2] + 2, h[3] + 2, 0xFF101014);
					Draw.rect(g, h[0], h[1], h[2], h[3], on ? 0xFFFFFFFF : Theme.accent(h[0], h[1]));
				}
			}
		}
		int[] bin = bin();
		if (bin != null) {
			boolean over = Draw.inside(mouseX, mouseY, bin[0], bin[1], bin[2], bin[3]);
			Draw.round(g, bin[0], bin[1], bin[2], bin[3], 6, over ? 0xF0A82A2A : 0xE0261416);
			Draw.roundOutline(g, bin[0], bin[1], bin[2], bin[3], 6, over ? 0xFFFF8080 : 0x80FF5555);
			Draw.textCentered(g, font, "\uD83D\uDDD1 Trash: turn it off", bin[0] + bin[2] / 2, bin[1] + 8, over ? 0xFFFFFFFF : 0xFFFF9090);
		}
		if (boxX >= 0) {
			int x = Math.min(boxX, boxToX), y = Math.min(boxY, boxToY), w = Math.abs(boxToX - boxX), h = Math.abs(boxToY - boxY);
			Draw.rect(g, x, y, w, h, 0x30FFFFFF);
			Draw.roundOutline(g, x, y, Math.max(1, w), Math.max(1, h), 0, Theme.accent(x, y));
		}
		if (slot != null) {
			Draw.rect(g, Math.clamp(slot[2], 1, width - 3), BarLayout.top(), 2, BarLayout.height(), 0xFFFFFFFF);
			if (carried != null) Draw.rect(g, carriedX - 6, mouseY - 1, 12, 2, Theme.accent());
		}
	}

	/** The trash bin {x, y, w, h}, there while something that can be switched off is being dragged by a bar; else null. */
	private int[] bin() {
		boolean can = carried != null || dragging != null && selected.size() <= 1 && dragging.removable();
		if (!can || !BarLayout.active()) return null;
		int w = 140, h = 24;
		return new int[]{width / 2 - w / 2, BarLayout.top() == 0 ? BarLayout.height() + 18 : BarLayout.top() - h - 18, w, h};
	}

	private Hud.Element under(double mx, double my) {
		for (Hud.Element e : Hud.elements()) {
			if (!shown(e) || BarLayout.active() && BarLayout.docked(e)) continue;
			int[] b = Hud.box(e, true, width, height);
			if (b != null && Draw.inside(mx, my, b[0] - 2, b[1] - 2, b[2] + 4, b[3] + 4)) return e;
		}
		return null;
	}

	/** A stretch handle {x, y, w, h}: just outside the middle of one side, so a thin bar can still be dragged by its body. */
	private static int[] handle(int[] b, int side) {
		int midX = b[0] + b[2] / 2 - 3, midY = b[1] + b[3] / 2 - 3;
		return switch (side) {
			case LEFT -> new int[]{b[0] - 8, midY, 5, 6};
			case RIGHT -> new int[]{b[0] + b[2] + 3, midY, 5, 6};
			case TOP -> new int[]{midX, b[1] - 8, 6, 5};
			default -> new int[]{midX, b[1] + b[3] + 3, 6, 5};
		};
	}

	/** The stretchable element whose box or handles the mouse is on. */
	private Hud.Element handled(double mx, double my) {
		// A handle wins over a neighbor's body.
		for (Hud.Element e : Hud.elements()) if (sideAt(e, mx, my) >= 0) return e;
		Hud.Element e = under(mx, my);
		return e != null && e.stretch() != null ? e : null;
	}

	/** Which of an element's handles the mouse is on, or -1. */
	private int sideAt(Hud.Element e, double mx, double my) {
		if (!shown(e) || e.stretch() == null || BarLayout.active() && BarLayout.docked(e)) return -1;
		int[] b = Hud.box(e, true, width, height);
		if (b == null) return -1;
		for (int i = 0; i < 4; i++) {
			int[] h = handle(b, i);
			if (Draw.inside(mx, my, h[0] - 1, h[1] - 1, h[2] + 2, h[3] + 2)) return i;
		}
		return -1;
	}

	/** Stretches the bar by how far its handle has been pulled, keeping the far side where it was. */
	private void pull(double mx, double my) {
		float scale = Hud.scale(pulling);
		int dx = Math.round((float) (mx - pullX) / scale), dy = Math.round((float) (my - pullY) / scale);
		int w = pullSize[0], h = pullSize[1];
		if (side == LEFT) w -= dx;
		if (side == RIGHT) w += dx;
		if (side == TOP) h -= dy;
		if (side == BOTTOM) h += dy;
		pulling.stretch(w, h);
		int[] size = pulling.size(true);
		if (size == null) return;
		int newW = Math.round(size[0] * scale), newH = Math.round(size[1] * scale);
		int x = side == LEFT ? pullBox[0] + pullBox[2] - newW : pullBox[0];
		int y = side == TOP ? pullBox[1] + pullBox[3] - newH : pullBox[1];
		Hud.move(pulling, x, y, width, height);
	}

	private boolean ctrlDown() {
		var window = net.minecraft.client.Minecraft.getInstance().getWindow();
		return com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL)
				|| com.mojang.blaze3d.platform.InputConstants.isKeyDown(window, org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_CONTROL);
	}

	/** Scrolling over an element makes it bigger (up) or smaller (down). */
	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		Hud.Element e = under(mx, my);
		if (e == null || dy == 0) return super.mouseScrolled(mx, my, dx, dy);
		// Control and scroll: how see-through it is. Plain scroll: how big.
		if (ctrlDown()) Hud.fade(e, dy > 0 ? 1 : -1);
		else Hud.resize(e, dy > 0 ? 1 : -1);
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		BarLayout.Placed part = BarLayout.at(event.x(), event.y());
		if (part != null) {
			// Right-click takes a dropped piece off the bar, or puts the bar's own order back.
			if (event.button() == 1) {
				if (part.id().startsWith("el:")) BarLayout.undock(part.id().substring(3));
				else BarLayout.resetOrder();
			} else {
				carried = part.id();
				carriedX = (int) event.x();
			}
			return true;
		}
		if (event.button() == 0) {
			for (Hud.Element stretchable : Hud.elements()) {
				int at = sideAt(stretchable, event.x(), event.y());
				if (at < 0) continue;
				pulling = stretchable;
				side = at;
				pullX = (int) event.x();
				pullY = (int) event.y();
				pullSize = stretchable.stretch();
				pullBox = Hud.box(stretchable, true, width, height);
				selected.clear();
				return true;
			}
		}
		Hud.Element e = under(event.x(), event.y());
		if (e == null) {
			if (super.mouseClicked(event, doubleClick)) return true;
			selected.clear();
			if (event.button() == 0) {
				boxX = boxToX = (int) event.x();
				boxY = boxToY = (int) event.y();
			}
			return true;
		}
		if (!selected.contains(e)) selected.clear();
		if (event.button() == 1) {
			Hud.reset(e);
			return true;
		}
		int[] b = Hud.box(e, true, width, height);
		dragging = e;
		grabX = (int) event.x() - b[0];
		grabY = (int) event.y() - b[1];
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (pulling != null) {
			pull(event.x(), event.y());
			return true;
		}
		if (carried != null) {
			carriedX = (int) event.x();
			slot = BarLayout.over(event.y()) ? BarLayout.slot(carried, event.x(), width) : null;
			return true;
		}
		if (boxX >= 0) {
			boxToX = (int) event.x();
			boxToY = (int) event.y();
			selected.clear();
			for (Hud.Element e : Hud.elements()) {
				if (!shown(e) || BarLayout.active() && BarLayout.docked(e)) continue;
				int[] b = Hud.box(e, true, width, height);
				if (b != null && b[0] < Math.max(boxX, boxToX) && b[0] + b[2] > Math.min(boxX, boxToX)
						&& b[1] < Math.max(boxY, boxToY) && b[1] + b[3] > Math.min(boxY, boxToY)) selected.add(e);
			}
			return true;
		}
		if (dragging == null) return super.mouseDragged(event, dx, dy);
		int x = (int) event.x() - grabX, y = (int) event.y() - grabY;
		guideX = -1;
		guideY = -1;
		int[] b = Hud.box(dragging, true, width, height);
		if (b != null && !event.hasShiftDown()) {
			List<int[]> others = new ArrayList<>();
			List<int[]> beside = new ArrayList<>(), above = new ArrayList<>();
			for (Hud.Element e : Hud.elements()) {
				if (e == dragging || selected.contains(e) || !shown(e)) continue;
				int[] o = Hud.box(e, true, width, height);
				if (o == null) continue;
				others.add(o);
				// Only what's close by pulls: something across the screen would steal the snap from the one you're next to.
				if (o[1] < y + b[3] + NEAR && o[1] + o[3] > y - NEAR) beside.add(o);
				if (o[0] < x + b[2] + NEAR && o[0] + o[2] > x - NEAR) above.add(o);
			}
			int[] sx = snap(x, b[2], width, above, 0);
			int[] sy = snap(y, b[3], height, beside, 1);
			x = sx[0];
			guideX = sx[1];
			y = sy[0];
			guideY = sy[1];
		}
		if (b != null && selected.size() > 1) {
			moveSelected(x - b[0], y - b[1]);
			return true;
		}
		Hud.move(dragging, x, y, width, height);
		slot = BarLayout.over(event.y()) && Hud.dockable(dragging) ? BarLayout.slot("el:" + dragging.id(), event.x(), width) : null;
		return true;
	}

	/** Moves everything picked out by the same amount, stopping where the first of them meets the screen's edge. */
	private void moveSelected(int dx, int dy) {
		java.util.Map<Hud.Element, int[]> boxes = new java.util.LinkedHashMap<>();
		for (Hud.Element e : selected) {
			int[] b = Hud.box(e, true, width, height);
			if (b == null) continue;
			boxes.put(e, b);
			dx = Math.clamp(dx, Math.min(0, -b[0]), Math.max(0, width - b[2] - b[0]));
			dy = Math.clamp(dy, Math.min(0, -b[1]), Math.max(0, height - b[3] - b[1]));
		}
		for (var one : boxes.entrySet()) Hud.move(one.getKey(), one.getValue()[0] + dx, one.getValue()[1] + dy, width, height);
	}

	/**
	 * Where along one axis an element {@code size} long, dragged to {@code at}, snaps to: {position, guide line or -1}.
	 * The screen's middle takes the element's middle, its edges the near side; another element's sides and middle take
	 * any of the three.
	 */
	private static int[] snap(int at, int size, int screen, List<int[]> others, int axis) {
		int[] best = {at, -1, REACH + 1};
		closer(best, at, (screen - size) / 2, screen / 2);
		closer(best, at, MARGIN, MARGIN);
		closer(best, at, screen - MARGIN - size, screen - MARGIN);
		for (int[] o : others) {
			int start = o[axis], length = o[axis + 2];
			closer(best, at, start + (length - size) / 2, start + length / 2);
			// Snug beside it, with a hair's gap.
			closer(best, at, start + length + GAP, start + length + GAP);
			closer(best, at, start - GAP - size, start - GAP);
			for (int line : new int[]{start, start + length}) {
				closer(best, at, line, line);
				closer(best, at, line - size, line);
			}
		}
		return new int[]{best[0], best[1]};
	}

	private static void closer(int[] best, int at, int to, int line) {
		int d = Math.abs(to - at);
		if (d >= best[2]) return;
		best[0] = to;
		best[1] = line;
		best[2] = d;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		pulling = null;
		int[] bin = bin();
		if (bin != null && Draw.inside((int) event.x(), (int) event.y(), bin[0], bin[1], bin[2], bin[3])) {
			if (carried == null) dragging.turnOff();
			else if (carried.startsWith("el:")) {
				Hud.Element e = Hud.byId(carried.substring(3));
				BarLayout.undock(carried.substring(3));
				if (e != null) e.turnOff();
			} else dev.zenith.feature.TopBar.trash(carried);
			Config.save();
		} else if (carried != null) {
			if (slot != null) BarLayout.drop(carried, slot);
			// Dragged off the bar: a dropped piece comes loose, where you let go.
			else if (carried.startsWith("el:")) {
				Hud.Element e = Hud.byId(carried.substring(3));
				BarLayout.undock(carried.substring(3));
				if (e != null) Hud.move(e, (int) event.x(), (int) event.y(), width, height);
			} else dev.zenith.feature.TopBar.loosen(carried, (int) event.x(), (int) event.y(), width, height);
		} else if (dragging != null && slot != null) {
			// A part that came off the bar goes back as itself, not as a dropped piece.
			if (dragging.id().startsWith("bar.")) {
				dev.zenith.feature.TopBar.rehook(dragging.id());
				BarLayout.drop(dragging.id(), slot);
			} else BarLayout.drop("el:" + dragging.id(), slot);
		}
		carried = null;
		boxX = -1;
		slot = null;
		dragging = null;
		guideX = -1;
		guideY = -1;
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		Config.save();
		if (minecraft != null) minecraft.setScreen(parent);
	}
}
