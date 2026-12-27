package dev.zenith.hoard;

import com.google.gson.JsonObject;

import java.util.Arrays;

final class Slips
{
	private static final long BEAT = 900, FORGIVE = 170;
	static final float X = 320, Y = 164;
	private static final int[][] STARS = {{124, 58}, {160, 50}, {200, 56}, {242, 50}, {268, 76}, {232, 88}, {190, 92}, {148, 96}, {118, 126}, {160, 138}, {206, 134}, {252, 130}};
	private static final String[] ZEALOTS = {"end_stone", "ender_pearl", "summoning_eye", "zealot", "zealot_special", "dragon_fragment"};
	private static final String[] HOARD = {"coin", "coins", "dragon_fragment", "golden_eye", "scale", "golden_dragon"};
	private static final String[] GOOPS = {"sludge", "goop_small", "goop_small", "goop", "goop", "goop_big", "goop_huge"};
	private static final String[] BLANKS = {"No win"};

	private static final class Cell
	{
		int x, y, w, h, block, wide, high, left, whole;
		boolean round;
		boolean[] gone;
		long openAt = -1, badAt = -10_000, bounceAt = -10_000;
		boolean clear;

		Cell(int x, int y, int w, int h, boolean round)
		{
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.round = round;
			block = w * h > 9_000 ? 5 : w * h > 1_800 ? 3 : 2;
			wide = (w + block - 1) / block;
			high = (h + block - 1) / block;
			fill();
		}

		void fill()
		{
			gone = new boolean[wide * high];
			whole = 0;
			for (int i = 0; i < gone.length; i++)
			{
				float dx = i % wide * block + block / 2f - w / 2f;
				float dy = i / wide * block + block / 2f - h / 2f;
				if (round && dx * dx + dy * dy > (w / 2f - .6f) * (w / 2f - .6f)) gone[i] = true;
				else whole++;
			}
			left = whole;
			clear = false;
		}

		float open()
		{
			return 1 - left / (float) whole;
		}
	}

	private final HoardScreen s;
	private Snap.Slip slip;
	private Cell[] cells;
	private Catalog.Ticket kind;
	private long dealtAt, resultAt = -1, shakeAt = -10_000, beatFrom, lastBeat, matchAt;
	private int matched = -1, asked = -1;
	private boolean done, sent, scrubbing;
	private double prize;
	private int fragments, scales;
	private String blank = "";
	private float lastX, lastY;
	private String ghost;
	private long ghostAt = -10_000;

	Slips(HoardScreen screen)
	{
		s = screen;
	}

	boolean active()
	{
		return slip != null;
	}

	boolean finished()
	{
		return done;
	}

	boolean busy()
	{
		return slip != null && done && (resultAt < 0 || s.now < resultAt + 130);
	}

	boolean holds(Snap.Slip other)
	{
		return slip != null && slip.id.equals(other.id);
	}

	void show(Snap.Slip open)
	{
		slip = null;
		if (open == null) return;
		deal(open);
		if (open.done) result(null);
	}

	private void deal(Snap.Slip fresh)
	{
		slip = fresh;
		kind = s.catalog.ticket(fresh.id);
		dealtAt = s.now;
		resultAt = -1;
		done = sent = false;
		matched = asked = -1;
		prize = fragments = scales = 0;
		beatFrom = lastBeat = s.now;
		blank = BLANKS[(int) Math.floorMod(s.now / 7, BLANKS.length)];
		cells = new Cell[fresh.cells.length];
		for (int i = 0; i < cells.length; i++)
		{
			cells[i] = box(fresh.id, i);
			if (!fresh.open(i)) continue;
			cells[i].clear = true;
			cells[i].openAt = s.now;
		}
	}

	private static Cell box(String id, int i)
	{
		return switch (id)
		{
			case "special_zealot" -> new Cell(150 + i % 3 * 40, 50 + i / 3 * 40, 36, 36, false);
			case "goop_drop" -> new Cell(112 + i % 6 * 30, 48 + i / 6 * 30, 28, 28, false);
			case "wormhole_dig" -> new Cell(118 + i % 3 * 58, 50 + i / 3 * 24, 54, 20, false);
			case "voidgloom_heads" -> new Cell(116 + i % 5 * 35, 50 + i / 5 * 40, 32, 36, false);
			case "the_disturbed" -> new Cell(118 + i % 3 * 57, 50 + i / 3 * 59, 52, 54, false);
			case "orions_starfall" -> new Cell(STARS[i][0], STARS[i][1], 22, 22, true);
			case "wardens_heart" -> new Cell(130 + i % 4 * 38, 49 + i / 4 * 59, 36, 56, false);
			case "necrons_handle" -> new Cell(120 + i * 56, 56, 50, 100, false);
			case "judgement_core" -> new Cell(118 + i % 10 * 17, 50 + i / 10 * 59, 15, 54, false);
			case "golden_dragon" -> i == 8 ? new Cell(24, 78, 60, 60, true) : new Cell(108 + i % 4 * 44, 60 + i / 4 * 46, 40, 40, false);
			default -> new Cell(60, 52, 180, 110, false);
		};
	}

	void update(Snap.Slip fresh, boolean dealt)
	{
		if (fresh == null)
		{
			if (slip == null) return;
			ghost = slip.id;
			ghostAt = s.now;
			slip = null;
			return;
		}
		if (dealt)
		{
			deal(fresh);
			return;
		}
		for (int i = 0; i < cells.length; i++) if (slip.open(i) && fresh.code(i) != slip.code(i) && fresh.code(i) > 0) cells[i].bounceAt = s.now;
		if (fresh.strikes > slip.strikes) hurt(fresh);
		slip = fresh;
		asked = -1;
		if (fresh.done && !done && fresh.id.equals("last_eye")) result(null);
	}

	private void hurt(Snap.Slip fresh)
	{
		shakeAt = s.now;
		(switch (fresh.id)
		{
			case "goop_drop" -> Noise.SQUISH;
			case "wormhole_dig" -> Noise.BUST;
			case "voidgloom_heads" -> Noise.BLINK;
			default -> Noise.BAD;
		}).play();
	}

	void opened(int index)
	{
		if (slip == null || index < 0 || index >= cells.length) return;
		Cell cell = cells[index];
		if (!slip.open(index))
		{
			cell.fill();
			cell.badAt = s.now;
			return;
		}
		cell.openAt = s.now;
		if (slip.code(index) > 0 && !(slip.id.equals("voidgloom_heads") && slip.code(index) == 2) && !(slip.id.equals("wormhole_dig") && slip.code(index) == 1) && !(slip.id.equals("the_disturbed") && slip.code(index) == 2)) Noise.REVEAL.play(Noise.note(Math.min(10, slip.step + 2)));
	}

	void finish(JsonObject event)
	{
		s.tip("ticket");
		result(event);
	}

	private void result(JsonObject event)
	{
		done = true;
		if (event != null)
		{
			if (event.has("scales")) scales = event.get("scales").getAsInt();
			else
			{
				prize = event.get("prize").getAsDouble();
				fragments = event.get("fragments").getAsInt();
			}
		}
		resultAt = s.now + (kind != null && kind.choices ? 420 : 160);
		s.later(resultAt - s.now, () -> {
			if (slip == null) return;
			if (slip.id.equals("last_eye"))
			{
				Noise.OPEN.play();
				Noise.GROWL.play();
				s.machine.shake(s.now, 8);
				return;
			}
			if (scales > 0)
			{
				Noise.WIN.play();
				Noise.GOOD.play();
				s.dust.sparks(X, Y, 40, 190, Paint.GOLD);
				return;
			}
			if (prize <= 0)
			{
				Noise.BAD.play(.9f);
				return;
			}
			double size = prize / Math.max(1, slip.price > 0 ? slip.price : prize);
			Noise.WIN.play(size >= 8 ? .8f : 1);
			if (size >= 8) Noise.BIG.play();
			s.dust.coins(X, Y + 30, (int) Math.min(80, 8 + size * 3), size >= 8 ? 320 : 200);
			if (size >= 20) s.flash(0x66FFC23A, 420);
		});
	}

	boolean toss()
	{
		if (slip == null || !done || resultAt < 0 || s.now < resultAt + 140 || s.sending()) return false;
		s.send("toss");
		Noise.CARD.play(.8f);
		return true;
	}

	boolean click()
	{
		if (done) { toss(); return true; }
		if (canStop() && stopHover())
		{
			Noise.CLICK.play();
			s.send("stop");
			return true;
		}
		return false;
	}

	private boolean canStop()
	{
		return slip != null && kind != null && kind.stop && !done && slip.won > 0;
	}

	private boolean stopHover()
	{
		return s.mx >= 528 && s.mx < 632 && s.my >= 150 && s.my < 176;
	}

	private String amount(int index)
	{
		return slip.scales ? Paint.number(slip.pay(index)) : Paint.money(slip.pay(index) * slip.price);
	}

	private float amountSize(float most)
	{
		float size = 1;
		for (int i = 0; i < Math.min(cells.length, slip.id.equals("golden_dragon") ? 8 : 9); i++) size = Math.min(size, Paint.fitting(amount(i), most, 1));
		return size;
	}

	boolean scratched()
	{
		for (Cell cell : cells) if (cell.open() > 0) return true;
		return done;
	}

	float size()
	{
		return Math.max(1, Math.round(1.34f * Paint.pixels)) / Paint.pixels;
	}

	private boolean allowed(int cell)
	{
		if (slip.open(cell)) return false;
		if (slip.id.equals("wormhole_dig")) return cell / 3 == slip.step;
		if (slip.id.equals("judgement_core")) return cell % 10 == slip.step;
		return true;
	}

	void scrub(float x, float y)
	{
		float brush = 6.6f + 2.1f * s.book().tree("claws");
		boolean touched = false;
		for (int i = 0; i < cells.length; i++)
		{
			Cell cell = cells[i];
			if (cell.clear || x < cell.x - brush || y < cell.y - brush || x > cell.x + cell.w + brush || y > cell.y + cell.h + brush) continue;
			if (kind.choices && !slip.open(i) && (asked >= 0 && asked != i || !allowed(i) || s.sending() && asked != i)) continue;
			int before = cell.left;
			for (int by = 0; by < cell.high; by++) for (int bx = 0; bx < cell.wide; bx++)
			{
				float dx = cell.x + bx * cell.block + cell.block / 2f - x;
				float dy = cell.y + by * cell.block + cell.block / 2f - y;
				if (cell.gone[by * cell.wide + bx] || dx * dx + dy * dy > brush * brush) continue;
				cell.gone[by * cell.wide + bx] = true;
				cell.left--;
			}
			if (cell.left == before) continue;
			touched = true;
			if (kind.choices && !slip.open(i) && cell.open() > .12f && asked < 0)
			{
				asked = i;
				long off = Math.floorMod(s.now - beatFrom, BEAT);
				s.send("scratch", "cell", i, "beat", Math.min(off, BEAT - off) <= FORGIVE);
			}
			if (cell.open() > .43f && (!kind.choices || slip.open(i))) reveal(i);
		}
		if (!touched) return;
		scrubbing = true;
		Noise.SCRATCH.loop(s.now, 85, .85f + (s.now / 85 % 4) * .08f);
		float size = size();
		if (s.dust.chance(30)) s.dust.crumbs(X + (x - 150) * size, Y + (y - 100) * size, 1, slip.gold ? 0xFFFFE08A : 0xFFD8D4CC);
	}

	private void reveal(int index)
	{
		Cell cell = cells[index];
		if (cell.clear) return;
		cell.clear = true;
		if (cell.openAt < 0) cell.openAt = s.now;
		if (kind.choices) return;
		Noise.REVEAL.play(.9f + .05f * index);
		int same = 0;
		if (slip.id.equals("special_zealot") || slip.id.equals("golden_dragon") && index < 8)
		{
			for (int i = 0; i < Math.min(9, cells.length); i++) if (cells[i].clear && (i < 8 || !slip.id.equals("golden_dragon")) && slip.code(i) == slip.code(index)) same++;
			if (same == 2) Noise.GOOD.play(.9f);
			if (same == 3)
			{
				matched = slip.code(index);
				matchAt = s.now;
				Noise.GOOD.play(1.5f);
				Noise.MULT.play(1.4f);
			}
		}
		if (slip.id.equals("necrons_handle") && slip.code(index) == 1) Noise.BELL.play(.8f + .2f * index);
		for (Cell each : cells) if (!each.clear) return;
		if (!sent)
		{
			sent = true;
			s.later(180, this::submit);
		}
	}

	private void submit()
	{
		if (slip == null || done) return;
		if (s.sending()) { s.later(60, this::submit); return; }
		s.send("scratch", "cell", 0);
	}

	private void foil(int x, int y, int w, int h, float alpha)
	{
		int color = Paint.alpha(slip.gold ? 0xFFFFDD7A : Paint.WHITE, alpha);
		for (int py = y; py < y + h; )
		{
			int ph = Math.min(64 - Math.floorMod(py, 64), y + h - py);
			for (int px = x; px < x + w; )
			{
				int pw = Math.min(64 - Math.floorMod(px, 64), x + w - px);
				Paint.part("ticket/" + slip.id + "_foil", px, py, pw, ph, Math.floorMod(px, 64), Math.floorMod(py, 64), 64, 64, color);
				px += pw;
			}
			py += ph;
		}
	}

	private void cover(Cell cell, float alpha)
	{
		if (cell.left == cell.whole && !cell.round)
		{
			foil(cell.x, cell.y, cell.w, cell.h, alpha);
			return;
		}
		for (int by = 0; by < cell.high; by++)
			for (int bx = 0; bx < cell.wide; bx++)
			{
				if (cell.gone[by * cell.wide + bx]) continue;
				int from = bx;
				while (bx < cell.wide && !cell.gone[by * cell.wide + bx]) bx++;
				int rows = 1;
				while (by + rows < cell.high && same(cell, by, by + rows)) rows++;
				if (rows > 1 && from == firstRun(cell, by) && lastRun(cell, by) == bx)
				{
					foil(cell.x + from * cell.block, cell.y + by * cell.block, Math.min(cell.w, bx * cell.block) - from * cell.block, Math.min(cell.h, (by + rows) * cell.block) - by * cell.block, alpha);
					by += rows - 1;
					break;
				}
				foil(cell.x + from * cell.block, cell.y + by * cell.block, Math.min(cell.w, bx * cell.block) - from * cell.block, Math.min(cell.h, (by + 1) * cell.block) - by * cell.block, alpha);
			}
	}

	private static boolean same(Cell cell, int a, int b)
	{
		return Arrays.equals(cell.gone, a * cell.wide, (a + 1) * cell.wide, cell.gone, b * cell.wide, (b + 1) * cell.wide);
	}

	private static int firstRun(Cell cell, int row)
	{
		int at = 0;
		while (at < cell.wide && cell.gone[row * cell.wide + at]) at++;
		return at;
	}

	private static int lastRun(Cell cell, int row)
	{
		int at = firstRun(cell, row);
		while (at < cell.wide && !cell.gone[row * cell.wide + at]) at++;
		for (int i = at; i < cell.wide; i++) if (!cell.gone[row * cell.wide + i]) return -1;
		return at;
	}

	void drawGhost()
	{
		float t = Paint.part(s.now, ghostAt, 340);
		if (ghost == null || t >= 1) return;
		Paint.sprite("ticket/" + ghost, X + 60 * t, Y + 300 * t * t, 300, 200, size(), size(), t * .5f, Paint.alpha(Paint.WHITE, 1 - t * .5f));
	}

	void draw(float dt)
	{
		float in = Paint.ease(Paint.part(s.now, dealtAt, 260));
		Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF050304, .66f * in));
		boolean first = s.unseen("ticket");
		if (slip.id.equals("wardens_heart") && !done && s.now - lastBeat >= BEAT)
		{
			lastBeat = s.now - Math.floorMod(s.now - beatFrom, BEAT);
			Noise.HEART.play();
		}
		scrubbing = false;
		float size = size();
		float shake = s.now - shakeAt < 340 ? (float) Math.sin(s.now * .1) * 5 * (1 - (s.now - shakeAt) / 340f) : 0;
		float left = X - 150 * size + shake;
		float top = Y - 100 * size + (1 - in) * 280;
		float x = (s.mx - left) / size;
		float y = (s.my - top) / size;
		if (s.held && in >= 1 && !done && s.over == HoardScreen.Over.NONE)
		{
			float dx = x - lastX;
			float dy = y - lastY;
			int steps = Math.clamp((int) (Math.sqrt(dx * dx + dy * dy) / 3), 1, 40);
			for (int i = 1; i <= steps; i++) scrub(lastX + dx * i / steps, lastY + dy * i / steps);
		}
		lastX = x;
		lastY = y;
		var pose = Paint.g.pose();
		pose.pushMatrix();
		pose.translate(left, top);
		pose.scale(size, size);
		Paint.rect(4, 5, 300, 200, 0x66000000);
		Paint.image("ticket/" + slip.id, 0, 0, 300, 200, slip.gold ? 0xFFFFE9A6 : Paint.WHITE);
		if (slip.gold)
		{
			Paint.outline(-1, -1, 302, 202, 2, 0xFFFFC23A);
			if (s.dust.chance(12)) s.dust.sparks(left + (float) Math.random() * 300 * size, top + (float) Math.random() * 200 * size, 1, 12, 0xFFFFE9A6);
		}
		for (int i = 0; i < cells.length; i++) cell(i);
		status();
		pose.popMatrix();
		if (canStop()) stopButton();
		if (s.live && first && !done) s.tooltip("Scratch it", Paint.CREAM, "Hold the left mouse button and rub the silver off.");
		if (kind != null && !done)
		{
			Paint.nine("ui/plate", 24, 5, 200, 309, 240, 24, Paint.WHITE);
			Paint.wrap(kind.text, 320, kind.text.length() > 62 ? 312 : 317, 232, .67f, Paint.CREAM, .5f, true);
		}
		if (done && resultAt >= 0 && s.now >= resultAt) banner();
	}

	private void stopButton()
	{
		boolean hover = stopHover();
		float beat = 1 + .02f * (float) Math.sin(s.now / 160.0);
		Paint.nine(hover ? "ui/button_hover" : "ui/button", 48, 20, 6, 528, 150, 104, 26, Paint.WHITE);
		double worth = slip.won * slip.price;
		Paint.center("Take " + Paint.money(worth), 580, 158, beat, 0xFFFFF0D2);
		Paint.center("or keep scratching", 580, 180, .67f, Paint.MUTED);
	}

	private void cell(int index)
	{
		Cell cell = cells[index];
		boolean known = slip.code(index) != -9 && (slip.open(index) || slip.peeked(index) || !kind.choices || done);
		if (known) content(index, cell);
		if (s.now - cell.badAt < 420) Paint.icon("cross", cell.x + cell.w / 2f - 8, cell.y + cell.h / 2f - 8, 16, Paint.alpha(Paint.WHITE, 1 - (s.now - cell.badAt) / 420f));
		if (kind.choices && slip.open(index) && !cell.clear && s.now - cell.openAt > 220) cell.clear = true;
		if (cell.clear) return;
		float alpha = done ? Math.max(.25f, 1 - (s.now - Math.max(0, resultAt)) / 300f) : slip.peeked(index) ? .5f : 1;
		cover(cell, alpha);
		if (done || !kind.choices || allowed(index)) return;
		Paint.rect(cell.x, cell.y, cell.w, cell.h, 0x55000000);
	}

	private void content(int index, Cell cell)
	{
		float cx = cell.x + cell.w / 2f;
		float cy = cell.y + cell.h / 2f;
		int code = slip.code(index);
		double pay = slip.pay(index);
		float bounce = Math.max(0, 1 - (s.now - Math.max(cell.bounceAt, cell.openAt)) / 240f);
		float grow = 1 + .35f * bounce * (cell.openAt < 0 ? 0 : 1);
		switch (slip.id)
		{
			case "special_zealot", "golden_dragon" -> {
				if (index == 8 && slip.id.equals("golden_dragon"))
				{
					Paint.icon("golden_eye", cx - 13, cy - 21, 26);
					Paint.center("x" + slip.boost, cx, cy + 8, 1.33f, 0xFFB0400E);
					return;
				}
				boolean hot = code == matched && s.now - matchAt < 100_000;
				if (hot) Paint.rect(cell.x, cell.y, cell.w, cell.h, Paint.alpha(0xFFFFC83A, .5f + .3f * (float) Math.sin((s.now - matchAt) / 90.0)));
				String[] icons = (slip.id.equals("special_zealot") ? ZEALOTS : HOARD).clone();
				for (int i = 0; i < icons.length; i++) if (icons[i].equals("dragon_fragment")) icons[i] = s.fragment();
				Paint.icon(icons[Math.clamp(code, 0, 5)], cx - 9 * grow, cell.y + 3 - 4 * (grow - 1), 18 * grow);
				String text = amount(index);
				boolean purple = slip.boost == 2 && slip.id.equals("special_zealot") && slip.pay(index) == slip.won;
				Paint.text(text, cx, cell.y + cell.h - 11, amountSize(cell.w - 2), purple ? 0xFF8A1FD0 : 0xFF2A1A10, .5f, false);
			}
			case "goop_drop" -> {
				if (code < 0) return;
				float size = code == 0 ? 20 : 10 + code * 2.6f;
				Paint.icon(GOOPS[Math.clamp(code, 0, 6)], cx - size * grow / 2, cy - size * grow / 2, size * grow);
			}
			case "wormhole_dig" -> Paint.icon(code == 1 ? "collapse" : code == 2 ? "scale" : "rock", cx - 9 * grow, cy - 9 * grow, 18 * grow);
			case "voidgloom_heads" -> {
				if (code == 0) Paint.center("-", cx, cy - 4, 1, 0xFF8A8494);
				else Paint.icon(code == 1 ? "zealot" : "laser", cx - 12 * grow, cy - 12 * grow, 24 * grow);
			}
			case "the_disturbed" -> {
				if (code == 2) { Paint.icon("coffin_open", cx - 14 * grow, cy - 14 * grow, 28 * grow); return; }
				Paint.icon("coins", cx - 10 * grow, cy - 16 * grow, 20 * grow);
				Paint.fit(Paint.money(pay * slip.price), cx, cy + 7, 34, .67f, 0xFF2A3A1A, .5f, false);
			}
			case "orions_starfall" -> {
				if (code < 0) Paint.center("x", cx, cy - 4, 1, 0xFF8A93B8);
				else if (code == 8) Paint.icon("star", cx - 9 * grow, cy - 9 * grow, 18 * grow);
				else arrow(cx, cy, code, slip.open(index) ? 0xFF1D2C6E : 0xFF7C86AE);
			}
			case "wardens_heart" -> {
				float size = (code == 2 ? 28 : 18) * grow;
				Paint.icon(code == 2 ? "warden_heart" : "heart", cx - size / 2, cy - 18, size);
				Paint.fit(Paint.money(pay * slip.price), cx, cy + 12, 34, .67f, 0xFF5A1420, .5f, false);
			}
			case "necrons_handle" -> {
				if (code == 1) Paint.icon("handle", cx - 18 * grow, cy - 18 * grow, 36 * grow);
				else Paint.icon("rock", cx - 10, cy - 10, 20, 0xFFB08080);
			}
			case "judgement_core" -> Paint.icon(code == 1 ? "check" : "skull", cx - 7 * grow, cy - 7 * grow, 14 * grow);
			default -> {
				float open = Paint.ease((s.now - Math.max(resultAt, 0)) / 900f);
				Paint.icon("golden_eye", cx - 34, cy - 34, 68, done ? Paint.WHITE : 0xFF9A9A9A);
				if (done && open > 0) Paint.center("The last Eye", cx, cy + 38, 1, Paint.alpha(Paint.CREAM, open));
			}
		}
	}

	private static void arrow(float x, float y, int way, int color)
	{
		var pose = Paint.g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.rotate((float) (way * Math.PI / 4));
		Paint.rect(-7, -1.2f, 11, 2.4f, color);
		for (int i = 0; i < 5; i++) Paint.rect(3 + i, -5 + i, 1.2f, 10 - i * 2, color);
		pose.popMatrix();
	}

	private void status()
	{
		String text = switch (slip.id)
		{
			case "special_zealot", "golden_dragon" -> matched >= 0 ? "Three of a kind" : slip.scales ? "This one pays in Golden Scales." : "Three of the same pays that much.";
			case "goop_drop" -> "Sludge " + slip.strikes + " of 2. Worth " + worth();
			case "wormhole_dig" -> slip.step == 0 ? "Pick a box." : "Layer " + slip.step + " of 5. Worth " + worth();
			case "voidgloom_heads" -> slip.step + (slip.step == 1 ? " head, " : " heads, ") + slip.strikes + (slip.strikes == 1 ? " laser" : " lasers");
			case "the_disturbed" -> slip.won > 0 ? "Worth " + worth() : "Four of six hold a prize.";
			case "orions_starfall" -> slip.strikes > 0 ? "One wrong star. Another one ends it." : slip.step == 0 ? "Start at the lit star." : slip.step + " of 6. Worth " + worth();
			case "wardens_heart" -> slip.strikes > 0 ? slip.strikes + " off the beat. Worth " + worth() : "Worth " + worth();
			case "necrons_handle" -> "Jackpot guaranteed within " + Math.max(1, s.shown.handle) + " tickets.";
			case "judgement_core" -> slip.step == 0 ? "Top or bottom?" : slip.step + " of 10. Worth " + worth();
			default -> "";
		};
		boolean dark = switch (slip.id) { case "last_eye", "necrons_handle", "orions_starfall", "voidgloom_heads", "wardens_heart" -> true; default -> false; };
		Paint.fit(text, 203, 183, 168, 1, dark ? Paint.CREAM : 0xFF2A1A10, .5f, dark);
		if (!slip.id.equals("wardens_heart") || done) return;
		float t = Math.floorMod(s.now - beatFrom, BEAT) / (float) BEAT;
		float size = 26 + 10 * (float) Math.pow(1 - t, 3);
		Paint.icon("warden_heart", 66 - size / 2, 116 - size / 2, size);
		boolean good = Math.min(t, 1 - t) * BEAT <= FORGIVE;
		Paint.rect(36, 156, 60, 5, 0xFF0A1A1C);
		Paint.rect(36, 156, 60 * FORGIVE / BEAT, 5, 0xFF2E8A5A);
		Paint.rect(96 - 60f * FORGIVE / BEAT, 156, 60f * FORGIVE / BEAT, 5, 0xFF2E8A5A);
		Paint.rect(36 + 59 * t, 154, 1.6f, 9, good ? Paint.GREEN : Paint.CREAM);
	}

	private String worth()
	{
		return Paint.money(slip.won * slip.price);
	}

	private void banner()
	{
		if (slip.id.equals("last_eye"))
		{
			if (s.now - resultAt > 1_300) Paint.center("Click to go on", X, 322, 1, Paint.CREAM);
			return;
		}
		float t = Paint.part(s.now, resultAt, 260);
		int w = 230;
		Paint.nine("ui/panel", 48, 8, X - w / 2f, 290, w, 40, Paint.alpha(Paint.WHITE, t));
		if (t < .2f) return;
		String title = scales > 0 ? scales + (scales == 1 ? " Golden Scale" : " Golden Scales") : prize > 0 ? Paint.money(prize * Paint.ease((s.now - resultAt) / 520f)) : blank;
		Paint.center(title, X, scales > 0 ? 302 : prize > 0 ? 297 : 299, (prize > 0 || scales > 0 ? 2 : 1.33f) * (.7f + .3f * Paint.back(t)), prize > 0 || scales > 0 ? Paint.GOLD : Paint.CREAM);
		String under = scales > 0 ? "" : (slip.gold && prize > 0 ? "Gold ticket, x" + (s.shown.stage >= 10 ? 2 : 5) + ". " : "") + (fragments > 0 ? fragments + (fragments == 1 ? " Fragment" : " Fragments") : "");
		Paint.center(under, X, 318, .67f, slip.gold ? 0xFFFFD98A : 0xFFFF9A8C);
		if (s.now - resultAt > 700) Paint.center("Click or press Space to go on", X, 335, .67f, Paint.MUTED);
	}

	void cursor()
	{
		if (done) return;
		int claws = Math.min(4, s.book().tree("claws"));
		float wiggle = scrubbing ? (float) Math.sin(s.now / 28.0) * 1.5f : 0;
		if (claws == 0) Paint.image("ticket/coin", s.mx - 13 + wiggle, s.my - 13, 26, 26);
		else Paint.image("ticket/tool_" + claws, s.mx - 2 + wiggle, s.my - 24, 26, 26);
	}
}
