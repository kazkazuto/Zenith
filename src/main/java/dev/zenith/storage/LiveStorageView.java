package dev.zenith.storage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The storage view: every page as a card, your inventory under them, and the real menu's
 * slots moved into place, all on one panel. The server's Storage menu is this same view with
 * no page open, so going from one to the other changes the highlight and nothing else.
 */
public final class LiveStorageView {
    /** HEAD runs from the panel's top to the first card; BOTTOM closes the panel under the last thing in it. */
    private static final int HEAD = 46, BOTTOM = 10, BELOW = 8, FOOT = 18, PAD = 12, GAP = 10, INSET = 2, GRID = 17, EDGE = 6;
    /** Five cards is the width of his window at GUI 2. Past that the eye has too far to travel. */
    private static final int MAX_COLS = 5;
    /** The header needs this much across however few cards there are; INLINE_PANEL fits Vanilla view beside the search box. */
    private static final int MIN_PANEL = 380, INLINE_PANEL = 480, SEARCH_W = 168, SEARCH_H = 20;
    /** Stack sizes, so a wall of pages does not build the same few strings every frame. */
    private static final String[] COUNTS = new String[128];
    static { for (int i = 0; i < COUNTS.length; i++) COUNTS[i] = Integer.toString(i); }
    private static AbstractContainerScreen<?> owner;
    private static EditBox search;
    /** The page on the first card. Static so scrolling survives the menu reopening for each page. */
    private static int firstPage;
    /** How many page cards fit, to notice a resize. */
    private static int shownCapacity;
    private static final Map<Slot, Point> originals = new IdentityHashMap<>();
    private static int oldLeft, oldTop, oldWidth, oldHeight;

    private record Point(int x, int y) {}
    /**
     * The pages scroll inside a window (top to top + viewHeight) on the panel: the ender chest alone in the middle
     * of the first row, then five pages a row (PV 1-5, 6-10...). The inventory sits fixed under the window.
     * {@code scroll} is how far the pages are scrolled, in pixels.
     */
    record Layout(int cell, int cardWidth, int cardHeight, int firstHeight, int cols, int rows, int left, int top, int viewHeight,
                  int contentHeight, int scroll, int panelX, int panelY, int panelWidth, int panelHeight) {
        int col(int page) { return page == 0 ? cols / 2 : (page - 1) % cols; }
        int row(int page) { return page == 0 ? 0 : 1 + (page - 1) / cols; }
        int rowY(int row) { return row == 0 ? 0 : firstHeight + GAP + (row - 1) * (cardHeight + GAP); }
        int x(int page) { return left + col(page) * (cardWidth + GAP); }
        int y(int page) { return top - scroll + rowY(row(page)); }
        int height(int page) { return page == 0 ? firstHeight : cardHeight; }
        int viewBottom() { return top + viewHeight; }
        boolean visible(int page) { int y = y(page); return y < viewBottom() && y + height(page) > top; }
        int maxScroll() { return Math.max(0, contentHeight - viewHeight); }
        int inventoryHeight() { return GRID + 4 * cell + 4 + 1; }
        int inventoryX() { return panelX + (panelWidth - cardWidth) / 2; }
        int inventoryY() { return viewBottom() + BELOW; }
        int right() { return panelX + panelWidth; }
        private boolean inline() { return panelWidth >= INLINE_PANEL; }
        int searchX() { return right() - PAD - SEARCH_W; }
        int searchY() { return panelY + (inline() ? 14 : 20); }
        int vanillaRight() { return inline() ? searchX() - 12 : right() - PAD; }
        int vanillaY() { return panelY + (inline() ? 20 : 8); }
    }

    /** Where the pages are scrolled to (static so it survives the menu reopening for each page), and where they're drawn now, easing toward it. */
    private static float scrollTarget, scrollShown;
    private static long scrolledAt;

    /**
     * One panel centred in the window: the page window on top, scrolling smoothly, and the inventory under it.
     * Null means the window is too small for this view at all.
     */
    static Layout layout(int width, int height, int contentRows, int pages, int enderRows) {
        int cell = width < 354 ? 16 : 18;
        int cardWidth = 9 * cell + 4;
        int cardHeight = GRID + Math.max(5, contentRows) * cell + 5;
        int firstHeight = GRID + Math.max(3, enderRows) * cell + 5;
        int inventory = GRID + 4 * cell + 5;
        int cols = Math.clamp((width - 2 * EDGE + GAP) / (cardWidth + GAP), 1, MAX_COLS);
        int room = height - 2 * EDGE - HEAD - BOTTOM - BELOW - inventory;
        if (room < Math.min(cardHeight, 90)) return null;
        int rows = 1 + Math.max(0, (pages - 1 + cols - 1) / cols);
        int contentHeight = (rows == 1 ? firstHeight : firstHeight + GAP + (rows - 1) * (cardHeight + GAP) - GAP);
        int viewHeight = Math.min(room, contentHeight);
        int gridWidth = cols * cardWidth + (cols - 1) * GAP;
        int panelWidth = Math.min(width - 2 * EDGE, Math.max(gridWidth + 2 * PAD + 6, MIN_PANEL));
        int panelHeight = HEAD + viewHeight + BELOW + inventory + BOTTOM;
        int panelY = Math.max(EDGE, (height - panelHeight) / 2);
        int max = Math.max(0, contentHeight - viewHeight);
        int scroll = Math.round(Math.clamp(scrollShown, 0, max));
        return new Layout(cell, cardWidth, cardHeight, firstHeight, cols, rows, (width - gridWidth) / 2, panelY + HEAD, viewHeight,
                contentHeight, scroll, (width - panelWidth) / 2, panelY, panelWidth, panelHeight);
    }

    /** Eases the shown scroll toward where the wheel put it, by time, so it glides at any frame rate. */
    private static void ease(Layout l) {
        long now = System.nanoTime();
        float dt = scrolledAt == 0 ? 0f : Math.min(0.1f, (now - scrolledAt) / 1e9f);
        scrolledAt = now;
        scrollTarget = Math.clamp(scrollTarget, 0, l.maxScroll());
        float k = 1f - (float) Math.exp(-dt * 16f);
        scrollShown += (scrollTarget - scrollShown) * k;
        if (Math.abs(scrollTarget - scrollShown) < 0.3f) scrollShown = scrollTarget;
    }

    /** The mouse wheel: a smooth scroll of the pages. */
    static void scroll(AbstractContainerScreen<?> screen, double dy) {
        Layout l = layout(screen);
        if (l == null) return;
        scrollTarget = Math.clamp(scrollTarget - (float) dy * 34f, 0, l.maxScroll());
    }

    static Layout layout(AbstractContainerScreen<?> screen) {
        return layout(screen.width, screen.height, liveRows(screen), pageTotal(screen), enderRows(screen));
    }

    /** The ender chest card's rows: the live ones while it's open, else its saved ones. */
    private static int enderRows(AbstractContainerScreen<?> screen) {
        if (StoragePreview.currentPage(screen) == 0) return liveRows(screen);
        PageSnapshot snap = StoragePreview.snapshots().get(0);
        return snap == null ? 3 : Math.clamp(snap.rows() - 1, 1, 6);
    }

    static int playerCell(int inventoryIndex) {
        if (inventoryIndex >= 9 && inventoryIndex < 36) return inventoryIndex - 9;
        return inventoryIndex >= 0 && inventoryIndex < 9 ? 27 + inventoryIndex : -1;
    }

    static int pageCell(int containerOrdinal, int size) {
        return containerOrdinal >= 9 && containerOrdinal < size ? containerOrdinal - 9 : -1;
    }

    /** The first card once a window of {@code room} cards is kept inside {@code total} pages. */
    static int clamp(int first, int total, int room) {
        return Math.max(0, Math.min(first, Math.max(0, total - room)));
    }

    /**
     * The first card with {@code page} showing. A page already in view moves nothing, or
     * opening one would slide the whole grid under the cursor that just clicked it.
     */
    static int reveal(int first, int page, int room) {
        return page >= first && page < first + room ? first : page / room * room;
    }

    public static boolean active(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> container && StoragePreview.overviewEnabled()
                && !StorageOverview.vanillaView() && (StoragePreview.currentPage(container) >= 0 || StoragePreview.isRoot(container))
                && layout(screen.width, screen.height, liveRows(container), 1, 3) != null;
    }

    static void init(AbstractContainerScreen<?> screen) {
        if (!active(screen)) return;
        Minecraft mc = Minecraft.getInstance();
        // Placed by drawChrome, because the panel it sits on follows the number of pages.
        search = new EditBox(mc.font, 0, 0, 158, 13, Component.literal("Search storage"));
        search.setBordered(false);
        search.setMaxLength(48);
        search.setTextColor(Theme.text());
        search.setHint(Component.literal("Search items..."));
        search.setValue(StorageSearch.query());
        search.setResponder(StorageSearch::setQuery);
        StorageSearch.suspend();
    }

    /** Counted once per screen, because a menu's slots never change and active() asks per slot. */
    private static int pageSlots(AbstractContainerScreen<?> screen) {
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        if (screen != counted) {
            counted = screen;
            countedSlots = 0;
            for (Slot slot : screen.getMenu().slots) if (slot.container != player.getInventory()) countedSlots++;
        }
        return countedSlots;
    }
    private static AbstractContainerScreen<?> counted;
    private static int countedSlots;

    private static int liveRows(AbstractContainerScreen<?> screen) {
        return Math.max(1, (pageSlots(screen) - 9 + 8) / 9);
    }

    /** Whether this view has taken the screen over. active() is for deciding that, this is for per-slot checks. */
    public static boolean owns(AbstractContainerScreen<?> screen) { return owner == screen; }

    /** Only positions change. Menu ids, Slot objects and all server transaction indices stay native. */
    public static void prepare(AbstractContainerScreen<?> screen) {
        if (!active(screen)) { restore(screen); return; }
        Layout l = layout(screen);
        boolean arrived = owner != screen;
        if (arrived) {
            if (owner != null) restore(owner);
            owner = screen;
            oldLeft = screen.leftPos; oldTop = screen.topPos;
            oldWidth = screen.imageWidth; oldHeight = screen.imageHeight;
            for (Slot slot : screen.getMenu().slots) originals.put(slot, new Point(slot.x, slot.y));
            screen.hoveredSlot = null;
        }
        // Arriving on a page that's out of view scrolls it into view (not every frame, or you could never scroll away).
        if (arrived) {
            int shown = openPage(screen);
            if (shown >= 0) {
                int y = l.rowY(l.row(shown)), h = l.height(shown);
                if (y < scrollTarget) scrollTarget = y;
                else if (y + h > scrollTarget + l.viewHeight()) scrollTarget = y + h - l.viewHeight();
                scrollTarget = Math.clamp(scrollTarget, 0, l.maxScroll());
                // Just swapped from another page: glide there. A jump looks like the game skipping.
                if (System.currentTimeMillis() - shownAt > 1_500) scrollShown = scrollTarget;
                l = layout(screen);
            }
        }
        int card = StoragePreview.currentPage(screen);
        clipped.clear();
        viewTop = l.top();
        viewBottom = l.viewBottom();
        screen.leftPos = 0; screen.topPos = 0;
        // The overview background is inside the menu. Clicking a cached page or gap
        // must never be interpreted as vanilla's drop-carried-stack outside click.
        screen.imageWidth = screen.width; screen.imageHeight = screen.height;
        var playerInventory = Minecraft.getInstance().player.getInventory();
        int size = pageSlots(screen), ordinal = 0;
        for (Slot slot : screen.getMenu().slots) {
            slot.x = -10_000; slot.y = -10_000;
            if (slot.container == playerInventory) {
                int index = playerCell(slot.getContainerSlot());
                if (index >= 0) {
                    slot.x = l.inventoryX() + INSET + 1 + index % 9 * l.cell();
                    int row = index / 9;
                    slot.y = l.inventoryY() + GRID + 1 + row * l.cell() + (row == 3 ? 4 : 0);
                }
                continue;
            }
            int cell = pageCell(ordinal++, size);
            if (cell < 0 || card < 0) continue;
            int x = l.x(card) + INSET + 1 + cell % 9 * l.cell();
            int y = l.y(card) + GRID + 1 + cell / 9 * l.cell();
            if (y >= l.top() && y + 16 <= l.viewBottom()) {
                slot.x = x;
                slot.y = y;
            } else if (y + 16 > l.top() && y < l.viewBottom()) {
                // Half out of the window: drawn cut off by hand, and not clickable until it's in.
                clipped.add(new Clipped(slot, x, y));
            }
        }
        StorageSearch.suspend();
    }

    private record Clipped(Slot slot, int x, int y) {}
    private static final java.util.List<Clipped> clipped = new java.util.ArrayList<>();
    private static int viewTop, viewBottom = Integer.MAX_VALUE;

    public static void restore(AbstractContainerScreen<?> screen) {
        if (owner != screen) return;
        originals.forEach((slot, p) -> { slot.x = p.x(); slot.y = p.y(); });
        originals.clear();
        screen.leftPos = oldLeft; screen.topPos = oldTop;
        screen.imageWidth = oldWidth; screen.imageHeight = oldHeight;
        screen.hoveredSlot = null;
        owner = null;
    }

    /** Compact 16px cells cannot use vanilla's overlapping 18px padded hit areas. */
    public static boolean slotHovered(Slot slot, double x, double y) {
        if (owner != null && slot.container != Minecraft.getInstance().player.getInventory() && (y < viewTop || y >= viewBottom)) return false;
        return slot.x >= 0 && slot.y >= 0 && within(x, y, slot.x, slot.y, 16, 16);
    }

    /**
     * How many pages there are, ender chest included. Pages run in order with no gaps from
     * the ender chest as page 0, so a page's number is its place and the open one keeps
     * its spot among the rest. It used to be pulled out to the top left, which moved every
     * page behind it each time another was opened.
     */
    private static int pageTotal(AbstractContainerScreen<?> screen) {
        int count = StoragePreview.currentPageCount(screen);
        // The menu lists pages nothing has been saved from yet, for a new player above all.
        if (StoragePreview.isRoot(screen)) count = StorageOverview.pages(screen).getLast();
        for (PageSnapshot snapshot : StoragePreview.snapshots().values())
            count = Math.max(count, Math.max(snapshot.page(), snapshot.pageCount()));
        return Math.max(Math.min(54, count), StoragePreview.currentPage(screen)) + 1;
    }

    /**
     * The page to highlight. The Storage menu has none of its own, only the one a click is on
     * its way to: reaching any page goes through that menu, /storage and then a click, and it
     * used to show as itself for half a second on every change. Now the view just stays, and
     * the page's saved items stand in until the real slots land in the same place.
     */
    private static int openPage(AbstractContainerScreen<?> screen) {
        int page = StoragePreview.currentPage(screen);
        return page >= 0 ? page : StorageOverview.transitPage();
    }

    /** The open page, or -1 while it is scrolled out of view. */
    private static int liveCard(AbstractContainerScreen<?> screen, Layout l) {
        int page = StoragePreview.currentPage(screen);
        return page >= 0 && l.visible(page) ? page : -1;
    }

    /** Time spent building the storage view and its theme effects (read by the frame rate test). */
    public static long statBuildNs, statFxNs, statFrames;

    private static long shownAt;

    public static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my, float delta) {
        shownAt = System.currentTimeMillis();
        long t0 = System.nanoTime();
        renderView(screen, g, mx, my, delta);
        statBuildNs += System.nanoTime() - t0;
        statFrames++;
    }

    private static void renderView(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my, float delta) {
        Layout before = layout(screen);
        if (before != null) ease(before);
        prepare(screen);
        int liveRows = liveRows(screen);
        Layout l = layout(screen);
        var mc = Minecraft.getInstance();
        g.nextStratum();
        int open = openPage(screen);
        drawChrome(screen, g, l, mx, my, delta);
        g.nextStratum();
        drawInventory(g, mc.font, l);
        g.enableScissor(l.panelX(), l.top(), l.right(), l.viewBottom());
        drawPages(screen, g, l, open, liveRows, mx, my);
        if (!clipped.isEmpty()) {
            g.nextStratum();
            for (Clipped c : clipped) if (!c.slot().getItem().isEmpty()) item(g, mc.font, c.slot().getItem(), c.x(), c.y());
        }
        g.disableScissor();
        drawScrollbar(g, l);

        // These native passes preserve quick-craft previews, cursor stacks, tooltips
        // and snapback animations instead of simulating container interactions.
        g.nextStratum();
        screen.extractContents(g, mx, my, delta);
        if (!StorageSearch.query().isBlank()) {
            for (Slot slot : screen.getMenu().slots)
                if (slot.x >= 0 && (StorageSearch.includesInventory() || slot.container != mc.player.getInventory())
                        && StorageSearch.matches(slot.getItem(), StorageSearch.query()))
                    outline(g, slot.x - 1, slot.y - 1, l.cell() + 1, l.cell() + 1, Theme.obs());
        }
        // On the way to a page nothing can be on the cursor: changing pages is refused while
        // carrying, and the Storage menu only ever hands over the glass pane just clicked.
        // The theme's moving bits in front (glitter, petals, sparks...), as on the menu.
        if (decorated()) {
            g.nextStratum();
            long f0 = System.nanoTime();
            fx(g, l, false);
            statFxNs += System.nanoTime() - f0;
        }
        if (!StorageOverview.inTransit()) screen.extractCarriedItem(g, mx, my);
        screen.extractSnapbackItem(g);
        screen.extractTooltip(g, mx, my);
    }

    private static void fx(GuiGraphicsExtractor g, Layout l, boolean back) {
        // ThemeFx draws them at most menu-sized and stretches them, on every screen.
        if (back) dev.zenith.ui.ThemeFx.backdrop(g, l.panelX(), l.panelY(), l.panelWidth(), l.panelHeight(), Theme.theme());
        else dev.zenith.ui.ThemeFx.foreground(g, l.panelX(), l.panelY(), l.panelWidth(), l.panelHeight(), Theme.theme());
    }

    private static boolean decorated() {
        return !Theme.clear() && !Theme.none() && dev.zenith.Config.get().storageDecorations
                && !(dev.zenith.Config.get().storageAkali && Theme.theme() == dev.zenith.Config.MenuTheme.FIRESTARTER);
    }

    /** A thin bar beside the pages showing where you are, when they don't all fit. */
    private static void drawScrollbar(GuiGraphicsExtractor g, Layout l) {
        if (l.maxScroll() <= 0) return;
        int x = l.right() - 6, h = l.viewHeight();
        int bar = Math.max(18, h * h / l.contentHeight());
        int y = l.top() + Math.round((h - bar) * (l.scroll() / (float) l.maxScroll()));
        Draw.roundedRect(g, x, l.top(), 3, h, 1, Draw.alpha(Theme.text(), .08f));
        Draw.roundedRect(g, x, y, 3, bar, 1, Draw.alpha(Theme.accent(), .8f));
    }

    private static void drawChrome(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, Layout l, int mx, int my, float delta) {
        var font = Minecraft.getInstance().font;
        Draw.rect(g, 0, 0, screen.width, screen.height,
                Draw.alpha(Theme.bg(), (float) (StorageOverview.opacity() / 100)));
        // A ring and a fill, as on the mod menu: see-through, a solid border would show through.
        // Surface rather than the menu's ground, which is the colour of the scrim behind it here.
        // The Akali artwork behind the panel, as the menu shows it with the Firestarter theme.
        var cfg = dev.zenith.Config.get();
        dev.zenith.ui.ThemeFx.videoActive = false;
        if (cfg.storageAkali && Theme.theme() == dev.zenith.Config.MenuTheme.FIRESTARTER && !Theme.clear() && !Theme.none())
            dev.zenith.cape.ThemeVideo.akali().draw(g, l.panelX(), l.panelY(), l.panelWidth(), l.panelHeight(), Theme.RADIUS_LG, 0xFF999999);
        // Elysia's clip too, with her decorations still drawn over it.
        if (cfg.storageAkali && cfg.elysiaVideo && Theme.theme() == dev.zenith.Config.MenuTheme.ELYSIA && !Theme.clear() && !Theme.none())
            dev.zenith.ui.ThemeFx.videoActive = dev.zenith.cape.ThemeVideo.elysia(cfg.elysiaVariant).draw(g, l.panelX(), l.panelY(), l.panelWidth(), l.panelHeight(), Theme.RADIUS_LG, 0xFF8C8C8C);
        Draw.roundedRect(g, l.panelX(), l.panelY(), l.panelWidth(), l.panelHeight(), Theme.RADIUS_LG,
                Draw.alpha(Theme.surface(), Theme.clear() ? .12f : dev.zenith.Config.get().storagePanelOpacity / 100f));
        // Clear has no border: only the frames and text, the game showing through all round.
        if (!Theme.clear())
            Draw.roundedRing(g, l.panelX() - 1, l.panelY() - 1, l.panelWidth() + 2, l.panelHeight() + 2, Theme.RADIUS_LG + 1, Theme.line());
        // The theme's own decorations (snow, petals, embers...), moving, as in the menu.
        // The theme's own animated backdrop (rainbow waves, galaxy, ocean...), exactly as the menu draws it.
        if (decorated()) {
            long f0 = System.nanoTime();
            fx(g, l, true);
            statFxNs += System.nanoTime() - f0;
        }
        int textX = l.panelX() + PAD + INSET;
        Draw.text(g, font, "Storage", textX, l.panelY() + 14, Theme.text());
        // The same words with a page open: a click changes the highlight and nothing else, and
        // the longer line it used to swap to was cut off mid-word on smaller windows.
        Draw.text(g, font, "Click a page to open it", textX, l.panelY() + 28, Theme.muted());
        Draw.roundedOutline(g, l.searchX(), l.searchY(), SEARCH_W, SEARCH_H, 4, Theme.line(), Theme.input());
        if (search != null) {
            search.setX(l.searchX() + 5);
            search.setY(l.searchY() + 6);
            search.extractWidgetRenderState(g, mx, my, delta);
        }
        Draw.textRight(g, font, "Vanilla view", l.vanillaRight(), l.vanillaY(),
                within(mx, my, l.vanillaRight() - 84, l.vanillaY() - 4, 84, 16) ? Theme.accent() : Theme.muted());
        // Checks every page again, as when Storage opens with "Check every page" on.
        Draw.textRight(g, font, AutoCheck.running() ? "Checking…" : "Check all pages", l.vanillaRight() - 96, l.vanillaY(),
                within(mx, my, l.vanillaRight() - 96 - 90, l.vanillaY() - 4, 90, 16) ? Theme.accent() : Theme.muted());
    }

    /**
     * Every card, each in a stratum of its own.
     *
     * That one call is most of this view's speed. Each thing drawn is checked for overlap
     * against everything already in its stratum, so one stratum holding the whole wall cost
     * the square of it: 87% of a 28ms frame at 31 fps, measured with eight full cards at his
     * real window. Cards never overlap each other, so nothing is lost by splitting them.
     */
    private static void drawPages(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, Layout l, int open,
                                  int liveRows, int mx, int my) {
        var font = Minecraft.getInstance().font;
        String query = StorageSearch.query();
        boolean searching = !query.isBlank(), carrying = !screen.getMenu().getCarried().isEmpty();
        // A highlighted page in the Storage menu has no slots here yet: its saved items stand in.
        boolean slots = StoragePreview.currentPage(screen) >= 0;
        int total = Math.max(pageTotal(screen), open + 1);
        boolean inView = my >= l.top() && my < l.viewBottom();
        for (int other = 0; other < total; other++) {
            if (!l.visible(other)) continue;
            int index = other;
            String title = other == 0 ? "Ender Chest" : "PV " + other;
            g.nextStratum();
            PageSnapshot snapshot = StoragePreview.snapshots().get(other);
            // Worked out once per search rather than per stack per frame.
            BitSet found = StoragePreview.searchMatches(snapshot, query);
            int matches = found.cardinality();
            boolean highlighted = other == open;
            int colour = highlighted ? Theme.accent() : matches > 0 ? Theme.obs()
                    : inView && within(mx, my, l.x(index), l.y(index), l.cardWidth(), l.height(index)) ? Theme.accent() : Theme.text();
            if (highlighted && slots) {
                drawFrame(g, title, l, index, liveRows, true, colour);
                drawStatus(g, font, l, index, other, matches);
                // The server's "Deposit Matching Items" button, which this view would otherwise hide.
                int[] at = depositSlot(screen) >= 0 ? depositAt(l, index) : null;
                if (at != null) Draw.text(g, font, "Deposit matching", at[0], at[1],
                        within(mx, my, at[0] - 2, at[1] - 3, font.width("Deposit matching") + 4, 14) ? Theme.accent() : Theme.muted());
                continue;
            }
            // By the card's height and not the open page's rows: opening the three-row ender
            // chest was cutting every other page down to three rows.
            int rows = snapshot == null ? (other == 0 ? 3 : 5) : Math.max(1, Math.min(other == 0 ? 6 : Math.max(5, liveRows), snapshot.rows() - 1));
            drawFrame(g, title, l, index, rows, highlighted, colour);
            drawStatus(g, font, l, index, other, matches);
            if (snapshot == null) {
                Draw.text(g, font, "Open once to preview", l.x(index) + 5, l.y(index) + 30, Theme.muted());
                continue;
            }
            for (int cell = 0; cell < rows * 9; cell++) {
                ItemStack stack = snapshot.at(cell + 9);
                if (stack.isEmpty()) continue;
                int x = l.x(index) + INSET + 1 + cell % 9 * l.cell();
                int y = l.y(index) + GRID + 1 + cell / 9 * l.cell();
                // Rows do not overlap either, so the same trick again inside a card.
                if (cell % 9 == 0) g.nextStratum();
                item(g, font, stack, x, y);
                if (found.get(cell + 9)) outline(g, x - 1, y - 1, l.cell(), l.cell(), Theme.obs());
                // Keeps the page's layout while making its hits the first thing the eye finds.
                else if (searching) Draw.rect(g, x, y, 16, 16, Draw.alpha(Theme.bg(), .72f));
                if (!carrying && inView && within(mx, my, x, y, 16, 16)) g.setTooltipForNextFrame(font, stack, mx, my);
            }
        }
    }

    /** The corner of a card: how many a search found on it, or why it will not open. */
    private static void drawStatus(GuiGraphicsExtractor g, Font font, Layout l, int index, int page, int matches) {
        int right = l.x(index) + l.cardWidth() - INSET, y = l.y(index);
        if (matches > 0) {
            String label = matches + " found";
            int width = font.width(label) + 8;
            Draw.roundedRect(g, right - width, y, width, 13, 3, Theme.obs());
            Draw.textRight(g, font, label, right - 4, y + 3, Theme.bg());
            return;
        }
        String access = StorageOverview.accessLabel(page);
        if (!access.isEmpty()) Draw.textRight(g, font, access, right, y + 3, Theme.muted());
    }

    /**
     * One stack not in a live slot: its rarity, its icon and its count.
     *
     * The count is drawn here because vanilla's decoration runs a fresh bidi pass for every
     * number, every frame, and a wall of pages is hundreds of them. It lands on the same
     * pixels. Only a damaged item needs the real thing, for its bar.
     */
    static void item(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y) {
        RarityOutline.behind(g, x, y, stack);
        g.item(stack, x, y);
        RarityOutline.front(g, x, y, stack);
        if (stack.isBarVisible()) g.itemDecorations(font, stack, x, y);
        else if (stack.getCount() > 1) {
            int count = stack.getCount();
            Draw.textRight(g, font, count < COUNTS.length ? COUNTS[count] : Integer.toString(count), x + 17, y + 9, -1);
        }
    }

    private static void drawInventory(GuiGraphicsExtractor g, Font font, Layout l) {
        int x = l.inventoryX() + INSET, y = l.inventoryY();
        Draw.text(g, font, "Your inventory", x, y + 3, Theme.text());
        grid(g, x, y + GRID, 3, l.cell());
        grid(g, x, y + GRID + 3 * l.cell() + 4, 1, l.cell());
    }

    private static void drawFrame(GuiGraphicsExtractor g, String title, Layout l, int index, int rows, boolean live, int colour) {
        int x = l.x(index), y = l.y(index);
        var font = Minecraft.getInstance().font;
        if (live) {
            Draw.rect(g, x - 2, y - 2, l.cardWidth() + 4, l.height(index) + 4, Draw.alpha(Theme.accent(), .07f));
            outline(g, x - 2, y - 2, l.cardWidth() + 4, l.height(index) + 4, Theme.accent());
        }
        Draw.text(g, font, title, x + INSET, y + 3, colour);
        grid(g, x + INSET, y + GRID, rows, l.cell());
    }

    /**
     * Lines across the whole grid, not a box per cell: that was 180 rectangles a card, the
     * largest part of what the frame had to check for overlap. Boxes shared their edges, so
     * inner lines were drawn twice and read brighter than the rim; .31 is that doubled .17.
     */
    private static void grid(GuiGraphicsExtractor g, int x, int y, int rows, int cell) {
        int w = 9 * cell + 1, h = rows * cell + 1;
        outline(g, x, y, w, h, Draw.alpha(Theme.text(), .17f));
        int inner = Draw.alpha(Theme.text(), .31f);
        var lines = new dev.zenith.ui.Quads();
        for (int col = 1; col < 9; col++) lines.add(x + col * cell, y + 1, x + col * cell + 1, y + h - 1, inner);
        for (int row = 1; row < rows; row++) lines.add(x + 1, y + row * cell, x + w - 1, y + row * cell + 1, inner);
        lines.draw(g);
    }

    private static boolean nativeArea(AbstractContainerScreen<?> screen, Layout l, double x, double y) {
        int card = liveCard(screen, l);
        return card >= 0 && y >= l.top() && y < l.viewBottom() && within(x, y, l.x(card) + INSET, l.y(card) + GRID, 9 * l.cell(), liveRows(screen) * l.cell())
                || within(x, y, l.inventoryX() + INSET, l.inventoryY() + GRID, 9 * l.cell(), 4 * l.cell() + 4);
    }

    static boolean click(AbstractContainerScreen<?> screen, double x, double y, int button, boolean shift) {
        prepare(screen);
        Layout l = layout(screen);
        if (nativeArea(screen, l, x, y)) {
            if (search != null) search.setFocused(false);
            return false;
        }
        if (button != 0) return true;
        if (search != null) search.setFocused(within(x, y, l.searchX(), l.searchY(), SEARCH_W, SEARCH_H));
        int deposit = depositSlot(screen);
        int[] at = deposit >= 0 ? depositAt(l, openPage(screen)) : null;
        if (at != null && within(x, y, at[0] - 2, at[1] - 3, Minecraft.getInstance().font.width("Deposit matching") + 4, 14)) {
            var mc = Minecraft.getInstance();
            if (mc.gameMode != null && mc.player != null && canNavigate(screen))
                mc.gameMode.handleContainerInput(screen.getMenu().containerId, deposit, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, mc.player);
            return true;
        }
        if (within(x, y, l.vanillaRight() - 96 - 90, l.vanillaY() - 4, 90, 16)) {
            if (canNavigate(screen)) AutoCheck.start();
            return true;
        }
        if (within(x, y, l.vanillaRight() - 84, l.vanillaY() - 4, 84, 16)) {
            if (canNavigate(screen)) StorageOverview.showVanilla(screen);
            return true;
        }
        if (y < l.top() || y >= l.viewBottom()) return true;
        int open = openPage(screen), total = pageTotal(screen), first = 0;
        for (int i = 0; i < total; i++)
            if (i != open && l.visible(i) && within(x, y, l.x(i), l.y(i), l.cardWidth(), l.height(i))) {
                PageSnapshot snapshot = StoragePreview.snapshots().get(first + i);
                int cell = snapshot == null ? -1 : cellAt(l, i, Math.min(i == 0 ? 6 : Math.max(5, liveRows(screen)), snapshot.rows() - 1), x, y);
                boolean free = screen.getMenu().getCarried().isEmpty();
                // The click was on a stack, not on a page: it should land there, as if the page had
                // been open already. Fear clicked items on closed pages and had to click them twice.
                StorageOverview.clickOnArrival(first + i, cell + 9, cell < 0 || !free ? ItemStack.EMPTY : snapshot.at(cell + 9), shift);
                navigate(screen, first + i);
                return true;
            }
        return true;
    }

    /** The cell of card {@code index} under the mouse, or -1 off its grid. */
    static int cellAt(Layout l, int index, int rows, double x, double y) {
        int col = (int) Math.floor((x - (l.x(index) + INSET + 1)) / l.cell());
        int row = (int) Math.floor((y - (l.y(index) + GRID + 1)) / l.cell());
        return col >= 0 && col < 9 && row >= 0 && row < rows ? row * 9 + col : -1;
    }

    /** Where "Deposit matching" sits: beside the open page's title, or null while it's scrolled out of the window. */
    private static int[] depositAt(Layout l, int page) {
        var font = Minecraft.getInstance().font;
        int y = l.y(page) + 3;
        if (y < l.top() || y + 9 > l.viewBottom()) return null;
        String title = page == 0 ? "Ender Chest" : "PV " + page;
        return new int[]{l.x(page) + INSET + font.width(title) + 8, y};
    }

    private static int depositSlot(AbstractContainerScreen<?> screen) {
        for (Slot slot : screen.getMenu().slots)
            if (dev.zenith.core.Items.name(slot.getItem()).strip().equals("Deposit Matching Items")) return slot.index;
        return -1;
    }

    private static boolean canNavigate(AbstractContainerScreen<?> screen) {
        if (screen.getMenu().getCarried().isEmpty()) return true;
        Toast.warn("Storage", "Place the cursor stack before changing pages");
        return false;
    }

    private static void navigate(AbstractContainerScreen<?> screen, int page) {
        if (!canNavigate(screen)) return;
        if (page == 0) {
            var connection = Minecraft.getInstance().getConnection();
            if (connection != null) connection.sendCommand("ec");
        } else StorageOverview.openPage(screen, page);
    }

    static void move(AbstractContainerScreen<?> screen, int direction) {
        if (!canNavigate(screen)) return;
        Layout l = layout(screen);
        int total = pageTotal(screen);
        if (false) {
            int next = StoragePreview.currentPage(screen) + direction;
            if (next >= 0 && next < total) navigate(screen, next);
        } else {
            scrollTarget = Math.clamp(scrollTarget + direction * (l.viewHeight() - 20), 0, l.maxScroll());
        }
    }

    static boolean key(AbstractContainerScreen<?> screen, KeyEvent event) {
        if (search != null && search.isFocused() && event.key() != GLFW.GLFW_KEY_ESCAPE) {
            search.keyPressed(event); return true;
        }
        if (event.key() == GLFW.GLFW_KEY_PAGE_DOWN) { move(screen, 1); return true; }
        if (event.key() == GLFW.GLFW_KEY_PAGE_UP) { move(screen, -1); return true; }
        return false;
    }

    static boolean character(CharacterEvent event) {
        if (search == null || !search.isFocused()) return false;
        search.charTyped(event); return true;
    }

    private static boolean within(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    private static void outline(GuiGraphicsExtractor g, int x, int y, int width, int height, int colour) {
        Draw.rect(g, x, y, width, 1, colour);
        Draw.rect(g, x, y + height - 1, width, 1, colour);
        Draw.rect(g, x, y, 1, height, colour);
        Draw.rect(g, x + width - 1, y, 1, height, colour);
    }
}
