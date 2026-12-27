package dev.zenith.hoard;

import java.util.Arrays;

final class Tables
{
	private static final int ALL_IN = 3;
	private static final int W = 256, H = 160, CARD = 350, PEARL = 1_700, RACE = 6_500, ENTER = 200, HOP = 170;
	private static final int ENTER_KEY = 257, SPACE = 32;
	private static final float MIDDLE = 150;
	private static final String[] SUITS = {"eye", "pearl", "crystal", "fragment"};
	private static final int[] INKS = {0xFF5A2A9A, 0xFF17685A, 0xFFA82C60, 0xFFB03020};
	private static final String[] RANKS = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"};

	private final HoardScreen s;
	private final long[] mineAt = new long[12], theirsAt = new long[12], tileAt = new long[25];
	private final int[] landed = new int[9];
	private Snap.Table table;
	private double[] oldPay;
	private double oldWon;
	private long openAt, restAt, flipAt, dropAt = -100_000, raceAt, ranFrom, shutAt, resultAt;
	private int favorite, lead = -1;
	private boolean again, told;
	private float left, top, size, x, y;

	Tables(HoardScreen screen)
	{
		s = screen;
	}

	boolean active()
	{
		return table != null;
	}

	boolean busy()
	{
		return table != null && s.now < restAt;
	}

	void show(Snap.Table fresh)
	{
		table = null;
		if (fresh == null) return;
		open(fresh);
		Arrays.fill(mineAt, 0);
		Arrays.fill(theirsAt, 0);
		Arrays.fill(tileAt, 0);
		flipAt = shutAt = 0;
		raceAt = s.now - RACE;
		restAt = resultAt = s.now;
		ranFrom = s.now - fresh.ran;
		told = fresh.done;
	}

	private void open(Snap.Table fresh)
	{
		table = fresh;
		openAt = s.now;
		restAt = s.now + 200;
		again = told = false;
		oldPay = fresh.pay;
		oldWon = fresh.won;
		lead = -1;
		dropAt = -100_000;
		Arrays.fill(landed, 0);
		Arrays.fill(tileAt, Long.MAX_VALUE);
	}

	void update(Snap.Table fresh)
	{
		if (fresh == null)
		{
			if (table == null) return;
			table = null;
			if (again && s.tokens() > 0) s.over = HoardScreen.Over.DOORS;
			return;
		}
		if (table == null)
		{
			open(fresh);
			Noise.OPEN.play(1.4f);
			return;
		}
		Snap.Table old = table;
		table = fresh;
		boolean started = old.bet <= 0 && fresh.bet > 0;
		if (started) { Noise.COIN.play(.9f); s.later(90, () -> Noise.COIN.play(1.1f)); }
		switch (fresh.id)
		{
			case "cards" -> cards(old, started);
			case "drop" -> {
				if (fresh.step == old.step) return;
				oldPay = old.pay;
				oldWon = old.won;
				dropAt = s.now;
				restAt = s.now + PEARL + (fresh.done ? 450 : 60);
				Noise.PEN.play(1.4f);
				for (int row = 0; row < 8; row++) { int step = row; s.later(ENTER + row * HOP, () -> Noise.TICK.play(.8f + step * .06f)); }
				double pays = fresh.pay[fresh.pick] / 2;
				s.later(PEARL, () -> {
					landed[fresh.pick]++;
					(pays >= 1 ? Noise.GOOD : pays > 0 ? Noise.REVEAL : Noise.BAD).play(pays >= 2 ? 1.4f : 1);
					if (pays >= 1) spark(pocketX(fresh.pick), 146, pays >= 2 ? 24 : 10, Paint.GOLD);
				});
			}
			case "nest" -> {
				if (fresh.step == old.step && !(fresh.done && !old.done)) return;
				boolean bitten = fresh.done && fresh.won <= 0;
				if (fresh.pick >= 0 && (fresh.step > old.step || bitten)) tileAt[fresh.pick] = s.now;
				restAt = s.now + (fresh.done ? 700 : 90);
				if (bitten) { Noise.SQUISH.play(1.5f); Noise.BUST.play(1.3f); s.machine.shake(s.now, 6); }
				else if (fresh.step > old.step) Noise.REVEAL.play(Noise.note(Math.min(fresh.step + 1, 14)));
				if (fresh.done) for (int i = 0; i < 25; i++) if (tileAt[i] == Long.MAX_VALUE) tileAt[i] = s.now + 260 + i * 12L;
			}
			case "wormhole" -> {
				if (started) { ranFrom = s.now - fresh.ran; Noise.BLINK.play(.7f); }
				if (!fresh.done || old.done) return;
				shutAt = s.now;
				restAt = s.now + 800;
				if (fresh.won > 0) Noise.BLINK.play(1.4f);
				else { Noise.NIHIL.play(1.3f); s.machine.shake(s.now, 5); }
			}
			default -> {
				if (!fresh.done || old.done) return;
				raceAt = s.now;
				lead = -1;
				restAt = s.now + RACE + 150;
				Noise.BELL.play(1.4f);
				Noise.GROWL.play(1.4f);
			}
		}
		if (fresh.done && !old.done) { resultAt = restAt; s.later(restAt - s.now, this::result); }
	}

	private void cards(Snap.Table old, boolean started)
	{
		long at = s.now;
		if (started)
		{
			mineAt[0] = at;
			theirsAt[0] = at + CARD;
			mineAt[1] = at + CARD * 2;
			theirsAt[1] = at + CARD * 3;
			for (int i = 0; i < 4; i++) s.later(i * CARD, Noise.CARD::play);
			at += CARD * 4;
			flipAt = table.done ? at : Long.MAX_VALUE;
			restAt = table.done ? at + 450 : at;
			return;
		}
		if (table.mine.length == old.mine.length && !(table.done && !old.done)) return;
		for (int i = old.mine.length; i < table.mine.length; i++)
		{
			mineAt[i] = at;
			Noise.CARD.play();
			at += CARD;
		}
		if (table.done)
		{
			flipAt = at;
			s.later(at - s.now, () -> Noise.CARD.play(.8f));
			at += CARD;
			for (int i = old.theirs.length; i < table.theirs.length; i++)
			{
				theirsAt[i] = at;
				s.later(at - s.now, Noise.CARD::play);
				at += CARD;
			}
			at += 150;
		}
		restAt = at;
	}

	private void result()
	{
		if (table == null || told) return;
		told = true;
		if (table.prize <= 0) { Noise.BAD.play(); return; }
		if (table.won <= 1) { Noise.COIN.play(); return; }
		s.fanfare(table.won >= 10 ? 8 : table.won >= 3 ? 5 : 3);
		s.dust.coins(320, 200, (int) Math.min(70, 10 + table.won * 5), table.won >= 5 ? 300 : 190);
		if (table.won >= 10) { Noise.BIG.play(); s.flash(0x66FFC23A, 420); }
	}

	private Catalog.Thing kind()
	{
		for (Catalog.Thing kind : s.catalog.tables) if (kind.id.equals(table.id)) return kind;
		return new Catalog.Thing();
	}

	private boolean open()
	{
		return s.now >= restAt && !s.sending();
	}

	private void bet(int index)
	{
		if (!open() || index < 0 || index >= table.bets.length || table.bet > 0) return;
		if (s.shown.purse < table.bets[index] || s.shown.purse < table.bets[0]) { Noise.NO.play(); return; }
		if (index < ALL_IN) favorite = index;
		else Noise.HEART.play();
		s.send("bet", "size", index);
	}

	private void deal(String move, int index)
	{
		if (!open() || table.done) return;
		s.send("deal", "move", move, "i", index);
	}

	private void rise(boolean more)
	{
		if (!open()) return;
		again = more;
		s.send("rise");
		Noise.CARD.play(.8f);
	}

	void key(int key)
	{
		if (!open()) return;
		int digit = key - '1';
		boolean go = key == SPACE || key == ENTER_KEY;
		if (table.done) { if (go) rise(false); return; }
		if (table.bet <= 0)
		{
			if (go) bet(s.shown.purse >= table.bets[favorite] ? favorite : 0);
			else if (digit >= 0 && digit < table.bets.length) bet(digit);
			return;
		}
		switch (table.id)
		{
			case "cards" -> {
				if (key == 'H' || digit == 0) deal("hit", 0);
				else if (key == 'S' || digit == 1) deal("stand", 0);
				else if ((key == 'D' || digit == 2) && canDouble()) deal("double", 0);
			}
			case "drop" -> { if (digit >= 0 && digit < 5) deal("drop", digit); }
			case "nest" -> { if (go && table.step > 0) deal("leave", 0); }
			case "wormhole" -> { if (go && s.now - ranFrom > 300) deal("leave", 0); }
			default -> { if (digit >= 0 && digit < 7) deal("back", digit); }
		}
	}

	private boolean canDouble()
	{
		return table.mine.length == 2 && s.shown.purse >= table.bet;
	}

	private boolean hit(float bx, float by, float w, float h, Runnable click)
	{
		s.hit(left + bx * size, top + by * size, w * size, h * size, click);
		return s.live && x >= bx && x < bx + w && y >= by && y < by + h;
	}

	private void spark(float bx, float by, int count, int color)
	{
		s.dust.sparks(left + bx * size, top + by * size, count, 110, color);
	}

	void draw()
	{
		float in = Paint.ease(Paint.part(s.now, openAt, 240));
		Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF050304, .82f * in));
		float pixels = Paint.pixels;
		size = Math.max(1, Math.round(1.6f * pixels)) / pixels;
		left = 320 - W / 2f * size + s.machine.shakeX(s.now);
		top = MIDDLE - H / 2f * size - (1 - in) * 290;
		x = (s.mx - left) / size;
		y = (s.my - top) / size;
		var pose = Paint.g.pose();
		pose.pushMatrix();
		pose.translate(left, top);
		pose.scale(size, size);
		Paint.pixels = pixels * size;
		Paint.rect(-3, -3, W + 6, H + 6, 0xFF120C0A);
		Paint.rect(-2, -2, W + 4, H + 4, 0xFFB07A2C);
		Paint.rect(-1, -1, W + 2, H + 2, 0xFF3A2614);
		Paint.image("games/" + (table.id.equals("cards") ? "card_table" : table.id + "_board"), 0, 0, W, H);
		switch (table.id)
		{
			case "cards" -> drawCards();
			case "drop" -> drawDrop();
			case "nest" -> drawNest();
			case "wormhole" -> drawWormhole();
			default -> drawRace();
		}
		pose.popMatrix();
		Paint.pixels = pixels;
		panel();
	}

	private void panel()
	{
		Paint.nine("ui/panel", 48, 8, 146, 288, 348, 66, Paint.WHITE);
		Catalog.Thing kind = kind();
		if (table.bet <= 0)
		{
			Paint.center(kind.name, 320, 296, 1, Paint.GOLD);
			Paint.wrap(kind.text, 320, 308, 330, .67f, Paint.CREAM, .5f, true);
			for (int i = 0; i < table.bets.length; i++)
			{
				int index = i;
				boolean all = i == ALL_IN;
				if (s.button(all ? "All in" : "Bet " + Paint.money(table.bets[i]), 155 + i * 84, 326, 78, s.shown.purse >= table.bets[all ? 0 : i], () -> bet(index)) && all) s.tooltip("All in", Paint.GOLD, "Bets the " + Paint.money(s.shown.purse) + " in your purse. Coins in the bank are safe.");
			}
			return;
		}
		if (table.done && s.now >= restAt) { over(); return; }
		String stake = "You bet " + Paint.money(table.bet);
		switch (table.id)
		{
			case "cards" -> {
				Paint.center(stake + ". Closest to 21 wins. You win ties.", 320, 298, .67f, Paint.CREAM);
				boolean on = open() && !table.done;
				s.button("Hit", 160, 314, 100, on, () -> deal("hit", 0));
				s.button("Stand", 270, 314, 100, on, () -> deal("stand", 0));
				s.button("Double", 380, 314, 100, on && canDouble(), () -> deal("double", 0));
				Paint.center("Double puts in another " + Paint.money(table.done ? table.bet / 2 : table.bet) + " and deals you one last card.", 320, 339, .67f, Paint.MUTED);
			}
			case "drop" -> {
				Paint.center(open() ? "Pearl " + (table.step + 1) + " of 3. Click a hole at the top." : "Pearl " + table.step + " of 3", 320, 300, 1, Paint.CREAM);
				Paint.center(stake + ". So far you get " + Paint.money((falling() ? oldWon : table.won) * table.bet) + ".", 320, 318, .67f, Paint.MUTED);
				Paint.center("A pocket pays double the second time.", 320, 330, .67f, Paint.MUTED);
			}
			case "nest" -> {
				Paint.center(table.step == 0 ? "Click a tile." : "The next safe tile makes it " + Paint.money(table.next * table.bet) + ".", 320, 298, .67f, Paint.CREAM);
				s.button(table.step == 0 ? "Open one first" : "Take " + Paint.money(table.won * table.bet), "coins", 220, 312, 200, 22, table.step > 0 && open() && !table.done, () -> deal("leave", 0));
				Paint.center(stake + ". An endermite takes all of it.", 320, 339, .67f, Paint.MUTED);
			}
			case "wormhole" -> {
				Paint.center(stake + ". Leave before it closes.", 320, 298, .67f, Paint.CREAM);
				s.button("Take " + Paint.money(value() * table.bet), "coins", 200, 312, 240, 22, !table.done && s.now - ranFrom > 300, () -> deal("leave", 0));
				Paint.center("You can also press Space.", 320, 339, .67f, Paint.MUTED);
			}
			default -> {
				if (!table.done)
				{
					Paint.center("Click the dragon you want to win.", 320, 300, 1, Paint.CREAM);
					Paint.center(stake + ". The number is what it pays. More stars mean better odds.", 320, 318, .67f, Paint.MUTED);
				}
				else
				{
					Paint.center("You bet on the " + racer(table.pick), 320, 300, 1, Paint.GOLD);
					Paint.center("It pays " + Paint.money(table.pay[table.pick] * table.bet) + " if it wins.", 320, 318, .67f, Paint.CREAM);
				}
			}
		}
	}

	private void over()
	{
		boolean won = table.won > 1;
		double part = Paint.ease(Paint.part(s.now, resultAt, 550));
		String text = table.prize <= 0 ? "You lost " + Paint.money(table.bet) : won ? "You win " + Paint.money(table.prize * part) : table.won == 1 ? "You get your bet back" : "You get " + Paint.money(table.prize) + " back";
		Paint.center(text, 320, 297, 1.33f, won ? Paint.GOLD : Paint.CREAM);
		Paint.center(why() + (won ? " +1 Fragment and 20 mana." : ""), 320, 312, .67f, Paint.MUTED);
		boolean more = s.tokens() > 0;
		s.button("Back to the lever", more ? 196 : 250, 324, more ? 120 : 140, open(), () -> rise(false));
		if (more) s.button("Another game", 324, 324, 120, open(), () -> rise(true));
	}

	private String why()
	{
		return switch (table.id)
		{
			case "cards" -> total(table.mine) > 21 ? "You went over 21." : table.mine.length == 2 && total(table.mine) == 21 ? "21 straight away pays x2.5." : table.mine.length >= 5 && table.won > 0 ? "Five cards without going over." : "You had " + total(table.mine) + ", the dragon had " + total(table.theirs) + ".";
			case "drop" -> "x" + Paint.number(table.won) + " of your bet.";
			case "nest" -> table.won > 0 ? table.step + (table.step == 1 ? " safe tile." : " safe tiles.") : "You hit an endermite.";
			case "wormhole" -> table.won > 0 ? "It would have closed at x" + Paint.number(table.limit) + "." : "It closed at x" + Paint.number(table.limit) + ".";
			default -> "The " + racer(table.order[0]) + " came first" + (table.won > 0 ? "." : ". Yours was number " + (place(table.pick) + 1) + ".");
		};
	}

	private String racer(int index)
	{
		Catalog.Host host = s.catalog.host(s.catalog.racers.get(index));
		return host == null ? "" : host.name;
	}

	static int total(int[] hand)
	{
		int total = 0;
		boolean ace = false;
		for (int card : hand)
		{
			if (card < 0) continue;
			total += Math.min(10, card % 13 + 1);
			ace |= card % 13 == 0;
		}
		return ace && total <= 11 ? total + 10 : total;
	}

	private int[] dealt(int[] hand, long[] at, boolean theirs)
	{
		int count = 0;
		while (count < hand.length && s.now >= at[count] + 200) count++;
		int[] out = Arrays.copyOf(hand, count);
		if (theirs && s.now < flipAt + 100 && count > 1) out[1] = -1;
		return out;
	}

	private void drawCards()
	{
		for (int i = 0; i < 3; i++) Paint.image("games/card_back", 204 + i, 60 - i, 30, 42);
		if (table.bet <= 0) return;
		hand(table.theirs, theirsAt, 22, true);
		hand(table.mine, mineAt, 94, false);
		int theirs = total(dealt(table.theirs, theirsAt, true));
		int mine = total(dealt(table.mine, mineAt, false));
		if (theirs > 0) badge("Dragon", theirs, 26);
		if (mine > 0) badge("You", mine, 98);
	}

	private void badge(String who, int total, int at)
	{
		Paint.text(who, 24, at, 1, Paint.CREAM);
		Paint.text(String.valueOf(total), 24, at + 11, 2, total > 21 ? Paint.RED : total == 21 ? Paint.GOLD : Paint.WHITE);
	}

	private void hand(int[] hand, long[] at, int row, boolean theirs)
	{
		int pitch = hand.length <= 4 ? 33 : Math.max(12, 132 / hand.length);
		int start = 128 - ((hand.length - 1) * pitch + 30) / 2;
		for (int i = 0; i < hand.length; i++)
		{
			if (s.now < at[i]) continue;
			float in = Paint.ease(Paint.part(s.now, at[i], 220));
			int cx = Math.round(206 + (start + i * pitch - 206) * in);
			int cy = Math.round(58 + (row - 58) * in);
			boolean hole = theirs && i == 1;
			float turn = hole ? Paint.part(s.now, flipAt, 220) : 1;
			if (turn > 0 && turn < 1) Paint.sprite(turn < .5f ? "games/card_back" : "games/card_face", cx + 15, cy + 21, 30, 42, Math.abs(1 - 2 * turn), 1, 0, Paint.WHITE);
			else if (hole && turn <= 0 || hand[i] < 0 || in < .5f) Paint.image("games/card_back", cx, cy, 30, 42);
			else face(hand[i], cx, cy);
		}
	}

	private void face(int card, int cx, int cy)
	{
		int suit = card / 13;
		Paint.image("games/card_face", cx, cy, 30, 42);
		Paint.text(RANKS[card % 13], cx + 4, cy + 4, 1, INKS[suit], 0, false);
		Paint.image("games/suit_" + SUITS[suit], cx + 3, cy + 14, 9, 9);
		Paint.image("games/suit_" + SUITS[suit] + "_big", cx + 11, cy + 22, 15, 15);
	}

	private boolean falling()
	{
		return s.now - dropAt < PEARL;
	}

	private static float pocketX(float at)
	{
		return 48 + at * 20;
	}

	private void drawDrop()
	{
		boolean falling = falling();
		double[] pay = falling ? oldPay : table.pay;
		float px = 0, py = 0;
		int hitRow = -1;
		float hitAt = 0;
		if (falling)
		{
			float at = table.path[0] + 2;
			long gone = s.now - dropAt;
			int hop = (int) Math.floorDiv(gone - ENTER, HOP);
			for (int row = 1; row <= Math.clamp(hop, 0, 8); row++) at += table.path[row] == 1 ? .5f : -.5f;
			if (gone < ENTER)
			{
				float t = gone / (float) ENTER;
				px = pocketX(at);
				py = 16 + 11 * t * t;
			}
			else if (hop < 8)
			{
				float t = (gone - ENTER) % HOP / (float) HOP;
				float to = at + (table.path[hop + 1] == 1 ? .5f : -.5f);
				hitRow = hop;
				hitAt = at;
				px = pocketX(at + (to - at) * t);
				py = 27 + hop * 12 + 12 * t * t - 6 * (float) Math.sin(t * Math.PI);
			}
			else
			{
				float t = Math.min(1, (gone - ENTER - HOP * 8) / (float) (PEARL - ENTER - HOP * 8));
				px = pocketX(at);
				py = 123 + 22 * t;
			}
		}
		for (int row = 0; row < 8; row++)
		{
			int count = row % 2 == 0 ? 9 : 8;
			for (int i = 0; i < count; i++)
			{
				float at = i + (row % 2 == 0 ? 0 : .5f);
				Paint.image(row == hitRow && at == hitAt ? "games/peg_lit" : "games/peg", pocketX(at) - 3, 31 + row * 12, 7, 7);
			}
		}
		for (int i = 0; i < 9; i++)
		{
			boolean fresh = !falling && s.now - dropAt < PEARL + 400 && i == table.pick;
			int color = pay[i] <= 0 ? 0xFF6A6474 : pay[i] < .5 ? 0xFF5B86D8 : pay[i] < 1 ? 0xFF46B8A0 : pay[i] < 2 ? 0xFFE8B83A : 0xFFFF7A3A;
			Paint.image("games/pocket", pocketX(i) - 10, 137, 20, 18, fresh ? Paint.WHITE : color);
			for (int k = 0; k < Math.min(2, landed[i]); k++) Paint.image("games/pearl", pocketX(i) - 8 + k * 7, 128, 9, 9);
			Paint.fit(Paint.number(pay[i]), pocketX(i), 143, 18, 1, fresh ? Paint.GOLD : Paint.WHITE, .5f, true);
		}
		boolean pick = open() && table.bet > 0 && !table.done;
		for (int i = 0; i < 5; i++)
		{
			int index = i;
			float hx = pocketX(i + 2);
			boolean hover = pick && hit(hx - 10, 8, 20, 22, () -> deal("drop", index));
			if (!pick && !falling) continue;
			if (falling) continue;
			Paint.image("games/pearl", hx - 4.5f, hover ? 14 : 12, 9, 9, hover ? Paint.WHITE : 0xAAFFFFFF);
			if (hover) Paint.rect(hx - .5f, 25, 1, 106, 0x4445C9B0);
		}
		if (falling) Paint.image("games/pearl", Math.round(px - 4.5f), Math.round(py - 4.5f), 9, 9);
	}

	private void drawNest()
	{
		boolean pick = open() && table.bet > 0 && !table.done;
		for (int i = 0; i < 25; i++)
		{
			int index = i;
			int tx = 62 + i % 5 * 27;
			int ty = 14 + i / 5 * 27;
			int code = table.cells[i];
			boolean shut = code < 0 || s.now < tileAt[i];
			if (shut)
			{
				boolean hover = pick && hit(tx, ty, 24, 24, () -> deal("dig", index));
				Paint.image(hover ? "games/tile_hover" : "games/tile_closed", tx, ty, 24, 24);
				continue;
			}
			boolean mine = code >= 2;
			boolean bug = code % 2 == 1;
			Paint.image(bug && mine ? "games/tile_cracked" : "games/tile_open", tx, ty, 24, 24, mine ? Paint.WHITE : 0xFF8A8494);
			if (bug) Paint.image("games/endermite_" + s.now / 140 % 4, tx + 2, ty + 5, 20, 14, mine ? Paint.WHITE : 0xFFB0A8C0);
			else if (mine) Paint.image("games/token", tx + 4, ty + 4, 16, 16, Paint.alpha(Paint.WHITE, 1 - .5f * Paint.part(s.now, tileAt[i], 400)));
		}
		if (table.bet <= 0) return;
		Paint.nine("ui/plate", 24, 5, 3, 64, 54, 32, Paint.WHITE);
		Paint.center("Found", 30, 69, 1, Paint.MUTED);
		Paint.center(String.valueOf(table.step), 30, 82, 1, Paint.CREAM);
		Paint.nine("ui/plate", 24, 5, 200, 64, 53, 32, Paint.WHITE);
		Paint.center("Pays", 226, 69, 1, Paint.MUTED);
		Paint.fit("x" + Paint.number(table.step == 0 ? 1 : table.won), 226, 82, 47, 1, table.done && table.won <= 0 ? Paint.RED : Paint.GOLD, .5f, true);
	}

	private double value()
	{
		if (table.done) return table.won > 0 ? table.won : table.limit;
		return Math.max(1, Math.floor(Math.exp(s.catalog.climb * Math.max(0, s.now - ranFrom) / 1000) * 100) / 100);
	}

	private void drawWormhole()
	{
		if (table.bet <= 0)
		{
			Paint.image("games/wormhole_" + s.now / 140 % 8, 80, 28, 96, 96, 0xFFB0B0C8);
			return;
		}
		double value = value();
		boolean out = table.done && table.won > 0;
		long gone = table.done ? s.now - shutAt : 0;
		if (!table.done || out)
		{
			long pace = Math.max(35, 110 - (long) (value * 6));
			Paint.image("games/wormhole_" + s.now / pace % 8, 80, 28, 96, 96, out ? 0xFF8A8AA8 : Paint.WHITE);
			if (!table.done) Noise.TICK.loop(s.now, Math.max(70, 330 - (long) (value * 30)), Math.min(1.4f, .7f + (float) value * .07f));
		}
		else if (gone < 480) Paint.image("games/wormhole_shut_" + gone / 120, 80, 28, 96, 96);
		String text = "x" + String.format("%.2f", value);
		Paint.center(text, 128, 69, 2, table.done && !out ? Paint.RED : out ? Paint.GREEN : value >= 5 ? Paint.GOLD : Paint.WHITE);
	}

	private int place(int racer)
	{
		for (int i = 0; i < table.order.length; i++) if (table.order[i] == racer) return i;
		return 0;
	}

	private float flown(int racer, long gone)
	{
		float length = 4_900 + 230 * place(racer);
		float part = gone / length;
		if (part >= 1) return 1 + (gone - length) / 4_000;
		float sway = (float) (Math.sin(part * Math.PI) * (.09 * Math.sin(part * 8 + racer * 2.3) + .05 * Math.sin(part * 15 + racer * 4.1 + table.bet % 7)));
		return Math.clamp(part + sway, 0, .985f);
	}

	private void drawRace()
	{
		boolean racing = table.done;
		long gone = s.now - raceAt;
		boolean pick = open() && table.bet > 0 && !racing;
		int ahead = -1;
		float best = -1;
		Paint.clip(0, 0, W, H);
		for (int i = 0; i < 7; i++)
		{
			int index = i;
			int lane = 8 + i * 20;
			String id = s.catalog.racers.get(i);
			boolean hover = pick && hit(8, lane, 192, 20, () -> deal("back", index));
			if (hover || racing && table.pick == i) Paint.rect(10, lane + 1, 192, 18, hover ? 0x44FFE0A0 : 0x33FFC23A);
			float at = racing ? flown(i, gone) : 0;
			if (at > best) { best = at; ahead = i; }
			int frame = (int) ((s.now + i * 90L) / (racing ? 90 : 190) % 4);
			Paint.image("games/racer_" + id + "_" + frame, Math.round(6 + at * 166), lane - 5, 50, 30);
			if (racing) continue;
			Paint.text(racer(i).replace(" Dragon", ""), 62, lane + 6, 1, hover ? Paint.GOLD : Paint.CREAM);
			for (int star = 0; star < 5; star++) star(120 + star * 8, lane + 7, star < table.stars[i] ? Paint.GOLD : 0xFF3A3050);
			Paint.right("x" + Paint.number(table.pay[i]), 196, lane + 6, 1, hover ? Paint.GOLD : Paint.CREAM);
		}
		Paint.unclip();
		Paint.image("games/gate", 228, 0, 28, 160);
		if (!racing) return;
		if (gone < 4_800) Noise.FLAP.loop(s.now, 310, 1.2f);
		if (ahead != lead && gone > 700 && gone < 4_900 && lead >= 0) Noise.TICK.play(1.2f);
		if (gone < 4_900) lead = ahead;
		else if (lead != -2)
		{
			lead = -2;
			Noise.BELL.play(1.2f);
			spark(222, 18 + table.order[0] * 20, 30, Paint.GOLD);
		}
		if (gone < 4_900) return;
		float grow = Paint.ease(Paint.part(s.now, raceAt + 4_900, 300));
		Paint.rect(0, 0, W, H, Math.round(Math.clamp(grow, 0, 1) * 200) << 24 | 0x0B0614);
		Paint.sprite("games/racer_" + s.catalog.racers.get(table.order[0]) + "_" + s.now / 110 % 4, 112, 64 + (float) Math.sin(s.now / 300.0) * 3, 50, 30, 2 * grow, 2 * grow, 0, Paint.WHITE);
		Paint.center(racer(table.order[0]) + " wins", 112, 98, 2, Paint.GOLD);
	}

	private static void star(float at, float down, int color)
	{
		Paint.rect(at + 2, down, 1, 5, color);
		Paint.rect(at, down + 2, 5, 1, color);
		Paint.rect(at + 1, down + 1, 3, 3, color);
	}
}
