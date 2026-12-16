package dev.zenith.feature.dungeon;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import dev.zenith.ui.Draw;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.CommandBlock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Floor 7 terminals: what to click is worked out from the terminal's title and contents every frame, so it follows
 * the server's updates. Wrong clicks are stopped before they're sent (a slot not to click, a later number before the
 * next, a click past what a pane needs). Clicks still on their way count as done, so you can click ahead of the
 * server. Optionally the terminal is drawn as Zenith's own bigger, cleaner menu, and "0 ping" lets you click
 * everything at once: your clicks land on screen straight away and go to the server one at a time, each as soon as it
 * has answered the last. All of it works the same in the terminal simulator.
 */
public final class Terminals extends Feature {
	private static final Pattern STARTS = Pattern.compile("^What starts with: '(\\w)'\\?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern COLOR = Pattern.compile("^Select all the ([A-Za-z ]+) items!$", Pattern.CASE_INSENSITIVE);
	static final int[] RUBIX = {12, 13, 14, 21, 22, 23, 30, 31, 32};
	/** The rubix color wheel; a left click moves a pane one step forward. Lime is the server's green. */
	static final List<String> WHEEL = List.of("red", "orange", "yellow", "lime", "blue");
	/** Words an item's name can start with for each color, old dye names included. */
	private static final Map<String, List<String>> WORDS = Map.ofEntries(
			Map.entry("white", List.of("white", "bone meal", "wool")), Map.entry("orange", List.of("orange")),
			Map.entry("magenta", List.of("magenta")), Map.entry("light blue", List.of("light blue")),
			Map.entry("yellow", List.of("yellow", "dandelion")), Map.entry("lime", List.of("lime")),
			Map.entry("pink", List.of("pink")), Map.entry("gray", List.of("gray")),
			Map.entry("light gray", List.of("light gray", "silver")), Map.entry("cyan", List.of("cyan")),
			Map.entry("purple", List.of("purple")), Map.entry("blue", List.of("blue", "lapis")),
			Map.entry("brown", List.of("brown", "cocoa")), Map.entry("green", List.of("green", "cactus")),
			Map.entry("red", List.of("red", "rose")), Map.entry("black", List.of("black", "ink")));
	/** Items that shine without being picked, so their own glint says nothing about whether they've been clicked. */
	private static final Set<String> SHINY = Set.of("enchanted_golden_apple", "experience_bottle", "written_book", "nether_star",
			"enchanted_book", "end_crystal", "debug_stick", "golden_apple");

	/** One slot to click: how many more times (rubix), its place in the order (numbers, 0 otherwise), and whether it's next. */
	public record Hint(int slot, int clicks, int order, boolean first) {
	}

	/** A terminal window: the server's real one, or the simulator's. */
	public interface View {
		String title();

		/** The terminal's own slots, top-left first. */
		List<ItemStack> items();

		/** Sends a click on one of its slots (0 left, 1 right). */
		void send(int slot, int button);

		/** Something that changes when a new window opens, so clicks in flight start afresh. */
		Object window();

		/** The ping to allow for, in milliseconds. */
		long ping();
	}

	private final BoolSetting block = add(new BoolSetting("block", "Block wrong clicks", "Stops a click on the wrong slot, out of order, or past what a pane needs. The melody terminal's button is never stopped.", true));
	private final BoolSetting customGui = add(new BoolSetting("customGui", "Custom terminal menu", "Draws terminals as Zenith's own cleaner menu, bigger and centered, showing only what to click.", true));
	private final IntSetting scale = add(new IntSetting("scale", "Menu size", "How big the custom terminal menu is.", 200, 100, 400, "%"));
	private final BoolSetting showItems = add(new BoolSetting("items", "Show items", "Also draws each slot's item in the custom menu, not just what to click.", false));
	private final BoolSetting numbers = add(new BoolSetting("numbers", "Show click counts", "Numbers the rubix clicks and the order of the numbers terminal.", true));
	private final ColorSetting highlight = add(new ColorSetting("highlight", "Highlight color", "What to click in most terminals.", 0xFF55FF55));
	private final ColorSetting second = add(new ColorSetting("second", "Second number color", "The number after the next, in the numbers terminal.", 0xFF2E9E3E));
	private final ColorSetting third = add(new ColorSetting("third", "Third number color", "The number after that.", 0xFF1E5A28));
	private final ColorSetting rubixColor = add(new ColorSetting("rubix", "Rubix color", "The panes still to turn in the rubix terminal.", 0xFF33C2B0));
	private final ColorSetting background = add(new ColorSetting("background", "Menu background", "The custom menu's backing.", 0xFF101014));
	private final BoolSetting noAbility = add(new BoolSetting("noAbility", "No ability on a terminal", "Right-clicking a terminal only opens it: the item in your hand isn't used, so a teleport doesn't fire.", true));
	private final BoolSetting lead = add(new BoolSetting("lead", "Allow for ping in melody", "In the melody terminal, shows the click a ping early, so it lands when the pane is in place.", true));
	private final ActionSetting simulator = add(new ActionSetting("simulator", "Terminal simulator", "Practice every terminal anywhere, with a ping you choose. The solvers, blocking and 0 ping all work in it.", "Open",
			() -> Minecraft.getInstance().setScreen(new TerminalSimScreen(Minecraft.getInstance().screen))));

	public enum ClickSound {PLING, ORB, CLICK, HAT, CHIME, BELL, MEOW}

	public enum DoneSound {LEVEL_UP, CHALLENGE, ORB, BELLS, OFF}

	private final BoolSetting sounds = add(new BoolSetting("sounds", "Click sounds", "Plays a sound the instant a click counts, before the server answers. Turn off if the server's own sound is enough.", true));
	private final dev.zenith.setting.ChoiceSetting<ClickSound> clickSound = add(new dev.zenith.setting.ChoiceSetting<>("clickSound", "Click sound", "The sound each click makes.", ClickSound.PLING));
	private final BoolSetting rising = add(new BoolSetting("rising", "Rising pitch", "Each click in a terminal plays a little higher than the last.", true));
	private final IntSetting volume = add(new IntSetting("volume", "Sound volume", "How loud the terminal sounds are.", 70, 0, 100, "%"));
	private final BoolSetting wrongSound = add(new BoolSetting("wrongSound", "Wrong click sound", "A low note when a wrong click is stopped.", true));
	private final dev.zenith.setting.ChoiceSetting<DoneSound> doneSound = add(new dev.zenith.setting.ChoiceSetting<>("doneSound", "Finished sound", "Plays when a terminal is done.", DoneSound.LEVEL_UP));

	public static Terminals INSTANCE;
	private final MelodyTiming timing = new MelodyTiming();

	/** A click sent and not yet answered: the slot, and the item it held when sent. */
	private record Flying(int slot, int held, long at) {
	}

	/** Clicks in flight and (0 ping) waiting their turn, for the window they were made in. */
	private Object stateFor;
	private final List<Flying> flying = new ArrayList<>();
	private final Deque<int[]> queued = new ArrayDeque<>();
	private final Map<Integer, Integer> lastSeen = new HashMap<>();
	/** Clicks counted in this window (for the rising pitch), and whether its finish has been played. */
	private int clicks;
	private boolean finished;

	public Terminals() {
		super("terminals", "Terminal Solvers", "Shows what to click in every Floor 7 terminal, stops wrong clicks, and can draw them as a bigger, cleaner custom menu.", Category.DUNGEONS, true);
		INSTANCE = this;
		clickSound.preview(this::previewClick);
		doneSound.preview(this::done);
	}

	@Override
	public void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!level.isClientSide() || !enabled() || !noAbility.on() || !Area.inDungeon()) return InteractionResult.PASS;
			return level.getBlockState(hit.getBlockPos()).getBlock() instanceof CommandBlock ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!level.isClientSide() || !enabled() || !noAbility.on() || !Area.inDungeon()) return InteractionResult.PASS;
			return Entities.name(entity).contains("Terminal") ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> cs)) return;
			ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
				if (enabled() && !takesOver(cs)) overlay(g, cs);
			});
		});
	}

	// ------------------------------------------------------------------ the server's own windows

	/** A container screen as a terminal view. */
	public static View view(AbstractContainerScreen<?> screen) {
		return new View() {
			public String title() {
				return Text.plain(screen.getTitle());
			}

			public List<ItemStack> items() {
				List<ItemStack> out = new ArrayList<>();
				for (Slot s : screen.getMenu().slots) {
					if (s.container instanceof Inventory) break;
					out.add(s.getItem());
				}
				return out;
			}

			public void send(int slot, int button) {
				Minecraft mc = Minecraft.getInstance();
				if (mc.gameMode == null || mc.player == null) return;
				mc.gameMode.handleContainerInput(screen.getMenu().containerId, slot, button, ContainerInput.PICKUP, mc.player);
			}

			public Object window() {
				return screen.getMenu();
			}

			public long ping() {
				return Terminals.ping();
			}
		};
	}

	/** Whether Zenith draws this window as its custom terminal menu. */
	public boolean takesOver(AbstractContainerScreen<?> screen) {
		if (!enabled() || !customGui.on()) return false;
		String title = Text.plain(screen.getTitle());
		return titled(title) && terminal(title, view(screen).items().size());
	}

	/**
	 * A click the game is about to send in a terminal window: true to stop it. Wrong clicks are stopped; with 0 ping
	 * a right one is taken over (shown at once, sent in turn).
	 */
	public boolean intercept(AbstractContainerScreen<?> screen, Slot slot, int button) {
		if (!enabled()) return false;
		View v = view(screen);
		String title = v.title();
		if (!titled(title) || !terminal(title, v.items().size())) return false;
		int at = slot == null ? -1 : slotIndex(screen, slot);
		if (at < 0) return false;
		return !clicked(v, at, button, false);
	}

	private static int slotIndex(AbstractContainerScreen<?> screen, Slot slot) {
		int i = 0;
		for (Slot s : screen.getMenu().slots) {
			if (s.container instanceof Inventory) return -1;
			if (s == slot) return i;
			i++;
		}
		return -1;
	}

	// ------------------------------------------------------------------ clicking

	/**
	 * A click on slot {@code at} of a terminal. Returns whether the game's own click may go ahead (only when
	 * {@code ours} is false, for the server's window). Stops it if wrong, queues it with 0 ping, records it as in flight.
	 */
	public boolean clicked(View v, int at, int button, boolean ours) {
		String title = v.title();
		List<ItemStack> items = v.items();
		follow(v, items);
		if (button != 0 && button != 1) return !block.on();
		if (title.equals("Click the button on time!")) {
			// The melody button is never stopped (when to press it is a matter of ping); anywhere else is.
			boolean ok = at == melodyButton(items) || !block.on();
			if (ok && ours) v.send(at, 0);
			if (ok) click();
			else wrong();
			return ok;
		}
		List<Hint> hints = hints(v, items);
		Hint hint = hints.stream().filter(h -> h.slot == at).findFirst().orElse(null);
		boolean right = hint != null && (!title.equals("Click in order!") || hint.first) && button == 0;
		if (!right && block.on()) {
			wrong();
			return false;
		}
		if (!right) {
			if (ours) v.send(at, button);
			return true;
		}
		if (zeroPingOn() && (!flying.isEmpty() || !queued.isEmpty())) {
			// Shown at once, sent when the server has answered the click before it.
			queued.add(new int[]{at, button});
			click();
			return false;
		}
		if (right) click();
		send(v, items, at, button, ours);
		return !ours;
	}

	/** Records a click as in flight; sends it too unless the game is about to send it itself. */
	private void send(View v, List<ItemStack> items, int at, int button, boolean ourselves) {
		flying.add(new Flying(at, held(items.get(at)), Util.getMillis()));
		lastSeen.putIfAbsent(at, held(items.get(at)));
		if (ourselves) v.send(at, button);
	}

	/**
	 * Keeps up with the server: a slot whose item changed has had its oldest click answered; one waited on too long
	 * is given up. With 0 ping the next queued click then goes, if it's still right.
	 */
	public void follow(View v, List<ItemStack> items) {
		if (v.window() != stateFor) {
			stateFor = v.window();
			flying.clear();
			queued.clear();
			lastSeen.clear();
			clicks = 0;
			finished = false;
		}
		// Done: everything solved after you clicked in it (the melody's finish is the server closing it).
		if (clicks > 0 && !finished && !v.title().equals("Click the button on time!") && solve(v.title(), items).isEmpty()) {
			finished = true;
			done();
		}
		long now = Util.getMillis(), patience = Math.max(800, v.ping() * 3 + 400);
		for (Map.Entry<Integer, Integer> e : lastSeen.entrySet()) {
			int slot = e.getKey();
			if (slot >= items.size()) continue;
			int h = held(items.get(slot));
			if (h != e.getValue()) {
				e.setValue(h);
				for (Iterator<Flying> it = flying.iterator(); it.hasNext(); ) if (it.next().slot == slot) {
					it.remove();
					break;
				}
			}
		}
		flying.removeIf(f -> now - f.at > patience);
		if (zeroPingOn() && flying.isEmpty() && !queued.isEmpty()) {
			int[] next = queued.poll();
			// Still right against what the server shows now (counting the rest of the queue as done)?
			List<Hint> hints = hints(v, items);
			if (hints.stream().anyMatch(h -> h.slot == next[0])) send(v, items, next[0], next[1], true);
			else queued.clear();
		}
	}

	/** What to click now: the solution, less the clicks already on their way or waiting their turn. */
	public List<Hint> hints(View v, List<ItemStack> items) {
		List<Hint> raw = solve(v.title(), items);
		Map<Integer, Integer> pending = new HashMap<>();
		for (Flying f : flying) pending.merge(f.slot, 1, Integer::sum);
		for (int[] q : queued) pending.merge(q[0], 1, Integer::sum);
		List<Hint> out = new ArrayList<>();
		boolean order = v.title().equals("Click in order!");
		for (Hint h : raw) {
			int left = (h.clicks > 0 ? h.clicks : 1) - pending.getOrDefault(h.slot, 0);
			if (left <= 0) continue;
			out.add(new Hint(h.slot, h.clicks > 0 ? left : 0, h.order, h.first));
		}
		if (order) {
			// The numbers still to click, renumbered so the next is first.
			List<Hint> re = new ArrayList<>();
			for (int k = 0; k < Math.min(3, out.size()); k++) re.add(new Hint(out.get(k).slot, 0, out.get(k).order, k == 0));
			return re;
		}
		return out;
	}

	private static int held(ItemStack s) {
		return ItemStack.hashItemAndComponents(s) * 31 + s.getCount();
	}

	// ------------------------------------------------------------------ solving

	/** Whether a window with this title is one of the terminals, whatever its size. */
	public static boolean titled(String title) {
		return title.equals("Click in order!") || title.equals("Correct all the panes!") || STARTS.matcher(title).matches() || COLOR.matcher(title).matches()
				|| title.equals("Change all to same color!") || title.equals("Click the button on time!");
	}

	/** Whether a window with this title and size is one of the terminals. */
	static boolean terminal(String title, int size) {
		return title.equals("Click in order!") && size == 36 || title.equals("Correct all the panes!") && size == 45
				|| STARTS.matcher(title).matches() && size == 45 || COLOR.matcher(title).matches() && size == 54
				|| title.equals("Change all to same color!") && size == 45 || title.equals("Click the button on time!") && size == 54;
	}

	/** The terminal's short name, for the custom menu's title. */
	static String kind(String title) {
		if (title.equals("Click in order!")) return "Numbers";
		if (title.equals("Correct all the panes!")) return "Red Green";
		if (STARTS.matcher(title).matches()) return "Starts With";
		if (COLOR.matcher(title).matches()) return "Colors";
		if (title.equals("Change all to same color!")) return "Rubix";
		if (title.equals("Click the button on time!")) return "Melody";
		return "Terminal";
	}

	static List<Hint> solve(String title, List<ItemStack> items) {
		Matcher m;
		if (title.equals("Click in order!") && items.size() == 36) return order(items);
		if (title.equals("Correct all the panes!") && items.size() == 45) return panes(items);
		if ((m = STARTS.matcher(title)).matches() && items.size() == 45) {
			String letter = m.group(1).toLowerCase(Locale.ROOT);
			return pick(items, n -> n.startsWith(letter));
		}
		if ((m = COLOR.matcher(title)).matches() && items.size() == 54) {
			String color = m.group(1).toLowerCase(Locale.ROOT).trim();
			List<String> words = WORDS.get(color.equals("silver") ? "light gray" : color);
			if (words == null) return List.of();
			// "blue" must not catch "light blue", nor "gray" catch "light gray".
			return pick(items, n -> words.stream().anyMatch(n::startsWith) && !(color.equals("blue") && n.startsWith("light blue"))
					&& !(color.equals("gray") && n.startsWith("light gray")));
		}
		if (title.equals("Change all to same color!") && items.size() == 45) return rubix(items);
		if (title.equals("Click the button on time!") && items.size() == 54) return INSTANCE == null ? List.of() : INSTANCE.melody(items);
		return List.of();
	}

	/** Red panes numbered by stack size: the lowest is next. All of them, in order. */
	private static List<Hint> order(List<ItemStack> items) {
		List<Integer> red = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) if (id(items.get(i)).equals("red_stained_glass_pane")) red.add(i);
		red.sort(Comparator.comparingInt(i -> items.get(i).getCount()));
		List<Hint> out = new ArrayList<>();
		for (int k = 0; k < red.size(); k++) out.add(new Hint(red.get(k), 0, items.get(red.get(k)).getCount(), k == 0));
		return out;
	}

	private static List<Hint> panes(List<ItemStack> items) {
		List<Hint> out = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) if (id(items.get(i)).equals("red_stained_glass_pane")) out.add(new Hint(i, 0, 0, true));
		return out;
	}

	/**
	 * Unpicked items in the inner grid whose name passes {@code test}. A picked item is enchanted (or given a glint).
	 * An item that always shines, like a Nether Star, only counts as picked once it's actually enchanted: its own
	 * built-in glint says nothing, which is what used to keep the Nether Star from being clicked for "N".
	 */
	private static List<Hint> pick(List<ItemStack> items, Predicate<String> test) {
		List<Hint> out = new ArrayList<>();
		int rows = items.size() / 9;
		for (int i = 0; i < items.size(); i++) {
			int row = i / 9, col = i % 9;
			if (row == 0 || row == rows - 1 || col == 0 || col == 8) continue;
			ItemStack s = items.get(i);
			if (s.isEmpty() || id(s).equals("black_stained_glass_pane")) continue;
			if (!picked(s) && test.test(Items.name(s).toLowerCase(Locale.ROOT))) out.add(new Hint(i, 0, 0, true));
		}
		return out;
	}

	/** Whether a starts-with or colors item has been clicked: it's been enchanted, or given a glint it doesn't have by itself. */
	static boolean picked(ItemStack s) {
		ItemEnchantments ench = s.get(DataComponents.ENCHANTMENTS);
		if (ench != null && !ench.isEmpty()) return true;
		for (var e : s.getComponentsPatch().entrySet())
			if (e.getKey() == DataComponents.ENCHANTMENT_GLINT_OVERRIDE && e.getValue().isPresent() && Boolean.TRUE.equals(e.getValue().get())) return true;
		return !SHINY.contains(id(s)) && s.hasFoil();
	}

	/** Every pane turned to one color in the fewest clicks: left clicks only, each a step forward round the wheel. */
	private static List<Hint> rubix(List<ItemStack> items) {
		int[] colors = new int[9];
		for (int i = 0; i < 9; i++) {
			colors[i] = WHEEL.indexOf(id(items.get(RUBIX[i])).replace("_stained_glass_pane", "").replace("green", "lime"));
			if (colors[i] < 0) return List.of();
		}
		int target = 0, best = Integer.MAX_VALUE;
		for (int t = 0; t < WHEEL.size(); t++) {
			int cost = 0;
			for (int c : colors) cost += turn(c, t);
			if (cost < best) {
				best = cost;
				target = t;
			}
		}
		List<Hint> out = new ArrayList<>();
		for (int i = 0; i < 9; i++) {
			int n = turn(colors[i], target);
			if (n != 0) out.add(new Hint(RUBIX[i], n, 0, false));
		}
		return out;
	}

	static int turn(int from, int to) {
		return Math.floorMod(to - from, WHEEL.size());
	}

	/**
	 * Melody: a magenta pane above and below marks the target column; the live track is the row with red panes, and
	 * its lime pane moves. Click that row's button the moment the lime pane sits in the marked column.
	 */
	private List<Hint> melody(List<ItemStack> items) {
		int target = melodyTarget(items);
		if (target < 1) return List.of();
		for (int row = 1; row <= 3; row++) {
			int mover = -1;
			boolean live = false;
			for (int col = 1; col <= 5; col++) {
				String id = id(items.get(row * 9 + col));
				if (id.equals("red_stained_glass_pane")) live = true;
				if (id.equals("lime_stained_glass_pane")) mover = col;
			}
			if (!live || mover < 0) continue;
			long now = Util.getMillis();
			timing.see(row, mover, now);
			if (timing.at(now, lead.on() ? ping() : 0) == target) return List.of(new Hint(row * 9 + 7, 0, 0, true));
		}
		return List.of();
	}

	static int melodyTarget(List<ItemStack> items) {
		int target = -1;
		for (int i = 0; i < items.size(); i++) {
			int row = i / 9;
			if ((row == 0 || row >= 4) && id(items.get(i)).equals("magenta_stained_glass_pane")) target = i % 9;
		}
		return target;
	}

	/** The live row's button in the melody terminal; -1 when no row is live. */
	static int melodyButton(List<ItemStack> items) {
		for (int row = 1; row <= 3; row++) {
			for (int col = 1; col <= 5; col++) if (id(items.get(row * 9 + col)).equals("red_stained_glass_pane")) return row * 9 + 7;
		}
		return -1;
	}

	/** Your ping as the server last gave it, in milliseconds; 0 when it hasn't. */
	static long ping() {
		Minecraft mc = Minecraft.getInstance();
		var info = mc.getConnection() == null || mc.player == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		return info == null ? 0 : Math.clamp(info.getLatency(), 0, 1000);
	}

	static String id(ItemStack s) {
		return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
	}

	// ------------------------------------------------------------------ drawing

	/** The hints over the server's own terminal window (when the custom menu is off). */
	private void overlay(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
		View v = view(screen);
		List<ItemStack> items = v.items();
		if (!titled(v.title()) || !terminal(v.title(), items.size())) return;
		follow(v, items);
		List<Hint> hints = hints(v, items);
		List<Slot> slots = new ArrayList<>();
		for (Slot s : screen.getMenu().slots) {
			if (s.container instanceof Inventory) break;
			slots.add(s);
		}
		var font = Minecraft.getInstance().font;
		for (Hint h : hints) {
			if (h.slot >= slots.size()) continue;
			Slot s = slots.get(h.slot);
			var acc = (dev.zenith.mixin.ContainerScreenAccess) screen;
			int x = acc.zenith$leftPos() + s.x, y = acc.zenith$topPos() + s.y;
			int color = color(v.title(), h, hints);
			g.fill(x, y, x + 16, y + 16, (color & 0xFFFFFF) | 0xB0000000);
			String label = label(v.title(), h);
			if (!label.isEmpty()) g.text(font, label, x + 8 - font.width(label) / 2, y + 4, 0xFFFFFFFF, true);
		}
	}

	private int color(String title, Hint h, List<Hint> hints) {
		if (title.equals("Click in order!")) {
			int k = hints.indexOf(h);
			return k == 0 ? highlight.argb() : k == 1 ? second.argb() : third.argb();
		}
		if (title.equals("Change all to same color!")) return rubixColor.argb();
		return highlight.argb();
	}

	private String label(String title, Hint h) {
		if (!numbers.on()) return "";
		if (title.equals("Change all to same color!") && h.clicks > 0) return String.valueOf(h.clicks);
		if (title.equals("Click in order!")) return String.valueOf(h.order);
		return "";
	}

	/** Room kept clear above and below the custom menu (the simulator's controls). */
	public int reserveTop, reserveBottom;

	/** The part of the window worth drawing: the inner grid (the melody terminal also needs its marker rows). Row/col from, row/col count. */
	private static int[] area(String title, int size) {
		int rows = size / 9;
		if (title.equals("Click the button on time!")) return new int[]{0, 1, rows - 1, 7};
		return new int[]{1, 1, rows - 2, 7};
	}

	/** Where the custom menu sits: the screen position of slot 0 (which may be off the panel), and the cell size. */
	private int[] layout(String title, int screenW, int screenH, int size) {
		int[] a = area(title, size);
		float s = scale.get() / 100f;
		int cell = Math.max(10, Math.round(18 * s));
		// Never bigger than fits the screen, with room for the title.
		int availH = screenH - reserveTop - reserveBottom - 40, availW = screenW - 40;
		cell = Math.max(8, Math.min(cell, Math.min(availW / a[3], availH / Math.max(1, a[2]))));
		int w = cell * a[3], h = cell * a[2];
		int ax = (screenW - w) / 2, ay = reserveTop + (screenH - reserveTop - reserveBottom - h) / 2 + 8;
		return new int[]{ax - a[1] * cell, ay - a[0] * cell, cell};
	}

	/** Draws a terminal as Zenith's custom menu, over the whole screen. */
	public void drawCustom(GuiGraphicsExtractor g, View v, int screenW, int screenH, int mx, int my) {
		List<ItemStack> items = v.items();
		follow(v, items);
		String title = v.title();
		List<Hint> hints = hints(v, items);
		Font font = Minecraft.getInstance().font;
		int rows = items.size() / 9;
		int[] l = layout(title, screenW, screenH, items.size()), a = area(title, items.size());
		int x0 = l[0], y0 = l[1], cell = l[2];
		int px = x0 + a[1] * cell, py = y0 + a[0] * cell, w = cell * a[3], h = cell * a[2];
		g.fill(0, 0, screenW, screenH, 0x88000000);
		int pad = Math.max(5, cell / 4), head = 16;
		String name = "§8[§dZenith§8] §a" + kind(title) + (zeroPingOn() ? " §8· §70 ping" : "");
		String sub = Text.plain(title);
		int panelW = Math.max(w + pad * 2, font.width(name) + font.width(sub) + 24);
		int panelX = px + w / 2 - panelW / 2;
		Draw.round(g, panelX, py - pad - head, panelW, h + pad * 2 + head, 6, background.argb() | 0xFF000000);
		Draw.roundOutline(g, panelX, py - pad - head, panelW, h + pad * 2 + head, 6, 0x40FFFFFF);
		g.text(font, name, panelX + pad, py - pad - head + 5, 0xFFFFFFFF, true);
		g.text(font, "§7" + sub, panelX + panelW - pad - font.width(sub), py - pad - head + 5, 0xFFFFFFFF, true);
		float textScale = Math.max(1f, cell / 18f);
		int inset = Math.max(1, cell / 18);
		boolean melody = title.equals("Click the button on time!");
		if (melody) {
			int target = melodyTarget(items), button = melodyButton(items);
			if (target > 0) g.fill(x0 + target * cell + inset, y0 + cell, x0 + (target + 1) * cell - inset, y0 + cell * 4, 0x60FF55FF);
			for (int row = 1; row <= 3; row++) {
				int slot = row * 9 + 7, bx = x0 + 7 * cell, by = y0 + row * cell;
				boolean live = slot == button, now = hints.stream().anyMatch(hh -> hh.slot == slot);
				g.fill(bx + inset, by + inset, bx + cell - inset, by + cell - inset, now ? highlight.argb() : live ? 0xFFB33A3A : 0x40FFFFFF);
				for (int col = 1; col <= 5; col++) if (id(items.get(row * 9 + col)).equals("lime_stained_glass_pane"))
					g.fill(x0 + col * cell + inset, by + inset, x0 + (col + 1) * cell - inset, by + cell - inset, live ? 0xFF55FF55 : 0x8055FF55);
			}
		}
		for (int i = 0; i < items.size(); i++) {
			if (!inArea(a, i)) continue;
			int cx = x0 + (i % 9) * cell, cy = y0 + (i / 9) * cell;
			boolean inner = i / 9 > 0 && i / 9 < rows - 1 && i % 9 > 0 && i % 9 < 8;
			if (inner && !melody) g.fill(cx + inset, cy + inset, cx + cell - inset, cy + cell - inset, 0x18FFFFFF);
			if (items(v) && !items.get(i).isEmpty() && !id(items.get(i)).equals("black_stained_glass_pane")) {
				var pose = g.pose();
				pose.pushMatrix();
				pose.translate(cx + cell / 2f, cy + cell / 2f);
				pose.scale(cell / 18f, cell / 18f);
				g.item(items.get(i), -8, -8);
				pose.popMatrix();
			}
		}
		if (!melody) for (Hint hh : hints) {
			int cx = x0 + (hh.slot % 9) * cell, cy = y0 + (hh.slot / 9) * cell;
			int color = color(title, hh, hints);
			g.fill(cx + inset, cy + inset, cx + cell - inset, cy + cell - inset, items(v) ? (color & 0xFFFFFF) | 0x90000000 : color);
			String label = label(title, hh);
			if (!label.isEmpty()) {
				var pose = g.pose();
				pose.pushMatrix();
				pose.translate(cx + cell / 2f, cy + cell / 2f);
				pose.scale(textScale, textScale);
				g.text(font, label, -font.width(label) / 2, -4, 0xFFFFFFFF, true);
				pose.popMatrix();
			}
		}
		// The hovered slot gets a faint ring.
		int hs = slotAt(title, screenW, screenH, items.size(), mx, my);
		if (hs >= 0) {
			int cx = x0 + (hs % 9) * cell, cy = y0 + (hs / 9) * cell;
			Draw.roundOutline(g, cx, cy, cell, cell, 2, 0x70FFFFFF);
		}
	}

	/** Items are drawn when asked for, and always in the simulator with the custom menu off (it stands in for the real window). */
	private boolean items(View v) {
		return showItems.on() || v instanceof TerminalSimScreen.Sim && !customGui.on();
	}

	/** The slot under the mouse in the custom menu, or -1. */
	public int slotAt(String title, int screenW, int screenH, int size, double mx, double my) {
		int[] l = layout(title, screenW, screenH, size);
		int col = (int) Math.floor((mx - l[0]) / l[2]), row = (int) Math.floor((my - l[1]) / l[2]);
		if (col < 0 || col > 8 || row < 0 || row >= size / 9) return -1;
		int slot = row * 9 + col;
		return inArea(area(title, size), slot) ? slot : -1;
	}

	private static boolean inArea(int[] a, int slot) {
		int r = slot / 9, c = slot % 9;
		return r >= a[0] && r < a[0] + a[2] && c >= a[1] && c < a[1] + a[3];
	}

	/** A click in the custom menu: worked out to its slot and handled like any terminal click. */
	public void clickCustom(View v, int screenW, int screenH, double mx, double my, int button) {
		int slot = slotAt(v.title(), screenW, screenH, v.items().size(), mx, my);
		if (slot < 0) return;
		clicked(v, slot, button, true);
	}

	// ------------------------------------------------------------------ sounds

	private void play(net.minecraft.sounds.SoundEvent sound, float pitch, float vol) {
		if (vol <= 0) return;
		var mc = Minecraft.getInstance();
		mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound, pitch, vol * volume.get() / 100f));
	}

	/** A click that counts. */
	void click() {
		if (!sounds.on()) return;
		float pitch = rising.on() ? Math.min(2f, 0.9f + clicks * 0.06f) : 1f;
		clicks++;
		playClick(pitch);
	}

	/** What changing the click sound in the menu plays: one click at the starting pitch. */
	private void previewClick() {
		playClick(1f);
	}

	private void playClick(float pitch) {
		net.minecraft.sounds.SoundEvent ev = switch (clickSound.get()) {
			case PLING -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value();
			case ORB -> net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP;
			case CLICK -> net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value();
			case HAT -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_HAT.value();
			case CHIME -> net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME;
			case BELL -> net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value();
			case MEOW -> dev.zenith.core.Meow.SOUND;
		};
		play(ev, pitch, clickSound.get() == ClickSound.CLICK ? 0.5f : 1f);
	}

	/** A wrong click stopped (or, in the simulator, made). */
	void wrong() {
		if (wrongSound.on()) play(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BASS.value(), 0.6f, 1f);
	}

	/** A terminal finished. */
	void done() {
		switch (doneSound.get()) {
			case LEVEL_UP -> play(net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, 1.2f, 0.8f);
			case CHALLENGE -> play(net.minecraft.sounds.SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.3f, 0.6f);
			case ORB -> play(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, 0.7f, 1f);
			case BELLS -> {
				play(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f, 1f);
				play(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(), 1.26f, 1f);
				play(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f, 1f);
			}
			case OFF -> {
			}
		}
	}

	/** The simulator finished a terminal (it plays its own finish, whatever the kind). */
	void simDone() {
		if (!finished) {
			finished = true;
			done();
		}
	}

	private static java.util.function.BooleanSupplier zeroPing = () -> false;

	/** Lets an add-on turn on sending clicks one behind the other. */
	public static void zeroPing(java.util.function.BooleanSupplier s) {
		zeroPing = s;
	}

	private boolean zeroPingOn() {
		return zeroPing.getAsBoolean();
	}

	/** For the simulator and tests. */
	public boolean customMenu() {
		return enabled() && customGui.on();
	}
}
