package dev.zenith.feature.mining;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How much powder you've earned. Rift Powder is told exactly in chat. Ender and Void Powder are only told by the Heart
 * of the Dragon menu, so between two looks at it the blocks you mine are counted, and each look corrects what a block
 * is worth. Saved as config/zenith/powder.json. Worked out by imfear for Eclipse.
 */
final class PowderBook {
	enum Dust {
		ENDER("Ender"), VOID("Void"), RIFT("Rift");

		final String label;

		Dust(String label) {
			this.label = label;
		}
	}

	enum Stone {
		END_STONE(Dust.ENDER, 16.4, Blocks.END_STONE),
		OBSIDIAN(Dust.ENDER, 41.2, Blocks.OBSIDIAN),
		CRYING_OBSIDIAN(Dust.VOID, 139, Blocks.CRYING_OBSIDIAN),
		AMETHYST(Dust.VOID, 0, Blocks.AMETHYST_BLOCK, Blocks.BUDDING_AMETHYST);

		final Dust dust;
		final double usual;
		private final List<Block> blocks;

		Stone(Dust dust, double usual, Block... blocks) {
			this.dust = dust;
			this.usual = usual;
			this.blocks = List.of(blocks);
		}

		static Stone of(BlockState state) {
			for (Stone s : values()) if (s.blocks.contains(state.getBlock())) return s;
			return null;
		}
	}

	/** Blocks mined before a look teaches anything, the share of them that must be one kind, and the most a kind's past counts for. */
	private static final int ENOUGH = 64, MOST = 5000;
	private static final double MOSTLY = .9;
	private static final int USUAL_BUFF = 24;

	static final class Balance {
		/** What the menu last said; -1 before the first look. */
		long known = -1;
		int buff = USUAL_BUFF;
		double lifetime;
		transient double session;
		/** Counted since the last look: told exactly, and worked out from blocks. */
		double told, guessed;
		transient boolean read;
	}

	static final class Pay {
		double each, sample;
		int buff = USUAL_BUFF;
		transient double mined;
	}

	Map<Dust, Balance> balances = new EnumMap<>(Dust.class);
	Map<Stone, Pay> pays = new EnumMap<>(Stone.class);

	/** Fills in whatever a saved file doesn't have. */
	PowderBook ready() {
		if (balances == null) balances = new EnumMap<>(Dust.class);
		if (pays == null) pays = new EnumMap<>(Stone.class);
		for (Dust d : Dust.values()) balances.computeIfAbsent(d, x -> new Balance());
		for (Stone s : Stone.values()) pays.computeIfAbsent(s, x -> {
			Pay p = new Pay();
			p.each = s.usual;
			return p;
		});
		return this;
	}

	private void add(Dust dust, double amount) {
		Balance b = balances.get(dust);
		b.session += amount;
		b.lifetime = Math.max(0, b.lifetime + amount);
	}

	/** An amount the server said. */
	void told(Dust dust, long amount) {
		balances.get(dust).told += amount;
		add(dust, amount);
	}

	/** A block broken; {@code times} is 2 under Void Infusion. */
	void mined(Stone stone, int times) {
		pays.get(stone).mined += times;
		double worth = worth(stone) * times;
		balances.get(stone.dust).guessed += worth;
		add(stone.dust, worth);
	}

	double worth(Stone stone) {
		Pay p = pays.get(stone);
		return p.each * (100 + balances.get(stone.dust).buff) / (100 + p.buff);
	}

	void buff(Dust dust, int percent) {
		balances.get(dust).buff = percent;
	}

	long session(Dust dust) {
		return Math.max(0, Math.round(balances.get(dust).session));
	}

	long lifetime(Dust dust) {
		return Math.round(balances.get(dust).lifetime);
	}

	void restart() {
		for (Balance b : balances.values()) b.session = 0;
	}

	/** The menu's own total: puts right what was guessed since the last look, and learns from it. */
	boolean look(Dust dust, long amount) {
		Balance b = balances.get(dust);
		double blocks = 0;
		Stone main = null;
		for (Stone s : Stone.values()) {
			if (s.dust != dust) continue;
			double mined = pays.get(s).mined;
			blocks += mined;
			if (main == null || mined > pays.get(main).mined) main = s;
		}
		if (b.known == amount && b.told == 0 && blocks == 0) {
			b.read = true;
			return false;
		}
		// Less than before means some was spent, and a first look has nothing to compare with: the guess stands.
		if (b.read && amount >= b.known) {
			double earned = amount - b.known - b.told;
			if (main != null) {
				Pay p = pays.get(main);
				double each = (earned - (b.guessed - p.mined * worth(main))) / Math.max(1, p.mined);
				boolean believable = earned <= 2 * b.guessed || p.sample == 0;
				if (p.mined >= ENOUGH && p.mined >= MOSTLY * blocks && each > 0 && believable) {
					p.each = (worth(main) * p.sample + each * p.mined) / (p.sample + p.mined);
					p.buff = b.buff;
					p.sample = Math.min(MOST, p.sample + p.mined);
					add(dust, earned - b.guessed);
				} else if (earned >= 0 && earned <= 2 * b.guessed) add(dust, earned - b.guessed);
			}
		}
		b.known = amount;
		b.read = true;
		b.told = b.guessed = 0;
		for (Stone s : Stone.values()) if (s.dust == dust) pays.get(s).mined = 0;
		return true;
	}
}
