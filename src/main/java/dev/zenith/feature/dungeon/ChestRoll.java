package dev.zenith.feature.dungeon;

import dev.zenith.feature.price.PriceMath;
import dev.zenith.profile.ProfileItems;
import dev.zenith.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import static dev.zenith.ui.Draw.*;

/** The strip is cosmetic. Its center card is always a copy of an actual reward. */
final class ChestRoll {
    private static final int STOP = 33, STEP = 84, GOLD = 0xFFFFCF68;
    private record Card(String name, ItemStack stack, int color) {}
    private final Card[] strip = new Card[STOP + 5];
    private final ChestRewards.Reward winner;
    private final String tier;
    private final int duration;
    private int last;
    private boolean chimed;

    ChestRoll(ChestRewards chest, int floor, int duration) {
        this.duration = duration;
        tier = chest.tier();
        winner = chest.items().getFirst();
        List<Card> pool = new ArrayList<>();
        for (var r : chest.items()) pool.add(new Card(r.name(), r.icon(), ChestPanel.tint(r.icon())));
        rewards(floor, tier, (name, item, color) -> add(pool, name, item, color));
        var random = ThreadLocalRandom.current();
        for (int i = 0; i < strip.length; i++) {
            Card card;
            do card = pool.get(random.nextInt(pool.size()));
            while (i > 0 && card == strip[i - 1] || Math.abs(i - STOP) == 1 && card == pool.getFirst());
            strip[i] = i == STOP ? pool.getFirst() : card;
        }
    }

    @FunctionalInterface
    private interface RewardList { void add(String name, Item icon, int color); }
    static List<String> names() {
        var names = new java.util.LinkedHashSet<String>();
        for (int floor = 1; floor <= 7; floor++) rewards(floor, "Bedrock", (name, icon, color) -> names.add(name));
        return List.copyOf(names);
    }
    private static void rewards(int floor, String tier, RewardList list) {
        list.add("Undead Essence", Items.ROTTEN_FLESH, 0xFFC58AFF);
        list.add("Wither Essence", Items.WITHER_SKELETON_SKULL, 0xFFC58AFF);
        list.add("Hot Potato Book", Items.BOOK, 0xFFC58AFF);
        list.add("Fuming Potato Book", Items.ENCHANTED_BOOK, 0xFFC58AFF);
        list.add("Recombobulator 3000", Items.REDSTONE_BLOCK, 0xFFFFB847);
        switch (floor) {
            case 1 -> {
                list.add("Bonzo's Staff", Items.BLAZE_ROD, 0xFF7EA6FF);
                list.add("Bonzo's Mask", Items.PLAYER_HEAD, 0xFF7EA6FF);
            }
            case 2 -> {
                list.add("Adaptive Blade", Items.STONE_SWORD, GOLD);
                list.add("Scarf's Studies", Items.BOOK, 0xFF7EA6FF);
                list.add("Red Scarf", Items.RED_DYE, 0xFF7EA6FF);
            }
            case 3 -> {
                list.add("Adaptive Chestplate", Items.LEATHER_CHESTPLATE, 0xFFC58AFF);
                list.add("Adaptive Helmet", Items.LEATHER_HELMET, 0xFFC58AFF);
            }
            case 4 -> list.add("Colossus Core", Items.HEAVY_CORE, GOLD);
            case 7 -> {
                list.add("Wither Catalyst", Items.WITHER_SKELETON_SKULL, 0xFF7EA6FF);
                list.add("Wither Chestplate", Items.IRON_CHESTPLATE, GOLD);
                if (tier.equals("Bedrock")) {
                    list.add("Necron's Handle", Items.STICK, 0xFFFF74E5);
                    list.add("Implosion Scroll", Items.PAPER, 0xFFFF74E5);
                }
            }
        }
    }

    private static void add(List<Card> cards, String name, Item fallback, int color) {
        if (cards.stream().anyMatch(c -> c.name.equalsIgnoreCase(name))) return;
        ItemStack icon = ProfileItems.icon(name);
        cards.add(new Card(name, icon == null || icon.isEmpty() ? new ItemStack(fallback) : icon, color));
    }

    boolean draw(GuiGraphicsExtractor g, long elapsed, boolean sounds) {
        if (elapsed >= duration + 1250) return false;
        float t = Math.clamp((float)elapsed / duration, 0f, 1f);
        float reveal = Math.clamp((elapsed - duration) / 310f, 0f, 1f);
        float travel = (float)(STOP - (STOP - 4) * Math.pow(1 - t, 2.65));
        int under = Math.round(travel);
        if (sounds && under != last && last != 0 && t < 1)
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f, .32f));
        last = under;
        if (t >= 1 && sounds && !chimed) {
            chimed = true;
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f, .48f));
        }

        int w = g.guiWidth(), h = g.guiHeight();
        var font = Minecraft.getInstance().font;
        float scale = Math.min(w / 640f, h / 360f);
        g.nextStratum();
        g.fillGradient(0, 0, w, h, 0xEE070917, 0xF20E1020);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(w * .5f, h * .5f);
        pose.scale(scale, scale);
        String title = "§l" + tier.toUpperCase(java.util.Locale.ROOT) + " CHEST";
        int edge = font.width(title) / 2 + 13;
        rect(g, -edge - 48, -88, 48, 1, 0x99C39549);
        rect(g, edge, -88, 48, 1, 0x99C39549);
        textCentered(g, font, title, 0, -92, GOLD);
        round(g, -277, -65, 554, 128, 9, 0xEE101423);
        roundOutline(g, -277, -65, 554, 128, 9, 0xFF454A61);
        g.enableScissor(-270, -61, 270, 59);
        int center = strip[STOP].color;
        for (int i = Math.max(0, under - 4); i <= Math.min(strip.length - 1, under + 4); i++) {
            if (i == STOP && reveal > 0) continue;
            float x = (i - travel) * STEP;
            if (Math.abs(x) < 312) card(g, strip[i], x, 1, reveal);
        }
        for (int i = 0; i < 42; i++) {
            int shade = (int)(245 * Math.pow(1 - i / 42f, 1.5)) << 24 | 0x101423;
            rect(g, -270 + i, -60, 1, 118, shade);
            rect(g, 269 - i, -60, 1, 118, shade);
        }
        g.disableScissor();
        if (reveal > 0) {
            for (int i = 0; i < 24; i++) {
                double a = i * 2.4;
                float distance = 51 + (20 + i % 6 * 6) * reveal;
                int x = (int)(Math.cos(a) * distance * 1.3), y = (int)(Math.sin(a) * distance);
                rect(g, x, y, 2, 2, (int)((1 - reveal) * 255) << 24 | center & 0xffffff);
            }
            card(g, strip[STOP], 0, 1 + reveal * .11f + .07f * (float)Math.sin(reveal * Math.PI), 0);
        }
        g.nextStratum();
        if (t < 1) rect(g, 0, -56, 1, 110, 0x9CFFDA70);
        for (int i = 0; i < 8; i++) {
            rect(g, i - 7, -66 + i, 15 - 2 * i, 1, GOLD);
            rect(g, i - 7, 63 - i, 15 - 2 * i, 1, GOLD);
        }
        if (t >= 1) {
            String label = "§l" + (winner.count() > 1 ? winner.count() + "x " : "") + winner.name();
            float z = Math.min(1.55f, 440f / Math.max(1, font.width(label)));
            textScaled(g, font, label, -font.width(label)*z/2, 79 + 4*(1-reveal), z, center);
            if (winner.total() > 0) textCentered(g, font, PriceMath.coins(winner.total()) + " coins", 0, 99, GOLD);
        } else {
            round(g, -85, 79, 170, 2, 1, 0xFF41465D);
            round(g, -85, 79, Math.round(170 * t), 2, 1, GOLD);
            textCentered(g, font, "Click or press Esc to skip", 0, 93, 0xFFB6BCCE);
        }
        pose.popMatrix();
        return true;
    }

    private static void card(GuiGraphicsExtractor g, Card card, float x, float zoom, float dim) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, -1);
        pose.scale(zoom, zoom);
        int rgb = card.color & 0xffffff;
        round(g, -40, -51, 80, 102, 5, 0xFF1B2030);
        g.fillGradient(-39, -49, 39, 49, 0x09000000 | rgb, 0x46000000 | rgb);
        roundOutline(g, -40, -51, 80, 102, 5, (zoom > 1 ? 0xff000000 : 0x70000000) | rgb);
        rect(g, -34, 48, 68, 2, card.color);
        pose.pushMatrix();
        pose.translate(0, -11);
        pose.scale(2.45f, 2.45f);
        g.item(card.stack, -8, -8);
        pose.popMatrix();
        var font = Minecraft.getInstance().font;
        int longest = 1;
        for (String word : card.name.split(" ")) longest = Math.max(longest, font.width(word));
        float labelScale = Math.min(1f, 72f / longest);
        var lines = Draw.wrap(font, card.name, (int)(73 / labelScale));
        for (int i = 0; i < Math.min(2, lines.size()); i++)
            textScaled(g, font, lines.get(i), -font.width(lines.get(i)) * labelScale / 2, (lines.size() > 1 ? 19 : 24) + 10*i, labelScale, 0xFFF6F4FF);
        if (dim > 0) round(g, -40, -51, 80, 102, 5, (int)(dim * 166) << 24 | 0x090B18);
        pose.popMatrix();
    }
}
