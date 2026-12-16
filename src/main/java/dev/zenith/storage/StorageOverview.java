package dev.zenith.storage;

import dev.zenith.Config;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * What the server's Storage menu offers, and how to get from one page to another.
 *
 * Drawing is all in {@link LiveStorageView}: the Storage menu is that same view with no page
 * open. It used to be a screen of its own, built to look alike, which gave every page to the
 * grid and then lost one to the inventory the moment a page opened, so clicking moved things.
 */
public final class StorageOverview {

    private StorageOverview() {
    }

    private static Screen rootScreen;
    private static boolean vanilla;
    private static AbstractContainerScreen<?> pagesScreen;
    private static List<Integer> pageCache = List.of();
    private static Map<Integer, MenuPage> menuPages = Map.of();
    private static PageRequest pendingPage;
    /** A click on a stack in a page that was not open, waiting for that page. */
    private static SlotClick pendingClick;
    private record SlotClick(int page, int slot, ItemStack expected, boolean shift, long until) {}
    /** Where a click is headed while the Storage menu is in between, and how long to believe it. */
    private static int transitPage = -1;
    private static long transitUntil;



    public static boolean active(Screen screen) {
        return LiveStorageView.active(screen);
    }

    static boolean vanillaView() { return vanilla; }
    static boolean inTransit() { return transitPage >= 0 && System.currentTimeMillis() < transitUntil; }
    /** The page on its way, or -1. */
    static int transitPage() { return inTransit() ? transitPage : -1; }
    static double opacity() { return dev.zenith.Config.get().storageOpacity; }
    static void showVanilla(AbstractContainerScreen<?> screen) {
        vanilla = true;
        pendingPage = null;
        transitPage = -1;
        LiveStorageView.restore(screen);
        StorageSearch.resume();
    }

    static boolean backButton(AbstractContainerScreen<?> screen, double mx, double my) {
        return StoragePreview.overviewEnabled() && isPage(screen)
                && within(mx, my, screen.width - 91, 8, 79, 18);
    }

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(StorageOverview::tickPageRequest);
        ClientTickEvents.END_CLIENT_TICK.register(StorageOverview::tickLanding);
        net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.COMMAND.register(command -> {
            if (command.matches("(?i)(ec|enderchest|echest)\\b.*")) chestFromMenu = false;
            if (PAGE_COMMAND.matcher(command.trim()).matches()) typedPageAt = System.currentTimeMillis();
        });
        ClientTickEvents.END_CLIENT_TICK.register(StorageOverview::tickSlotClick);
        ScreenEvents.BEFORE_INIT.register((client, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?> container) LiveStorageView.restore(container);
        });
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container)) return;
            boolean root = isRoot(container);
            if (!root && !isPage(container)) return;

            if (root) {
                pagesScreen = null;
                rootScreen = screen;
                vanilla = false;
                StorageSearch.suspend();
                // Server menu updates arrive on ticks. Page discovery parses every
                // slot name and sorts it; rendering and hit testing share that work.
                ScreenEvents.afterTick(screen).register(s -> pagesScreen = null);
            }
            LiveStorageView.init(container);

            ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
                if (LiveStorageView.active(s)) return;
                if (isRoot(container)) drawRoot(container, g);
                else drawBack(container, g, mx, my);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, click) ->
                    !click(container, click.x(), click.y(), click.button(), click.hasShiftDown()));
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, hx, vy) ->
                    !scroll(container, vy));
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) ->
                    !LiveStorageView.active(s) || !LiveStorageView.key(container, event));
            ScreenKeyboardEvents.allowCharType(screen).register((s, event) ->
                    !LiveStorageView.active(s) || !LiveStorageView.character(event));
            ScreenEvents.remove(screen).register(s -> {
                LiveStorageView.restore(container);
                if (rootScreen == s) {
                    rootScreen = null;
                    transitPage = -1;
                    pagesScreen = null;
                    pageCache = List.of();
                    menuPages = Map.of();
                }
            });
        });
    }

    private static boolean isRoot(AbstractContainerScreen<?> screen) {
        return StoragePreview.isRoot(screen);
    }

    /** A storage page, or the ender chest - both get the way back to the overview. */
    private static boolean isPage(AbstractContainerScreen<?> screen) {
        return (StoragePreview.isStorageWindow(screen) && !isRoot(screen)) || StoragePreview.isEnderChest(screen);
    }

    /** Every page, the ender chest first: it is the one storage everybody has. */
    static List<Integer> pages(AbstractContainerScreen<?> screen) {
        if (pagesScreen == screen) return pageCache;
        Set<Integer> found = new TreeSet<>();
        found.add(StoragePreview.ENDER_CHEST);
        Container playerInv = Minecraft.getInstance().player == null
                ? null : Minecraft.getInstance().player.getInventory();
        Map<Integer, MenuPage> targets = new HashMap<>();
        for (int i = 0; i < screen.getMenu().slots.size(); i++) {
            Slot slot = screen.getMenu().slots.get(i);
            if (slot.container == playerInv) continue;
            MenuPage page = menuPage(slot.getItem(), i);
            if (page == null) continue;
            found.add(page.page());
            mergePage(targets, page);
        }
        int count = 0;
        for (PageSnapshot snap : StoragePreview.snapshots().values()) {
            count = Math.max(count, Math.max(snap.page(), snap.pageCount()));
        }
        count = Math.min(count, 54);
        for (int p = 1; p <= count; p++) found.add(p);
        // The pages this profile can open, as the Storage menu last listed them: pages remembered from another
        // profile (more storage upgrades there) and locked ones aren't shown.
        if (!targets.isEmpty()) {
            Set<Integer> open = new TreeSet<>();
            for (MenuPage p : targets.values()) if (p.access() != PageAccess.LOCKED) open.add(p.page());
            knownPages = open;
        }
        if (knownPages != null) found.removeIf(p -> p != StoragePreview.ENDER_CHEST && !knownPages.contains(p));
        pagesScreen = screen;
        menuPages = Map.copyOf(targets);
        return pageCache = List.copyOf(found);
    }

    /**
     * What a card should say about a page it cannot open, or nothing.
     *
     * Nothing until the menu lists some pages, because no pages listed means its items are
     * still on the way, not that none are open. That gap marked every card Unavailable for a
     * moment each time Storage opened. Nothing while a page is on its way either: the menu
     * is only being passed through, and what it has loaded so far is nobody's business.
     */
    static String accessLabel(int page) {
        if (page == StoragePreview.ENDER_CHEST || menuPages.isEmpty() || inTransit()) return "";
        MenuPage target = menuPages.get(page);
        if (target == null || target.access() == PageAccess.UNKNOWN) return "Unavailable";
        return target.access() == PageAccess.LOCKED ? "Locked" : "";
    }

    /** The pages this profile has, from the Storage menu's last listing; null until it's been seen. */
    private static Set<Integer> knownPages;

    /** A new profile (or server): forget which pages there are until Storage lists them again. */
    public static void forgetPages() {
        knownPages = null;
        pagesScreen = null;
    }

    /** The pages the Storage menu lets you open, in order (empty until its items have arrived). */
    static List<Integer> openablePages() {
        List<Integer> out = new java.util.ArrayList<>();
        for (MenuPage p : menuPages.values()) if (p.access() == PageAccess.OPEN) out.add(p.page());
        out.sort(null);
        return out;
    }

    static boolean pageRequested() { return pendingPage != null; }

    /** When you were last in a storage window, and the one you landed in that's waiting to be backed out of. */
    private static long storageAt, typedPageAt;
    private static Screen seen, bounce;
    /** Commands that ask for one page by name: those are left where they take you. */
    private static final Pattern PAGE_COMMAND = Pattern.compile("(?i)^(pv|storage|backpack|bp) +\\d+.*|^(ec|enderchest|echest)\\b.*");

    /**
     * DragSim ignores a click made too soon after a window opens ("Next page" arrows are exempt), "Go Back"
     * most of all, whether or not it remembers menu pages.
     */
    static long clickAfter() {
        return 1_000;
    }

    private static void remembersPages(boolean on) {
        if (Config.get().storageRemembersPages == on) return;
        Config.get().storageRemembersPages = on;
        Config.save();
    }

    /** DragSim's own settings menu says whether it's on. */
    private static void readRememberSetting(AbstractContainerScreen<?> screen) {
        if (screen == null || !StoragePreview.plainText(screen.getTitle()).trim().equals("Settings")) return;
        for (Slot slot : screen.getMenu().slots) {
            ItemStack stack = slot.getItem();
            if (stack.isEmpty() || !StoragePreview.plainText(stack.getHoverName()).trim().equals("Remember Menu Pages")) continue;
            var lore = stack.get(DataComponents.LORE);
            if (lore == null) return;
            for (Component line : lore.lines()) {
                String text = StoragePreview.plainText(line).trim();
                if (text.equals("Status: ON")) remembersPages(true);
                else if (text.equals("Status: OFF")) remembersPages(false);
            }
            return;
        }
    }
    private static Object aged, pendingBack;
    private static long agedAt;

    /** Whether the ender chest was last opened by its button in the Storage menu, not by command. */
    private static boolean chestFromMenu;

    /** Clicks the Storage menu's Ender Chest button; false when it has none. */
    static boolean clickEnderChest(AbstractContainerScreen<?> root) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null) return false;
        for (int i = 0; i < root.getMenu().slots.size(); i++) {
            Slot slot = root.getMenu().slots.get(i);
            if (slot.container == mc.player.getInventory() || slot.getItem().isEmpty()) continue;
            if (!StoragePreview.plainText(slot.getItem().getHoverName()).toLowerCase(Locale.ROOT).contains("ender chest")) continue;
            chestFromMenu = true;
            mc.gameMode.handleContainerInput(root.getMenu().containerId, i, 0, ContainerInput.PICKUP, mc.player);
            root.getMenu().setCarried(ItemStack.EMPTY);
            return true;
        }
        return false;
    }

    /** An ender chest opened by command: with pages remembered, its "Go Back" closes the menu. */
    static boolean leaveByCommand(AbstractContainerScreen<?> screen) {
        return Config.get().storageRemembersPages && !chestFromMenu && StoragePreview.isEnderChest(screen);
    }

    /** How long this window has been open. */
    static long openFor(Object screen) {
        long now = System.currentTimeMillis();
        if (screen != aged) {
            aged = screen;
            agedAt = now;
        }
        return now - agedAt;
    }

    /**
     * Presses the page's own "Go Back" arrow, which leads to the list of every page, waiting first when the window
     * has only just opened; false without one.
     */
    static boolean goBack(AbstractContainerScreen<?> screen) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gameMode == null || mc.screen != screen || !screen.getMenu().getCarried().isEmpty()) return false;
        for (int i = 0; i < screen.getMenu().slots.size(); i++) {
            Slot slot = screen.getMenu().slots.get(i);
            if (slot.container == mc.player.getInventory() || slot.getItem().isEmpty()) continue;
            if (!StoragePreview.plainText(slot.getItem().getHoverName()).trim().equalsIgnoreCase("Go Back")) continue;
            if (openFor(screen) < clickAfter()) {
                pendingBack = screen;
                return true;
            }
            pendingBack = null;
            mc.gameMode.handleContainerInput(screen.getMenu().containerId, i, 0, ContainerInput.PICKUP, mc.player);
            screen.getMenu().setCarried(ItemStack.EMPTY);
            return true;
        }
        return false;
    }

    /**
     * The server now opens storage on whichever page you last looked at. When that's what opening storage did (you
     * didn't ask for a page), go back to the list of all of them.
     */
    private static void tickLanding(Minecraft mc) {
        AbstractContainerScreen<?> screen = mc.screen instanceof AbstractContainerScreen<?> c ? c : null;
        long now = System.currentTimeMillis();
        openFor(screen);
        readRememberSetting(screen);
        // A "Go Back" that was waiting its turn; dropped if you've moved on.
        if (pendingBack != null) {
            if (pendingBack != screen) pendingBack = null;
            else if (openFor(screen) >= clickAfter()) goBack(screen);
        }
        boolean storage = screen != null && (StoragePreview.isStorageWindow(screen) || StoragePreview.isEnderChest(screen));
        if (screen != seen) {
            seen = screen;
            boolean landed = storage && StoragePreview.isStorageWindow(screen) && !isRoot(screen) && now - storageAt > 1_000
                    && now - typedPageAt > 3_000 && pendingPage == null && !inTransit() && !AutoCheck.running();
            // Put on a page you didn't ask for: the setting is on, whatever was last seen.
            if (landed) remembersPages(true);
            bounce = landed && StoragePreview.overviewEnabled() ? screen : null;
        }
        if (storage) storageAt = now;
        // The window opens before its items arrive: try until the arrow is there.
        if (bounce != null && bounce == screen && goBack(screen)) bounce = null;
    }

    enum PageAccess { OPEN, LOCKED, UNKNOWN }
    record MenuPage(int page, int menuSlot, PageAccess access) { }
    private static final Pattern BLOCKED_PAGE = Pattern.compile(
            "\\b(?:lock|locked|unlock|buy|purchase|cost|price|requires?)\\b|community shop");
    private static final Pattern VIEW_PAGE = Pattern.compile("^click to (?:view|open)\\b.*$");

    /** Only the live menu can grant access; a remembered page is never permission. */
    static MenuPage menuPage(String name, String itemId, List<String> lore, int menuSlot) {
        int page = StoragePreview.pageNumber(name);
        if (page <= 0 || page > 54 || menuSlot < 0) return null;
        String id = itemId == null ? "" : itemId.toLowerCase(Locale.ROOT);
        boolean locked = id.equals("minecraft:red_stained_glass_pane") || id.equals("minecraft:barrier");
        boolean view = false;
        for (String line : lore) {
            String plain = StoragePreview.plainText(line).toLowerCase(Locale.ROOT);
            if (BLOCKED_PAGE.matcher(plain).find()) locked = true;
            if (VIEW_PAGE.matcher(plain).matches()) view = true;
        }
        return new MenuPage(page, menuSlot, locked ? PageAccess.LOCKED : view ? PageAccess.OPEN : PageAccess.UNKNOWN);
    }

    private static MenuPage menuPage(ItemStack stack, int menuSlot) {
        if (stack.isEmpty()) return null;
        String name = StoragePreview.plainText(stack.getHoverName());
        // The root also contains a community-shop purchase button named Locked Page.
        // Never derive its page from the slot's position or from an old snapshot.
        if (StoragePreview.pageNumber(name) <= 0) return null;
        var lore = stack.get(DataComponents.LORE);
        List<String> lines = lore == null ? List.of() : lore.lines().stream().map(Component::getString).toList();
        return menuPage(name, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), lines, menuSlot);
    }

    private static void mergePage(Map<Integer, MenuPage> pages, MenuPage page) {
        MenuPage old = pages.putIfAbsent(page.page(), page);
        if (old != null) pages.put(page.page(), new MenuPage(page.page(), -1, PageAccess.UNKNOWN));
    }

    /** Re-read before clicking; metadata used to draw the card may be one tick old. */
    private static MenuPage livePage(AbstractContainerScreen<?> screen, int page) {
        Container playerInv = Minecraft.getInstance().player == null
                ? null : Minecraft.getInstance().player.getInventory();
        MenuPage found = null;
        for (int i = 0; i < screen.getMenu().slots.size(); i++) {
            Slot slot = screen.getMenu().slots.get(i);
            if (slot.container == playerInv) continue;
            MenuPage candidate = menuPage(slot.getItem(), i);
            if (candidate == null || candidate.page() != page) continue;
            if (found != null) return new MenuPage(page, -1, PageAccess.UNKNOWN);
            found = candidate;
        }
        return found;
    }

    enum OpenAction { WAIT, CLICK, LOCKED, CANCEL, EXPIRED }

    /** One user request, bound to its source screen/world and the arriving root menu. */
    static final class PageRequest {
        final int page;
        private final Object world, source;
        private final long started;
        private Object root;
        /** A page the server put us on instead of the list, already told to go back. */
        private Object backed;

        PageRequest(int page, Object world, Object source, long started) {
            this.page = page; this.world = world; this.source = source; this.started = started;
        }

        OpenAction advance(Object world, Object screen, boolean isRoot, MenuPage target, long now) {
            if (world == null || world != this.world) return OpenAction.CANCEL;
            if (now < started || now - started >= 5000) return OpenAction.EXPIRED;
            // The server may close the old window a moment before it opens Storage.
            if (screen == null) return root == null ? OpenAction.WAIT : OpenAction.CANCEL;
            if (!isRoot) return root == null && screen == source ? OpenAction.WAIT : OpenAction.CANCEL;
            if (root != null && root != screen) return OpenAction.CANCEL;
            root = screen;
            if (target == null || target.page() != page || target.menuSlot() < 0) return OpenAction.WAIT;
            if (target.access() == PageAccess.LOCKED) return OpenAction.LOCKED;
            return target.access() == PageAccess.OPEN ? OpenAction.CLICK : OpenAction.WAIT;
        }
    }

    static void openPage(AbstractContainerScreen<?> source, int page) {
        openPage(source, page, false);
    }

    /** By command: skip the open page's "Go Back" arrow, after it didn't get there. */
    static void openPage(AbstractContainerScreen<?> source, int page, boolean byCommand) {
        Minecraft mc = Minecraft.getInstance();
        if (page <= 0 || page > 54 || mc.screen != source || mc.player == null || mc.level == null
                || mc.getConnection() == null || mc.gameMode == null) return;
        boolean root = isRoot(source);
        // Said now: waiting on a page a loaded menu does not have would freeze the view for five seconds.
        // (Not while checking every page: the menu may still be filling in, and the request waits for it.)
        if (root && !menuPages.isEmpty() && !menuPages.containsKey(page) && !AutoCheck.running()) {
            Toast.warn("Storage", "Page " + page + " is not available in the Storage menu");
            return;
        }
        long now = System.currentTimeMillis();
        pendingPage = new PageRequest(page, mc.level, source, now);
        transitPage = page;
        transitUntil = now + 5_000;
        if (root) tickPageRequest(mc);
        // You picked a page: ask for it by name, which needs no "Go Back" arrow and none of its wait.
        else if (!AutoCheck.running()) mc.getConnection().sendCommand("storage " + page);
        else if (byCommand || leaveByCommand(source) || !goBack(source)) mc.getConnection().sendCommand("storage");
    }

    private static void tickPageRequest(Minecraft mc) {
        PageRequest request = pendingPage;
        if (request == null) return;
        if (mc.player == null || mc.gameMode == null) { pendingPage = null; return; }
        AbstractContainerScreen<?> screen = mc.screen instanceof AbstractContainerScreen<?> container ? container : null;
        boolean root = screen != null && isRoot(screen);
        // Asking for the list can land on a page instead: that's the one wanted, or one to go back from.
        if (screen != null && !root && screen != request.source && StoragePreview.isStorageWindow(screen)
                && mc.level == request.world && System.currentTimeMillis() - request.started < 5000) {
            if (StoragePreview.currentPage(screen) == request.page) {
                pendingPage = null;
                transitPage = -1;
            } else if (request.backed != screen && goBack(screen)) request.backed = screen;
            return;
        }
        // Checking every page: the list has only just come back, so its page button waits too.
        if (root && AutoCheck.running() && openFor(screen) < clickAfter()) return;
        MenuPage target = root ? livePage(screen, request.page) : null;
        OpenAction action = request.advance(mc.level, mc.screen, root, target, System.currentTimeMillis());
        if (action == OpenAction.WAIT) return;
        // Consume before sending the click: local prediction can replace the screen.
        pendingPage = null;
        // Only a sent click has anywhere left to go, and not forever if the server ignores it.
        if (action == OpenAction.CLICK) transitUntil = System.currentTimeMillis() + 2_000;
        else transitPage = -1;
        if (action == OpenAction.CLICK && mc.player != null && mc.gameMode != null) {
            mc.gameMode.handleContainerInput(screen.getMenu().containerId, target.menuSlot(), 0,
                    ContainerInput.PICKUP, mc.player);
            // The game guesses the click picked the button up, and on a real server the answer
            // is half a second away: Fear's clip shows the page's glass pane riding the cursor
            // from 3.27 s until the page arrived. The click has gone, so drop the guess.
            screen.getMenu().setCarried(ItemStack.EMPTY);
        } else if (action == OpenAction.LOCKED) {
            Toast.warn("Storage", "Page " + request.page + " is locked");
        } else if (action == OpenAction.EXPIRED) {
            Toast.warn("Storage", "Page " + request.page + " is not available in the Storage menu");
        }
    }

    /** Remembers the stack a click landed on, or forgets the last one when given nothing. */
    static void clickOnArrival(int page, int slot, ItemStack expected, boolean shift) {
        pendingClick = expected.isEmpty() ? null
                : new SlotClick(page, slot, expected.copy(), shift, System.currentTimeMillis() + 7_000);
    }

    private static void tickSlotClick(Minecraft mc) {
        SlotClick click = pendingClick;
        if (click == null) return;
        if (mc.player == null || mc.gameMode == null || System.currentTimeMillis() > click.until) { pendingClick = null; return; }
        if (!(mc.screen instanceof AbstractContainerScreen<?> screen) || StoragePreview.currentPage(screen) != click.page) return;
        var menu = screen.getMenu();
        if (click.slot >= menu.slots.size()) { pendingClick = null; return; }
        ItemStack live = menu.slots.get(click.slot).getItem();
        // The window opens before its contents arrive, and an empty slot may only mean that yet.
        if (live.isEmpty()) return;
        pendingClick = null;
        // Saved pages can be out of date, and a click meant for one thing must not move another.
        if (!ItemStack.isSameItem(live, click.expected) || !menu.getCarried().isEmpty()) return;
        mc.gameMode.handleContainerInput(menu.containerId, click.slot, 0,
                click.shift ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP, mc.player);
    }

    /** The server's own Storage menu, after Vanilla view: the way back to ours. */
    private static void drawRoot(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        if (!StoragePreview.overviewEnabled()) return;
        g.nextStratum();
        button(g, screen.width - 91, 8, 79, 18, "Overview", false);
    }

    private static void drawBack(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
        if (!StoragePreview.overviewEnabled()) return;
        g.nextStratum();
        boolean hovered = backButton(screen, mx, my);
        button(g, screen.width - 91, 8, 79, 18, "All pages", hovered);
    }

    private static void button(GuiGraphicsExtractor g, int x, int y, int w, int h,
                               String label, boolean hovered) {
        if (hovered) Draw.rect(g, x, y, w, h, Draw.alpha(Theme.hover(), .7f));
        Draw.textCentered(g, Minecraft.getInstance().font, label, x + w / 2,
                y + (h - 8) / 2, hovered ? Theme.accent() : Theme.text());
    }

    private static boolean click(AbstractContainerScreen<?> screen, double mx, double my, int button, boolean shift) {
        if (!StoragePreview.overviewEnabled()) return false;
        // Only passing through: a click here would land on a menu about to be replaced.
        if (inTransit() && isRoot(screen)) return true;
        if (LiveStorageView.active(screen)) return LiveStorageView.click(screen, mx, my, button, shift);
        Minecraft mc = Minecraft.getInstance();
        if (backButton(screen, mx, my) && button == 0) {
            pendingPage = null;
            if (!goBack(screen) && mc.getConnection() != null) mc.getConnection().sendCommand("storage");
            return true;
        }
        if (!isRoot(screen)) return false;
        if (button == 0 && within(mx, my, screen.width - 91, 8, 79, 18)) {
            vanilla = false;
            StorageSearch.suspend();
            return true;
        }
        return false;
    }

    private static boolean scroll(AbstractContainerScreen<?> screen, double dy) {
        if (!LiveStorageView.active(screen)) return false;
        if (dy != 0) LiveStorageView.scroll(screen, dy);
        return true;
    }

    private static boolean within(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
