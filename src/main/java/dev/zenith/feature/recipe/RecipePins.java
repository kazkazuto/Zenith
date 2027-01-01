package dev.zenith.feature.recipe;

import dev.zenith.Config;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.ui.Draw;
import dev.zenith.ui.FriendsScreen;
import dev.zenith.ui.MenuTooltip;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import dev.zenith.core.Text;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.IntSupplier;

/** One inventory's pin shelf. A pin identifies a specific craft, including the chosen pet upgrade. */
final class RecipePins {
	private record Pin(String key, Recipes.Recipe recipe, LinkedHashMap<String, Long> totals) {}
	private final List<Pin> pins = new ArrayList<>();
	private final AbstractContainerScreen<?> screen;
	private final IntSupplier offset;
	private int x, w, height, scroll, limit;
	private record Row(Pin pin, int y, int h) {}
	private final List<Row> visible = new ArrayList<>();
	private String tip;

	private static String key(Recipes.Recipe r) {
		return r.result().name() + "|" + Recipes.making(r.result().name(), true).indexOf(r);
	}

	static boolean pinned(Recipes.Recipe r) {
		return Config.get().pinnedRecipes.containsKey(key(r));
	}

	static void toggle(Recipes.Recipe r) {
		var pins = Config.get().pinnedRecipes;
		String key = key(r);
		if (pins.remove(key) == null) pins.put(key, false);
		Config.save();
	}

	/** The auction house's and the bazaar's menus, where you shop for what a pinned recipe still needs. */
	static boolean market(String title) {
		String t = title.toLowerCase(java.util.Locale.ROOT);
		return t.contains("auction") || t.contains("bazaar") || t.equals("your bids");
	}

	/** Some of their pages are named after the item alone; the way back says where you are. */
	private boolean shown() {
		if (dev.zenith.feature.Afk.isMenu(screen)) return false;
		if (screen instanceof InventoryScreen || market(Text.plain(screen.getTitle()))) return true;
		var player = Minecraft.getInstance().player;
		for (var slot : screen.getMenu().slots) {
			if (player == null || slot.container == player.getInventory() || !slot.hasItem()) continue;
			var lore = slot.getItem().get(DataComponents.LORE);
			if (lore == null || !Text.plain(slot.getItem().getHoverName()).equalsIgnoreCase("Go Back")) continue;
			for (var line : lore.lines()) if (market(Text.plain(line))) return true;
		}
		return false;
	}

	RecipePins(AbstractContainerScreen<?> screen, IntSupplier offset) {
		this.screen = screen;
		this.offset = offset;
		for (var key : Config.get().pinnedRecipes.keySet()) {
			int split = key.lastIndexOf('|');
			if (split < 1) continue;
			for (var r : Recipes.making(key.substring(0, split), true)) {
				if (!key(r).equals(key)) continue;
				var totals = new LinkedHashMap<String, Long>();
				for (var part : r.parts()) if (part != null) totals.merge(part.name(), (long)part.count(), Long::sum);
				pins.add(new Pin(key, r, totals));
			}
		}
		ScreenEvents.afterExtract(screen).register((s, g, mx, my, tick) -> draw(g, mx, my));
		ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
			if (!inside(event.x(), event.y())) return true;
			if (event.button() == 0) press(event.x(), event.y());
			return false;
		});
		ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, across, down) -> {
			if (!inside(mx, my)) return true;
			scroll = Math.clamp(scroll - (int)Math.round(down * 24), 0, limit);
			return false;
		});
	}

	private void press(double mx, double my) {
		var c = Config.get();
		if (my < 31) c.recipesMinimized = !c.recipesMinimized;
		else {
			if (c.recipesMinimized || my >= 8 + height - 3) return;
			for (var row : visible) {
				if (!Draw.inside(mx, my, x + 4, row.y, w - 8, row.h)) continue;
				var pin = row.pin;
				// The arrow, or anywhere on the open card, goes to the craft in Zenith's recipes.
				if (my >= row.y + 23 || opens(mx)) {
					open(pin);
					return;
				}
				if (mx >= x + w - 23) {
					c.pinnedRecipes.remove(pin.key);
					pins.remove(pin);
				} else c.pinnedRecipes.computeIfPresent(pin.key, (key, folded) -> !folded);
				break;
			}
		}
		Config.save();
	}

	private boolean opens(double mx) {
		return mx >= x + w - 54 && mx < x + w - 39;
	}

	private void open(Pin pin) {
		var mc = Minecraft.getInstance();
		var made = new RecipeScreen(screen, pin.recipe.result().name(), false);
		made.craft(pin.recipe);
		mc.execute(() -> mc.setScreen(made));
	}

	private boolean inside(double mx, double my) {
		return height > 0 && Draw.inside(mx, my, x, 8, w, height);
	}

	private int cardHeight(Pin pin) {
		return Config.get().pinnedRecipes.get(pin.key) ? 24 : 28 + Math.max(57, w < 158 ? 0 : pin.totals.size() * 11);
	}

	private void draw(GuiGraphicsExtractor g, int mx, int my) {
		height = 0;
		visible.clear();
		tip = null;
		if (pins.isEmpty() || !RecipeViewer.get().enabled() || !shown()) return;
		var c = Config.get();
		var font = Minecraft.getInstance().font;
		var menu = (ContainerScreenAccess) screen;
		x = offset.getAsInt() + 6;
		int left = menu.zenith$leftPos();
		// The open vanilla recipe book extends to the left of a shifted inventory.
		if (left > (screen.width - 176) / 2) left -= 154;
		// The auction house's recent searches sit against the menu: the pins stop short of them.
		left -= dev.zenith.feature.auction.AuctionSearch.reserved(screen);
		w = Math.min(228, left - x - 6);
		int room = screen.height - 16;
		if (w < 74) {
			room = menu.zenith$topPos() - 14;
			if (room < 24) return;
			w = Math.min(208, screen.width / 2 - x + 68);
			if (w < 74) return;
		}
		Theme.refresh();
		int total = pins.stream().mapToInt(pin -> cardHeight(pin) + 4).sum();
		height = c.recipesMinimized ? 23 : Math.min(room, 27 + total);
		limit = Math.max(0, total - (height - 27));
		scroll = Math.min(scroll, limit);
		g.nextStratum();
		// The inventory may already have used Minecraft's one blur pass.
		FriendsScreen.gradient(g, x, 8, w, height, 9, FriendsScreen.base(false), FriendsScreen.base(true));
		Draw.roundOutline(g, x, 8, w, height, 9, 0x42FFFFFF);
		boolean head = Draw.inside(mx, my, x, 8, w, 23);
		String title = (w > 130 ? "Pinned recipes" : "Pins") + "  " + pins.size();
		Draw.text(g, font, title, x + 8, 16, Theme.TEXT);
		Draw.textRight(g, font, c.recipesMinimized ? "+" : "−", x + w - 9, 16, head ? Theme.TEXT : Theme.accent());
		if (head) {
			tip = c.recipesMinimized ? "Expand recipes" : "Minimize all recipes";
		}
		if (!c.recipesMinimized && height > 27) {
			int y = 31 - scroll;
			g.enableScissor(x, 31, x + w, 8 + height - 3);
			for (var pin : pins) {
				int h = cardHeight(pin);
				if (y + h > 31 && y < 8 + height - 3)
					card(g, pin, y, h, mx, my >= 31 && my < 8 + height - 3 ? my : Integer.MIN_VALUE);
				y += h + 4;
			}
			g.disableScissor();
			if (limit > 0) {
				int track = height - 27, thumb = Math.min(track, Math.max(9, track * track / total));
				Draw.rect(g, x + w - 3, 31 + (track - thumb) * scroll / limit, 1, thumb, Theme.accent());
			}
		}
		if (tip != null) MenuTooltip.panel(g, font, tip, mx, my, screen.width, screen.height);
	}

	/** For a tooltip: how much of it you have against what the whole craft takes. */
	private static String held(String item, long need) {
		long have = Holdings.of(item);
		return have >= need ? " · you have " + have : " · you have " + have + ", " + (need - have) + " short";
	}

	private void card(GuiGraphicsExtractor g, Pin pin, int y, int h, int mx, int my) {
		visible.add(new Row(pin, y, h));
		var viewer = RecipeViewer.get();
		var font = Minecraft.getInstance().font;
		var r = pin.recipe;
		var saved = Config.get().pinnedRecipes;
		boolean folded = saved.get(pin.key);
		boolean hover = Draw.inside(mx, my, x + 4, y, w - 8, 23);
		Draw.round(g, x + 4, y, w - 8, h, 6, hover ? Theme.CARD_HOVER : Theme.CARD);
		String name = r.result().name();
		if (r.result().count() > 1) name += " ×" + r.result().count();
		g.item(viewer.icon(r.result().name()), x + 8, y + 4);
		if (w > 85) Draw.text(g, font, Draw.fit(font, name, w - 86), x + 28, y + 8, Theme.TEXT);
		Draw.round(g, x + w - 53, y + 5, 13, 13, 3, hover && opens(mx) ? Theme.CARD_HOVER : 0x62091120);
		Draw.text(g, font, "↗", x + w - 50, y + 8, hover && opens(mx) ? Theme.TEXT : Theme.accent());
		Draw.text(g, font, folded ? "+" : "−", x + w - 35, y + 8, Theme.accent());
		Draw.text(g, font, "×", x + w - 18, y + 8, hover && mx >= x + w - 23 ? Theme.BAD : Theme.MUTED);
		if (hover) {
			if (mx >= x + w - 23) {
				tip = "Unpin " + name;
			} else if (opens(mx)) {
				tip = "Open in Zenith recipes";
			} else {
				tip = (folded ? "Expand " : "Minimize ") + name;
			}
		}
		if (folded) return;
		if (Draw.inside(mx, my, x + 4, y + 23, w - 8, h - 23)) tip = "Open in Zenith recipes";
		int left = x + (w < 158 ? (w - 54) / 2 : 9);
		for (int i = 0; i < 9; i++) {
			int sx = left + i % 3 * 18, sy = y + 24 + i / 3 * 18;
			var part = i < r.parts().size() ? r.parts().get(i) : null;
			boolean over = part != null && Draw.inside(mx, my, sx, sy, 18, 18);
			Draw.round(g, sx, sy, 17, 17, 3, over ? Theme.CARD_HOVER : 0x62091120);
			if (part == null) continue;
			g.item(viewer.icon(part.name()), sx + 1, sy + 1);
			if (part.count() > 1) {
				g.nextStratum();
				String count = part.count() >= 1000 ? part.count() / 1000 + "k" : String.valueOf(part.count());
				Draw.textRight(g, font, count, sx + 17, sy + 9, 0xFFFFFFFF);
			}
			if (over) tip = part.count() + " × " + part.name() + held(part.name(), pin.totals.get(part.name()));
		}
		if (w < 158) return;
		int row = y + 26;
		for (var e : pin.totals.entrySet()) {
			long have = Holdings.of(e.getKey()), need = e.getValue();
			String count = RecipeScreen.brief(have) + "/" + RecipeScreen.brief(need);
			Draw.text(g, font, Draw.fit(font, e.getKey(), w - 85 - font.width(count)), x + 70, row, Theme.MUTED);
			Draw.textRight(g, font, count, x + w - 11, row, have >= need ? 0xFF60EDAC : 0xFFFF687C);
			if (Draw.inside(mx, my, x + 70, row - 1, w - 78, 11)) tip = need + " × " + e.getKey() + held(e.getKey(), need);
			row += 11;
		}
	}
}
