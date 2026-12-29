package dev.zenith.feature.dungeon;

import dev.zenith.core.Text;
import dev.zenith.feature.price.ItemValue;
import dev.zenith.feature.price.Market;
import dev.zenith.feature.price.NpcPrices;
import dev.zenith.profile.ItemData;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** A snapshot of the reward slots, including the quantities hidden by Minecraft's stack limit. */
record ChestRewards(String tier, List<Reward> items, double cost) {
    private static final Pattern TITLE = Pattern.compile("(?i)^(?:(?:Croesus|Dungeon Rewards|Dungeon Treasures)\\s*[-»:>]\\s*)?(Wood(?:en)?|Gold(?:en)?|Diamond|Emerald|Obsidian|Bedrock)(?: Chest\\b.*)?$");
    private static final Pattern COUNT = Pattern.compile("(?i)^(?:([\\d,]+)\\s*[x×]\\s+(.+)|(.+?)\\s*[x×]\\s*([\\d,]+))$");
    private static final Pattern AMOUNT = Pattern.compile("(?i)^Amount:\\s*([\\d,]+)$");
    private static final Pattern COST = Pattern.compile("(?i)^(?:(?:Open|Opening|Chest) )?(?:Cost|Price)\\b\\s*:?\\s*(.*)$");
    private static final Pattern COINS = Pattern.compile("(?i)^([\\d,]+(?:\\.\\d+)?)\\s*([kmbt]?)\\s*coins?$");
    record Quote(double unit, String source) {}
    record Reward(ItemStack icon, String name, int count, Quote quote) {
        boolean essence() { return name.toLowerCase(Locale.ROOT).contains("essence"); }
        double total() { return quote.unit * count; }
    }
    private record Counted(String name, int count) {}

    static String tier(String title) {
        var m = TITLE.matcher(Text.plain(title));
        if (!m.matches()) return null;
        String name = m.group(1).toLowerCase(Locale.ROOT);
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    static ChestRewards read(ChestMenu menu, String tier) {
        var items = new ArrayList<Reward>();
        // The same six-row detail view is used by saved and end-of-run rewards.
        // Row four holds the purchase control. Kismet, back and close are below it.
        ItemStack button = menu.getSlot(31).getItem();
        if (!button.is(Items.CHEST) && !button.is(Items.TRAPPED_CHEST) && !button.is(Items.ENDER_CHEST)
                && ItemData.lore(button).stream().noneMatch(line -> COST.matcher(line).matches())) return null;
        double cost = price(ItemData.lore(button));
        for (int i = 0; i < 27; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (stack.isEmpty() || stack.getItem() instanceof net.minecraft.world.item.BlockItem block
                    && block.getBlock() instanceof net.minecraft.world.level.block.IronBarsBlock) continue;
            List<String> lore = ItemData.lore(stack);
            String name = ItemData.name(stack);
            if (name.isBlank() || name.matches("(?i)^(?:close|go back|reroll chest|rewards|chest rewards)$")) continue;
            Counted part = counted(name, stack.getCount());
            int count = part.count;
            for (String line : lore) {
                var amount = AMOUNT.matcher(line);
                if (amount.matches()) count = quantity(amount.group(1), count);
            }
            String id = ItemData.stampedId(stack);
            if (id.isEmpty()) id = ItemData.id(stack);
            if (id == null || id.isBlank()) id = ItemValue.id(part.name);
            items.add(new Reward(stack.copy(), part.name, count, rewardQuote(stack, id, part.name)));
        }
        if (items.isEmpty()) return null;
        items.sort(Comparator.comparing(Reward::essence).thenComparing(Comparator.comparingDouble(Reward::total).reversed()));
        return new ChestRewards(tier, List.copyOf(items), cost);
    }

    private static int quantity(String s, int fallback) {
        double n = Text.number(s);
        return n >= 1 && n <= Integer.MAX_VALUE ? (int)n : fallback;
    }

    private static Counted counted(String name, int fallback) {
        var m = COUNT.matcher(name);
        if (!m.matches()) return new Counted(name, fallback);
        return m.group(1) != null ? new Counted(m.group(2).strip(), quantity(m.group(1), fallback))
                : new Counted(m.group(3).strip(), quantity(m.group(4), fallback));
    }

    // Ordinary dungeon supplies are sold back to the NPC. Sparse auctions can
    // contain a single transfer worth billions. Use the server's current sell tag first.
    private static Quote rewardQuote(ItemStack stack, String id, String name) {
        // Tags on items made before the shop prices changed still carry the old number.
        long sell = NpcPrices.of(name) > 0 ? NpcPrices.of(name) : ItemData.npcSell(stack);
        double npc = sell > 0 ? sell : ItemValue.npc(name);
        double fallback = switch (name.toLowerCase(Locale.ROOT)) {
            case "spirit leap", "catacomb decoy", "trap defusal kit", "ward beacon" -> 1_000;
            case "superboom tnt" -> 5;
            case "revive stone" -> 1;
            default -> 0;
        };
        if (fallback > 0) return new Quote(npc > 0 ? npc : fallback, "NPC sell");
        Quote market = quote(id, name, false);
        if (npc > 0 && market.unit <= npc) return new Quote(npc, "NPC sell");
        return market;
    }

    private static Quote quote(String id, String name, boolean buy) {
        if (id != null && !id.isBlank()) {
            var trade = Market.trade(id, buy);
            if (trade != null && trade.value() > 0) return new Quote(trade.value(), trade.source());
            var auction = Market.auction(id);
            if (auction != null && auction.value() > 0) return new Quote(auction.value(), auction.source());
            double median = Market.auctionMedian(id);
            if (median > 0) return new Quote(median, "Auction median");
        }
        double value = ItemValue.of(name, buy);
        return value > 0 && Double.isFinite(value) ? new Quote(value, "Estimate") : new Quote(0, "Unpriced");
    }

    static double price(List<String> lore) {
        boolean reading = false, found = false;
        double total = 0;
        for (String raw : lore) {
            String line = raw.strip();
            var label = COST.matcher(line);
            if (label.matches()) {
                reading = true;
                line = label.group(1);
            }
            if (!reading) continue;
            if (line.isEmpty()) {
                if (found) break;
                continue;
            }
            if (line.matches("(?i)^(click |right.click |left.click |you |requires |kismet |already |coins are |coins will |coins come |your purse).*")) break;
            for (String token : line.split("\\s*\\+\\s*")) {
                String part = token.replaceFirst("^[•◆-]\\s*", "");
                if (part.matches("(?i)free!?")) return 0;
                var coins = COINS.matcher(part);
                if (coins.matches()) {
                    double n = Text.number(coins.group(1) + coins.group(2));
                    if (n < 0) return Double.NaN;
                    total += n;
                } else {
                    Counted item = counted(part, 1);
                    double unit = quote(ItemValue.id(item.name), item.name, true).unit;
                    if (!(unit > 0)) return Double.NaN;
                    total += unit * item.count;
                }
                found = true;
            }
        }
        return found ? total : Double.NaN;
    }

    double value() { return items.stream().mapToDouble(Reward::total).sum(); }
    boolean complete() { return items.stream().allMatch(item -> item.total() > 0); }
}
