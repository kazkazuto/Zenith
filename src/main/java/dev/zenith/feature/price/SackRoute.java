package dev.zenith.feature.price;

import dev.zenith.Config;
import dev.zenith.profile.ItemData;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.Toasts;
import java.util.*;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;

/** Learn actual page contents. Never issue a click on a stored item or player inventory. */
final class SackRoute {
    static final String ROOT = "Sack of Sacks";
    private static final Pattern PAGE = Pattern.compile("(?i)\\s*(?:[-·|] *)?[(\\[]?(?:page *)?\\d+\\s*/\\s*\\d+[)\\]]?$");
    static String title(String raw) {
        String name = PAGE.matcher(raw.strip()).replaceFirst("").strip();
        return name.equals(ROOT) || name.matches("[\\w' -]+ Sack") ? name : null;
    }
    private final Map<String,String> preview = new HashMap<>();
    private final Set<String> visited = new HashSet<>();
    private final Set<String> pages = new HashSet<>();
    final Set<String> tabs = new LinkedHashSet<>();
    private String browse;
    String completed;
    String target, message = "";
    private long deadline, nextAt, glowEnd;
    private String sentFrom = "";
    private boolean dirty;
    private int id = -1, state = -1;
    private long rescan;
    private final Map<String,Slot> visible = new HashMap<>();
    private final Map<String,Slot> doors = new LinkedHashMap<>();
    private Slot next, previous, back;

    private Map<String,String> index() { return TestMode.running() ? preview : Config.get().sackLocations; }
    String location(String key) { return index().get(key); }

    void find(String key) {
        browse = null;
        target = key;
        visited.clear();
        pages.clear();
        sentFrom = "";
        glowEnd = nextAt = 0;
        deadline = System.currentTimeMillis()+30000;
        message = "Finding " + SackPrices.name(key);
    }
    void browse(String name) { find(""); browse=name; message="Opening "+name; }
    void stop() { target = null; message = ""; glowEnd = 0; }
    void reset() { stop(); tabs.clear(); preview.clear(); changed(); }
    void changed() {
        id = state = -1;
        visible.clear();
        doors.clear();
        next = previous = back = null;
        if (dirty) { Config.save(); dirty = false; }
    }
    private void learn(String key, String title) {
        if (index().size() < 2048 && !title.equals(index().put(key,title)) && !TestMode.running()) dirty = true;
    }
    private static String normalize(String name) {
        return name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
    }
    private void scan(AbstractContainerScreen<?> menu, String title, Set<String> keys) {
        visible.clear();
        doors.clear();
        next = previous = back = null;
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        boolean root = title.equals(ROOT);
        if (!root) tabs.add(title);
        var byName = new HashMap<String,String>();
        for (String key : keys) {
            byName.put(normalize(key),key);
            byName.put(normalize(SackPrices.name(key)),key);
        }
        for (Slot s : menu.getMenu().slots) {
            if (s.container == player.getInventory() || !s.hasItem()) continue;
            var stack = s.getItem();
            String name = ItemData.name(stack).strip();
            String label = name.toLowerCase(Locale.ROOT).replaceAll("^[^a-z]+|[^a-z]+$","");
            if (label.matches("(next|next page|page forward)( [0-9 /]+)?")) next = s;
            else if (label.matches("(previous|previous page|page back)( [0-9 /]+)?")) previous = s;
            else if (label.matches("go back|back|back to sacks|back to sack of sacks|sack of sacks")) back = s;
            else if (root && title(name) != null && !ROOT.equals(title(name))) {
                String door = title(name);
                tabs.add(door);
                doors.put(door,s);
                for (String line : ItemData.lore(stack)) {
                    String listed = normalize(line);
                    for (var pair : byName.entrySet())
                        if (pair.getKey().length() > 2 && listed.equals(pair.getKey())) learn(pair.getValue(),door);
                }
            } else {
                String key = ItemData.taggedId(stack);
                if (key == null || !keys.contains(key))
                    key = byName.get(normalize(name.replaceFirst("(?i)\\s*(?:x|×|\\()[\\d,.]+[kmb]?\\)?$","")));
                if (key != null) {
                    visible.put(key,s);
                    if (!root) learn(key,title);
                }
            }
        }
    }

    boolean tick(AbstractContainerScreen<?> screen, String title, Set<String> keys) {
        var menu = screen.getMenu();
        long now = System.currentTimeMillis();
        boolean changed = id != menu.containerId || state != menu.getStateId() || now>=rescan;
        if (changed) {
            rescan=now+500;
            id = menu.containerId;
            state = menu.getStateId();
            scan(screen,title,keys);
        }
        if (target == null) return changed;
        boolean indexing = title.equals(browse);
        if (glowEnd != 0) {
            if (now > glowEnd || !visible.containsKey(target)) stop();
            return changed;
        }
        if (visible.containsKey(target)) {
            glowEnd = now+4500;
            message = "Found " + SackPrices.name(target);
            return changed;
        }
        if (now >= deadline) { fail(); return changed; }
        if (now < nextAt || changed || !menu.getCarried().isEmpty()) return changed;
        String page = title + "|" + screen.getTitle().getString() + "|" + new TreeSet<>(visible.keySet()) + "|" + doors.keySet();
        if (page.equals(sentFrom) || doors.isEmpty() && visible.isEmpty() && back==null && next==null && previous==null && ROOT.equals(title)) return changed;
        if (pages.size() >= 80) { fail(); return changed; }
        pages.add(page);
        Slot action = null;
        int button = 0;
        if (ROOT.equals(title)) {
            String wanted = browse != null ? browse : location(target);
            if (wanted != null && doors.containsKey(wanted) && !visited.contains(wanted)) action = doors.get(wanted);
            if (action == null && browse == null) for (var entry : doors.entrySet()) {
                if (!visited.contains(entry.getKey())) { action = entry.getValue(); break; }
            }
            if (action != null) {
                var lore = String.join(" ",ItemData.lore(action.getItem())).toLowerCase(Locale.ROOT);
                if (lore.contains("locked") && !lore.contains("unlocked")) {
                    if (browse != null) { fail(); return changed; }
                    visited.add(title(ItemData.name(action.getItem())));
                    return changed;
                }
                button = lore.matches(".*left.click.{0,15}(open|view|access).*") ? 0 : 1;
            } else if (next != null) action = next;
        } else {
            if (visited.add(title)) { pages.clear(); pages.add(page); }
            if ((indexing || browse == null) && next != null && !pages.contains("next:"+page)) {
                action = next;
                pages.add("next:"+page);
            } else if (indexing) { completed=title; stop(); return changed; }
            else if (browse == null && previous != null && !pages.contains("prev:"+page)) {
                action = previous;
                pages.add("prev:"+page);
            } else action = back;
        }
        var mc = Minecraft.getInstance();
        if (mc.screen != screen || mc.player == null || mc.gameMode == null ) return changed;
        if (screen instanceof dev.zenith.testmode.FakeSackScreen demo) {
            if (action == null) { fail(); return changed; }
            nextAt=now+280; sentFrom=page; demo.navigate(action); return changed;
        }
        if (TestMode.running()) return changed;
        if (action == null && !ROOT.equals(title)) {
            sentFrom = page;
            nextAt = now+400;
            mc.player.connection.sendCommand("sacks");
        } else if (action == null) fail();
        else if (mc.player.containerMenu == menu && action.container != mc.player.getInventory() && action.hasItem()) {
            sentFrom = page;
            nextAt = now+280;
            // Do not predict a pickup locally. Only the server changes the displayed page.
            mc.player.connection.send(new net.minecraft.network.protocol.game.ServerboundContainerClickPacket(
                menu.containerId,menu.getStateId(),(short)action.index,(byte)button,ContainerInput.PICKUP,
                new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>(),net.minecraft.network.HashedStack.EMPTY));
        }
        return changed;
    }
    private void fail() {
        Toasts.show("Couldn’t locate " + (browse == null ? SackPrices.name(target) : browse) + " in the open sacks.",false);
        stop();
    }
    Slot glow() { return glowEnd > System.currentTimeMillis() ? visible.get(target) : null; }
}
