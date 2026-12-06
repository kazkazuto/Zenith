package dev.zenith.arcade;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Block Clicker: click the block to mine it, spend blocks on better pickaxes and miners that dig for you, and climb
 * from stone up through the ores to netherite. The Casino tab gambles your blocks on a slot machine (3 to 5 reels).
 */
public final class ClickerGame implements Game {
	private record Tier(Item block, String name, double at, SoundEvent sound) {
	}

	private static final Tier[] TIERS = {
			new Tier(Items.STONE, "Stone", 0, SoundEvents.STONE_BREAK), new Tier(Items.COAL_ORE, "Coal Ore", 500, SoundEvents.STONE_BREAK),
			new Tier(Items.IRON_ORE, "Iron Ore", 5_000, SoundEvents.STONE_BREAK), new Tier(Items.GOLD_ORE, "Gold Ore", 50_000, SoundEvents.STONE_BREAK),
			new Tier(Items.REDSTONE_ORE, "Redstone Ore", 500_000, SoundEvents.STONE_BREAK), new Tier(Items.LAPIS_ORE, "Lapis Ore", 5e6, SoundEvents.STONE_BREAK),
			new Tier(Items.DIAMOND_ORE, "Diamond Ore", 5e7, SoundEvents.DEEPSLATE_BREAK), new Tier(Items.EMERALD_ORE, "Emerald Ore", 5e8, SoundEvents.DEEPSLATE_BREAK),
			new Tier(Items.ANCIENT_DEBRIS, "Ancient Debris", 5e9, SoundEvents.ANCIENT_DEBRIS_BREAK), new Tier(Items.NETHERITE_BLOCK, "Netherite Block", 5e10, SoundEvents.NETHERITE_BLOCK_BREAK),
			new Tier(Items.BEACON, "Beacon", 5e11, SoundEvents.GLASS_BREAK)};

	private record Pick(Item item, String name, double cost, double power) {
	}

	private static final Pick[] PICKS = {new Pick(Items.WOODEN_PICKAXE, "Wooden Pickaxe", 0, 1), new Pick(Items.STONE_PICKAXE, "Stone Pickaxe", 60, 3),
			new Pick(Items.IRON_PICKAXE, "Iron Pickaxe", 750, 10), new Pick(Items.GOLDEN_PICKAXE, "Golden Pickaxe", 9_000, 40),
			new Pick(Items.DIAMOND_PICKAXE, "Diamond Pickaxe", 120_000, 180), new Pick(Items.NETHERITE_PICKAXE, "Netherite Pickaxe", 2e6, 900),
			new Pick(Items.MACE, "Mace of Mining", 4e7, 6000), new Pick(Items.NETHER_STAR, "Star Pick", 1e9, 50000)};

	private record Miner(String id, Item icon, String name, double cost, double bps) {
	}

	private static final Miner[] MINERS = {
			new Miner("villager", Items.EMERALD, "Villager Miner", 15, 0.2), new Miner("golem", Items.IRON_BLOCK, "Iron Golem", 120, 1.5),
			new Miner("cart", Items.MINECART, "Minecart Drill", 1_300, 10), new Miner("tnt", Items.TNT, "TNT Blaster", 14_000, 60),
			new Miner("piston", Items.STICKY_PISTON, "Piston Quarry", 150_000, 340), new Miner("beacon", Items.BEACON, "Beacon Miner", 1.6e6, 1900),
			new Miner("wither", Items.NETHER_STAR, "Wither Driller", 2e7, 11000), new Miner("warden", Items.SCULK_CATALYST, "Warden Quarry", 3.3e8, 70000),
			new Miner("dragon", Items.DRAGON_HEAD, "Dragon Forge", 5e9, 450000)};

	private final ArcadeData.Clicker d = ArcadeData.get().clicker;
	private final Fx.Particles fx = new Fx.Particles();
	private final Fx.Shake shake = new Fx.Shake();
	private float squash, shopScroll, goldX = -1, goldY, goldT, frenzy, saveIn = 10, welcome;
	private double welcomeAmount;
	private int buyAmount = 1;
	private boolean casino;
	private final Casino slots = new Casino(this);
	private final List<int[]> buttons = new ArrayList<>();
	private int bx, by, bsize;

	public ClickerGame() {
		long now = System.currentTimeMillis();
		if (d.lastSeen > 0) {
			double away = Math.min(4 * 3600, (now - d.lastSeen) / 1000.0);
			if (away > 30) {
				welcomeAmount = bps() * away * 0.5;
				add(welcomeAmount);
				welcome = 6;
			}
		}
		d.lastSeen = now;
	}

	@Override
	public String title() {
		return casino ? "Block Casino" : "Block Clicker";
	}

	double blocks() {
		return d.blocks;
	}

	void add(double v) {
		d.blocks += v;
		if (v > 0) d.total += v;
	}

	void spend(double v) {
		d.blocks -= v;
	}

	ArcadeData.Clicker data() {
		return d;
	}

	private int tier() {
		int t = 0;
		for (int i = 0; i < TIERS.length; i++) if (d.total >= TIERS[i].at) t = i;
		return t;
	}

	private double clickPower() {
		return PICKS[Math.min(d.pick, PICKS.length - 1)].power * (1 + tier() * 0.5) * (frenzy > 0 ? 7 : 1) + bps() * 0.02;
	}

	double bps() {
		double b = 0;
		for (Miner m : MINERS) b += d.owned.getOrDefault(m.id, 0) * m.bps;
		return b * (1 + tier() * 0.1) * (frenzy > 0 ? 7 : 1);
	}

	private double cost(Miner m, int owned, int n) {
		double c = 0;
		for (int i = 0; i < n; i++) c += m.cost * Math.pow(1.15, owned + i);
		return c;
	}

	private int maxBuy(Miner m) {
		int owned = d.owned.getOrDefault(m.id, 0), n = 0;
		double left = d.blocks;
		while (n < 1000) {
			double c = m.cost * Math.pow(1.15, owned + n);
			if (c > left) break;
			left -= c;
			n++;
		}
		return n;
	}

	@Override
	public void render(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, float dt) {
		add(bps() * dt);
		frenzy = Math.max(0, frenzy - dt);
		if ((saveIn -= dt) <= 0) {
			saveIn = 10;
			d.lastSeen = System.currentTimeMillis();
			ArcadeData.save();
		}
		int tr = tier();
		if (lastTier >= 0 && tr > lastTier) tierUp();
		lastTier = tr;
		buttons.clear();
		// tabs
		tab(g, x + w - 168, y + 4, 78, "Mine", !casino, 1);
		tab(g, x + w - 86, y + 4, 78, "Casino", casino, 2);
		// header: blocks
		Fx.rainbowText(g, Fx.num(Math.floor(d.blocks)) + " blocks", x + (casino ? w / 2f : w * 0.3f), y + 8, 2.2f, false);
		Fx.text(g, Fx.num(bps()) + " per second" + (frenzy > 0 ? "  ·  FRENZY x7 " + (int) Math.ceil(frenzy) + "s" : ""), x + (casino ? w / 2f : w * 0.3f), y + 30, 1f, frenzy > 0 ? Fx.rgb(0.3f) : 0xFFB0B0C8, 0, true);
		if (casino) {
			slots.render(g, x, y + 44, w, h - 44, mx, my, dt);
			fx.draw(g, dt);
			return;
		}
		float[] s = shake.offset(dt);
		// the block
		Tier t = TIERS[tier()];
		bsize = Math.min(150, Math.min(w / 3, h - 120));
		bx = x + Math.round(w * 0.3f) - bsize / 2 + Math.round(s[0]);
		by = y + 52 + Math.round(s[1]);
		squash = Math.max(0, squash - dt * 6);
		float pulse = 1 + 0.03f * (float) Math.sin(Fx.time() * 2);
		float over = mx >= bx && mx < bx + bsize && my >= by && my < by + bsize ? 1.05f : 1f;
		float sc = bsize / 16f * pulse * over * (1 - squash * 0.12f);
		// glow ring
		for (int k = 6; k >= 1; k--) Draw.round(g, bx + bsize / 2 - bsize / 2 - k * 4, by + bsize / 2 - bsize / 2 - k * 4, bsize + k * 8, bsize + k * 8, bsize / 2 + k * 4, Anim.withAlpha(Fx.rgb(k * 0.05f), 0.035f));
		Fx.item(g, new ItemStack(t.block), bx + bsize / 2f - 8 * sc, by + bsize / 2f - 8 * sc, sc);
		Fx.text(g, t.name, bx + bsize / 2f, by + bsize + 6, 1.2f, 0xFFFFFFFF, 0, true);
		if (tier() < TIERS.length - 1) {
			double next = TIERS[tier() + 1].at, prev = t.at;
			float p = (float) Math.min(1, (d.total - prev) / (next - prev));
			int pw = bsize;
			Draw.round(g, bx, by + bsize + 20, pw, 6, 3, 0xFF22222E);
			for (int i = 0; i < Math.round(pw * p); i += 2) Draw.rect(g, bx + i, by + bsize + 20, 2, 6, Fx.rgb(i / (float) pw));
			Fx.text(g, "Next: " + TIERS[tier() + 1].name + " at " + Fx.num(next) + " mined", bx + bsize / 2f, by + bsize + 30, 0.75f, 0xFFA0A0B4, 0, false);
		}
		Fx.text(g, "+" + Fx.num(clickPower()) + " per click", bx + bsize / 2f, by + bsize + 42, 0.85f, 0xFFFFD34D, 0, false);
		// golden ore event
		if (goldX < 0 && Fx.RANDOM.nextFloat() < dt / 90f) {
			goldX = 0.05f + Fx.RANDOM.nextFloat() * 0.5f;
			goldY = 0.25f + Fx.RANDOM.nextFloat() * 0.5f;
			goldT = 12;
		}
		if (goldX >= 0) {
			goldT -= dt;
			if (goldT <= 0) goldX = -1;
			else {
				float gs = 2f + 0.3f * (float) Math.sin(Fx.time() * 5);
				int gx = x + Math.round(goldX * w), gy = y + Math.round(goldY * h);
				Draw.round(g, gx - 10, gy - 10, 52, 52, 26, Anim.withAlpha(0xFFFFD34D, 0.25f));
				Fx.item(g, new ItemStack(Items.RAW_GOLD_BLOCK), gx, gy, gs);
				buttons.add(new int[]{gx, gy, 32, 32, 900});
			}
		}
		shop(g, x + Math.round(w * 0.58f), y + 44, Math.round(w * 0.4f), h - 50, mx, my);
		fx.draw(g, dt);
		if (welcome > 0) {
			welcome -= dt;
			Fx.text(g, "Welcome back! Your miners dug " + Fx.num(welcomeAmount) + " while you were away", x + w * 0.3f, y + h - 16, 0.9f, Fx.rgb(0.1f), 0, true);
		}
	}

	private void tab(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean on, int code) {
		if (on) Fx.rgbBox(g, x, y, w, 16, 0xFF2A2A40, 0, 1);
		else Draw.round(g, x, y, w, 16, 3, 0xFF1C1C28);
		Fx.text(g, label, x + w / 2f, y + 4, 1f, on ? 0xFFFFFFFF : 0xFF9090A0, 0, false);
		buttons.add(new int[]{x, y, w, 16, 800 + code});
	}

	private void shop(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		Fx.text(g, "SHOP", x, y, 1.3f, 0xFFFFFFFF, -1, true);
		int[] amounts = {1, 10, 100, 0};
		for (int i = 0; i < 4; i++) {
			int ax = x + w - (4 - i) * 30;
			boolean on = buyAmount == amounts[i];
			Draw.round(g, ax, y - 2, 28, 13, 3, on ? 0xFF4A3AA0 : 0xFF22222E);
			Fx.text(g, amounts[i] == 0 ? "Max" : "x" + amounts[i], ax + 14, y + 1, 0.8f, 0xFFFFFFFF, 0, false);
			buttons.add(new int[]{ax, y - 2, 28, 13, 700 + i});
		}
		int rowH = 30, top = y + 16;
		g.enableScissor(x - 2, top, x + w + 2, y + h);
		int ry = top - Math.round(shopScroll);
		// next pickaxe
		if (d.pick + 1 < PICKS.length) {
			Pick p = PICKS[d.pick + 1];
			ry = row(g, x, ry, w, rowH, new ItemStack(p.item), p.name, "Clicks x" + Fx.num(p.power) + " (now " + Fx.num(PICKS[d.pick].power) + ")", p.cost, -1, 600, mx, my);
		}
		for (int i = 0; i < MINERS.length; i++) {
			Miner m = MINERS[i];
			int owned = d.owned.getOrDefault(m.id, 0);
			boolean hidden = i > 0 && d.owned.getOrDefault(MINERS[i - 1].id, 0) == 0 && d.total < m.cost * 0.5;
			if (hidden) {
				ry = row(g, x, ry, w, rowH, new ItemStack(Items.BARRIER), "???", "Keep mining to discover", m.cost, -2, -1, mx, my);
				break;
			}
			int n = buyAmount == 0 ? Math.max(1, maxBuy(m)) : buyAmount;
			ry = row(g, x, ry, w, rowH, new ItemStack(m.icon), m.name, Fx.num(m.bps) + "/s each  ·  makes " + Fx.num(owned * m.bps) + "/s", cost(m, owned, n), owned, i, mx, my);
		}
		g.disableScissor();
		int content = ry + Math.round(shopScroll) - top;
		shopMax = Math.max(0, content - (h - 16));
	}

	private float shopMax;

	private int row(GuiGraphicsExtractor g, int x, int y, int w, int h, ItemStack icon, String name, String desc, double cost, int owned, int code, int mx, int my) {
		boolean afford = d.blocks >= cost && code >= 0;
		boolean over = mx >= x && mx < x + w && my >= y && my < y + h - 3 && code >= 0;
		Draw.round(g, x, y, w, h - 3, 4, over ? (afford ? 0xFF2E2E48 : 0xFF26262E) : 0xFF1C1C28);
		if (afford) for (int i = 0; i < w; i += 3) Draw.rect(g, x + i, y + h - 4, 3, 1, Fx.rgb(i / (float) w + code * 0.1f));
		Fx.item(g, icon, x + 4, y + 4, 1.3f);
		Fx.text(g, name, x + 30, y + 4, 1f, afford ? 0xFFFFFFFF : 0xFF8A8A9A, -1, false);
		Fx.text(g, desc, x + 30, y + 15, 0.7f, 0xFF8A8AA0, -1, false);
		Fx.text(g, Fx.num(Math.ceil(cost)), x + w - 6, y + 4, 1f, afford ? 0xFFFFD34D : 0xFFA05050, 1, false);
		if (owned >= 0) Fx.text(g, String.valueOf(owned), x + w - 6, y + 15, 0.9f, 0xFF6A6AFF, 1, false);
		if (code >= 0) buttons.add(new int[]{x, y, w, h - 3, code});
		return y + h;
	}

	@Override
	public boolean click(double mx, double my, int button) {
		for (int[] b : new ArrayList<>(buttons)) {
			if (mx < b[0] || mx >= b[0] + b[2] || my < b[1] || my >= b[1] + b[3]) continue;
			int code = b[4];
			if (code == 801 || code == 802) {
				casino = code == 802;
				Fx.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.3f, 0.5f);
				return true;
			}
			if (casino) break;
			if (code == 900) {
				goldX = -1;
				frenzy = 30;
				Fx.sound(SoundEvents.PLAYER_LEVELUP, 1.2f, 0.8f);
				fx.burst(b[0] + 16, b[1] + 16, 60, 0xFFFFD34D, 160, 3);
				fx.text(b[0] + 16, b[1] - 6, "FRENZY x7!", 0);
				return true;
			}
			if (code >= 700 && code < 704) {
				buyAmount = new int[]{1, 10, 100, 0}[code - 700];
				return true;
			}
			if (code == 600) {
				Pick p = PICKS[d.pick + 1];
				if (d.blocks >= p.cost) {
					spend(p.cost);
					d.pick++;
					Fx.sound(SoundEvents.ARMOR_EQUIP_IRON.value(), 1f, 0.8f);
					fx.burst((float) mx, (float) my, 30, 0, 90, 3);
				} else Fx.sound(SoundEvents.VILLAGER_NO, 1f, 0.4f);
				return true;
			}
			if (code >= 0 && code < MINERS.length) {
				Miner m = MINERS[code];
				int owned = d.owned.getOrDefault(m.id, 0);
				int n = buyAmount == 0 ? maxBuy(m) : buyAmount;
				double c = cost(m, owned, Math.max(1, n));
				if (n > 0 && d.blocks >= c) {
					spend(c);
					d.owned.put(m.id, owned + n);
					Fx.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f + code * 0.08f, 0.6f);
					fx.burst((float) mx, (float) my, 16, 0, 70, 2);
				} else Fx.sound(SoundEvents.VILLAGER_NO, 1f, 0.4f);
				return true;
			}
		}
		if (casino) return slots.click(mx, my, button);
		if (mx >= bx && mx < bx + bsize && my >= by && my < by + bsize) {
			double v = clickPower();
			add(v);
			d.clicks++;
			squash = 1;
			shake.kick(1.5f);
			Fx.sound(TIERS[tier()].sound, 0.9f + Fx.RANDOM.nextFloat() * 0.3f, 0.5f);
			fx.burst((float) mx, (float) my, 8, 0xFF8A8A8A, 70, 3);
			fx.burst((float) mx, (float) my, 3, 0, 50, 2);
			fx.text((float) mx, (float) my - 8, "+" + Fx.num(v), 0);
			return true;
		}
		return false;
	}

	private int lastTier = -1;

	private void tierUp() {
		Fx.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
		fx.burst(bx + bsize / 2f, by + bsize / 2f, 80, 0, 200, 3);
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		if (casino) return slots.scroll(amount);
		shopScroll = (float) Math.max(0, Math.min(shopMax, shopScroll - amount * 24));
		return true;
	}

	@Override
	public boolean key(int key) {
		if (casino) return slots.key(key);
		return false;
	}

	@Override
	public void close() {
		d.lastSeen = System.currentTimeMillis();
		ArcadeData.save();
	}

	Fx.Particles fx() {
		return fx;
	}
}
