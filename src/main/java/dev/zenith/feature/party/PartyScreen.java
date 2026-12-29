package dev.zenith.feature.party;

import dev.zenith.core.Players;
import dev.zenith.feature.Heads;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.*;
import java.util.function.IntConsumer;

/** The party finder: browse what's up, host your own with a live preview, and keep ready-made setups. */
public final class PartyScreen extends Screen {
	private enum View {FIND, HOST, SAVED}

	private enum Sort {
		NEWEST("Newest"), FULLEST("Almost full"), LEVEL("Lowest level");

		final String label;

		Sort(String label) {
			this.label = label;
		}
	}

	private record Hit(int x, int y, int w, int h, boolean scrolls, IntConsumer press) {
	}

	private static final int GAP = 6, RED = 0xFFFF7088, GREEN = 0xFF5BE5AD;
	private static final int[] SWATCHES = {0xFF5C6C, 0xFF9F45, 0xFFD24D, 0x4ADE80, 0x3FE0D0, 0x5BD3FF, 0x6C8CFF, 0xB06CFF, 0xFF7AC8, 0xE8ECF7};

	// Kept while the game runs, so the screen opens the way it was left.
	private static View view = View.FIND;
	private static PartyType type;
	private static Sort sort = Sort.NEWEST;
	private static boolean openOnly, fitsOnly;
	private static String region = "";
	private static final Set<String> wanted = new LinkedHashSet<>();

	private final Screen parent;
	private final boolean preview;
	private final Anim anim = new Anim();
	private final List<Hit> hits = new ArrayList<>();
	private final TextField search = new TextField(24), title = new TextField(32), note = new TextField(90), own = new TextField(18);
	private TextField typing;
	private int px, py, pw, ph, mx, my, top, bottom, content;
	/** The column being scrolled, for the wheel and for clicks. */
	private float scroll, shown;
	private boolean picking;
	private int swatch;
	private String tip;
	private PopMenu menu;
	private Listing draft;

	public PartyScreen(Screen parent) {
		this(parent, false);
	}

	private PartyScreen(Screen parent, boolean preview) {
		super(Component.literal("Party Finder"));
		this.parent = parent;
		this.preview = preview;
		Listing mine = PartyFinder.mine();
		edit(mine != null ? mine : PartyBook.get().draft);
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new PartyScreen(mc.screen instanceof ZenithScreen ? mc.screen : null));
	}

	/** Sample parties; nothing in it is sent or kept. */
	public static PartyScreen preview() {
		return preview("FIND", false);
	}

	static PartyScreen preview(String which, boolean hosting) {
		PartyFinder.sample(hosting);
		view = View.valueOf(which);
		return new PartyScreen(null, true);
	}

	private void edit(Listing from) {
		draft = from.copy().clean();
		title.set(draft.title);
		note.set(draft.note);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int x, int y, float tick) {
		if (minecraft.level == null) super.extractBackground(g, x, y, tick);
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	public void removed() {
		FriendsScreen.unfrost();
		if (preview) PartyFinder.forget();
		else {
			PartyBook.get().draft = draft.copy().clean();
			PartyBook.save();
		}
		super.removed();
	}

	// ------------------------------------------------------------------ frame

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
		super.extractRenderState(g, mouseX, mouseY, tick);
		Theme.refresh();
		anim.frame();
		hits.clear();
		tip = null;
		mx = menu == null ? mouseX : -1;
		my = menu == null ? mouseY : -1;
		if (!preview) PartyFinder.watching();
		draft.title = title.text();
		draft.note = note.text();
		pw = Math.min(620, width - 12);
		ph = Math.min(372, height - 12);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		Draw.rect(g, 0, 0, width, height, 0x58030712);
		FriendsScreen.panel(g, px, py, pw, ph);
		int x = px + 10, w = pw - 20;
		header(g, x, w);
		bottom = py + ph - 9;
		int y = py + 36;
		switch (view) {
			case FIND -> find(g, x, y, w);
			case HOST -> host(g, x, y, w);
			case SAVED -> saved(g, x, y, w);
		}
		if (tip != null) MenuTooltip.panel(g, font, tip, mx, my, width, height);
		if (menu != null) menu.draw(g, mouseX, mouseY);
	}

	private void header(GuiGraphicsExtractor g, int x, int w) {
		int waiting = PartyFinder.requests().size();
		boolean tight = w < 330;
		String[] names = {tight ? "Find" : "Find a party", PartyFinder.mine() != null ? (tight ? "Mine" : "Your party") : Party.in() ? (tight ? "Party" : "Your party") : "Host", tight ? "Saved" : "Saved setups"};
		if (waiting > 0) names[1] += " " + waiting;
		int tx = x;
		for (View v : View.values()) {
			String name = names[v.ordinal()];
			int tw = font.width(name) + (tight ? 12 : 22);
			boolean on = v == view, over = over(tx, py + 6, tw, 19);
			int accent = FriendsScreen.accent(tx, py + 6);
			if (on || over) Draw.round(g, tx, py + 6, tw, 19, 5, on ? Anim.withAlpha(accent, .17f) : 0x18FFFFFF);
			Draw.textCentered(g, font, name, tx + tw / 2, py + 12, on ? accent : over ? Theme.TEXT : Theme.MUTED);
			if (on) Draw.round(g, tx + 8, py + 29, tw - 16, 2, 1, accent);
			hit(tx, py + 6, tw, 19, false, b -> go(v));
			tx += tw + 2;
		}
		int cx = x + w - 17;
		Draw.textCentered(g, font, "×", cx + 8, py + 12, over(cx, py + 6, 17, 19) ? Theme.BAD : Theme.MUTED);
		hit(cx, py + 6, 17, 19, false, b -> onClose());
		int gx = cx - 20;
		if (over(gx, py + 6, 18, 19)) {
			Draw.round(g, gx, py + 6, 18, 19, 5, 0x18FFFFFF);
			tip = "Settings and alerts";
		}
		Draw.textCentered(g, font, "⚙", gx + 9, py + 12, Theme.MUTED);
		hit(gx, py + 6, 18, 19, false, b -> minecraft.setScreen(ZenithScreen.at("party")));
		boolean live = preview || PartyFinder.live();
		String state = live ? PartyFinder.board().size() + " live" : "Offline";
		int room = gx - 8 - tx, sw = font.width(state) + 10;
		if (room < sw) {
			if (room < 8) return;
			state = "";
			sw = 8;
		}
		Draw.circle(g, gx - 6 - sw + 3, py + 15, 3, live ? GREEN : 0xFFFFC53D);
		Draw.text(g, font, state, gx - 6 - sw + 10, py + 12, Theme.MUTED);
	}

	private void go(View to) {
		view = to;
		scroll = shown = 0;
		typing = null;
		picking = false;
		MenuSounds.tab();
	}

	// ------------------------------------------------------------------ small parts

	private boolean over(int x, int y, int w, int h) {
		return Draw.inside(mx, my, x, y, w, h);
	}

	private boolean seen(int x, int y, int w, int h) {
		return my >= top && my < bottom && over(x, y, w, h);
	}

	private void hit(int x, int y, int w, int h, boolean scrolls, IntConsumer press) {
		hits.add(new Hit(x, y, w, h, scrolls, press));
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, String label, int color, boolean strong, boolean scrolls, String hint, Runnable press) {
		boolean over = scrolls ? seen(x, y, w, 16) : over(x, y, w, 16);
		int back = strong ? color : Anim.withAlpha(color, over ? .30f : .13f);
		Draw.round(g, x, y, w, 16, 5, strong && over ? Anim.lerpColor(back, 0xFFFFFFFF, .22f) : back);
		Draw.textCentered(g, font, Draw.fit(font, label, w - 6), x + w / 2, y + 4, strong ? 0xFF0B0F19 : Anim.lerpColor(color, 0xFFFFFFFF, .35f));
		if (over && hint != null) tip = hint;
		if (press != null) hit(x, y, w, 16, scrolls, b -> press.run());
	}

	private void box(GuiGraphicsExtractor g, TextField field, String empty, int x, int y, int w, boolean scrolls) {
		boolean on = typing == field;
		Draw.round(g, x, y, w, 18, 5, 0x55040813);
		Draw.roundOutline(g, x, y, w, 18, 5, on ? FriendsScreen.accent(x, y) : 0x1FFFFFFF);
		if (field.isEmpty() && !on) Draw.text(g, font, Draw.fit(font, empty, w - 12), x + 6, y + 5, Theme.FAINT);
		else field.draw(g, font, x, y + 1, w, Theme.TEXT, on);
		hit(x, y, w, 18, scrolls, b -> {
			typing = field;
			field.click(font, x, w, mx, TextField.shiftHeld());
		});
	}

	private int chipWidth(PartyTags.Tag t) {
		return font.width(t.icon()) + font.width(t.label()) + 14;
	}

	/** A tag, tinted in its color. */
	private void chip(GuiGraphicsExtractor g, PartyTags.Tag t, int x, int y, boolean on, boolean over) {
		int w = chipWidth(t), c = t.color();
		Draw.round(g, x, y, w, 13, 6, Anim.withAlpha(c, on ? .34f : over ? .20f : .08f));
		Draw.roundOutline(g, x, y, w, 13, 6, Anim.withAlpha(c, on ? .85f : over ? .6f : .30f));
		int ink = Anim.lerpColor(c, 0xFFFFFFFF, on ? .45f : .2f);
		Draw.text(g, font, t.icon(), x + 5, y + 3, ink);
		Draw.text(g, font, t.label(), x + 9 + font.width(t.icon()), y + 3, on ? ink : Anim.withAlpha(ink, .85f));
	}

	private void open(int from, int to) {
		top = from;
		bottom = to;
		scroll = Math.clamp(scroll, 0, Math.max(0, content - (to - from)));
		shown = anim.to("scroll" + view + picking, scroll, 22f);
	}

	private static int right(int color) {
		return Anim.lerpColor(color, 0xFFFFFFFF, .25f);
	}

	private static void icon(GuiGraphicsExtractor g, PartyType t, float x, float y, float size) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x, y);
		pose.scale(size / 16, size / 16);
		g.item(t.icon(), 0, 0);
		pose.popMatrix();
	}

	// ------------------------------------------------------------------ find

	private void find(GuiGraphicsExtractor g, int x, int y, int w) {
		typeTabs(g, x, y, w);
		y += 25;
		// Search and filters.
		int fx = x + w;
		boolean tight = w < 480;
		fx = filter(g, fx, y, sort.label, sort != Sort.NEWEST, "Order: click to change", () -> sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length]);
		fx = filter(g, fx, y, tight ? "Fits" : "Fits me", fitsOnly, "Only parties whose level you meet", () -> fitsOnly = !fitsOnly);
		fx = filter(g, fx, y, "Open", openOnly, "Hide full parties", () -> openOnly = !openOnly);
		fx = filter(g, fx, y, region.isEmpty() ? "Area" : region, !region.isEmpty(), "Where they are: click to change", () -> {
			var all = Listing.AREAS;
			int at = region.isEmpty() ? 0 : all.indexOf(region) + 1;
			region = at >= all.size() ? "" : all.get(at);
		});
		fx = filter(g, fx, y, wanted.isEmpty() ? "Tags" : "Tags " + wanted.size(), picking || !wanted.isEmpty(), "Only parties with these tags", () -> {
			picking = !picking;
			scroll = shown = 0;
		});
		int sw = fx - x;
		if (sw >= 50) box(g, search, "Search", x, y, sw, false);
		y += 24;
		if (picking) {
			tagFilter(g, x, y, w);
			return;
		}
		List<Listing> list = matching();
		int across = Math.clamp((w + GAP) / 184, 1, PartyFinder.feature().across());
		int cw = (w - 3 + GAP) / across - GAP;
		open(y, bottom);
		g.enableScissor(x, top, x + w + 6, bottom);
		int at = y - Math.round(shown), from = at;
		for (int i = 0; i < list.size(); i += across) {
			int h = 0;
			for (int k = i; k < Math.min(list.size(), i + across); k++) h = Math.max(h, height(list.get(k), cw));
			if (at + h >= top && at < bottom) for (int k = i; k < Math.min(list.size(), i + across); k++) card(g, list.get(k), x + (k - i) * (cw + GAP), at, cw, h, View.FIND);
			at += h + GAP;
		}
		content = at - from;
		g.disableScissor();
		dev.zenith.ui.Scrollbar.draw(g, x + w + 1, top, bottom - top, content, shown, v -> {scroll=shown=v; anim.set("scroll"+view+picking,v);});
		if (list.isEmpty()) {
			String why = preview ? "" : PartyFinder.status();
			int cy = (top + bottom) / 2 - 26;
			boolean none = PartyFinder.board().isEmpty();
			icon(g, type == null ? PartyType.WORMHOLE : type, x + w / 2f - 12, cy - 14, 24);
			Draw.textCentered(g, font, !why.isEmpty() ? why : none ? "No parties up right now" : "Nothing matches", x + w / 2, cy + 18, Theme.TEXT);
			Draw.textCentered(g, font, Draw.fit(font, !why.isEmpty() ? "New parties appear here the moment they're up." : none ? "Be the first: it takes one click." : "Try another tab or fewer filters.", w), x + w / 2, cy + 31, Theme.MUTED);
			if (!why.isEmpty()) button(g, x + w / 2 - 40, cy + 46, 80, "Try again", FriendsScreen.accent(x, cy), false, false, null, PartyFinder::retry);
			else if (none) button(g, x + w / 2 - 40, cy + 46, 80, "Host a party", FriendsScreen.accent(x, cy), true, false, null, () -> {
				if (type != null && draft.type != type) draft.type(type);
				go(View.HOST);
			});
			else button(g, x + w / 2 - 40, cy + 46, 80, "Clear filters", FriendsScreen.accent(x, cy), false, false, null, () -> {
				openOnly = fitsOnly = false;
				region = "";
				type = null;
				wanted.clear();
				search.clear();
			});
		}
	}

	private int filter(GuiGraphicsExtractor g, int right, int y, String label, boolean on, String hint, Runnable press) {
		int w = font.width(label) + 14, x = right - w;
		boolean over = over(x, y, w, 18);
		int accent = FriendsScreen.accent(x, y);
		Draw.round(g, x, y, w, 18, 5, on ? Anim.withAlpha(accent, .28f) : over ? 0x30FFFFFF : 0x14FFFFFF);
		if (on) Draw.roundOutline(g, x, y, w, 18, 5, Anim.withAlpha(accent, .6f));
		Draw.textCentered(g, font, label, x + w / 2, y + 5, on ? accent : over ? Theme.TEXT : Theme.MUTED);
		if (over) tip = hint;
		hit(x, y, w, 18, false, b -> {
			press.run();
			MenuSounds.toggle();
		});
		return x - 4;
	}

	/** One tab per type with how many are up; only the picked one is named when there's no room for them all. */
	private void typeTabs(GuiGraphicsExtractor g, int x, int y, int w) {
		int n = PartyType.values().length + 1;
		int[] counts = new int[n];
		for (Listing l : PartyFinder.board()) {
			counts[0]++;
			counts[l.type.ordinal() + 1]++;
		}
		int full = 0;
		for (int i = 0; i < n; i++) full += tabWidth(i, counts[i], true) + 3;
		boolean names = full - 3 <= w;
		int picked = type == null ? 0 : type.ordinal() + 1, tx = x, extra = 0;
		int used = 0;
		for (int i = 0; i < n; i++) used += tabWidth(i, counts[i], names || i == picked) + 3;
		// No room for the counts either.
		if (used - 3 > w) {
			used = 0;
			Arrays.fill(counts, 0);
			for (int i = 0; i < n; i++) used += tabWidth(i, 0, i == picked) + 3;
		}
		extra = Math.max(0, (w - used + 3) / n);
		for (int i = 0; i < n; i++) {
			PartyType t = i == 0 ? null : PartyType.values()[i - 1];
			boolean on = i == picked, named = names || on;
			int natural = tabWidth(i, counts[i], named), tw = natural + extra;
			int color = t == null ? FriendsScreen.accent(tx, y) : t.color;
			boolean over = over(tx, y, tw, 20);
			Draw.round(g, tx, y, tw, 20, 6, on ? Anim.withAlpha(color, .26f) : over ? 0x24FFFFFF : 0x0FFFFFFF);
			if (on) Draw.roundOutline(g, tx, y, tw, 20, 6, Anim.withAlpha(color, .75f));
			int ix = tx + (tw - natural) / 2 + 6;
			if (t != null) {
				icon(g, t, ix, y + 4, 12);
				ix += 15;
			}
			if (named) {
				String label = t == null ? "All" : t.tab;
				Draw.text(g, font, label, ix, y + 6, on ? right(color) : over ? Theme.TEXT : Theme.MUTED);
				ix += font.width(label) + 4;
			}
			if (counts[i] > 0) Draw.textScaled(g, font, "" + counts[i], ix, y + 8, .75f, on ? right(color) : Theme.FAINT);
			if (over && !named) tip = t.label;
			hit(tx, y, tw, 20, false, b -> {
				type = t;
				scroll = shown = 0;
				MenuSounds.category();
			});
			tx += tw + 3;
		}
	}

	private int tabWidth(int i, int count, boolean named) {
		PartyType t = i == 0 ? null : PartyType.values()[i - 1];
		return 12 + (t == null ? 0 : named ? 15 : 13) + (named ? font.width(t == null ? "All" : t.tab) : 0) + (count > 0 ? 4 + Math.round(font.width("" + count) * .75f) : 0);
	}

	private List<Listing> matching() {
		String q = search.text().strip().toLowerCase(Locale.ROOT);
		var hidden = PartyBook.get().hidden;
		List<Listing> out = new ArrayList<>();
		for (Listing l : PartyFinder.board()) {
			if (type != null && l.type != type || openOnly && l.full() || !region.isEmpty() && !l.region.equalsIgnoreCase(region) || !new HashSet<>(l.tags).containsAll(wanted)) continue;
			if (hidden.contains(l.host)) continue;
			if (fitsOnly && !PartyFinder.isMine(l) && Boolean.FALSE.equals(meets(l))) continue;
			if (!q.isEmpty()) {
				StringBuilder all = new StringBuilder(l.name()).append(' ').append(l.host).append(' ').append(l.note).append(' ').append(l.region).append(' ').append(l.type.label);
				for (String t : l.tags) if (PartyTags.of(t) != null) all.append(' ').append(PartyTags.of(t).label());
				if (!all.toString().toLowerCase(Locale.ROOT).contains(q)) continue;
			}
			out.add(l);
		}
		Comparator<Listing> order = switch (sort) {
			case NEWEST -> Comparator.comparingLong(l -> -l.since);
			case FULLEST -> Comparator.comparingInt(l -> l.size - l.members);
			case LEVEL -> Comparator.comparingInt(l -> l.level);
		};
		// Your own first, full ones last.
		out.sort(Comparator.comparing((Listing l) -> !PartyFinder.isMine(l)).thenComparing(Listing::full).thenComparing(order).thenComparing(l -> l.host));
		return out;
	}

	private Boolean meets(Listing l) {
		if (preview) return !l.need.equals("skill:combat") || l.level < 60;
		return Levels.meets(Players.me(), l);
	}

	private void tagFilter(GuiGraphicsExtractor g, int x, int y, int w) {
		open(y, bottom);
		g.enableScissor(x, top, x + w + 6, bottom);
		int from = y - Math.round(shown);
		int at = tagGroups(g, x, from, w - 6, type, wanted::contains, t -> {
			if (!wanted.remove(t)) wanted.add(t);
		});
		content = at - from;
		g.disableScissor();
		dev.zenith.ui.Scrollbar.draw(g, x + w + 1, top, bottom - top, content, shown, v -> {scroll=shown=v; anim.set("scroll"+view+picking,v);});
	}

	/** Every tag that suits a type, by kind; returns where it ends. */
	private int tagGroups(GuiGraphicsExtractor g, int x, int y, int w, PartyType suits, java.util.function.Predicate<String> on, java.util.function.Consumer<String> press) {
		List<PartyTags.Kind> kinds = new ArrayList<>(Arrays.asList(PartyTags.Kind.values()));
		kinds.addFirst(null);
		for (PartyTags.Kind kind : kinds) {
			List<PartyTags.Tag> tags = new ArrayList<>();
			if (kind == null) for (String t : PartyBook.get().tags) tags.add(PartyTags.of(t));
			else for (PartyTags.Tag t : PartyTags.all()) if (t.kind() == kind && (suits == null || t.types().isEmpty() || t.types().contains(suits))) tags.add(t);
			if (tags.isEmpty()) continue;
			// What only this kind of party has comes first.
			if (suits != null) tags.sort(Comparator.comparing(t -> t.types().isEmpty()));
			Draw.text(g, font, kind == null ? "Your tags" : kind.title, x, y + 2, Theme.MUTED);
			if (kind == null) Draw.textRight(g, font, "right-click to delete", x + w, y + 2, Theme.FAINT);
			y += 14;
			int cx = x;
			for (PartyTags.Tag t : tags) {
				int cw = chipWidth(t);
				if (cx + cw > x + w && cx > x) {
					cx = x;
					y += 16;
				}
				if (y + 13 >= top && y < bottom) chip(g, t, cx, y, on.test(t.id()), seen(cx, y, cw, 13));
				hit(cx, y, cw, 13, true, b -> {
					if (b == 1 && kind == null) {
						PartyBook.get().forget(t.id());
						draft.tags.remove(t.id());
						wanted.remove(t.id());
						PartyFinder.untag(t.id());
						if (!preview) PartyBook.save();
					} else press.accept(t.id());
				});
				cx += cw + 4;
			}
			y += 20;
		}
		return y;
	}

	// ------------------------------------------------------------------ cards

	private List<PartyTags.Tag> tags(Listing l) {
		List<PartyTags.Tag> out = new ArrayList<>();
		if (!l.region.isEmpty()) out.add(new PartyTags.Tag("", l.region, l.type.color, null, Set.of()));
		if (PartyFinder.feature().tagged()) for (String t : l.tags) if (PartyTags.of(t) != null) out.add(PartyTags.of(t));
		return out;
	}

	private int tagRows(Listing l, int w) {
		int rows = 1, cx = 0;
		for (PartyTags.Tag t : tags(l)) {
			int cw = chipWidth(t);
			if (cx > 0 && cx + cw > w) {
				rows++;
				cx = 0;
			}
			cx += cw + 4;
		}
		return rows;
	}

	private List<String> noteLines(Listing l, int w) {
		if (l.note.isBlank() || !PartyFinder.feature().notes()) return List.of();
		List<String> lines = Draw.wrap(font, l.note, w - 24);
		return lines.size() > 2 ? List.of(lines.get(0), Draw.fit(font, lines.get(1) + "…", w - 24)) : lines;
	}

	private int height(Listing l, int w) {
		int n = noteLines(l, w).size();
		return 36 + (n == 0 ? 0 : n * 10 + 6) + tagRows(l, w - 16) * 16 + 22;
	}

	/** A party. What its buttons do depends on where it's shown. */
	private void card(GuiGraphicsExtractor g, Listing l, int x, int y, int w, int h, View where) {
		boolean over = where != View.HOST && seen(x, y, w, h), mineHere = where == View.FIND && PartyFinder.isMine(l), in = where == View.FIND && !mineHere && PartyFinder.isIn(l), full = where != View.SAVED && l.full();
		int color = PartyFinder.feature().tinted() ? l.type.color : FriendsScreen.accent(x, y);
		int base = FriendsScreen.cardColor();
		FriendsScreen.gradient(g, x, y, w, h, 8, Anim.withAlpha(Anim.lerpColor(base, color, over ? .30f : .20f), .92f), Anim.withAlpha(Anim.lerpColor(base, color, .05f), .92f));
		Draw.roundOutline(g, x, y, w, h, 8, mineHere || in ? Anim.withAlpha(color, .9f) : over ? Anim.withAlpha(color, .7f) : 0x26FFFFFF);
		// Who and what.
		int bx = x + w - 8;
		String count = where == View.SAVED ? "" + l.size : l.members + "/" + l.size;
		bx = badge(g, bx, y + 7, where == View.SAVED ? "SIZE" : full ? "FULL" : "PARTY", count, full ? RED : Theme.TEXT);
		if (!l.need.isEmpty()) {
			Boolean fits = where == View.FIND && !mineHere ? meets(l) : null;
			int bw = 34;
			bx = badge(g, bx, y + 7, Listing.needName(l.need).toUpperCase(Locale.ROOT), "" + l.level, Boolean.FALSE.equals(fits) ? RED : Boolean.TRUE.equals(fits) ? GREEN : Theme.TEXT);
			if (over && over(bx + 4, y + 7, bw, 22)) tip = Boolean.FALSE.equals(fits) ? "Needs " + l.asks() + ", more than you have" : "Needs " + l.asks();
		}
		int nx = x + 32;
		if (where == View.FIND) {
			Heads.draw(g, l.host, x + 8, y + 8, 19, base);
			Draw.round(g, x + 20, y + 19, 12, 12, 4, base);
			icon(g, l.type, x + 21, y + 20, 10);
			nx = x + 35;
		} else icon(g, l.type, x + 9, y + 9, 18);
		Draw.text(g, font, Draw.fit(font, l.name(), bx - nx), nx, y + 9, Theme.TEXT);
		String who = where == View.SAVED ? l.type.label : where == View.HOST ? Players.me() : l.host;
		// The age only when all of it fits.
		if (where == View.FIND && font.width(who + " · " + age(l)) <= bx - nx) who += " · " + age(l);
		Draw.text(g, font, Draw.fit(font, who, bx - nx), nx, y + 20, Theme.MUTED);
		int cy = y + 36;
		List<String> lines = noteLines(l, w);
		if (!lines.isEmpty()) {
			Draw.round(g, x + 9, cy, 2, lines.size() * 10, 1, Anim.withAlpha(color, .8f));
			for (String line : lines) {
				Draw.text(g, font, line, x + 16, cy + 1, 0xFFC3C9DA);
				cy += 10;
			}
			cy += 6;
		}
		int cx = x + 8;
		for (PartyTags.Tag t : tags(l)) {
			int cw = chipWidth(t);
			if (cx > x + 8 && cx + cw > x + w - 8) {
				cx = x + 8;
				cy += 16;
			}
			boolean region = t.id().isEmpty();
			chip(g, region ? new PartyTags.Tag("", t.label(), t.color(), PartyTags.Kind.GOAL, Set.of()) : t, cx, cy, true, false);
			if (where == View.HOST && over(cx, cy, cw, 13)) {
				tip = "Click to take it off";
				Draw.roundOutline(g, cx, cy, cw, 13, 6, RED);
			}
			if (where == View.HOST) hit(cx, cy, cw, 13, false, b -> {
				if (region) draft.region = "";
				else draft.tags.remove(t.id());
			});
			if (where == View.FIND) {
				if (over && seen(cx, cy, cw, 13)) tip = "Show only these";
				// Registered after the card's own hit below, so it wins.
				int hx = cx, hy = cy;
				later.add(new Hit(hx, hy, cw, 13, true, b -> {
					if (region) PartyScreen.region = l.region.equalsIgnoreCase(PartyScreen.region) ? "" : Listing.AREAS.contains(l.region) ? l.region : "";
					else if (!wanted.remove(t.id())) wanted.add(t.id());
				}));
			}
			cx += cw + 4;
		}
		if (where == View.HOST) return;
		int by = y + h - 22;
		if (where == View.SAVED) {
			hit(x, y, w, h, true, b -> load(l));
			int third = (w - 16 - 8) / 3;
			button(g, x + 8, by, third, "Host now", color, true, true, "Puts it up at once", () -> {
				if (preview) return;
				if (PartyFinder.host(l)) {
					edit(l);
					go(View.HOST);
				}
			});
			button(g, x + 12 + third, by, third, "Edit", 0xFFC3C9DA, false, true, null, () -> load(l));
			button(g, x + 16 + third * 2, by, third, sure == l ? "Sure?" : "Delete", RED, false, true, null, () -> {
				if (sure != l) {
					sure = l;
					return;
				}
				PartyBook.get().presets.remove(l);
				PartyBook.save();
			});
			return;
		}
		hit(x, y, w, h, true, b -> {
			if (b == 1 && !mineHere) menu = PartyPanel.menuFor(l.host, null, clickX, clickY).risky("Hide this player", "Hide: click again", () -> {
				PartyBook.get().hidden.add(l.host);
				PartyBook.save();
			});
		});
		Listing asked = PartyFinder.asked();
		boolean waiting = asked != null && asked.id.equals(l.id), low = !mineHere && !in && Boolean.FALSE.equals(meets(l));
		String label = mineHere ? "Manage" : in ? "You're in" : waiting ? "Asked" + ".".repeat((int) (net.minecraft.util.Util.getMillis() / 400 % 4)) : full ? "Full" : low || !l.auto ? "Ask to join" : Party.in() ? "Leave & join" : "Join";
		int bw = Math.min(w - 16, waiting ? 60 : font.width(label) + 22);
		button(g, x + w - 8 - bw, by, bw, label, full && !mineHere && !in ? 0xFF8991A8 : color, over && !full && !waiting, true,
			mineHere ? null : in ? "See who's in it" : waiting ? "Click to take it back" : full ? null : low ? "You're below the level, so the host decides" : l.auto ? Party.in() ? "Leaves your party, then joins this one" : "You're invited at once" : "The host decides" + (Party.in() ? ". Asking leaves your party" : ""), () -> {
				if (mineHere || in) go(View.HOST);
				else if (preview) return;
				else if (waiting) PartyFinder.cancel();
				else PartyFinder.ask(l);
			});
		places(g, l, x + 8, by + 2, w - 16 - bw - 6, full ? RED : color, over);
		hits.addAll(later);
		later.clear();
	}

	/** A face for everyone in it, with their name on hover, and an empty frame for each place left. */
	private void places(GuiGraphicsExtractor g, Listing l, int x, int y, int w, int color, boolean over) {
		int room = Math.max(1, w / 14), shown = l.size <= room ? l.size : Math.max(1, room - 1);
		for (int i = 0; i < shown; i++) {
			int px = x + i * 14;
			String name = i < l.names.size() ? l.names.get(i) : i == 0 ? l.host : "";
			boolean there = i < l.members;
			if (there && !name.isEmpty()) Heads.draw(g, name, px, y, 12, FriendsScreen.cardColor());
			else if (there) Draw.round(g, px, y, 12, 12, 3, color);
			else Draw.roundOutline(g, px, y, 12, 12, 3, 0x40FFFFFF);
			if (!over || !seen(px, y, 13, 12)) continue;
			tip = !there ? "Open place" : name.isEmpty() ? "Somebody the board doesn't name" : name;
			if (there && !name.isEmpty()) Draw.roundOutline(g, px - 1, y - 1, 14, 14, 3, color);
		}
		if (shown < l.size) Draw.text(g, font, "+" + (l.size - shown), x + shown * 14, y + 2, Theme.MUTED);
	}

	private final List<Hit> later = new ArrayList<>();
	private Listing sure;
	private int clickX, clickY;

	/** A small framed fact, like "PARTY 2/3"; returns the room left before it. */
	private int badge(GuiGraphicsExtractor g, int right, int y, String label, String value, int color) {
		int lw = Math.round(font.width(label) * .55f), w = Math.max(28, Math.max(lw, font.width(value)) + 8), x = right - w;
		Draw.round(g, x, y, w, 22, 5, 0x50050810);
		Draw.roundOutline(g, x, y, w, 22, 5, color == Theme.TEXT ? 0x38FFFFFF : Anim.withAlpha(color, .6f));
		Draw.textScaled(g, font, label, x + (w - font.width(label) * .55f) / 2, y + 4, .55f, color == Theme.TEXT ? Theme.MUTED : color);
		Draw.textCentered(g, font, value, x + w / 2, y + 11, color);
		return x - 4;
	}

	private static String age(Listing l) {
		long min = PartyFinder.age(l) / 60_000;
		return min < 1 ? "now" : min < 60 ? min + "m" : min / 60 + "h " + min % 60 + "m";
	}

	private void load(Listing l) {
		edit(l);
		go(View.HOST);
	}

	// ------------------------------------------------------------------ host

	private void host(GuiGraphicsExtractor g, int x, int y, int w) {
		boolean side = w >= 330;
		int rw = side ? Math.min(210, w * 42 / 100) : 0, fw = side ? w - rw - 12 : w;
		Listing mine = PartyFinder.mine();
		int floor = bottom;
		if (side) hostSide(g, x + w - rw, y, rw, mine);
		else {
			floor -= 22;
			hostButtons(g, x, floor + 5, w, mine);
		}
		bottom = floor;
		open(y, bottom);
		g.enableScissor(x, top, x + fw + 5, bottom);
		int at = y - Math.round(shown), from = at;
		if (!side && !players().isEmpty()) at = players(g, x, at, fw - 6, true);
		if (!side && !PartyFinder.requests().isEmpty()) at = requests(g, x, at, fw - 6);
		at = form(g, x, at, fw - 6);
		content = at - from;
		g.disableScissor();
		dev.zenith.ui.Scrollbar.draw(g, x + fw + 1, top, bottom - top, content, shown, v -> {scroll=shown=v; anim.set("scroll"+view+picking,v);});
	}

	private int label(GuiGraphicsExtractor g, String words, int x, int y) {
		Draw.text(g, font, words, x, y + 1, FriendsScreen.accent(x, y));
		return y + 13;
	}

	private int form(GuiGraphicsExtractor g, int x, int y, int w) {
		y = label(g, "What for", x, y);
		int n = PartyType.values().length, tw = (w + 3) / n - 3;
		for (PartyType t : PartyType.values()) {
			int tx = x + t.ordinal() * (tw + 3);
			boolean on = draft.type == t, over = seen(tx, y, tw, 20);
			Draw.round(g, tx, y, tw, 20, 6, on ? Anim.withAlpha(t.color, .30f) : over ? 0x28FFFFFF : 0x12FFFFFF);
			if (on) Draw.roundOutline(g, tx, y, tw, 20, 6, Anim.withAlpha(t.color, .8f));
			icon(g, t, tx + tw / 2f - 6, y + 4, 12);
			if (over) tip = t.label;
			hit(tx, y, tw, 20, true, b -> {
				if (draft.type != t) draft.type(t);
			});
		}
		y += 26;
		box(g, title, "Name, or leave empty for \"" + draft.type.label + "\"", x, y, w, true);
		y += 22;
		box(g, note, "Note: what you're doing, what to bring", x, y, w, true);
		y += 22;
		for (String line : Draw.wrap(font, dev.zenith.core.Manners.WARNING, w)) {
			Draw.text(g, font, line, x, y, 0xFFFF99AB);
			y += 10;
		}
		y += 4;
		int half = w >= 220 ? (w - 8) / 2 : w;
		int second = half == w ? x : x + half + 8;
		int ny = y;
		y = label(g, "Party size", x, y);
		stepper(g, x, y, half, draft.size + " players", d -> draft.size = Math.clamp(draft.size + d, 2, 10));
		if (half == w) ny = y + 21;
		int ly = label(g, "Needs", second, ny);
		int kw = draft.need.isEmpty() ? half : Math.min(72, half / 2);
		button(g, second, ly, kw, Listing.needName(draft.need), 0xFFC3C9DA, false, true, "Click for another skill or slayer, right-click to go back.\nChecked against their DragSim profile.", null);
		hit(second, ly, kw, 16, true, b -> {
			int at = Math.max(0, Listing.NEEDS.indexOf(draft.need));
			draft.need = Listing.NEEDS.get(Math.floorMod(at + (b == 1 ? -1 : 1), Listing.NEEDS.size()));
			draft.level = draft.need.isEmpty() ? 0 : Math.clamp(draft.level <= 0 ? 99 : draft.level, 1, Listing.most(draft.need));
		});
		if (!draft.need.isEmpty()) stepper(g, second + kw + 4, ly, half - kw - 4, "" + draft.level, d -> draft.level = Math.clamp(draft.level + d, 1, Listing.most(draft.need)));
		y = ly + 21;
		y = label(g, "Area", x, y);
		int cx = x;
		for (String r : Listing.AREAS) {
			PartyTags.Tag t = new PartyTags.Tag("", r, draft.type.color, PartyTags.Kind.GOAL, Set.of());
			int cw = chipWidth(t);
			if (cx + cw > x + w && cx > x) {
				cx = x;
				y += 16;
			}
			chip(g, t, cx, y, r.equals(draft.region), seen(cx, y, cw, 13));
			hit(cx, y, cw, 13, true, b -> draft.region = r.equals(draft.region) ? "" : r);
			cx += cw + 4;
		}
		y += 20;
		// Letting people in.
		boolean over = seen(x, y, w, 18);
		if (over) tip = "On: whoever meets the level is invited the moment they ask.\nOff: you pick from those who ask.";
		Draw.round(g, x, y, w, 20, 5, over ? 0x20FFFFFF : 0x10FFFFFF);
		Draw.text(g, font, "Invite people automatically", x + 7, y + 6, Theme.TEXT);
		Draw.toggle(g, x + w - 27, y + 4, anim.to("auto", draft.auto ? 1 : 0, 18f), over ? 1 : 0);
		hit(x, y, w, 20, true, b -> {
			draft.auto = !draft.auto;
			MenuSounds.toggle();
		});
		y += 27;
		label(g, "Tags", x, y);
		Draw.textRight(g, font, draft.tags.size() + "/" + PartyTags.MOST, x + w, y + 1, draft.tags.size() >= PartyTags.MOST ? RED : Theme.MUTED);
		y += 14;
		y = maker(g, x, y, w);
		return tagGroups(g, x, y, w, draft.type, draft.tags::contains, t -> {
			if (!draft.tags.remove(t) && draft.tags.size() < PartyTags.MOST) draft.tags.add(t);
		});
	}

	/** Makes a tag of your own: words, a color, add. */
	private int maker(GuiGraphicsExtractor g, int x, int y, int w) {
		box(g, own, "Make your own tag", x, y, w - 44, true);
		int color = 0xFF000000 | SWATCHES[swatch];
		button(g, x + w - 40, y + 1, 40, "Add", color, !own.text().isBlank(), true, "Saves it to use again", this::addTag);
		y += 22;
		int step = Math.min(18, w / SWATCHES.length);
		for (int i = 0; i < SWATCHES.length; i++) {
			int sx = x + i * step, k = i;
			if (i == swatch) Draw.circle(g, sx + 6, y + 6, 6, 0xFFFFFFFF);
			Draw.circle(g, sx + 6, y + 6, i == swatch ? 5 : seen(sx, y, 12, 12) ? 6 : 5, 0xFF000000 | SWATCHES[i]);
			hit(sx, y, 13, 13, true, b -> swatch = k);
		}
		return y + 19;
	}

	private void addTag() {
		String t = PartyTags.own(own.text(), SWATCHES[swatch]);
		if (t == null) {
			if (!own.text().isBlank()) Toasts.show("§7That can't be a tag", false);
			return;
		}
		var saved = PartyBook.get().tags;
		if (!saved.contains(t)) saved.addFirst(t);
		if (saved.size() > 60) saved.removeLast();
		if (!draft.tags.contains(t) && draft.tags.size() < PartyTags.MOST) draft.tags.add(t);
		own.clear();
		if (!preview) PartyBook.save();
	}

	private void stepper(GuiGraphicsExtractor g, int x, int y, int w, String value, IntConsumer change) {
		Draw.round(g, x, y, w, 16, 5, 0x40040813);
		for (int side = 0; side < 2; side++) {
			int bx = side == 0 ? x : x + w - 16, d = side == 0 ? -1 : 1;
			boolean over = seen(bx, y, 16, 16);
			Draw.round(g, bx, y, 16, 16, 5, over ? 0x40FFFFFF : 0x1AFFFFFF);
			Draw.textCentered(g, font, side == 0 ? "−" : "+", bx + 8, y + 4, Theme.TEXT);
			hit(bx, y, 16, 16, true, b -> change.accept(TextField.shiftHeld() ? d * 5 : d));
		}
		Draw.textCentered(g, font, Draw.fit(font, value, w - 34), x + w / 2, y + 4, Theme.TEXT);
	}

	/** What others would see of it, before the box has caught up. Worked out once per text. */
	private final java.util.Map<String, String> tidied = new java.util.HashMap<>();

	private String tidied(String text) {
		if (tidied.size() > 50) tidied.clear();
		return tidied.computeIfAbsent(text, dev.zenith.core.Slurs::clean);
	}

	/** The right side: how it will look, the buttons, and who wants in. */
	private void hostSide(GuiGraphicsExtractor g, int x, int y, int w, Listing mine) {
		Draw.text(g, font, mine != null ? "On the board" : "Preview", x, y + 1, Theme.MUTED);
		if (mine != null) Draw.circle(g, x + w - 5, y + 5, 3, preview || PartyFinder.live() ? GREEN : 0xFFFFC53D);
		y += 14;
		Listing look = draft.copy();
		look.members = Math.min(mine != null ? mine.members : Party.size(), look.size);
		look.need = draft.need;
		look.title = tidied(look.title);
		look.note = tidied(look.note);
		int h = height(look, w) - 20;
		card(g, look, x, y, w, h, View.HOST);
		y += h + 7;
		hostButtons(g, x, y, w, mine);
		y += 21;
		button(g, x, y, w, "Save as a setup", 0xFFC3C9DA, false, false, "Keeps all of this for hosting in one click", () -> {
			if (!preview) Toasts.show(PartyBook.get().keep(draft) ? "§aSaved §f" + draft.name() : "§aUpdated §f" + draft.name(), draft.type.color);
		});
		y += 24;
		if (!players().isEmpty()) y = players(g, x, y, w, false) + 3;
		if (mine == null) {
			for (String line : Draw.wrap(font, Party.in() && !Party.leads() ? "Only " + Party.leader() + " can host: they lead your party." : "Everyone with Zenith sees it at once. It comes down when you take it down, leave, or nobody shows up.", w)) {
				if (y + 9 > bottom) return;
				Draw.text(g, font, line, x, y, Theme.FAINT);
				y += 10;
			}
			return;
		}
		g.enableScissor(x, y, x + w, bottom);
		requests(g, x, y, w);
		g.disableScissor();
	}

	private List<Party.Member> players() {
		return preview && PartyFinder.mine() != null ? PartyPanel.sample() : Party.members();
	}

	/** Who's in your party. Clicking one opens what you can do with them. */
	private int players(GuiGraphicsExtractor g, int x, int y, int w, boolean scrolls) {
		List<Party.Member> all = players();
		Draw.text(g, font, "In your party", x, y + 1, FriendsScreen.accent(x, y));
		Draw.textRight(g, font, "" + all.size(), x + w, y + 1, Theme.MUTED);
		y += 13;
		int across = w >= 170 ? 2 : 1, cw = (w + 4) / across - 4;
		for (int i = 0; i < all.size(); i++) {
			Party.Member m = all.get(i);
			int px = x + i % across * (cw + 4), py = y + i / across * 19;
			boolean over = scrolls ? seen(px, py, cw, 17) : over(px, py, cw, 17);
			Draw.round(g, px, py, cw, 17, 5, over ? 0x28FFFFFF : 0x12FFFFFF);
			Heads.draw(g, m.name(), px + 3, py + 3, 11, FriendsScreen.cardColor());
			int tx = px + 18;
			if (m.leader()) {
				Draw.text(g, font, "♛", tx, py + 5, 0xFFFFC53D);
				tx += 10;
			}
			Draw.text(g, font, Draw.fit(font, m.name(), px + cw - 3 - tx), tx, py + 5, m.online() ? m.nameColor() : Anim.withAlpha(m.nameColor(), .5f));
			if (over) tip = (m.rank().isEmpty() ? "" : "[" + m.rank() + "] ") + m.name() + (m.leader() ? ", leader" : "") + (m.online() ? "" : ", offline");
			if (!preview) hit(px, py, cw, 17, scrolls, b -> menu = PartyPanel.menuFor(m.name(), m, clickX, clickY));
		}
		return y + (all.size() + across - 1) / across * 19 + 2;
	}

	private void hostButtons(GuiGraphicsExtractor g, int x, int y, int w, Listing mine) {
		if (mine == null) {
			button(g, x, y, w, "Host party", draft.type.color, true, false, null, () -> {
				if (!preview) PartyFinder.host(draft);
			});
			return;
		}
		int half = (w - 4) / 2;
		button(g, x, y, half, "Update", mine.type.color, true, false, "Sends your changes to the board", () -> {
			if (!preview) PartyFinder.host(draft);
		});
		button(g, x + half + 4, y, w - half - 4, "Take down", RED, false, false, null, () -> {
			if (!preview) PartyFinder.stop("§7Your party was taken down");
		});
	}

	private int requests(GuiGraphicsExtractor g, int x, int y, int w) {
		var list = List.copyOf(PartyFinder.requests());
		Listing mine = PartyFinder.mine();
		Draw.text(g, font, list.isEmpty() ? "Nobody is asking yet" : "Wants to join", x, y + 1, list.isEmpty() ? Theme.FAINT : FriendsScreen.accent(x, y));
		y += 14;
		if (mine == null) return y;
		for (PartyFinder.Request r : list) {
			boolean over = over(x, y, w, 24);
			Draw.round(g, x, y, w, 24, 6, over ? 0x24FFFFFF : 0x12FFFFFF);
			Heads.draw(g, r.name, x + 5, y + 5, 14, FriendsScreen.cardColor());
			int level = preview ? r.name.length() * 6 : Levels.of(r.name, mine.need);
			Draw.text(g, font, Draw.fit(font, r.name, w - 70), x + 24, y + 3, Theme.TEXT);
			String about = mine.need.isEmpty() ? "wants to join" : Listing.needName(mine.need) + " " + (level == -1 ? "…" : level == -2 ? "unknown" : level);
			Draw.text(g, font, Draw.fit(font, about, w - 70), x + 24, y + 13, mine.need.isEmpty() || level < 0 ? Theme.MUTED : level >= mine.level ? GREEN : RED);
			button(g, x + w - 42, y + 4, 18, "✔", GREEN, false, false, "Invite", () -> {
				if (!preview) PartyFinder.answer(r, true);
			});
			button(g, x + w - 21, y + 4, 18, "✘", RED, false, false, "Not this time", () -> {
				if (!preview) PartyFinder.answer(r, false);
			});
			y += 27;
		}
		return y;
	}

	// ------------------------------------------------------------------ saved setups

	private void saved(GuiGraphicsExtractor g, int x, int y, int w) {
		var list = List.copyOf(PartyBook.get().presets);
		int hidden = PartyBook.get().hidden.size();
		Draw.text(g, font, Draw.fit(font, "Host now puts one up at once. So does /zpf and its name.", w - (hidden > 0 ? 110 : 0)), x, y + 4, Theme.MUTED);
		if (hidden > 0) button(g, x + w - 104, y, 104, "Show " + hidden + " hidden", 0xFFC3C9DA, false, false, String.join(", ", PartyBook.get().hidden), () -> {
			PartyBook.get().hidden.clear();
			PartyBook.save();
		});
		y += 20;
		int across = Math.clamp((w + GAP) / 184, 1, PartyFinder.feature().across()), cw = (w - 3 + GAP) / across - GAP;
		open(y, bottom);
		g.enableScissor(x, top, x + w + 6, bottom);
		int at = y - Math.round(shown), from = at;
		for (int i = 0; i < list.size(); i += across) {
			int h = 0;
			for (int k = i; k < Math.min(list.size(), i + across); k++) h = Math.max(h, height(list.get(k), cw));
			if (at + h >= top && at < bottom) for (int k = i; k < Math.min(list.size(), i + across); k++) card(g, list.get(k), x + (k - i) * (cw + GAP), at, cw, h, View.SAVED);
			at += h + GAP;
		}
		content = at - from;
		g.disableScissor();
		dev.zenith.ui.Scrollbar.draw(g, x + w + 1, top, bottom - top, content, shown, v -> {scroll=shown=v; anim.set("scroll"+view+picking,v);});
		if (list.isEmpty()) Draw.textCentered(g, font, "Save one from the Host page to see it here", x + w / 2, top + 40, Theme.MUTED);
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
		if (menu != null) {
			if (menu.click(event.x(), event.y())) menu = null;
			return true;
		}
		mx = clickX = (int) event.x();
		my = clickY = (int) event.y();
		typing = null;
		Listing before = sure;
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (h.scrolls && (event.y() < top || event.y() >= bottom) || !Draw.inside(event.x(), event.y(), h.x, h.y, h.w, h.h)) continue;
			h.press.accept(event.button());
			if (before == sure) sure = null;
			return true;
		}
		sure = null;
		if (!Draw.inside(event.x(), event.y(), px, py, pw, ph)) {
			onClose();
			return true;
		}
		return super.mouseClicked(event, twice);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		if (menu == null) scroll -= (float) dy * 26;
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (menu != null && key == GLFW.GLFW_KEY_ESCAPE) {
			menu = null;
			return true;
		}
		if (typing != null) {
			if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
				if (typing == own) addTag();
				else typing = null;
				return true;
			}
			if (key == GLFW.GLFW_KEY_ESCAPE) {
				typing = null;
				return true;
			}
			if (key == GLFW.GLFW_KEY_TAB && view == View.HOST) {
				typing = typing == title ? note : title;
				return true;
			}
			typing.key(event);
			return true;
		}
		var bound = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(dev.zenith.Zenith.PARTY_KEY);
		if (bound.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM && bound.getValue() == key) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		String typed = event.codepointAsString();
		if (typed.codePointAt(0) < 32 || typed.indexOf('§') >= 0) return true;
		if (typing == null) {
			if (view != View.FIND || typed.isBlank() || dev.zenith.Config.get().searchNeedsClick) return true;
			typing = search;
		}
		typing.type(typed);
		return true;
	}
}
