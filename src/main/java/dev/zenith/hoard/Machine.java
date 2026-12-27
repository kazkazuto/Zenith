package dev.zenith.hoard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

final class Machine
{
	static final float X = 160, Y = 36, WX = X + 56, WY = Y + 62;
	static final int CELL = 42;
	static final float[][] SIDE_AT = {{46, 152}, {514, 152}};
	static final int[] TONE = {0xFFE9E2A0, 0xFF45C9B0, 0xFF86EB4E, 0xFFFF8E7E, 0xFFD08CFF, 0xFF6C9BFF, 0xFFFFD855, 0xFFFFAA22, 0xFF9A55E8};
	private static final int[][] BULBS = {{45, 51}, {71, 51}, {96, 51}, {122, 51}, {147, 51}, {173, 51}, {198, 51}, {224, 51}, {249, 51}, {275, 51}, {275, 71}, {275, 90}, {275, 110}, {275, 130}, {275, 150}, {275, 170}, {275, 189}, {275, 209}, {45, 209}, {45, 189}, {45, 170}, {45, 150}, {45, 130}, {45, 110}, {45, 90}, {45, 71}};
	private static final float SPEED = .84f;

	private record Line(int symbol, int pattern, int at, double pay) {}
	private record Cue(long at, Runnable run) {}

	private final HoardScreen s;
	private final List<Cue> cues = new ArrayList<>();
	private final List<Line> lines = new ArrayList<>();
	private final long[] stop = new long[5];
	private final int[] litSide = new int[2];
	private int[] from = new int[15];
	private int[] grid = new int[15];
	private int[] after;
	private int[][] side = {};
	private long began, sideStop, leverAt = -10_000, moveAt, dropAt, lineAt, totalAt, boneAt = -10_000, shakeAt = -10_000;
	private int spinning, swapA = -1, swapB = -1, lit = -1, waveFrom = -1;
	private boolean waiting, showing, quick;
	private Runnable finish;
	private long missAt = -10_000;
	private float shake;
	double chips, plus = 1, times = 1, total;
	boolean counting, blank, big;

	Machine(HoardScreen screen)
	{
		s = screen;
	}

	void show(Snap state)
	{
		cues.clear();
		lines.clear();
		grid = state.grid.clone();
		from = grid;
		side = state.side;
		spinning = 0;
		swapA = swapB = lit = waveFrom = -1;
		waiting = showing = counting = big = false;
		finish = null;
		total = state.lastWin;
	}

	boolean busy()
	{
		return waiting || showing;
	}

	private void cue(long at, Runnable run)
	{
		cues.add(new Cue(at, run));
	}

	void tick(long now)
	{
		if (spinning != 0) Noise.SPIN.loop(now, s.rushing() ? 95 : 62, .9f + .1f * Integer.bitCount(spinning));
		while (!cues.isEmpty() && cues.getFirst().at <= now) cues.removeFirst().run.run();
		if (showing && cues.isEmpty()) showing = false;
	}

	void hurry()
	{
		cues.clear();
		showing = false;
		waiting = false;
		spinning = 0;
		lit = -1;
		swapA = swapB = -1;
		if (after != null) grid = after;
		counting = false;
		if (finish != null) finish.run();
	}

	void spin(long now)
	{
		hurry();
		from = grid;
		after = null;
		began = now;
		leverAt = now;
		waiting = true;
		spinning = 31;
		for (int i = 0; i < 5; i++) stop[i] = Long.MAX_VALUE;
		sideStop = Long.MAX_VALUE;
		lines.clear();
		big = false;
		chips = 0;
		plus = s.catalog.base;
		times = 1;
		counting = false;
		blank = false;
		Noise.LEVER.play();
	}

	void cancel()
	{
		finish = null;
		hurry();
		grid = from;
	}

	private static int[] ints(JsonElement element)
	{
		JsonArray array = element.getAsJsonArray();
		int[] out = new int[array.size()];
		for (int i = 0; i < out.length; i++) out[i] = array.get(i).getAsInt();
		return out;
	}

	private static boolean teases(int[] board, int reel)
	{
		if (reel < 2) return false;
		for (int row = 0; row < 15; row += 5)
		{
			boolean same = board[row] != 8;
			for (int col = 1; col < reel; col++) same &= board[row + col] == board[row];
			if (same && (reel > 2 || board[row] >= 6)) return true;
		}
		return false;
	}

	void land(JsonObject event, long now)
	{
		String kind = event.get("e").getAsString();
		cues.clear();
		waiting = false;
		showing = true;
		finish = null;
		lines.clear();
		chips = 0;
		plus = s.catalog.base;
		times = 1;
		big = !kind.equals("pull") || event.get("eaten").getAsDouble() > 0 || event.get("total").getAsDouble() >= s.shown.due * HoardScreen.BIG;
		quick = !big && s.rushing();
		if (!quick) total = 0;
		blank = event.get("blank").getAsBoolean();
		after = ints(event.get("grid"));
		for (JsonElement row : event.getAsJsonArray("lines"))
		{
			JsonArray line = row.getAsJsonArray();
			lines.add(new Line(line.get(0).getAsInt(), line.get(1).getAsInt(), line.get(2).getAsInt(), line.get(3).getAsDouble()));
		}
		JsonArray sides = event.getAsJsonArray("side");
		int[][] nextSide = new int[sides.size()][];
		for (int i = 0; i < nextSide.length; i++) nextSide[i] = ints(sides.get(i));
		long open = kind.equals("pull") ? began : now;
		long at = switch (kind)
		{
			case "pull" -> reels(event, nextSide, now);
			case "terminator" -> {
				int[] old = grid;
				from = old;
				began = now;
				spinning = s.shotReels;
				long stopAt = now + 420;
				for (int i = 0; i < 5; i++)
				{
					stop[i] = (spinning >> i & 1) == 1 ? stopAt += 130 : 0;
					if (stop[i] > 0) { int reel = i; cue(stop[i], () -> stopped(reel)); }
				}
				grid = after;
				yield stopAt + 120;
			}
			case "hyperion" -> {
				dropAt = now;
				boolean[] blown = new boolean[15];
				for (int cell = 0; cell < 15; cell++)
				{
					blown[cell] = grid[cell] <= 2 || grid[cell] == 8;
					if (blown[cell]) s.dust.sparks(cx(cell), cy(cell), 6, 90, TONE[grid[cell]]);
				}
				shake(now, 5);
				grid = after;
				cue(now + 330, () -> Noise.LAND.play(1.5f));
				yield now + 420;
			}
			default -> {
				swapA = s.swapA;
				swapB = s.swapB;
				moveAt = now;
				grid = after;
				yield now + 300;
			}
		};
		count(event, at, kind.equals("pull") ? open + Math.max(big ? 2_400 : 1_300, at - open + 400) : at + 1_100);
	}

	private long reels(JsonObject event, int[][] nextSide, long now)
	{
		long first = Math.max(began + (quick ? 130 : 220), now + 30);
		if (event.has("first") && !quick)
		{
			int[] lost = ints(event.get("first"));
			for (int i = 0; i < 5; i++) stop[i] = first;
			grid = lost;
			cue(first, () -> {
				Noise.STOP.play(.8f);
				s.pop("Again!", 320, WY + 60, 1.67f, Paint.GOLD, 600);
			});
			long again = first + 330;
			cue(again, () -> {
				from = lost;
				grid = after;
				began = again;
				for (int i = 0; i < 5; i++) stop[i] = again + 300 + i * 90L;
				Noise.LEVER.play(1.4f);
			});
			for (int i = 0; i < 5; i++) { int reel = i; cue(again + 300 + i * 90L, () -> stopped(reel)); }
			sideStop = again + 700;
			side(nextSide);
			return again + 300 + 4 * 90 + 110;
		}
		grid = after;
		long at = first;
		for (int i = 0; i < 5; i++)
		{
			int reel = i;
			if (!quick && teases(after, i))
			{
				cue(at + 60, () -> Noise.TEASE.play(1 + reel * .12f));
				at += 220;
			}
			stop[i] = at;
			cue(at, () -> stopped(reel));
			at += quick ? 30 : 75;
		}
		if (nextSide.length > 0)
		{
			sideStop = at;
			at += quick ? 20 : 110;
		}
		side(nextSide);
		return at;
	}

	private void side(int[][] next)
	{
		if (next.length == 0) return;
		if (!quick) cue(sideStop, () -> Noise.STOP.play(1.3f));
		side = next;
	}

	private void stopped(int reel)
	{
		if (!quick || reel == 4) Noise.STOP.play(.9f + reel * .07f);
		spinning &= ~(1 << reel);
	}

	private void count(JsonObject event, long at, long end)
	{
		JsonArray steps = event.getAsJsonArray("steps");
		int beats = lines.size() + steps.size();
		cue(at - 1, () -> {
			spinning = 0;
			swapA = swapB = -1;
			counting = !quick && !lines.isEmpty();
			if (!lines.isEmpty()) return;
			total = 0;
			missAt = s.now;
		});
		double eaten = event.get("eaten").getAsDouble();
		if (event.get("nihil").getAsInt() > 0) cue(at, () -> {
			Noise.NIHIL.play();
			if (eaten <= 0) return;
			shake(s.now, 6);
			s.flash(0xFF14041F, 700);
			s.pop("Nihil took " + Paint.money(eaten), 320, WY + 50, 1.33f, 0xFFC08BFF, 1_400);
		});
		if (beats == 0)
		{
			cue(at + 60, () -> {});
			return;
		}
		double paid = event.get("total").getAsDouble();
		finish = () -> {
			finish = null;
			lit = lines.size();
			total = paid;
			totalAt = s.now;
			s.won(paid, lines.size(), blank, quick);
		};
		if (quick)
		{
			for (JsonElement step : steps) s.fired(step.getAsJsonObject().get("i").getAsInt(), "", 0);
			cue(at, () -> { lineAt = s.now; finish.run(); });
			return;
		}
		long beat = Math.clamp((end - at) / beats, 40, 150);
		long when = at;
		lineAt = at;
		for (int i = 0; i < lines.size(); i++)
		{
			int index = i;
			cue(when, () -> {
				Line line = lines.get(index);
				lit = index;
				lineAt = s.now;
				chips += line.pay;
				Noise.LINE.play(Noise.note(Math.min(index, 14)));
				if (line.pattern < 8) for (int cell : cells(line)) s.dust.sparks(cx(cell), cy(cell), 2, 45, TONE[line.symbol]);
				if (line.pattern == 7) shake(s.now, 9);
			});
			when += beat;
		}
		int[] rung = {0};
		for (JsonElement element : steps)
		{
			JsonObject step = element.getAsJsonObject();
			int from = step.get("i").getAsInt();
			String kind = step.get("k").getAsString();
			double value = step.get("v").getAsDouble();
			cue(when, () -> {
				lit = lines.size();
				step(from, kind, value, rung[0]++);
			});
			when += beat;
		}
		cue(when + 40, () -> finish.run());
		cue(when + (big ? 700 : 260), () -> counting = false);
	}

	private void step(int from, String kind, double value, int rung)
	{
		String text;
		int color;
		if (kind.equals("+"))
		{
			plus += value;
			text = (value > 0 ? "+" : "") + Paint.number(value) + " mult";
			color = Paint.MULT;
			Noise.MULT.play(Noise.note(Math.min(rung, 12)) * .9f);
		}
		else if (kind.equals("x"))
		{
			times *= value;
			text = "x" + Paint.number(value);
			color = value < 1 ? Paint.MUTED : 0xFFFF8A3C;
			if (value < 1) Noise.BAD.play();
			else Noise.TIMES.play(Noise.note(Math.min(rung, 14)));
			if (value >= 3) shake(s.now, 3);
		}
		else
		{
			chips += value;
			text = "+" + Paint.money(value);
			color = Paint.CHIP;
			Noise.COIN.play();
		}
		if (from >= 0) s.fired(from, text, color);
		else if (from == -4) s.pop(text, 24, 146, 1, color, 700);
		else if (from == -5) s.pop(text, 96, 60, 1, color, 700);
		else if (from == -7) s.pop(text, 181, HoardScreen.RUSH_Y, 1, color, 700);
		else if (from == -8) s.pop(text, 181, HoardScreen.BELL_Y, 1, color, 700);
		else s.pop(text, 320 + (rung % 3 - 1) * 58, WY + 104, 1, color, 600);
	}

	void bone(double amount, long now)
	{
		cues.clear();
		showing = big = true;
		boneAt = now;
		Noise.SWING.play(.8f);
		cue(now + 420, () -> Noise.SWING.play(1.2f));
		finish = () -> {
			finish = null;
			total = amount;
			totalAt = s.now;
			s.won(amount, 1, false, false);
		};
		cue(now + 760, () -> finish.run());
		cue(now + 1_050, () -> {});
	}

	void gild(int symbol, long now)
	{
		waveFrom = symbol;
		dropAt = now;
		Noise.EYE.play(1.2f);
		for (int cell = 0; cell < 15; cell++) if (grid[cell] == symbol) s.dust.sparks(cx(cell), cy(cell), 8, 80, Paint.GOLD);
	}

	void shake(long now, float force)
	{
		shakeAt = now;
		shake = force;
	}

	float shakeX(long now)
	{
		float left = 1 - Paint.part(now, shakeAt, 380);
		return left <= 0 ? 0 : (float) Math.sin(now * .09) * shake * left;
	}

	static float cx(int cell)
	{
		return WX + cell % 5 * CELL + 20;
	}

	static float cy(int cell)
	{
		return WY + cell / 5 * CELL + 20;
	}

	private static int[] cells(Line line)
	{
		int at = line.at;
		return switch (line.pattern)
		{
			case 0, 1, 2 -> {
				int[] out = new int[at % 10];
				for (int i = 0; i < out.length; i++) out[i] = at / 100 * 5 + at / 10 % 10 + i;
				yield out;
			}
			case 3 -> new int[]{at, at + 5, at + 10};
			case 4 -> at < 3 ? new int[]{at, at + 6, at + 12} : new int[]{at + 7, at + 3, at - 1};
			case 5 -> at == 0 ? new int[]{0, 6, 12, 8, 4} : new int[]{10, 6, 2, 8, 14};
			case 6 -> new int[]{at, at + 1, at + 2, at + 7, at + 12, at + 11, at + 10, at + 5, at};
			case 7 -> new int[]{0, 1, 2, 3, 4, 9, 8, 7, 6, 5, 10, 11, 12, 13, 14};
			case 8 -> {
				int k = at % 100;
				yield k < 10 ? new int[]{k * 3, k * 3 + 1, k * 3 + 2} : k < 20 ? new int[]{k - 10, k - 7, k - 4} : k == 20 ? new int[]{0, 4, 8} : new int[]{6, 4, 2};
			}
			default -> new int[]{0, 1, 2, 5, 4, 3, 6, 7, 8};
		};
	}

	int cellAt(float x, float y)
	{
		int col = (int) Math.floor((x - WX) / CELL);
		int row = (int) Math.floor((y - WY) / CELL);
		return col < 0 || col > 4 || row < 0 || row > 2 ? -1 : row * 5 + col;
	}

	private boolean gold(int symbol)
	{
		return (s.shown.gold >> symbol & 1) == 1 || symbol == waveFrom;
	}

	private void symbol(int symbol, float x, float y, float grow, float alpha)
	{
		if (gold(symbol)) Paint.rect(x - 20, y - 20, 40, 40, Paint.alpha(0xFFFFB81E, alpha * (.26f + .1f * (float) Math.sin(s.now / 260.0 + x))));
		Paint.sprite("icon/" + s.reel(symbol), x, y, 38, 38, grow, grow, 0, Paint.alpha(gold(symbol) ? 0xFFFFE08A : Paint.WHITE, alpha));
		int level = alpha < 1 || symbol > 7 ? 0 : s.shown.level(symbol);
		if (level == 0) return;
		int doubled = Math.min(4, level / s.catalog.doubles);
		int steps = level % s.catalog.doubles;
		float at = x - (doubled * 6 + steps * 4 - 1) / 2f;
		Paint.rect(at - 1, y + 10, doubled * 6 + steps * 4 + 1, 5, 0xC8100A06);
		for (int i = 0; i < doubled; i++, at += 6) Paint.rect(at, y + 11, 5, 3, 0xFF5CE8C4);
		for (int i = 0; i < steps; i++, at += 4) Paint.rect(at, y + 11, 3, 3, Paint.GOLD);
	}

	private static int filler(int col, int row, long seed)
	{
		long hash = (col * 73_856_093L ^ row * 19_349_663L ^ seed * 83_492_791L) & 0x7FFFFFFF;
		return (int) (hash % 100 < 60 ? hash % 4 : hash % 8);
	}

	private void reel(int col, long now)
	{
		float left = WX + col * CELL + 20;
		boolean dark = s.shown.dark == col && s.shown.phase.equals("play");
		boolean turning = (spinning >> col & 1) == 1 && now < stop[col];
		if (!turning)
		{
			float bounce = 0;
			if (stop[col] > 0 && now - stop[col] < 240 && now >= stop[col]) bounce = (float) Math.sin((now - stop[col]) / 240.0 * Math.PI) * 5 * (1 - (now - stop[col]) / 240f);
			for (int row = 0; row < 3; row++)
			{
				int cell = row * 5 + col;
				if (cell == swapA || cell == swapB) continue;
				float drop = dropAt > 0 && now - dropAt < 430 && waveFrom < 0 ? (1 - Paint.back(Paint.part(now, dropAt, 420))) * -90 : 0;
				float grow = 1;
				if (lit >= 0 && lit < lines.size() && lines.get(lit).pattern < 8) for (int hot : cells(lines.get(lit))) if (hot == cell) grow = 1 + .22f * (1 - Paint.part(now, lineAt, 200));
				boolean shown = !dark || lit >= 0 && grow > 1;
				symbol(grid[cell], left, WY + row * CELL + 20 + bounce + drop, grow, shown ? 1 : .07f);
			}
			return;
		}
		boolean unknown = stop[col] == Long.MAX_VALUE;
		float gone = (now - began) * SPEED;
		float whole = unknown ? 0 : Math.round((stop[col] - began) * SPEED / CELL) * CELL;
		float ahead = unknown ? 0 : whole * (1 - (now - began) / (float) (stop[col] - began));
		float offset = unknown ? -(gone % CELL) : ahead % CELL;
		int first = unknown ? -(int) (gone / CELL) : (int) (ahead / CELL);
		int last = unknown ? 0 : Math.round(whole / CELL);
		for (int row = -1; row < 4; row++)
		{
			int strip = first + row;
			int symbol;
			if (!unknown && strip >= 0 && strip < 3) symbol = grid[strip * 5 + col];
			else if (unknown ? strip >= 0 && strip < 3 : strip >= last && strip < last + 3) symbol = from[(unknown ? strip : strip - last) * 5 + col];
			else symbol = filler(col, strip, began);
			float y = WY + row * CELL + 20 - offset;
			if (dark) continue;
			symbol(symbol, left, y - 7, 1, .28f);
			symbol(symbol, left, y, 1, .85f);
		}
		if (stop[col] != Long.MAX_VALUE && teases(grid, col) && now > stop[col] - 330) Paint.outline(left - 21, WY - 1, 42, 126, 1.5f, Paint.alpha(Paint.GOLD, .6f + .4f * (float) Math.sin(now / 40.0)));
	}

	void draw(long now)
	{
		float dx = shakeX(now);
		var pose = Paint.g.pose();
		pose.pushMatrix();
		pose.translate(dx, 0);
		Paint.rect(WX - 1, WY - 1, 210, 126, 0xFF0D0906);
		Paint.clip(WX, WY, 208, 124);
		for (int col = 0; col < 5; col++)
		{
			Paint.rect(WX + col * CELL, WY, 40, 124, col % 2 == 0 ? 0xFF241A12 : 0xFF2A1F15);
			reel(col, now);
		}
		if (swapA >= 0 && swapB >= 0)
		{
			float t = Paint.ease(Paint.part(now, moveAt, 260));
			symbol(grid[swapB], cx(swapA) + (cx(swapB) - cx(swapA)) * t, cy(swapA) + (cy(swapB) - cy(swapA)) * t, 1.1f, 1);
			symbol(grid[swapA], cx(swapB) + (cx(swapA) - cx(swapB)) * t, cy(swapB) + (cy(swapA) - cy(swapB)) * t, 1.1f, 1);
		}
		Paint.rect(WX, WY, 208, 9, 0x66000000);
		Paint.rect(WX, WY + 9, 208, 6, 0x33000000);
		Paint.rect(WX, WY + 116, 208, 8, 0x66000000);
		drawLines(now);
		Paint.unclip();
		Paint.image("scene/machine", X, Y, 320, 240);
		bulbs(now);
		plate(now);
		lever(now);
		if (now - boneAt < 800)
		{
			float t = Paint.part(now, boneAt, 780);
			float out = (float) Math.sin(t * Math.PI);
			Paint.sprite("icon/bonemerang", 60 + 440 * out, 250 - 120 * (float) Math.sin(t * Math.PI * 2) * (t < .5f ? 1 : .4f), 32, 32, 1.4f, 1.4f, now / 45f, Paint.WHITE);
		}
		pose.popMatrix();
		if (waveFrom >= 0 && now - dropAt > 700 && s.settled()) waveFrom = -1;
	}

	private void drawLines(long now)
	{
		if (lit < 0) return;
		int upTo = Math.min(lit, lines.size() - 1);
		for (int i = 0; i <= upTo; i++)
		{
			Line line = lines.get(i);
			if (line.pattern >= 8) continue;
			boolean hot = i == lit || quick && lit == lines.size();
			if (!hot && upTo - i > 5) continue;
			int[] cells = cells(line);
			int color = Paint.alpha(TONE[line.symbol], hot ? 1 : .45f);
			for (int k = 1; k < cells.length; k++) Paint.line(cx(cells[k - 1]), cy(cells[k - 1]), cx(cells[k]), cy(cells[k]), hot ? 3 : 1.4f, color);
			if (!hot) continue;
			float grow = 1.5f * (1 - Paint.part(now, lineAt, 180));
			for (int cell : cells) Paint.outline(cx(cell) - 20 - grow, cy(cell) - 20 - grow, 40 + grow * 2, 40 + grow * 2, 1.7f, color);
		}
	}

	private void bulbs(long now)
	{
		double full = s.shown.heatCap <= 0 ? 0 : s.shown.heat / s.shown.heatCap;
		int on = (int) Math.round(full * BULBS.length);
		boolean party = total > 0 && now - totalAt < 900;
		for (int i = 0; i < BULBS.length; i++)
		{
			boolean lit = party ? (i + now / 70) % 3 == 0 : i < on || spinning != 0 && (i + now / 90) % 9 == 0;
			Paint.image(lit ? "scene/bulb_on" : "scene/bulb_off", X + BULBS[i][0] - 4.5f, Y + BULBS[i][1] - 4.5f, 9, 9);
		}
	}

	private void plate(long now)
	{
		float y = Y + 195;
		if (counting && total == 0)
		{
			String left = Paint.money(chips);
			String right = Paint.number(plus * times);
			Paint.rect(X + 74, Y + 193, 84, 12, 0xFF1C3A52);
			Paint.rect(X + 162, Y + 193, 84, 12, 0xFF5A1E18);
			Paint.center(left, X + 116, y, 1, Paint.CHIP);
			Paint.center("x", X + 160, y, 1, Paint.CREAM);
			Paint.center(right, X + 204, y, 1, Paint.MULT);
			return;
		}
		if (total > 0 && now - totalAt < 2_600)
		{
			float pop = 1 - Paint.part(now, totalAt, 220);
			Paint.center(Paint.money(big ? total * Paint.ease(Paint.part(now, totalAt, 700)) : total), X + 160, y - pop * 2, 1 + pop * .5f, Paint.GOLD);
			return;
		}
		String text = now - missAt < 420 && !s.rushing() ? "No line" : s.prompt();
		Paint.center(text, X + 160, y, 1, spinning != 0 ? Paint.MUTED : Paint.CREAM);
	}

	private void lever(long now)
	{
		long gone = now - leverAt;
		int frame = gone < 0 || gone > 620 ? 0 : gone < 130 ? (int) (gone * 5 / 130) : gone < 300 ? 4 : Math.max(0, 4 - (int) ((gone - 300) / 64));
		Paint.image("scene/lever_" + Math.min(4, frame), X + 300, Y + 36, 48, 130, s.canPull() ? Paint.WHITE : 0xFF9A948C);
	}

	void drawSides(long now)
	{
		for (int i = 0; i < side.length; i++)
		{
			float x = SIDE_AT[i][0];
			float y = SIDE_AT[i][1];
			Paint.rect(x + 16, y + 23, 76, 76, 0xFF1A120C);
			Paint.clip(x + 17, y + 24, 74, 74);
			boolean turning = now < sideStop && (waiting || showing);
			for (int cell = 0; cell < 9; cell++)
			{
				float cx = x + 17 + cell % 3 * 25 + 12;
				float cy = y + 24 + cell / 3 * 25 + 12;
				int symbol = turning ? filler(cell % 3 + i * 7, cell / 3 - (int) ((now - began) / 45), began) : side[i][cell];
				float slide = turning ? (now - began) % 45 / 45f * 25 - 12 : 0;
				Paint.sprite("small/" + s.reel(symbol), cx, cy + slide, 24, 24, 1, 1, 0, Paint.alpha(Paint.WHITE, turning ? .7f : 1));
			}
			if (lit >= 0 && lit < lines.size() && lines.get(lit).pattern >= 8 && lines.get(lit).at / 100 == i)
			{
				Line line = lines.get(lit);
				int[] cells = cells(line);
				for (int k = 1; k < cells.length; k++) Paint.line(x + 29 + cells[k - 1] % 3 * 25, y + 36 + cells[k - 1] / 3 * 25, x + 29 + cells[k] % 3 * 25, y + 36 + cells[k] / 3 * 25, 2.5f, TONE[line.symbol]);
			}
			Paint.unclip();
			Paint.image(i == 0 ? "scene/side_machine" : "scene/side_machine_2", x, y, 108, 128);
		}
	}
}
