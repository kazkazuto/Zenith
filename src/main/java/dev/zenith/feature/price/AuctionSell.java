package dev.zenith.feature.price;

import com.google.gson.JsonObject;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.core.SignTyping;
import dev.zenith.profile.ItemData;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.TextSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Help with pricing what you put up for auction. When an item goes into the Create Auction menu, the lowest buy-it-now
 * for it, less your undercut, is copied ready to paste, and the price sign gets a button that types it in. With none
 * on sale, the median of what it has sold for is offered instead. Nothing is listed or clicked for you.
 */
public final class AuctionSell extends Feature {
	/** The slot of the Create Auction menu your item sits in. */
	private static final int ITEM_SLOT = 13;
	private static final int WIDTH = 132;

	/** The item being listed. */
	private record Picked(String id, String name, int count, Market.Upgrades upgrades) {
	}

	/** A price to offer: what it is, and the coins for the whole stack. */
	private record Offer(String label, long coins) {
	}

	private final BoolSetting autoCopy = add(new BoolSetting("autoCopy", "Copy automatically", "Copy the price as soon as your item is in the menu.", true));
	private final TextSetting undercut = add(new TextSetting("undercut", "Undercut lowest BIN by", "How far below the lowest BIN to go: 1, 500k, 10m, 1.5b.", "1", 12));

	private Picked picked;
	/** When the Create Auction menu was last on screen, to know the sign that opens next asks for the price. */
	private long menuAt;
	private Picked copiedFor;
	/** Where the panel's buttons were last drawn, as {x, y, width, height}, with what each copies. */
	private final List<int[]> boxes = new ArrayList<>();
	private final List<Offer> offers = new ArrayList<>();

	public AuctionSell() {
		super("auctionSell", "Auction Price Helper", "Copies an undercut of the lowest BIN when you list an item, and types it on the price sign.", Category.UTILITY, true);
	}

	@Override
	public void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> menu && createMenu(menu)) {
				boxes.clear();
				ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
					if (enabled()) panel(g, menu, mx, my);
				});
				ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> !(enabled() && click(click.x(), click.y())));
			} else if (screen instanceof AbstractSignEditScreen sign) {
				if (enabled() && picked != null && System.currentTimeMillis() - menuAt < 2_000) signButton(sign, w);
			}
		});
	}

	private static boolean createMenu(AbstractContainerScreen<?> menu) {
		String title = Text.plain(menu.getTitle()).toLowerCase(Locale.ROOT);
		return title.contains("create") && title.contains("auction");
	}

	/** What to take off the lowest BIN. */
	private long off() {
		double v = Text.number(undercut.get());
		return v < 0 ? 1 : Math.round(v);
	}

	private static Picked read(AbstractContainerScreen<?> menu) {
		if (menu.getMenu().slots.size() <= ITEM_SLOT) return null;
		ItemStack stack = menu.getMenu().slots.get(ITEM_SLOT).getItem();
		if (stack.isEmpty()) return null;
		String id = ItemData.stampedId(stack);
		if (id.isEmpty()) return null;
		JsonObject data = ItemData.data(stack);
		return new Picked(id, Text.plain(stack.getHoverName()), Math.max(1, stack.getCount()), Market.Upgrades.of(data));
	}

	/** The undercut of the lowest BIN, or null when none is on sale (or the market isn't here yet). */
	private Offer lowest(Picked p) {
		Long each = Market.listed(p.id);
		if (each == null) return null;
		long off = off();
		return new Offer("Lowest BIN - " + PriceMath.coins(off), Math.max(1, each * p.count - off));
	}

	/** The median of what it has sold for, of copies upgraded like yours when enough have sold; null with no sales. */
	private static Offer median(Picked p) {
		Market.History history = Market.history(p.id);
		if (history == null) return null;
		List<PriceMath.Sale> sales = history.with(p.upgrades);
		boolean alike = sales.size() >= PriceMath.ENOUGH;
		if (!alike) sales = history.with(Market.Upgrades.NONE);
		long each = PriceMath.value(sales, System.currentTimeMillis());
		if (each <= 0) return null;
		return new Offer("Median of " + sales.size() + (sales.size() == 1 ? " sale" : " sales"), each * p.count);
	}

	private void panel(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int mouseX, int mouseY) {
		menuAt = System.currentTimeMillis();
		picked = read(menu);
		boxes.clear();
		offers.clear();
		var mc = Minecraft.getInstance();
		var font = mc.font;
		int left = ((ContainerScreenAccess) menu).zenith$leftPos(), y = ((ContainerScreenAccess) menu).zenith$topPos();
		int x = Math.min(left + 176 + 6, menu.width - WIDTH - 2);
		if (picked == null) {
			// An item taken back out, not a menu whose contents are still arriving.
			if (menu.getMenu().slots.size() > ITEM_SLOT && !menu.getMenu().slots.get(ITEM_SLOT).getItem().isEmpty()) copiedFor = null;
			return;
		}

		Offer lowest = lowest(picked), median = median(picked);
		if (lowest != null && autoCopy.on() && !picked.equals(copiedFor)) {
			copy(lowest.coins);
			copiedFor = picked;
		}

		List<String> lines = new ArrayList<>();
		if (lowest != null) {
			offers.add(lowest);
			lines.add("Lowest BIN: " + PriceMath.coins(lowest.coins + off()));
			lines.add("Less " + PriceMath.coins(off()) + " to undercut");
		} else lines.add(Market.ready() ? "No BIN listed" : "Loading...");
		// With a lowest BIN the median only matters for an upgraded item, which the plain BIN undersells.
		boolean showMedian = lowest == null || !picked.upgrades.equals(Market.Upgrades.NONE);
		if (showMedian && median != null) {
			offers.add(median);
			lines.add("Recommended: " + PriceMath.coins(median.coins));
			lines.add(median.label);
		} else if (lowest == null && Market.ready()) lines.add(Market.history(picked.id) == null ? "Loading sales..." : "No recent sales");

		int h = 22 + lines.size() * 11 + offers.size() * 17 + 3;
		Draw.round(g, x, y, WIDTH, h, 6, Theme.CARD);
		Draw.text(g, font, fit(picked.name + (picked.count > 1 ? " x" + picked.count : "")), x + 8, y + 7, Theme.accent(x, y));
		int ly = y + 21;
		for (String s : lines) {
			Draw.text(g, font, fit(s), x + 8, ly, Theme.MUTED);
			ly += 11;
		}
		ly += 2;
		for (Offer o : offers) {
			boolean over = Draw.inside(mouseX, mouseY, x + 5, ly, WIDTH - 10, 15);
			Draw.round(g, x + 5, ly, WIDTH - 10, 15, 4, over ? Theme.CARD_HOVER : 0x30FFFFFF);
			String text = fit("Copy " + exact(o.coins));
			Draw.text(g, font, text, x + (WIDTH - font.width(text)) / 2, ly + 4, Theme.TEXT);
			boxes.add(new int[]{x + 5, ly, WIDTH - 10, 15});
			ly += 17;
		}
	}

	private static String fit(String s) {
		var font = Minecraft.getInstance().font;
		return font.width(s) <= WIDTH - 14 ? s : font.plainSubstrByWidth(s, WIDTH - 14 - font.width("...")) + "...";
	}

	private boolean click(double mouseX, double mouseY) {
		for (int i = 0; i < boxes.size() && i < offers.size(); i++) {
			int[] b = boxes.get(i);
			if (!Draw.inside((int) mouseX, (int) mouseY, b[0], b[1], b[2], b[3])) continue;
			copy(offers.get(i).coins);
			return true;
		}
		return false;
	}

	private static String exact(long coins) {
		return String.format(Locale.ROOT, "%,d", coins);
	}

	private static void copy(long coins) {
		Minecraft.getInstance().keyboardHandler.setClipboard(Long.toString(coins));
		Toasts.show("§aCopied §6" + exact(coins), true);
	}

	/** Beside the price sign: types the same price on it, and copies it. */
	private void signButton(AbstractSignEditScreen sign, int width) {
		Picked p = picked;
		Offer[] current = {null};
		Button button = Button.builder(Component.literal("Loading price..."), b -> {
			if (current[0] == null) return;
			((SignTyping) sign).zenith$type(Long.toString(current[0].coins));
			copy(current[0].coins);
		}).bounds(Math.min(width / 2 + 58, width - 122), 88, 118, 20).build();
		Screens.getWidgets(sign).add(button);
		ScreenEvents.beforeExtract(sign).register((s, g, mx, my, delta) -> {
			Offer lowest = lowest(p);
			current[0] = lowest != null ? lowest : median(p);
			button.active = current[0] != null;
			button.setMessage(Component.literal(current[0] != null ? "Type " + exact(current[0].coins)
					: Market.ready() && Market.history(p.id) != null ? "No price found" : "Loading price..."));
		});
	}
}
