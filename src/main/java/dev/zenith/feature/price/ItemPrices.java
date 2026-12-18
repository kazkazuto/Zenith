package dev.zenith.feature.price;

import com.google.gson.JsonObject;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.profile.Catalog;
import dev.zenith.profile.ItemData;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What an item is worth, under its lore: the bazaar's orders, or else the median of what it has actually sold for on
 * the auction house, with the number of sales behind it. Hold Shift for the whole stack.
 */
public final class ItemPrices extends Feature {
	/** The stone that applies each reforge, as DragSim's wiki lists them; reforges from the blacksmith have none. */
	private static final Map<String, List<String>> STONES = Map.ofEntries(
			Map.entry("arcane", List.of("arcane_blood")),
			Map.entry("withered", List.of("wither_blood")),
			Map.entry("perfect armor", List.of("diamond_atom")),
			Map.entry("undead", List.of("premium_flesh")),
			Map.entry("ridiculous", List.of("red_nose")),
			Map.entry("giant", List.of("giant_tooth")),
			Map.entry("fleet", List.of("pure_obsidian")),
			Map.entry("auspicious", List.of("amethyst_geode")),
			Map.entry("stellar", List.of("void_shard")),
			Map.entry("jaded", List.of("amethyst_jewel")),
			Map.entry("fabled", List.of("dragon_claw")),
			Map.entry("renowned", List.of("dragon_horn")),
			Map.entry("spiked", List.of("dragon_scale")),
			Map.entry("gilded", List.of("midas_jewel")),
			Map.entry("necrotic", List.of("necromancers_brooch")),
			Map.entry("ancient", List.of("precursor_gear")),
			Map.entry("pure", List.of("pure_seeds")),
			Map.entry("rapid", List.of("rapid_cannon", "quickstone")),
			Map.entry("spicy", List.of("spicy_wart")),
			Map.entry("spiritual", List.of("spirit_stone")),
			Map.entry("suspicious", List.of("suspicious_vial")),
			Map.entry("warped", List.of("warped_stone")),
			Map.entry("legendary", List.of("adventurers_stone")),
			Map.entry("sparkling", List.of("lustrous_orb")),
			Map.entry("heroic", List.of("heroic_stone", "ender_monocle")),
			Map.entry("mystical", List.of("magical_scroll")),
			Map.entry("nebulous", List.of("black_hole_fragment")),
			Map.entry("sharpened", List.of("whetstone")),
			Map.entry("perfect", List.of("gleaming_crystal")),
			Map.entry("fierce", List.of("feral_claw")),
			Map.entry("light", List.of("training_weights")),
			Map.entry("precise", List.of("precise_lens")),
			Map.entry("loving", List.of("loving_heart")),
			Map.entry("riftbound", List.of("rift_shard")),
			Map.entry("viscous", List.of("gelatinous_glob")),
			Map.entry("primordial", List.of("primordial_ooze")));

	private record Upgrade(String name, String id, int amount) {
	}

	private final BoolSetting npc = add(new BoolSetting("npc", "NPC price", "What a shop pays for one.", true));
	private final BoolSetting upgrades = add(new BoolSetting("upgrades", "Upgrade breakdown", "For upgraded items, what each upgrade costs on the market, and the total.", true));

	/** Names of the items on the market, for the auction search's suggestions. */
	public static java.util.List<String> itemNames() {
		return Market.names();
	}

	public ItemPrices() {
		super("itemPrices", "Item Prices", "Auction, bazaar and shop prices under an item's lore. Hold Shift for the stack.", Category.ITEMS, true);
	}

	@Override
	public void init() {
		ItemTooltipCallback.EVENT.register((stack, context, type, lines) -> {
			if (!enabled()) return;
			int first = lines.size();
			add(stack, lines);
			shiftHint(stack, lines, first);
		});
	}

	/** On a stack, the first price says which amount it's for and how to see the other. */
	private static void shiftHint(ItemStack stack, List<Component> lines, int first) {
		int count = stack.getCount();
		if (count < 2 || lines.size() <= first || !lines.get(first).getString().contains("§6")) return;
		String hint = Minecraft.getInstance().hasShiftDown() ? " §8[for all " + count + "]" : " §8[hold Shift for " + count + "]";
		lines.set(first, lines.get(first).copy().append(hint));
	}

	private void add(ItemStack stack, List<Component> lines) {
		JsonObject data = ItemData.data(stack);
		String id = ItemData.stampedId(stack);
		if (id.isEmpty()) return;
		int count = Minecraft.getInstance().hasShiftDown() ? Math.max(1, stack.getCount()) : 1;
		long now = System.currentTimeMillis();

		String name = ItemValue.name(id);
		double base = ItemValue.of(name, true);
		Double crafted = ItemValue.craft(name, true);
		if (!IronmanPrices.on()) {
			Market.Orders orders = Market.bazaar(id);
			if (orders != null) {
				if (orders.sell() > 0) line(lines, "Bazaar sell", orders.sell() * count, "");
				if (orders.buy() > 0) line(lines, "Bazaar buy", orders.buy() * count, "");
			} else auction(lines, id, data, count, now);
		}
		if (crafted != null) line(lines, "Raw craft", crafted * count, IronmanPrices.on() ? "NPC ingredients" : "raw ingredients");
		if (base > 0) line(lines, "Base item value", base * count, "");
		else lines.add(Component.literal("§7Base item value: §8unavailable"));
		if (upgrades.on()) breakdown(lines, data, Market.Upgrades.of(data), base, count, now);

		long shop = ItemData.npcSell(stack) > 0 ? ItemData.npcSell(stack) : Catalog.npcSell(id);
		if (npc.on() && shop > 0) line(lines, "NPC", (double) shop * count, "");
	}

	private void auction(List<Component> lines, String id, JsonObject data, int count, long now) {
		Market.History history = Market.history(id);
		if (history == null) {
			lines.add(Component.literal("§7Price: §8loading..."));
			return;
		}
		Market.Upgrades mine = Market.Upgrades.of(data);
		String window = history.days() + "d";
		List<PriceMath.Sale> plain = history.with(Market.Upgrades.NONE);
		long value = PriceMath.value(plain, now);
		Long asking = Market.listed(id);
		// The cheapest you could buy one for now; what they've sold for when none is on sale.
		if (asking != null) line(lines, "Lowest BIN", (double) asking * count, "");
		else if (plain.size() >= PriceMath.ENOUGH) line(lines, "Auction", (double) value * count, plain.size() + " sales, " + window);
		else if (value > 0) line(lines, "Auction", (double) value * count, "only " + plain.size() + (plain.size() == 1 ? " sale, " : " sales, ") + window);
		// What copies upgraded just like this one have really sold for.
		if (!mine.equals(Market.Upgrades.NONE)) {
			List<PriceMath.Sale> same = history.with(mine);
			if (same.size() >= PriceMath.ENOUGH) line(lines, "Sold like yours", (double) PriceMath.value(same, now) * count, same.size() + " sales, " + window);
		}
	}

	/** Each upgrade on the item at what it costs on the market today, then the item and its upgrades together. */
	private static void breakdown(List<Component> lines, JsonObject data, Market.Upgrades mine, double base, int count, long now) {
		List<Upgrade> found = new ArrayList<>();
		if (mine.recombobulated()) found.add(new Upgrade("Recombobulator", "recombobulator_3000", 1));
		if (mine.potatoBooks() > 0) found.add(new Upgrade("Hot Potato Book", "hot_potato_book", mine.potatoBooks()));
		if (mine.goldenPotatoBooks() > 0) found.add(new Upgrade("Golden Hot Potato Book", "golden_hot_potato_book", mine.goldenPotatoBooks()));
		if (mine.artOfWar()) found.add(new Upgrade("The Art of War", "art_of_war", 1));
		// The first five stars take 1, 2, 3, 4 and 5 Ritual Residue (their essence has no market price); later ones are Dungeon Stars.
		int starred = Math.clamp(mine.stars(), 0, 5);
		if (starred > 0) found.add(new Upgrade("Stars 1-" + starred + ", Ritual Residue", "ritual_residue", starred * (starred + 1) / 2));
		if (mine.stars() > 5) found.add(new Upgrade("Dungeon Star", "first_dungeon_star", mine.stars() - 5));
		String reforge = data.get("item_data") instanceof JsonObject d && d.get("reforge") instanceof com.google.gson.JsonPrimitive r ? r.getAsString() : "";
		List<String> stones = STONES.get(reforge.toLowerCase(Locale.ROOT));
		if (stones != null) {
			// Where two stones give the same reforge, the cheaper one that has a price.
			String stone = stones.getFirst();
			for (String other : stones) {
				double c = cost(other, now);
				if (c > 0 && (cost(stone, now) <= 0 || c < cost(stone, now))) stone = other;
			}
			found.add(new Upgrade(reforge + " reforge stone", stone, 1));
		}
		if (found.isEmpty()) return;

		lines.add(Component.literal("§7Upgrades:"));
		double total = 0;
		for (Upgrade u : found) {
			double each = cost(u.id, now);
			total += each * u.amount;
			String label = "§8 - §7" + u.name + (u.amount > 1 ? " ×" + u.amount : "") + ": ";
			lines.add(Component.literal(label + (each > 0 ? "§6" + PriceMath.coins(each * u.amount * count) : "§8no price yet")));
		}
		if (base > 0 && total > 0) line(lines, "Total with upgrades", (base + total) * count, "");
	}

	/** What one of an upgrade's materials costs to buy today; 0 while that isn't known. */
	private static double cost(String id, long now) {
		return ItemValue.of(ItemValue.name(id), true);
	}

	private static void line(List<Component> lines, String label, double coins, String note) {
		lines.add(Component.literal("§7" + label + ": §6" + PriceMath.coins(coins) + (note.isEmpty() ? "" : " §8(" + note + ")")));
	}
}
