package dev.zenith.feature.price;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;

/** Global pricing mode also gates all market data requests. */
public final class IronmanPrices extends Feature {
	private static IronmanPrices instance;
	public IronmanPrices() {
		super("ironmanPrices", "Ironman Pricing", "Use raw crafting costs and NPC values. Auction and bazaar pricing requests are disabled. Necron's Handle retains its 100B crafting value.", Category.ITEMS, false);
		instance = this;
	}
	@Override public void init() {}
	public static boolean on() { return instance != null && instance.enabled(); }
}
