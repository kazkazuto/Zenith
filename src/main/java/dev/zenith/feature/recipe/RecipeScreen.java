package dev.zenith.feature.recipe;

import dev.zenith.feature.recipe.RecipeViewer.Kind;
import dev.zenith.feature.recipe.RecipeViewer.Type;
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
	private static final int W = 248, H = 256, SLOT = 22;

	/** The recipe tabs: how it is made, what it goes into, and everything it takes from the bottom up. */
	private static final int RECIPE = 0, USES = 1, BASE = 2;

	private record View(String item, int tab, int page) {
		boolean uses() {
			return tab == USES;
		}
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
	private long overCount;
	/** How far down the base items list is, in rows. */
	private int baseRow;
	private static final Type[] TYPES = Type.values();
	private Type type = Type.ALL;
	/** The list's glide, in pixels, and the slayers whose recipes are folded open. */
	private float scroll, target;
	private long frame;
	private int viewTop, viewBottom;
	private final java.util.Set<String> open = new java.util.HashSet<>();

	RecipeScreen(Screen parent, String item, boolean uses) {
		super(Component.literal("Recipes"));
		this.parent = parent;
		view = item == null ? new View(null, RECIPE, 0) : first(item, uses);
	}

	/** Turns to one particular craft of the item being shown, such as the one a pin is for. */
	void craft(Recipes.Recipe r) {
		int page = Recipes.making(view.item, RecipeViewer.get().forge.on()).indexOf(r);
		if (page > 0 && view.tab == RECIPE) go(new View(view.item, RECIPE, page));
	}

	/** Recipes if there are any and they were asked for, else whichever side has something. */
	private static View first(String item, boolean uses) {
		boolean forge = RecipeViewer.get().forge.on();
		if (uses && Recipes.using(item, forge).isEmpty()) uses = false;
		else if (!uses && Recipes.making(item, forge).isEmpty()) uses = true;
		return new View(item, uses ? USES : RECIPE, 0);
	}

	void show(String item, boolean uses) {
		View next = first(item, uses);
		if (next.equals(view)) return;
		back.push(view);
		go(next);
	}

	private void go(View next) {
		view = next;
		baseRow = 0;
		rebuildWidgets();
	}

	private int left() {
		return (width - W + (view.item == null ? rail() + 6 : 0)) / 2;
	}

	private int rail() {
		return width >= W + 140 ? 120 : 30;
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
			scroll = target = 0;
			view = new View(null, RECIPE, 0);
		});
		addRenderableWidget(search);
		setInitialFocus(search);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		areas.clear();
		over = null;
		overCount = 1;
		int x = left(), y = top();
		int extra = view.item == null ? rail() + 6 : 0;
		glassPanel(g, x - extra, y, W + extra, H);
		if (view.item == null) list(g, mouseX, mouseY);
		else recipe(g, mouseX, mouseY);
		super.extractRenderState(g, mouseX, mouseY, delta);
		if (over != null) RecipeViewer.get().tooltip(g, over, overCount, mouseX, mouseY);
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
		if (hover) {
			over = item;
			overCount = count;
		}
		areas.add(new Area(x, y, SLOT, SLOT, item, null));
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean lit, int mouseX, int mouseY, Runnable press) {
		boolean hover = Draw.inside(mouseX, mouseY, x, y, w, 14);
		Draw.round(g, x, y, w, 14, 4, lit || hover ? Theme.CARD_HOVER : Theme.CARD);
		if (lit) Draw.roundOutline(g, x, y, w, 14, 4, Theme.accent());
		Draw.text(g, font, label, x + (w - font.width(label)) / 2, y + 3, lit || hover ? Theme.TEXT : Theme.MUTED);
		areas.add(new Area(x, y, w, 14, null, press));
	}

	private String types(GuiGraphicsExtractor g, int mx, int my, List<String> results) {
		int w = rail(), x = left() - w - 6, y = top();
		Draw.rect(g, x + w + 2, y + 8, 1, H - 16, Theme.LINE);
		if (w > 30) Draw.text(g, font, "Item type", x + 10, y + 9, Theme.MUTED);
		String hint = null;
		int[] counts = new int[TYPES.length];
		for (String name : results) counts[RecipeViewer.get().type(name).ordinal()]++;
		counts[Type.ALL.ordinal()] = results.size();
		for (int i = 0; i < TYPES.length; i++) {
			Type k = TYPES[i];
			int by = y + 22 + i * 21;
			int n = counts[k.ordinal()];
			boolean hover = Draw.inside(mx, my, x + 4, by, w - 8, 20);
			if (type == k || hover) Draw.round(g, x + 4, by, w - 8, 20, 5, type == k
					? dev.zenith.ui.Anim.withAlpha(Theme.accent(), .3f) : Theme.CARD_HOVER);
			if (type == k) Draw.round(g, x + 4, by + 4, 2, 12, 1, Theme.accent());
			g.item(k.icon, x + 7, by + 2);
			if (w > 30) {
				Draw.text(g, font, k.label, x + 26, by + 6, n == 0 ? Theme.FAINT : Theme.TEXT);
				Draw.textRight(g, font, String.valueOf(n), x + w - 8, by + 6, type == k ? Theme.accent() : Theme.MUTED);
			}
			if (hover) hint = k.label + " · " + n;
			areas.add(new Area(x + 4, by, w - 8, 20, null, () -> {
				type = type == k ? Type.ALL : k;
				scroll = target = 0;
			}));
		}
		return hint;
	}

	private void list(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		var viewer = RecipeViewer.get();
		int x = left(), y = top(), cols = 10;
		Draw.text(g, font, RecipeViewer.screenKind == Kind.ALL ? "Recipes" : "Recipes · " + RecipeViewer.screenKind.label, x + 10, y + 9, Theme.TEXT);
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
		// What goes in the list: a plain grid, or for slayers and dragons a fold for each.
		record Block(String head, String key, List<String> items) {
		}
		List<String> results = viewer.matching(query).stream().filter(n -> viewer.inKind(n, RecipeViewer.screenKind)).toList();
		String typeHint = types(g, mouseX, mouseY, results);
		if (typeHint != null) hint = typeHint;
		List<String> names = type == Type.ALL ? results : results.stream().filter(n -> viewer.type(n) == type).toList();
		List<Block> blocks = new ArrayList<>();
		if (RecipeViewer.screenKind == Kind.SLAYER || RecipeViewer.screenKind == Kind.DRAGONS) {
			(RecipeViewer.screenKind == Kind.SLAYER ? Recipes.slayers() : Recipes.dragons()).forEach((slayer, items) -> {
				List<String> mine = items.stream().filter(names::contains).sorted(Recipes.BY_RARITY).toList();
				if (!mine.isEmpty()) blocks.add(new Block(slayer, slayer, mine));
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
			dev.zenith.ui.Scrollbar.draw(g, x+W-7,viewTop,viewH,viewH+most,offset,v -> scroll=target=v);
		}
		if (names.isEmpty()) Draw.text(g, font, "No matching items.", gx, viewTop + 6, Theme.FAINT);
		String count = names.size() + (names.size() == 1 ? " item" : " items");
		Draw.text(g, font, count, x + (W - font.width(count)) / 2, y + H - 16, Theme.MUTED);
		if (hint != null) MenuTooltip.panel(g, font, hint, mouseX, mouseY, width, height);
	}

	private void pager(GuiGraphicsExtractor g, int y, int page, int pages, int mouseX, int mouseY) {
		int x = left();
		String at = (page + 1) + " / " + pages;
		Draw.text(g, font, at, x + (W - font.width(at)) / 2, y + 3, Theme.MUTED);
		if (pages < 2) return;
		button(g, x + W / 2 - 46, y, 18, "‹", false, mouseX, mouseY, () -> view = new View(view.item, view.tab, page - 1));
		button(g, x + W / 2 + 28, y, 18, "›", false, mouseX, mouseY, () -> view = new View(view.item, view.tab, page + 1));
	}

	private void recipe(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int x = left(), y = top();
		boolean forge = RecipeViewer.get().forge.on();
		var making = Recipes.making(view.item, forge);
		var using = Recipes.using(view.item, forge);
		var shown = view.uses() ? using : making;
		int pages = Math.max(1, shown.size()), page = Math.floorMod(view.page, pages);

		g.item(RecipeViewer.get().icon(view.item), x + 8, y + 6);
		Draw.text(g, font, font.plainSubstrByWidth(view.item, W - 76), x + 28, y + 10, Theme.TEXT);
		button(g, x + W - 24, y + 7, 16, "×", false, mouseX, mouseY, this::onClose);
		if (!back.isEmpty()) button(g, x + W - 44, y + 7, 16, "←", false, mouseX, mouseY, () -> go(back.pop()));

		button(g, x + 10, y + 27, 74, "Recipe (" + making.size() + ")", view.tab == RECIPE, mouseX, mouseY, () -> {
			if (!making.isEmpty()) view = new View(view.item, RECIPE, 0);
		});
		button(g, x + 87, y + 27, 74, "Used in (" + using.size() + ")", view.tab == USES, mouseX, mouseY, () -> {
			if (!using.isEmpty()) view = new View(view.item, USES, 0);
		});
		button(g, x + 164, y + 27, 74, "Base items", view.tab == BASE, mouseX, mouseY, () -> {
			if (!making.isEmpty()) view = new View(view.item, BASE, view.page);
		});
		if (shown.isEmpty()) return;
		Recipes.Recipe r = shown.get(page);
		boolean pinned = RecipePins.pinned(r);
		button(g, x + W - 59, y + H - 18, 49, pinned ? "Unpin" : "Pin", pinned, mouseX, mouseY, () -> RecipePins.toggle(r));

		String how = "Anvil".equals(r.process()) ? "Combined at the anvil" : r.forge() ? r.process() + " at the forge · " + r.time() : "Crafting";
		Draw.text(g, font, how, x + 10, y + 46, Theme.MUTED);
		int line = 0;
		if (!r.requirement().isEmpty()) for (var part : font.split(Component.literal(r.requirement()), W - 20)) {
			if (line == 2) break;
			g.text(font, part, x + 10, y + 56 + line++ * 9, Theme.FAINT);
		}

		if (view.tab == BASE) {
			materials(g, "Everything it takes, from the bottom up", Recipes.base(r, forge), x, y + 76, mouseX, mouseY);
			pager(g, y + H - 18, page, pages, mouseX, mouseY);
			return;
		}
		if (!r.forge()) button(g, x + 10, y + H - 18, 62, "DragSim ↗", false, mouseX, mouseY, () -> ServerRecipe.open(r.result().name()));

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

		if (RecipeViewer.get().totals.on()) {
			var direct = new java.util.LinkedHashMap<String, Long>();
			for (var p : r.parts()) if (p != null) direct.merge(p.name(), (long) p.count(), Long::sum);
			materials(g, dev.zenith.feature.price.SackPrices.countsKnown() ? "Materials · you have / need"
					: "Materials · sacks need /zenith on", direct, x, gy + 3 * SLOT + 6, mouseX, mouseY);
		}
		pager(g, y + H - 18, page, pages, mouseX, mouseY);
	}

	/** What a craft takes and how much of it you have, one to a row, or two to a row when there are many. */
	private void materials(GuiGraphicsExtractor g, String heading, java.util.Map<String, Long> need, int x, int y,
			int mouseX, int mouseY) {
		Draw.text(g, font, heading, x + 10, y, Theme.MUTED);
		// Under a grid there are five rows: past that they pair up. The base items have the room and scroll instead.
		int rows = (top() + H - 19 - (y + 11)) / 15;
		int cols = view.tab != BASE && need.size() > rows ? 2 : 1, each = (W - 20 - (cols - 1) * 4) / cols, i = 0;
		var entries = new ArrayList<>(need.entrySet());
		int skip = view.tab == BASE ? baseRow = Math.clamp(baseRow, 0, Math.max(0, entries.size() - rows)) : 0;
		for (var e : entries.subList(skip, entries.size())) {
			if (i >= rows * cols) break;
			int rx = x + 10 + i % cols * (each + 4), ry = y + 11 + i / cols * 15;
			boolean hover = Draw.inside(mouseX, mouseY, rx, ry, each, 14);
			Draw.round(g, rx, ry, each, 14, 3, hover ? Theme.CARD_HOVER : Theme.CARD);
			g.pose().pushMatrix();
			g.pose().translate(rx + 2, ry + 1);
			g.pose().scale(.75f, .75f);
			g.item(RecipeViewer.get().icon(e.getKey()), 0, 0);
			g.pose().popMatrix();
			long have = Holdings.of(e.getKey());
			String count = (cols == 1 ? Long.toString(have) : brief(have)) + "/" + (cols == 1 ? Long.toString(e.getValue()) : brief(e.getValue()));
			Draw.text(g, font, Draw.fit(font, e.getKey().replaceFirst("^\\[Lvl \\d+]\\s*", ""), each - 24 - font.width(count)), rx + 17, ry + 3, Theme.TEXT);
			Draw.textRight(g, font, count, rx + each - 4, ry + 3, have >= e.getValue() ? 0xFF60EDAC : 0xFFFF687C);
			if (hover) {
				over = e.getKey();
				overCount = e.getValue();
			}
			areas.add(new Area(rx, ry, each, 14, e.getKey(), null));
			i++;
		}
		if (skip + i < entries.size()) Draw.textRight(g, font, "+" + (entries.size() - skip - i) + (view.tab == BASE ? " · scroll" : " more"), x + W - 10, y, Theme.FAINT);
	}

	static String brief(long n) {
		return n >= 1_000_000 ? String.format(java.util.Locale.ROOT, "%.1fM", n / 1e6) : n >= 10_000 ? n / 1000 + "k" : Long.toString(n);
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
		else if (view.tab == BASE) baseRow = Math.max(0, baseRow - (int) Math.signum(down));
		else if (down != 0) view = new View(view.item, view.tab, view.page + (down < 0 ? 1 : -1));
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
