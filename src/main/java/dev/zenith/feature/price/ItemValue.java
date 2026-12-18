package dev.zenith.feature.price;

import dev.zenith.profile.Catalog;
import java.util.Locale;

/** Shared base-item valuation for tooltips and trackers. */
public final class ItemValue {
	private ItemValue() {}
	public static String id(String item) {
		String name = item.equalsIgnoreCase("Porier's Present") ? "Crypt Cache" : item;
		String id = Catalog.id(name);
		if (id == null && name.equals("Crypt Cache")) id = Catalog.id("Porier's Present");
		return id == null ? null : id.toLowerCase(Locale.ROOT);
	}
	public static String name(String id) {
		var item = Catalog.item(id);
		return item == null ? id.replace('_', ' ') : item.name().replaceAll("§.", "");
	}
	public static double npc(String item) {
		String id = id(item);
		return id == null ? 0 : Math.max(0, Catalog.npcSell(id));
	}
	public static Double craft(String item, boolean buy) {
		return CraftPrice.of(item, part -> direct(part, buy));
	}
	public static double of(String item, boolean buy) {
		if (CraftPrice.handle(item)) return CraftPrice.HANDLE;
		if (!IronmanPrices.on() && CraftPrice.egg(item)) return CraftPrice.EGG;
		double direct = direct(item, buy);
		if (!IronmanPrices.on() && direct > npc(item)) return direct;
		Double craft = craft(item, buy);
		return craft != null ? craft : direct;
	}
	/** Leaf prices only, so a cycle in a recipe cannot recurse through market fallback. */
	private static double direct(String item, boolean buy) {
		if (CraftPrice.handle(item)) return CraftPrice.HANDLE;
		double npc = npc(item);
		if (IronmanPrices.on()) return npc;
		String id = id(item);
		if (id == null) return 0;
		Market.Orders orders = Market.bazaar(id);
		if (orders != null) {
			double price = buy ? orders.buy() : orders.sell();
			if (price > 0) return Math.max(price, npc);
		}
		Long asking = Market.listed(id);
		if (asking != null && asking > 0) return Math.max(asking, npc);
		Market.History history = Market.history(id);
		if (history != null) {
			var sales = history.with(Market.Upgrades.NONE);
			if (npc > 0) sales = sales.stream().filter(s -> s.price() >= npc && s.price() <= npc * 1000).toList();
			long sold = PriceMath.value(sales, System.currentTimeMillis());
			if (sold > 0) return Math.max(sold, npc);
		}
		return npc;
	}
}
