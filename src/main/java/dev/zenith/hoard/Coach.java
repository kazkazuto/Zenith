package dev.zenith.hoard;

import com.google.gson.JsonArray;

final class Coach
{
	private static final String OFF = "coach_off";

	private final HoardScreen s;
	private boolean told;

	Coach(HoardScreen screen)
	{
		s = screen;
	}

	void table(Snap state)
	{
		told = false;
		if (!s.unseen(OFF) || s.unseen("guide")) return;
		switch (state.phase)
		{
			case "play" -> play(state);
			case "out" -> out(state);
			case "fell" -> say("c_fell", 166, 212, 308, 64, 226, 134, 188, "You were short, so you try this debt again with three new candles. You keep your Talismans, and you got some Fragments to spend.");
			default -> {}
		}
	}

	private void play(Snap state)
	{
		say("c_debt", 220, 2, 200, 31, 226, 66, 188, "This is what you owe the dragon. You have three candles to make this many coins, and you can pay as soon as you have them.");
		act("c_pull", s.did("pull") >= 5, 454, 70, 58, 134, 300, 112, 146, "Pull the lever. Click it, or hold Space to keep pulling. Three of the same in a line pays.");
		say("c_candle", 4, 128, 48, 171, 58, 170, 150, "One candle is " + s.catalog.notches + " pulls, so every pull counts. Nothing else burns it. Take your time.");
		say("c_purse", 164, 278, 312, 36, 226, 218, 188, "What you win goes in your purse. The bar shows how much of the debt you have.");
		if (s.did("pay") > 0) act("c_early", true, 0, 0, 0, 0, 0, 0, 0, "");
		else if (state.canPay) act("c_early", false, 236, 36, 168, 22, 226, 70, 188, "You have enough to pay. If you pay now, the pulls you have left turn into Fragments. Coins you don't need stay in your purse.");
		if (s.did("coins") > 0) act("c_coins", true, 0, 0, 0, 0, 0, 0, 0, "");
		else if (state.coins.length > 0 && state.purse >= state.coins[0][0] * 2) act("c_coins", false, 266, 280, 50, 20, 226, 200, 188, "You can spend coins to make a symbol pay more until the Night is over, and every fifth level doubles it. Click Spend, or press C.");
		if (state.jackpots > 0) say("c_jackpot", 163, 144, 37, 45, 206, 140, 176, "You hit a Jackpot. Each one makes every pull pay " + Paint.number(state.toll * 100) + "% more until the Night is over, and gives you Golden Scales. The first one was easy. From now on you have to win half the debt at once.");
		if (s.did("ticket") == 0 && cheapest(state) <= state.purse) act("c_ticket", false, 526, 28, 112, 58, 366, 60, 152, "You can afford a scratch ticket. The price is next to it. Click it.");
		else if (s.did("ticket") > 0) act("c_ticket", true, 0, 0, 0, 0, 0, 0, 0, "");
		if (state.fragments > 0) say("c_fragment", 574, 2, 64, 24, 448, 34, 160, "These are Dragon Fragments. They buy Talismans in the shop. You get them for tickets, burnt candles and paid debts.");
		if (s.did("weapon") > 0) act("c_mana", true, 0, 0, 0, 0, 0, 0, 0, "");
		else if (s.charged(0)) act("c_mana", false, 6, 318, 36, 36, 6, 238, 154, "Your weapon has enough mana. Press Q. " + s.catalog.weapon(state.weapons.getFirst()).text);
		if (s.did("buy") > 0) act("c_shop", true, 0, 0, 0, 0, 0, 0, 0, "");
		else if (s.bargain()) act("c_shop", false, 490, 316, 72, 20, 420, 244, 160, "You have enough Fragments for a Talisman. It makes your wins bigger. Open the shop.");
		if (state.worn.length > 0 && s.did("buy") > 0) say("c_family", 180, 316, 276, 40, 226, 214, 188, "Buy the same Talisman again and it levels up, three levels at most. Talismans from one family make each other stronger.");
		if (s.did("door") > 0) act("c_token", true, 0, 0, 0, 0, 0, 0, 0, "");
		else if (state.tokens > 0 && state.purse >= state.doorPrice) act("c_token", false, 454, s.book().tree("minion") == 0 ? 210 : 233, 58, 20, 290, 214, 158, "You found a Token. It buys one game at a side table. Click Play.");
		if (state.heat >= 3) say("c_heat", 0, 150, 15, 116, 58, 170, 150, "Every winning line heats this up. The hotter it is, the more everything pays. A losing pull cools it down.");
	}

	private void out(Snap state)
	{
		if (state.candle >= 2)
		{
			say("c_pay", 166, 212, 308, 64, 226, 140, 188, "That was the last candle, so now you have to pay. Purse and bank count together. What's left over stays in your purse.");
			return;
		}
		say("c_bank", 172, 245, 156, 22, 166, 160, 180, "The candle is out. Coins in the bank grow " + Paint.number(state.interest * 100) + "% with every candle and still count for the debt. You can't take them out again, so keep some for tickets.");
		act("c_light", s.did("light") > 0, 332, 246, 134, 22, 306, 176, 160, "When you're done here, light the next candle.");
	}

	static double cheapest(Snap state)
	{
		double least = Double.MAX_VALUE;
		for (JsonArray ticket : state.tickets) least = Math.min(least, ticket.get(1).getAsDouble());
		return state.nextFree ? 0 : least;
	}

	private void say(String id, float x, float y, float w, float h, float left, float top, int wide, String text)
	{
		note(id, true, x, y, w, h, left, top, wide, text);
	}

	private void act(String id, boolean done, float x, float y, float w, float h, float left, float top, int wide, String text)
	{
		if (done) { if (s.unseen(id)) s.tip(id); }
		else note(id, false, x, y, w, h, left, top, wide, text);
	}

	private void note(String id, boolean button, float x, float y, float w, float h, float left, float top, int wide, String text)
	{
		if (told || !s.unseen(id)) return;
		told = true;
		s.glow(x, y, w, h);
		Paint.layer();
		int high = Paint.rows(text, wide - 16, 1) * 10 + (button ? 32 : 24);
		Paint.nine("ui/panel_paper", 48, 8, left, top, wide, high, Paint.WHITE);
		Paint.wrap(text, left + 8, top + 8, wide - 16, 1, Paint.INK, 0, false);
		float foot = top + high - (button ? 23 : 13);
		boolean skip = s.over(left + 6, top + high - 15, 40, 11);
		Paint.text("Skip tips", left + 8, top + high - 13, .67f, skip ? 0xFF8A3020 : 0xFF7A5A3C, 0, false);
		s.hit(left, top, wide, high, () -> {});
		s.hit(left + 6, top + high - 16, 40, 13, () -> s.tip(OFF));
		if (button) s.button("Got it", left + wide - 58, foot, 50, true, () -> { Noise.CLICK.play(); s.tip(id); });
	}
}
