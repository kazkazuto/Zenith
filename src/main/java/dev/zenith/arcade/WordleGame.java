package dev.zenith.arcade;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Wordle: guess the five-letter word in six tries. Green is the right letter in the right place, yellow is in the word
 * somewhere else, grey isn't in it. A daily word (the same for everyone each day, with a streak) or unlimited practice.
 */
public final class WordleGame implements Game {
	private static List<String> answers;
	private static Set<String> valid;
	private static final int GREEN = 0xFF4CAF50, YELLOW = 0xFFE0B020, GREY = 0xFF4E4E5C, EMPTY = 0xFF1A1A24;

	private String answer;
	private final List<String> guesses = new ArrayList<>();
	private final StringBuilder typing = new StringBuilder();
	private boolean daily, done, win;
	private float flip = 99, shakeRow, bounce = 99;
	private String message = "";
	private float messageLeft;
	private final Fx.Particles fx = new Fx.Particles();

	public WordleGame() {
		load();
		start(true);
	}

	private static void load() {
		if (answers != null) return;
		answers = read("answers.txt");
		valid = new HashSet<>(read("valid.txt"));
		valid.addAll(answers);
	}

	private static List<String> read(String name) {
		List<String> out = new ArrayList<>();
		try (InputStream in = WordleGame.class.getResourceAsStream("/assets/zenith/arcade/" + name)) {
			if (in != null) for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) if (l.trim().length() == 5) out.add(l.trim().toLowerCase(Locale.ROOT));
		} catch (Exception ignored) {
		}
		if (out.isEmpty()) out.add("zenit".substring(0, 5));
		return out;
	}

	private static String today() {
		return LocalDate.now().toString();
	}

	private void start(boolean daily) {
		this.daily = daily;
		guesses.clear();
		typing.setLength(0);
		done = win = false;
		flip = 99;
		bounce = 99;
		if (daily) {
			long day = LocalDate.now().toEpochDay();
			answer = answers.get((int) Math.floorMod(day * 2654435761L, answers.size()));
			if (ArcadeData.get().wordle.lastDay.equals(today())) {
				done = true;
				message = "You've played today's word: back tomorrow, or press Tab for practice";
				messageLeft = 6;
			}
		} else answer = answers.get(Fx.RANDOM.nextInt(answers.size()));
	}

	@Override
	public String title() {
		var s = ArcadeData.get().wordle;
		return "Wordle " + (daily ? "· Daily" : "· Practice") + "   Streak " + s.streak + "  (best " + s.bestStreak + ")";
	}

	/** Colours for a guess: 2 green, 1 yellow, 0 grey (with repeated letters counted properly). */
	private int[] score(String guess) {
		int[] out = new int[5];
		int[] left = new int[26];
		for (int i = 0; i < 5; i++) {
			if (guess.charAt(i) == answer.charAt(i)) out[i] = 2;
			else left[answer.charAt(i) - 'a']++;
		}
		for (int i = 0; i < 5; i++)
			if (out[i] == 0 && left[guess.charAt(i) - 'a'] > 0) {
				out[i] = 1;
				left[guess.charAt(i) - 'a']--;
			}
		return out;
	}

	private int keyState(char c) {
		int best = -1;
		for (String gss : guesses) {
			int[] s = score(gss);
			for (int i = 0; i < 5; i++) if (gss.charAt(i) == c) best = Math.max(best, s[i]);
		}
		return best;
	}

	private void submit() {
		if (done || flip < 1.25f) return;
		String gss = typing.toString();
		if (gss.length() < 5) {
			say("Not enough letters");
			shakeRow = 0.4f;
			return;
		}
		if (!valid.contains(gss)) {
			say("Not in the word list");
			shakeRow = 0.4f;
			Fx.sound(SoundEvents.VILLAGER_NO, 1f, 0.6f);
			return;
		}
		guesses.add(gss);
		typing.setLength(0);
		flip = 0;
		Fx.sound(SoundEvents.BOOK_PAGE_TURN, 1f, 0.8f);
		var s = ArcadeData.get().wordle;
		if (gss.equals(answer)) {
			done = win = true;
		} else if (guesses.size() == 6) done = true;
		if (done && daily) {
			s.lastDay = today();
			s.played++;
			if (win) {
				s.won++;
				s.streak++;
				s.bestStreak = Math.max(s.bestStreak, s.streak);
				s.dist[guesses.size() - 1]++;
			} else s.streak = 0;
			ArcadeData.save();
		}
	}

	private void say(String m) {
		message = m;
		messageLeft = 2;
	}

	@Override
	public void render(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, float dt) {
		int tile = Math.min(32, (h - 120) / 6), gap = 4;
		int gw = tile * 5 + gap * 4, gx = x + (w - gw) / 2, gy = y + 10;
		flip += dt;
		bounce += dt;
		shakeRow = Math.max(0, shakeRow - dt);
		messageLeft -= dt;
		for (int r = 0; r < 6; r++) {
			String row = r < guesses.size() ? guesses.get(r) : r == guesses.size() ? typing.toString() : "";
			int[] sc = r < guesses.size() ? score(guesses.get(r)) : null;
			boolean current = r == guesses.size() && !done;
			int sx = current && shakeRow > 0 ? Math.round((float) Math.sin(shakeRow * 60) * 5 * shakeRow * 2.5f) : 0;
			for (int c = 0; c < 5; c++) {
				int tx = gx + c * (tile + gap) + sx, ty = gy + r * (tile + gap);
				char ch = c < row.length() ? row.charAt(c) : ' ';
				int color = EMPTY;
				float squash = 1;
				boolean last = r == guesses.size() - 1;
				if (sc != null) {
					float t = last ? (flip - c * 0.18f) / 0.35f : 9;
					if (t < 0) color = EMPTY;
					else if (t < 0.5f) {
						squash = 1 - t * 2;
						color = EMPTY;
					} else {
						squash = Math.min(1, (t - 0.5f) * 2);
						color = sc[c] == 2 ? GREEN : sc[c] == 1 ? YELLOW : GREY;
						if (last && t < 1.0f && t > 0.5f && c == 0 && squash < 0.2f) Fx.sound(SoundEvents.NOTE_BLOCK_HAT.value(), 1.4f, 0.3f);
					}
				}
				int by = 0;
				if (win && last && sc != null && flip > 1.3f) {
					float bt = flip - 1.3f - c * 0.1f;
					if (bt > 0 && bt < 0.4f) by = -Math.round((float) Math.sin(bt / 0.4 * Math.PI) * tile * 0.4f);
				}
				int hh = Math.max(1, Math.round(tile * squash));
				int border = ch != ' ' && sc == null ? 0xFF8A8A9A : 0xFF2A2A36;
				Draw.rect(g, tx - 1, ty - 1 + (tile - hh) / 2 + by, tile + 2, hh + 2, color == EMPTY ? border : color);
				Draw.rect(g, tx, ty + (tile - hh) / 2 + by, tile, hh, color);
				if (win && last && color == GREEN) Fx.rgbBox(g, tx, ty + by, tile, tile, 0x00000000, c * 0.1f, 1);
				if (ch != ' ' && squash > 0.3f) Fx.text(g, String.valueOf(Character.toUpperCase(ch)), tx + tile / 2f, ty + tile / 2f - 6 * tile / 30f + by, tile / 16f, 0xFFFFFFFF, 0, true);
			}
		}
		// keyboard
		String[] rows = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
		int kw = Math.min(22, (w - 40) / 11), kh = 20, ky = gy + 6 * (tile + gap) + 10;
		hits.clear();
		for (int r = 0; r < 3; r++) {
			int n = rows[r].length() + (r == 2 ? 2 : 0);
			int rw = rows[r].length() * (kw + 3) + (r == 2 ? (int) (kw * 1.6f + 3) * 2 : 0);
			int kx = x + (w - rw) / 2;
			if (r == 2) {
				key(g, kx, ky + r * (kh + 4), (int) (kw * 1.6f), kh, "ENTER", 257, -1, mx, my);
				kx += (int) (kw * 1.6f) + 3;
			}
			for (char c : rows[r].toCharArray()) {
				key(g, kx, ky + r * (kh + 4), kw, kh, String.valueOf(Character.toUpperCase(c)), c, keyState(c), mx, my);
				kx += kw + 3;
			}
			if (r == 2) key(g, kx, ky + r * (kh + 4), (int) (kw * 1.6f), kh, "DEL", 259, -1, mx, my);
		}
		if (done && flip > 1.6f && !win && guesses.size() == 6) {
			message = "The word was " + answer.toUpperCase(Locale.ROOT) + "  ·  " + (daily ? "Tab: practice" : "Space: next word");
			messageLeft = 1;
		}
		if (win && flip > 1.2f && flip - dt <= 1.2f) {
			Fx.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.8f);
			for (int i = 0; i < 6; i++) fx.burst(x + w * (0.2f + i * 0.12f), gy + 40, 20, 0, 120, 3);
		}
		if (win && flip > 1.6f) {
			String[] praise = {"GENIUS!", "MAGNIFICENT!", "IMPRESSIVE!", "SPLENDID!", "GREAT!", "PHEW!"};
			Fx.rainbowText(g, praise[guesses.size() - 1], x + w / 2f, gy + 6 * (tile + gap) / 2f - 14, 2.4f, true);
			message = daily ? "Streak " + ArcadeData.get().wordle.streak + "  ·  Tab: practice" : "Space: next word";
			messageLeft = 1;
		}
		fx.draw(g, dt);
		if (messageLeft > 0) {
			int mw = Fx.font().width(message) + 16;
			Draw.round(g, x + (w - mw) / 2, gy - 2 + 6 * (tile + gap) - 2, mw, 14, 4, 0xEE000000);
			Fx.text(g, message, x + w / 2f, gy + 6 * (tile + gap) + 1, 1f, 0xFFFFFFFF, 0, false);
		}
		Fx.text(g, (daily ? "Daily word" : "Practice") + "  ·  Tab: " + (daily ? "practice" : "daily"), x + w - 8, y + 4, 0.75f, 0x88FFFFFF, 1, false);
	}

	private final List<int[]> hits = new ArrayList<>();

	private void key(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int code, int state, int mx, int my) {
		boolean over = mx >= x && mx < x + w && my >= y && my < y + h;
		int col = state == 2 ? GREEN : state == 1 ? YELLOW : state == 0 ? 0xFF24242C : over ? 0xFF6A6A7C : 0xFF4A4A5A;
		Draw.round(g, x, y, w, h, 3, col);
		Fx.text(g, label, x + w / 2f, y + h / 2f - 4, label.length() > 1 ? 0.7f : 1f, 0xFFFFFFFF, 0, false);
		hits.add(new int[]{x, y, w, h, code});
	}

	private void type(int code) {
		if (code == 257) submit();
		else if (code == 259) {
			if (typing.length() > 0 && !done) typing.setLength(typing.length() - 1);
		} else if (code >= 'a' && code <= 'z' && typing.length() < 5 && !done) {
			typing.append((char) code);
			Fx.sound(SoundEvents.WOODEN_BUTTON_CLICK_ON, 1.5f, 0.3f);
		}
	}

	@Override
	public boolean click(double mx, double my, int button) {
		for (int[] k : hits)
			if (mx >= k[0] && mx < k[0] + k[2] && my >= k[1] && my < k[1] + k[3]) {
				type(k[4]);
				return true;
			}
		return false;
	}

	@Override
	public boolean key(int key) {
		if (key == 257 || key == 335) {
			if (done && !daily) start(false);
			else type(257);
			return true;
		}
		if (key == 259) {
			type(259);
			return true;
		}
		if (key == 32 && done && !daily) {
			start(false);
			return true;
		}
		if (key == 258) {
			start(!daily);
			return true;
		}
		return false;
	}

	@Override
	public boolean chr(int cp) {
		char c = Character.toLowerCase((char) cp);
		if (c >= 'a' && c <= 'z') {
			type(c);
			return true;
		}
		return false;
	}
}
