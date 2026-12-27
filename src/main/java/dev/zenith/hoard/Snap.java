package dev.zenith.hoard;

import com.google.gson.JsonArray;

import java.util.List;
import java.util.Map;

final class Snap
{
	static final class Slip
	{
		String id;
		boolean gold, free, done, scales;
		double price, won;
		int strikes, step, boost;
		double[][] cells;

		boolean open(int cell)
		{
			return cells[cell][0] == 1;
		}

		boolean peeked(int cell)
		{
			return cells[cell][0] == 2;
		}

		int code(int cell)
		{
			return (int) cells[cell][1];
		}

		double pay(int cell)
		{
			return cells[cell][2];
		}
	}

	static final class Table
	{
		String id;
		double bet, won, prize, next, limit;
		boolean done;
		int step, pick;
		long wait, ran;
		double[] bets = {}, pay = {};
		int[] mine = {}, theirs = {}, path = {}, cells = {}, stars = {}, order = {};
	}

	static final class Lot
	{
		String kind, id;
		int bid, leader;
		boolean over;
		boolean[] still;
	}

	int prestige, stage, eyes, nights, nightsNeeded, nightsTotal, overtime;
	String phase;
	int debt, candle, notch;
	double due, owed, expected, purse, bank, interest;
	boolean canPay, asleep;
	int fell, fragments, rollPrice, slots, bonus;
	String event;
	int gold, dark, losses, tokens, gifts;
	double heat, heatCap, heatPay, heatDrop, doorPrice, mana, manaCap, luck, lastWin;
	int alias, aliasTo;
	int holsters, pulls;
	boolean used;
	String pet;
	int wheel, wheelSpins, scales, scalesEver;
	long playedMs, opensAt, falls, scratched;
	int nightFalls, nightTickets, handle;
	double biggestWin;
	boolean awarded, nextFree;
	int jackpots, rung, rush, sure;
	int deal = -1;
	String sale = "";
	double toll = .1;
	double[] jackpotAt = {};
	int[] made = {};
	long busy;
	int[] grid, lineup, asked;
	int pointed;
	long quiet;
	int[][] side;
	List<String> hosts, boons, choices, weapons, doors;
	Map<String, Integer> cost;
	boolean swapped;
	double[] worth;
	double[][] coins = {};
	JsonArray[] shop, worn, tickets;
	Slip slip;
	Lot lot;
	Table table;

	JsonArray worn(String id)
	{
		for (JsonArray held : worn) if (held.get(0).getAsString().equals(id)) return held;
		return null;
	}

	int level(int good)
	{
		return coins.length > good ? (int) coins[good][1] : 0;
	}

	boolean shopOpen()
	{
		return phase.equals("play") && slip == null && table == null || phase.equals("out") || phase.equals("fell");
	}
}
