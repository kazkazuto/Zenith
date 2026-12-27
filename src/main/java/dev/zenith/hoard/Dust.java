package dev.zenith.hoard;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

final class Dust
{
	private static final int MOST = 170;
	private static final String COIN = "coin";
	private static final Random RANDOM = new Random();

	private static final class Bit
	{
		String sprite;
		int size, color;
		float x, y, dx, dy, weight, turn, spin, scale, age, life;
	}

	private final List<Bit> bits = new ArrayList<>();
	private float step;

	private Bit add(String sprite, int size, float x, float y, float dx, float dy, float weight, float scale, float life, int color)
	{
		if (bits.size() >= MOST) bits.removeFirst();
		Bit bit = new Bit();
		bit.sprite = sprite;
		bit.size = size;
		bit.x = x;
		bit.y = y;
		bit.dx = dx;
		bit.dy = dy;
		bit.weight = weight;
		bit.scale = scale;
		bit.life = life;
		bit.color = color;
		bit.turn = RANDOM.nextFloat() * 6.28f;
		bit.spin = (RANDOM.nextFloat() - .5f) * 14;
		bits.add(bit);
		return bit;
	}

	private static float around(float spread)
	{
		return (RANDOM.nextFloat() - .5f) * 2 * spread;
	}

	boolean chance(float perSecond)
	{
		return RANDOM.nextFloat() < perSecond * step;
	}

	void coins(float x, float y, int count, float force)
	{
		for (int i = 0; i < count; i++) add(COIN, 10, x + around(60), y + around(4), around(force * .9f), -force * (.5f + RANDOM.nextFloat() * .7f), 420, 1, 1.5f, Paint.WHITE);
	}

	void sparks(float x, float y, int count, float force, int color)
	{
		for (int i = 0; i < count; i++) add(null, 1, x, y, around(force), around(force), 40, 1 + RANDOM.nextFloat() * 1.4f, .35f + RANDOM.nextFloat() * .4f, color);
	}

	void crumbs(float x, float y, int count, int color)
	{
		for (int i = 0; i < count; i++) add("ticket/crumb_" + RANDOM.nextInt(6), 6, x + around(4), y + around(4), around(45), -10 - RANDOM.nextFloat() * 50, 330, .8f + RANDOM.nextFloat() * .5f, .8f, color);
	}

	void embers(float x, float y, float width, float perSecond, int color)
	{
		if (chance(perSecond)) add(null, 1, x + RANDOM.nextFloat() * width, y + around(6), around(8), -14 - RANDOM.nextFloat() * 24, -6, 1 + RANDOM.nextFloat(), 1.6f, color).spin = 0;
	}

	void pay(float x, float y, float toX, float toY)
	{
		float life = .5f + RANDOM.nextFloat() * .15f;
		add(COIN, 10, x + around(50), y + around(12), 0, 0, 0, 1, life, Paint.WHITE);
		Bit bit = bits.getLast();
		bit.dx = (toX - bit.x) / life;
		bit.dy = (toY - bit.y) / life - 210 * life;
		bit.weight = 420;
	}

	void fly(String sprite, int size, float x, float y, float toX, float toY, float scale)
	{
		Bit bit = add(sprite, size, x + around(30), y + around(6), 0, 0, 420, scale, .6f, Paint.WHITE);
		bit.dx = (toX - bit.x) / bit.life;
		bit.dy = (toY - bit.y) / bit.life - 210 * bit.life;
		bit.spin = 0;
		bit.turn = 0;
	}

	void draw(float dt)
	{
		step = dt;
		for (int i = bits.size() - 1; i >= 0; i--)
		{
			Bit bit = bits.get(i);
			bit.age += dt;
			if (bit.age >= bit.life || bit.y > 380)
			{
				bits.remove(i);
				continue;
			}
			bit.dy += bit.weight * dt;
			bit.x += bit.dx * dt;
			bit.y += bit.dy * dt;
			if (bit.sprite != COIN) bit.turn += bit.spin * dt;
			float left = 1 - bit.age / bit.life;
			int color = Paint.alpha(bit.color, Math.min(1, left * 2.5f));
			if (bit.sprite == null) Paint.rect(bit.x - bit.scale / 2, bit.y - bit.scale / 2, bit.scale, bit.scale, color);
			else if (bit.sprite == COIN) Paint.image("fx/coin_" + (int) (bit.age * 16 + bit.turn) % 6, Paint.snap(bit.x - 5), Paint.snap(bit.y - 5), 10, 10, color);
			else Paint.sprite(bit.sprite, bit.x, bit.y, bit.size, bit.size, bit.scale, bit.scale, bit.turn, color);
		}
	}
}
