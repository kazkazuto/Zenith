package dev.zenith.feature.dungeon;

import dev.zenith.feature.RarityMarks;
import dev.zenith.feature.price.PriceMath;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static dev.zenith.ui.Draw.*;

final class ChestPanel {
    private static final int WIDTH = 206, GOLD = 0xFFFFCF69, WHITE = 0xFFF5F5FF, SUB = 0xFFADB4CA;
    private static final ItemStack ICON = new ItemStack(Items.CHEST);

    static int tint(ItemStack stack) {
        int c = RarityMarks.colour(stack) & 0xffffff;
        return switch (c) {
            case 0 -> WHITE;
            case 0xAA00AA -> 0xFFD08FFF;
            case 0x5555FF -> 0xFF87AAFF;
            case 0xFFAA00 -> GOLD;
            default -> 0xff000000 | c;
        };
    }

    static void draw(GuiGraphicsExtractor g, ContainerScreenAccess window, ChestRewards chest) {
        int x = window.zenith$leftPos() + 184, top = window.zenith$topPos();
        int height = 116 + chest.items().size() * 29;
        float scale = Math.min(1f, Math.min((g.guiWidth() - x - 4f) / WIDTH, (g.guiHeight() - 6f) / height));
        if (scale <= 0) return;
        var font = Minecraft.getInstance().font;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, Math.max(2, Math.min(top, g.guiHeight() - height * scale - 3)));
        pose.scale(scale, scale);
        round(g, 1, 3, WIDTH + 1, height, 9, 0x61000000);
        round(g, 0, 0, WIDTH, height, 8, 0xF6101321);
        roundOutline(g, 0, 0, WIDTH, height, 8, 0xFF464962);
        g.item(ICON, 10, 8);
        text(g, font, "§l" + chest.tier() + " Chest", 32, 12, WHITE);
        textRight(g, font, "COINS", WIDTH - 11, 12, GOLD);
        rect(g, 11, 31, WIDTH - 22, 1, 0xFF34374A);
        int y = 36;
        for (var reward : chest.items()) {
            int c = tint(reward.icon());
            round(g, 10, y + 2, 22, 22, 4, 0x24000000 | c & 0xffffff);
            g.item(reward.icon(), 13, y + 5);
            String price = reward.total() > 0 ? PriceMath.coins(reward.total()) : "—";
            text(g, font, Draw.fit(font, reward.name(), WIDTH - 53 - font.width(price)), 38, y + 3, c);
            textRight(g, font, price, WIDTH - 11, y + 3, WHITE);
            String qty = reward.count() + "x";
            if (reward.quote().unit() > 0) qty += " " + PriceMath.coins(reward.quote().unit());
            textScaled(g, font, qty + "  ·  " + (reward.total() > 0 ? reward.quote().source() : "No price · excluded"), 38, y + 15, .85f, SUB);
            y += 29;
        }
        rect(g, 11, y + 2, WIDTH - 22, 1, 0xFF34374A);
        boolean known = Double.isFinite(chest.cost()), full = chest.complete();
        double value = chest.value(), net = value - chest.cost();
        text(g, font, full ? "Reward value" : "Priced rewards", 12, y + 11, SUB);
        textRight(g, font, value > 0 ? PriceMath.coins(value) : "—", WIDTH - 12, y + 11, WHITE);
        text(g, font, "Opening cost", 12, y + 25, SUB);
        textRight(g, font, !known ? "Unknown" : chest.cost() == 0 ? "Free" : "-" + PriceMath.coins(chest.cost()), WIDTH - 12, y + 25, GOLD);
        int accent = !known || !full ? GOLD : net >= 0 ? 0xFF64F2B2 : 0xFFFF818B;
        round(g, 8, y + 41, WIDTH - 16, 30, 5, 0x21000000 | accent & 0xffffff);
        text(g, font, !known ? "Net profit" : !full ? "§lKnown net" : net < 0 ? "§lNet loss" : "§lNet profit", 16, y + 52, accent);
        String result = !known ? "Cost unknown" : (net > 0 ? "+" : "") + PriceMath.coins(net);
        float size = known ? Math.min(1.4f, 94f / font.width(result)) : 1;
        textScaled(g, font, result, WIDTH - 16 - font.width(result) * size, y + 56 - 4 * size, size, accent);
        pose.popMatrix();
    }
}
