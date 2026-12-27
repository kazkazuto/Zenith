package dev.zenith.hoard;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.LongSupplier;

public final class HoardScreen extends Screen
{
	private static final int ESC = 256, ENTER = 257, TAB = 258, SPACE = 32;
	static final double BIG = .15;
	static final int BELL_Y = 146, RUSH_Y = 84, SURE_Y = 206;
	private static final int WAX = 8, BAG = 9, SEAT = 10, SCALE = 11, RUSH = 12, SURE = 13, HIRE = 14;
	private static final int[] EXTRAS = {RUSH, SURE, WAX, BAG, SEAT, SCALE};
	private static final String[] JACKPOTS = {"Jackpot", "Double Jackpot", "Triple Jackpot", "Quadruple Jackpot", "Dragon Jackpot"};
	private static final float[][] SIGN = signBulbs();
	private static final long HOLD = 350;
	private static final int[][] TRIPLES = triples();
	private static final Deque<Heard> CHAT = new ArrayDeque<>();
	private static final Random RANDOM = new Random();
	static LongSupplier clock = Util::getMillis;
	private static boolean auto;

	private record Hit(float x, float y, float w, float h, Runnable click) {}
	private record Pop(String text, double count, float x, float y, float scale, int color, long at, long life) {}
	private record Plan(int a, int b, double worth) {}
	private record Toast(String icon, String title, String text, int color) {}
	private record Heard(String text, long at) {}
	private record Later(long at, Runnable run) {}

	enum Over {NONE, SHOP, COINS, BOOK, PAUSE, DOORS}

	final Catalog catalog = HoardLink.catalog;
	final Dust dust = new Dust();
	final Machine machine = new Machine(this);
	final Slips slips = new Slips(this);
	final Tables tables = new Tables(this);
	final Rooms rooms = new Rooms(this);
	final Ledger ledger = new Ledger(this);
	private final Coach coach = new Coach(this);
	private final Map<String, Integer> did = new HashMap<>();
	private final List<Hit> hits = new ArrayList<>();
	private final List<Pop> pops = new ArrayList<>();
	private final List<Toast> toasts = new ArrayList<>();
	private long toastAt;
	private final List<Later> laters = new ArrayList<>();
	private final Set<String> tipped = new HashSet<>();
	private final long[] firedAt = new long[24];
	Snap shown = HoardLink.state;
	long now = clock.getAsLong();
	float mx, my;
	boolean live = true;
	Over over = Over.NONE;
	boolean held;
	int swapA = -1, swapB = -1, shotReels;
	private Snap next;
	private long last, readyAt, sentAt, bubbleAt = -10_000, flashAt = -10_000, flashLife = 1, shopAt;
	private boolean waiting;
	private Runnable queued;
	private boolean queuedPull, cranking;
	private long crankAt;
	private String bubble = "";
	private int flashColor, aim = -1, picked = -1, dragging = -1, swapping = -1;
	private float dragX, dragY;
	private double purse, bank, manaBar, manaUp;
	private long manaAt = -10_000;
	private JsonObject jackpot;
	private long nearAt = -9_999;
	private int jackSize, jackPoints;
	private double jackWon, gainFrom;
	private long jackAt = -100_000, gainAt = -10_000;
	private final long[] readyFrom = new long[2], bumpAt = new long[8];
	private float cut;
	private boolean spaceDown;
	private String tipTitle;
	private int tipColor;
	private String[] tipText;

	public HoardScreen()
	{
		super(Component.literal("The Hoard"));
		reset();
	}

	void reset()
	{
		shown = HoardLink.state;
		if (shown == null) return;
		next = null;
		waiting = false;
		queued = null;
		now = clock.getAsLong();
		readyAt = now + shown.busy;
		purse = shown.purse;
		bank = shown.bank;
		manaBar = shown.mana;
		cranking = false;
		cut = burnt(shown.notch);
		aim = picked = dragging = swapping = -1;
		machine.show(shown);
		slips.show(shown.slip);
		tables.show(shown.table);
		rooms.enter(shown);
	}

	static void heard(String text)
	{
		synchronized (CHAT)
		{
			CHAT.addLast(new Heard(text, clock.getAsLong()));
			while (CHAT.size() > 4) CHAT.removeFirst();
		}
	}

	Book book()
	{
		return HoardLink.book == null ? new Book() : HoardLink.book;
	}

	private float burnt(int notch)
	{
		return notch * 120f / catalog.notches;
	}

	void fresh()
	{
		tipped.clear();
		did.clear();
	}

	int did(String action)
	{
		return did.getOrDefault(action, 0);
	}

	boolean rushing()
	{
		return cranking && now - crankAt > HOLD || minion() || queued != null && queuedPull;
	}

	private boolean minion()
	{
		return auto && book().tree("minion") > 0 && !shown.canPay;
	}

	boolean settled()
	{
		return !machine.busy() && !rooms.busy() && !slips.busy() && !tables.busy();
	}

	private boolean covered()
	{
		return slips.active() || tables.active();
	}

	int tokens()
	{
		return next == null ? shown.tokens : next.tokens;
	}

	String fragment()
	{
		return shown.hosts.isEmpty() ? "fragment" : "fragment_" + shown.hosts.getFirst();
	}

	String icon(String id)
	{
		return id.equals("fragment") ? fragment() : id;
	}

	String reel(int symbol)
	{
		String id = catalog.symbols.get(symbol).id;
		return "reel_" + (id.equals("dragon_fragment") && !shown.hosts.isEmpty() ? fragment() : id);
	}

	String name(int symbol)
	{
		return catalog.symbols.get(symbol).id.equals("dragon_fragment") && host() != null ? host().name + " Fragment" : catalog.symbols.get(symbol).name;
	}

	void send(String action, Object... pairs)
	{
		if (waiting && clock.getAsLong() - sentAt < 4_000) return;
		waiting = true;
		sentAt = now;
		did.merge(action, 1, Integer::sum);
		HoardLink.send(action, pairs);
	}

	boolean sending()
	{
		return waiting && clock.getAsLong() - sentAt < 4_000;
	}

	void later(long wait, Runnable run)
	{
		laters.add(new Later(now + wait, run));
	}

	void pop(String text, float x, float y, float scale, int color, long life)
	{
		pop(text, 0, x, y, scale, color, life);
	}

	private void pop(String text, double count, float x, float y, float scale, int color, long life)
	{
		if (pops.size() > 24) pops.removeFirst();
		pops.add(new Pop(text, count, x, y, scale, color, now, life));
	}

	void toast(String icon, String title, String text, int color)
	{
		if (toasts.size() > 9) toasts.remove(1);
		toasts.add(new Toast(icon, title, text, color));
	}

	void flash(int color, long life)
	{
		flashColor = color;
		flashAt = now;
		flashLife = life;
	}

	void say(List<String> lines)
	{
		if (lines != null && !lines.isEmpty()) say(lines.get(RANDOM.nextInt(lines.size())));
	}

	void say(String text)
	{
		bubble = text;
		bubbleAt = now;
	}

	Catalog.Host host()
	{
		return shown.hosts.isEmpty() ? null : catalog.host(shown.hosts.getFirst());
	}

	void update(JsonObject message, Snap state)
	{
		now = clock.getAsLong();
		long trip = Math.clamp(now - sentAt, 0, 900);
		waiting = false;
		double gained = state.mana - mana();
		if (gained > .3 && state.pulls >= shown.pulls) { manaUp = gained; manaAt = now; }
		next = state;
		readyAt = now + Math.max(0, state.busy - trip);
		String action = message.has("a") ? message.get("a").getAsString() : "";
		JsonArray log = message.has("log") ? message.getAsJsonArray("log") : new JsonArray();
		if (message.has("no"))
		{
			String no = message.get("no").getAsString();
			if (action.equals("pull")) machine.cancel();
			if (!no.isEmpty())
			{
				Noise.NO.play();
				pop(no, 320, 268, 1, Paint.RED, 2_000);
			}
			else if (action.equals("pull"))
			{
				queued = this::pull;
				queuedPull = true;
			}
		}
		boolean dealt = state.slip != null && !slips.holds(state.slip);
		slips.update(state.slip, dealt);
		tables.update(state.table);
		for (JsonElement element : log) take(element.getAsJsonObject(), action, state);
		if (action.equals("deposit")) Noise.COIN.play();
		if (action.equals("light"))
		{
			Noise.LIGHT.play();
			cut = 0;
		}
	}

	private void after(Runnable run)
	{
		later(0, () -> {
			if (settled()) run.run();
			else later(60, () -> after(run));
		});
	}

	private void take(JsonObject event, String action, Snap state)
	{
		switch (event.get("e").getAsString())
		{
			case "pull", "aspect_of_the_end", "terminator", "hyperion" -> {
				String kind = event.get("e").getAsString();
				if (kind.equals("aspect_of_the_end")) Noise.BLINK.play();
				if (kind.equals("terminator")) { Noise.ARROW.play(); later(90, () -> Noise.ARROW.play(1.1f)); later(180, () -> Noise.ARROW.play(1.2f)); }
				Catalog.Weapon used = catalog.weapon(kind);
				if (used != null) pop(used.ability, 320, 90, 1.33f, 0xFF8CC8FF, 1_300);
				if (kind.equals("hyperion")) { Noise.BLAST.play(); flash(0xFFE8E0FF, 260); }
				machine.land(event, now);
			}
			case "bone" -> machine.bone(event.get("total").getAsDouble(), now);
			case "gild" -> {
				int symbol = event.get("s").getAsInt();
				if (action.equals("weapon")) machine.gild(symbol, now);
				else after(() -> pop(name(symbol) + (name(symbol).endsWith("s") ? " are gold" : " is gold"), 320, 88, 1, Paint.GOLD, 1_800));
			}
			case "pay" -> {
				double paid = event.get("v").getAsDouble();
				after(() -> {
					pop("+" + Paint.money(paid), 250, 276, 1, Paint.GOLD, 1_100);
					if (event.get("from").getAsString().equals("shard")) pop(host().name + " Fragments paid extra", 320, 210, 1, 0xFFFFB0A0, 1_300);
					Noise.COIN.play();
				});
			}
			case "jackpot" -> {
				jackpot = event;
				after(this::ring);
			}
			case "fragments" -> {
				int found = event.get("v").getAsInt();
				after(() -> {
					pop("+" + found, 604, 22, 1, 0xFFFF7B6B, 1_000);
					Noise.REVEAL.play(1.2f);
				});
			}
			case "token" -> after(() -> {
				pop("+" + event.get("v").getAsInt() + (event.get("v").getAsInt() == 1 ? " Token" : " Tokens"), 483, tokenY() - 4, 1, Paint.GOLD, 1_600);
				Noise.TOKEN.play();
			});
			case "gift_ticket" -> after(() -> {
				toast("check", "Free ticket", "Your next scratch ticket is free.", Paint.GREEN);
				Noise.GOOD.play();
			});
			case "scales" -> after(() -> {
				toast("scale", event.get("v").getAsInt() + " Golden Scales", "They buy upgrades you keep forever.", Paint.GOLD);
				Noise.GOOD.play();
			});
			case "feat" -> {
				Catalog.Feat feat = catalog.feat(event.get("id").getAsString());
				if (feat != null) after(() -> {
					toast("check", feat.name, feat.text + " +" + feat.scales + (feat.scales == 1 ? " Golden Scale" : " Golden Scales"), Paint.GOLD);
					Noise.GOOD.play(1.1f);
				});
			}
			case "collection" -> {
				int symbol = event.get("s").getAsInt();
				after(() -> toast(reel(symbol), catalog.symbols.get(symbol).name + " collection", "It pays 8% more from now on.", Machine.TONE[symbol]));
			}
			case "record" -> {
				double best = event.get("v").getAsDouble();
				if (book().count("pulls") > 60) after(() -> toast("star", "Biggest win so far", Paint.money(best), Paint.GOLD));
			}
			case "bleed" -> after(() -> pop("-", 250, 276, 2, Paint.RED, 700));
			case "eaten" -> {
				Catalog.Talisman lost = catalog.talisman(event.get("id").getAsString());
				if (lost != null) after(() -> {
					toast(lost.id, lost.name + " is gone", "It was destroyed.", Paint.RED);
					Noise.BAD.play();
				});
			}
			case "gift" -> {
				Catalog.Talisman gift = catalog.talisman(event.get("id").getAsString());
				JsonArray got = state.worn(event.get("id").getAsString());
				if (gift != null && got != null) after(() -> {
					int level = got.get(3).getAsInt();
					toast(gift.id, level > 1 ? gift.name + " is level " + level : gift.name, gift.text(got.get(4).getAsDouble()), Paint.TIER[gift.tier]);
					Noise.GOOD.play();
				});
			}
			case "pet" -> after(() -> {
				Catalog.Pet pet = catalog.pet(state.pet);
				toast("pet_" + state.pet, (pet == null ? "Pet" : pet.name) + " is level " + event.get("level").getAsInt(), petText(pet, event.get("level").getAsInt()), Paint.GREEN);
			});
			case "bought" -> {
				Noise.BUY.play();
				for (int i = 0; i < state.worn.length; i++)
				{
					int level = state.worn[i].get(3).getAsInt();
					if (level < 2 || !state.worn[i].get(0).getAsString().equals(event.get("id").getAsString())) continue;
					int slot = i;
					after(() -> {
						fired(slot, "Level " + level, Paint.GOLD);
						dust.sparks(slotX(slot) + 18, 334, 14, 80, Paint.GOLD);
						Noise.MULT.play(1.1f + level * .15f);
					});
				}
			}
			case "invest" -> {
				int good = event.get("i").getAsInt();
				Noise.BUY.play(.9f + .05f * Math.min(12, state.level(good)));
				boolean doubled = good < WAX && state.level(good) % catalog.doubles == 0;
				dust.sparks(goodX(good) + (good < WAX ? 36 : 19), goodY(good) + 21, doubled ? 40 : 14, doubled ? 160 : 90, Paint.GOLD);
				if (good == HIRE)
				{
					Noise.GAVEL.play();
					Catalog.Picture signed = catalog.boon(state.boons.getLast());
					if (signed != null) toast(signed.icon, signed.name, signed.text, 0xFFFFD98A);
				}
				if (!doubled) return;
				Noise.MULT.play(1.3f);
				bumpAt[good] = now;
			}
			case "ticket" -> {
				Noise.PEN.play();
				later(110, () -> Noise.CARD.play());
			}
			case "cell" -> slips.opened(event.get("i").getAsInt());
			case "slip" -> slips.finish(event);
			case "event" -> {
				Catalog.Picture found = catalog.event(event.get("id").getAsString());
				if (found != null) later(500, () -> {
					toast(found.icon, found.name, found.text, 0xFFFFD98A);
					Noise.BELL.play();
				});
			}
			case "out" -> {
				double interest = event.get("interest").getAsDouble();
				after(() -> {
					Noise.PUFF.play();
					if (interest > 0) pop("+" + Paint.money(interest) + " interest", 394, 276, 1, Paint.GREEN, 1_800);
				});
			}
			case "late" -> {
				double due = event.get("due").getAsDouble();
				after(() -> toast("bank", "Not enough in the bank", "The debt grew to " + Paint.money(due) + ".", Paint.RED));
			}
			default -> rooms.take(event, state);
		}
	}

	void fired(int index, String text, int color)
	{
		if (index < 0 || index >= firedAt.length) return;
		firedAt[index] = now;
		if (!text.isEmpty()) pop(text, slotX(index) + 18, 322, 1, color, 650);
	}

	void won(double amount, int lines, boolean blank, boolean quick)
	{
		if (blank || lines > 0 && amount <= 0)
		{
			pop("Nothing", 320, 160, 1.67f, Paint.MUTED, 900);
			Noise.BAD.play();
			return;
		}
		double size = amount / Math.max(1, shown.due);
		if (quick)
		{
			Noise.LINE.play(Noise.note(Math.min(lines + 1, 14)));
			pop("+" + Paint.money(amount), 320, 160, 1.67f, Paint.GOLD, 420);
			dust.pay(320, 190, 177, 288);
			return;
		}
		if (size < BIG)
		{
			Noise.WIN.play();
			pop(Paint.money(amount), 320, 158, 2, Paint.GOLD, 700);
			reward(320, 190, 3 + (int) (size * 20));
			return;
		}
		reward(320, 180, 12);
		if (jackpot != null) { ring(); return; }
		if (shown.rung < catalog.jackpotsPerDebt && shown.jackpotAt.length > 0 && amount >= shown.jackpotAt[0] * .6 && amount < shown.jackpotAt[0])
		{
			nearAt = now;
			later(500, () -> { pop("Almost a Jackpot", 320, 196, 1.33f, 0xFFFFB08A, 1_300); Noise.BELL.play(1.4f); });
		}
		Noise.WIN.play(.9f);
		Noise.COIN.play();
		pop("", amount, 320, 150, 3, Paint.GOLD, 1_200);
		fanfare(4);
		dust.coins(320, 268, 24, 210);
		machine.shake(now, 3);
	}

	private static float[][] signBulbs()
	{
		float[][] out = new float[32][];
		for (int i = 0; i < 13; i++)
		{
			out[i] = new float[]{24 + i * 21, 28};
			out[16 + i] = new float[]{276 - i * 21, 102};
		}
		for (int i = 0; i < 3; i++)
		{
			out[13 + i] = new float[]{276, 46.5f + i * 18.5f};
			out[29 + i] = new float[]{24, 83.5f - i * 18.5f};
		}
		return out;
	}

	private void ring()
	{
		if (jackpot == null) return;
		if (over != Over.NONE) { later(60, this::ring); return; }
		jackSize = Math.clamp(jackpot.get("size").getAsInt(), 1, JACKPOTS.length);
		jackPoints = jackpot.get("points").getAsInt();
		jackWon = jackpot.get("v").getAsDouble();
		jackpot = null;
		jackAt = now;
		flash(0x77FFC23A, 420);
		Noise.BIG.play();
		fanfare(4 + jackSize * 2);
		for (int i = 0; i < jackSize; i++)
		{
			int strike = i;
			later(240 + i * 420L, () -> {
				if (!ringing()) return;
				Noise.BELL.play(.85f + .1f * strike);
				machine.shake(now, 5);
				dust.coins(320, 150, 36, 260);
				for (int k = 0; k < 2; k++) dust.sparks(k == 0 ? 148 : 492, 170, 14, 120, Paint.GOLD);
			});
		}
		for (int i = 0; i < jackSize; i++) later(jackLife() - 300 + i * 90L, () -> { dust.fly("icon/scale", 32, 320, 175, 446, 14, .45f); Noise.TOKEN.play(1.2f); });
		Catalog.Host host = host();
		if (host != null) say(host.big);
	}

	private long jackLife()
	{
		return 1_900 + jackSize * 420L;
	}

	boolean ringing()
	{
		return now - jackAt < jackLife();
	}

	private boolean hush()
	{
		if (!ringing()) return false;
		if (now - jackAt < 450) return true;
		jackAt = now - jackLife();
		return false;
	}

	private void bigSign()
	{
		if (!ringing()) return;
		long age = now - jackAt;
		float in = Paint.ease(age / 240f);
		float out = Paint.part(now, jackAt + jackLife() - 240, 240);
		float x = 170;
		float y = 78 - 210 * (1 - in) - 220 * out * out;
		Paint.layer();
		for (int side = 0; side < 2; side++)
		{
			long struck = age - 240 - Math.clamp((age - 240) / 420, 0, jackSize - 1) * 420L;
			float turn = struck < 0 ? 0 : (float) (Math.sin(struck / 75.0) * .42 * Math.exp(-struck / 420.0)) * (side == 0 ? 1 : -1);
			float hang = side == 0 ? x - 24 : x + 324;
			Paint.sprite("scene/bell", hang - (float) Math.sin(turn) * 26, y + 26 + (float) Math.cos(turn) * 26, 48, 56, 1, 1, turn, Paint.WHITE);
		}
		Paint.image("scene/jackpot", x, y, 300, 116);
		for (int i = 0; i < SIGN.length; i++) Paint.image((i + now / 80) % 4 < 2 ? "scene/bulb_on" : "scene/bulb_off", x + SIGN[i][0] - 4.5f, y + SIGN[i][1] - 4.5f, 9, 9);
		Paint.center(JACKPOTS[jackSize - 1], 320, y + 45, 1.33f, 0xFFFFE3A0);
		Paint.center("+" + Paint.money(jackWon * Paint.ease(Paint.part(now, jackAt + 200, 700))), 320, y + 58, 2, Paint.GOLD);
		Paint.center("+" + jackPoints + (jackPoints == 1 ? " Golden Scale" : " Golden Scales") + ", and every pull pays " + Paint.number(jackPoints * shown.toll * 100) + "% more tonight", 320, y + 80, .67f, Paint.CREAM);
	}

	private void lucky()
	{
		if (!shown.phase.equals("play") || shown.jackpotAt.length < 5) return;
		double[] at = shown.jackpotAt;
		String need = shown.rung >= catalog.jackpotsPerDebt ? "All won" : Paint.money(at[0]);
		boolean lit = shown.jackpots > 0;
		if (lit) Paint.nine("ui/plate", 24, 5, 165, BELL_Y + 27, 33, 15, Paint.WHITE);
		badge(BELL_Y, "bell", lit ? "+" + Paint.number(100 * shown.toll * shown.jackpots) + "%" : need, lit, "Jackpots", (lit ? "Every pull pays " + Paint.number(100 * shown.toll * shown.jackpots) + "% more tonight. " : "") + (shown.rung >= catalog.jackpotsPerDebt ? "You had all " + catalog.jackpotsPerDebt + " Jackpots of this debt. The next debt has new ones." : "One win of " + Paint.money(at[0]) + " or more is a Jackpot. You get a Golden Scale, and every pull pays " + Paint.number(100 * shown.toll) + "% more until the Night is over."), shown.rung >= catalog.jackpotsPerDebt ? "" : "Bigger wins count double, triple and so on, from " + Paint.money(at[1]) + ", " + Paint.money(at[2]) + ", " + Paint.money(at[3]) + " and " + Paint.money(at[4]) + ".");
		if (lit) Paint.fit(need, 181.5f, BELL_Y + 33, 29, .67f, Paint.MUTED, .5f, true);
		if (shown.rush > 0) badge(RUSH_Y, "coins", "x2: " + shown.rush, true, "Double pay", "Your next " + (shown.rush == 1 ? "pull pays" : shown.rush + " pulls pay") + " double.");
		if (shown.sure > 0) badge(SURE_Y, "reel", shown.sure > 1 ? "Sure x" + shown.sure : "Sure", true, "Sure hit", "All five reels line up on your next pull.");
	}

	private void badge(float y, String icon, String text, boolean on, String title, String... tip)
	{
		Paint.nine("ui/plate", 24, 5, 165, y, 33, 33, Paint.WHITE);
		float swing = y == BELL_Y && now - nearAt < 1_600 ? (float) (Math.sin((now - nearAt) / 60.0) * 2 * (1 - (now - nearAt) / 1_600.0)) : 0;
		Paint.icon(icon, 172 + swing, y + 3, 19, on || swing != 0 ? Paint.WHITE : 0xFFA89C90);
		Paint.fit(text, 181.5f, y + 23, 29, .67f, on ? Paint.GOLD : Paint.MUTED, .5f, true);
		if (over(165, y, 33, 33)) tooltip(title, Paint.GOLD, tip);
	}

	void fanfare(int notes)
	{
		Noise.WIN.play();
		for (int i = 0; i < notes; i++) { int note = i; later(80 + i * 75L, () -> Noise.LINE.play(Noise.note(Math.min(note + 3, 14)))); }
	}

	void reward(float x, float y, int coins)
	{
		for (int i = 0; i < coins; i++) later(i * 32L, () -> dust.pay(x, y, 177, 288));
	}

	String prompt()
	{
		if (!shown.phase.equals("play")) return "The candle is out";
		if (aim >= 0) return aimText();
		if (shown.sure > 0 && !machine.busy()) return "The next pull is a sure hit";
		if (shown.rush > 0 && (rushing() || !machine.busy())) return "Double pay, " + shown.rush + " left";
		return canPull() && !machine.busy() && !rushing() ? "Click or hold Space to pull" : "";
	}

	private String aimText()
	{
		Catalog.Weapon weapon = catalog.weapon(shown.weapons.get(aim));
		if (weapon == null) return "";
		int left = 3 - Integer.bitCount(shotReels);
		return switch (weapon.aim)
		{
			case "swap" -> swapA < 0 ? "Click a glowing symbol" : "Now click where it goes";
			case "reels" -> "Click " + left + (left == 3 ? " reels to spin again" : left == 1 ? " more reel" : " more reels");
			default -> "Click the symbol to turn gold";
		};
	}

	private boolean atTable()
	{
		return shown.phase.equals("play") || shown.phase.equals("out") || shown.phase.equals("fell");
	}

	boolean canPull()
	{
		return shown.phase.equals("play") && shown.slip == null && shown.table == null && !covered() && shown.notch < catalog.notches;
	}

	private void hurry()
	{
		if (machine.busy()) machine.hurry();
		if (next != null && !rooms.busy() && !slips.busy() && !tables.busy()) settle();
	}

	private boolean ready(Runnable run, boolean pull)
	{
		if (sending() || pull && now < readyAt)
		{
			queued = run;
			queuedPull = pull;
			return false;
		}
		hurry();
		return true;
	}

	private void crank()
	{
		cranking = true;
		crankAt = now;
		pull();
	}

	private void pay()
	{
		if (ready(this::pay, false) && shown.canPay) send("pay");
	}

	void pull()
	{
		aim = -1;
		if (hush() || tables.active()) return;
		if (slips.active()) { slips.toss(); return; }
		boolean owes = !shown.canPay;
		if (!ready(this::pull, true) || !canPull() || owes && shown.canPay && !cranking) return;
		machine.spin(now);
		cut = Math.min(cut, burnt(shown.notch));
		readyAt = now + catalog.notchMs;
		send("pull");
	}

	void ticket(String id)
	{
		aim = -1;
		if (tables.active()) return;
		if (slips.active() && !slips.toss())
		{
			if (slips.finished()) later(60, () -> ticket(id));
			return;
		}
		if (!ready(() -> ticket(id), false) || !shown.phase.equals("play") || shown.slip != null) return;
		send("ticket", "id", id);
	}

	void weapon(int slot)
	{
		if (aim == slot) { again(slot); return; }
		if (slot >= shown.holsters || !shown.phase.equals("play") || covered()) return;
		Catalog.Weapon weapon = catalog.weapon(shown.weapons.get(slot));
		if (weapon == null) return;
		cranking = false;
		if (!ready(() -> weapon(slot), false) || !shown.phase.equals("play")) return;
		int cost = shown.cost.getOrDefault(weapon.id, 0);
		String no = shown.mana < cost ? "You need " + (int) Math.ceil(cost - shown.mana) + " more mana"
				: shown.pulls == 0 ? "Pull the lever first"
				: weapon.id.equals("bonemerang") && shown.lastWin <= 0 ? "Your last pull didn't win anything"
				: weapon.aim.equals("swap") && shown.swapped ? "You already swapped. Pull again"
				: weapon.aim.equals("swap") && !swaps() ? "No swap lines anything up. Pull again" : null;
		if (no != null)
		{
			pop(no, 320, 268, 1, 0xFF8CC8FF, 1_600);
			Noise.NO.play();
			return;
		}
		if (weapon.aim.equals("none")) { send("weapon", "slot", slot); return; }
		aim = slot;
		swapA = swapB = -1;
		shotReels = 0;
		Noise.CLICK.play(1.4f);
	}

	private static int[][] triples()
	{
		int[][] out = new int[20][];
		int at = 0;
		for (int row = 0; row < 15; row += 5) for (int col = 0; col < 3; col++) out[at++] = new int[]{row + col, row + col + 1, row + col + 2};
		for (int col = 0; col < 5; col++) out[at++] = new int[]{col, col + 5, col + 10};
		for (int col = 0; col < 3; col++)
		{
			out[at++] = new int[]{col, col + 6, col + 12};
			out[at++] = new int[]{col + 10, col + 6, col + 2};
		}
		return out;
	}

	private int face(int symbol)
	{
		return symbol == shown.alias ? shown.aliasTo : symbol;
	}

	private void again(int slot)
	{
		Catalog.Weapon weapon = catalog.weapon(shown.weapons.get(slot));
		Plan plan = weapon != null && weapon.aim.equals("swap") ? plan(-1) : null;
		aim = -1;
		if (plan == null) return;
		swapA = plan.a;
		swapB = plan.b;
		send("weapon", "slot", slot, "from", swapA, "to", swapB);
	}

	private List<int[]> made(int a, int b)
	{
		List<int[]> out = new ArrayList<>();
		if (Math.abs(a % 5 - b % 5) + Math.abs(a / 5 - b / 5) != 1 || face(shown.grid[a]) == face(shown.grid[b])) return out;
		int[] grid = swapped(a, b);
		for (int[] cells : TRIPLES)
		{
			int lead = face(grid[cells[0]]);
			boolean moved = false;
			boolean same = lead != 8;
			for (int cell : cells)
			{
				moved |= cell == a || cell == b;
				same &= face(grid[cell]) == lead;
			}
			if (moved && same) out.add(cells);
		}
		return out;
	}

	private int[] swapped(int a, int b)
	{
		int[] grid = shown.grid.clone();
		grid[a] = shown.grid[b];
		grid[b] = shown.grid[a];
		return grid;
	}

	private boolean swaps(int a, int b)
	{
		return !made(a, b).isEmpty();
	}

	private Plan plan(int only)
	{
		Plan best = null;
		for (int a = 0; a < 15; a++) for (int b : new int[]{a + 1, a + 5})
		{
			if (b > 14 || only >= 0 && a != only && b != only) continue;
			double worth = 0;
			for (int[] cells : made(a, b)) worth += shown.worth[face(swapped(a, b)[cells[0]])];
			if (worth > 0 && (best == null || worth > best.worth)) best = new Plan(a, b, worth);
		}
		return best;
	}

	private List<Integer> partners(int cell)
	{
		List<Integer> out = new ArrayList<>();
		for (int other = 0; other < 15; other++) if (swaps(cell, other)) out.add(other);
		return out;
	}

	private boolean swaps()
	{
		for (int cell = 0; cell < 15; cell++) if (!partners(cell).isEmpty()) return true;
		return false;
	}

	private void aimed(int cell)
	{
		int slot = aim;
		Catalog.Weapon weapon = catalog.weapon(shown.weapons.get(slot));
		if (weapon == null || cell < 0) return;
		if (weapon.aim.equals("swap"))
		{
			List<Integer> partners = partners(cell);
			if (swapA >= 0 && partners.contains(swapA)) swapB = cell;
			else if (partners.isEmpty()) { Noise.NO.play(); return; }
			else
			{
				swapA = swapA == cell ? -1 : cell;
				if (swapA < 0 || partners.size() > 1) { Noise.CLICK.play(1.5f); return; }
				swapB = partners.getFirst();
			}
			aim = -1;
			send("weapon", "slot", slot, "from", swapA, "to", swapB);
			return;
		}
		if (weapon.aim.equals("reels"))
		{
			shotReels ^= 1 << cell % 5;
			Noise.CLICK.play(1.5f);
			if (Integer.bitCount(shotReels) < 3) return;
			aim = -1;
			send("weapon", "slot", slot, "reels", shotReels);
			return;
		}
		int symbol = shown.grid[cell];
		if (symbol >= 8) { Noise.NO.play(); return; }
		aim = -1;
		send("weapon", "slot", slot, "symbol", symbol);
	}

	boolean tip(String id)
	{
		if (book().tips.contains(id) || !tipped.add(id)) return false;
		JsonObject message = HoardLink.message("tip", "id", id);
		message.addProperty("n", 0);
		HoardLink.sender.accept(message);
		return true;
	}

	boolean unseen(String id)
	{
		return !book().tips.contains(id) && !tipped.contains(id);
	}

	private void settle()
	{
		Snap old = shown;
		shown = next;
		next = null;
		if (shown.due == old.due && shown.purse + shown.bank > old.purse + old.bank)
		{
			gainFrom = (old.purse + old.bank) / Math.max(1, old.due);
			gainAt = now;
		}
		if (picked >= shown.worn.length) picked = -1;
		if (shown.canPay && !old.canPay && shown.phase.equals("play"))
		{
			cranking = false;
			Noise.TOKEN.play(1.2f);
		}
		if (!old.phase.equals(shown.phase))
		{
			aim = -1;
			picked = swapping = -1;
			cranking = false;
			if (over == Over.SHOP || over == Over.COINS) over = Over.NONE;
			if (shown.phase.equals("play") && !old.phase.equals("play")) machine.show(shown);
			rooms.enter(shown);
			shopAt = now;
		}
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial)
	{
		g.fill(0, 0, width, height, 0xFF060405);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partial)
	{
		if (catalog == null || HoardLink.state == null || shown == null || HoardLink.away) return;
		try { paint(g); }
		catch (RuntimeException failed) { HoardLink.broke(failed); }
	}

	private void paint(GuiGraphicsExtractor g)
	{
		now = clock.getAsLong();
		float dt = Math.min(.05f, (now - last) / 1000f);
		last = now;
		Paint.begin(g, font, width, height);
		var window = minecraft.getWindow();
		mx = ((float) minecraft.mouseHandler.getScaledXPos(window) - Paint.left) / Paint.unit;
		my = ((float) minecraft.mouseHandler.getScaledYPos(window) - Paint.top) / Paint.unit;
		hits.clear();
		tipTitle = null;
		advance(dt);
		live = over == Over.NONE && !covered();
		if (atTable() && !rooms.covers()) table(dt);
		else rooms.draw(shown);
		if (covered())
		{
			hits.clear();
			live = over == Over.NONE;
			if (slips.active()) slips.draw(dt);
			else tables.draw();
		}
		rooms.cut();
		if (over == Over.NONE && ringing()) Paint.rect(-200, -100, 1040, 560, Paint.alpha(0xFF050304, .6f * Math.min(Paint.ease((now - jackAt) / 240f), 1 - Paint.part(now, jackAt + jackLife() - 240, 240))));
		if (over != Over.NONE)
		{
			hits.clear();
			live = true;
			Paint.layer();
			Paint.rect(-200, -100, 1040, 560, 0xB3050304);
			switch (over)
			{
				case SHOP -> shop(56, true);
				case COINS -> coins();
				case BOOK -> ledger.draw();
				case DOORS -> doors();
				default -> pause();
			}
		}
		Paint.layer();
		if (over != Over.BOOK) dust.draw(dt);
		if (over == Over.NONE) bigSign();
		if (over == Over.NONE) drawPops();
		if (atTable() && !covered() && !rooms.busy() && over == Over.NONE) coach.table(shown);
		drawToasts();
		drawChat();
		float flash = 1 - Paint.part(now, flashAt, flashLife);
		if (flash > 0) Paint.rect(-200, -100, 1040, 560, Paint.alpha(flashColor, (flashColor >>> 24) / 255f * flash * flash));
		drawTip();
		if (slips.active() && over == Over.NONE && !rooms.busy()) slips.cursor();
		Paint.end();
	}

	private void advance(float dt)
	{
		for (int i = 0; i < laters.size(); i++)
		{
			if (laters.get(i).at > now) continue;
			Later due = laters.remove(i--);
			due.run.run();
		}
		machine.tick(now);
		rooms.tick();
		if (next != null && settled()) settle();
		if (over == Over.NONE && HoardLink.book != null && next == null && !rooms.busy() && unseen("guide")) ledger.read(Ledger.HOW);
		if (queued != null && !sending() && (!queuedPull || now >= readyAt))
		{
			Runnable run = queued;
			queued = null;
			run.run();
		}
		else if ((cranking || minion()) && over == Over.NONE && aim < 0 && !ringing() && !sending() && now >= readyAt && !rooms.busy() && !(machine.big && machine.busy()) && (next == null || next.phase.equals("play")) && canPull()) pull();
		double wantPurse = machine.busy() && !rushing() ? purse : shown.purse;
		purse = Math.abs(wantPurse - purse) < Math.max(1, wantPurse * .002) ? wantPurse : purse + (wantPurse - purse) * Math.min(1, dt * 11);
		bank = Math.abs(shown.bank - bank) < Math.max(1, shown.bank * .002) ? shown.bank : bank + (shown.bank - bank) * Math.min(1, dt * 11);
		manaBar += (mana() - manaBar) * Math.min(1, dt * 9);
		int notch = next != null && next.phase.equals(shown.phase) ? next.notch : next != null && next.phase.equals("out") ? catalog.notches : shown.notch;
		cut += (burnt(notch) - cut) * Math.min(1, dt * 6);
	}

	boolean over(float x, float y, float w, float h)
	{
		return live && mx >= x && mx < x + w && my >= y && my < y + h;
	}

	void hit(float x, float y, float w, float h, Runnable click)
	{
		if (live) hits.add(new Hit(x, y, w, h, click));
	}

	boolean button(String text, float x, float y, int w, boolean on, Runnable click)
	{
		return button(text, null, x, y, w, 20, on, click);
	}

	boolean button(String text, String icon, float x, float y, int w, int h, boolean on, Runnable click)
	{
		boolean hover = over(x, y, w, h);
		boolean down = hover && on && held;
		Paint.nine(!on ? "ui/button_off" : down ? "ui/button_down" : hover ? "ui/button_hover" : "ui/button", 48, 20, 6, x, y, w, h, Paint.WHITE);
		float middle = x + w / 2f + (icon == null ? 0 : 7);
		float line = y + h / 2f - 5 + (down ? 1 : 0);
		if (icon != null) Paint.icon(icon, middle - Paint.width(text, 1) / 2 - 15, line - 2.5f, 13, on ? Paint.WHITE : 0xFF8A8078);
		if (hover && on) Paint.text(text, middle, line, 1, 0xFF3A1F08, .5f, false);
		else Paint.center(text, middle, line, 1, on ? 0xFFFFF0D2 : 0xFF8A8078);
		if (on) hit(x, y, w, h, click);
		return hover;
	}

	void tooltip(String title, int color, String... text)
	{
		tipTitle = title;
		tipColor = color;
		tipText = text;
	}

	private void drawTip()
	{
		if (tipTitle == null || ringing()) return;
		Paint.layer();
		float wide = Paint.width(tipTitle, 1);
		int rows = 0;
		for (String text : tipText)
		{
			if (text == null || text.isEmpty()) continue;
			rows += Paint.rows(text, 150, .67f);
			wide = Math.max(wide, Math.min(150, Paint.width(text, .67f)));
		}
		int w = Math.round(wide) + 18;
		int h = 24 + Math.round(rows * 10 * Paint.crisp(.67f)) + (rows > 0 ? 2 : 0);
		float x = Math.clamp(mx + 10, 2, 638 - w);
		float y = my - h - 4 < 2 ? Math.min(my + 16, 358 - h) : my - h - 4;
		if (mx > x && mx < x + w && my > y && my < y + h) y = Math.min(358 - h, my + 12);
		Paint.nine("ui/panel", 48, 8, x, y, w, h, Paint.WHITE);
		Paint.text(tipTitle, x + 9, y + 8, 1, tipColor);
		float line = y + 20;
		for (String text : tipText) if (text != null && !text.isEmpty()) line = Paint.wrap(text, x + 9, line, 152, .67f, Paint.CREAM, 0, true);
	}

	private void drawPops()
	{
		for (int i = pops.size() - 1; i >= 0; i--)
		{
			Pop pop = pops.get(i);
			float t = Paint.part(now, pop.at, pop.life);
			if (t >= 1) { pops.remove(i); continue; }
			float grow = pop.scale * (t < .12f ? .6f + .4f * Paint.back(t / .12f) : 1);
			float y = pop.y - 14 * Paint.ease(t) - 4.5f * grow, seen = Math.min(1, (1 - t) * 3);
			if (pop.text.indexOf(' ') > 0)
			{
				float wide = Paint.width(pop.text, grow) + 10;
				Paint.rect(pop.x - wide / 2, y - 3, wide, 9 * grow + 5, Paint.alpha(0x120C0A, .85f * seen));
			}
			Paint.center(pop.count > 0 ? Paint.money(pop.count * Paint.ease(t * 2.6f)) : pop.text, pop.x, y, grow, Paint.alpha(pop.color, seen));
		}
	}

	private void drawToasts()
	{
		if (toasts.isEmpty() || over != Over.NONE) return;
		if (ringing()) { toastAt = 0; return; }
		if (toastAt == 0 && (rooms.busy() || now - bubbleAt < 3_800 && !bubble.isEmpty())) return;
		if (toastAt == 0) toastAt = now;
		Toast toast = toasts.getFirst();
		long life = toasts.size() > 3 ? 1_500 : 2_800;
		long age = now - toastAt;
		float in = Paint.ease(age / 200f) * Paint.ease((life - age) / 200f);
		boolean table = atTable() && shown.slip == null && !tables.active();
		int w = Math.clamp(38 + Math.round(Math.max(Paint.width(toast.title, 1), Paint.width(toast.text, .67f))), 130, 300);
		float x = table ? 320 - w / 2f : 4;
		float y = (table ? owing() ? 70 : 34 : 4) - 70 * (1 - in);
		Paint.nine("ui/panel", 48, 8, x, y, w, 30, Paint.WHITE);
		Paint.icon(icon(toast.icon), x + 7, y + 6, 18);
		Paint.fit(toast.title, x + 30, y + 6, w - 37, 1, toast.color, 0, true);
		Paint.fit(toast.text, x + 30, y + 17, w - 37, .67f, Paint.CREAM, 0, true);
		if (age < life) return;
		toasts.removeFirst();
		toastAt = 0;
	}

	private void drawChat()
	{
		synchronized (CHAT)
		{
			float y = 296;
			var lines = CHAT.descendingIterator();
			while (lines.hasNext())
			{
				Heard line = lines.next();
				float left = 1 - Paint.part(now, line.at + 5_000, 1_000);
				if (left <= 0) continue;
				y -= 8;
				String text = font.plainSubstrByWidth(line.text, 230);
				Paint.rect(2, y - 1, Paint.width(text, .67f) + 4, 8, Paint.alpha(0xFF000000, .5f * left));
				Paint.text(text, 4, y, .67f, Paint.alpha(0xFFE6E0D4, left));
			}
		}
	}

	void backdrop(int stage, float dim)
	{
		Paint.image("scene/vault_" + stage, -100, 0, 840, 360);
		if (dim > 0) Paint.rect(-100, 0, 840, 360, Paint.alpha(0xFF050304, dim));
	}

	void drawHost(Catalog.Host host, float x, float y, boolean talk)
	{
		if (host == null) return;
		boolean open = talk && now / 130 % 2 == 0;
		float breath = (float) Math.sin(now / 900.0) * 1.5f;
		String path = "scene/host_" + host.id + (open ? "_1" : "_0");
		Paint.image(path, x, y + breath, 168, 132);
	}

	private void table(float dt)
	{
		boolean play = shown.phase.equals("play");
		boolean fell = shown.phase.equals("fell");
		backdrop(shown.stage, play ? shown.stage == 10 ? .4f : .12f : .5f);
		boolean talking = now - bubbleAt < 2_600;
		drawHost(host(), 20, 14, talking);
		if (over(46, 60, 110, 84) && host() != null)
		{
			Catalog.Host second = shown.hosts.size() > 1 ? catalog.host(shown.hosts.get(1)) : null;
			tooltip(host().name, Paint.GOLD, "His rule tonight: " + host().text, second == null ? "" : second.name + ": " + second.text);
		}
		machine.drawSides(now);
		machine.draw(now);
		if (play && aim < 0 && !covered())
		{
			hit(Machine.WX, Machine.WY, 208, 124, this::crank);
			hit(454, 70, 58, 134, this::crank);
			if (over(454, 70, 58, 134) && !cranking) tooltip("The lever", Paint.CREAM, "Click to pull once. Hold it down, or hold Space, to keep pulling.");
			else if (!machine.busy() && !cranking) symbol(live ? machine.cellAt(mx, my) : -1);
		}
		if (aim >= 0) drawAim();
		lucky();
		candle();
		if (play) rack();
		else if (!covered() && !rooms.busy()) between(fell);
		sign();
		if (owing()) offer();
		corner();
		money();
		holsters();
		if (!covered()) now();
		buttons();
		worn();
		bubbleAt(172, 38);
		slips.drawGhost();
		if (aim >= 0) Paint.icon(shown.weapons.get(aim), mx + 5, my + 5, 18);
		if (over == Over.NONE && !shown.phase.equals("play")) dust.embers(-60, 340, 760, 5, 0x66FFB060);
	}

	private void symbol(int cell)
	{
		if (cell < 0 || shown.dark == cell % 5) return;
		int symbol = shown.grid[cell];
		if (symbol == 8) { tooltip("Nihil", Machine.TONE[8], "Pays nothing. " + (shown.stage >= 8 ? "Three in any row take half your purse." : "Three across the middle row take half your purse.")); return; }
		boolean shard = catalog.symbols.get(symbol).id.equals("dragon_fragment");
		Catalog.Host second = shard && shown.hosts.size() > 1 ? catalog.host(shown.hosts.get(1)) : null;
		tooltip(name(symbol), Machine.TONE[symbol], "Three in a row pay " + Paint.money(shown.worth[symbol] * catalog.base) + " coins, before your bonuses.", symbol < WAX && shown.level(symbol) > 0 ? "You leveled it up to " + shown.level(symbol) + ", so it pays x" + Paint.number(upgraded(shown.level(symbol))) + " tonight." : "", shard && host() != null ? host().shard : "", second == null ? "" : second.shard, (shown.gold >> symbol & 1) == 1 ? "It's gold right now, so it pays more." : "");
	}

	private void now()
	{
		String text = todo();
		int rows = Paint.rows(text, 146, .67f);
		Paint.nine("ui/plate", 24, 5, 480, 280, 158, 32, Paint.WHITE);
		Paint.wrap(text, 559, rows > 2 ? 285 : rows > 1 ? 289 : 293, 146, .67f, 0xFFFFE3A0, .5f, true);
	}

	private String todo()
	{
		double have = shown.purse + shown.bank;
		int left = 2 - shown.candle;
		if (swapping >= 0) return "Click the Talisman you want to get rid of. Right click to cancel.";
		if (shown.phase.equals("fell")) return shown.canPay ? "You have enough. Pay the debt." : "Same debt again, a bit smaller. Light the first candle.";
		if (!shown.phase.equals("play")) return shown.canPay ? "You have enough. Pay the debt." : left > 0 ? "Bank your coins, buy Talismans, then light the next candle." : "You're short this time.";
		if (aim >= 0) return aimText() + (catalog.weapon(shown.weapons.get(aim)).aim.equals("swap") ? ", or press " + "QR".charAt(aim) + " again for the best swap." : ".") + " Right click to cancel.";
		if (shown.canPay) return spare() >= dearest() ? "You can pay the debt (P), and you have " + Paint.money(spare()) + " to spend in the Coin Shop (C)." : "You have enough. Press P to pay, or keep going for more.";
		if (left == 0 && pullsLeft() <= 5 && shown.coins.length > WAX && shown.purse >= shown.coins[WAX][0]) return "Almost out. The Coin Shop (C) sells " + catalog.waxPulls + " more pulls.";
		if (left == 0 && pullsLeft() <= 8 && Coach.cheapest(shown) <= shown.purse) return "Last pulls. Tickets don't burn the candle, so scratch some first.";
		for (int i = 0; i < shown.holsters; i++)
		{
			Catalog.Weapon weapon = catalog.weapon(shown.weapons.get(i));
			if (weapon != null && charged(i) && !weapon.id.equals("bonemerang")) return weapon.name + " is ready. Press " + "QR".charAt(i) + ".";
		}
		if (bargain()) return "You can afford a Talisman. Press E for the shop.";
		if (shown.tokens > 0 && shown.purse >= shown.doorPrice) return "You have a Token. Click Play for a game at a side table.";
		return "Make " + Paint.money(shown.due - have) + " more coins before " + (left == 0 ? "this candle goes out." : "the last candle goes out.");
	}

	private double mana()
	{
		return next == null ? shown.mana : next.mana;
	}

	boolean charged(int slot)
	{
		Catalog.Weapon weapon = catalog.weapon(shown.weapons.get(slot));
		return slot < shown.holsters && weapon != null && shown.phase.equals("play") && shown.pulls > 0 && mana() >= shown.cost.getOrDefault(weapon.id, 0) && !(shown.swapped && weapon.aim.equals("swap"));
	}

	boolean bargain()
	{
		if (!shown.shopOpen()) return false;
		boolean room = shown.worn.length < shown.slots;
		for (JsonArray offer : shown.shop) if (offer.get(1).getAsInt() <= shown.fragments && (room || offer.get(2).getAsInt() > 1)) return true;
		return false;
	}

	void glow(float x, float y, float w, float h)
	{
		float beat = .5f + .5f * (float) Math.sin(now / 200.0);
		Paint.outline(x - 1 - beat, y - 1 - beat, w + 2 + beat * 2, h + 2 + beat * 2, 1.7f, Paint.alpha(Paint.GOLD, .55f + .45f * beat));
	}

	private void drawAim()
	{
		Catalog.Weapon weapon = catalog.weapon(shown.weapons.get(aim));
		if (weapon == null) { aim = -1; return; }
		int cell = live ? machine.cellAt(mx, my) : -1;
		float beat = .55f + .45f * (float) Math.sin(now / 170.0);
		for (int i = 0; i < 15; i++)
		{
			boolean picked = weapon.aim.equals("reels") ? (shotReels >> i % 5 & 1) == 1 : i == swapA;
			boolean open = switch (weapon.aim)
			{
				case "reels" -> true;
				case "swap" -> swapA < 0 ? !partners(i).isEmpty() : swaps(swapA, i);
				default -> shown.grid[i] < 8;
			};
			boolean here = cell >= 0 && (weapon.aim.equals("reels") ? i % 5 == cell % 5 : weapon.aim.equals("symbol") ? shown.grid[i] == shown.grid[cell] : i == cell);
			float x = Machine.cx(i) - 20;
			float y = Machine.cy(i) - 20;
			if (picked) Paint.outline(x, y, 40, 40, 2.4f, Paint.GOLD);
			else if (!open) Paint.rect(x, y, 40, 40, 0x99000000);
			else if (here) Paint.outline(x, y, 40, 40, 2.4f, 0xFFFFF0D2);
			else Paint.outline(x, y, 40, 40, 1.7f, Paint.alpha(0xFF6FE08A, beat));
		}
		if (weapon.aim.equals("swap")) drawPlan(plan(swapA >= 0 ? cell >= 0 && swaps(swapA, cell) ? cell : swapA : cell >= 0 && !partners(cell).isEmpty() ? cell : -1));
		hit(Machine.WX, Machine.WY, 208, 124, () -> aimed(machine.cellAt(mx, my)));
	}

	private void drawPlan(Plan plan)
	{
		if (plan == null) return;
		int[] grid = swapped(plan.a, plan.b);
		for (int[] cells : made(plan.a, plan.b))
			Paint.line(Machine.cx(cells[0]), Machine.cy(cells[0]), Machine.cx(cells[2]), Machine.cy(cells[2]), 2, Paint.alpha(Machine.TONE[face(grid[cells[0]])], .8f));
		float ax = Machine.cx(plan.a), ay = Machine.cy(plan.a), bx = Machine.cx(plan.b), by = Machine.cy(plan.b);
		float slide = .5f - .5f * (float) Math.cos(now / 260.0);
		Paint.sprite("icon/" + reel(shown.grid[plan.a]), ax + (bx - ax) * slide, ay + (by - ay) * slide, 38, 38, 1, 1, 0, 0xCCFFFFFF);
		Paint.sprite("icon/" + reel(shown.grid[plan.b]), bx + (ax - bx) * slide, by + (ay - by) * slide, 38, 38, 1, 1, 0, 0xCCFFFFFF);
		Paint.outline(Math.min(ax, bx) - 21, Math.min(ay, by) - 21, Math.abs(ax - bx) + 42, Math.abs(ay - by) + 42, 2, Paint.GOLD);
	}

	private void candle()
	{
		float x = 14;
		float bottom = 284;
		int gone = Math.round(Math.clamp(cut, 0, 118));
		boolean lit = shown.phase.equals("play") && shown.notch < catalog.notches;
		if (lit)
		{
			float glow = 1 + .06f * (float) Math.sin(now / 90.0);
			Paint.sprite("ui/glow", x + 13, bottom - 132 + gone, 64, 64, 1.9f * glow, 1.9f * glow, 0, 0x66FFB050);
		}
		Paint.image("scene/candle_holder", x - 11, bottom - 14, 48, 20);
		Paint.part("scene/candle_body", x, bottom - 136 + gone, 26, 130 - gone, 0, gone, 26, 130, Paint.WHITE);
		Paint.part("scene/candle_body", x, bottom - 136 + gone, 26, 5, 0, 0, 26, 130, Paint.WHITE);
		if (lit) Paint.image("scene/flame_" + now / 90 % 6, x + 5, bottom - 158 + gone, 16, 26);
		else if (shown.phase.equals("out")) Paint.image("scene/smoke_" + now / 140 % 5, x + 5, bottom - 162 + gone, 16, 30, 0xAAFFFFFF);
		if (over(x - 6, 130, 38, 158)) tooltip("Candle " + (shown.candle + 1) + " of 3", 0xFFFFD98A, lit ? pullsLeft() + " pulls left. Only pulling burns it." : "It's out.", "It pays you " + catalog.candlePays + " Fragments when it goes out.", shown.candle == 2 ? "The debt is due when this one goes out." : "The debt is due after the third one, or whenever you have enough.");
		Paint.center(lit ? pullsLeft() + " pulls left" : "Out", 33, 292, .67f, lit && pullsLeft() <= 8 ? 0xFFFF9080 : Paint.CREAM);
		float heat = (float) (shown.heatCap <= 0 ? 0 : shown.heat / shown.heatCap);
		Paint.image("ui/gauge", 0, 152, 14, 92);
		int full = Math.round(84 * Math.clamp(heat, 0, 1));
		if (full > 0) Paint.part("ui/gauge_fill", 3, 156 + 84 - full, 8, full, 0, 84 - full, 8, 84, Paint.WHITE);
		Paint.icon("heat", 0, 243, 14, shown.heat > 0 ? Paint.WHITE : 0xFF6A6058);
		if (over(0, 150, 14, 108)) tooltip("Heat " + Paint.number(shown.heat) + " of " + Paint.number(shown.heatCap), 0xFFFF9A4A, "Everything pays x" + Paint.number(1 + shown.heat * shown.heatPay) + " right now.", "Every winning line makes it hotter. A losing pull takes " + Paint.number(shown.heatDrop) + " off.", "After " + catalog.cold + " losing pulls in a row, the next one always wins." + (shown.losses > 1 ? " You're at " + shown.losses + "." : ""));
		if (shown.heat > 0) Paint.fit("x" + Paint.number(1 + shown.heat * shown.heatPay), 11, 258, 20, .67f, 0xFFFFB060, .5f, true);
	}

	private int pullsLeft()
	{
		return catalog.notches - (next != null && next.phase.equals("play") && next.candle == shown.candle ? next.notch : shown.notch);
	}

	private void sign()
	{
		int left = shown.phase.equals("fell") ? 3 : shown.phase.equals("play") ? 3 - shown.candle : 2 - shown.candle;
		Paint.image("ui/sign", 220, 0, 200, 34);
		Paint.center("You owe " + Paint.money(shown.due), 320, 9, 1.33f, 0xFFFFE3A0);
		Paint.center(left <= 0 ? "Pay up" : shown.phase.equals("play") && left == 1 ? "Due when this candle goes out" : left == 1 ? "1 candle left" : left + " candles left", 320, 21, .67f, left <= 1 ? 0xFFFFB08A : Paint.CREAM);
		if (!over(220, 4, 200, 30)) return;
		String late = shown.expected > 0 ? "Keep " + Paint.money(shown.expected) + " in the bank when this candle goes out, or the debt grows 6%." : "";
		tooltip("Debt " + (shown.debt + 1) + " of 6", 0xFFFFE3A0, "As soon as your purse and bank hold this much, you can pay. If you're still short when the third candle goes out you fall, and try the same debt again.", late, shown.fell > 0 ? "You have fallen " + shown.fell + (shown.fell == 1 ? " time on this one." : " times on this one.") : "");
	}

	private boolean owing()
	{
		return shown.canPay && over == Over.NONE && shown.phase.equals("play") && !covered() && !rooms.busy();
	}

	private void offer()
	{
		String text = "Pay now for " + shown.bonus + " Fragments";
		int w = Math.round(Paint.width(text, 1)) + 44;
		if (button(text, "coins", 320 - w / 2f, 36, w, 22, true, this::pay)) tooltip("Pay the debt", Paint.GOLD, "You always get " + catalog.debtPays + " Fragments, and 1 more for every " + catalog.sparePulls + " pulls you have left.", "What's left over stays in your purse for the next debt.");
		glow(320 - w / 2f, 36, w, 22);
	}

	private void corner()
	{
		Paint.nine("ui/plate", 24, 5, 2, 2, 204, 40, Paint.WHITE);
		Catalog.Stage stage = catalog.stage(shown.stage);
		Paint.fit("Prestige " + shown.prestige + ", " + stage.name, 8, 6, 192, 1, Paint.CREAM, 0, true);
		String night = shown.awarded ? "Overtime " + (shown.overtime + 1) : "Night " + (shown.nightsTotal + 1);
		Paint.text(night + ", debt " + (shown.debt + 1) + " of 6, candle " + (shown.candle + 1) + " of 3", 8, 19, .67f, Paint.MUTED);
		for (int i = 0; i < 8; i++) Paint.icon("summoning_eye", 8 + i * 10, 29, 9, i < shown.eyes ? Paint.WHITE : 0x50FFFFFF);
		Paint.text(shown.awarded ? "You have The Sunk Cost" : "Next Eye: " + Math.min(shown.nights, shown.nightsNeeded) + " of " + shown.nightsNeeded + " Nights", 92, 31, .67f, 0xFF8FE8C8);
		if (over(2, 2, 204, 40)) tooltip("Prestige " + shown.prestige + ": " + stage.name, Paint.GOLD, stage.rule, shown.nightsNeeded + " Nights put an Eye in the altar. A Night without a fall counts as two. Eight Eyes open the next Prestige.", "The guide lists what each Prestige unlocks.");
		for (int i = 0; i < shown.boons.size(); i++)
		{
			Catalog.Picture boon = catalog.boon(shown.boons.get(i));
			if (boon == null) continue;
			float x = 4 + i % 14 * 14;
			float y = 45 + i / 14 * 14;
			Paint.icon(icon(boon.icon), x, y, 12);
			if (over(x, y, 13, 13)) tooltip(boon.name, 0xFFFFD98A, boon.text, "Your contract. It lasts until the Night is over.");
		}
		Paint.nine("ui/plate", 24, 5, 434, 2, 204, 24, Paint.WHITE);
		Paint.icon("scale", 439, 7, 14);
		Paint.text(String.valueOf(shown.scales), 456, 6, 1, Paint.GOLD);
		Paint.text("Golden Scales", 456, 16, .67f, Paint.MUTED);
		if (over(434, 2, 74, 24)) tooltip("Golden Scales", Paint.GOLD, "They buy upgrades you keep forever. You get them for finishing Nights, for Jackpots, for feats and for every Prestige.");
		Paint.icon(fragment(), 578, 7, 14);
		Paint.text(String.valueOf(shown.fragments), 595, 6, 1, 0xFFFF8E7E);
		Paint.text("Fragments", 595, 16, .67f, Paint.MUTED);
		if (over(574, 2, 64, 24)) tooltip("Dragon Fragments", 0xFFFF8E7E, "They buy Talismans in the shop. You get them for tickets, burnt candles and paid debts. You lose them when the Night is over.");
		Catalog.Picture event = shown.event.isEmpty() ? null : catalog.event(shown.event);
		if (event != null && shown.phase.equals("play"))
		{
			Paint.icon(icon(event.icon), 510, 7, 13);
			Paint.wrap(event.name, 525, Paint.rows(event.name, 48, .67f) > 1 ? 7 : 11, 48, .67f, 0xFFFFD98A, 0, true);
			if (over(508, 2, 66, 24)) tooltip(event.name, 0xFFFFD98A, event.text);
		}
	}

	private void money()
	{
		Paint.nine("ui/plate", 24, 5, 166, 280, 150, 20, Paint.WHITE);
		Paint.nine("ui/plate", 24, 5, 324, 280, 150, 20, Paint.WHITE);
		Paint.icon("coin", 170, 283, 14);
		Paint.icon("bank", 328, 283, 14);
		Paint.fit(Paint.money(purse), 188, 286, 90, 1, Paint.GOLD, 0, true);
		boolean open = shown.shopOpen() && shown.coins.length > 0 && !covered();
		if (button("Spend", 266, 280, 50, open, this::openCoins)) tooltip("Coin Shop", Paint.GOLD, "Make symbols pay more until the Night is over, or buy double pay, a sure hit or more pulls. Press C.", shown.deal >= 0 ? name(shown.deal) + " is half price on this candle." : "", catalog.boon(shown.sale) == null ? "" : "Contract for sale: " + catalog.boon(shown.sale).name + ".");
		if (open && shown.deal >= 0 && shown.purse >= shown.coins[shown.deal][0])
		{
			Paint.rect(292, 272, 30, 11, 0xFFB03024);
			Paint.icon(reel(shown.deal), 293, 273, 9);
			Paint.text("-50%", 305, 275, .67f, Paint.CREAM);
		}
		if (open && spare() >= dearest() && live && now / 4_000 % 2 == 0) glow(266, 280, 50, 20);
		Paint.fit(Paint.money(bank), 346, 286, 74, 1, 0xFFBFE6A8, 0, true);
		Paint.right("Bank, +" + Paint.number(shown.interest * 100) + "%", 468, 287, .67f, Paint.MUTED);
		if (over(166, 280, 100, 20)) tooltip("Purse", Paint.GOLD, "Your coins. They count for the debt, and you can spend them on tickets and in the Coin Shop.", "What you don't use stays yours for the next debt. If you fall, you lose the coins you made for this debt.");
		if (over(324, 280, 150, 20)) tooltip("Bank", 0xFFBFE6A8, "It grows " + Paint.number(shown.interest * 100) + "% every time a candle goes out, and it counts for the debt. You can put coins in between candles, but you can't take them out.");
		double due = Math.max(1, shown.due);
		int banked = (int) Math.round(304 * Math.min(1, bank / due));
		int carried = (int) Math.round(304 * Math.min(1, (bank + purse) / due)) - banked;
		Paint.nine("ui/meter", 100, 10, 2, 166, 302, 308, 10, Paint.WHITE);
		Paint.rect(168, 304, banked, 6, 0xFF7DB661);
		Paint.rect(168 + banked, 304, carried, 6, 0xFFE9A92E);
		Paint.rect(168, 304, banked + carried, 1.7f, 0x44FFFFFF);
		float fresh = 1 - Paint.part(now, gainAt, 1_100);
		float start = (float) (304 * Math.min(1, gainFrom));
		if (fresh > 0 && banked + carried > start) Paint.rect(168 + start, 304, banked + carried - start, 6, Paint.alpha(0xFFFFF6C9, .85f * fresh));
		if (shown.expected > 0) Paint.rect(168 + (float) (304 * Math.min(1, shown.expected / due)), 302, 1.4f, 10, Paint.RED);
		double done = (bank + purse) / due;
		Paint.center(done >= 1 ? "You can pay the debt" : (int) Math.floor(done * 100) + "% of the debt", 320, 304, .67f, Paint.WHITE);
		if (over(166, 301, 308, 12)) tooltip("How much of the debt you have", Paint.CREAM, "Green is the bank, gold is the purse.", shown.expected > 0 ? "The bank has to reach the red line before this candle goes out, or the debt grows 6%." : "");
	}

	void wallet(Snap state)
	{
		Paint.nine("ui/plate", 24, 5, 12, 328, 210, 22, Paint.WHITE);
		Paint.icon("bank", 17, 332, 14);
		Paint.fit(Paint.money(state.bank), 34, 335, 56, 1, 0xFFBFE6A8, 0, true);
		Paint.icon(fragment(), 96, 332, 14);
		Paint.text(String.valueOf(state.fragments), 113, 335, 1, 0xFFFF8E7E);
		Paint.icon("scale", 158, 332, 14);
		Paint.text(String.valueOf(state.scales), 175, 335, 1, Paint.GOLD);
	}

	private void holsters()
	{
		if (shown.weapons.getFirst().isEmpty()) return;
		boolean full = mana() >= shown.manaCap - .01;
		float mana = (float) (116 * Math.clamp(manaBar / Math.max(1, shown.manaCap), 0, 1));
		float up = 1 - Paint.part(now, manaAt, 600);
		Paint.nine("ui/meter", 100, 10, 2, 6, 303, 120, 11, Paint.WHITE);
		Paint.rect(8, 305, mana, 7, Paint.mix(0xFF2F6FC0, 0xFF7CC4FF, full ? .5f + .5f * (float) Math.sin(now / 160.0) : up * .7f));
		Paint.rect(8, 305, mana, 1.7f, 0x55FFFFFF);
		if (up > 0 && mana > 2) Paint.rect(6 + mana, 304, 2, 9, Paint.alpha(Paint.WHITE, up));
		Paint.center(full ? "Mana is full" : "Mana " + (int) mana() + " of " + (int) shown.manaCap, 66, 305.5f, .67f, Paint.WHITE);
		if (up > 0) Paint.text("+" + Paint.number(Math.round(manaUp * 10) / 10.0), 129, 304 - 5 * (1 - up), 1, Paint.alpha(0xFF8CC8FF, Math.min(1, up * 2)));
		if (over(6, 303, 120, 11)) tooltip("Mana", 0xFF8CC8FF, "Every pull gives you some, and up to three times as much when it wins. Your weapon's ability uses it.");
		for (int i = 0; i < 2; i++)
		{
			float x = 6 + i * 40;
			Catalog.Weapon weapon = catalog.weapon(shown.weapons.get(i));
			boolean open = i < shown.holsters;
			boolean ready = open && charged(i);
			Paint.image(aim == i || ready ? "ui/slot_hot" : "ui/slot", x, 318, 36, 36, open ? Paint.WHITE : 0x88FFFFFF);
			if (!open) { Paint.icon("lock", x + 11, 329, 14, 0x99FFFFFF); if (over(x, 318, 36, 36)) tooltip("Second weapon", Paint.MUTED, "Get Second Weapon in Upgrades, under Heat."); continue; }
			if (weapon == null) continue;
			int cost = shown.cost.getOrDefault(weapon.id, 0);
			Paint.icon(weapon.id, x + 5, 323, 26);
			float missing = 1 - (float) Math.clamp(mana() / Math.max(1, cost), 0, 1);
			Paint.rect(x + 3, 321, 30, 30 * missing, 0xB0060405);
			if (ready && readyFrom[i] == 0) { readyFrom[i] = now; Noise.MULT.play(1.5f); }
			if (!ready) readyFrom[i] = 0;
			if (ready && aim != i) glow(x + 1, 319, 34, 34);
			float burst = ready ? 1 - Paint.part(now, readyFrom[i], 450) : 0;
			if (burst > 0) Paint.outline(x - 8 * (1 - burst), 318 - 8 * (1 - burst), 36 + 16 * (1 - burst), 36 + 16 * (1 - burst), 2, Paint.alpha(0xFF8CC8FF, burst));
			Paint.right(String.valueOf(cost), x + 33, 345, .67f, ready ? 0xFF8CC8FF : Paint.CREAM);
			Paint.rect(x + 2, 320, 9, 9, ready ? Paint.GOLD : 0xFF3A2C20);
			Paint.text(i == 0 ? "Q" : "R", x + 6.7f, 322, .67f, ready ? 0xFF2A1A10 : Paint.CREAM, .5f, false);
			if (over(x, 318, 36, 36)) tooltip(weapon.name, 0xFFFFB84A, weapon.text, "Uses " + cost + " mana. " + (ready ? "Ready: press " + "QR".charAt(i) + " or click." : mana() < cost ? "You need " + (int) Math.ceil(cost - mana()) + " more." : ""));
			int slot = i;
			hit(x, 318, 36, 36, () -> weapon(slot));
		}
		Catalog.Pet pet = catalog.pet(shown.pet);
		if (pet == null) return;
		Paint.image("ui/slot", 90, 318, 36, 36);
		Paint.icon("pet_" + pet.id, 95, 323, 26);
		int level = book().petLevel(pet.id);
		Paint.right(String.valueOf(level), 124, 346, .67f, Paint.GREEN);
		if (over(90, 318, 36, 36)) tooltip(pet.name + ", level " + level, Paint.GREEN, petText(pet, level), "Your pet. It levels up a little with every pull.");
	}

	String petText(Catalog.Pet pet, int level)
	{
		String amount = switch (pet.id)
		{
			case "WOLF" -> Paint.number(.2 * level) + "% per point";
			case "SHEEP" -> Paint.number(.3 * level) + "%";
			case "GOLDEN_DRAGON" -> Paint.number(.6 * level) + "%";
			default -> Paint.number(2 * level) + "%";
		};
		return pet.text.replace("#", amount);
	}

	private void buttons()
	{
		boolean play = shown.phase.equals("play");
		button("Shop", fragment(), 490, 316, 72, 20, play && shown.shopOpen() && !covered(), this::openShop);
		if (play && bargain() && live) glow(490, 316, 72, 20);
		button("Upgrades", 490, 337, 72, true, () -> openBook(0));
		button("Guide", "question", 566, 316, 70, 20, true, () -> openBook(Ledger.GUIDE));
		button("Menu", 566, 337, 70, true, () -> over = Over.PAUSE);
		if (!play || covered()) return;
		if (shown.tokens > 0)
		{
			float y = tokenY();
			if (button("Play: " + shown.tokens, "token", 454, y, 58, 20, true, this::openDoors)) tooltip("You have " + shown.tokens + (shown.tokens == 1 ? " Token" : " Tokens"), Paint.GOLD, "One Token is one game at a side table. You bet coins from your purse.", "You find one about every " + catalog.tokenEvery + " pulls and can hold " + catalog.tokenCap + ".");
			if (shown.purse >= shown.doorPrice && live) glow(454, y, 58, 20);
		}
		if (book().tree("minion") == 0) return;
		if (button(auto ? "Auto: on" : "Auto: off", 454, 210, 58, true, () -> { auto = !auto; Noise.SQUISH.play(); })) tooltip("Goop Minion", Paint.GREEN, auto ? "He is pulling for you. Click to stop him." : "Click and he pulls the lever for you until you can pay the debt or the candle is out.");
	}

	private float tokenY()
	{
		return book().tree("minion") == 0 ? 210 : 233;
	}

	private void openDoors()
	{
		cranking = false;
		over = Over.DOORS;
		Noise.CARD.play();
	}

	private void doors()
	{
		if (shown.doors == null || shown.tokens <= 0) { over = Over.NONE; return; }
		boolean can = shown.purse >= shown.doorPrice;
		Paint.nine("ui/panel", 48, 8, 134, 50, 372, 262, Paint.WHITE);
		Paint.center("Pick a side table", 320, 62, 1.67f, Paint.GOLD);
		Paint.center("A game costs one Token, and you have " + shown.tokens + ". You bet coins from your purse.", 320, 82, .67f, Paint.CREAM);
		for (int i = 0; i < shown.doors.size(); i++)
		{
			int index = i;
			Catalog.Game door = catalog.table(shown.doors.get(i));
			float x = 150 + i * 174;
			boolean hover = over(x, 96, 166, 172);
			float size = Math.max(1, Math.round((hover ? 1.7f : 1.4f) * Paint.pixels)) / Paint.pixels;
			Paint.nine("ui/plate", 24, 5, x, 96, 166, 172, hover ? Paint.WHITE : 0xFFD8D0C8);
			Paint.sprite("games/door_" + door.id, x + 83, 141, 48, 48, size, size, 0, Paint.WHITE);
			Paint.center(door.name, x + 83, 186, 1, Paint.GOLD);
			Paint.wrap(door.text, x + 83, 199, 150, .67f, Paint.CREAM, .5f, true);
			button("Play", x + 33, 241, 100, can, () -> { over = Over.NONE; send("door", "i", index); });
		}
		Paint.center(can ? "The smallest bet is " + Paint.money(shown.doorPrice) + "." : "The smallest bet is " + Paint.money(shown.doorPrice) + ". You need that much in your purse first.", 320, 273, .67f, can ? Paint.MUTED : 0xFFFF9080);
		button("Back", 285, 285, 70, true, () -> over = Over.NONE);
	}

	double spare()
	{
		return Math.min(shown.purse, shown.purse + shown.bank - shown.due);
	}

	private double dearest()
	{
		double least = Double.MAX_VALUE;
		for (int i = 0; i < shown.coins.length && i < WAX; i++) least = Math.min(least, shown.coins[i][0]);
		return least;
	}

	private void openCoins()
	{
		cranking = false;
		swapping = -1;
		over = over == Over.COINS ? Over.NONE : Over.COINS;
		Noise.CARD.play();
	}

	private static int extra(int good)
	{
		for (int i = 0; i < EXTRAS.length; i++) if (EXTRAS[i] == good) return i;
		return 0;
	}

	private static float goodX(int good)
	{
		return good == HIRE ? 221 : good < WAX ? 21 + good * 75 : 21 + extra(good) % 3 * 200;
	}

	private static float goodY(int good)
	{
		return good == HIRE ? 289 : good < WAX ? 64 : 206 + extra(good) / 3 * 45;
	}

	private void coins()
	{
		if (!shown.shopOpen() || shown.coins.length == 0) { over = Over.NONE; return; }
		Paint.nine("ui/panel", 48, 8, 10, 6, 620, 330, Paint.WHITE);
		Paint.text("Coin Shop", 22, 16, 2, Paint.GOLD);
		double spare = spare();
		boolean after = false;
		for (int i = 0; i < shown.coins.length; i++)
		{
			if (!over(goodX(i) + (i < WAX ? 3 : 127), goodY(i) + (i < WAX ? 106 : 12), 66, 20) || shown.purse < shown.coins[i][0] || i == HIRE && shown.sale.isEmpty()) continue;
			spare -= shown.coins[i][0];
			after = true;
		}
		Paint.icon("coin", 370, 13, 18);
		Paint.text(Paint.money(shown.purse) + " in your purse", 393, 17, 1.33f, Paint.GOLD);
		Paint.text(after ? spare >= 0 ? "That leaves " + Paint.money(spare) + " above the debt." : "That leaves you " + Paint.money(-spare) + " short of the debt." : spare >= 0 ? "You can spend " + Paint.money(spare) + " and still pay the debt." : "You still need " + Paint.money(-spare) + " for the debt.", 371, 34, 1, spare >= 0 ? 0xFFBFE6A8 : 0xFFFFB08A);
		Paint.text("Make a symbol pay more", 22, 41, 1, 0xFFFFD98A);
		Paint.text("Until the Night is over. Every " + catalog.doubles + "th level doubles it. Keys 1 to " + WAX + " buy them too.", 22, 52, .67f, Paint.CREAM);
		int best = bestSymbol();
		for (int i = 0; i < WAX; i++) tile(i, i == best);
		Paint.text("Or get one of these", 22, 196, 1, 0xFFFFD98A);
		Paint.right("Everything costs more each time you buy it.", 618, 197, .67f, Paint.MUTED);
		for (int good : EXTRAS) card(good);
		contract();
		button("Back", 484, 300, 70, true, () -> over = Over.NONE);
	}

	private void contract()
	{
		Catalog.Picture sale = catalog.boon(shown.sale);
		if (shown.coins.length <= HIRE) return;
		Paint.nine("ui/plate", 24, 5, 21, 296, 397, 29, over(21, 296, 397, 29) ? Paint.WHITE : 0xFFD8D0C8);
		if (sale == null)
		{
			Paint.text("No contract for sale. There is a new one when a candle goes out.", 32, 308, .67f, Paint.MUTED);
			return;
		}
		Paint.icon(icon(sale.icon), 28, 301, 19);
		Paint.fit("Contract: " + sale.name, 54, 301, 288, 1, 0xFFFFD98A, 0, true);
		Paint.fit(sale.text, 54, 313, 288, .67f, Paint.CREAM, 0, true);
		button(Paint.money(shown.coins[HIRE][0]), "coin", 348, 301, 66, 20, shown.purse >= shown.coins[HIRE][0], () -> spend(HIRE));
	}

	private int bestSymbol()
	{
		int best = -1;
		double most = 0;
		for (int i = 0; i < WAX && i < shown.made.length; i++)
		{
			double gain = shown.made[i] * (shown.coins[i][2] - 1) / shown.coins[i][0];
			if (gain > most) { most = gain; best = i; }
		}
		return best;
	}

	private double upgraded(int level)
	{
		return (1 + catalog.symbolMore * level) * Math.pow(2, level / catalog.doubles);
	}

	private void tile(int symbol, boolean best)
	{
		float x = goodX(symbol);
		float y = goodY(symbol);
		double price = shown.coins[symbol][0];
		double ratio = shown.coins[symbol][2];
		int level = shown.level(symbol);
		int step = level % catalog.doubles;
		boolean doubles = step == catalog.doubles - 1;
		double worth = shown.worth[symbol] * catalog.base;
		boolean hover = over(x, y, 72, 130);
		Paint.nine("ui/plate", 24, 5, x, y, 72, 130, hover ? Paint.WHITE : 0xFFD8D0C8);
		float burst = 1 - Paint.part(now, bumpAt[symbol], 600);
		if (burst > 0) Paint.outline(x - 5 * (1 - burst), y - 5 * (1 - burst), 72 + 10 * (1 - burst), 130 + 10 * (1 - burst), 2, Paint.alpha(Paint.GOLD, burst));
		Paint.icon(reel(symbol), x + 19 - 3 * burst, y + 4 - 3 * burst, 34 + 6 * burst);
		Paint.fit(symbol == 3 ? "Fragment" : name(symbol), x + 36, y + 40, 66, 1, Machine.TONE[symbol], .5f, true);
		Paint.fit(Paint.money(worth), x + 36, y + 52, 66, 1.33f, Paint.GOLD, .5f, true);
		Paint.fit("next " + Paint.money(worth * ratio), x + 36, y + 66, 66, .67f, doubles ? Paint.GREEN : Paint.CREAM, .5f, true);
		for (int i = 0; i < catalog.doubles - 1; i++) Paint.rect(x + 6 + i * 11, y + 78, 9, 5, i < step ? Paint.GOLD : 0xFF3A2C20);
		float beat = doubles ? .6f + .4f * (float) Math.sin(now / 180.0) : 1;
		Paint.rect(x + 50, y + 75.5f, 16, 10, doubles ? Paint.alpha(Paint.GOLD, beat) : 0xFF3A2C20);
		Paint.text("x2", x + 58, y + 78, .67f, doubles ? Paint.INK : Paint.MUTED, .5f, false);
		int made = symbol < shown.made.length ? shown.made[symbol] : 0;
		if (best) Paint.icon("star", x + 55, y + 4, 13);
		if (level > 0) Paint.fit("Level " + level + ", x" + Paint.number(upgraded(level)), x + 36, y + 89, 66, .67f, Paint.GREEN, .5f, true);
		if (made > 0) Paint.fit(made + "% of your wins", x + 36, y + 97, 66, .67f, Paint.MUTED, .5f, true);
		if (symbol == shown.deal)
		{
			Paint.rect(x + 2, y + 3, 44, 11, 0xFFB03024);
			Paint.text("Half price", x + 5, y + 6, .67f, Paint.CREAM);
		}
		button(Paint.money(price), "coin", x + 3, y + 106, 66, 20, shown.purse >= price, () -> spend(symbol));
		if (!hover || my > y + 104) return;
		int left = catalog.doubles - step;
		tooltip(name(symbol), Machine.TONE[symbol], symbol == shown.deal ? "The next level is half price, until this candle goes out." : "", best ? "The most for your coins right now." : "", "Three in a row pay " + Paint.money(worth) + ", before Talismans and heat. Five in a row pay " + Paint.money(worth * catalog.patterns.get(2).pays) + ".", left == 1 ? "The next level doubles it." : left + " more levels until it doubles.", made > 0 ? "It made " + made + "% of what the machine paid you tonight." : "", shown.canPay && price > spare() ? "You couldn't pay the debt anymore." : "");
	}

	private void card(int good)
	{
		float x = goodX(good);
		float y = goodY(good);
		double price = shown.coins[good][0];
		boolean play = shown.phase.equals("play");
		String icon = switch (good) { case RUSH -> "coins"; case SURE -> "reel"; case WAX -> "candle"; case BAG -> fragment(); case SEAT -> "token"; default -> "scale"; };
		String title = switch (good) { case RUSH -> "Double pay"; case SURE -> "Sure hit"; case WAX -> catalog.waxPulls + " more pulls"; case BAG -> catalog.bagHolds + " Fragments"; case SEAT -> "Token"; default -> "Golden Scale"; };
		String no = good == WAX && !play ? "Only while a candle burns." : good == WAX && shown.notch < catalog.waxPulls ? "Burn " + catalog.waxPulls + " pulls of this candle first." : good == SEAT && shown.tokens >= catalog.tokenCap ? catalog.tokenCap + " is the most you can hold." : "";
		String text = !no.isEmpty() ? no : switch (good)
		{
			case RUSH -> shown.rush > 0 ? shown.rush + " pulls left. Adds " + catalog.rushPulls + "." : "Your next " + catalog.rushPulls + " pulls pay double.";
			case SURE -> shown.sure > 0 ? shown.sure + " ready. Adds 1." : "All five reels line up on your next pull.";
			case WAX -> "The candle grows back.";
			case BAG -> "For the Talisman shop. You have " + shown.fragments + ".";
			case SEAT -> "One game at a side table. You have " + shown.tokens + ".";
			default -> "For upgrades you keep. You have " + shown.scales + ".";
		};
		boolean hover = over(x, y, 197, 43);
		Paint.nine("ui/plate", 24, 5, x, y, 197, 43, hover ? Paint.WHITE : 0xFFD8D0C8);
		Paint.icon(icon, x + 6, y + 8, 26, no.isEmpty() ? Paint.WHITE : 0xFF8A8078);
		Paint.text(title, x + 38, y + 7, 1, no.isEmpty() ? Paint.CREAM : Paint.MUTED);
		Paint.wrap(text, x + 38, y + 19, 86, .67f, good == RUSH && shown.rush > 0 || good == SURE && shown.sure > 0 ? Paint.GREEN : Paint.MUTED, 0, true);
		button(Paint.money(price), "coin", x + 127, y + 12, 66, 20, no.isEmpty() && shown.purse >= price, () -> spend(good));
	}

	private void reroll()
	{
		if (!ready(this::reroll, false) || shown.fragments < shown.rollPrice) return;
		shopAt = now;
		swapping = -1;
		Noise.CARD.play();
		send("reroll");
	}

	private void spend(int good)
	{
		if (ready(() -> spend(good), false) && over == Over.COINS && shown.purse >= shown.coins[good][0]) send("coins", "i", good);
	}

	private void openShop()
	{
		cranking = false;
		swapping = -1;
		over = over == Over.SHOP ? Over.NONE : Over.SHOP;
		shopAt = now;
		Noise.CARD.play();
	}

	void openBook(int tab)
	{
		cranking = false;
		over = Over.BOOK;
		ledger.open(tab);
		Noise.CARD.play(.9f);
	}

	float slotX(int index)
	{
		int slots = Math.max(shown.slots, shown.worn.length);
		float pitch = Math.min(38, 336f / slots);
		return 318 - slots * pitch / 2 + index * pitch;
	}

	private void pips(float x, float y, int level)
	{
		for (int i = 0; i < level; i++)
		{
			Paint.rect(x + i * 6, y, 5, 5, 0xFF2A1A10);
			Paint.rect(x + 1 + i * 6, y + 1, 3, 3, Paint.GOLD);
		}
	}

	private int kin(Catalog.Talisman talisman)
	{
		int others = 0;
		for (JsonArray held : shown.worn)
		{
			Catalog.Talisman other = catalog.talisman(held.get(0).getAsString());
			if (other != null && other != talisman && other.family.equals(talisman.family)) others++;
		}
		return others;
	}

	private String family(Catalog.Talisman talisman)
	{
		if (talisman.family.isEmpty()) return "";
		int others = kin(talisman);
		String each = Math.round(catalog.familyPays * 100) + "%";
		if (!talisman.levels) return talisman.family + " family. It makes the others " + each + " stronger.";
		return talisman.family + " family. " + (others == 0 ? "Another one would make both " + each + " stronger." : "You wear " + others + (others == 1 ? " other, so this one is " : " others, so this one is ") + Math.round(others * catalog.familyPays * 100) + "% stronger.");
	}

	private String leveling(Catalog.Talisman talisman, int level)
	{
		return !talisman.levels ? "It doesn't level up." : level >= catalog.maxLevel ? "Level " + level + ", the highest." : "Level " + level + " of " + catalog.maxLevel + ". Buy it again to level it up.";
	}

	private void worn()
	{
		int slots = Math.max(shown.slots, shown.worn.length);
		Catalog.Talisman near = null;
		for (int i = 0; i < shown.worn.length; i++) if (over(slotX(i), 318, 36, 36)) near = catalog.talisman(shown.worn[i].get(0).getAsString());
		for (int i = 0; i < slots; i++)
		{
			float x = slotX(i);
			boolean here = over(x, 318, 36, 36);
			Paint.image(here && dragging >= 0 || picked == i ? "ui/slot_hot" : "ui/slot", x, 318, 36, 36);
			if (i >= shown.worn.length && here && dragging < 0) tooltip("Empty Talisman slot", Paint.MUTED, "Buy Talismans in the shop with Fragments.");
			if (i >= shown.worn.length || dragging == i) continue;
			String id = shown.worn[i].get(0).getAsString();
			Catalog.Talisman talisman = catalog.talisman(id);
			if (talisman == null) continue;
			float jump = now - firedAt[i] < 260 ? (float) Math.sin((now - firedAt[i]) / 260.0 * Math.PI) : 0;
			if (swapping >= 0) glow(x + 2, 320, 32, 32);
			else if (near != null && near != talisman && !near.family.isEmpty() && near.family.equals(talisman.family)) Paint.outline(x + 1, 319, 34, 34, 1.4f, Paint.GREEN);
			Paint.rect(x + 4, 350, 28, 1.7f, Paint.TIER[talisman.tier]);
			Paint.icon(id, x + 4 - jump * 3, 322 - jump * 9, 28 + jump * 6);
			double charge = shown.worn[i].get(1).getAsDouble();
			if (charge > 0) Paint.right(Paint.number(Math.round(charge * 10) / 10.0), x + 34, 342, .67f, Paint.CREAM);
			int level = shown.worn[i].get(3).getAsInt();
			if (level > 1) pips(x + 4, 321, level);
			if (here && dragging < 0) tooltip(talisman.name, Paint.TIER[talisman.tier], talisman.text(shown.worn[i].get(4).getAsDouble()), leveling(talisman, level), family(talisman), swapping >= 0 ? "Click to swap it out. You get " + shown.worn[i].get(2).getAsInt() + " Fragments for it." : shown.shopOpen() ? "Click to sell it, drag to move it. They work from left to right." : "");
		}
		if (dragging >= 0 && dragging < shown.worn.length) Paint.icon(shown.worn[dragging].get(0).getAsString(), mx - 15, my - 15, 30);
		if (picked >= 0 && picked < shown.worn.length && shown.shopOpen())
		{
			int index = picked;
			float x = Math.clamp(slotX(index) - 22, 150, 420);
			if (button("Sell for " + shown.worn[index].get(2).getAsInt(), fragment(), x, 296, 82, 20, true, () -> { picked = -1; Noise.COIN.play(.8f); send("sell", "i", index); })) tooltip("Sell it", Paint.CREAM, "You get Fragments for it.");
		}
	}

	private void rack()
	{
		int count = shown.tickets.length;
		if (count == 0) return;
		boolean list = count <= 5;
		int rows = list ? count : (count + 1) / 2;
		int step = list ? 32 : Math.min(30, 112 / rows);
		boolean free = shown.nextFree;
		Paint.nine("ui/panel", 48, 8, 526, 28, 112, 22 + step * (rows - 1) + 36, Paint.WHITE);
		Paint.center(free ? "Next ticket is free" : list ? "Scratch tickets" : "Tickets, " + Paint.money(shown.tickets[0].get(1).getAsDouble()) + " each", 582, 36, .67f, free ? Paint.GREEN : Paint.CREAM);
		int raised = -1;
		for (int pass = 0; pass < 2; pass++) for (int i = 0; i < count; i++)
		{
			float x = list ? 534 : 536 + i % 2 * 48;
			float y = 45 + (list ? i : i / 2) * step;
			int wide = list ? 98 : 44;
			boolean hover = over(x, y, wide, list || i / 2 == (count - 1) / 2 ? 30 : step);
			if (pass == 0 && hover) raised = i;
			if (pass == 0 == (i == raised)) continue;
			String id = shown.tickets[i].get(0).getAsString();
			Catalog.Ticket ticket = catalog.ticket(id);
			double price = shown.tickets[i].get(1).getAsDouble();
			boolean can = free || shown.purse >= price;
			if (hover) Paint.outline(x - 1.4f, y - 1.4f, wide + 2.8f, 32.8f, 1.4f, Paint.GOLD);
			Paint.image("ticket/" + id + "_small", x, y, 44, 30, can ? Paint.WHITE : 0xFF77706A);
			if (list)
			{
				float line = Paint.wrap(ticket.name, x + 48, y + 4, 50, .67f, can ? Paint.CREAM : Paint.MUTED, 0, true);
				Paint.text(free ? "Free" : Paint.money(price), x + 48, line + 1, 1, free ? Paint.GREEN : can ? Paint.GOLD : 0xFFD06050);
			}
			hit(x, y, wide, list ? 30 : step, () -> {
				if (can || covered() || next != null) { ticket(id); return; }
				Noise.NO.play();
				pop("You need " + Paint.money(price - shown.purse) + " more coins in your purse", 320, 268, 1, 0xFFFF9080, 1_600);
			});
			if (!hover) continue;
			int level = Catalog.level(catalog.mastery, book().count("tickets_" + id));
			tooltip(ticket.name, 0xFFFFD98A, ticket.text, free ? "This one is free." : "Costs " + Paint.money(price) + " coins. The price goes up with each one you buy and drops back with the next candle.", "It usually drops a Fragment, and it doesn't burn the candle.", level > 0 ? "Level " + level + ": pays " + level * 5 + "% more, and " + level + "% more of them are gold." : "", "Click it or press " + (i + 1) % 10 + ".");
		}
	}

	private void between(boolean fell)
	{
		shop(46, false);
		int y = 212;
		Paint.nine("ui/panel", 48, 8, 166, y, 308, 64, Paint.WHITE);
		if (fell)
		{
			Paint.center("You were short, so you fell", 320, y + 9, 1, 0xFFFF9080);
			Paint.center("You keep your Talismans. The debt is " + Paint.money(shown.due) + " now.", 320, y + 22, .67f, Paint.CREAM);
			if (shown.canPay) button("Pay " + Paint.money(shown.due), "coins", 235, y + 34, 170, 22, true, this::pay);
			else button("Try again", "candle", 250, y + 34, 140, 22, true, this::light);
			return;
		}
		boolean last = shown.candle >= 2;
		double all = shown.purse + shown.bank;
		String have = "You have " + Paint.money(all) + " of " + Paint.money(shown.due);
		if (last)
		{
			boolean enough = all >= shown.due;
			Paint.center(have, 320, y + 9, 1, enough ? Paint.CREAM : 0xFFFF9080);
			Paint.center(enough ? "The other " + Paint.money(all - shown.due) + " stays in your purse." : "You're " + Paint.money(shown.due - all) + " short. You lose the coins you made and try this debt again.", 320, y + 22, .67f, Paint.CREAM);
			button(enough ? "Pay " + Paint.money(shown.due) : "Try again", enough ? "coins" : "skull", 235, y + 34, 170, 22, true, this::light);
			return;
		}
		Paint.center(have, 320, y + 9, 1, Paint.CREAM);
		boolean some = shown.purse >= 1;
		if (shown.canPay)
		{
			Paint.center("You can pay now, or burn another candle first to make more coins.", 320, y + 22, .67f, Paint.CREAM);
			button("Bank all", 172, y + 35, 58, some, () -> send("deposit", "part", 1));
			button("Light candle " + (shown.candle + 2), 233, y + 35, 94, true, this::light);
			button("Pay for " + shown.bonus + " Fragments", "coins", 330, y + 34, 140, 22, true, this::pay);
			glow(330, y + 34, 140, 22);
			return;
		}
		Paint.center("The bank grows " + Paint.number(shown.interest * 100) + "% when the next candle goes out. Keep some coins for tickets.", 320, y + 22, .67f, Paint.CREAM);
		button("Bank half", 174, y + 35, 74, some, () -> send("deposit", "part", .5));
		button("Bank all", 252, y + 35, 74, some, () -> send("deposit", "part", 1));
		button("Light candle " + (shown.candle + 2), "candle", 332, y + 34, 134, 22, true, this::light);
	}

	private void light()
	{
		if (ready(this::light, false)) send("light");
	}

	private void shop(float y, boolean drawer)
	{
		int count = shown.shop.length;
		int pitch = Math.min(102, 620 / Math.max(1, count + 1));
		float left = 320 - (count * pitch + 74) / 2f;
		for (int i = 0; i < count; i++)
		{
			int index = i;
			Catalog.Talisman talisman = catalog.talisman(shown.shop[i].get(0).getAsString());
			int price = shown.shop[i].get(1).getAsInt();
			if (talisman == null) continue;
			float in = Paint.back(Paint.part(now, shopAt + i * 55L, 260));
			float x = left + i * pitch;
			float top = y - (1 - in) * 170;
			boolean hover = over(x, y + 10, 96, 146);
			if (hover || swapping == i) top -= 3;
			int level = shown.shop[i].get(2).getAsInt();
			double power = shown.shop[i].get(3).getAsDouble();
			boolean kin = !talisman.family.isEmpty() && kin(talisman) > 0;
			if (level > 1) glow(x + 1, top + 21, 94, 107);
			Paint.image("ui/card", x, top, 96, 128);
			boolean alone = talisman.family.isEmpty();
			String tier = catalog.tiers.get(talisman.tier);
			int shade = Paint.mix(Paint.TIER[talisman.tier], 0xFF3A2010, talisman.tier == 0 ? .7f : .25f);
			if (alone || Paint.width(tier, .67f) + Paint.width(talisman.family, .67f) <= 75) Paint.text(tier, x + (alone ? 48 : 9), top + 113, .67f, shade, alone ? .5f : 0, true);
			else Paint.rect(x + 9, top + 113, 5, 5, shade);
			if (!alone) Paint.text(talisman.family, x + 87, top + 113, .67f, kin ? 0xFF9BE35C : 0xFF5A3A1C, 1, kin);
			Paint.rect(x + 32, top + 39, 32, 30, 0x33391C08);
			Paint.icon(talisman.id, x + 34, top + 40, 28);
			Paint.fit(talisman.name, x + 48, top + 71, 84, 1, 0xFF3A1808, .5f, false);
			Paint.wrap(talisman.text(power), x + 48, top + 82, 82, .67f, 0xFF4A2A14, .5f, false);
			if (level > 1) pips(x + 35, top + 41, level);
			boolean full = level < 2 && shown.worn.length >= shown.slots;
			int most = shown.fragments;
			if (full) for (JsonArray held : shown.worn) most = Math.max(most, shown.fragments + held.get(2).getAsInt());
			boolean can = most >= price;
			button(swapping == i ? "Never mind" : (level > 1 ? "Level up: " : full ? "Swap: " : "Buy: ") + price, swapping == i ? null : fragment(), x + 6, top + 130, 84, 20, can, () -> {
				boolean cancel = swapping == index;
				swapping = -1;
				if (!full) send("buy", "i", index);
				else if (!cancel) swapping = index;
			});
			if (hover) tooltip(talisman.name, Paint.TIER[talisman.tier], can ? "" : "You need " + (price - most) + " more Fragments. Tickets drop them, and so do burnt candles and paid debts.", level > 1 ? "You wear this one. This makes it level " + level + " of " + catalog.maxLevel + "." : leveling(talisman, 1), family(talisman), full ? "All your slots are full, so it takes the place of one you wear." : "");
		}
		float x = left + count * pitch + 2;
		if (count == 0) Paint.center("Sold out", 300, y + 60, 1.33f, Paint.MUTED);
		String cost = shown.rollPrice == 0 ? "Free" : String.valueOf(shown.rollPrice);
		if (button(cost, shown.rollPrice == 0 ? "wheel" : fragment(), x, y + 62, 66, 22, shown.fragments >= shown.rollPrice, this::reroll)) tooltip("New stock", Paint.CREAM, "Replaces every Talisman in the shop.", shown.rollPrice == 0 ? "This one is free." : "Costs " + shown.rollPrice + (shown.rollPrice == 1 ? " Fragment." : " Fragments.") + " Goes up every time.");
		Paint.center("New stock", x + 33, y + 52, .67f, Paint.CREAM);
		String hint = swapping >= 0 ? "Now click the Talisman at the bottom that you want to get rid of." : "You have " + shown.fragments + (shown.fragments == 1 ? " Fragment" : " Fragments") + ". The same Talisman twice levels it up. Families help each other.";
		int wide = Math.round(Paint.width(hint, .67f)) + 16;
		Paint.nine("ui/plate", 24, 5, 320 - wide / 2, y + 151, wide, 14, Paint.WHITE);
		Paint.center(hint, 320, y + 155, .67f, swapping >= 0 ? Paint.GOLD : Paint.CREAM);
		if (!drawer) return;
		Paint.center("The candle waits while you shop.", 320, y + 166, .67f, Paint.MUTED);
		worn();
		button("Back", 285, 250, 70, true, () -> { over = Over.NONE; swapping = -1; });
	}

	void bubbleAt(float x, float y)
	{
		float t = Paint.part(now, bubbleAt, 3_800);
		if (t >= 1 || bubble.isEmpty()) return;
		drawBubble(bubble, x, y, Math.min(1, (1 - t) * 6) * Paint.ease((now - bubbleAt) / 140f), 126);
	}

	void drawBubble(String text, float x, float y, float alpha, int most)
	{
		int rows = Paint.rows(text, most, .67f);
		int w = rows > 1 ? most + 14 : Math.round(Paint.width(text, .67f)) + 14;
		int h = Math.max(20, 11 + rows * 7);
		int color = Paint.alpha(Paint.WHITE, alpha);
		Paint.nine("ui/bubble", 48, 32, 6, x, y, w, h, color);
		Paint.image("ui/bubble_tail", x + 8, y + h - 2, 10, 8, color);
		Paint.wrap(text, x + 7, y + 6, most, .67f, Paint.alpha(0xFF2A1A10, alpha), 0, false);
	}

	private void pause()
	{
		Paint.nine("ui/panel", 48, 8, 230, 84, 180, 200, Paint.WHITE);
		Paint.center("The Hoard", 320, 96, 1.67f, Paint.GOLD);
		long hours = shown.playedMs / 3_600_000;
		Paint.center(hours + "h " + shown.playedMs / 60_000 % 60 + "m played. It saves by itself.", 320, 116, .67f, Paint.MUTED);
		button("Keep playing", 250, 132, 140, true, () -> over = Over.NONE);
		button("How to play", 250, 156, 140, true, () -> openBook(Ledger.GUIDE));
		button("Upgrades and numbers", 250, 180, 140, true, () -> openBook(0));
		button("Options", 250, 204, 140, true, () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options, false)));
		button("Other profiles", 250, 228, 140, true, () -> command("profiles"));
		button("Leave DragSim", 250, 252, 140, true, () -> minecraft.disconnectFromWorld(Component.literal("Disconnected")));
	}

	private void command(String command)
	{
		over = Over.NONE;
		if (minecraft.player != null) minecraft.player.connection.sendCommand(command);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean twice)
	{
		if (event.button() == 0) held = true;
		if (shown == null) return true;
		if (event.button() == 1)
		{
			if (aim >= 0) aim = -1;
			else if (swapping >= 0) swapping = -1;
			else if (over != Over.NONE) over = Over.NONE;
			return true;
		}
		if (event.button() != 0) return true;
		if (over == Over.NONE && (hush() || rooms.click())) return true;
		if (slips.active() && over == Over.NONE && slips.click()) return true;
		boolean arrange = over == Over.SHOP || over == Over.NONE && !covered() && atTable();
		if (arrange && my >= 318 && my < 354) for (int i = 0; i < shown.worn.length; i++)
			if (mx >= slotX(i) && mx < slotX(i) + 36)
			{
				if (swapping >= 0)
				{
					send("buy", "i", swapping, "out", i);
					swapping = -1;
					return true;
				}
				dragging = i;
				dragX = mx;
				dragY = my;
				return true;
			}
		for (int i = hits.size() - 1; i >= 0; i--)
		{
			Hit hit = hits.get(i);
			if (mx < hit.x || mx >= hit.x + hit.w || my < hit.y || my >= hit.y + hit.h) continue;
			if (hit.w < 200) Noise.CLICK.play();
			hit.click.run();
			return true;
		}
		picked = -1;
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event)
	{
		if (event.button() != 0) return true;
		held = cranking = false;
		if (dragging < 0) return true;
		int from = dragging;
		dragging = -1;
		if (Math.abs(mx - dragX) + Math.abs(my - dragY) < 5) { picked = picked == from ? -1 : from; Noise.CLICK.play(); return true; }
		for (int to = 0; to < shown.worn.length; to++) if (mx >= slotX(to) && mx < slotX(to) + 36 && my > 300 && to != from)
		{
			send("move", "from", from, "to", to);
			Noise.PEN.play();
			break;
		}
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double sideways, double amount)
	{
		if (over == Over.BOOK) ledger.scroll((float) amount);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event)
	{
		if (shown == null) return true;
		int key = event.key();
		if (key == ESC)
		{
			if (aim >= 0) aim = -1;
			else if (swapping >= 0) swapping = -1;
			else over = over == Over.NONE ? Over.PAUSE : Over.NONE;
			return true;
		}
		if (key == 'T' || key == '/')
		{
			cranking = spaceDown = held = false;
			minecraft.setScreen(new ChatScreen(key == '/' ? "/" : "", false));
			return true;
		}
		if (key == TAB || key == 'B')
		{
			if (over == Over.BOOK) over = Over.NONE;
			else openBook(0);
			return true;
		}
		if (key == 'G')
		{
			if (over == Over.BOOK) over = Over.NONE;
			else openBook(Ledger.GUIDE);
			return true;
		}
		if (over == Over.SHOP && key == 'E' || over == Over.COINS && key == 'C') { over = Over.NONE; swapping = -1; return true; }
		if (over == Over.COINS && key > '0' && key <= '0' + WAX && shown.coins.length > WAX) spend(key - '1');
		if (over != Over.NONE) return true;
		if (key == 'C' && atTable() && !covered() && !rooms.busy() && shown.shopOpen()) { openCoins(); return true; }
		if (key == 'P' && shown.canPay && atTable() && !covered() && !rooms.busy()) { pay(); return true; }
		if (key == SPACE || key == ENTER)
		{
			if (spaceDown) return true;
			spaceDown = true;
			if (hush() || rooms.click()) return true;
			if (tables.active()) tables.key(key);
			else if (slips.active()) slips.toss();
			else if (shown.phase.equals("play")) crank();
			return true;
		}
		if (!shown.phase.equals("play")) return true;
		if (tables.active()) { tables.key(key); return true; }
		if (key == 'E' && !covered()) openShop();
		if (key == 'Q') weapon(0);
		if (key == 'R') weapon(1);
		if (key >= '0' && key <= '9')
		{
			int index = (key - '0' + 9) % 10;
			if (index < shown.tickets.length) ticket(shown.tickets[index].get(0).getAsString());
			else if (slips.active() && index < 10 && next == null) slips.toss();
		}
		return true;
	}

	@Override
	public boolean keyReleased(KeyEvent event)
	{
		if (event.key() == SPACE || event.key() == ENTER) spaceDown = cranking = false;
		return true;
	}

	@Override
	public boolean shouldCloseOnEsc()
	{
		return false;
	}

	@Override
	public boolean isPauseScreen()
	{
		return false;
	}
}
