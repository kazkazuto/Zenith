package dev.zenith.feature.dungeon;

import dev.zenith.ui.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Practice for every Floor 7 terminal, anywhere. Each one behaves like the server's: your clicks reach it after the
 * ping you choose, and it answers by changing the window, so Zenith's solvers, blocking and 0 ping work here exactly
 * as they do in a dungeon.
 */
public final class TerminalSimScreen extends Screen {
	private static final String[] KINDS = {"Numbers", "Red Green", "Starts With", "Colors", "Rubix", "Melody", "Random"};
	private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray", "cyan",
			"purple", "blue", "brown", "green", "red", "black"};
	private static final String[] COLOR_ITEMS = {"wool", "stained_glass", "concrete", "dye", "terracotta", "carpet"};

	private static int kind = 6, ping = 150;
	private static int best = -1;

	private final Screen parent;
	private final Random random = new Random();
	private Sim sim;
	private String result = "";
	private long resultAt, startedAt, nextAt;

	public TerminalSimScreen(Screen parent) {
		super(Component.literal("Terminal Simulator"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		if (sim == null) fresh();
	}

	/** A terminal of the chosen kind (a random one for "Random"). */
	private void fresh() {
		int k = kind == 6 ? random.nextInt(6) : kind;
		sim = new Sim(k);
		startedAt = Util.getMillis();
		nextAt = 0;
	}

	/** A simulated terminal: its window, and the clicks still on their way to the "server". */
	public final class Sim implements Terminals.View {
		final int kind;
		final List<ItemStack> items = new ArrayList<>();
		final List<long[]> pending = new ArrayList<>();
		String title;
		final Object window = new Object();
		// Melody: which row is live, where its pane is, which way it's moving.
		int row = 1, mover = 1, dir = 1, target;
		long moved;
		boolean failed, done;

		Sim(int kind) {
			this.kind = kind;
			for (int i = 0; i < size(); i++) items.add(stack("black_stained_glass_pane"));
			switch (kind) {
				case 0 -> numbers();
				case 1 -> redGreen();
				case 2 -> startsWith();
				case 3 -> colors();
				case 4 -> rubix();
				default -> melody();
			}
		}

		int size() {
			return switch (kind) {
				case 0 -> 36;
				case 3, 5 -> 54;
				default -> 45;
			};
		}

		private void numbers() {
			title = "Click in order!";
			List<Integer> n = new ArrayList<>();
			for (int i = 1; i <= 14; i++) n.add(i);
			Collections.shuffle(n, random);
			int k = 0;
			for (int r = 1; r <= 2; r++) for (int c = 1; c <= 7; c++) items.set(r * 9 + c, count(stack("red_stained_glass_pane"), n.get(k++)));
		}

		private void redGreen() {
			title = "Correct all the panes!";
			for (int r = 1; r <= 3; r++) for (int c = 2; c <= 6; c++)
				items.set(r * 9 + c, stack(random.nextInt(3) == 0 ? "lime_stained_glass_pane" : "red_stained_glass_pane"));
		}

		private void startsWith() {
			String letters = "abcdeghilmnoprstw";
			char letter = random.nextInt(4) == 0 ? 'n' : letters.charAt(random.nextInt(letters.length()));
			title = "What starts with: '" + Character.toUpperCase(letter) + "'?";
			List<Item> yes = new ArrayList<>(), no = new ArrayList<>();
			for (Item it : BuiltInRegistries.ITEM) {
				ItemStack s = new ItemStack(it);
				if (s.isEmpty() || BuiltInRegistries.ITEM.getKey(it).getPath().contains("spawn_egg")) continue;
				(dev.zenith.core.Items.name(s).toLowerCase(Locale.ROOT).startsWith(String.valueOf(letter)) ? yes : no).add(it);
			}
			List<Integer> cells = inner(1, 3, 1, 7);
			Collections.shuffle(cells, random);
			int right = 3 + random.nextInt(3);
			for (int i = 0; i < cells.size(); i++) {
				List<Item> from = i < right ? yes : no;
				items.set(cells.get(i), new ItemStack(from.get(random.nextInt(from.size()))));
			}
			// The Nether Star, which always shines, turns up for N: the solver must still let you click it.
			if (letter == 'n') items.set(cells.get(0), new ItemStack(net.minecraft.world.item.Items.NETHER_STAR));
		}

		private void colors() {
			String color = COLORS[random.nextInt(COLORS.length)];
			title = "Select all the " + color.replace('_', ' ').toUpperCase(Locale.ROOT) + " items!";
			List<Integer> cells = inner(1, 4, 1, 7);
			Collections.shuffle(cells, random);
			int right = 3 + random.nextInt(4);
			for (int i = 0; i < cells.size(); i++) {
				String c = color;
				if (i >= right) while (c.equals(color)) c = COLORS[random.nextInt(COLORS.length)];
				String id = c + "_" + COLOR_ITEMS[random.nextInt(COLOR_ITEMS.length)];
				items.set(cells.get(i), stack(id));
			}
		}

		private void rubix() {
			title = "Change all to same color!";
			for (int slot : Terminals.RUBIX) items.set(slot, rubixPane(random.nextInt(Terminals.WHEEL.size())));
		}

		private void melody() {
			title = "Click the button on time!";
			target = 1 + random.nextInt(5);
			items.set(target, stack("magenta_stained_glass_pane"));
			items.set(36 + target, stack("magenta_stained_glass_pane"));
			moved = Util.getMillis();
			drawMelody();
		}

		private void drawMelody() {
			for (int r = 1; r <= 3; r++) {
				for (int c = 1; c <= 5; c++) {
					String pane = r == row ? (c == mover ? "lime_stained_glass_pane" : "red_stained_glass_pane") : r < row ? "lime_stained_glass_pane" : "white_stained_glass_pane";
					items.set(r * 9 + c, stack(pane));
				}
				items.set(r * 9 + 7, stack(r == row ? "lime_terracotta" : "red_terracotta"));
			}
		}

		ItemStack rubixPane(int color) {
			String c = Terminals.WHEEL.get(color);
			return stack((c.equals("lime") ? "green" : c) + "_stained_glass_pane");
		}

		public String title() {
			return title;
		}

		public List<ItemStack> items() {
			return items;
		}

		public void send(int slot, int button) {
			pending.add(new long[]{Util.getMillis() + ping, slot, button});
		}

		public Object window() {
			return window;
		}

		public long ping() {
			return ping;
		}

		/** The "server": clicks whose ping has passed are carried out, and the melody pane moves. */
		void tick() {
			long now = Util.getMillis();
			if (kind == 5 && !done && !failed && now - moved >= 500) {
				moved = now;
				if (mover + dir < 1 || mover + dir > 5) dir = -dir;
				mover += dir;
				drawMelody();
			}
			for (var it = pending.iterator(); it.hasNext(); ) {
				long[] p = it.next();
				if (p[0] > now) continue;
				it.remove();
				if (!done && !failed) apply((int) p[1], (int) p[2]);
			}
		}

		private void apply(int slot, int button) {
			if (slot < 0 || slot >= items.size()) return;
			ItemStack s = items.get(slot);
			String id = Terminals.id(s);
			switch (kind) {
				case 0 -> {
					int lowest = Integer.MAX_VALUE;
					for (ItemStack x : items) if (Terminals.id(x).equals("red_stained_glass_pane")) lowest = Math.min(lowest, x.getCount());
					if (id.equals("red_stained_glass_pane") && s.getCount() == lowest) items.set(slot, count(stack("lime_stained_glass_pane"), s.getCount()));
					else if (!id.equals("lime_stained_glass_pane")) failed = true;
				}
				case 1 -> {
					if (id.equals("red_stained_glass_pane")) items.set(slot, stack("lime_stained_glass_pane"));
					else if (id.equals("lime_stained_glass_pane")) items.set(slot, stack("red_stained_glass_pane"));
				}
				case 2, 3 -> {
					if (id.equals("black_stained_glass_pane") || s.isEmpty()) return;
					List<Terminals.Hint> right = Terminals.solve(title, items);
					if (right.stream().anyMatch(h -> h.slot() == slot)) {
						ItemStack picked = s.copy();
						picked.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
						items.set(slot, picked);
					} else failed = true;
				}
				case 4 -> {
					int at = Terminals.WHEEL.indexOf(id.replace("_stained_glass_pane", "").replace("green", "lime"));
					if (at < 0) return;
					items.set(slot, rubixPane(Math.floorMod(at + (button == 1 ? -1 : 1), Terminals.WHEEL.size())));
				}
				default -> {
					if (slot != row * 9 + 7) return;
					if (mover == target) {
						row++;
						if (row > 3) done = true;
						else {
							mover = 1;
							dir = 1;
							moved = Util.getMillis();
						}
						drawMelody();
					}
				}
			}
			if (!failed && Terminals.solve(title, items).isEmpty() && kind != 5) done = true;
		}
	}

	private List<Integer> inner(int r0, int r1, int c0, int c1) {
		List<Integer> out = new ArrayList<>();
		for (int r = r0; r <= r1; r++) for (int c = c0; c <= c1; c++) out.add(r * 9 + c);
		return out;
	}

	private static ItemStack stack(String id) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)));
	}

	private static ItemStack count(ItemStack s, int n) {
		s.setCount(n);
		return s;
	}

	// ------------------------------------------------------------------ screen

	@Override
	public void tick() {
		sim.tick();
		long now = Util.getMillis();
		if (nextAt == 0 && (sim.done || sim.failed)) {
			int took = (int) (now - startedAt);
			if (sim.done && (best < 0 || took < best)) best = took;
			if (sim.done) Terminals.INSTANCE.simDone();
			else Terminals.INSTANCE.wrong();
			result = sim.done ? String.format(Locale.ROOT, "§aSolved in %.2fs", took / 1000.0) : "§cWrong click: that would have failed the terminal";
			resultAt = now;
			nextAt = now + (sim.done ? 900 : 1500);
		}
		if (nextAt != 0 && now >= nextAt) fresh();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
	}

	/** The bar of controls along the top: kinds, then ping. */
	private List<int[]> buttons() {
		List<int[]> out = new ArrayList<>();
		int total = 0;
		for (String k : KINDS) total += font.width(k) + 16;
		int pingW = 16 + 4 + font.width("Ping: 000ms") + 4 + 16;
		// One row when it fits, otherwise the ping controls get a row of their own; centered either way.
		boolean oneRow = total + 14 + pingW <= width - 16;
		int x = (width - (oneRow ? total + 14 + pingW : total)) / 2, y = 6;
		for (int i = 0; i < KINDS.length; i++) {
			int w = font.width(KINDS[i]) + 12;
			out.add(new int[]{x, y, w, 16, i});
			x += w + 4;
		}
		if (oneRow) x += 10;
		else {
			x = (width - pingW) / 2;
			y += 20;
		}
		out.add(new int[]{x, y, 16, 16, 100});
		out.add(new int[]{x + pingW - 16, y, 16, 16, 101});
		return out;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		sim.tick();
		Terminals t = Terminals.INSTANCE;
		List<int[]> bs = buttons();
		t.reserveTop = bs.get(bs.size() - 1)[1] + 20;
		t.reserveBottom = 22;
		t.drawCustom(g, sim, width, height, mouseX, mouseY);
		for (int[] b : bs) {
			boolean hover = mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] && mouseY < b[1] + b[3];
			boolean on = b[4] == kind;
			Draw.round(g, b[0], b[1], b[2], b[3], 4, on ? 0xFF6B3FB8 : hover ? 0xFF2A2A34 : 0xFF1A1A20);
			String label = b[4] < 100 ? KINDS[b[4]] : b[4] == 100 ? "-" : "+";
			Draw.textCentered(g, font, label, b[0] + b[2] / 2, b[1] + 4, 0xFFE6E6EE);
		}
		int[] minus = bs.get(KINDS.length), plus = bs.get(KINDS.length + 1);
		Draw.textCentered(g, font, "Ping: " + ping + "ms", (minus[0] + 16 + plus[0]) / 2, minus[1] + 4, 0xFFE6E6EE);
		String tip = "§7Click like in a dungeon, or hold your drop key and sweep the mouse  ·  Esc to go back" + (best >= 0 ? String.format(Locale.ROOT, "  ·  Best: §a%.2fs", best / 1000.0) : "");
		Draw.textCentered(g, font, tip, width / 2, height - 14, 0xFFFFFFFF);
		if (!result.isEmpty() && Util.getMillis() - resultAt < 1500) {
			int w = font.width(result) + 16;
			Draw.round(g, (width - w) / 2, height - 40, w, 18, 5, 0xE0101014);
			Draw.textCentered(g, font, result, width / 2, height - 35, 0xFFFFFFFF);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		for (int[] b : buttons()) {
			if (event.x() < b[0] || event.x() >= b[0] + b[2] || event.y() < b[1] || event.y() >= b[1] + b[3]) continue;
			if (b[4] < 100) {
				kind = b[4];
				fresh();
			} else ping = Math.clamp(ping + (b[4] == 100 ? -25 : 25), 0, 500);
			return true;
		}
		Terminals.INSTANCE.reserveTop = buttons().get(KINDS.length + 1)[1] + 20;
		Terminals.INSTANCE.reserveBottom = 22;
		if (!sim.done && !sim.failed) Terminals.INSTANCE.clickCustom(sim, width, height, event.x(), event.y(), event.button());
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 256) {
			onClose();
			return true;
		}
		// The drop key clicks the slot under the mouse, like in a real terminal: hold it and sweep.
		if (minecraft.options.keyDrop.matches(event)) {
			double mx = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()), my = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
			if (!sim.done && !sim.failed) Terminals.INSTANCE.clickCustom(sim, width, height, mx, my, 0);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public void removed() {
		Terminals.INSTANCE.reserveTop = 0;
		Terminals.INSTANCE.reserveBottom = 0;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** For the gametest: opens on one kind with a fixed ping. */
	public static TerminalSimScreen of(Screen parent, int k, int p) {
		kind = k;
		ping = p;
		return new TerminalSimScreen(parent);
	}

	/** For the gametest: clicks the next right slot, as a player would. */
	public void clickHint() {
		var h = Terminals.INSTANCE.hints(sim, sim.items);
		if (!h.isEmpty()) Terminals.INSTANCE.clicked(sim, h.get(0).slot(), 0, true);
	}
}
