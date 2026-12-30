package dev.zenith.ui;

import static dev.zenith.ui.Draw.fit;
import static dev.zenith.ui.Draw.inside;
import static dev.zenith.ui.Draw.rect;
import static dev.zenith.ui.Draw.round;
import static dev.zenith.ui.Draw.roundOutline;
import static dev.zenith.ui.Draw.text;
import static dev.zenith.ui.Draw.textCentered;
import static dev.zenith.ui.Draw.textRight;

import dev.zenith.Config;
import dev.zenith.feature.Panel;
import dev.zenith.feature.price.DropPrices;
import dev.zenith.feature.price.OrionProfit;
import dev.zenith.feature.price.PriceMath;
import dev.zenith.feature.price.Tracker;
import dev.zenith.feature.starfall.Starfall;
import dev.zenith.feature.starfall.StarfallBook;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The Starfall journal: what each creature owes you, what you've had from them, and how your runs go. */
public final class StarfallScreen extends FrostedScreen {
	public enum Page {
		CREATURES("Creatures"), LOOT("Loot"), RUNS("Runs");

		final String label;

		Page(String label) {
			this.label = label;
		}
	}

	private record Hit(int x, int y, int w, int h, Runnable action) {
	}

	private record Loot(String item, int count, double value) {
	}

	private final Screen parent;
	private final StarfallBook preview;
	private final Map<String, Integer> previewDrops;
	private final List<Hit> hits = new ArrayList<>();
	private final Map<String, ItemStack> icons = new HashMap<>();
	private Page page = Page.CREATURES;
	private boolean total;
	private String picked = OrionProfit.MOBS.getFirst(), pricing;
	private EditBox price;
	private String tip;
	private int mx, my, scroll, limit, listScroll, listLimit, listRight, listTop, listBottom;

	private StarfallScreen(Screen parent, StarfallBook preview, Map<String, Integer> previewDrops) {
		super(Component.literal("Starfall Journal"));
		this.parent = parent;
		this.preview = preview;
		this.previewDrops = previewDrops;
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new StarfallScreen(mc.screen, null, null));
	}

	/** The journal with made-up numbers, for test pictures. */
	public static StarfallScreen preview(Page page) {
		StarfallBook book = Starfall.sample(System.currentTimeMillis());
		book.guide("Typhon, Father of Monsters", List.of("Drops: Storm Core x1-2", "Rare: Chimera I (1%)", "Guaranteed within 80 kills",
				"Crazy rare: Eye of Typhon (0.2%)", "Guaranteed within 400 kills", "Kills: 52"));
		for (int i = 0; i < 4; i++) book.killed("Talos, the Bronze Sentinel", true, System.currentTimeMillis() + i * 9000L);
		var screen = new StarfallScreen(null, book, new java.util.LinkedHashMap<>(Map.of("Talos Ichor", 46, "Stardust", 920, "Talos' Nail", 1, "Daedalus Blade", 1)));
		screen.page = page;
		screen.picked = "Talos, the Bronze Sentinel";
		return screen;
	}

	private StarfallBook book() {
		return preview != null ? preview : Starfall.get().book();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	private boolean over(int x, int y, int w, int h) {
		return inside(mx, my, x, y, w, h);
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean active, String hint, Runnable action) {
		int accent = FriendsScreen.accent(x, y);
		boolean hover = over(x, y, w, 16);
		round(g, x, y, w, 16, 5, active ? accent : hover ? 0x45FFFFFF : 0x6607101E);
		textCentered(g, font, fit(font, label, w - 4), x + w / 2, y + 4, active ? 0xFF101424 : Theme.TEXT);
		if (hover && hint != null) tip = hint;
		hits.add(new Hit(x, y, w, 16, action));
	}

	private void show(Page next) {
		page = next;
		scroll = 0;
		stopPricing();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
		Theme.refresh();
		mx = mouseX;
		my = mouseY;
		hits.clear();
		tip = null;
		listRight = 0;
		int w = Math.min(width - 12, 460), h = Math.min(height - 12, 300), x = (width - w) / 2, y = (height - h) / 2;
		glassPanel(g, x, y, w, h);
		int left = x + 9, right = x + w - 9, inner = right - left;
		button(g, left, y + 7, 34, "Done", false, null, this::onClose);
		int accent = FriendsScreen.accent(x, y);
		StarfallArt.star(g, left + 45, y + 15, 5, accent);
		text(g, font, fit(font, preview == null ? "Starfall Journal" : "Preview · Sample data", inner - 190), left + 54, y + 11, Theme.TEXT);
		button(g, right - 56, y + 7, 56, "All time", total, null, () -> {
			total = true;
			scroll = 0;
		});
		button(g, right - 117, y + 7, 58, "Session", !total, null, () -> {
			total = false;
			scroll = 0;
		});
		int tabs = (inner - 8) / 3, at = left;
		for (Page p : Page.values()) {
			button(g, at, y + 35, tabs, p.label, page == p, null, () -> show(p));
			at += tabs + 4;
		}
		int top = y + 57, bottom = y + h - 8;
		switch (page) {
			case CREATURES -> creatures(g, left, top, inner, bottom);
			case LOOT -> loot(g, left, top, inner, bottom);
			case RUNS -> runs(g, left, top, inner, bottom);
		}
		super.extractRenderState(g, mouseX, mouseY, tick);
		if (tip != null) Draw.tooltip(g, font, tip, mx, my, width, height);
	}

	private void creatures(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		StarfallBook book = book();
		StarfallBook.Tally tally = book.tally(total);
		int side = Math.clamp(w * 2 / 5, 104, 164);
		listRight = x + side;
		listTop = y;
		listBottom = bottom;
		listLimit = Math.max(0, OrionProfit.MOBS.size() * 21 - (bottom - y));
		listScroll = Math.clamp(listScroll, 0, listLimit);
		Scrollbar.draw(g, x + side + 1, y, bottom - y, OrionProfit.MOBS.size() * 21, listScroll, v -> listScroll = v);
		g.enableScissor(x, y, x + side, bottom);
		for (int i = 0; i < OrionProfit.MOBS.size(); i++) {
			String name = OrionProfit.MOBS.get(i);
			int yy = y + i * 21 - listScroll;
			if (yy + 19 <= y || yy >= bottom) continue;
			boolean on = name.equals(picked), hover = my >= y && my < bottom && over(x, yy, side, 19);
			int slain = tally.slain.getOrDefault(name, 0), accent = FriendsScreen.accent(x, yy);
			round(g, x, yy, side, 19, 5, on ? 0x4DFFFFFF : hover ? 0x30FFFFFF : 0x40081120);
			StarfallArt.star(g, x + 8, yy + 9, slain > 0 ? 4 : 2, on ? 0xFFFFFFFF : slain > 0 ? accent : 0x70C3CBE0);
			String count = slain > 0 ? Integer.toString(slain) : "";
			text(g, font, fit(font, name, side - 24 - font.width(count)), x + 16, yy + 6, on || slain > 0 ? Theme.TEXT : Theme.MUTED);
			if (!count.isEmpty()) textRight(g, font, count, x + side - 5, yy + 6, accent);
			if (hover) tip = name;
			hits.add(new Hit(x, Math.max(y, yy), side, Math.min(bottom, yy + 19) - Math.max(y, yy), () -> {
				picked = name;
				scroll = 0;
			}));
		}
		g.disableScissor();

		int dx = x + side + 8, dw = w - side - 8;
		StarfallBook.Creature creature = book.saved().guide.get(picked);
		round(g, dx, y, dw, 40, 6, 0x50081120);
		text(g, font, fit(font, picked, dw - 14), dx + 7, y + 6, FriendsScreen.accent(dx, y));
		String counts = "Met " + tally.met.getOrDefault(picked, 0) + "  ·  Slain " + tally.slain.getOrDefault(picked, 0);
		text(g, font, fit(font, counts, dw - 14), dx + 7, y + 17, Theme.TEXT);
		String about = creature == null ? "Not read from the server yet" : creature.material + "  ·  " + creature.kills() + " kills on record";
		text(g, font, fit(font, about, dw - 14), dx + 7, y + 28, Theme.MUTED);
		int top = y + 45;
		if (creature == null || creature.rewards.isEmpty()) {
			int line = top + 14;
			for (String s : Draw.wrap(font, "Open /starfall in game once. Zenith reads your kill counts and guaranteed drops from it, then counts on from there.", dw - 20)) {
				textCentered(g, font, s, dx + dw / 2, line, Theme.MUTED);
				line += 11;
			}
			return;
		}
		int tall = creature.rewards.size() * 38;
		limit = Math.max(0, tall - (bottom - top));
		scroll = Math.clamp(scroll, 0, limit);
		Scrollbar.draw(g, dx + dw - 2, top, bottom - top, tall, scroll, v -> scroll = v);
		g.enableScissor(dx, top, dx + dw, bottom);
		for (int i = 0; i < creature.rewards.size(); i++) {
			StarfallBook.Reward r = creature.rewards.get(i);
			int yy = top + i * 38 - scroll;
			if (yy + 34 <= top || yy >= bottom) continue;
			boolean pinned = book.pinned(picked, r.item());
			int rare = r.kind().equals("Rare") ? 0xFF6FD6FF : r.kind().equals("Dye") ? 0xFFFF8FD6 : StarfallArt.GOLD;
			round(g, dx, yy, dw - 4, 34, 6, 0x50081120);
			if (pinned) roundOutline(g, dx, yy, dw - 4, 34, 6, FriendsScreen.accent(dx, yy));
			rect(g, dx + 3, yy + 7, 2, 20, rare);
			text(g, font, fit(font, r.item(), dw - 66), dx + 9, yy + 5, Theme.TEXT);
			int togo = creature.left(r);
			String sub = r.chance() + (r.within() == 0 ? "" : togo == 0 ? "  ·  Due" : "  ·  " + togo + " to go");
			// The bar's color already says the kind, so its name is the first thing to go when room is short.
			if (font.width(r.kind() + "  ·  " + sub) <= dw - 66) sub = r.kind() + "  ·  " + sub;
			text(g, font, fit(font, sub, dw - 66), dx + 9, yy + 16, togo == 0 && r.within() > 0 ? Theme.GOOD : Theme.MUTED);
			if (r.within() > 0) {
				int bw = dw - 66;
				round(g, dx + 9, yy + 27, bw, 3, 1, 0x40FFFFFF);
				int filled = Math.round(bw * creature.progress(r));
				if (filled > 1) round(g, dx + 9, yy + 27, filled, 3, 1, rare);
			}
			if (yy >= top && yy + 25 <= bottom)
				button(g, dx + dw - 49, yy + 9, 40, pinned ? "Pinned" : "Pin", pinned, pinned ? "Take it off the panel" : "Keep this drop on the panel", () -> {
					book.pin(picked, r.item());
					if (preview == null) Starfall.get().changed();
				});
		}
		g.disableScissor();
	}

	private Map<String, Integer> drops() {
		if (previewDrops != null) return previewDrops;
		return OrionProfit.get() == null ? Map.of() : OrionProfit.get().journalDrops(total);
	}

	private List<Loot> priced() {
		List<Loot> out = new ArrayList<>();
		drops().forEach((item, n) -> out.add(new Loot(item, n, Tracker.each(item) * n)));
		out.sort(Comparator.comparingDouble(Loot::value).reversed());
		return out;
	}

	private void loot(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		List<Loot> rows = priced();
		if (rows.isEmpty()) {
			textCentered(g, font, fit(font, "Nothing yet. Drops counted by Orion Profit show up here.", w), x + w / 2, y + (bottom - y) / 2, Theme.MUTED);
			return;
		}
		double sum = rows.stream().mapToDouble(Loot::value).sum();
		int floor = bottom - 20, tall = rows.size() * 23;
		limit = Math.max(0, tall - (floor - y));
		scroll = Math.clamp(scroll, 0, limit);
		Scrollbar.draw(g, x + w - 2, y, floor - y, tall, scroll, v -> scroll = v);
		g.enableScissor(x, y, x + w, floor);
		for (int i = 0; i < rows.size(); i++) {
			Loot row = rows.get(i);
			int yy = y + i * 23 - scroll;
			if (yy + 21 <= y || yy >= floor) continue;
			round(g, x, yy, w - 4, 21, 5, row.item().equals(pricing) ? 0x4DFFFFFF : 0x50081120);
			if (minecraft.level != null) {
				ItemStack icon = icons.computeIfAbsent(row.item(), name -> {
					ItemStack made = Tracker.itemFor(name);
					return made == null || made.isEmpty() ? new ItemStack(Items.NETHER_STAR) : made;
				});
				g.item(icon, x + 4, yy + 2);
			}
			String value = row.value() > 0 ? PriceMath.coins(row.value()) : "No price";
			text(g, font, fit(font, row.item() + "  ×" + row.count(), w - 130), x + 25, yy + 7, Theme.TEXT);
			textRight(g, font, value, x + w - 58, yy + 7, row.value() > 0 ? StarfallArt.GOLD : Theme.MUTED);
			if (preview == null && yy >= y && yy + 18 <= floor) {
				boolean own = !DropPrices.typed(row.item()).isEmpty();
				button(g, x + w - 52, yy + 2, 44, own ? "Yours" : "Price", row.item().equals(pricing), "Set your own value for one " + row.item(), () -> startPricing(row.item()));
			}
		}
		g.disableScissor();
		rect(g, x, floor + 3, w, 1, 0x24FFFFFF);
		if (pricing == null) {
			text(g, font, total ? "All-time value" : "Session value", x + 2, floor + 9, Theme.MUTED);
			textRight(g, font, PriceMath.coins(sum), x + w - 8, floor + 9, Theme.GOOD);
		} else {
			text(g, font, fit(font, pricing + " (each, like 2.5m)", w - 236), x + 2, floor + 9, Theme.TEXT);
			price.setX(x + w - 225);
			price.setY(floor + 8);
			button(g, x + w - 136, floor + 4, 40, "Save", false, null, this::savePrice);
			button(g, x + w - 92, floor + 4, 44, "Clear", false, "Go back to the market price", () -> {
				DropPrices.set(pricing, "");
				Config.save();
				stopPricing();
			});
			button(g, x + w - 44, floor + 4, 40, "Cancel", false, null, this::stopPricing);
		}
	}

	private void startPricing(String item) {
		stopPricing();
		pricing = item;
		price = glassField(0, -40, 86, 16, Component.literal("Your price"));
		price.setMaxLength(12);
		price.setValue(DropPrices.typed(item));
		addRenderableWidget(price);
		setFocused(price);
	}

	private void stopPricing() {
		if (price != null) removeWidget(price);
		price = null;
		pricing = null;
	}

	private void savePrice() {
		if (DropPrices.coins(price.getValue()) < 0) return;
		DropPrices.set(pricing, price.getValue().strip());
		Config.save();
		stopPricing();
	}

	private void runs(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		StarfallBook.Tally t = book().tally(total);
		double value = priced().stream().mapToDouble(Loot::value).sum();
		double hours = t.huntMs / 3_600_000.0;
		String[][] tiles = {
				{"Runs", Integer.toString(t.runs)},
				{"Stars mined", Integer.toString(t.stars)},
				{"Full skies", Integer.toString(t.constellations)},
				{"Best time", t.bestMs > 0 ? Panel.time(t.bestMs) : "..."},
				{"Dragonfalls", Integer.toString(t.dragonfalls)},
				{"Time hunting", t.huntMs > 0 ? Panel.time(t.huntMs) : "..."},
				{"Loot value", PriceMath.coins(value)},
				{"Coins per hour", t.huntMs < 60_000 ? "..." : PriceMath.coins(value / hours)},
		};
		int columns = w >= 340 ? 4 : 2, rows = tiles.length / columns, tw = (w - (columns - 1) * 5) / columns;
		int th = Math.min(52, (bottom - y - (rows - 1) * 5) / rows);
		for (int i = 0; i < tiles.length; i++) {
			int tx = x + i % columns * (tw + 5), ty = y + i / columns * (th + 5);
			round(g, tx, ty, tw, th, 6, 0x50081120);
			StarfallArt.star(g, tx + tw - 8, ty + 8, 3, Anim.withAlpha(FriendsScreen.accent(tx, ty), .6f));
			text(g, font, fit(font, tiles[i][0], tw - 18), tx + 6, ty + 5, Theme.MUTED);
			int big = font.width(tiles[i][1]) * 2 <= tw - 12 && th >= 36 ? 2 : 1;
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(tx + 6, ty + th - 5 - 8 * big);
			pose.scale(big, big);
			text(g, font, tiles[i][1], 0, 0, Theme.TEXT);
			pose.popMatrix();
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
		if (super.mouseClicked(e, twice)) return true;
		for (Hit hit : List.copyOf(hits)) {
			if (inside(e.x(), e.y(), hit.x, hit.y, hit.w, hit.h)) {
				hit.action.run();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		int by = (int) Math.round(dy * -18);
		if (listRight > 0 && x < listRight && y >= listTop && y < listBottom) listScroll = Math.clamp(listScroll + by, 0, listLimit);
		else scroll = Math.clamp(scroll + by, 0, limit);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (pricing != null && (e.key() == 257 || e.key() == 335)) {
			savePrice();
			return true;
		}
		return super.keyPressed(e);
	}
}
