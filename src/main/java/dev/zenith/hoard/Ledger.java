package dev.zenith.hoard;

import com.google.gson.JsonArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class Ledger
{
	static final int GUIDE = 5, HOW = 0, PRESTIGE = 9, PRICES = 10;
	private static final String[] TABS = {"Upgrades", "Talismans", "Feats", "Numbers", "Loadout", "Guide"};
	private static final int[] ORDER = {GUIDE, 0, 1, 2, 3, 4};
	private static final String[] PAGES = {"How it works", "The machine", "Coins and debts", "Scratch tickets", "Side tables", "Talismans", "Weapons and mana", "Bonuses", "Nights and Eyes", "Prestige", "Prices"};
	private static final int[][] SHAPES = {{5, 6, 7}, {5, 6, 7, 8}, {5, 6, 7, 8, 9}, {2, 7, 12}, {1, 7, 13}, {0, 6, 12, 8, 4}, {1, 2, 3, 6, 8, 11, 12, 13}, {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14}};
	private static final String[] BRANCHES = {"Reels", "Heat", "Tickets", "Shop", "Bank"};
	private static final float[] BRANCH_AT = {.5f, 2, 3.5f, 5.5f, 7.5f};
	private static final float LEFT = 26, TOP = 58;

	private final HoardScreen s;
	private int tab, slot, page;
	private boolean first;
	private float at;
	private float scroll, shownScroll;
	private int tier = -1;

	Ledger(HoardScreen screen)
	{
		s = screen;
	}

	void open(int which)
	{
		tab = which;
		scroll = shownScroll = 0;
		if (which == 0) s.tip("tree");
		if (which == GUIDE) first = s.tip("guide");
	}

	void read(int which)
	{
		page = which;
		s.openBook(GUIDE);
	}

	void scroll(float amount)
	{
		scroll = Math.max(0, scroll - amount * 22);
	}

	void draw()
	{
		Paint.nine("ui/panel", 48, 8, 12, 26, 616, 312, Paint.WHITE);
		for (int i = 0; i < ORDER.length; i++)
		{
			int index = ORDER[i];
			float x = 22 + i * 88;
			boolean on = tab == index;
			Paint.nine("ui/tab", 24, 6, x, on ? 6 : 9, 85, 24, on ? Paint.WHITE : 0xFFA89C90);
			Paint.center(TABS[index], x + 42, on ? 14 : 16, 1, on ? Paint.GOLD : Paint.MUTED);
			s.hit(x, 6, 85, 22, () -> open(index));
		}
		s.button("Close", 556, 6, 66, true, () -> s.over = HoardScreen.Over.NONE);
		shownScroll += (scroll - shownScroll) * .3f;
		switch (tab)
		{
			case 0 -> tree();
			case 1 -> talismans();
			case 2 -> feats();
			case 3 -> numbers();
			case GUIDE -> guide();
			default -> loadout();
		}
	}

	private void tree()
	{
		Book book = s.book();
		Paint.icon("scale", 26, 37, 16);
		Paint.text("You have " + s.shown.scales + " Golden Scales", 46, 41, 1, Paint.GOLD);
		Paint.right("You keep upgrades forever. Golden Scales come from Nights, Jackpots, feats and Prestiges.", 614, 42, .67f, Paint.MUTED);
		for (int i = 0; i < 5; i++) Paint.center(BRANCHES[i], LEFT + 34 + BRANCH_AT[i] * 65, TOP, 1, 0xFFFFD98A);
		for (Catalog.Node node : s.catalog.tree)
		{
			if (node.needs.isEmpty()) continue;
			Catalog.Node from = s.catalog.node(node.needs);
			boolean on = book.tree(node.needs) > 0;
			float x0 = x(from), y0 = y(from), x1 = x(node), y1 = y(node);
			int color = on ? 0xFFB07A2C : 0xFF4A3C30;
			float bend = y1 - 21;
			Paint.line(x0, y0, x0, bend, 2, color);
			if (x0 != x1) Paint.line(Math.min(x0, x1) - 1, bend, Math.max(x0, x1) + 1, bend, 2, color);
			Paint.line(x1, bend, x1, y1, 2, color);
		}
		for (Catalog.Node node : s.catalog.tree)
		{
			int level = book.tree(node.id);
			boolean open = node.needs.isEmpty() || book.tree(node.needs) > 0;
			boolean full = level >= node.max;
			int cost = node.price(level);
			boolean can = open && !full && s.shown.scales >= cost;
			float x = x(node), y = y(node);
			boolean hover = s.over(x - 31, y - 14, 62, 39);
			if (can) Paint.sprite("ui/glow", x, y, 64, 64, .75f + .06f * (float) Math.sin(s.now / 240.0 + x), .75f, 0, 0x88FFC23A);
			Paint.sprite(full ? "ui/node_max" : level > 0 ? "ui/node_on" : "ui/node", x, y, 26, 26, hover ? 1.15f : 1, hover ? 1.15f : 1, 0, open ? Paint.WHITE : 0xFF7A7068);
			int rows = Math.round(Paint.rows(node.name, 62, .67f));
			Paint.rect(x - 30, y + 13, 60, rows * 7 + 1, 0xE61E1512);
			Paint.wrap(node.name, x, y + 14, 62, .67f, full ? Paint.GOLD : open ? Paint.CREAM : 0xFF7A7068, .5f, true);
			if (!full && open) Paint.text(String.valueOf(cost), x + 15, y - 9, .67f, can ? Paint.GOLD : 0xFFD06050);
			if (!full && node.max > 1 && level > 0) Paint.right(level + "/" + node.max, x + 23, y + 4, .67f, Paint.CREAM);
			if (hover) s.tooltip(node.name + (node.max > 1 ? "  " + level + "/" + node.max : ""), full ? Paint.GOLD : Paint.CREAM, node.text + (node.max > 1 ? " per level." : "."), full ? "Highest level." : !open ? "Get " + s.catalog.node(node.needs).name + " first." : cost + (cost == 1 ? " Golden Scale" : " Golden Scales"));
			if (can) s.hit(x - 31, y - 14, 62, 39, () -> {
				Noise.EYE.play(1.2f);
				s.dust.sparks(x, y, 16, 90, Paint.GOLD);
				s.send("tree", "id", node.id);
			});
		}
	}

	private static float x(Catalog.Node node)
	{
		return LEFT + 34 + node.col * 65;
	}

	private static float y(Catalog.Node node)
	{
		return TOP + 30 + node.row * 43;
	}

	private void talismans()
	{
		Book book = s.book();
		int known = 0;
		for (Catalog.Talisman talisman : s.catalog.talismans) if (book.known.contains(talisman.id)) known++;
		Paint.text(known + " of " + s.catalog.talismans.size() + " unlocked", 26, 41, 1, Paint.CREAM);
		for (int i = 0; i < s.catalog.tiers.size(); i++)
		{
			int index = i;
			String name = s.catalog.tiers.get(i);
			float x = 182 + i * 62;
			boolean on = tier < 0 || tier == i;
			Paint.nine("ui/plate", 24, 5, x, 36, 60, 16, on ? Paint.WHITE : 0xFF6A625C);
			Paint.center(name, x + 30, 41, .67f, on ? Paint.TIER[i] : Paint.MUTED);
			s.hit(x, 36, 60, 16, () -> tier = tier == index ? -1 : index);
		}
		int at = 0;
		for (Catalog.Talisman talisman : s.catalog.talismans)
		{
			if (tier >= 0 && talisman.tier != tier) continue;
			float x = 26 + at % 19 * 31;
			float y = 58 + at / 19 * 33;
			at++;
			boolean have = book.known.contains(talisman.id);
			boolean cursed = talisman.tier == 5 + 1;
			boolean reach = talisman.from <= s.shown.stage;
			boolean hover = s.over(x, y, 30, 32);
			Paint.sprite(hover ? "ui/slot_hot" : "ui/slot", x + 15, y + 15, 36, 36, .83f, .83f, 0, have || cursed && reach ? Paint.WHITE : 0xFF8A827A);
			Paint.icon(talisman.id, x + 3, y + 3, 24, have || cursed && reach ? Paint.WHITE : reach ? 0xFF2A2420 : 0xFF120E0C);
			if (have) Paint.rect(x + 6, y + 27, 18, 1.4f, Paint.TIER[talisman.tier]);
			if (!hover) continue;
			String where = have ? "The shop can sell it, for " + s.catalog.prices[talisman.tier] + " Fragments." : cursed ? "Cursed. The shop sells one now and then." : reach ? "Not unlocked. Every Eye you earn lets you unlock one of three." : "From Prestige " + (talisman.from - 1) + ".";
			s.tooltip(talisman.name, Paint.TIER[talisman.tier], s.catalog.tiers.get(talisman.tier), talisman.text, talisman.family.isEmpty() ? "" : talisman.family + " family.", where);
		}
	}

	private void feats()
	{
		Book book = s.book();
		List<Catalog.Feat> list = new ArrayList<>();
		int done = 0;
		for (Catalog.Feat feat : s.catalog.feats) if (!book.feats.contains(feat.id)) list.add(feat);
		list.sort((a, b) -> Double.compare(part(b), part(a)));
		for (Catalog.Feat feat : s.catalog.feats) if (book.feats.contains(feat.id)) { list.add(feat); done++; }
		Paint.text(done + " of " + s.catalog.feats.size() + " done", 26, 41, 1, Paint.CREAM);
		Paint.right("Closest ones first", 614, 42, .67f, Paint.MUTED);
		int rows = (list.size() + 1) / 2;
		scroll = Math.min(scroll, Math.max(0, rows * 30 - 272));
		Paint.clip(20, 56, 600, 274);
		for (int i = 0; i < list.size(); i++)
		{
			Catalog.Feat feat = list.get(i);
			float x = 24 + i % 2 * 298;
			float y = 58 + i / 2 * 30 - shownScroll;
			if (y < 26 || y > 332) continue;
			boolean have = book.feats.contains(feat.id);
			Paint.nine("ui/plate", 24, 5, x, y, 292, 28, have ? 0xFFFFE9B0 : Paint.WHITE);
			Paint.icon(have ? "check" : "question", x + 6, y + 6, 16, have ? Paint.WHITE : 0xFF8A8078);
			Paint.text(feat.name, x + 28, y + 5, 1, have ? Paint.GOLD : Paint.CREAM);
			Paint.fit(feat.text, x + 28, y + 16, 190, .67f, Paint.MUTED, 0, true);
			Paint.icon("scale", x + 270, y + 7, 14);
			Paint.right(String.valueOf(feat.scales), x + 268, y + 10, 1, Paint.GOLD);
			if (have) continue;
			Paint.rect(x + 196, y + 8, 50, 4, 0xFF1A120C);
			Paint.rect(x + 196, y + 8, (float) (50 * part(feat)), 4, 0xFFE9A92E);
			Paint.center(count(book.count(feat.key)) + "/" + count(feat.goal), x + 221, y + 15, .67f, Paint.MUTED);
		}
		Paint.unclip();
		bar(rows * 30, 272);
	}

	private void bar(float whole, float window)
	{
		if (whole <= window) return;
		float h = window * window / whole;
		Paint.rect(617, 58, 3, window, 0xFF1A120C);
		Paint.rect(617, 58 + (window - h) * shownScroll / (whole - window), 3, h, 0xFFB07A2C);
	}

	private static String count(long value)
	{
		return value < 10_000 ? String.valueOf(value) : Paint.money(value);
	}

	private double part(Catalog.Feat feat)
	{
		return Math.min(1, s.book().count(feat.key) / (double) feat.goal);
	}

	private void numbers()
	{
		Book book = s.book();
		Paint.text("Collections", 26, 41, 1, 0xFFFFD98A);
		for (int i = 0; i < 8; i++)
		{
			Catalog.Symbol symbol = s.catalog.symbols.get(i);
			float y = 54 + i * 34;
			long lines = book.count("line_" + i);
			int level = s.catalog.collected(i, lines);
			Paint.icon(s.reel(i), 24, y - 1, 32);
			Paint.fit(symbol.name, 58, y + 3, 100, 1, Machine.TONE[i], 0, true);
			Paint.text("Worth " + Paint.number(s.shown.worth[i]), 58, y + 14, .67f, Paint.CREAM);
			Paint.right("Level " + level, 212, y + 4, .67f, Paint.MUTED);
			boolean full = level >= s.catalog.collection.length;
			double from = level == 0 ? 0 : s.catalog.collection[level - 1] * s.catalog.scarce[i];
			double to = full ? 1 : s.catalog.collection[level] * s.catalog.scarce[i];
			Paint.rect(58, y + 23, 154, 4, 0xFF1A120C);
			Paint.rect(58, y + 23, full ? 154 : (float) (154 * Math.clamp((lines - from) / (to - from), 0, 1)), 4, Machine.TONE[i]);
			if (s.over(22, y, 192, 32)) s.tooltip(symbol.name, Machine.TONE[i], String.format(Locale.ROOT, "%,d lines paid. ", lines) + (full ? "That's the last level." : String.format(Locale.ROOT, "Next level at %,d.", Math.round(to))), "Every level makes it worth 8% more forever.");
		}
		Paint.text("Tickets", 232, 41, 1, 0xFFFFD98A);
		int row = 0;
		for (Catalog.Ticket ticket : s.catalog.tickets)
		{
			if (ticket.id.equals("last_eye")) continue;
			float y = 54 + row++ * 27.2f;
			boolean open = ticket.from <= s.shown.stage;
			long count = book.count("tickets_" + ticket.id);
			int level = Catalog.level(s.catalog.mastery, count);
			Paint.sprite("ticket/" + ticket.id + "_small", 249, y + 12, 44, 30, .77f, .77f, 0, open ? Paint.WHITE : 0xFF2A2420);
			Paint.fit(open ? ticket.name : "From Prestige " + (ticket.from - 1), 272, y + 3, 96, 1, open ? Paint.CREAM : Paint.MUTED, 0, true);
			if (!open) continue;
			Paint.right("Level " + level, 412, y + 4, .67f, Paint.MUTED);
			boolean full = level >= s.catalog.mastery.length;
			double from = level == 0 ? 0 : s.catalog.mastery[level - 1];
			double to = full ? 1 : s.catalog.mastery[level];
			Paint.rect(272, y + 16, 140, 4, 0xFF1A120C);
			Paint.rect(272, y + 16, full ? 140 : (float) (140 * Math.clamp((count - from) / (to - from), 0, 1)), 4, 0xFFE9A92E);
			if (s.over(230, y, 184, 26)) s.tooltip(ticket.name, 0xFFFFD98A, String.format(Locale.ROOT, "%,d scratched. ", count) + (full ? "That's the last level." : String.format(Locale.ROOT, "Next level at %,d.", (long) to)), "Every level pays 5% more and makes 1% more of them gold.");
		}
		Paint.text("You", 432, 41, 1, 0xFFFFD98A);
		Snap state = s.shown;
		String[][] rows = {
				{"Prestige", String.valueOf(state.prestige)},
				{"Time played", state.playedMs / 3_600_000 + "h " + state.playedMs / 60_000 % 60 + "m"},
				{"Nights finished", String.valueOf(state.nightsTotal)},
				{"Pulls", String.format(Locale.ROOT, "%,d", book.count("pulls"))},
				{"Tickets", String.format(Locale.ROOT, "%,d", state.scratched)},
				{"Falls", String.valueOf(state.falls)},
				{"Biggest win", Paint.money(state.biggestWin)},
				{"Jackpots", String.format(Locale.ROOT, "%,d", book.count("jackpots"))},
				{"Full Hoards", String.valueOf(book.count("pattern_7"))},
				{"Longest streak", String.valueOf(book.count("streak"))},
				{"Necron's Handles", String.valueOf(book.count("handle"))},
				{"Golden Scales ever", String.valueOf(state.scalesEver)}};
		for (int i = 0; i < rows.length; i++)
		{
			float y = 55 + i * 12;
			if (i % 2 == 0) Paint.rect(428, y - 2, 186, 12, 0x22FFFFFF);
			Paint.text(rows[i][0], 432, y, 1, Paint.MUTED);
			Paint.right(rows[i][1], 610, y, 1, Paint.CREAM);
		}
		Paint.text("What lines pay", 432, 208, 1, 0xFFFFD98A);
		for (int i = 0; i < 8; i++)
		{
			float y = 222 + i * 12;
			Paint.text(s.catalog.patterns.get(i).name, 432, y, .67f, Paint.MUTED);
			Paint.right("x" + Paint.number(s.catalog.patterns.get(i).pays), 500, y, .67f, Paint.CREAM);
		}
		Paint.wrap("A line pays what the symbol is worth times its shape, then mult multiplies the win.", 512, 222, 102, .67f, Paint.MUTED, 0, true);
	}

	private void loadout()
	{
		Paint.text("Weapons", 26, 41, 1, 0xFFFFD98A);
		if (s.shown.holsters > 1) for (int i = 0; i < 2; i++)
		{
			int which = i;
			s.button(i == 0 ? "First weapon" : "Second weapon", 90 + i * 98, 34, 94, slot != i, () -> slot = which);
		}
		else slot = 0;
		for (int i = 0; i < s.catalog.weapons.size(); i++)
		{
			Catalog.Weapon weapon = s.catalog.weapons.get(i);
			float x = 24 + i * 119;
			boolean open = weapon.from <= s.shown.stage && !s.shown.weapons.getFirst().isEmpty();
			boolean on = s.shown.weapons.contains(weapon.id);
			boolean hover = open && s.over(x, 58, 114, 128);
			Paint.nine(on ? "ui/panel" : "ui/plate", on ? 48 : 24, on ? 8 : 5, x, 58, 114, 128, hover || on ? Paint.WHITE : 0xFFC8C0B8);
			Paint.icon(weapon.id, x + 41, 66, 32, open ? Paint.WHITE : 0xFF120E0C);
			Paint.fit(open ? weapon.name : "From Prestige " + (weapon.from <= 1 ? 1 : weapon.from - 1), x + 57, 102, 104, 1, on ? Paint.GOLD : open ? Paint.CREAM : Paint.MUTED, .5f, true);
			if (!open) continue;
			Paint.center("Uses " + s.shown.cost.getOrDefault(weapon.id, 0) + " mana", x + 57, 114, .67f, 0xFF6FB7FF);
			Paint.wrap(weapon.text, x + 57, 126, 100, .67f, Paint.CREAM, .5f, true);
			if (on) Paint.center("Equipped", x + 57, 173, .67f, Paint.GREEN);
			else s.hit(x, 58, 114, 128, () -> { Noise.SWING.play(1.4f); s.send("equip", "slot", slot, "id", weapon.id); });
		}
		Paint.text("Pets", 26, 196, 1, 0xFFFFD98A);
		for (int i = 0; i < s.catalog.pets.size(); i++)
		{
			Catalog.Pet pet = s.catalog.pets.get(i);
			float x = 24 + i * 149;
			boolean open = pet.from <= s.shown.stage;
			boolean on = pet.id.equals(s.shown.pet);
			boolean hover = open && s.over(x, 210, 143, 114);
			Paint.nine(on ? "ui/panel" : "ui/plate", on ? 48 : 24, on ? 8 : 5, x, 210, 143, 114, hover || on ? Paint.WHITE : 0xFFC8C0B8);
			Paint.icon("pet_" + pet.id, x + 55, 218, 32, open ? Paint.WHITE : 0xFF120E0C);
			int level = s.book().petLevel(pet.id);
			Paint.fit(open ? pet.name : "From Prestige " + (pet.from - 1), x + 71, 254, 130, 1, on ? Paint.GOLD : open ? Paint.CREAM : Paint.MUTED, .5f, true);
			if (!open) continue;
			Paint.wrap(s.petText(pet, level), x + 71, 266, 126, .67f, Paint.CREAM, .5f, true);
			Paint.rect(x + 14, 304, 114, 4, 0xFF1A120C);
			Paint.rect(x + 14, 304, 114 * s.book().petProgress(pet.id), 4, Paint.GREEN);
			Paint.center("Level " + level, x + 71, 311, .67f, Paint.MUTED);
			if (!on) s.hit(x, 210, 143, 114, () -> { Noise.GOOD.play(); s.send("pet", "id", pet.id); });
		}
	}

	private void guide()
	{
		for (int i = 0; i < PAGES.length; i++)
		{
			int index = i;
			float y = 35 + i * 24;
			boolean on = page == i;
			boolean hover = s.over(22, y, 116, 22);
			Paint.nine("ui/plate", 24, 5, 22, y, 116, 22, on || hover ? Paint.WHITE : 0xFFA89C90);
			Paint.text(PAGES[i], 30, y + 7, 1, on ? Paint.GOLD : Paint.CREAM);
			s.hit(22, y, 116, 22, () -> { page = index; Noise.CARD.play(1.2f); });
		}
		if (page < PAGES.length - 1) s.button("Next", 22, 308, 116, true, () -> { page++; Noise.CARD.play(1.2f); });
		Paint.rect(144, 36, 1, 292, 0x44FFE0A0);
		Paint.text(PAGES[page], 154, 37, 1.67f, 0xFFFFD98A);
		at = 58;
		Snap state = s.shown;
		Catalog c = s.catalog;
		String grows = Paint.number(state.interest * 100) + "%";
		switch (page)
		{
			case HOW -> {
				entry("reel", "1. Make coins", "Pull the lever and scratch tickets. Three of the same symbol in a line pays. One candle is " + c.notches + " pulls.");
				entry("bank", "2. Pay the debt", "You owe the dragon coins and have three candles to make them. Pay as soon as you have enough. Pulls you didn't use turn into Fragments.");
				entry("ender_artifact", "3. Get stronger", "Spend coins in the Coin Shop to make symbols pay more. Spend Fragments on Talismans, which add bonuses to every pull.");
				entry("scale", "4. Finish the Night", "Six debts make a Night, about ten minutes. It pays Golden Scales, and coins you have left turn into more of them. They buy upgrades you keep forever.");
				entry("summoning_eye", "5. Prestige", "Nights earn Eyes, and a Night without a fall counts as two. Eight Eyes take you to the next Prestige, which unlocks something new.");
				entry("star", "The end", "Prestige 10. It takes over 100 hours, and all you get is a hat called The Sunk Cost. Nothing in here costs real money or touches your other profiles.");
				if (first) s.button("Start playing", 330, 300, 130, true, () -> s.over = HoardScreen.Over.NONE);
			}
			case 1 -> machine(state);
			case 2 -> {
				entry("coin", "Purse", "Your coins. They count for the debt, and they pay for tickets and the Coin Shop.");
				entry("coins", "Coin Shop", "Click Spend or press C. Level up a symbol and it pays more until the Night is over. Every " + c.doubles + "th level doubles it, and after every candle one of them is half price. It also sells double pay, sure hits, more pulls and one contract for every candle.");
				entry("bank", "Bank", "When a candle goes out you can bank coins. They grow " + grows + " with every candle and count for the debt. You can't take them out again.");
				entry("candle", "Candle", "One candle is " + c.notches + " pulls, and only pulling burns it. You get " + c.candlePays + " Fragments when it goes out.");
				entry("gavel", "Debt", "Pay with P or the button under the sign as soon as your purse and bank hold enough. After the third candle you have to. Coins left over stay in your purse.");
				entry("check", "Pay now or wait?", "Paying gives " + c.debtPays + " Fragments, and 1 more for every " + c.sparePulls + " pulls you have left. Keep pulling if you would rather have more coins.");
				entry("skull", "If you're short", "You fall. You lose the coins you made for this debt and try it again with three new candles. The debt gets smaller, you get some Fragments, and you keep your Talismans.");
			}
			case 3 -> tickets(state);
			case 4 -> tables(state);
			case 5 -> {
				entry("ender_artifact", "What they do", "They work on every pull, from left to right. +5 mult adds 5 to the number your win is multiplied by, and x2 doubles that number. So put the x ones last. Drag to move them.");
				entry(s.fragment(), "Buying them", "The shop sells them for Dragon Fragments. It has new ones after every candle and debt, or you can pay for new stock.");
				entry("star", "Levels", "Buy one you already wear and it levels up. Level 2 does twice as much, level 3 three times. The shop shows the ones you wear more often.");
				entry("endstone_talisman", "Families", "Endstone, Ender, Zombie and so on. Every other Talisman of its family makes one " + Math.round(c.familyPays * 100) + "% stronger.");
				entry("coin", "Swapping and selling", "When your slots are full, a new one replaces one you pick. You get " + (s.book().tree("pawn") > 0 ? "three quarters" : "half") + " of its Fragments back. Click one you wear to sell it.");
				entry("summoning_eye", "New ones", "You start every Night with none. Every Eye lets you unlock one of three, and from then on the shop can sell it. " + s.book().known.size() + " of " + c.talismans.size() + " so far.");
			}
			case 6 -> weapons(state);
			case 7 -> {
				entry("bell", "Jackpots", "Win half the debt at once. You get a Golden Scale, and every pull pays " + Paint.number(c.jackpotPays * 100) + "% more until the Night is over. Bigger wins count up to five times.");
				entry("heat", "Heat", "The bar next to the candle. Winning lines heat it up, and the hotter it is the more everything pays. After " + c.cold + " losing pulls in a row, the next one always wins.");
				entry("golden_dragon", "The dragon's rule", "Every Night has a different dragon with his own rule. Put the mouse on him to read it. The Fragments on the reels are his, and they do something else for every dragon.");
				entry("gavel", "Contracts", "You pick one after most debts, and the Coin Shop sells one for every candle. They last until the Night is over. They are the small icons in the top left.");
				entry("wheel", "The wheel and special candles", "The third debt of a Night gives you a free spin. Some candles have a bonus, and you see it at the top right.");
				entry("pet_wolf", "Pets", "From Prestige 2. They level up while you pull, and you keep them. Pick one under Loadout.");
				entry("star", "Collections and feats", "Every symbol and every ticket levels up the more you use it. Feats pay Golden Scales. You keep all of it.");
			}
			case 8 -> nights(state);
			case PRESTIGE -> prestige(state);
			default -> prices(state);
		}
	}

	private void entry(String icon, String title, String text)
	{
		Paint.icon(icon, 154, at, 22);
		Paint.text(title, 184, at + 1, 1, Paint.GOLD);
		at = Math.max(at + 26, Paint.wrap(text, 184, at + 12, 424, 1, Paint.CREAM, 0, true)) + 5;
	}

	private void machine(Snap state)
	{
		Paint.wrap("Pulling is free. You win when the same symbol lines up in one of these shapes. The number is how many times better it pays than a Row of 3.", 154, 58, 456, 1, Paint.CREAM, 0, true);
		for (int i = 0; i < SHAPES.length; i++)
		{
			float x = 154 + i % 4 * 116;
			float y = 90 + i / 4 * 58;
			Paint.nine("ui/plate", 24, 5, x, y, 110, 53, Paint.WHITE);
			for (int cell = 0; cell < 15; cell++) Paint.rect(x + 8 + cell % 5 * 9, y + 8 + cell / 5 * 9, 8, 8, 0xFF1A120C);
			for (int cell : SHAPES[i]) Paint.rect(x + 8 + cell % 5 * 9, y + 8 + cell / 5 * 9, 8, 8, Paint.GOLD);
			Paint.text("x" + Paint.number(s.catalog.patterns.get(i).pays), x + 60, y + 15, 1.67f, Paint.GOLD);
			Paint.text(s.catalog.patterns.get(i).name, x + 8, y + 40, .67f, Paint.CREAM);
		}
		Paint.text("What a Row of 3 pays right now", 154, 212, 1, 0xFFFFD98A);
		for (int i = 0; i < 8; i++)
		{
			float x = 154 + i % 4 * 116;
			float y = 226 + i / 4 * 34;
			Paint.icon(s.reel(i), x - 2, y - 1, 32);
			Paint.fit(s.name(i), x + 32, y + 5, 82, 1, Machine.TONE[i], 0, true);
			Paint.text(Paint.money(state.worth[i] * s.catalog.base) + " coins", x + 32, y + 16, 1, Paint.CREAM);
		}
		Paint.wrap("Talismans and heat multiply all of this. Upgrades from the Coin Shop are already counted.", 154, 300, 456, 1, Paint.MUTED, 0, true);
	}

	private void tickets(Snap state)
	{
		entry("coin", "How to scratch", "Click a ticket on the right of the table to buy it. Then hold the left mouse button and rub the silver off.");
		entry(s.fragment(), "What they pay", "Coins, and usually a Dragon Fragment too. Gold tickets pay five times as much and drop twice the Fragments.");
		entry("clock", "What they cost", "Each one costs more than the last, until the next candle. They don't burn the candle.");
		int i = 0;
		for (Catalog.Ticket ticket : s.catalog.tickets)
		{
			if (ticket.id.equals("last_eye")) continue;
			float x = 154 + i % 2 * 232;
			float y = at + 3 + i / 2 * 30;
			i++;
			boolean open = ticket.from <= state.stage;
			Paint.sprite("ticket/" + ticket.id + "_small", x + 19, y + 13, 44, 30, .84f, .84f, 0, open ? Paint.WHITE : 0xFF4A4440);
			Paint.text(ticket.name, x + 42, y, 1, open ? Paint.CREAM : Paint.MUTED);
			Paint.wrap(open ? ticket.text : "From Prestige " + (ticket.from - 1) + ".", x + 42, y + 11, 184, .67f, open ? 0xFFD8C8A4 : Paint.MUTED, 0, true);
		}
	}

	private void tables(Snap state)
	{
		entry("token", "Tokens", "You find one about every " + s.catalog.tokenEvery + " pulls, and the Coin Shop sells them. You can hold " + s.catalog.tokenCap + ". One Token is one game. The Play button is next to the lever.");
		entry("coin", "Betting", "You pick one of two tables, then bet 5%, 10% or 25% of the debt, or your whole purse. A win also gives you a Fragment and 20 mana.");
		for (Catalog.Game table : s.catalog.tables)
		{
			boolean open = table.from <= state.stage;
			Paint.nine("ui/plate", 24, 5, 154, at, 456, 35, open ? Paint.WHITE : 0xFFA09890);
			Paint.sprite("games/door_" + table.id, 174, at + 17, 48, 48, Paint.crisp(.67f), Paint.crisp(.67f), 0, open ? Paint.WHITE : 0xFF3A3430);
			Paint.text(table.name, 198, at + 6, 1, open ? Paint.GOLD : Paint.MUTED);
			Paint.wrap(open ? table.text : "From Prestige " + (table.from - 1) + ".", 198, at + 17, 404, .67f, Paint.CREAM, 0, true);
			at += 38;
		}
	}

	private void weapons(Snap state)
	{
		entry("mana", "Mana", "Every pull gives you some, and a winning pull gives up to three times as much. The blue bar in the bottom left shows how much you have.");
		entry(state.weapons.getFirst().isEmpty() ? "aspect_of_the_end" : state.weapons.getFirst(), "Using your weapon", "When its slot lights up, press Q or click it. Then do what the box on the right says. With the Aspect of the End you can press Q twice for the best swap. Right click cancels, and that costs nothing.");
		for (Catalog.Weapon weapon : s.catalog.weapons)
		{
			boolean open = weapon.from <= state.stage;
			Paint.nine("ui/plate", 24, 5, 154, at, 456, 31, open ? Paint.WHITE : 0xFFA09890);
			Paint.icon(weapon.id, 160, at + 4, 23, open ? Paint.WHITE : 0xFF3A3430);
			Paint.text(weapon.name, 190, at + 5, 1, open ? Paint.GOLD : Paint.MUTED);
			Paint.right(open ? state.cost.getOrDefault(weapon.id, 0) + " mana" : "From Prestige " + (weapon.from - 1), 602, at + 5, 1, open ? 0xFF8CC8FF : Paint.MUTED);
			Paint.fit(weapon.text, 190, at + 17, 412, 1, Paint.CREAM, 0, true);
			at += 33;
		}
		Paint.text("You can change weapons under Loadout, between candles.", 154, at + 3, .67f, Paint.MUTED);
	}

	private void nights(Snap state)
	{
		Paint.wrap("A Night is six debts in a row, and each one is bigger than the last.", 154, 58, 456, 1, Paint.CREAM, 0, true);
		String[] after = {"Contract", "Contract", "Wheel", "Contract", "Contract", "Golden Scales"};
		String[] icons = {"gavel", "gavel", "wheel", "gavel", "gavel", "scale"};
		for (int i = 0; i < 6; i++)
		{
			float x = 154 + i * 77;
			boolean on = state.debt == i && !state.phase.equals("gate");
			Paint.nine("ui/plate", 24, 5, x, 74, 71, 54, on ? Paint.WHITE : 0xFFC8C0B8);
			if (on) Paint.outline(x, 74, 71, 54, 1.4f, Paint.GOLD);
			Paint.center("Debt " + (i + 1), x + 35.5f, 80, 1, on ? Paint.GOLD : Paint.CREAM);
			Paint.icon(icons[i], x + 25, 91, 21);
			Paint.center(after[i], x + 35.5f, 116, .67f, Paint.CREAM);
		}
		at = 138;
		int stage = state.nightsNeeded;
		entry("scale", "What a Night pays", 2 + state.stage / 3 + " Golden Scales, and one more if you never fell. The coins you have left buy as many as they can. Then you scratch a free ticket that pays Golden Scales too.");
		entry("summoning_eye", "Eyes", "At your Prestige it takes " + stage + " Nights to earn an Eye, and a Night without a fall counts as two. Eight Eyes open the next Prestige. You have " + state.eyes + ". If you play very fast, there is also a minimum time per Eye.");
		entry("cross", "What ends with the Night", "Coins, Fragments, Talismans, contracts and Coin Shop upgrades. You start the next Night from zero.");
		entry("check", "What you keep", "Eyes, Golden Scales, upgrades, weapons, pets, collections, ticket levels, feats, and every Talisman the shop has learned to sell.");
	}

	private void prestige(Snap state)
	{
		int nights = Math.max(1, (8 - state.eyes) * state.nightsNeeded - state.nights);
		String until = state.asleep ? "There is a minimum time per Eye, so it takes a bit longer." : nights + (nights == 1 ? " Night" : " Nights") + " at most until Prestige " + (state.prestige + 1) + ".";
		String next = state.awarded ? "You're done. There is nothing after Prestige 10." : "You are Prestige " + state.prestige + " with " + state.eyes + " of 8 Eyes. " + until;
		Paint.text(next, 154, 57, 1, 0xFF8FE8C8);
		Paint.text("You only lose the Eyes. You get 10 Golden Scales and what's listed here.", 154, 69, .67f, Paint.CREAM);
		Paint.text("Unlocks", 292, 80, .67f, Paint.MUTED);
		Paint.right("Nights at most", 610, 80, .67f, Paint.MUTED);
		for (int i = 0; i < 10; i++)
		{
			Catalog.Stage stage = s.catalog.stage(i + 1);
			float y = 89 + i * 18.4f;
			boolean here = state.prestige == i;
			boolean done = state.prestige > i;
			boolean hover = s.over(152, y, 460, 18);
			Paint.rect(152, y, 460, 17.4f, here ? 0x55FFC23A : hover ? 0x33FFFFFF : 0x1EFFFFFF);
			Paint.text(String.valueOf(i), 158, y + 5, 1, here ? Paint.GOLD : done ? Paint.GREEN : Paint.CREAM);
			Paint.fit(stage.name, 170, y + 5, 116, 1, here ? Paint.GOLD : done ? Paint.GREEN : Paint.CREAM, 0, true);
			Catalog.Ticket ticket = s.catalog.ticket(stage.ticket);
			if (ticket != null)
			{
				Paint.sprite("ticket/" + ticket.id + "_small", 303, y + 8.7f, 44, 30, .5f, .5f, 0, Paint.WHITE);
				Paint.fit(ticket.from == i + 1 ? ticket.name : "All tickets gold", 318, y + 5, 92, 1, Paint.CREAM, 0, true);
			}
			String toy = toy(stage);
			Catalog.Ticket second = s.catalog.ticket(stage.toy);
			if (second != null) Paint.sprite("ticket/" + second.id + "_small", 425, y + 8.7f, 44, 30, .5f, .5f, 0, Paint.WHITE);
			else Paint.icon(s.catalog.pet(stage.toy) == null ? stage.toy : "pet_" + stage.toy, 417, y + 1, 15);
			Paint.fit(toy, 440, y + 5, 130, 1, Paint.CREAM, 0, true);
			Paint.right(String.valueOf(stage.nights * 8), 606, y + 5, 1, Paint.MUTED);
			if (hover) s.tooltip("Prestige " + i + ": " + stage.name, Paint.GOLD, "New rule: " + stage.rule, ticket == null || ticket.from != i + 1 ? "" : ticket.name + ": " + ticket.text, toyText(stage));
		}
		Paint.rect(152, 274, 460, 17.4f, state.awarded ? 0x55FFC23A : 0x33B24CFF);
		Paint.text("10", 156, 279, 1, Paint.GOLD);
		Paint.text("The Sunk Cost", 170, 279, 1, Paint.GOLD);
		Paint.text("A hat for every profile you own. It does nothing.", 292, 279, 1, Paint.CREAM);
		Paint.icon("check", 154, 297, 11);
		Paint.wrap("You keep your Golden Scales, upgrades, weapons, pets, collections, ticket levels, feats and every Talisman the shop can sell.", 170, 297, 440, .67f, Paint.CREAM, 0, true);
		Paint.icon("cross", 154, 313, 11);
		Paint.text("You start again with 0 Eyes, and the debts are bigger.", 170, 316, .67f, Paint.CREAM);
	}

	String toy(Catalog.Stage stage)
	{
		if (s.catalog.pet(stage.toy) != null) return stage.toy.equals("WOLF") ? "Wolf and Sheep pets" : s.catalog.pet(stage.toy).name + " pet";
		if (s.catalog.weapon(stage.toy) != null) return s.catalog.weapon(stage.toy).name;
		if (s.catalog.ticket(stage.toy) != null) return s.catalog.ticket(stage.toy).name;
		return s.catalog.talisman(stage.toy) == null ? "" : s.catalog.talisman(stage.toy).name;
	}

	private String toyText(Catalog.Stage stage)
	{
		Catalog.Pet pet = s.catalog.pet(stage.toy);
		Catalog.Thing thing = pet != null ? null : s.catalog.weapon(stage.toy) != null ? s.catalog.weapon(stage.toy) : s.catalog.ticket(stage.toy) != null ? s.catalog.ticket(stage.toy) : s.catalog.talisman(stage.toy);
		return toy(stage) + ": " + (pet != null ? s.petText(pet, s.book().petLevel(pet.id)) : thing == null ? "" : thing.text);
	}

	private void prices(Snap state)
	{
		Paint.text("Scratch tickets, in coins", 154, 58, 1, Paint.GOLD);
		int row = 0;
		for (Catalog.Ticket ticket : s.catalog.tickets)
		{
			if (ticket.id.equals("last_eye")) continue;
			float y = 71 + row++ * 21;
			double price = -1;
			for (JsonArray offer : state.tickets) if (offer.get(0).getAsString().equals(ticket.id)) price = offer.get(1).getAsDouble();
			boolean open = ticket.from <= state.stage;
			Paint.sprite("ticket/" + ticket.id + "_small", 167, y + 9, 44, 30, .6f, .6f, 0, open ? Paint.WHITE : 0xFF4A4440);
			Paint.fit(ticket.name, 184, y + 5, 92, 1, open ? Paint.CREAM : Paint.MUTED, 0, true);
			Paint.right(!open ? "Prestige " + (ticket.from - 1) : price < 0 ? "-" : Paint.money(price), 318, open ? y + 5 : y + 6, open ? 1 : .67f, open ? Paint.GOLD : Paint.MUTED);
		}
		Paint.wrap(state.tickets.length == 0 ? "You see the price as soon as a candle is lit." : "The price goes up with each one you buy and drops back with the next candle.", 154, 284, 156, .67f, Paint.MUTED, 0, true);
		Paint.text("Talismans, in Fragments", 334, 58, 1, 0xFFFF8E7E);
		for (int i = 0; i < s.catalog.tiers.size(); i++)
		{
			float y = 75 + i * 15;
			Paint.text(s.catalog.tiers.get(i), 334, y, 1, Paint.TIER[i]);
			Paint.right(String.valueOf(s.catalog.prices[i]), 454, y, 1, Paint.CREAM);
			Paint.icon(s.fragment(), 456, y - 2, 11);
		}
		Paint.text("New stock", 334, 184, 1, Paint.CREAM);
		Paint.right(state.rollPrice == 0 ? "Free" : String.valueOf(state.rollPrice), 454, 184, 1, Paint.CREAM);
		Paint.icon(s.fragment(), 456, 182, 11);
		Paint.wrap("New stock goes up by 1 each time, until the next candle.", 334, 198, 138, .67f, Paint.MUTED, 0, true);
		Paint.text("Upgrades, in Golden Scales", 334, 226, 1, Paint.GOLD);
		Paint.wrap("Every upgrade shows its price next to it. Each level costs more than the one before.", 334, 239, 138, .67f, Paint.CREAM, 0, true);
		Paint.text("Abilities, in mana", 486, 58, 1, 0xFF8CC8FF);
		for (int i = 0; i < s.catalog.weapons.size(); i++)
		{
			Catalog.Weapon weapon = s.catalog.weapons.get(i);
			float y = 72 + i * 20;
			boolean open = weapon.from <= state.stage;
			Paint.icon(weapon.id, 484, y, 15, open ? Paint.WHITE : 0xFF4A4440);
			Paint.fit(weapon.name, 502, y + 4, 95, 1, open ? Paint.CREAM : Paint.MUTED, 0, true);
			Paint.right(String.valueOf(state.cost.getOrDefault(weapon.id, 0)), 612, y + 4, 1, open ? 0xFF8CC8FF : Paint.MUTED);
		}
		Paint.text("Free", 486, 184, 1, Paint.GREEN);
		Paint.wrap("Pulling the lever, contracts, the wheel and the ticket at the end of a Night.", 486, 198, 130, .67f, Paint.CREAM, 0, true);
		Paint.text("Real money", 486, 226, 1, Paint.CREAM);
		Paint.wrap("Never. Nothing in here can be bought or taken out.", 486, 239, 130, .67f, Paint.CREAM, 0, true);
	}
}
