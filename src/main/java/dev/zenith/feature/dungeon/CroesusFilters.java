package dev.zenith.feature.dungeon;

import dev.zenith.core.Features;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.profile.ItemData;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.regex.Pattern;

import static dev.zenith.ui.Draw.*;

/** Filter in place. Each visible run still uses the server's original slot. */
final class CroesusFilters {
    enum Rank {
        ALL("All", 0), S_OR_HIGHER("S", 270), S_PLUS("S+", 300);
        final String label;
        final int score;
        Rank(String label, int score) { this.label = label; this.score = score; }
    }
    private static final Pattern TITLE = Pattern.compile("(?i)^Croesus\\s*[-–—:]\\s*Dungeon Treasures\\b.*");
    private static final Pattern SCORE = Pattern.compile("(?i)\\b(\\d{1,4})\\s+Score\\b|\\bScore\\s*:?\\s*(\\d{1,4})\\b");
    private static final Pattern USED = Pattern.compile("(?i)^(?:Kismet(?: Feather)?(?: reroll)?\\s*:?\\s*(?:already )?(?:unavailable|used|spent|rerolled)|(?:already )?rerolled(?: with (?:a )?Kismet(?: Feather)?)?)[.!]?$");
    private static final int WIDTH = 150, HEIGHT = 140, MINT = 0xFF6DE8BE, WHITE = 0xFFF5F5FF, SUB = 0xFFB1B8D0;
    final AbstractContainerScreen<?> screen;
    private final ChestMenu menu;
    private final BoolSetting opened, rerolled;
    private final ChoiceSetting<Rank> rank;
    private final Run[] runs = new Run[45];
    private boolean pressed;

    CroesusFilters(AbstractContainerScreen<?> screen, ChestMenu menu, BoolSetting opened,
                   BoolSetting rerolled, ChoiceSetting<Rank> rank) {
        this.screen = screen;
        this.menu = menu;
        this.opened = opened;
        this.rerolled = rerolled;
        this.rank = rank;
    }

    static boolean matches(String title) { return TITLE.matcher(title).matches(); }

    private record Run(ItemStack stack, Object name, Object lore, int score, boolean settled, boolean used) {}
    private Run run(int index) {
        ItemStack stack = menu.getSlot(index).getItem();
        var name = stack.get(DataComponents.CUSTOM_NAME);
        var lore = stack.get(DataComponents.LORE);
        Run cached = runs[index];
        if (cached != null && cached.stack == stack && cached.name == name && cached.lore == lore) return cached;
        String title = ItemData.name(stack);
        var m = SCORE.matcher(title);
        int score = m.find() ? Integer.parseInt(m.group(1) == null ? m.group(2) : m.group(1)) : -1;
        boolean settled = stack.is(Items.MINECART), used = false;
        for (String line : ItemData.lore(stack)) {
            if (line.regionMatches(true, 0, "Reward already settled", 0, 22)) settled = true;
            if (USED.matcher(line).matches()) used = true;
        }
        return runs[index] = new Run(stack, name, lore, score, settled, used);
    }

    private boolean excluded(Run run) {
        return (opened.on() && run.settled) || (rerolled.on() && run.used)
                || (run.score >= 0 && run.score < rank.get().score);
    }

    boolean hidden(Slot slot) {
        if (slot == null || slot.index < 10 || slot.index >= 45 || slot.index % 9 == 0 || slot.index % 9 == 8) return false;
        return excluded(run(slot.index));
    }

    private record Layout(int x, int y, float scale) {}
    private Layout layout() {
        var window = (ContainerScreenAccess)screen;
        int x = window.zenith$leftPos() + 182;
        float scale = Math.min(1f, (screen.width - x - 3f) / WIDTH);
        return new Layout(x, Math.max(3, window.zenith$topPos()), scale);
    }

    boolean consumeRelease() {
        boolean result = pressed;
        pressed = false;
        return result;
    }

    boolean click(double mx, double my, int button) {
        Layout l = layout();
        if (l.scale <= 0) return false;
        double x = (mx - l.x) / l.scale, y = (my - l.y) / l.scale;
        if (!inside(x, y, 0, 0, WIDTH, HEIGHT)) return false;
        pressed = true;
        if (button != 0) return true;
        if (inside(x, y, 7, 30, 136, 22)) opened.toggle();
        else if (inside(x, y, 7, 54, 136, 22)) rerolled.toggle();
        else if (inside(x, y, 9, 96, 132, 21)) rank.set(Rank.values()[(int)x < 53 ? 0 : x < 97 ? 1 : 2]);
        else if (inside(x, y, 103, 119, 40, 17)) {
            opened.reset();
            rerolled.reset();
            rank.reset();
        } else return true;
        Features.save();
        return true;
    }

    void draw(GuiGraphicsExtractor g, int mx, int my) {
        Layout l = layout();
        if (l.scale <= 0) return;
        double x = (mx - l.x) / l.scale, y = (my - l.y) / l.scale;
        int total = 0, visible = 0;
        for (int row = 1; row <= 4; row++) for (int col = 1; col <= 7; col++) {
            Run r = run(row * 9 + col);
            if (r.score < 0 && !r.settled && !r.used) continue;
            total++;
            if (!excluded(r)) visible++;
        }
        var font = Minecraft.getInstance().font;
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(l.x, l.y);
        pose.scale(l.scale, l.scale);
        round(g, 1, 3, WIDTH, HEIGHT, 8, 0x55000000);
        round(g, 0, 0, WIDTH, HEIGHT, 8, 0xFA101321);
        roundOutline(g, 0, 0, WIDTH, HEIGHT, 8, 0xFF464962);
        text(g, font, "§lRun filters", 11, 10, WHITE);
        textRight(g, font, visible + " / " + total, WIDTH - 11, 10, MINT);
        rect(g, 10, 25, 130, 1, 0xFF34374A);
        toggle(g, 30, opened, x, y);
        toggle(g, 54, rerolled, x, y);
        text(g, font, "Minimum rank", 11, 82, SUB);
        for (var option : Rank.values()) {
            int left = 9 + 44 * option.ordinal();
            boolean selected = rank.get() == option;
            boolean hover = inside(x, y, left, 96, 44, 21);
            round(g, left, 96, 43, 21, 4, selected ? 0xFF204741 : hover ? 0xFF353B54 : 0xFF22273B);
            if (selected) roundOutline(g, left, 96, 43, 21, 4, 0xFF468D7C);
            textCentered(g, font, option.label, left + 22, 103, selected ? MINT : WHITE);
        }
        int min = rank.get().score;
        text(g, font, min == 0 ? "All scores" : min + "+ score", 11, 124, SUB);
        textRight(g, font, "Reset", 139, 124, inside(x,y,103,119,40,17) ? WHITE : 0xFFFFCF69);
        pose.popMatrix();
    }

    private static void toggle(GuiGraphicsExtractor g, int top, BoolSetting setting, double x, double y) {
        if (inside(x, y, 7, top, 136, 22)) round(g, 7, top, 136, 22, 4, 0xFF22273B);
        text(g, Minecraft.getInstance().font, setting.name, 11, top + 7, WHITE);
        round(g, 116, top + 5, 23, 12, 6, setting.on() ? MINT : 0xFF444B65);
        round(g, setting.on() ? 129 : 118, top + 7, 8, 8, 4, setting.on() ? 0xFF11302B : WHITE);
    }
}
