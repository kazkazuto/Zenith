package dev.zenith.hoard;

import com.google.gson.JsonObject;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

final class Rooms
{
	private static final int[][] SOCKETS = {{230, 187}, {261, 120}, {314, 68}, {383, 40}, {457, 40}, {526, 68}, {579, 120}, {610, 187}};
	private static final long SPIN = 4_400;
	private static final int WHEEL = 224;

	private enum Kind {PAID, NIGHT, FELL, FLIP, LEARN, PRESTIGE}
	private record Cut(Kind kind, double a, double b, String text, long life) {}

	private final HoardScreen s;
	private final Deque<Cut> cuts = new ArrayDeque<>();
	private Cut cut;
	private long cutAt, enterAt, spinAt = -100_000, quietUntil;
	private int spinTo = -1, tick, traded;
	private boolean landed = true;
	private float turn, rows;

	Rooms(HoardScreen screen)
	{
		s = screen;
	}

	void enter(Snap state)
	{
		enterAt = s.now;
		if (state.phase.equals("host") && s.host() != null) s.say(s.host().hello);
		if (state.phase.equals("wheel") && state.wheel >= 0 && s.now - spinAt > SPIN) { spinTo = state.wheel; turn = (float) -center(state.wheel); }
		if (state.phase.equals("fell") && s.host() != null) s.say(s.host().fell);
		quietUntil = s.now + state.quiet;
		if (state.phase.equals("awake")) { s.over = HoardScreen.Over.NONE; Noise.BELL.play(); Noise.GROWL.play(1.2f); }
		if (state.phase.equals("play") && state.notch == 0) s.over = HoardScreen.Over.NONE;
	}

	boolean busy()
	{
		return cut != null || !cuts.isEmpty() || s.now - spinAt < SPIN + 300;
	}

	boolean covers()
	{
		return cut != null && cut.kind == Kind.FELL && s.now - cutAt > 1_000;
	}

	void take(JsonObject event, Snap state)
	{
		switch (event.get("e").getAsString())
		{
			case "paid" -> {
				double kept = event.get("kept").getAsDouble();
				int found = event.get("fragments").getAsInt();
				String text = event.get("shield").getAsBoolean() ? "The shield covered the rest" : kept >= 1 ? "You keep " + Paint.money(kept) + " coins" : "Nothing left over";
				cuts.add(new Cut(Kind.PAID, event.get("pulls").getAsInt(), found, text, 1_900));
			}
			case "night" -> { traded = 0; cuts.add(new Cut(Kind.NIGHT, event.get("scales").getAsInt(), state.nightFalls, best(event), 4_200)); }
			case "traded" -> traded = event.get("v").getAsInt();
			case "fell" -> cuts.add(new Cut(Kind.FELL, event.get("short").getAsDouble(), event.get("due").getAsDouble(), event.get("kept").getAsDouble() >= 1 ? "You keep the " + Paint.money(event.get("kept").getAsDouble()) + " you had before this debt, and your Talismans." : "You lose the coins you made for this debt. You keep your Talismans.", 4_300));
			case "flip" -> cuts.add(new Cut(Kind.FLIP, event.get("heads").getAsInt(), 0, "", 2_300));
			case "learned" -> cuts.add(new Cut(Kind.LEARN, state.eyes, 0, event.get("id").getAsString(), 2_000));
			case "prestige" -> cuts.add(new Cut(Kind.PRESTIGE, event.get("p").getAsInt(), 0, "", 3_800));
			case "wrong" -> { quietUntil = s.now + state.quiet; Noise.NO.play(); s.machine.shake(s.now, 5); }
			case "awake" -> { Noise.GOOD.play(); s.say("Good. Keep playing."); }
			case "wheel" -> {
				spinAt = s.now;
				spinTo = event.get("i").getAsInt();
				tick = 0;
				landed = false;
			}
			default -> {}
		}
	}

	void tick()
	{
		if (cut != null && s.now - cutAt >= cut.life)
		{
			boolean flip = cut.kind == Kind.PRESTIGE;
			cut = null;
			if (flip) s.flash(0xFFFFFFFF, 900);
		}
		if (cut != null || cuts.isEmpty() || s.machine.busy()) return;
		cut = cuts.removeFirst();
		cutAt = s.now;
		switch (cut.kind)
		{
			case PAID -> {
				s.later(260, () -> {
					Noise.GAVEL.play();
					Noise.WIN.play();
					s.dust.coins(320, 60, 30, 160);
					s.machine.shake(s.now, 4);
					if (s.host() != null) s.say(s.host().paid);
				});
			}
			case NIGHT -> {
				Noise.BELL.play();
				s.later(500, () -> Noise.BELL.play(1.2f));
				s.later(1_000, () -> { Noise.GOOD.play(); s.dust.sparks(320, 190, 40, 170, Paint.GOLD); });
			}
			case FELL -> {
				Noise.BAD.play();
				s.later(300, Noise.LEVER::play);
				s.later(1_000, Noise.FALL::play);
				s.later(3_800, () -> { Noise.LAND.play(); s.machine.shake(s.now, 9); });
			}
			case FLIP -> {
				for (int i = 0; i < 8; i++) s.later(i * 150L, () -> Noise.COIN.play(1.2f));
				boolean heads = cut.a > 0;
				s.later(1_300, () -> (heads ? Noise.BIG : Noise.BUST).play());
			}
			case LEARN -> {
				Noise.CARD.play();
				s.later(900, () -> { Noise.EYE.play(); s.dust.sparks(320, 150, 30, 150, 0xFF58E0A8); });
			}
			case PRESTIGE -> {
				Noise.OPEN.play();
				Noise.FLAP.play();
				s.later(900, Noise.GROWL::play);
				s.later(2_600, Noise.BIG::play);
			}
		}
	}

	boolean click()
	{
		if (cut == null) return false;
		if (s.now - cutAt > 600 && cut.kind != Kind.FLIP && cut.kind != Kind.PRESTIGE) cutAt = Math.min(cutAt, s.now - cut.life + 160);
		return true;
	}

	void cut()
	{
		if (cut == null) return;
		s.live = false;
		Paint.layer();
		long gone = s.now - cutAt;
		float t = gone / (float) cut.life;
		float fade = Math.min(1, Math.min(gone / 200f, (cut.life - gone) / 200f));
		switch (cut.kind)
		{
			case PAID -> {
				float drop = Paint.part(s.now, cutAt, 260);
				var pose = Paint.g.pose();
				pose.pushMatrix();
				pose.translate(320, 18);
				pose.rotate(-.1f);
				float grow = 4 - 2 * Paint.ease(drop);
				pose.scale(grow, grow);
				Paint.rect(-26, -8, 52, 16, Paint.alpha(0xD0200A06, fade));
				Paint.outline(-26, -8, 52, 16, 1.5f, Paint.alpha(0xFFD8402C, fade));
				Paint.text("PAID", 0, -4, 1, Paint.alpha(0xFFE8503A, fade), .5f, true);
				pose.popMatrix();
				if (gone <= 400) return;
				float wide = Paint.width(cut.text, 1.33f) + 28;
				String more = "+" + (int) cut.b + " Fragments" + (cut.a >= s.catalog.sparePulls ? ", " + (int) cut.a + " pulls to spare" : "");
				wide = Math.max(wide, Paint.width(more, 1) + 28);
				Paint.nine("ui/panel", 48, 8, Math.round(320 - wide / 2), 138, Math.round(wide), 44, Paint.alpha(Paint.WHITE, fade));
				Paint.center(cut.text, 320, 147, 1.33f, Paint.alpha(Paint.CREAM, fade));
				Paint.center(more, 320, 163, 1, Paint.alpha(0xFFFF8E7E, fade));
			}
			case NIGHT -> {
				Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF050304, .84f * fade));
				Paint.fade = fade;
				Paint.center("The Night is over", 320, 92, 2.33f, Paint.CREAM);
				Paint.center(cut.b == 0 ? "No falls, so it counts as two Nights." : cut.b == 1 ? "You fell once." : "You fell " + (int) cut.b + " times.", 320, 122, 1, Paint.MUTED);
				float pop = Paint.back(Paint.part(s.now, cutAt + 1_000, 300));
				if (gone > 1_000)
				{
					Paint.icon("scale", 320 - 20 * pop, 175 - 20 * pop, 40 * pop);
					Paint.center("+" + (int) cut.a + " Golden Scales", 320, 202, 1.33f, Paint.GOLD);
				}
				if (gone > 600) Paint.center(cut.text, 320, 138, 1, 0xFFFFE3A0);
				if (gone > 1_700) Paint.center(traded > 0 ? traded + (traded == 1 ? " of them is" : " of them are") + " for the coins you had left. Next is a free ticket that pays Golden Scales." : "Next is a free ticket that pays Golden Scales.", 320, 226, 1, Paint.CREAM);
				Paint.fade = 1;
			}
			case FELL -> fell(gone, fade);
			case FLIP -> {
				Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF050304, .8f * fade));
				float air = Math.min(1, gone / 1_300f);
				float y = 190 - (float) Math.sin(air * Math.PI) * 120;
				float flat = air >= 1 ? 1 : Math.abs((float) Math.cos(gone / 60.0));
				Paint.sprite("icon/coin", 320, y, 32, 32, 2.67f, 2.67f * Math.max(.08f, flat), 0, Paint.alpha(air >= 1 && cut.a == 0 ? 0xFF6A6460 : Paint.WHITE, fade));
				if (air >= 1) Paint.center(cut.a > 0 ? "Heads. Your bank doubled." : "Tails. The bank is empty.", 320, 246, 1.67f, Paint.alpha(cut.a > 0 ? Paint.GOLD : Paint.RED, fade));
				else Paint.center("Heads doubles it", 320, 246, 1.33f, Paint.alpha(Paint.MUTED, fade));
			}
			case LEARN -> {
				Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF050304, .5f * fade));
				Catalog.Talisman learned = s.catalog.talisman(cut.text);
				if (learned == null) return;
				float move = Paint.ease(Paint.part(s.now, cutAt + 500, 500));
				float size = 64 - 40 * move;
				Paint.icon(learned.id, 320 - size / 2, 180 - 60 * move - size / 2, size, Paint.alpha(Paint.WHITE, fade));
				Paint.center(learned.name + " is in the shop from now on", 320, 252, 1.33f, Paint.alpha(Paint.TIER[learned.tier], fade));
			}
			case PRESTIGE -> {
				float pull = t * t;
				Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF050304, Math.min(.75f, t * 1.4f)));
				for (int i = 0; i < 12; i++) Paint.sprite("ui/glow", 320, 180, 64, 64, .8f + pull * (14 + i), .35f + pull * 2.2f, i * .52f + gone / 1_400f, Paint.alpha(i % 2 == 0 ? 0xFF58E0A8 : 0xFFB24CFF, .5f));
				Paint.sprite("icon/golden_eye", 320, 180, 32, 32, 1.5f + pull * 9, 1.5f + pull * 9, gone / 900f, Paint.WHITE);
				if (t > .8f) Paint.rect(-100, 0, 840, 360, Paint.alpha(Paint.WHITE, (t - .8f) * 5));
			}
		}
	}

	private static String best(JsonObject event)
	{
		int jackpots = event.get("jackpots").getAsInt();
		return "Your biggest win was " + Paint.money(event.get("best").getAsDouble()) + (jackpots == 0 ? "." : jackpots == 1 ? ", and you hit a Jackpot." : ", and you hit " + jackpots + " Jackpots.");
	}

	private void fell(long gone, float fade)
	{
		if (gone < 1_000)
		{
			float open = Paint.back(gone / 360f);
			Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF050304, Math.min(.45f, gone / 700f)));
			Paint.sprite("scene/hole", 320, 262, 360, 110, 1.5f * open, 1.5f * open, 0, Paint.WHITE);
			Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF000000, Math.max(0, (gone - 760) / 240f)));
			return;
		}
		float down = gone - 1_000;
		int scroll = (int) (down * down / 5_200f + down * .25f) % 720;
		for (int y = -scroll; y < 360; y += 720) Paint.image("scene/void", -100, y, 840, 720);
		for (int i = 0; i < 14; i++)
		{
			float x = (i * 137 % 700) - 30;
			float y = 380 - (down * (.5f + i % 5 * .14f) + i * 97) % 460;
			Paint.sprite("icon/" + (i % 4 == 0 ? "coins" : "coin"), x, y, 32, 32, .5f + i % 3 * .2f, .5f + i % 3 * .2f, gone / 210f + i, 0xFFB8A890);
		}
		Paint.center("Short by " + Paint.money(cut.a), 320, 132, 2.67f, Paint.CREAM);
		if (gone > 1_700) Paint.center(cut.text, 320, 164, 1, Paint.MUTED);
		if (gone > 2_300) Paint.center("You try again. The debt is " + Paint.money(cut.b) + " now.", 320, 182, 1, 0xFFFFD98A);
		if (gone > cut.life - 450) Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF000000, (gone - cut.life + 450) / 300f));
	}

	void draw(Snap state)
	{
		if (covers()) return;
		switch (state.phase)
		{
			case "gate" -> gate(state);
			case "auction" -> auction(state);
			case "host" -> host(state);
			case "offer" -> offer(state);
			case "wheel" -> wheel(state);
			case "awake" -> awake(state);
			case "eye" -> eye(state);
			case "golden", "last" -> altar(state, .25f);
			case "prestige" -> open(state);
			case "stage" -> stage(state);
			case "finale" -> finale(state);
			default -> s.backdrop(state.stage, .4f);
		}
	}

	private float in(long wait)
	{
		return Paint.ease(Paint.part(s.now, enterAt + wait, 420));
	}

	private void altar(Snap state, float dim)
	{
		Paint.image("scene/altar", -100, 0, 840, 360);
		for (int i = 0; i < SOCKETS.length; i++)
		{
			float x = SOCKETS[i][0] - 100;
			float y = SOCKETS[i][1];
			if (i >= state.eyes) continue;
			float beat = (float) Math.sin(s.now / 500.0 + i);
			Paint.sprite("ui/glow", x, y, 64, 64, 1 + .08f * beat, 1 + .08f * beat, 0, 0x7758E0A8);
			Paint.sprite("icon/summoning_eye", x, y, 32, 32, .8f, .8f, 0, Paint.WHITE);
		}
		if (s.over == HoardScreen.Over.NONE) s.dust.embers(160, 210, 320, 15, 0x9958E0A8);
		if (dim > 0) Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF050304, dim));
	}

	private void gate(Snap state)
	{
		altar(state, 0);
		Catalog.Stage stage = s.catalog.stage(state.stage);
		Paint.center(state.awarded ? "Overtime" : "Prestige " + state.prestige, 320, 118, 1.33f, Paint.GOLD);
		Paint.center(stage.name, 320, 134, 2.67f, Paint.CREAM);
		Paint.wrap(stage.text, 320, 162, 210, 1, Paint.MUTED, .5f, true);
		scales(state);
		Paint.nine("ui/panel", 48, 8, 180, 226, 280, 96, Paint.WHITE);
		String title = state.awarded ? "Overtime Night " + (state.overtime + 1) : "Eye " + (state.eyes + 1) + " of 8, " + Math.min(state.nights, state.nightsNeeded) + " of " + state.nightsNeeded + " Nights done";
		Paint.center(title, 320, 235, 1.33f, Paint.CREAM);
		String text = state.awarded ? "You have The Sunk Cost, so there is nothing left to unlock. You can keep playing if you like."
				: state.asleep ? "You can earn this Eye after " + Paint.number(Math.ceil(state.opensAt / 360_000.0) / 10) + " hours of play. You have " + Paint.number(Math.floor(state.playedMs / 360_000.0) / 10) + ". Nights still pay Golden Scales."
				: "A Night is six debts. A Night without a fall counts as two. Eight Eyes open Prestige " + (state.prestige + 1) + (state.prestige >= 9 ? " and get you The Sunk Cost." : ", with " + unlocks(s.catalog.stage(state.stage + 1)) + ".");
		Paint.wrap(text, 320, 251, 262, 1, Paint.CREAM, .5f, true);
		boolean ready = s.button("Start a Night", "candle", 250, 291, 140, 26, true, () -> { Noise.LIGHT.play(); s.send("start"); });
		if (ready) s.tooltip(stage.name, Paint.GOLD, stage.rule);
		s.button("Upgrades", "scale", 30, 326, 120, 22, true, () -> s.openBook(0));
		if (state.scales >= cheapest()) s.glow(30, 326, 120, 22);
		s.button("Talismans", "ender_artifact", 156, 326, 100, 22, true, () -> s.openBook(1));
		if (!state.weapons.getFirst().isEmpty()) s.button("Loadout", state.weapons.getFirst(), 262, 326, 100, 22, true, () -> s.openBook(4));
		s.button("Feats", "star", 368, 326, 84, 22, true, () -> s.openBook(2));
		s.button("Guide", "question", 458, 326, 84, 22, true, () -> s.openBook(Ledger.GUIDE));
		s.button("Menu", 560, 326, 60, true, () -> s.over = HoardScreen.Over.PAUSE);
		if (s.live && state.scales >= cheapest() && s.unseen("tree")) s.tooltip("You have Golden Scales", Paint.GOLD, "They buy upgrades you keep forever. Click Upgrades in the bottom left.");
	}

	private int cheapest()
	{
		int least = Integer.MAX_VALUE;
		for (Catalog.Node node : s.catalog.tree)
		{
			int level = s.book().tree(node.id);
			if (level < node.max && (node.needs.isEmpty() || s.book().tree(node.needs) > 0)) least = Math.min(least, node.price(level));
		}
		return least;
	}

	private void scales(Snap state)
	{
		Paint.nine("ui/plate", 24, 5, 528, 4, 104, 28, Paint.WHITE);
		Paint.icon("scale", 534, 9, 18);
		Paint.text(String.valueOf(state.scales), 556, 8, 1.33f, Paint.GOLD);
		Paint.text("Golden Scales", 556, 21, .67f, Paint.MUTED);
		if (s.over(528, 4, 104, 28)) s.tooltip("Golden Scales", Paint.GOLD, "They buy upgrades you keep forever. You get them for finishing Nights, for Jackpots, for feats and for every Prestige.");
	}

	private void auction(Snap state)
	{
		Paint.image("scene/auction", -100, 0, 840, 360);
		Snap.Lot lot = state.lot;
		if (lot == null) return;
		int[] at = {4, 88, 456};
		for (int i = 0; i < 3; i++)
		{
			boolean leads = lot.leader == i && !lot.over;
			float bob = leads ? Math.abs((float) Math.sin(s.now / 180.0)) * 3 : 0;
			Paint.image("scene/stranger_" + i, at[i], 190 - bob, 120, 160, lot.over && lot.leader != i || !lot.still[i] && !leads ? 0xFF55504C : Paint.WHITE);
			if (!lot.still[i] && !lot.over) Paint.center("Out", at[i] + 60, 184, 1, Paint.MUTED);
			else if (leads) s.drawBubble(lot.bid + "%", at[i] + 44, 166, 1, 60);
		}
		String name;
		String text;
		String icon;
		int color = Paint.GOLD;
		switch (lot.kind)
		{
			case "talisman" -> {
				Catalog.Talisman talisman = s.catalog.talisman(lot.id);
				name = talisman.name;
				text = talisman.text;
				icon = talisman.id;
				color = Paint.TIER[talisman.tier];
			}
			case "fragments" -> { name = lot.id + " Fragments"; text = "They buy Talismans in the shop."; icon = s.fragment(); }
			case "scales" -> { name = lot.id + " Golden Scales"; text = "They buy upgrades you keep forever."; icon = "scale"; }
			default -> { name = "Extra Talisman Slot"; text = "Wear 1 more Talisman tonight."; icon = "lock"; }
		}
		Paint.sprite("ui/glow", 322, 160, 64, 64, 1.6f, 1.6f, 0, 0x66FFE0A0);
		Paint.icon(icon, 302, 140 + (float) Math.sin(s.now / 600.0) * 3, 40);
		Paint.nine("ui/panel", 48, 8, 210, 62, 220, 50, Paint.WHITE);
		Paint.fit(name, 320, 70, 204, 1.33f, color, .5f, true);
		Paint.wrap(text, 320, 87, 200, .67f, Paint.CREAM, .5f, true);
		Paint.nine("ui/panel", 48, 8, 196, 262, 248, 88, Paint.WHITE);
		if (lot.over)
		{
			boolean yours = lot.leader == 9;
			Paint.center(yours ? "Sold to you" : "Sold to somebody else", 320, 274, 1.33f, yours ? Paint.GOLD : Paint.CREAM);
			Paint.center(yours ? "Every debt tonight is " + lot.bid + "% bigger." : "Your debts stay the way they were.", 320, 292, 1, Paint.MUTED);
			s.button("Go to the table", 260, 314, 120, true, () -> s.send("pass"));
			return;
		}
		Paint.center("Bid with your debts. If you win, they all grow by that much tonight.", 320, 271, .67f, Paint.CREAM);
		Paint.center("Now at " + lot.bid + "%", 320, 282, 1.33f, 0xFFFFE3A0);
		int[] ups = {1, 3, 8};
		for (int i = 0; i < 3; i++)
		{
			int up = ups[i];
			s.button("+" + up + "%", 212 + i * 52, 302, 48, true, () -> { Noise.GAVEL.play(); s.send("bid", "up", up); });
		}
		s.button("Pass", 370, 302, 58, true, () -> s.send("pass"));
		Paint.center("You'd be at " + (lot.bid + 1) + ", " + (lot.bid + 3) + " or " + (lot.bid + 8) + "%", 320, 328, .67f, Paint.MUTED);
	}

	private void host(Snap state)
	{
		s.backdrop(state.stage, .3f);
		Catalog.Host host = s.host();
		if (host == null) return;
		boolean pair = state.hosts.size() > 1;
		float in = in(0);
		Paint.sprite("scene/host_" + host.id + (s.now / 130 % 2 == 0 && s.now - enterAt < 2_600 ? "_1" : "_0"), 170 - 220 * (1 - in), 170 + (float) Math.sin(s.now / 900.0) * 3, 168, 132, 2, 2, 0, Paint.WHITE);
		float y = 64;
		Paint.nine("ui/panel", 48, 8, 340, y, 270, pair ? 236 : 180, Paint.alpha(Paint.WHITE, in));
		Paint.fade = in(150);
		Paint.text("Tonight's dragon and his rule", 356, y + 12, .67f, Paint.MUTED);
		Paint.text(host.name, 356, y + 22, 1.67f, Paint.GOLD);
		float line = Paint.wrap(host.text, 356, y + 42, 240, 1, Paint.CREAM, 0, true) + 6;
		if (pair)
		{
			Catalog.Host other = s.catalog.host(state.hosts.get(1));
			Paint.text("And " + other.name, 356, line + 4, 1.33f, 0xFFFFB84A);
			line = Paint.wrap(other.text, 356, line + 20, 240, 1, Paint.CREAM, 0, true) + 6;
		}
		Paint.icon("fragment_" + host.id, 356, line - 1, 21);
		line = Math.max(line + 24, Paint.wrap(host.shard, 382, line + 1, 214, 1, 0xFFFFB0A0, 0, true) + 6);
		Paint.text("Your first debt is " + Paint.money(state.owed) + " coins.", 356, line + 2, 1, 0xFFFFE3A0);
		Paint.fade = 1;
		float bottom = y + (pair ? 236 : 180);
		s.button("Start", 400, bottom - 32, 150, in(300) >= 1, () -> { Noise.LIGHT.play(); s.send("sit"); });
		s.bubbleAt(300, 40);
	}

	private void offer(Snap state)
	{
		s.backdrop(state.stage, .55f);
		s.drawHost(s.host(), -20, 24, s.now - enterAt < 1_600);
		Paint.center("Pick a contract", 350, 34, 2, Paint.CREAM);
		Paint.center("Debt " + state.debt + " is paid. The one you pick lasts until the Night is over.", 350, 54, 1, Paint.CREAM);
		Paint.center("The next debt is " + Paint.money(state.owed) + ".", 350, 66, 1, 0xFFFFE3A0);
		int count = state.choices.size();
		float left = 350 - count * 62 + 3;
		for (int i = 0; i < count; i++)
		{
			Catalog.Picture boon = s.catalog.boon(state.choices.get(i));
			if (boon == null) continue;
			int index = i;
			float in = Paint.back(Paint.part(s.now, enterAt + 120 + i * 90L, 300));
			float x = left + i * 124;
			float y = 84 + (1 - in) * 300;
			boolean hover = s.over(x, 84, 118, 176);
			if (hover) y -= 5;
			Paint.nine("ui/panel_paper", 48, 8, x, y, 118, 170, hover ? Paint.WHITE : 0xFFE6DCC8);
			Paint.icon(s.icon(boon.icon), x + 41, y + 14, 36);
			Paint.wrap(boon.name, x + 59, y + 56, 104, 1, 0xFF3A1808, .5f, false);
			Paint.wrap(boon.text, x + 59, y + 80, 98, .67f, 0xFF4A2A14, .5f, false);
			Paint.rect(x + 18, y + 148, 82, .7f, 0xFF6A4A2C);
			if (hover) Paint.text("You", x + 26, y + 139, 1, 0xFF2A3A8A, 0, false);
			Paint.text("x", x + 18, y + 140, .67f, 0xFF8A3020, 0, false);
			s.hit(x, 84, 118, 172, () -> { if (s.settled()) { Noise.PEN.play(1.4f); s.send("offer", "i", index); } });
		}
		s.wallet(state);
	}

	private void awake(Snap state)
	{
		s.backdrop(state.stage, .6f);
		s.drawHost(s.host(), -20, 24, s.now - enterAt < 1_600);
		long minutes = state.playedMs / 60_000;
		Paint.center("Are you still playing?", 380, 34, 2, Paint.CREAM);
		Paint.center("That's " + (minutes < 120 ? minutes + " minutes" : minutes / 60 + " hours") + " so far.", 380, 58, 1, Paint.MUTED);
		Paint.center("Click these three, from left to right", 380, 84, 1, 0xFFFFE3A0);
		for (int i = 0; i < state.asked.length; i++)
		{
			float x = 380 + (i - 1) * 46;
			if (i == state.pointed) Paint.sprite("ui/glow", x, 118, 64, 64, .9f, .9f, 0, 0x99FFC23A);
			Paint.icon(s.reel(state.asked[i]), x - 16, 102, 32, i < state.pointed ? 0xFF55504C : Paint.WHITE);
			if (i < state.pointed) Paint.icon("check", x - 8, 110, 16);
		}
		long left = quietUntil - s.now;
		boolean wait = left > 0;
		for (int i = 0; i < state.lineup.length; i++)
		{
			int index = i;
			float x = 268 + i % 4 * 57;
			float y = 152 + i / 4 * 57;
			boolean hover = !wait && s.over(x, y, 52, 52);
			Paint.nine("ui/panel", 48, 8, x, y, 52, 52, Paint.WHITE);
			if (hover) Paint.outline(x - 1, y - 1, 54, 54, 1.5f, Paint.GOLD);
			Paint.icon(s.reel(state.lineup[i]), x + 8, y + 8, 36, wait ? 0xFF55504C : Paint.WHITE);
			if (!wait) s.hit(x, y, 52, 52, () -> { if (s.settled()) s.send("point", "i", index); });
		}
		Paint.center(wait ? "Wrong one. Three new ones in " + (left / 1_000 + 1) + "s" : "Take your time. The candle doesn't burn.", 380, 276, 1, wait ? Paint.RED : Paint.MUTED);
	}

	private double center(int wedge)
	{
		double total = 0;
		double before = 0;
		for (int i = 0; i < s.catalog.wheel.size(); i++)
		{
			int weight = s.catalog.wheel.get(i).weight;
			if (i < wedge) before += weight;
			if (i == wedge) before += weight / 2.0;
			total += weight;
		}
		return before / total * Math.PI * 2;
	}

	private void wheel(Snap state)
	{
		s.backdrop(state.stage, .6f);
		long gone = s.now - spinAt;
		boolean spinning = gone < SPIN;
		if (spinTo >= 0 && gone < SPIN + 300)
		{
			float t = 1 - Math.min(1, gone / (float) SPIN);
			double end = -center(spinTo) - Math.PI * 2 * 7;
			double was = Math.toRadians(20);
			turn = (float) (end * (1 - t * t * t * t) + was * t);
			int notch = (int) Math.floor(turn / (Math.PI / 12));
			if (notch != tick) { tick = notch; Noise.TICK.play(.8f + t * .6f); }
			if (!spinning && !landed) { landed = true; Noise.GOOD.play(); s.dust.sparks(320, 66, 16, 120, Paint.GOLD); }
		}
		Paint.sprite("scene/wheel_" + (state.hosts.isEmpty() ? "golden" : state.hosts.getFirst()), 320, 176, WHEEL, WHEEL, 1, 1, turn, Paint.WHITE);
		Paint.sprite("icon/wormhole_core", 320, 176, 32, 32, 1.3f, 1.3f, -turn * .4f, Paint.WHITE);
		float kick = spinning ? (float) Math.sin(s.now / 24.0) * .16f * (1 - gone / (float) SPIN) : 0;
		Paint.sprite("scene/pointer", 320, 58, 20, 28, 1, 1, kick, Paint.WHITE);
		Paint.center("The Wormhole Wheel", 320, 10, 1.67f, Paint.CREAM);
		Paint.center("You get a free spin for paying the third debt. You can't lose anything.", 320, 28, 1, Paint.MUTED);
		if (!spinning && spinTo >= 0 && state.wheel >= 0)
		{
			Paint.nine("ui/panel", 48, 8, 236, 292, 168, 24, Paint.WHITE);
			Paint.center(s.catalog.wheel.get(spinTo).name, 320, 300, 1, Paint.GOLD);
		}
		if (!spinning) wedge();
		boolean more = state.wheelSpins > 0;
		if (!spinning) s.button(more ? state.wheel >= 0 ? "Spin again" : "Spin" : "Back to the table", 255, 322, 130, true, () -> { if (s.settled()) { Noise.LEVER.play(); s.send("wheel"); } });
		s.wallet(state);
	}

	private void wedge()
	{
		double far = Math.hypot(s.mx - 320, s.my - 176);
		if (far < 26 || far > WHEEL / 2.0) return;
		int total = s.catalog.wheel.stream().mapToInt(picture -> picture.weight).sum();
		double at = (Math.atan2(s.mx - 320, 176 - s.my) - turn) / (Math.PI * 2);
		double left = (at - Math.floor(at)) * total;
		for (var picture : s.catalog.wheel)
			if ((left -= picture.weight) < 0)
			{
				s.tooltip(picture.name, Paint.GOLD, Math.max(1, Math.round(picture.weight * 100f / total)) + "% of the wheel");
				return;
			}
	}

	private void eye(Snap state)
	{
		altar(state, .45f);
		Paint.center(state.awarded ? "A new Talisman for the shop" : "You earned an Eye", 320, 24, 2, Paint.CREAM);
		Paint.center("Pick a Talisman. The shop can sell it from now on, and you keep that forever.", 320, 48, 1, Paint.CREAM);
		if (!state.awarded) Paint.center(state.eyes >= 8 ? "That was the last Eye. The next Prestige is open." : state.eyes + " of 8 Eyes. " + (8 - state.eyes) + " more to Prestige " + (state.prestige + 1) + ".", 320, 62, 1, 0xFF8FE8C8);
		int count = state.choices.size();
		if (count == 0)
		{
			s.button("You have them all. Go on", 235, 180, 170, true, () -> s.send("eye", "i", 0));
			return;
		}
		float left = 320 - count * 64 + 4;
		for (int i = 0; i < count; i++)
		{
			Catalog.Talisman talisman = s.catalog.talisman(state.choices.get(i));
			if (talisman == null) continue;
			int index = i;
			float in = Paint.back(Paint.part(s.now, enterAt + 150 + i * 110L, 320));
			float x = left + i * 128;
			float y = 92 + (1 - in) * 300;
			boolean hover = s.over(x, 92, 120, 150);
			if (hover) y -= 4;
			Paint.nine("ui/panel", 48, 8, x, y, 120, 150, Paint.WHITE);
			if (hover) Paint.outline(x - 1, y - 1, 122, 152, 1.5f, Paint.TIER[talisman.tier]);
			Paint.sprite("ui/glow", x + 60, y + 34, 64, 64, 1, 1, 0, Paint.alpha(Paint.TIER[talisman.tier], .5f));
			Paint.icon(talisman.id, x + 42, y + 16, 36);
			Paint.wrap(talisman.name, x + 60, y + 60, 108, 1, Paint.TIER[talisman.tier], .5f, true);
			Paint.center(s.catalog.tiers.get(talisman.tier), x + 60, y + 82, .67f, Paint.MUTED);
			Paint.wrap(talisman.text, x + 60, y + 94, 104, .67f, Paint.CREAM, .5f, true);
			s.hit(x, 92, 120, 150, () -> { if (s.settled()) s.send("eye", "i", index); });
		}
	}

	private void open(Snap state)
	{
		altar(state, 0);
		Paint.sprite("ui/glow", 320, 130, 64, 64, 5 + .2f * (float) Math.sin(s.now / 300.0), 3.4f, 0, 0x99B24CFF);
		Paint.nine("ui/panel", 48, 8, 140, 200, 360, 136, Paint.WHITE);
		Paint.center("All eight Eyes are in", 320, 209, 1.67f, Paint.GOLD);
		boolean last = state.prestige >= 9;
		Paint.wrap(last ? "This is the last Prestige. You get The Sunk Cost." : "You can go to Prestige " + (state.prestige + 1) + ", " + s.catalog.stage(state.stage + 1).name + ". It unlocks " + unlocks(s.catalog.stage(state.stage + 1)) + ".", 320, 228, 336, 1, Paint.CREAM, .5f, true);
		Paint.icon("scale", 156, 252, 12);
		Paint.text("You get 10 Golden Scales.", 172, 255, 1, Paint.GOLD);
		Paint.icon("check", 156, 266, 12);
		Paint.text("You keep your upgrades, weapons, pets, levels and Talismans in the shop.", 172, 269, .67f, Paint.CREAM);
		Paint.icon("cross", 156, 280, 12);
		Paint.text(last ? "You lose nothing." : "You need 8 new Eyes for the next one, and the debts get bigger.", 172, 283, .67f, Paint.CREAM);
		s.button(last ? "Finish" : "Go to Prestige " + (state.prestige + 1), 245, 304, 150, in(600) >= 1, () -> s.send("prestige"));
	}

	private String unlocks(Catalog.Stage stage)
	{
		Catalog.Ticket ticket = s.catalog.ticket(stage.ticket);
		return (ticket == null ? "" : ticket.from == s.catalog.stages.indexOf(stage) + 1 ? the(ticket.name) + " ticket and " : "all-gold tickets and ") + the(s.ledger.toy(stage)) + (s.catalog.ticket(stage.toy) == null ? "" : " ticket");
	}

	private static String the(String name)
	{
		return name.startsWith("The ") ? name : "the " + name;
	}

	private void stage(Snap state)
	{
		s.backdrop(state.stage, .25f);
		Catalog.Stage stage = s.catalog.stage(state.stage);
		Paint.rect(-100, 60, 840, 64, Paint.alpha(0xFF050304, .8f * in(0)));
		Paint.fade = in(200);
		Paint.center("Prestige " + state.prestige, 320, 68, 1.33f, Paint.GOLD);
		Paint.center(stage.name, 320, 84, 3, Paint.CREAM);
		Paint.center(stage.text, 320, 132, 1, Paint.CREAM);
		Paint.center("Here it takes " + stage.nights + " Nights to earn an Eye, and one without a fall counts as two.", 320, 146, 1, 0xFF8FE8C8);
		Paint.fade = in(700);
		Catalog.Ticket ticket = s.catalog.ticket(stage.ticket);
		if (ticket != null && ticket.from != state.stage) ticket = null;
		Catalog.Weapon weapon = s.catalog.weapon(stage.toy);
		Catalog.Pet pet = s.catalog.pet(stage.toy);
		Catalog.Talisman talisman = weapon == null && pet == null ? s.catalog.talisman(stage.toy) : null;
		Catalog.Ticket second = s.catalog.ticket(stage.toy);
		int count = 1 + (ticket == null ? 0 : 1) + (weapon == null && pet == null && talisman == null && second == null ? 0 : 1);
		rows = 320 - count * 99 + 5;
		row(0, null, "New rule", stage.rule);
		if (ticket != null) row(1, "ticket/" + ticket.id + "_small", ticket.name, ticket.text);
		if (second != null) row(count - 1, "ticket/" + second.id + "_small", second.name, second.text);
		if (weapon != null) row(count - 1, "icon/" + weapon.id, weapon.name, weapon.text);
		if (pet != null) row(count - 1, "icon/pet_" + pet.id.toLowerCase(Locale.ROOT), pet.name + " pet", pet.id.equals("WOLF") ? "He gains XP with every pull. You can switch to the Sheep under Loadout." : s.petText(pet, s.book().petLevel(pet.id)));
		if (talisman != null) row(count - 1, "icon/" + talisman.id, talisman.name, talisman.text);
		Paint.fade = 1;
		s.button("Go on", 260, 318, 120, in(1_000) >= 1, () -> s.send("prestige"));
	}

	private void row(int index, String picture, String title, String text)
	{
		float x = rows + index * 198;
		Paint.nine("ui/panel", 48, 8, x, 168, 188, 130, Paint.WHITE);
		if (picture == null) Paint.icon("gavel", x + 74, 178, 40);
		else if (picture.startsWith("ticket")) Paint.sprite(picture, x + 94, 198, 44, 30, 1.33f, 1.33f, -.06f, Paint.WHITE);
		else Paint.sprite(picture, x + 94, 198, 32, 32, 1.33f, 1.33f, 0, Paint.WHITE);
		Paint.fit(title, x + 94, 226, 172, 1.33f, Paint.GOLD, .5f, true);
		Paint.wrap(text, x + 94, 244, 168, 1, Paint.CREAM, .5f, true);
	}

	private void finale(Snap state)
	{
		Paint.image("scene/last_room", -100, 0, 840, 360);
		Paint.center(String.valueOf(state.playedMs / 3_600_000), 319, 62, 4, Paint.alpha(Paint.GOLD, in(400)));
		Paint.center("hours", 319, 98, 1.33f, Paint.alpha(Paint.CREAM, in(400)));
		Paint.rect(-100, 196, 840, 164, Paint.alpha(0xFF050304, .82f * in(400)));
		Paint.fade = in(700);
		Paint.center("The Sunk Cost", 320, 204, 2.67f, Paint.GOLD);
		Paint.center("Congratulations. You just wasted " + state.playedMs / 3_600_000 + " hours of your life.", 320, 230, 1.33f, Paint.CREAM);
		Paint.fade = in(1_600);
		Paint.center(String.format(Locale.ROOT, "%,d pulls, %,d tickets and %,d falls.", s.book().count("pulls"), state.scratched, state.falls), 320, 250, 1, Paint.MUTED);
		Paint.center("Your biggest win was " + Paint.money(state.biggestWin) + ".", 320, 264, 1, Paint.MUTED);
		Paint.center("The Sunk Cost is now on every profile you own. The Wardrobe has a button to take it off.", 320, 278, 1, Paint.MUTED);
		Paint.fade = 1;
		s.button("Done", 270, 300, 100, in(2_600) >= 1, () -> s.send("prestige"));
	}
}
