package dev.zenith.feature.price;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.FriendsScreen;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What your stash is worth, beside its menu. Every page you look at is added up. The page reading comes from imfear's Eclipse. */
public final class StashValue extends Feature {
	enum Sort {WORTH, AMOUNT}

	record Page(int at, int of) {
	}

	record Line(String name, long count, double each) {
		double total() {
			return each * count;
		}
	}

	private static final Pattern PAGE = Pattern.compile("(?i)(?:^|\\bpage\\s*|[\\[(]|\\bstash\\s*[-–:]?)\\s*(\\d{1,4})\\s*(?:/|of)\\s*(\\d{1,4})\\b");
	private static final Pattern QUANTITY = Pattern.compile("(?i)^(?:total|stashed|stored|in (?:your |the )?stash|quantity|amount|count)(?: (?:stored|quantity|amount|count|items|in (?:your |the )?stash))*\\s*[:=]?\\s*[×x]?\\s*(\\d[\\d,]*(?:\\.\\d+)?[kmb]?)(?: items?)?$");
	private static final Pattern NAMED = Pattern.compile("^(.+?) [×x](\\d[\\d,]*)$");
	private static final int TEXT = 0xFFF2F2FC, MUTED = 0xFFB9BED3, GOLD = 0xFFFFD176;
	private static final int ROW = 12, HEAD = 40, WIDTH = 170;

	private final ChoiceSetting<Sort> sort = add(new ChoiceSetting<>("sort", "Order", "Your most valuable items first, or the ones you have most of.", Sort.WORTH));

	private final Map<Integer, Map<String, Long>> pages = new TreeMap<>();
	private Map<String, Long> seen;
	private int count;
	private long lastOpen;
	private List<Line> lines = List.of();
	private double total;
	private int scroll, x, y, w, h;
	private float scale = 1;

	public StashValue() {
		super("stashValue", "Stash Value", "Shows what your stash is worth beside its menu, with every item in it. Go through the pages to add them all up. From Eclipse by StylerWKeys.", Category.INVENTORY, true);
	}

	static boolean stash(String title) {
		return title.replaceAll("[\\uE000-\\uF8FF]", " ").strip().matches("(?i)^(?:your |view |the )?(?:items?|materials?)? ?stash\\b(?!:).*");
	}

	@Override
	public void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, sw, sh) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu) || !stash(Text.plain(screen.getTitle()))) return;
			// Turning a page opens the menu again; coming back later starts over, as what's in there may have changed.
			if (System.currentTimeMillis() - lastOpen > 3000) restart();
			seen = null;
			scroll = 0;
			int[] ticks = {0};
			ScreenEvents.afterTick(screen).register(s -> {
				lastOpen = System.currentTimeMillis();
				if (enabled() && ++ticks[0] % 4 == 0) read(mc, menu);
			});
			ScreenEvents.afterExtract(screen).register((s, g, a, b, d) -> {
				if (enabled()) draw(g, menu, sw, sh);
			});
			ScreenEvents.remove(screen).register(s -> FriendsScreen.unfrost());
			ScreenMouseEvents.allowMouseScroll(screen).register((s, a, b, dx, dy) -> {
				if (!enabled() || !Draw.inside(a / scale, b / scale, x, y, w, h)) return true;
				scroll = Math.max(0, scroll - (int) Math.signum(dy) * 2);
				return false;
			});
		});
	}

	void restart() {
		pages.clear();
		seen = null;
		count = 0;
		total();
	}

	private void read(Minecraft mc, AbstractContainerScreen<?> menu) {
		List<ItemStack> top = new ArrayList<>();
		for (Slot slot : menu.getMenu().slots) if (mc.player == null || slot.container != mc.player.getInventory()) top.add(slot.getItem());
		if (top.size() < 27) return;
		Map<String, Long> now = new HashMap<>();
		// The rows at the top and bottom are the menu's own buttons.
		for (int i = 9; i < top.size() - 9; i++) {
			ItemStack stack = top.get(i);
			if (stack.isEmpty()) continue;
			String name = Items.name(stack).strip();
			if (name.isEmpty()) continue;
			Matcher m = NAMED.matcher(name);
			long n = amount(stack);
			if (m.matches()) {
				name = m.group(1);
				n = Math.max(n, number(m.group(2)));
			}
			now.merge(name, n, Long::sum);
		}
		Page page = page(Text.plain(menu.getTitle()));
		for (int i = 0; page == null && i < top.size(); i++) {
			if (i >= 9 && i < top.size() - 9 || top.get(i).isEmpty()) continue;
			String name = Items.name(top.get(i)).strip();
			if (i == 4 || name.regionMatches(true, 0, "page ", 0, 5)) page = page(name);
			if (page == null && i == 4) for (String line : lore(top.get(i))) if ((page = page(line)) != null) break;
		}
		// Read the same twice before it counts, so a half-filled menu never does.
		if (now.equals(seen)) take(page == null ? new Page(1, 0) : page, now);
		seen = now;
	}

	/** One page as it is now. Taking things out moves the rest along, so then the other pages have to be looked at again. */
	void take(Page page, Map<String, Long> now) {
		Map<String, Long> was = pages.get(page.at);
		if (now.equals(was) && page.of == count) return;
		if (was != null && !now.equals(was) || count != 0 && page.of != count) pages.clear();
		count = page.of;
		if (now.isEmpty()) pages.remove(page.at);
		else pages.put(page.at, Map.copyOf(now));
		total();
	}

	private void total() {
		Map<String, Long> all = new HashMap<>();
		pages.values().forEach(p -> p.forEach((name, n) -> all.merge(name, n, Long::sum)));
		Comparator<Line> by = sort.get() == Sort.WORTH ? Comparator.comparingDouble(Line::total) : Comparator.comparingLong(Line::count);
		lines = all.entrySet().stream().map(e -> new Line(e.getKey(), e.getValue(), Tracker.each(e.getKey()))).sorted(by.reversed().thenComparing(Line::name)).toList();
		total = lines.stream().mapToDouble(Line::total).sum();
	}

	double worth() {
		return total;
	}

	List<Line> lines() {
		return lines;
	}

	static Page page(String text) {
		Matcher m = PAGE.matcher(text.replaceAll("[\\uE000-\\uF8FF]", " ").strip());
		if (!m.find()) return null;
		int at = Integer.parseInt(m.group(1)), of = Integer.parseInt(m.group(2));
		return at > 0 && at <= of ? new Page(at, of) : null;
	}

	private static List<String> lore(ItemStack stack) {
		var lore = stack.get(DataComponents.LORE);
		return lore == null ? List.of() : lore.lines().stream().map(Text::plain).map(String::strip).toList();
	}

	/** How many it stands for: what its text says, when that's more than the stack shows. */
	private static long amount(ItemStack stack) {
		long most = stack.getCount();
		for (String line : lore(stack)) most = Math.max(most, quantity(line));
		return most;
	}

	static long quantity(String line) {
		Matcher m = QUANTITY.matcher(line);
		return m.matches() ? number(m.group(1)) : 0;
	}

	private static long number(String s) {
		String n = s.replace(",", "").toLowerCase(Locale.ROOT);
		int thousands = "kmb".indexOf(n.charAt(n.length() - 1)) + 1;
		if (thousands > 0) n = n.substring(0, n.length() - 1);
		return Math.round(Double.parseDouble(n) * Math.pow(1000, thousands));
	}

	private void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int sw, int sh) {
		Font font = Minecraft.getInstance().font;
		var place = (ContainerScreenAccess) menu;
		scale = Math.clamp((place.zenith$leftPos() - 8) / (float) WIDTH, .55f, 1f);
		int top = (int) (place.zenith$topPos() / scale), room = (int) (sh / scale) - 4;
		int rows = Math.min(Math.max(1, lines.size()), Math.max(1, (Math.min(room, 210) - HEAD - 8) / ROW));
		w = WIDTH;
		h = HEAD + rows * ROW + 6;
		x = Math.max(2, (int) (place.zenith$leftPos() / scale) - w - 6);
		y = Math.clamp(top, 2, Math.max(2, room - h));
		scroll = Math.clamp(scroll, 0, Math.max(0, lines.size() - rows));
		g.nextStratum();
		FriendsScreen.sidePanel(g, Math.round(x * scale), Math.round(y * scale), Math.round(w * scale), Math.round(h * scale), false);
		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		Draw.text(g, font, "Stash value", x + 9, y + 8, TEXT);
		Draw.textRight(g, font, lines.isEmpty() ? "—" : PriceMath.coins(total), x + w - 9, y + 8, GOLD);
		String pagesSeen = count > 1 ? pages.size() + " of " + count + " pages" + (pages.size() < count ? ", turn the page for more" : "") : "Sell value of everything in it";
		Draw.text(g, font, Draw.fit(font, pagesSeen, w - 18), x + 9, y + 20, MUTED);
		Draw.rect(g, x + 8, y + 33, w - 16, 1, 0x2BFFFFFF);
		if (lines.isEmpty()) Draw.text(g, font, "Nothing in here", x + 9, y + HEAD, MUTED);
		for (int i = 0; i < rows && i + scroll < lines.size(); i++) {
			Line line = lines.get(i + scroll);
			int at = y + HEAD + i * ROW;
			String worth = line.each > 0 ? PriceMath.coins(line.total()) : "—", many = " §8x§7" + Text.compact(line.count);
			Draw.text(g, font, Draw.fit(font, line.name, w - 26 - font.width(worth) - font.width(many)) + many, x + 9, at, TEXT);
			Draw.textRight(g, font, worth, x + w - 9, at, line.each > 0 ? GOLD : MUTED);
		}
		g.pose().popMatrix();
	}
}
