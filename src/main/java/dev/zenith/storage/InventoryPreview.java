package dev.zenith.storage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

public final class InventoryPreview {
    private static final String ID = "hud.inventoryPreview";
    // No header. The panel is nine columns of item slots - it does not need a label
    // saying so, and the label plus its rule cost 20px of height on a readout whose
    // whole job is to stay out of the way.
    private static final int PAD = 4, CELL = 18, GAP = 6, WIDTH = PAD * 2 + CELL * 9;
    private static final class Samples {
        private static final ItemStack[] STACKS = {new ItemStack(Items.DIAMOND, 12), new ItemStack(Items.OBSIDIAN, 64),
                new ItemStack(Items.AMETHYST_SHARD, 32), new ItemStack(Items.DIAMOND_PICKAXE)};
    }

    private InventoryPreview() {}



    public static void init() {
        dev.zenith.ui.Hud.register(new dev.zenith.ui.Hud.Element() {
            public String id() { return "invpreview"; }
            public String name() { return "Inventory preview"; }
            public float defaultX() { return .5f - WIDTH / 2f / 480f; }
            public float defaultY() { return .80f; }
            private boolean shows(boolean sample) {
                Minecraft mc = Minecraft.getInstance();
                return sample || dev.zenith.Config.get().invPreview && mc.player != null && mc.level != null && !mc.options.hideGui
                        && !(mc.screen instanceof dev.zenith.ui.ZenithScreen);
            }
            public int[] size(boolean sample) { return shows(sample) ? drawAt(null, Minecraft.getInstance().font, 0, 0, sample) : null; }
            public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) { if (shows(sample)) drawAt(g, Minecraft.getInstance().font, x, y, sample); }
        });
    }

    static int inventoryIndex(int row, int column) {
        if (row < 0 || row > 3 || column < 0 || column > 8) throw new IllegalArgumentException("Slot outside preview");
        return row == 3 ? column : 9 + row * 9 + column;
    }

    static int height(boolean withHotbar) {
        return PAD * 2 + CELL * 3 + (withHotbar ? GAP + CELL : 0);
    }

    /**
     * An outline and nothing else.
     *
     * This used to borrow InventoryGlass.frame, which fills with the theme's own
     * background colour - so the readout arrived tinted, and over dark stone it read
     * as a coloured sheet laid on the world rather than a window onto it. The fill is
     * now neutral black at whatever the slider says, which at the bottom of the range
     * is genuinely clear rather than clear-ish. At zero dev.zenith.Config.get().invPreviewOpacity the frame goes away
     * too: leaving its accent ring visible made "clear" still look like a panel.
     */
    private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        if (dev.zenith.Config.get().invPreviewOpacity <= 0) return;
        Draw.roundedRect(g, x, y, w, h, Theme.RADIUS, Draw.alpha(0xFF000000, (float) dev.zenith.Config.get().invPreviewOpacity));
        // A pixel is as thin as a line gets, so "thinner" here means fainter: the readout
        // sits over the world and its edge only has to say where it stops.
        Draw.roundedRing(g, x, y, w, h, Theme.RADIUS, Draw.alpha(Theme.accent(), .35f));
    }

    /** Slot outline with no fill, so an empty slot shows the world through it. */
    private static void slot(GuiGraphicsExtractor g, int x, int y) {
        // Kept, but barely: the grid is worth seeing so an empty slot reads as a slot
        // rather than a gap, and anything stronger fights the rarity outlines over it.
        Draw.roundedRing(g, x - 1, y - 1, CELL, CELL, 2, Draw.alpha(Theme.text(), .16f));
    }

    private static int[] drawAt(GuiGraphicsExtractor g, Font font, int x, int y, boolean sample) {
        int h = height(dev.zenith.Config.get().invPreviewHotbar);
        if (g == null) return new int[]{WIDTH, h};
        Minecraft mc = Minecraft.getInstance();
        g.nextStratum();
        frame(g, x, y, WIDTH, h);
        for (int row = 0; row < (dev.zenith.Config.get().invPreviewHotbar ? 4 : 3); row++) {
            g.nextStratum();
            int sy = y + PAD + row * CELL + (row == 3 ? GAP : 0);
            for (int column = 0; column < 9; column++) {
                int sx = x + PAD + column * CELL;
                slot(g, sx, sy);
                int index = inventoryIndex(row, column);
                ItemStack stack = sample ? (index % 7 == 0 ? Samples.STACKS[index % Samples.STACKS.length] : ItemStack.EMPTY)
                        : mc.player == null ? ItemStack.EMPTY : mc.player.getInventory().getItem(index);
                if (row == 3 && mc.player != null && mc.player.getInventory().getSelectedSlot() == column)
                    Draw.roundedOutline(g, sx - 1, sy - 1, CELL, CELL, 2, Theme.accent(), 0);
                if (!stack.isEmpty()) {
                    dev.zenith.feature.RarityMarks.behind(g, stack, sx, sy, dev.zenith.feature.RarityMarks.Where.PREVIEW);
                    dev.zenith.feature.RarityMarks.front(g, stack, sx, sy, dev.zenith.feature.RarityMarks.Where.PREVIEW);
                    g.item(stack, sx, sy);
                    g.itemDecorations(font, stack, sx, sy);
                }
            }
        }
        return new int[]{WIDTH, h};
    }
}
