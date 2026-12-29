package dev.zenith.feature.party;

import dev.zenith.core.*;
import dev.zenith.core.Feature;
import dev.zenith.feature.*;
import dev.zenith.setting.*;
import dev.zenith.testmode.TestMode;
import dev.zenith.ui.*;
import net.fabricmc.fabric.api.client.screen.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.util.*;

/** Your party on screen. With the cursor showing, right-click someone for what you can do, and answer requests to join. */
public final class PartyPanel extends Feature implements Hud.PreparedElement {
	private static final int ROW = 14;
	static PartyPanel it;

	private final BoolSetting heads = add(new BoolSetting("heads", "Faces", "Each player's face before their name.", true));
	private final BoolSetting ranks = add(new BoolSetting("ranks", "Ranks", "Shows ranks in the server's colors.", true));
	private final BoolSetting distance = add(new BoolSetting("distance", "Distance", "How far away each player is, when they're near enough to see.", true));
	private final BoolSetting waiting = add(new BoolSetting("waiting", "Invited players", "Those invited who haven't answered yet, faded.", true));
	private final BoolSetting requests = add(new BoolSetting("requests", "Requests to join", "Who wants to join the party you're hosting, with buttons to let them in or not.", true));
	private final BoolSetting title = add(new BoolSetting("title", "Title", "The line on top with the party's size.", true));
	private final BoolSetting self = add(new BoolSetting("self", "Show yourself", "Includes you in the list.", true));
	private final IntSetting width = add(new IntSetting("width", "Smallest width", "Keeps the panel from changing size as people come and go.", 110, 60, 220, ""));

	/** What a click on a part of the panel is about. */
	private record Row(int y, String name, Party.Member member, PartyFinder.Request request, String text, int color, String right) {
	}

	private static boolean demo;
	private List<Row> rows = List.of();
	private int[] size;
	private static PopMenu menu;
	private static Screen menuOn;
	private static int mx = -1, my = -1;

	public PartyPanel() {
		super("partyPanel", "Party Panel", "Your party on screen. Open chat and right-click a player to message, warp to, promote or kick them.", Category.SOCIAL, true);
		it = this;
	}

	static boolean on() {
		return it != null && it.enabled();
	}

	/** Sample players, for /z test and the editor. */
	public static void preview() {
		demo = TestMode.running();
	}

	static void demo(boolean on) {
		demo = on;
	}

	@Override
	public void init() {
		Hud.register(this);
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen.getClass().getName().startsWith("dev.zenith.")) return;
			ScreenEvents.afterExtract(screen).register((s, g, x, y, delta) -> {
				mx = x;
				my = y;
				if (menu != null && menuOn == s) menu.draw(g, x, y);
			});
			ScreenEvents.remove(screen).register(s -> {
				mx = my = -1;
				menu = null;
			});
			ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> !click(s, click.x(), click.y(), click.button()));
		});
	}

	static boolean click(Screen s, double x, double y, int button) {
		if (menu != null && menuOn == s) {
			boolean done = menu.click(x, y);
			if (done) menu = null;
			return true;
		}
		if (!on() || it.rows.isEmpty()) return false;
		// The panel is behind an open container's own box.
		if (s instanceof AbstractContainerScreen<?> c && Draw.inside(x, y, c.leftPos, c.topPos, c.imageWidth, c.imageHeight)) return false;
		int[] b = Hud.box(it, false, s.width, s.height);
		if (b == null || !Draw.inside(x, y, b[0], b[1], b[2], b[3])) return false;
		float scale = Hud.scale(it);
		int px = (int) ((x - b[0]) / scale), py = (int) ((y - b[1]) / scale);
		for (Row r : it.rows) {
			if (py < r.y || py >= r.y + ROW) continue;
			if (r.request != null && button == 0 && px >= it.size[0] - 32) {
				if (!demo) PartyFinder.answer(r.request, px < it.size[0] - 18);
				return true;
			}
			if (r.name == null) {
				if (button == 0) Minecraft.getInstance().setScreen(new PartyScreen(null));
				return true;
			}
			if (button != 1) return false;
			menuOn = s;
			menu = menuFor(r.name, r.member, (int) x, (int) y);
			return true;
		}
		return false;
	}

	/** Everything you can do with a player, from whether they're with you and whether you lead. */
	public static PopMenu menuFor(String name, Party.Member member, int x, int y) {
		var mc = Minecraft.getInstance();
		PopMenu m = new PopMenu(name, x, y);
		boolean me = name.equalsIgnoreCase(Players.me());
		if (me) {
			if (demo || Party.leads() && Party.in()) m.add("Warp the party to you", () -> run("/p warp"));
			m.add("Open the party finder", () -> mc.setScreen(new PartyScreen(null)));
			if (demo || Party.in()) m.risky("Leave the party", "Leave: click again", () -> run("/p leave"));
			if (demo || Party.leads() && Party.in()) m.risky("Disband the party", "Disband: click again", () -> run("/p disband"));
			return m;
		}
		m.add("Message", () -> mc.setScreen(new ChatScreen("/msg " + name + " ", false)));
		m.add("View profile", () -> dev.zenith.profile.ProfileViewer.show(name));
		m.add("Go to their server", () -> run("/join " + name));
		m.add("Boop", () -> {
			if (!TestMode.blocks("/msg " + name + " Boop!")) Social.boop(name);
		});
		if (member == null) {
			if (Party.leads()) m.add("Invite to party", () -> run("/p invite " + name));
		} else if (demo || Party.leads()) {
			m.add("Promote", () -> run("/p promote " + name));
			m.risky("Make leader", "Hand over: click again", () -> run("/p transfer " + name));
			m.risky("Kick", "Kick: click again", () -> run("/p kick " + name));
		}
		return m;
	}

	private static void run(String command) {
		if (!demo || TestMode.running()) Outbox.send(command);
	}

	@Override public String id() { return id; }
	@Override public String name() { return name; }
	@Override public float defaultX() { return .012f; }
	@Override public float defaultY() { return .3f; }

	private List<Party.Member> members(boolean sample) {
		return sample || demo ? sample() : Party.members();
	}

	static List<Party.Member> sample() {
		return List.of(new Party.Member("Kamena", "DRAGON", 0xFFFF55FF, 0xFFFF55FF, true, true), new Party.Member("NightStary", "MVP+", 0xFF55FFFF, 0xFF55FFFF, true, false),
			new Party.Member("Defungus", "VIP", 0xFF55FF55, 0xFF55FF55, false, false));
	}

	private void build(boolean sample) {
		if (!TestMode.running() && demo && Party.in()) demo = false;
		Listing mine = PartyFinder.mine();
		List<Row> out = new ArrayList<>();
		size = null;
		rows = out;
		List<Party.Member> all = members(sample || demo && enabled());
		if (!sample && (!enabled() || all.isEmpty() && mine == null && Party.waiting().isEmpty())) return;
		var mc = Minecraft.getInstance();
		int y = 4, w = width.get();
		if (title.on()) {
			String right = Math.max(1, all.size()) + (mine != null ? "/" + mine.size : "");
			out.add(new Row(y, null, null, null, mine != null ? mine.name() : "Party", 0, right));
			w = Math.max(w, mc.font.width(mine != null ? mine.name() : "Party") + mc.font.width(right) + (mine != null ? 32 : 22));
			y += ROW + 1;
		}
		for (Party.Member m : all) {
			boolean me = m.name().equalsIgnoreCase(Players.me());
			if (me && !self.on()) continue;
			String far = "";
			if (!m.online()) far = "offline";
			else if (sample || demo) far = m.leader() ? "12m" : "";
			else if (distance.on() && !me && mc.level != null && mc.player != null) for (var p : mc.level.players())
				if (p.getName().getString().equalsIgnoreCase(m.name())) far = Math.round(p.distanceTo(mc.player)) + "m";
			out.add(new Row(y, m.name(), m, null, "", 0, far));
			w = Math.max(w, 12 + (heads.on() ? 14 : 0) + (m.leader() ? 10 : 0) + mc.font.width((ranks.on() && !m.rank().isEmpty() ? "[" + m.rank() + "] " : "") + m.name() + "  " + far));
			y += ROW;
		}
		if (waiting.on()) for (String n : sample || demo ? List.of("Arav05") : List.copyOf(Party.waiting())) {
			out.add(new Row(y, n, null, null, n, 0xFF8991A8, "invited"));
			w = Math.max(w, 30 + mc.font.width(n + "  invited"));
			y += ROW;
		}
		if (requests.on()) for (PartyFinder.Request r : List.copyOf(PartyFinder.requests())) {
			out.add(new Row(y, r.name, null, r, r.name, 0xFFFFFFFF, ""));
			w = Math.max(w, 64 + mc.font.width(r.name));
			y += ROW;
		}
		size = new int[]{w, y + 3};
	}

	@Override
	public Hud.Layout prepare(boolean sample) {
		build(sample);
		return size == null ? null : new Hud.Layout(size, this::paint);
	}

	private void paint(GuiGraphicsExtractor g, int x, int y) {
		var f = Minecraft.getInstance().font;
		int w = size[0];
		HudStyle.panel(g, x, y, w, size[1]);
		int hoverX = -1, hoverY = -1;
		int[] b = mx < 0 || menu != null ? null : Hud.box(this, false, g.guiWidth(), g.guiHeight());
		if (b != null && Draw.inside(mx, my, b[0], b[1], b[2], b[3])) {
			hoverX = (int) ((mx - b[0]) / Hud.scale(this));
			hoverY = (int) ((my - b[1]) / Hud.scale(this));
		}
		for (Row r : rows) {
			int ry = y + r.y, tx = x + 6;
			boolean over = hoverY >= r.y && hoverY < r.y + ROW;
			if (over) Draw.round(g, x + 2, ry, w - 4, ROW, 4, 0x20FFFFFF);
			if (r.name == null) {
				Listing mine = PartyFinder.mine();
				if (mine != null) {
					Draw.circle(g, tx + 3, ry + 6, 3, PartyFinder.live() || demo ? 0xFF5BE5AD : 0xFFFFC53D);
					tx += 10;
				}
				Draw.text(g, f, r.text, tx, ry + 3, mine != null ? mine.type.color : HudStyle.accent(x, ry));
				Draw.textRight(g, f, r.right, x + w - 6, ry + 3, HudStyle.text());
				continue;
			}
			boolean off = r.member == null || !r.member.online();
			if (heads.on()) {
				Heads.draw(g, r.name, tx, ry + 2, 10, 0xFF39405A);
				if (off) Draw.rect(g, tx, ry + 2, 10, 10, 0x80101420);
				tx += 14;
			}
			if (r.member == null) {
				Draw.text(g, f, r.text, tx, ry + 3, r.color);
				if (r.request != null) {
					int no = x + w - 17, yes = no - 15;
					boolean overYes = over && hoverX >= w - 32 && hoverX < w - 18, overNo = over && hoverX >= w - 18;
					Draw.round(g, yes, ry + 1, 13, 12, 3, overYes ? 0xFF5BE5AD : 0x505BE5AD);
					Draw.round(g, no, ry + 1, 13, 12, 3, overNo ? 0xFFFF7088 : 0x50FF7088);
					Draw.textCentered(g, f, "✔", yes + 7, ry + 3, 0xFFFFFFFF);
					Draw.textCentered(g, f, "✘", no + 7, ry + 3, 0xFFFFFFFF);
				} else Draw.textRight(g, f, r.right, x + w - 6, ry + 3, 0xFF737B92);
				continue;
			}
			float fade = off ? .55f : 1f;
			if (r.member.leader()) {
				Draw.text(g, f, "♛", tx, ry + 3, Anim.withAlpha(0xFFFFC53D, fade));
				tx += 10;
			}
			if (ranks.on() && !r.member.rank().isEmpty()) {
				String rank = "[" + r.member.rank() + "] ";
				Draw.text(g, f, rank, tx, ry + 3, Anim.withAlpha(r.member.rankColor(), fade));
				tx += f.width(rank);
			}
			Draw.text(g, f, r.name, tx, ry + 3, Anim.withAlpha(r.member.nameColor(), fade));
			Draw.textRight(g, f, r.right, x + w - 6, ry + 3, off ? 0xFFFF8A9A : 0xFF9AA3BC);
		}
	}
}
