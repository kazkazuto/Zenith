package dev.zenith.feature.auction;

import dev.zenith.Config;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.mixin.ContainerScreenAccess;
import dev.zenith.setting.BoolSetting;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Theme;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.SignBlockEntity;

import java.util.List;
import java.util.Locale;

/**
 * Auction house help. A panel beside the auction menus lists your last searches; clicking one opens the listings, presses
 * the search sign and fills it in. The sign itself is swapped for a search box with those searches and item names.
 */
public final class AuctionSearch extends Feature {
	static final int KEPT = 5;
	private static final int WIDTH = 128, ROW = 14;
	private static AuctionSearch instance;

	private final BoolSetting panel = add(new BoolSetting("panel", "Recent searches panel", "Your last 5 searches beside the auction house menus. Click one to search it again.", true));
	private final BoolSetting box = add(new BoolSetting("box", "Search box", "Replaces the search sign with a box that lists your recent searches and matching item names. Needs Enter Finishes Signs on too.", true));

	/** When a search sign was last pressed, so the sign that opens next is known to be the auction one. */
	private long signAt;
	/** A recent search being run: what to search, until when, and the window last clicked in. */
	private String running;
	private long runUntil;
	private int clickedIn = -1;
	/** The auction sign open in the game's own editor, when the search box is off. */
	private SignBlockEntity typing;

	public AuctionSearch() {
		super("auctionSearch", "Auction Search", "Recent searches beside the auction house, and a proper search box in place of the sign.", Category.UTILITY, true);
		instance = this;
	}

	@Override
	public void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> menu)) return;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (enabled() && panel.on() && auction(menu)) draw(g, menu, mx, my);
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> !(enabled() && auction(menu) && click(menu, click.x(), click.y())));
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::run);
	}

	/** The room the recent searches take left of this menu, so other panels can stop short of them. */
	public static int reserved(AbstractContainerScreen<?> menu) {
		return instance != null && instance.enabled() && instance.panel.on() && auction(menu) ? WIDTH + 6 : 0;
	}

	private static boolean auction(AbstractContainerScreen<?> menu) {
		if (Text.plain(menu.getTitle()).toLowerCase(Locale.ROOT).contains("auction")) return true;
		return find(menu, stack -> stack.is(Items.GOLD_BLOCK) && name(stack).contains("auction")) >= 0;
	}

	private static String name(ItemStack stack) {
		return Text.plain(stack.getHoverName()).toLowerCase(Locale.ROOT);
	}

	private static boolean searchSign(ItemStack stack) {
		return stack.getItem() instanceof net.minecraft.world.item.SignItem && name(stack).contains("search");
	}

	/** The first slot of the menu itself (not your inventory) holding such an item, or -1. */
	private static int find(AbstractContainerScreen<?> menu, java.util.function.Predicate<ItemStack> wanted) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return -1;
		for (int i = 0; i < menu.getMenu().slots.size(); i++) {
			Slot slot = menu.getMenu().slots.get(i);
			if (slot.container != mc.player.getInventory() && !slot.getItem().isEmpty() && wanted.test(slot.getItem())) return i;
		}
		return -1;
	}

	private int left(AbstractContainerScreen<?> menu) {
		return Math.max(2, ((ContainerScreenAccess) menu).zenith$leftPos() - WIDTH - 6);
	}

	private void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> menu, int mouseX, int mouseY) {
		var font = Minecraft.getInstance().font;
		List<String> recent = Config.get().ahRecent;
		int x = left(menu), y = ((ContainerScreenAccess) menu).zenith$topPos();
		int h = 22 + Math.max(1, recent.size()) * ROW + 3;
		Draw.round(g, x, y, WIDTH, h, 6, Theme.CARD);
		Draw.text(g, font, "Recent searches", x + 8, y + 7, Theme.accent(x, y));
		int ry = y + 20;
		if (recent.isEmpty()) Draw.text(g, font, "none yet", x + 8, ry + 3, Theme.FAINT);
		for (String s : recent) {
			boolean over = Draw.inside(mouseX, mouseY, x + 3, ry, WIDTH - 6, ROW);
			if (over) Draw.round(g, x + 3, ry, WIDTH - 6, ROW, 4, Theme.CARD_HOVER);
			icon(g, s, x + 7, ry + 1);
			Draw.text(g, font, fit(s, WIDTH - 30), x + 22, ry + 3, over ? Theme.TEXT : Theme.MUTED);
			ry += ROW;
		}
	}

	/** A small picture of what was searched: that item, or the first one whose name has the words in it. */
	static void icon(GuiGraphicsExtractor g, String query, int x, int y) {
		ItemStack stack = ICONS.computeIfAbsent(query.trim().toLowerCase(Locale.ROOT), AuctionSearch::lookUp);
		if (stack.isEmpty()) return;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(0.75f, 0.75f);
		g.item(stack, 0, 0);
		pose.popMatrix();
	}

	private static final java.util.Map<String, ItemStack> ICONS = new java.util.HashMap<>();

	private static ItemStack lookUp(String q) {
		List<String> names = new java.util.ArrayList<>();
		for (String name : dev.zenith.feature.price.ItemPrices.itemNames()) if (name.equalsIgnoreCase(q)) names.add(name);
		for (boolean start : new boolean[]{true, false})
			for (String name : dev.zenith.feature.price.ItemPrices.itemNames()) {
				String n = name.toLowerCase(Locale.ROOT);
				if (names.size() < 6 && (start ? n.startsWith(q) : n.contains(q))) names.add(name);
			}
		names.add(q);
		for (String name : names) {
			ItemStack made = dev.zenith.feature.price.Tracker.itemFor(name);
			if (made != null) return made;
		}
		ItemStack like = dev.zenith.profile.ProfileItems.iconLike(q);
		return like != null ? like : ItemStack.EMPTY;
	}

	static String fit(String s, int room) {
		var font = Minecraft.getInstance().font;
		return font.width(s) <= room ? s : font.plainSubstrByWidth(s, room - font.width("…")) + "…";
	}

	/** True when the click was on the panel, so the menu under it doesn't get it. */
	private boolean click(AbstractContainerScreen<?> menu, double mouseX, double mouseY) {
		var hovered = ((ContainerScreenAccess) menu).zenith$hoveredSlot();
		if (hovered != null && searchSign(hovered.getItem())) signAt = System.currentTimeMillis();
		if (!panel.on()) return false;
		List<String> recent = Config.get().ahRecent;
		int x = left(menu), y = ((ContainerScreenAccess) menu).zenith$topPos() + 20;
		for (int i = 0; i < recent.size(); i++) {
			if (!Draw.inside((int) mouseX, (int) mouseY, x + 3, y + i * ROW, WIDTH - 6, ROW)) continue;
			running = recent.get(i);
			runUntil = System.currentTimeMillis() + 5_000;
			clickedIn = -1;
			return true;
		}
		return false;
	}

	/** Explicit search from an item detail view. Only navigate the auction menus. */
	public static void forItem(String name) {
		var mc = Minecraft.getInstance();
		if (instance == null || mc.player == null || mc.getConnection() == null || name.isBlank()) return;
		if (!mc.player.containerMenu.getCarried().isEmpty()) return;
		instance.running = name;
		instance.signAt = 0;
		instance.clickedIn = -1;
		instance.runUntil = System.currentTimeMillis() + 6000;
		mc.player.closeContainer();
		dev.zenith.core.ServerCommand.send("ah");
	}

	/** Walks to the search sign for a clicked recent search: the gold block first if it isn't on this page. */
	private void run(Minecraft mc) {
		if (running == null) return;
		if (System.currentTimeMillis() > runUntil || mc.player == null || mc.gameMode == null) {
			running = null;
			return;
		}
		if (!(mc.screen instanceof AbstractContainerScreen<?> menu) || menu.getMenu().containerId == clickedIn) return;
		if (!auction(menu)) return;
		int slot = find(menu, AuctionSearch::searchSign);
		boolean sign = slot >= 0;
		if (!sign) slot = find(menu, stack -> stack.is(Items.GOLD_BLOCK) && name(stack).contains("auction"));
		if (slot < 0 || !menu.getMenu().getCarried().isEmpty()) return;
		clickedIn = menu.getMenu().containerId;
		if (sign) signAt = System.currentTimeMillis();
		mc.gameMode.handleContainerInput(menu.getMenu().containerId, slot, 0, ContainerInput.PICKUP, mc.player);
		menu.getMenu().setCarried(ItemStack.EMPTY);
	}

	/** Called as a sign is about to open for editing; true when Zenith deals with it instead. */
	public static boolean signOpening(SignBlockEntity sign, boolean front) {
		AuctionSearch a = instance;
		if (a == null || (!a.enabled() && a.running == null) || System.currentTimeMillis() - a.signAt > 5_000) return false;
		if (a.running != null) {
			String query = a.running;
			a.running = null;
			a.signAt = 0;
			submit(sign, front, query);
			return true;
		}
		a.signAt = 0;
		// The box and Enter Finishes Signs go together: with either one off, this is the game's own sign.
		if (!a.box.on() || !dev.zenith.feature.SignKeys.on()) {
			a.typing = sign;
			return false;
		}
		Minecraft.getInstance().setScreen(new AuctionSearchScreen(sign, front));
		return true;
	}

	/** Answers the sign with {@code query} on its first line (null leaves it as the server sent it), and remembers it. */
	static void submit(SignBlockEntity sign, boolean front, String query) {
		var connection = Minecraft.getInstance().getConnection();
		if (connection == null) return;
		String[] lines = new String[4];
		for (int i = 0; i < 4; i++) lines[i] = sign.getText(front).getMessage(i, false).getString();
		if (query != null) {
			lines[0] = query;
			remember(query);
		}
		connection.send(new ServerboundSignUpdatePacket(sign.getBlockPos(), front, lines[0], lines[1], lines[2], lines[3]));
	}

	/** Whether this is the auction sign with the search box off, which is left exactly as the game has it. */
	public static boolean leaveAlone(SignBlockEntity sign) {
		return instance != null && instance.typing == sign && !instance.box.on();
	}

	/** Called as the game's sign editor closes: remembers what was searched on the auction's sign. */
	public static void signClosed(SignBlockEntity sign, String firstLine) {
		if (instance == null || instance.typing != sign) return;
		instance.typing = null;
		remember(firstLine);
	}

	/** Newest first, each once. */
	public static void remember(String query) {
		String q = query.trim();
		if (q.isEmpty()) return;
		List<String> recent = Config.get().ahRecent;
		recent.removeIf(q::equalsIgnoreCase);
		recent.addFirst(q);
		while (recent.size() > KEPT) recent.removeLast();
		Config.save();
	}
}
