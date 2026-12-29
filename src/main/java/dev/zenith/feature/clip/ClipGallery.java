package dev.zenith.feature.clip;

import dev.zenith.feature.Screenshots;
import dev.zenith.feature.price.PriceMath;
import dev.zenith.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Path;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Your saved clips: find one, watch it, trim it, make it small enough for Discord. Nothing leaves this computer. */
public final class ClipGallery extends ClipPage {
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US).withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter FULL = DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.US).withZone(ZoneId.systemDefault());
	private static final int STRIP = 10;

	private enum Sort { NEWEST, OLDEST, VALUE, LENGTH, SIZE }
	private enum Show { ALL, STARRED, DROPS, MOMENTS, ASKED }

	private static Sort sort = Sort.NEWEST;
	private static Show show = Show.ALL;
	private final TextField search = new TextField(60), name = new TextField(90);
	private ClipStore.Clip open;
	private boolean sure, renaming, trimming;
	private String busy = "";
	private Path strip, still;
	private double from, to, length;
	/** Which end of the trim is held: 1 the start, 2 the end. */
	private int holding, trackX, trackW;
	private ClipPlayer player;
	/** Choosing several at once: which, and whether dragging adds them or takes them away. */
	private boolean picking, painting, adding, sureAll;
	private int lastX, lastY;
	private final Set<Path> picked = new LinkedHashSet<>();
	private final List<Tile> tiles = new ArrayList<>();

	private record Tile(Path file, int x, int y, int w, int h) {
	}

	private ClipGallery(Screen back) {
		super("Clips", back, 600);
	}

	public static void open() {
		var mc = Minecraft.getInstance();
		mc.setScreen(new ClipGallery(mc.screen instanceof ClipGallery ? null : mc.screen));
		ClipThat.work(() -> {
			ClipStore.refresh();
			return null;
		}, wrong -> {
		});
	}

	private static String title(ClipStore.Clip c) {
		return c.about().item.isEmpty() ? c.about().trigger.isEmpty() ? c.name() : c.about().trigger.equals("Voice") ? "Clipped by voice" : c.about().trigger.equals("Key") || c.about().trigger.equals("Menu") || c.about().trigger.equals("Command") ? "Your clip" : c.about().trigger : c.about().item;
	}

	static String time(double seconds) {
		long s = Math.round(seconds);
		return s / 60 + ":" + String.format(Locale.ROOT, "%02d", s % 60);
	}

	private List<ClipStore.Clip> shown() {
		String q = search.text().toLowerCase(Locale.ROOT).strip();
		List<ClipStore.Clip> out = new ArrayList<>();
		for (ClipStore.Clip c : ClipStore.all()) {
			String t = c.about().trigger;
			boolean asked = t.equals("Key") || t.equals("Menu") || t.equals("Command") || t.equals("Voice"), drop = t.equals("Drop") || t.equals("First find");
			if (switch (show) {
				case ALL -> false;
				case STARRED -> !c.about().star;
				case DROPS -> !drop;
				case MOMENTS -> asked || drop || t.isEmpty();
				case ASKED -> !asked;
			}) continue;
			if (q.isEmpty() || (c.name() + " " + c.about().item + " " + t + " " + c.about().source).toLowerCase(Locale.ROOT).contains(q)) out.add(c);
		}
		switch (sort) {
			case NEWEST -> {
			}
			case OLDEST -> Collections.reverse(out);
			case VALUE -> out.sort(Comparator.comparingDouble((ClipStore.Clip c) -> c.about().value).reversed());
			case LENGTH -> out.sort(Comparator.comparingDouble((ClipStore.Clip c) -> c.about().seconds).reversed());
			case SIZE -> out.sort(Comparator.comparingLong(ClipStore.Clip::size).reversed());
		}
		return out;
	}

	private static String nice(Enum<?> e) {
		return e.name().charAt(0) + e.name().substring(1).toLowerCase(Locale.ROOT);
	}

	@Override
	void draw(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		if (open != null) {
			one(g, x, y, w, bottom);
			return;
		}
		int right = x + w;
		x += button(g, x, y, "Done", false, null, this::onClose);
		int floor = bottom;
		if (w > 330) {
			Draw.text(g, font, "Clips", x + 3, y + 4, Theme.TEXT);
			x += font.width("Clips") + 10;
		}
		int sw = font.width("Setup") + 12, fw = font.width("Folder") + 12;
		button(g, right - sw, y, sw, "Setup", false, "FFmpeg, the folder and space", ClipSetupScreen::open);
		button(g, right - sw - fw - 4, y, fw, "Folder", false, null, () -> Util.getPlatform().openFile(ClipThat.folder().toFile()));
		box(g, search, "Search", x, y, right - sw - fw - 12 - x);
		x = px + 9;
		y += 30;
		x += button(g, x, y, "Show: " + nice(show), show != Show.ALL, null, () -> {
			show = Show.values()[(show.ordinal() + 1) % Show.values().length];
			scroll = 0;
		});
		x += button(g, x, y, "Sort: " + nice(sort), false, null, () -> {
			sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
			scroll = 0;
		});
		if (!ClipStore.all().isEmpty()) x += button(g, x, y, picking ? "Stop selecting" : "Select", picking, picking ? null : "Then click clips, or hold and drag over them", () -> pick(!picking));
		String used = ClipStore.all().size() + (ClipStore.all().size() == 1 ? " clip, " : " clips, ") + ClipThat.bytes(ClipStore.used());
		if (right - x > font.width(used)) Draw.textRight(g, font, used, right, y + 4, Theme.MUTED);
		y += 22;
		var clips = shown();
		tiles.clear();
		if (picking) bottom = several(g, clips, px + 9, w, floor);
		if (clips.isEmpty()) {
			Draw.textCentered(g, font, ClipStore.all().isEmpty() ? "No clips yet" : "Nothing matches", width / 2, (y + bottom) / 2 - 10, Theme.TEXT);
			if (ClipStore.all().isEmpty()) Draw.textCentered(g, font, Draw.fit(font, ClipThat.state(), w), width / 2, (y + bottom) / 2 + 4, Theme.MUTED);
			return;
		}
		x = px + 9;
		int gap = 6, cols = Math.max(1, (w + gap) / 136), cw = (w - 6 + gap) / cols - gap, ch = cw * 9 / 16, tall = ch + 27;
		int total = (clips.size() + cols - 1) / cols * (tall + gap);
		limit = Math.max(0, total - (bottom - y));
		if (painting && my > bottom - 14) scroll += 5;
		if (painting && my < y + 14) scroll -= 5;
		scroll = Math.clamp(scroll, 0, limit);
		dev.zenith.ui.Scrollbar.draw(g, right - 2, y, bottom - y, total, scroll, v -> scroll=v);
		g.enableScissor(px, y, px + pw, bottom);
		for (int i = scroll / (tall + gap) * cols; i < clips.size(); i++) {
			int cx = x + i % cols * (cw + gap), cy = y + i / cols * (tall + gap) - scroll;
			if (cy >= bottom) break;
			var c = clips.get(i);
			boolean over = my >= y && my < bottom && over(cx, cy, cw, tall);
			Draw.round(g, cx - 1, cy - 1, cw + 2, tall + 2, 5, over ? 0x30FFFFFF : 0x55081120);
			picture(g, c.picture(), cx, cy, cw, ch);
			if (c.about().seconds > 0) chip(g, time(c.about().seconds), cx + cw - 3, cy + ch - 13);
			if (c.about().test && !picking) chip(g, "TEST", cx + 3 + font.width("TEST") + 6, cy + 3);
			if (c.about().star) star(g, cx + cw - 12, cy + 4, true);
			Draw.text(g, font, Draw.fit(font, title(c), cw - 8), cx + 4, cy + ch + 4, Theme.TEXT);
			String left = DAY.format(Instant.ofEpochMilli(c.date())), end = c.about().value > 0 ? PriceMath.coins(c.about().value) : ClipThat.bytes(c.size());
			Draw.text(g, font, left, cx + 4, cy + ch + 15, Theme.MUTED);
			Draw.textRight(g, font, end, cx + cw - 4, cy + ch + 15, c.about().value > 0 ? 0xFFFFD385 : Theme.MUTED);
			int top = Math.max(y, cy), low = Math.min(bottom, cy + tall);
			boolean in = picking && picked.contains(c.file());
			if (in) {
				Draw.rect(g, cx, cy, cw, ch, 0x50000000 | FriendsScreen.accent(cx, cy) & 0xFFFFFF);
				Draw.roundOutline(g, cx - 1, cy - 1, cw + 2, tall + 2, 5, FriendsScreen.accent(cx, cy));
			}
			if (picking) {
				Draw.round(g, cx + 4, cy + 4, 11, 11, 3, in ? FriendsScreen.accent(cx, cy) : 0xC0060910);
				if (in) for (int[] d : new int[][]{{2, 5}, {3, 6}, {4, 7}, {5, 6}, {6, 5}, {7, 4}, {8, 3}}) Draw.rect(g, cx + 4 + d[0], cy + 3 + d[1], 1, 2, 0xFF101424);
			}
			if (low > top) {
				tiles.add(new Tile(c.file(), cx, top, cw, low - top));
				hit(cx, top, cw, low - top, () -> {
					if (!picking) {
						look(c);
						return;
					}
					painting = true;
					adding = !picked.contains(c.file());
					lastX = mx;
					lastY = my;
					paint(mx, my);
				});
			}
		}
		g.disableScissor();
	}

	private void pick(boolean on) {
		picking = on;
		painting = sureAll = false;
		picked.clear();
	}

	private void paint(int x, int y) {
		int steps = Math.max(1, Math.max(Math.abs(x - lastX), Math.abs(y - lastY)) / 8);
		for (int i = 1; i <= steps; i++)
			for (Tile t : tiles)
				if (Draw.inside(lastX + (x - lastX) * i / steps, lastY + (y - lastY) * i / steps, t.x, t.y, t.w, t.h)) {
					if (adding) picked.add(t.file);
					else picked.remove(t.file);
				}
		lastX = x;
		lastY = y;
		sureAll = false;
	}

	private interface Job {
		void run(ClipStore.Clip c) throws IOException, InterruptedException;
	}

	/** Does one thing to each picked clip, and carries on when one of them fails. */
	private void each(String doing, List<ClipStore.Clip> clips, String good, Job job) {
		busy = doing;
		ClipThat.work(() -> {
			int bad = 0, n = 0;
			String wrong = "";
			for (ClipStore.Clip c : clips) {
				int now = ++n;
				minecraft.execute(() -> busy = doing + " " + now + " of " + clips.size());
				try {
					job.run(c);
				} catch (IOException e) {
					bad++;
					wrong = e.getMessage();
					dev.zenith.Zenith.LOG.warn("{} failed for {}", doing, c.file(), e);
				}
			}
			if (bad > 0) throw new ClipMaker.Problem(bad + " of " + clips.size() + " didn't work: " + wrong);
			return null;
		}, wrong -> {
			after(wrong, good);
			Set<Path> left = new HashSet<>();
			for (ClipStore.Clip c : ClipStore.all()) left.add(c.file());
			picked.retainAll(left);
		});
	}

	/** What can be done with the picked clips, along the bottom. Returns where the clips have to end. */
	private int several(GuiGraphicsExtractor g, List<ClipStore.Clip> shown, int x, int w, int floor) {
		List<ClipStore.Clip> clips = ClipStore.all().stream().filter(c -> picked.contains(c.file())).toList();
		int n = clips.size();
		String many = n + (n == 1 ? " clip" : " clips");
		record Do(String label, boolean strong, String hint, Runnable press) {
		}
		List<Do> row = new ArrayList<>();
		String says = many + (n == 0 ? " selected" : ", " + ClipThat.bytes(clips.stream().mapToLong(ClipStore.Clip::size).sum()));
		if (!busy.isEmpty()) says = busy;
		else if (sureAll) {
			long stars = clips.stream().filter(c -> c.about().star).count();
			says = "Delete " + many + " for good?" + (stars > 0 ? " " + stars + " starred" : "");
			row.add(new Do("Cancel", false, null, () -> sureAll = false));
			row.add(new Do("Delete", true, null, () -> {
				sureAll = false;
				each("Deleting", clips, "Deleted " + many, ClipStore::delete);
			}));
		} else {
			boolean all = !shown.isEmpty() && shown.stream().allMatch(c -> picked.contains(c.file()));
			row.add(new Do(all ? "None" : "All", false, all ? null : "Everything shown here", () -> {
				if (all) picked.clear();
				else shown.forEach(c -> picked.add(c.file()));
			}));
			row.add(new Do("Copy files", false, "Then paste them into Discord or a folder", n == 0 ? null : () -> copy(clips)));
			boolean star = clips.stream().anyMatch(c -> !c.about().star);
			row.add(new Do(star || n == 0 ? "Star" : "Unstar", false, "Starred clips are never deleted by themselves", n == 0 ? null : () -> each("Starring", clips, null, c -> ClipStore.star(c, star))));
			List<ClipStore.Clip> voiced = clips.stream().filter(c -> c.about().voice).toList();
			boolean mute = voiced.stream().anyMatch(c -> !c.about().muted);
			if (!voiced.isEmpty()) row.add(new Do(mute ? "Mute my mic" : "Unmute my mic", false, mute ? "Keeps only the game's sound in them" : "Puts your voice back", () -> each(mute ? "Muting" : "Unmuting", voiced, mute ? "Your mic is out of them" : "Your mic is back in them", c -> ClipMaker.mute(c, mute))));
			List<ClipStore.Clip> large = clips.stream().filter(c -> c.size() > ClipMaker.DISCORD).toList();
			if (!large.isEmpty()) row.add(new Do("Shrink for Discord", false, "Saves copies under 10 MB", () -> each("Shrinking", large, "The smaller copies are in your clips", c -> ClipMaker.shrink(c, ClipThat.editor()))));
			row.add(new Do("Delete", false, null, n == 0 ? null : () -> sureAll = true));
		}
		int wide = row.stream().mapToInt(d -> font.width(d.label) + 16).sum() - 4, lines = 1, at = 0;
		boolean apart = wide + font.width(says) + 10 > w;
		if (apart) for (Do d : row) {
			int bw = font.width(d.label) + 16;
			if (at + bw - 4 > w) {
				lines++;
				at = 0;
			}
			at += bw;
		}
		int top = floor - (apart ? 12 + lines * 19 : 19) - 2;
		Draw.rect(g, x, top, w, 1, 0x38FFFFFF);
		Draw.text(g, font, Draw.fit(font, says, w), x, top + (apart ? 4 : 8), Theme.TEXT);
		int bx = apart ? x : x + w - wide, by = top + (apart ? 15 : 4);
		for (Do d : row) {
			int bw = font.width(d.label) + 12;
			if (bx + bw > x + w) {
				bx = x;
				by += 19;
			}
			bx += button(g, bx, by, d.label, d.strong, d.hint, d.press);
		}
		return top - 3;
	}

	private void chip(GuiGraphicsExtractor g, String text, int right, int y) {
		int w = font.width(text) + 6;
		Draw.round(g, right - w, y, w, 11, 3, 0xC0060910);
		Draw.text(g, font, text, right - w + 3, y + 2, 0xFFFFFFFF);
	}

	private static void star(GuiGraphicsExtractor g, int x, int y, boolean on) {
		int c = on ? 0xFFFFD34D : 0x80FFFFFF;
		String[] rows = {"....#....", "...###...", "#########", ".#######.", "..#####..", ".###.###.", ".#.....#."};
		for (int r = 0; r < rows.length; r++)
			for (int i = 0; i < 9; i++) {
				int from = i;
				while (i < 9 && rows[r].charAt(i) == '#') i++;
				if (i > from) Draw.rect(g, x + from, y + r, i - from, 1, c);
			}
	}

	private void halt() {
		if (player != null) player.close();
		player = null;
	}

	/** Plays or pauses, starting over at the end. */
	private void toggle(double start, double end) {
		if (player != null && !player.over()) {
			player.pause(!player.paused());
			return;
		}
		halt();
		player = new ClipPlayer(open.file(), start, end);
	}

	/** Plays or pauses the open clip: the kept part while trimming, otherwise all of it. */
	private void toggle() {
		var c = open;
		if (trimming) {
			if (length > 0) toggle(from, to);
		} else if (c.about().seconds > 0) toggle(0, c.about().seconds);
		else ClipThat.work(() -> {
			double all = ClipMaker.length(c);
			minecraft.execute(() -> {
				if (open == c && !trimming && minecraft.screen == this) toggle(0, all);
			});
			return null;
		}, wrong -> {
			if (wrong != null) after(wrong, null);
		});
	}

	private boolean playing() {
		return player != null && !player.paused() && !player.over();
	}

	/** The clip as it plays, or the picture given while it doesn't. A click plays and pauses it. */
	private void view(GuiGraphicsExtractor g, Path still, int x, int y, int w, int h) {
		if (player != null && !player.error().isEmpty()) {
			ClipThat.say(player.error(), false);
			halt();
		}
		if (player == null || !player.draw(g, x, y, w, h)) picture(g, still, x, y, w, h);
		if (!playing()) {
			int cx = x + w / 2, cy = y + h / 2;
			Draw.round(g, cx - 13, cy - 13, 26, 26, 13, over(x, y, w, h) ? 0xD0060910 : 0x90060910);
			for (int i = 0; i < 12; i++) Draw.rect(g, cx - 4 + i, cy - 6 + (i + 1) / 2, 1, 12 - (i + 1) / 2 * 2, 0xFFFFFFFF);
		}
		hit(x, y, w, h, this::toggle);
	}

	@Override
	public void removed() {
		halt();
		super.removed();
	}

	private void look(ClipStore.Clip c) {
		halt();
		open = c;
		sure = renaming = trimming = false;
		typing = null;
		strip = still = null;
	}

	/** The gallery again, or the clip an edit made. */
	private void after(String wrong, String good) {
		busy = "";
		if (wrong != null) ClipThat.say(wrong, false);
		else if (good != null) ClipThat.say(good, true);
	}

	private void one(GuiGraphicsExtractor g, int x, int y, int w, int bottom) {
		var c = open;
		int right = x + w;
		int nx = x + button(g, x, y, "Back", false, null, () -> {
			halt();
			if (trimming) trimming = false;
			else open = null;
			typing = null;
			renaming = false;
		});
		if (renaming) {
			int sw = font.width("Save") + 12;
			box(g, name, "Name", nx, y, right - nx - sw - 4);
			button(g, right - sw, y, sw, "Save", true, null, this::entered);
		} else {
			Draw.text(g, font, Draw.fit(font, title(c), right - nx - 24), nx + 3, y + 4, Theme.TEXT);
			star(g, right - 12, y + 4, c.about().star);
			hit(right - 16, y, 16, 16, () -> ClipThat.work(() -> {
				ClipStore.star(c, !c.about().star);
				return null;
			}, wrong -> after(wrong, null)));
			if (over(right - 16, y, 16, 16)) tip = c.about().star ? "Starred: never deleted by itself" : "Star it, so it is never deleted by itself";
		}
		if (trimming) {
			trim(g, c, x, y + 22, w, bottom);
			return;
		}
		int foot = w < 420 ? 40 : 20, info = 26;
		view(g, c.picture(), x, y + 22, w, bottom - foot - info - y - 24);
		if (player != null && c.about().seconds > 0) Draw.rect(g, x, bottom - foot - info - 4, (int) (w * Math.clamp(player.at() / c.about().seconds, 0, 1)), 2, FriendsScreen.accent(x, y));
		int iy = bottom - foot - info + 1;
		List<String> facts = new ArrayList<>();
		if (c.about().seconds > 0) facts.add(time(c.about().seconds));
		facts.add(ClipThat.bytes(c.size()));
		if (c.about().voice) facts.add(c.about().muted ? "Mic muted" : "Your mic is in it");
		if (c.about().width > 0) facts.add(c.about().width + "×" + c.about().height);
		if (!c.about().trigger.isEmpty()) facts.add(c.about().trigger);
		if (!c.about().source.isEmpty()) facts.add(c.about().source);
		if (c.about().value > 0) facts.add(PriceMath.coins(c.about().value));
		Draw.text(g, font, Draw.fit(font, String.join("  ·  ", facts), w), x, iy, Theme.TEXT);
		Draw.text(g, font, Draw.fit(font, FULL.format(Instant.ofEpochMilli(c.date())) + "  ·  " + c.file().getFileName(), w), x, iy + 11, Theme.MUTED);
		int by = bottom - foot + 3;
		if (!busy.isEmpty()) {
			Draw.text(g, font, busy, x, by + 4, Theme.MUTED);
			return;
		}
		if (sure) {
			Draw.text(g, font, "Delete this clip for good?", x, by + 4, Theme.TEXT);
			int dx = right - font.width("Delete") - 12;
			button(g, dx, by, "Delete", true, null, () -> {
				busy = "Deleting";
				halt();
				ClipThat.work(() -> {
					ClipPlayer.letGo();
					ClipStore.delete(c);
					return null;
				}, wrong -> {
					after(wrong, null);
					if (wrong == null) open = null;
				});
			});
			button(g, dx - font.width("Cancel") - 16, by, "Cancel", false, null, () -> sure = false);
			return;
		}
		int bx = x;
		record Do(String label, boolean strong, String hint, Runnable press) {
		}
		List<Do> row = new ArrayList<>(List.of(
				new Do(playing() ? "Pause" : "Play", true, "Or press Space", this::toggle),
				new Do("Open", false, "Opens it in your video player", () -> play(c)),
				new Do("Copy file", false, "Then paste it into Discord", () -> copy(c)),
				new Do("Trim", false, "Save a shorter copy", () -> startTrim(c)),
				new Do("Shrink for Discord", false, c.size() <= ClipMaker.DISCORD ? "It already fits under 10 MB" : "Save a copy under 10 MB", c.size() <= ClipMaker.DISCORD ? null : () -> {
					busy = "Making it smaller";
					ClipThat.work(() -> ClipMaker.shrink(c, ClipThat.editor()), wrong -> {
						after(wrong, "A copy that fits Discord is in your clips");
						if (wrong == null) look(ClipStore.all().getFirst());
					});
				}),
				new Do("Rename", false, null, () -> {
					name.set(c.name());
					renaming = true;
					typing = name;
				}),
				new Do("Delete", false, null, () -> sure = true)));
		if (c.about().voice) row.add(3, new Do(c.about().muted ? "Unmute my mic" : "Mute my mic", false, c.about().muted ? "Puts your voice back in" : "Keeps only the game's sound in it. You can put your voice back later", () -> {
			boolean on = !c.about().muted;
			busy = on ? "Muting your mic" : "Putting your mic back";
			halt();
			ClipThat.work(() -> {
				ClipPlayer.letGo();
				ClipMaker.mute(c, on);
				return null;
			}, wrong -> {
				after(wrong, on ? "Your mic is out of this clip" : "Your mic is back in this clip");
				if (wrong == null && open == c) ClipStore.all().stream().filter(o -> o.file().equals(c.file())).findFirst().ifPresent(o -> open = o);
			});
		}));
		for (Do d : row) {
			int bw = font.width(d.label) + 12;
			if (bx + bw > right) {
				bx = x;
				by += 19;
			}
			bx += button(g, bx, by, d.label, d.strong, d.hint, d.press);
		}
	}

	private static void play(ClipStore.Clip c) {
		Util.getPlatform().openFile(c.file().toFile());
	}

	private void copy(List<ClipStore.Clip> clips) {
		Thread.ofVirtual().start(() -> {
			boolean ok = Screenshots.filesToClipboard(clips.stream().map(c -> c.file().toFile()).toList());
			minecraft.execute(() -> ClipThat.say(ok ? "Copied " + clips.size() + (clips.size() == 1 ? " clip" : " clips") + ". Paste them where you like" : "Couldn't copy the files", ok));
		});
	}

	private void copy(ClipStore.Clip c) {
		Thread.ofVirtual().start(() -> {
			boolean ok = Screenshots.fileToClipboard(c.file().toFile());
			minecraft.execute(() -> ClipThat.say(ok ? "Copied. Paste it into Discord" : "Couldn't copy the file", ok));
		});
	}

	private void startTrim(ClipStore.Clip c) {
		halt();
		trimming = true;
		strip = still = null;
		length = 0;
		ClipThat.work(() -> {
			double all = ClipMaker.length(c);
			Path made = ClipMaker.strip(c, STRIP);
			minecraft.execute(() -> {
				length = to = all;
				from = 0;
				forget(made);
				strip = made;
			});
			return null;
		}, wrong -> {
			if (wrong == null) return;
			after(wrong, null);
			trimming = false;
		});
	}

	private int stills;

	/** Shows the picture at the end being moved, once it has stopped moving. */
	private void peek(double at) {
		int mine = ++stills;
		var c = open;
		ClipThat.work(() -> {
			if (mine != stills) return null;
			Path made = ClipMaker.still(c, at);
			minecraft.execute(() -> {
				forget(made);
				still = made;
			});
			return null;
		}, wrong -> {
		});
	}

	private void trim(GuiGraphicsExtractor g, ClipStore.Clip c, int x, int y, int w, int bottom) {
		int low = bottom - 72;
		view(g, still != null ? still : c.picture(), x, y, w, low - y - 6);
		trackX = x + 5;
		trackW = w - 10;
		if (strip == null) {
			Draw.textCentered(g, font, "Reading the clip", x + w / 2, low + 14, Theme.MUTED);
			return;
		}
		Picture p = picture(strip);
		Draw.rect(g, trackX, low, trackW, 34, 0xFF05070D);
		if (p.width > 0) g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, p.id, trackX, low, 0f, 0f, trackW, 34, trackW, 34);
		int a = trackX + (int) Math.round(from / length * trackW), b = trackX + (int) Math.round(to / length * trackW), accent = FriendsScreen.accent(x, low);
		Draw.rect(g, trackX, low, a - trackX, 34, 0xB0000000);
		Draw.rect(g, b, low, trackX + trackW - b, 34, 0xB0000000);
		Draw.rect(g, a, low, b - a, 1, accent);
		Draw.rect(g, a, low + 33, b - a, 1, accent);
		Draw.round(g, a - 4, low - 2, 5, 38, 2, accent);
		Draw.round(g, b, low - 2, 5, 38, 2, accent);
		if (player != null) Draw.rect(g, trackX + (int) Math.round(Math.clamp(player.at() / length, 0, 1) * trackW), low - 2, 1, 38, 0xFFFFFFFF);
		if (over(trackX, low - 3, trackW, 40) && mx > a + 7 && mx < b - 7) tip = "Click to play from here";
		hit(trackX - 5, low - 3, trackW + 10, 40, () -> {
			if (mx > a + 7 && mx < b - 7) {
				halt();
				toggle((mx - trackX) / (double) trackW * length, to);
				return;
			}
			halt();
			holding = Math.abs(mx - a) <= Math.abs(mx - b) ? 1 : 2;
			drag(mx);
		});
		Draw.text(g, font, String.format(Locale.US, "%.1fs to %.1fs", from, to), x, low + 44, Theme.TEXT);
		Draw.text(g, font, String.format(Locale.US, "%.1f seconds", to - from), x, low + 56, Theme.MUTED);
		if (!busy.isEmpty()) {
			Draw.textRight(g, font, busy, x + w, low + 50, Theme.MUTED);
			return;
		}
		int sw = font.width("Save copy") + 12;
		int plays = Math.max(font.width("Play"), font.width("Pause")) + 12;
		button(g, x + w - sw - plays - 4, low + 46, plays, playing() ? "Pause" : "Play", false, "Plays the part you keep. Or press Space", this::toggle);
		button(g, x + w - sw, low + 46, sw, "Save copy", true, "The original stays as it is", () -> {
			busy = "Trimming";
			double start = from, end = to;
			ClipThat.work(() -> ClipMaker.trim(c, start, end, ClipThat.editor()), wrong -> {
				after(wrong, "The trimmed copy is in your clips");
				if (wrong == null) look(ClipStore.all().getFirst());
			});
		});
	}

	private void drag(double x) {
		double at = Math.clamp((x - trackX) / trackW, 0, 1) * length;
		if (holding == 1) from = Math.min(at, Math.max(0, to - 1));
		else to = Math.max(at, Math.min(length, from + 1));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (painting) {
			paint((int) event.x(), (int) event.y());
			return true;
		}
		if (holding == 0) return super.mouseDragged(event, dx, dy);
		drag(event.x());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (holding != 0) peek(holding == 1 ? from : to);
		holding = 0;
		painting = false;
		return super.mouseReleased(event);
	}

	@Override
	void entered() {
		typing = null;
		if (!renaming || name.isEmpty()) return;
		renaming = false;
		var c = open;
		String wanted = name.text();
		if (wanted.equals(c.name())) return;
		busy = "Renaming";
		halt();
		ClipThat.work(() -> {
			ClipPlayer.letGo();
			var now = ClipStore.rename(c, wanted);
			minecraft.execute(() -> open = now);
			return null;
		}, wrong -> after(wrong, null));
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (typing == null && open == null && picking) {
			if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
				if (sureAll) sureAll = false;
				else pick(false);
				return true;
			}
			if (event.hasControlDown() && event.key() == GLFW.GLFW_KEY_A) {
				shown().forEach(c -> picked.add(c.file()));
				return true;
			}
			if (event.key() == GLFW.GLFW_KEY_DELETE && !picked.isEmpty() && busy.isEmpty()) {
				sureAll = true;
				return true;
			}
		}
		if (typing == null && open != null) {
			if (event.key() == GLFW.GLFW_KEY_SPACE) {
				toggle();
				return true;
			}
			if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
				halt();
				if (sure) sure = false;
				else if (trimming) trimming = false;
				else open = null;
				return true;
			}
			if (event.hasControlDown() && event.key() == GLFW.GLFW_KEY_C) {
				copy(open);
				return true;
			}
		}
		return super.keyPressed(event);
	}

	/** Opens the first clip, for the game test. */
	void showFirst(boolean trim) {
		look(ClipStore.all().getFirst());
		if (trim) startTrim(open);
	}

	/** Starts selecting, for the game test. */
	Set<Path> selecting() {
		pick(true);
		return picked;
	}

	ClipPlayer player() {
		return player;
	}

	boolean loaded() {
		return strip != null && picture(strip).width > 0;
	}
}
