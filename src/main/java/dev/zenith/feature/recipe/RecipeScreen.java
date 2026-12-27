package dev.zenith.feature.recipe;

import dev.zenith.ui.FrostedScreen;
import dev.zenith.ui.Draw;
import dev.zenith.ui.MenuTooltip;
import dev.zenith.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** One item's recipes and uses, with a way back through the ones you came from; with no item, a searchable list. */
public final class RecipeScreen extends FrostedScreen {
	private static final int W = 248, H = 240, SLOT = 22;

	private record View(String item, boolean uses, int page) {
	}

	private record Area(int x, int y, int w, int h, String item, Runnable press) {
	}

	private final Screen parent;
	private final Deque<View> back = new ArrayDeque<>();
	private final List<Area> areas = new ArrayList<>();
	private View view;
	private EditBox search;
	private String query = "";
	private String over;
	/** The list's glide, in pixels, and the slayers whose recipes are folded open. */
	private float scroll, target;
	private long frame;
	private int viewTop, viewBottom;
	private final java.util.Set<String> open = new java.util.HashSet<>();

	RecipeScreen(Screen parent, String item, boolean uses) {
		super(Component.literal("Recipes"));
		this.parent = parent;
		view = item == null ? new View(null, false, 0) : first(item, uses);
	}

	/** Recipes if there are any and they were asked for, else whichever side has something. */
	private static View first(String item, boolean uses) {
		boolean forge = RecipeViewer.get().forge.on();
		if (uses && Recipes.using(item, forge).isEmpty()) uses = false;
		else if (!uses && Recipes.making(item, forge).isEmpty()) uses = true;
		return new View(item, uses, 0);
	}

	void show(String item, boolean uses) {
		View next = first(item, uses);
		if (next.equals(view)) return;
		back.push(view);
		go(next);
	}

	private void go(View next) {
		view = next;
		rebuildWidgets();
	}

	private int left() {
		return (width - W) / 2;
	}

	private int top() {
		return (height - H) / 2;
	}

	@Override
	protected void init() {
		search = null;
		if (view.item != null) return;
		search = glassField(left() + 10, top() + 22, W - 20, 16, Component.literal("Search items"));
		search.setMaxLength(40);
		search.setValue(query);
		search.setHint(Component.literal("Search..."));
		search.setResponder(text -> {
			query = text;
			view = new View(null, false, 0);
		});
		addRenderableWidget(search);
		setInitialFocus(search);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		areas.clear();
		over = null;
		int x = left(), y = top();
		glassPanel(g, x, y, W, H);
		if (view.item == null) list(g, mouseX, mouseY);
		else recipe(g, mouseX, mouseY);
		super.extractRenderState(g, mouseX, mouseY, delta);
		if (over != null) RecipeViewer.get().tooltip(g, over, mouseX, mouseY);
	}

	/** An item in a box: hovered it names itself, clicked it shows its recipe (right-clicked, its uses). */
	private void slot(GuiGraphicsExtractor g, int x, int y, String item, long count, int mouseX, int mouseY) {
		boolean hover = item != null && Draw.inside(mouseX, mouseY, x, y, SLOT, SLOT);
		Draw.round(g, x, y, SLOT, SLOT, 3, hover ? Theme.CARD_HOVER : Theme.CARD);
		if (item == null) return;
		g.item(RecipeViewer.get().icon(item), x + 3, y + 3);
		if (count > 1) {
			String n = count >= 1_000_000 ? String.format(java.util.Locale.ROOT, "%.1fM", count / 1e6).replace(".0M", "M") : count >= 10_000 ? count / 1000 + "k" : Long.toString(count);
			// Over the icon, the way stack sizes are.
			g.nextStratum();
			Draw.text(g, font, n, x + SLOT - 1 - font.width(n), y + SLOT - 9, 0xFFFFFFFF);
		}
		if (hover) over = item;
		areas.add(new Area(x, y, SLOT, SLOT, item, null));
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean lit, int mouseX, int mouseY, Runnable press) {
		boolean hover = Draw.inside(mouseX, mouseY, x, y, w, 14);
		Draw.round(g, x, y, w, 14, 4, lit || hover ? Theme.CARD_HOVER : Theme.CARD);
		if (lit) Draw.roundOutline(g, x, y, w, 14, 4, Theme.accent());
		Draw.text(g, font, label, x + (w - font.width(label)) / 2, y + 3, lit || hover ? Theme.TEXT : Theme.MUTED);
		areas.add(new Area(x, y, w, 14, null, press));
	}

	private void list(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		var viewer = RecipeViewer.get();
		int x = left(), y = top(), cols = 10;
		Draw.text(g, font, "Recipes", x + 10, y + 9, Theme.TEXT);
		button(g, x + W - 24, y + 5, 16, "\u00d7", false, mouseX, mouseY, this::onClose);

		// The buttons: one for each sort of item, the same as beside your inventory.
		RecipeViewer.Kind[] kinds = RecipeViewer.Kind.values();
		int each = (W - 20) / kinds.length;
		String hint = null;
		for (RecipeViewer.Kind k : kinds) {
			int bx = x + 10 + k.ordinal() * each, by = y + 42;
			boolean hover = Draw.inside(mouseX, mouseY, bx, by, each, 20);
			if (k == RecipeViewer.screenKind) Draw.round(g, bx, by, each, 20, 4, 0x70A070E0);
			else if (hover) Draw.round(g, bx, by, each, 20, 4, 0x40FFFFFF);
			g.item(new net.minecraft.world.item.ItemStack(k.icon), bx + (each - 16) / 2, by + 2);
			if (hover) hint = k.label;
			areas.add(new Area(bx, by, each, 20, null, () -> {
				RecipeViewer.screenKind = k;
				scroll = target = 0;
			}));
		}

		viewTop = y + 66;
		viewBottom = y + H - 22;
		int viewH = viewBottom - viewTop, gx = x + (W - cols * SLOT) / 2;
		// What goes in the list: a plain grid, or for slayers a fold for each.
		record Block(String head, String key, List<String> items) {
		}
		List<String> names = viewer.matching(query).stream().filter(n -> viewer.inKind(n, RecipeViewer.screenKind)).toList();
		List<Block> blocks = new ArrayList<>();
		if (RecipeViewer.screenKind == RecipeViewer.Kind.SLAYER) {
			Recipes.slayers().forEach((slayer, items) -> {
				List<String> mine = items.stream().filter(names::contains).toList();
				if (!mine.isEmpty() || query.isEmpty()) blocks.add(new Block(slayer, slayer, mine));
			});
		} else blocks.add(new Block(null, "", names));

		int total = 0;
		for (Block b : blocks) {
			if (b.head != null) total += 18;
			if (b.head == null || open.contains(b.key) || !query.isEmpty()) total += (b.items.size() + cols - 1) / cols * SLOT;
		}
		long now = System.nanoTime();
		float passed = Math.min(0.1f, (now - frame) / 1e9f);
		frame = now;
		int most = Math.max(0, total - viewH);
		target = Math.clamp(target, 0, most);
		scroll += (target - scroll) * (float) (1 - Math.exp(-passed * 16));
		if (Math.abs(target - scroll) < 0.5f) scroll = target;
		int offset = Math.round(Math.clamp(scroll, 0, most));

		g.enableScissor(x + 4, viewTop, x + W - 4, viewBottom);
		boolean inView = Draw.inside(mouseX, mouseY, x, viewTop, W, viewH);
		int at = viewTop - offset;
		for (Block b : blocks) {
			boolean shown = b.head == null || open.contains(b.key) || !query.isEmpty();
			if (b.head != null) {
				boolean hover = inView && Draw.inside(mouseX, mouseY, gx, at, cols * SLOT, 16);
				Draw.round(g, gx, at, cols * SLOT, 16, 4, hover ? Theme.CARD_HOVER : Theme.CARD);
				Draw.text(g, font, (shown ? "\u25be " : "\u25b8 ") + b.head, gx + 6, at + 4, Theme.TEXT);
				Draw.textRight(g, font, String.valueOf(b.items.size()), gx + cols * SLOT - 6, at + 4, Theme.MUTED);
				if (inView && at >= viewTop - 16 && at < viewBottom) areas.add(new Area(gx, Math.max(at, viewTop), cols * SLOT, 16, null, () -> {
					if (!open.remove(b.key)) open.add(b.key);
				}));
				at += 18;
			}
			if (!shown) continue;
			for (int i = 0; i < b.items.size(); i++) {
				int ix = gx + i % cols * SLOT, iy = at + i / cols * SLOT;
				if (iy + SLOT < viewTop || iy > viewBottom) continue;
				boolean hover = inView && Draw.inside(mouseX, mouseY, ix, iy, SLOT, SLOT);
				Draw.round(g, ix, iy, SLOT, SLOT, 3, hover ? Theme.CARD_HOVER : Theme.CARD);
				g.item(viewer.icon(b.items.get(i)), ix + 3, iy + 3);
				if (hover) {
					over = b.items.get(i);
					areas.add(new Area(ix, iy, SLOT, SLOT, over, null));
				}
			}
			at += (b.items.size() + cols - 1) / cols * SLOT;
		}
		g.disableScissor();
		if (most > 0) {
			int thumb = Math.max(14, viewH * viewH / (viewH + most));
			Draw.rect(g, x + W - 7, viewTop + (viewH - thumb) * offset / most, 2, thumb, 0x80FFFFFF);
		}
		if (names.isEmpty()) Draw.text(g, font, "Nothing by that name.", gx, viewTop + 6, Theme.FAINT);
		String count = names.size() + (names.size() == 1 ? " item" : " items");
		Draw.text(g, font, count, x + (W - font.width(count)) / 2, y + H - 16, Theme.MUTED);
		if (hint != null) MenuTooltip.panel(g, font, hint, mouseX, mouseY, width, height);
	}

	private void pager(GuiGraphicsExtractor g, int y, int page, int pages, int mouseX, int mouseY) {
		int x = left();
		String at = (page + 1) + " / " + pages;
		Draw.text(g, font, at, x + (W - font.width(at)) / 2, y + 3, Theme.MUTED);
		if (pages < 2) return;
		button(g, x + W / 2 - 46, y, 18, "‹", false, mouseX, mouseY, () -> view = new View(view.item, view.uses, page - 1));
		button(g, x + W / 2 + 28, y, 18, "›", false, mouseX, mouseY, () -> view = new View(view.item, view.uses, page + 1));
	}

	private void recipe(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int x = left(), y = top();
		boolean forge = RecipeViewer.get().forge.on();
		var making = Recipes.making(view.item, forge);
		var using = Recipes.using(view.item, forge);
		var shown = view.uses ? using : making;
		int pages = Math.max(1, shown.size()), page = Math.floorMod(view.page, pages);

		g.item(RecipeViewer.get().icon(view.item), x + 8, y + 6);
		Draw.text(g, font, font.plainSubstrByWidth(view.item, W - 76), x + 28, y + 10, Theme.TEXT);
		button(g, x + W - 24, y + 7, 16, "×", false, mouseX, mouseY, this::onClose);
		if (!back.isEmpty()) button(g, x + W - 44, y + 7, 16, "←", false, mouseX, mouseY, () -> go(back.pop()));

		button(g, x + 10, y + 27, 112, "Recipe (" + making.size() + ")", !view.uses, mouseX, mouseY, () -> {
			if (!making.isEmpty()) view = new View(view.item, false, 0);
		});
		button(g, x + 126, y + 27, 112, "Used in (" + using.size() + ")", view.uses, mouseX, mouseY, () -> {
			if (!using.isEmpty()) view = new View(view.item, true, 0);
		});
		if (shown.isEmpty()) return;
		Recipes.Recipe r = shown.get(page);

		String how = r.forge() ? r.process() + " at the forge · " + r.time() : "Crafting";
		Draw.text(g, font, how, x + 10, y + 46, Theme.MUTED);
		int line = 0;
		if (!r.requirement().isEmpty()) for (var part : font.split(Component.literal(r.requirement()), W - 20)) {
			if (line == 2) break;
			g.text(font, part, x + 10, y + 56 + line++ * 9, Theme.FAINT);
		}

		int gy = y + 76;
		if (r.forge() || r.ingredientsOnly()) {
			for (int i = 0; i < r.parts().size() && i < 8; i++) {
				var p = r.parts().get(i);
				slot(g, x + 16 + i % 4 * SLOT, gy + 11 + i / 4 * SLOT, p.name(), p.count(), mouseX, mouseY);
			}
		} else {
			for (int i = 0; i < 9; i++) {
				var p = r.parts().get(i);
				slot(g, x + 38 + i % 3 * SLOT, gy + i / 3 * SLOT, p == null ? null : p.name(), p == null ? 0 : p.count(), mouseX, mouseY);
			}
		}
		Draw.text(g, font, "→", x + 138, gy + SLOT + 7, Theme.MUTED);
		slot(g, x + 168, gy + SLOT, r.result().name(), r.result().count(), mouseX, mouseY);

		// Only worth a row when something in the recipe is itself made.
		if (RecipeViewer.get().totals.on() && r.parts().stream().anyMatch(p -> p != null && !Recipes.making(p.name(), forge).isEmpty())) {
			Draw.text(g, font, "Base materials", x + 10, gy + 3 * SLOT + 6, Theme.MUTED);
			int i = 0;
			for (var e : Recipes.base(r, forge).entrySet()) {
				if (i >= 20) break;
				slot(g, x + 10 + i % 10 * (SLOT + 1), gy + 3 * SLOT + 17 + i / 10 * (SLOT + 1), e.getKey(), e.getValue(), mouseX, mouseY);
				i++;
			}
		}
		pager(g, y + H - 18, page, pages, mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// The mouse's back button goes back.
		if (event.button() == GLFW.GLFW_MOUSE_BUTTON_4 && !back.isEmpty()) {
			go(back.pop());
			return true;
		}
		for (Area a : List.copyOf(areas)) {
			if (!Draw.inside(event.x(), event.y(), a.x, a.y, a.w, a.h)) continue;
			if (a.press != null) a.press.run();
			else show(a.item, event.button() == 1);
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double across, double down) {
		if (view.item == null) target -= (float) down * SLOT * 2;
		else if (down != 0) view = new View(view.item, view.uses, view.page + (down < 0 ? 1 : -1));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (search == null || !search.isFocused()) {
			if (RecipeViewer.get().key(this, event, over)) return true;
			if (event.key() == GLFW.GLFW_KEY_BACKSPACE && !back.isEmpty()) {
				go(back.pop());
				return true;
			}
			// The inventory key closes it, the way it closes the menu underneath.
			if (minecraft.options.keyInventory.matches(event)) {
				onClose();
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		// Back to the menu you came from, unless the server has closed it in the meantime.
		boolean gone = parent instanceof AbstractContainerScreen<?> c && (minecraft.player == null || minecraft.player.containerMenu != c.getMenu());
		minecraft.setScreen(gone ? null : parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
