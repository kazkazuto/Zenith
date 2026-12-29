package dev.zenith.feature.dungeon;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.profile.ItemData;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.setting.ChoiceSetting;
import net.minecraft.world.inventory.Slot;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

import java.util.regex.Pattern;

public final class ChestProfit extends Feature {
    public static java.util.List<String> rewards() { return ChestRoll.names(); }
    private final BoolSetting animation = add(new BoolSetting("roll", "Chest opening animation",
            "Roll through dungeon loot and stop on the highest valued item. Click or press Esc to skip.", true));
    private final BoolSetting skip = add(new BoolSetting("skipEssence", "Skip essence only",
            "Go straight to the price breakdown when every reward is essence.", true));
    private final IntSetting seconds = add(new IntSetting("seconds", "Roll duration", "Time until the reward lands.", 3, 1, 6, "s"));
    private final BoolSetting sound = add(new BoolSetting("sound", "Roll sounds", "Tick as items pass and chime on the reward.", true));
    private final BoolSetting hideOpened = add(new BoolSetting("hideOpened", "Hide opened", "Hide settled runs at Croesus.", false));
    private final BoolSetting hideRerolled = add(new BoolSetting("hideRerolled", "Hide rerolled", "Hide runs with a used or unavailable Kismet reroll at Croesus.", false));
    private final ChoiceSetting<CroesusFilters.Rank> rank = add(new ChoiceSetting<>("minimumRank", "Minimum rank", "Filter Croesus runs by score. S starts at 270 and S+ at 300.", CroesusFilters.Rank.ALL));
    private CroesusFilters filters;
    private static final Pattern FLOOR = Pattern.compile("(?i)\\bfloor\\s+(VII|VI|IV|V|III|II|I|[1-7])\\b");
    private static ChestProfit instance;
    private int floor;
    private View active;

    public ChestProfit() {
        super("chestProfit", "Chest Profit", "See item values, opening cost and net profit beside dungeon reward chests, including saved chests at Croesus.", Category.DUNGEONS, true);
        instance = this;
    }

    private static int floorOf(String text) {
        var m = FLOOR.matcher(text);
        if (!m.find()) return 0;
        return switch (m.group(1).toUpperCase(java.util.Locale.ROOT)) {
            case "I", "1" -> 1; case "II", "2" -> 2; case "III", "3" -> 3; case "IV", "4" -> 4;
            case "V", "5" -> 5; case "VI", "6" -> 6; default -> 7;
        };
    }

    @Override public void init() {
        Chat.listen(line -> {
            if (line.text().startsWith("THE CATACOMBS")) floor = floorOf(line.text());
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?> container) ||
                    !(container.getMenu() instanceof ChestMenu menu) || menu.getRowCount() != 6) return;
            String title = Text.plain(screen.getTitle());
            if (CroesusFilters.matches(title) || title.contains("Croesus") || title.equalsIgnoreCase("Dungeon Rewards")) {
                if (CroesusFilters.matches(title)) {
                    var panel = new CroesusFilters(container, menu, hideOpened, hideRerolled, rank);
                    filters = panel;
                    ScreenEvents.remove(screen).register(s -> { if (filters == panel) filters = null; });
                    ScreenMouseEvents.allowMouseRelease(screen).register((s, e) -> !panel.consumeRelease());
                }
                ScreenMouseEvents.allowMouseClick(screen).register((s, e) -> {
                    if (filtering(container) && filters.click(e.x(), e.y(), e.button())) return false;
                    var slot = ((ContainerScreenAccess) container).zenith$hoveredSlot();
                    if (slot != null) {
                        int selected = floorOf(ItemData.name(slot.getItem()));
                        if (selected > 0) floor = selected;
                    }
                    return true;
                });
            }
            String tier = ChestRewards.tier(title);
            if (tier == null) return;
            if (active == null || active.screen != container) active = new View(container, menu, tier);
            View view = active;
            ScreenEvents.remove(screen).register(s -> { if (active == view) active = null; });
            ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
                if (!view.covered()) return true;
                view.dismissed = view.swallowRelease = true;
                return false;
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> {
                boolean consume = view.swallowRelease || view.covered();
                view.swallowRelease = false;
                return !consume;
            });
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, key) -> {
                if (!view.covered()) return true;
                if (key.key() == 256 || key.key() == 32) view.dismissed = true;
                return false;
            });
        });
    }

    private static boolean filtering(AbstractContainerScreen<?> screen) {
        return instance != null && instance.filters != null && instance.filters.screen == screen && instance.enabled();
    }

    public static boolean hidden(AbstractContainerScreen<?> screen, Slot slot) {
        return filtering(screen) && instance.filters.hidden(slot);
    }

    public static boolean active(AbstractContainerScreen<?> screen) {
        if (filtering(screen)) return true;
        return instance != null && instance.enabled() && instance.active != null && instance.active.screen == screen
                && (instance.active.rewards != null || instance.active.covered());
    }

    public static boolean render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
        if (filtering(screen)) {
            instance.filters.draw(g, mx, my);
            return false;
        }
        if (instance == null || !instance.enabled() || instance.active == null || instance.active.screen != screen) return false;
        return instance.active.draw(g, System.nanoTime() / 1_000_000L);
    }

    private final class View {
        final AbstractContainerScreen<?> screen;
        final ChestMenu menu;
        final String tier;
        ChestRewards rewards;
        ChestRoll reel;
        long changed, nextRead, start;
        int signature;
        boolean dismissed, swallowRelease, waiting;

        View(AbstractContainerScreen<?> screen, ChestMenu menu, String tier) {
            this.screen = screen;
            this.menu = menu;
            this.tier = tier;
        }

        boolean covered() {
            return enabled() && animation.on() && !dismissed && (waiting || reel != null);
        }

        boolean draw(GuiGraphicsExtractor g, long now) {
            if (now >= nextRead) {
                int hash = 1;
                for (int i = 0; i < 27; i++) {
                    ItemStack stack = menu.getSlot(i).getItem();
                    hash = 31 * hash + ItemStack.hashItemAndComponents(stack) + stack.getCount();
                }
                if (hash != signature) {
                    signature = hash;
                    changed = now;
                    reel = null;
                    dismissed = false;
                }
                rewards = ChestRewards.read(menu, tier);
                waiting = now - changed < (rewards == null ? 800 : 180)
                        && (rewards != null || menu.getSlot(31).getItem().isEmpty());
                nextRead = now + (waiting ? 45 : 500);
                if (!waiting && rewards != null && animation.on() && !dismissed && reel == null) {
                    if (skip.on() && rewards.items().stream().allMatch(ChestRewards.Reward::essence)) dismissed = true;
                    else {
                        reel = new ChestRoll(rewards, floor, seconds.get() * 1000);
                        start = now;
                    }
                }
            }
            if (covered()) {
                if (waiting) {
                    g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xB0090B15);
                    return true;
                }
                if (reel.draw(g, now - start, sound.on())) return true;
                dismissed = true;
            }
            if (rewards != null) ChestPanel.draw(g, (ContainerScreenAccess) screen, rewards);
            return false;
        }
    }
}
