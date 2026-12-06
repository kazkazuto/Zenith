package dev.zenith.arcade;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Garden Defense: a lane defense game. Collect falling suns, spend them on blocky plants (shooters, frost and fire
 * shooters, sun blooms, nut walls, potato mines, TNT berries) and stop the mobs walking across the lawn to your house.
 */
public final class GardenGame implements Game {
	private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("zenith", "textures/arcade/garden.png");
	private static final int ROWS = 5, COLS = 9;

	enum P {
		SUNBLOOM("Sun Bloom", 50, 7.5f, 300, 1, "Makes suns"), PEA("Pea Sprout", 100, 7.5f, 300, 2, "Shoots peas"),
		NUT("Nut Wall", 50, 30, 4000, 8, "Blocks mobs for ages"), POTATO("Potato Mine", 25, 30, 300, 7, "Arms, then blows up a mob"),
		FROST("Frost Sprout", 175, 7.5f, 300, 3, "Peas that slow mobs"), TWIN("Twin Sprout", 200, 7.5f, 300, 5, "Two peas at a time"),
		TNT("TNT Berry", 150, 50, 9999, 11, "Blows up everything nearby"), BLAZE("Blaze Sprout", 225, 7.5f, 300, 4, "Fire peas, splash damage");
		final String name, blurb;
		final int cost, hp, sprite;
		final float cooldown;

		P(String name, int cost, float cooldown, int hp, int sprite, String blurb) {
			this.name = name;
			this.cost = cost;
			this.cooldown = cooldown;
			this.hp = hp;
			this.sprite = sprite;
			this.blurb = blurb;
		}
	}

	enum Z {
		ZOMBIE("zombie/zombie", 200, 0, 0.22f, 1f), CAP("zombie/zombie", 200, 370, 0.22f, 1f), HUSK("zombie/husk", 380, 0, 0.21f, 1.05f),
		BABY("zombie/zombie", 160, 0, 0.42f, 0.62f), IRON("zombie/zombie", 200, 1100, 0.2f, 1f), DROWNED("zombie/drowned", 300, 0, 0.3f, 1f),
		BRUTE("zombie/husk", 1400, 300, 0.16f, 1.35f);
		final String tex;
		final int hp, armor;
		final float speed, size;

		Z(String tex, int hp, int armor, float speed, float size) {
			this.tex = tex;
			this.hp = hp;
			this.armor = armor;
			this.speed = speed;
			this.size = size;
		}
	}

	private static final class Plant {
		P type;
		int row, col;
		float hp, timer, recoil, armed, hurt, born;
	}

	private static final class Mob {
		Z type;
		int row;
		float x, hp, armor, slow, hurt, walk, eatTimer, dying = -1;
		boolean eating;
	}

	private static final class Shot {
		int row, kind; // 0 pea, 1 frost, 2 fire
		float x;
	}

	private static final class Sun {
		float x, y, ty, life, vy, collect = -1, sx, sy;
		boolean fromSky;
	}

	private final List<Plant> plants = new ArrayList<>();
	private final List<Mob> mobs = new ArrayList<>();
	private final List<Shot> shots = new ArrayList<>();
	private final List<Sun> suns = new ArrayList<>();
	private final float[] cooldowns = new float[P.values().length];
	private final boolean[] mowers = new boolean[ROWS];
	private final float[] mowerX = new float[ROWS];
	private final Fx.Particles fx = new Fx.Particles();
	private final Fx.Shake shake = new Fx.Shake();
	private int sun = 150, level, selected = -1, waveSpawned, waveTotal, killed;
	private boolean shovel, endless, paused, started, over, won, hugeWarned;
	private float time, skySun = 6, spawnTimer, banner, bannerTime;
	private String bannerText = "";
	private int ox, oy, cell, barY, cardW;
	private long endlessScore;
	private final List<int[]> buttons = new ArrayList<>();

	public GardenGame() {
		level = Math.max(1, ArcadeData.get().gardenLevel);
	}

	@Override
	public String title() {
		return "Garden Defense  ·  " + (endless ? "Endless · " + endlessScore : "Level " + level);
	}

	private List<P> unlocked() {
		List<P> out = new ArrayList<>();
		P[] order = {P.SUNBLOOM, P.PEA, P.NUT, P.POTATO, P.FROST, P.TWIN, P.TNT, P.BLAZE};
		int n = endless ? order.length : Math.min(order.length, 1 + level);
		for (int i = 0; i < n; i++) out.add(order[i]);
		return out;
	}

	private void begin(boolean endless) {
		this.endless = endless;
		plants.clear();
		mobs.clear();
		shots.clear();
		suns.clear();
		fx.clear();
		sun = 150;
		for (int i = 0; i < ROWS; i++) {
			mowers[i] = true;
			mowerX[i] = -0.7f;
		}
		java.util.Arrays.fill(cooldowns, 0);
		cooldowns[P.POTATO.ordinal()] = 0;
		time = 0;
		skySun = 5;
		spawnTimer = endless ? 15 : 20;
		waveSpawned = 0;
		killed = 0;
		waveTotal = endless ? Integer.MAX_VALUE : 8 + level * 4;
		endlessScore = 0;
		started = true;
		over = won = false;
		hugeWarned = false;
		selected = -1;
		shovel = false;
		say(endless ? "ENDLESS" : "LEVEL " + level, 2.5f);
		Fx.sound(SoundEvents.ZOMBIE_AMBIENT, 0.8f, 0.6f);
	}

	private void say(String text, float t) {
		bannerText = text;
		banner = t;
		bannerTime = 0;
	}

	// ------------------------------------------------------------------ update

	private void update(float dt) {
		time += dt;
		for (int i = 0; i < cooldowns.length; i++) cooldowns[i] = Math.max(0, cooldowns[i] - dt);
		// suns from the sky
		if ((skySun -= dt) <= 0) {
			skySun = 9 + Fx.RANDOM.nextFloat() * 4;
			Sun s = new Sun();
			s.x = 0.5f + Fx.RANDOM.nextFloat() * (COLS - 1);
			s.y = -1;
			s.ty = 0.6f + Fx.RANDOM.nextFloat() * (ROWS - 1.2f);
			s.fromSky = true;
			s.life = 10;
			suns.add(s);
		}
		spawn(dt);
		// plants
		for (Plant p : plants) {
			p.born += dt;
			p.recoil = Math.max(0, p.recoil - dt * 6);
			p.hurt = Math.max(0, p.hurt - dt * 4);
			switch (p.type) {
				case SUNBLOOM -> {
					if ((p.timer -= dt) <= 0) {
						p.timer = 20;
						Sun s = new Sun();
						s.x = p.col + 0.5f + (Fx.RANDOM.nextFloat() - 0.5f) * 0.4f;
						s.y = p.row + 0.3f;
						s.ty = p.row + 0.75f;
						s.vy = -2.2f;
						s.life = 9;
						suns.add(s);
						p.recoil = 1;
					}
				}
				case PEA, FROST, TWIN, BLAZE -> {
					boolean target = false;
					for (Mob m : mobs) if (m.row == p.row && m.dying < 0 && m.x > p.col - 0.2f && m.x < COLS + 0.3f) target = true;
					if (target && (p.timer -= dt) <= 0) {
						p.timer = 1.45f;
						fire(p, 0);
						if (p.type == P.TWIN) fireLater.add(new float[]{0.17f, plants.indexOf(p)});
					}
				}
				case POTATO -> {
					if (p.armed < 1) {
						p.armed += dt / 13f;
						if (p.armed >= 1) Fx.sound(SoundEvents.GRAVEL_BREAK, 1.2f, 0.6f);
					} else for (Mob m : mobs)
						if (m.row == p.row && m.dying < 0 && m.x < p.col + 0.9f && m.x > p.col - 0.3f) {
							explode(p.col + 0.5f, p.row + 0.5f, 0.9f, 1800, true);
							p.hp = 0;
							break;
						}
				}
				case TNT -> {
					p.armed += dt;
					if (p.armed >= 1.1f) {
						explode(p.col + 0.5f, p.row + 0.5f, 1.6f, 1800, false);
						p.hp = 0;
					}
				}
				default -> {
				}
			}
		}
		for (Iterator<float[]> it = fireLater.iterator(); it.hasNext(); ) {
			float[] f = it.next();
			if ((f[0] -= dt) <= 0) {
				int i = (int) f[1];
				if (i >= 0 && i < plants.size()) fire(plants.get(i), 0);
				it.remove();
			}
		}
		plants.removeIf(p -> p.hp <= 0);
		// shots
		for (Iterator<Shot> it = shots.iterator(); it.hasNext(); ) {
			Shot s = it.next();
			s.x += dt * 6.5f;
			if (s.x > COLS + 1) {
				it.remove();
				continue;
			}
			Mob hit = null;
			for (Mob m : mobs) if (m.row == s.row && m.dying < 0 && s.x > m.x + 0.1f && s.x < m.x + 0.7f && (hit == null || m.x < hit.x)) hit = m;
			if (hit != null) {
				int dmg = s.kind == 2 ? 40 : 20;
				damage(hit, dmg);
				if (s.kind == 1) hit.slow = 4;
				if (s.kind == 2) {
					hit.slow = 0;
					for (Mob o : mobs) if (o != hit && o.row == s.row && Math.abs(o.x - hit.x) < 1 && o.dying < 0) damage(o, 13);
				}
				int[] cols = {0xFF7ED957, 0xFF9FDCFF, 0xFFFF8A2A};
				fx.burst(px(s.x), py(s.row + 0.4f), 6, cols[s.kind], 50, 2);
				Fx.sound(s.kind == 1 ? SoundEvents.GLASS_BREAK : s.kind == 2 ? SoundEvents.FIRECHARGE_USE : SoundEvents.STONE_HIT, s.kind == 1 ? 1.8f : 1.4f + Fx.RANDOM.nextFloat() * 0.3f, 0.25f);
				it.remove();
			}
		}
		// mobs
		for (Mob m : mobs) {
			m.hurt = Math.max(0, m.hurt - dt * 5);
			if (m.dying >= 0) {
				m.dying += dt;
				continue;
			}
			m.slow = Math.max(0, m.slow - dt);
			float sp = m.type.speed * (m.slow > 0 ? 0.5f : 1f);
			Plant eat = null;
			for (Plant p : plants) {
				if (p.row != m.row || m.x >= p.col + 0.75f || m.x <= p.col - 0.15f) continue;
				if (p.type == P.POTATO && p.armed >= 1) continue;
				eat = p;
			}
			m.eating = eat != null;
			if (eat != null) {
				eat.hp -= dt * 100 * (m.slow > 0 ? 0.5f : 1f) * (m.type == Z.BRUTE ? 3 : 1);
				eat.hurt = 1;
				if ((m.eatTimer -= dt) <= 0) {
					m.eatTimer = 0.45f;
					Fx.sound(SoundEvents.GENERIC_EAT.value(), 0.8f + Fx.RANDOM.nextFloat() * 0.3f, 0.35f);
				}
				if (eat.hp <= 0) Fx.sound(SoundEvents.ITEM_PICKUP, 0.6f, 0.6f);
			} else {
				m.x -= sp * dt;
				m.walk += dt * sp * 14;
			}
			if (m.x < -0.35f) {
				if (mowers[m.row]) {
					mowers[m.row] = false;
					mowerRun[m.row] = true;
					Fx.sound(SoundEvents.CHAIN_PLACE, 0.6f, 0.9f);
				} else if (m.x < -0.9f && !over) lose();
			}
		}
		for (int r = 0; r < ROWS; r++) {
			if (!mowerRun[r]) continue;
			mowerX[r] += dt * 7;
			for (Mob m : mobs) if (m.row == r && m.dying < 0 && Math.abs(m.x - mowerX[r]) < 0.6f) {
				m.hp = 0;
				m.dying = 0;
				killed++;
				fx.burst(px(m.x + 0.4f), py(r + 0.5f), 12, 0xFF5A8A3A, 80, 3);
			}
			if (mowerX[r] > COLS + 1) mowerRun[r] = false;
		}
		mobs.removeIf(m -> m.dying > 0.8f);
		plants.removeIf(p -> p.hp <= 0);
		// suns
		for (Iterator<Sun> it = suns.iterator(); it.hasNext(); ) {
			Sun s = it.next();
			if (s.collect >= 0) {
				s.collect += dt * 2.2f;
				if (s.collect >= 1) {
					sun += 25;
					it.remove();
				}
				continue;
			}
			if (s.fromSky) s.y = Math.min(s.ty, s.y + dt * 0.9f);
			else {
				s.vy += dt * 7;
				s.y = Math.min(s.ty, s.y + s.vy * dt);
			}
			if ((s.life -= dt) <= 0) it.remove();
		}
		// end of level
		if (!endless && waveSpawned >= waveTotal && mobs.isEmpty() && !won && !over) win();
	}

	private final boolean[] mowerRun = new boolean[ROWS];
	private final List<float[]> fireLater = new ArrayList<>();

	private void fire(Plant p, int ignored) {
		Shot s = new Shot();
		s.row = p.row;
		s.x = p.col + 0.85f;
		s.kind = p.type == P.FROST ? 1 : p.type == P.BLAZE ? 2 : 0;
		shots.add(s);
		p.recoil = 1;
		Fx.sound(SoundEvents.DISPENSER_LAUNCH, 1.6f + Fx.RANDOM.nextFloat() * 0.2f, 0.18f);
	}

	private void damage(Mob m, float dmg) {
		if (m.armor > 0) {
			m.armor -= dmg;
			if (m.armor <= 0) {
				Fx.sound(SoundEvents.ARMOR_EQUIP_IRON.value(), 0.6f, 0.5f);
				fx.burst(px(m.x + 0.4f), py(m.row + 0.15f), 10, m.type == Z.IRON ? 0xFFC8C8D0 : 0xFF8A5A30, 60, 3);
			}
		} else m.hp -= dmg;
		m.hurt = 1;
		if (m.hp <= 0 && m.dying < 0) {
			m.dying = 0;
			killed++;
			endlessScore += m.type.hp / 10;
			Fx.sound(SoundEvents.ZOMBIE_DEATH, 1f + Fx.RANDOM.nextFloat() * 0.2f, 0.4f);
			fx.burst(px(m.x + 0.4f), py(m.row + 0.5f), 14, 0xFF5A8A3A, 70, 3);
		}
	}

	private void explode(float cx, float cy, float radius, float dmg, boolean single) {
		for (Mob m : mobs) {
			if (m.dying >= 0) continue;
			float dx = m.x + 0.4f - cx, dy = m.row + 0.5f - cy;
			if (single ? m.row == (int) cy && Math.abs(dx) < radius : Math.abs(dx) < radius && Math.abs(dy) < radius) {
				m.armor = 0;
				damage(m, dmg);
			}
		}
		shake.kick(single ? 6 : 12);
		Fx.sound(SoundEvents.GENERIC_EXPLODE.value(), single ? 1.3f : 0.9f, 0.7f);
		fx.burst(px(cx), py(cy), single ? 40 : 90, 0xFFFF8A2A, single ? 120 : 200, 4);
		fx.burst(px(cx), py(cy), single ? 20 : 50, 0xFF5A5A5A, single ? 80 : 140, 5);
		fx.burst(px(cx), py(cy), 20, 0xFFFFE27A, 160, 3);
	}

	private void spawn(float dt) {
		if (waveSpawned >= waveTotal) return;
		if ((spawnTimer -= dt) > 0) return;
		int progressTotal = endless ? 9999 : waveTotal;
		boolean huge = !endless && waveSpawned >= waveTotal - Math.max(4, waveTotal / 4);
		if (huge && !hugeWarned) {
			hugeWarned = true;
			say("A HUGE WAVE IS COMING!", 3);
			Fx.sound(SoundEvents.ENDER_DRAGON_GROWL, 1.4f, 0.5f);
			spawnTimer = 5;
			return;
		}
		int batch = huge ? 2 + Fx.RANDOM.nextInt(2) : endless ? 1 + (int) (time / 90) : 1;
		for (int i = 0; i < batch && waveSpawned < waveTotal; i++) {
			Mob m = new Mob();
			m.type = pickMob();
			m.row = Fx.RANDOM.nextInt(ROWS);
			m.x = COLS + 0.2f + Fx.RANDOM.nextFloat() * 0.6f;
			m.hp = m.type.hp;
			m.armor = m.type.armor;
			mobs.add(m);
			waveSpawned++;
		}
		float base = endless ? Math.max(2.2f, 9f - time / 40f) : Math.max(3.5f, 11f - level * 0.6f - waveSpawned * 0.25f);
		spawnTimer = huge ? 1.2f + Fx.RANDOM.nextFloat() : base * (0.7f + Fx.RANDOM.nextFloat() * 0.6f);
		if (Fx.RANDOM.nextInt(4) == 0) Fx.sound(SoundEvents.ZOMBIE_AMBIENT, 0.8f + Fx.RANDOM.nextFloat() * 0.3f, 0.35f);
	}

	private Z pickMob() {
		int lv = endless ? 3 + (int) (time / 60) : level;
		List<Z> pool = new ArrayList<>(List.of(Z.ZOMBIE, Z.ZOMBIE, Z.ZOMBIE));
		if (lv >= 2) pool.add(Z.CAP);
		if (lv >= 3) pool.add(Z.BABY);
		if (lv >= 4) pool.add(Z.HUSK);
		if (lv >= 5) pool.add(Z.IRON);
		if (lv >= 6) pool.add(Z.DROWNED);
		if (lv >= 8 && Fx.RANDOM.nextInt(6) == 0) return Z.BRUTE;
		if (lv >= 4) pool.add(Z.CAP);
		return pool.get(Fx.RANDOM.nextInt(pool.size()));
	}

	private void win() {
		won = true;
		Fx.sound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
		fx.burst(ox + COLS * cell / 2f, oy + ROWS * cell / 2f, 120, 0, 220, 3);
		var d = ArcadeData.get();
		if (level >= d.gardenLevel) d.gardenLevel = level + 1;
		ArcadeData.save();
	}

	private void lose() {
		over = true;
		shake.kick(14);
		Fx.sound(SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 0.8f, 1f);
		if (endless) {
			ArcadeData.score("garden_endless", endlessScore);
		}
	}

	// ------------------------------------------------------------------ drawing

	private float px(float col) {
		return ox + col * cell;
	}

	private float py(float row) {
		return oy + row * cell;
	}

	@Override
	public void render(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my, float dt) {
		buttons.clear();
		cardW = 34;
		int barH = 46;
		cell = Math.min((w - 70) / (COLS + 1), (h - barH - 16) / ROWS);
		float[] s = shake.offset(dt);
		ox = x + (w - cell * COLS) / 2 + cell / 3 + Math.round(s[0]);
		oy = y + barH + 8 + Math.round(s[1]);
		barY = y + 2;
		if (started && !paused && !over && !won) update(dt);
		lawn(g, x, w);
		// plants
		for (Plant p : plants) drawPlant(g, p);
		// ghost
		if (started && selected >= 0 && !over && !won) {
			int c = (int) Math.floor((mx - ox) / (float) cell), r = (int) Math.floor((my - oy) / (float) cell);
			if (c >= 0 && c < COLS && r >= 0 && r < ROWS && plantAt(r, c) == null) {
				P t = unlocked().get(selected);
				sprite(g, t.sprite, ox + c * cell, oy + r * cell, cell, 0x88FFFFFF);
			}
		}
		// mowers
		for (int r = 0; r < ROWS; r++) if (mowers[r] || mowerRun[r]) {
			float sc = cell / 16f * 0.75f;
			Fx.item(g, new ItemStack(Items.MINECART), px(mowerX[r]) - 4, py(r) + cell / 2f - 4, sc);
		}
		// mobs, back rows first
		mobs.sort((a, b) -> a.row != b.row ? Integer.compare(a.row, b.row) : Float.compare(b.x, a.x));
		for (Mob m : mobs) drawMob(g, m);
		// shots
		for (Shot sh : shots) sprite(g, 12 + sh.kind, Math.round(px(sh.x) - cell * 0.3f), Math.round(py(sh.row) + cell * 0.05f), Math.round(cell * 0.6f), 0xFFFFFFFF);
		// suns
		for (Sun sn : suns) {
			float sx = px(sn.x), sy = py(sn.y);
			if (sn.collect >= 0) {
				float t = sn.collect * sn.collect;
				sx = sn.sx + (ox - cell * 0.4f + 12 - sn.sx) * t;
				sy = sn.sy + (barY + 14 - sn.sy) * t;
			}
			int size = Math.round(cell * 0.8f);
			float a = sn.life < 2 && sn.collect < 0 ? ((int) (sn.life * 6) % 2 == 0 ? 0.4f : 1f) : 1f;
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(sx, sy);
			pose.rotate(Fx.time() * 0.8f);
			Draw.round(g, -size * 3 / 4, -size * 3 / 4, size * 3 / 2, size * 3 / 2, size * 3 / 4, Anim.withAlpha(0xFFFFE27A, 0.18f * a));
			sprite(g, 0, -size / 2, -size / 2, size, Anim.withAlpha(0xFFFFFFFF, a));
			pose.popMatrix();
		}
		fx.draw(g, dt);
		bar(g, x, w, mx, my);
		progress(g, x, y, w, h);
		if (banner > 0) {
			banner -= dt;
			bannerTime += dt;
			float sc = 2.6f + Math.max(0, 0.6f - bannerTime) * 3;
			Fx.rainbowText(g, bannerText, ox + COLS * cell / 2f, oy + ROWS * cell / 2f - 12, sc, true);
		}
		if (!started) startScreen(g, x, y, w, h, mx, my);
		else if (over || won) endScreen(g, x, y, w, h, mx, my);
		else if (paused) {
			Draw.rect(g, ox, oy, COLS * cell, ROWS * cell, 0x88000000);
			Fx.rainbowText(g, "PAUSED", ox + COLS * cell / 2f, oy + ROWS * cell / 2f - 10, 2.5f, true);
		}
	}

	private void lawn(GuiGraphicsExtractor g, int x, int w) {
		// house wall on the left, road on the right
		int lw = COLS * cell, lh = ROWS * cell;
		for (int yy = 0; yy < lh; yy += 16)
			for (int xx = ox - cell; xx < ox - cell / 3; xx += 16)
				g.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/block/oak_planks.png"), xx, oy + yy, 0f, 0f, 16, Math.min(16, lh - yy), 16, 16);
		Draw.rect(g, ox - cell / 3, oy, cell / 3, lh, 0xFF5A3A1E);
		for (int r = 0; r < ROWS; r++)
			for (int c = 0; c < COLS; c++) {
				boolean a = (r + c) % 2 == 0;
				int col = a ? 0xFF4E9A34 : 0xFF5AAE3C;
				Draw.rect(g, ox + c * cell, oy + r * cell, cell, cell, col);
				// little grass tufts
				int seed = r * 31 + c * 17;
				for (int k = 0; k < 3; k++) {
					int gx = ox + c * cell + (seed * (k + 3) * 7) % (cell - 4) + 2, gy = oy + r * cell + (seed * (k + 5) * 11) % (cell - 4) + 2;
					Draw.rect(g, gx, gy, 1, 2, a ? 0xFF64B848 : 0xFF46902E);
				}
			}
		for (int yy = 0; yy < lh; yy += 16)
			for (int xx = 0; xx < cell; xx += 16)
				g.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/block/dirt_path_top.png"), ox + lw + xx, oy + yy, 0f, 0f, Math.min(16, cell - xx), Math.min(16, lh - yy), 16, 16);
		Fx.rgbBox(g, ox - cell - 2, oy - 2, lw + cell * 2 + 4, lh + 4, 0x00000000, 0, 1);
	}

	private void sprite(GuiGraphicsExtractor g, int i, int x, int y, int size, int color) {
		g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, (i % 8) * 32, (i / 8) * 32, size, size, 32, 32, 256, 256, color);
	}

	private Plant plantAt(int r, int c) {
		for (Plant p : plants) if (p.row == r && p.col == c) return p;
		return null;
	}

	private void drawPlant(GuiGraphicsExtractor g, Plant p) {
		int x = ox + p.col * cell, y = oy + p.row * cell;
		float bob = (float) Math.sin(Fx.time() * 3 + p.col + p.row * 2) * 0.04f;
		float sx = 1 - p.recoil * 0.12f, sy = 1 + bob + p.recoil * 0.08f;
		if (p.born < 0.25f) {
			float t = p.born / 0.25f;
			sx *= t;
			sy *= t;
		}
		int sprite = p.type.sprite;
		if (p.type == P.NUT) sprite = p.hp > 2700 ? 8 : p.hp > 1300 ? 9 : 10;
		if (p.type == P.POTATO) sprite = p.armed >= 1 ? 7 : 6;
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(x + cell / 2f, y + cell);
		pose.scale(sx, sy);
		if (p.hurt > 0) pose.translate((float) Math.sin(Fx.time() * 50) * 1.2f, 0);
		if (p.type == P.TNT) {
			float k = 1 + p.armed * 0.35f;
			pose.scale(k, k);
		}
		int tint = p.type == P.TNT && ((int) (p.armed * 10)) % 2 == 0 ? 0xFFFF8080 : 0xFFFFFFFF;
		sprite(g, sprite, -cell / 2, -cell, cell, tint);
		pose.popMatrix();
		if (p.type == P.POTATO && p.armed >= 1 && ((int) (Fx.time() * 2)) % 2 == 0) Draw.rect(g, x + cell / 2 - 1, y + Math.round(cell * 0.38f), 2, 2, 0xFFFF2020);
	}

	/** A zombie-type mob seen from the side, drawn from its own texture: legs and arms swing, it leans in to eat. */
	private void drawMob(GuiGraphicsExtractor g, Mob m) {
		Identifier tex = Identifier.withDefaultNamespace("textures/entity/" + m.type.tex + ".png");
		float u = cell / 32f * m.type.size * (m.type == Z.BABY ? 1f : 1f);
		float fx0 = px(m.x + 0.45f), fy0 = py(m.row + 1) - cell * 0.06f;
		float swing = m.eating ? 0 : (float) Math.sin(m.walk) * 0.55f;
		float lean = m.eating ? (float) Math.sin(Fx.time() * 9) * 0.12f - 0.1f : 0;
		float fade = m.dying >= 0 ? Math.max(0, 1 - m.dying / 0.8f) : 1;
		int tint = Anim.withAlpha(m.slow > 0 ? 0xFF9FD4FF : 0xFFFFFFFF, fade);
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(fx0, fy0);
		if (m.dying >= 0) pose.rotate(-Math.min(1.5f, m.dying * 3));
		float headScale = m.type == Z.BABY ? 1.5f : 1f;
		// legs (12 tall, 4 wide), back leg darker
		limb(g, tex, -2 * u, -12 * u, u, 0, 20, swing, Anim.withAlpha(Anim.lerpColor(tint | 0xFF000000, 0xFF000000, 0.3f), fade));
		limb(g, tex, -2 * u, -12 * u, u, 0, 20, -swing, tint);
		pose.pushMatrix();
		pose.translate(0, -12 * u);
		pose.rotate(lean);
		// body
		g.blit(RenderPipelines.GUI_TEXTURED, tex, Math.round(-2 * u), Math.round(-12 * u), 16f, 20f, Math.round(4 * u), Math.round(12 * u), 4, 12, 64, 64, tint);
		// head
		float hs = 8 * u * headScale;
		g.blit(RenderPipelines.GUI_TEXTURED, tex, Math.round(-hs / 2 - u), Math.round(-12 * u - hs), 0f, 8f, Math.round(hs), Math.round(hs), 8, 8, 64, 64, tint);
		if (m.armor > 0) {
			int hc = m.type == Z.IRON ? 0xFFC8C8D2 : m.type == Z.BRUTE ? 0xFF505058 : 0xFF8A5A30;
			Draw.rect(g, Math.round(-hs / 2 - u - u), Math.round(-12 * u - hs - u), Math.round(hs + 2 * u), Math.round(hs * 0.45f), Anim.withAlpha(hc, fade));
			Draw.rect(g, Math.round(-hs / 2 - u - u), Math.round(-12 * u - hs - u), Math.round(hs + 2 * u), Math.round(u), Anim.withAlpha(0x60FFFFFF, fade));
		}
		// arm reaching forward
		pose.pushMatrix();
		pose.translate(0, -10 * u);
		pose.rotate((float) (Math.PI / 2) + (m.eating ? (float) Math.sin(Fx.time() * 9) * 0.3f : swing * 0.15f));
		g.blit(RenderPipelines.GUI_TEXTURED, tex, Math.round(-2 * u), 0, 40f, 20f, Math.round(4 * u), Math.round(12 * u), 4, 12, 64, 64, tint);
		pose.popMatrix();
		if (m.hurt > 0) Draw.rect(g, Math.round(-hs / 2 - u), Math.round(-12 * u - hs), Math.round(hs), Math.round(hs + 12 * u), Anim.withAlpha(0xFFFFFFFF, m.hurt * 0.45f * fade));
		pose.popMatrix();
		pose.popMatrix();
	}

	private void limb(GuiGraphicsExtractor g, Identifier tex, float x, float y, float u, int tu, int tv, float angle, int tint) {
		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(0, y);
		pose.rotate(angle);
		g.blit(RenderPipelines.GUI_TEXTURED, tex, Math.round(x), 0, tu, tv, Math.round(4 * u), Math.round(12 * u), 4, 12, 64, 64, tint);
		pose.popMatrix();
	}

	private void bar(GuiGraphicsExtractor g, int x, int w, int mx, int my) {
		int bx = ox - cell, by = barY;
		List<P> cards = unlocked();
		int bw = 52 + cards.size() * (cardW + 3) + 40;
		Draw.round(g, bx, by, bw, 44, 5, 0xFF5A3A1E);
		Draw.round(g, bx + 2, by + 2, bw - 4, 40, 4, 0xFF7A5230);
		// sun counter
		sprite(g, 0, bx + 8, by + 3, 26, 0xFFFFFFFF);
		Draw.round(g, bx + 5, by + 29, 34, 12, 3, 0xFFF0E2B6);
		Fx.text(g, String.valueOf(sun), bx + 22, by + 31, 1f, 0xFF3A2410, 0, false);
		for (int i = 0; i < cards.size(); i++) {
			P t = cards.get(i);
			int cx = bx + 46 + i * (cardW + 3), cy = by + 3;
			boolean can = sun >= t.cost && cooldowns[t.ordinal()] <= 0;
			boolean sel = selected == i;
			sprite(g, 15, cx, cy, cardW, 0xFFFFFFFF);
			sprite(g, t.sprite, cx + 3, cy + 1, cardW - 6, can ? 0xFFFFFFFF : 0xFF707070);
			Fx.text(g, String.valueOf(t.cost), cx + cardW / 2f, cy + cardW - 10, 0.75f, can ? 0xFF2A1A08 : 0xFF6A4A3A, 0, false);
			float cd = cooldowns[t.ordinal()] / t.cooldown;
			if (cd > 0) Draw.rect(g, cx + 1, cy + 1, cardW - 2, Math.round((cardW - 2) * cd), 0x99000000);
			if (sun < t.cost) Draw.rect(g, cx + 1, cy + 1, cardW - 2, cardW - 2, 0x55000000);
			if (sel) Fx.rgbBox(g, cx - 1, cy - 1, cardW + 2, cardW + 2, 0x00000000, 0, 2);
			if (mx >= cx && mx < cx + cardW && my >= cy && my < cy + cardW) {
				Draw.tooltip(g, Fx.font(), t.name + " · " + t.cost + " · " + t.blurb, mx, my, x + w, 2000);
			}
			buttons.add(new int[]{cx, cy, cardW, cardW, 100 + i});
		}
		int sx = bx + 46 + cards.size() * (cardW + 3) + 4;
		Draw.round(g, sx, by + 5, 30, 30, 4, shovel ? 0xFFB08A50 : 0xFF5A3A1E);
		Fx.item(g, new ItemStack(Items.IRON_SHOVEL), sx + 3, by + 8, 1.5f);
		if (shovel) Fx.rgbBox(g, sx - 1, by + 4, 32, 32, 0x00000000, 0, 2);
		buttons.add(new int[]{sx, by + 5, 30, 30, 200});
		Fx.text(g, "P: pause", x + w - 6, by + 4, 0.75f, 0x88FFFFFF, 1, false);
	}

	private void progress(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (!started || endless) {
			if (endless && started) Fx.text(g, "Score " + endlessScore + "   Best " + ArcadeData.best("garden_endless"), ox + COLS * cell, oy + ROWS * cell + 4, 0.9f, 0xFFFFD34D, 1, true);
			return;
		}
		int pw = 120, px = ox + COLS * cell - pw, pyy = oy + ROWS * cell + 4;
		float p = waveTotal == 0 ? 0 : Math.min(1, waveSpawned / (float) waveTotal);
		Draw.round(g, px, pyy, pw, 8, 4, 0xFF2A2A1A);
		Draw.round(g, px + Math.round(pw * (1 - p)), pyy, Math.round(pw * p), 8, 4, 0xFF7EC850);
		Fx.item(g, new ItemStack(Items.ZOMBIE_HEAD), px + Math.round(pw * (1 - p)) - 6, pyy - 4, 0.8f);
		Fx.item(g, new ItemStack(Items.RED_BANNER), px - 2, pyy - 6, 0.8f);
		Fx.text(g, "Level progress", px - 4, pyy, 0.75f, 0xCCFFFFFF, 1, false);
	}

	private void startScreen(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		Draw.rect(g, x, y, w, h, 0xB0000000);
		Fx.rainbowText(g, "GARDEN DEFENSE", x + w / 2f, y + h * 0.18f, 3f, true);
		Fx.text(g, "Collect suns, plant defenders, keep the mobs off your lawn.", x + w / 2f, y + h * 0.18f + 34, 1f, 0xFFE0E0E0, 0, true);
		button(g, x + w / 2 - 110, Math.round(y + h * 0.45f), 100, 24, "Level " + level, 1, mx, my);
		button(g, x + w / 2 + 10, Math.round(y + h * 0.45f), 100, 24, "Endless", 2, mx, my);
		if (ArcadeData.get().gardenLevel > 1) {
			button(g, x + w / 2 - 110, Math.round(y + h * 0.45f) + 30, 30, 18, "<", 3, mx, my);
			button(g, x + w / 2 - 40, Math.round(y + h * 0.45f) + 30, 30, 18, ">", 4, mx, my);
		}
		Fx.text(g, "Click a seed, then a tile to plant. Click suns to collect them. Right click cancels.", x + w / 2f, y + h * 0.75f, 0.85f, 0xFFB0B0C0, 0, false);
		Fx.text(g, "Endless best: " + ArcadeData.best("garden_endless"), x + w / 2f, y + h * 0.75f + 14, 0.85f, 0xFFFFD34D, 0, false);
	}

	private void endScreen(GuiGraphicsExtractor g, int x, int y, int w, int h, int mx, int my) {
		Draw.rect(g, ox, oy, COLS * cell, ROWS * cell, 0xA0000000);
		float cy = oy + ROWS * cell / 2f;
		if (won) {
			Fx.rainbowText(g, "LEVEL COMPLETE!", ox + COLS * cell / 2f, cy - 40, 2.6f, true);
			List<P> next;
			level++;
			next = unlocked();
			level--;
			if (next.size() > unlocked().size()) {
				P nu = next.get(next.size() - 1);
				Fx.text(g, "New plant: " + nu.name, ox + COLS * cell / 2f, cy - 8, 1.2f, 0xFFFFD34D, 0, true);
				sprite(g, nu.sprite, Math.round(ox + COLS * cell / 2f - 16), Math.round(cy + 4), 32, 0xFFFFFFFF);
			}
			button(g, Math.round(ox + COLS * cell / 2f - 60), Math.round(cy + 40), 120, 22, "Next level", 5, mx, my);
		} else {
			Fx.rainbowText(g, "THE MOBS GOT IN!", ox + COLS * cell / 2f, cy - 30, 2.6f, true);
			if (endless) Fx.text(g, "Score " + endlessScore, ox + COLS * cell / 2f, cy, 1.2f, 0xFFFFD34D, 0, true);
			button(g, Math.round(ox + COLS * cell / 2f - 60), Math.round(cy + 20), 120, 22, "Try again", 6, mx, my);
		}
	}

	private void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, int code, int mx, int my) {
		boolean over = mx >= x && mx < x + w && my >= y && my < y + h;
		Fx.rgbBox(g, x, y, w, h, over ? 0xFF3A3A58 : 0xFF22222E, code * 0.1f, over ? 2 : 1);
		Fx.text(g, label, x + w / 2f, y + h / 2f - 4, 1f, 0xFFFFFFFF, 0, true);
		buttons.add(new int[]{x, y, w, h, code});
	}

	@Override
	public boolean click(double mx, double my, int button) {
		if (button == 1) {
			selected = -1;
			shovel = false;
			return true;
		}
		for (int[] b : new ArrayList<>(buttons)) {
			if (mx < b[0] || mx >= b[0] + b[2] || my < b[1] || my >= b[1] + b[3]) continue;
			int code = b[4];
			if (code == 1) begin(false);
			else if (code == 2) begin(true);
			else if (code == 3) level = Math.max(1, level - 1);
			else if (code == 4) level = Math.min(ArcadeData.get().gardenLevel, level + 1);
			else if (code == 5) {
				level++;
				begin(false);
			} else if (code == 6) begin(endless);
			else if (code == 200 && started) {
				shovel = !shovel;
				selected = -1;
			} else if (code >= 100 && started && !over && !won) {
				int i = code - 100;
				P t = unlocked().get(i);
				if (sun >= t.cost && cooldowns[t.ordinal()] <= 0) {
					selected = selected == i ? -1 : i;
					shovel = false;
					Fx.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.5f, 0.4f);
				} else Fx.sound(SoundEvents.VILLAGER_NO, 1.2f, 0.4f);
			}
			return true;
		}
		if (!started || over || won || paused) return true;
		// suns first
		for (Sun s : suns) {
			if (s.collect >= 0) continue;
			float sx = px(s.x), sy = py(s.y);
			if (Math.abs(mx - sx) < cell * 0.5f && Math.abs(my - sy) < cell * 0.5f) {
				s.collect = 0;
				s.sx = sx;
				s.sy = sy;
				Fx.sound(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.3f + Fx.RANDOM.nextFloat() * 0.3f, 0.5f);
				fx.burst(sx, sy, 8, 0xFFFFE27A, 50, 2);
				return true;
			}
		}
		int c = (int) Math.floor((mx - ox) / cell), r = (int) Math.floor((my - oy) / cell);
		if (c < 0 || c >= COLS || r < 0 || r >= ROWS) return true;
		Plant here = plantAt(r, c);
		if (shovel) {
			if (here != null) {
				plants.remove(here);
				Fx.sound(SoundEvents.GRASS_PLACE, 0.8f, 0.7f);
				fx.burst(ox + c * cell + cell / 2f, oy + r * cell + cell / 2f, 10, 0xFF6A4A2A, 50, 3);
			}
			shovel = false;
			return true;
		}
		if (selected >= 0 && here == null) {
			P t = unlocked().get(selected);
			if (sun >= t.cost && cooldowns[t.ordinal()] <= 0) {
				Plant p = new Plant();
				p.type = t;
				p.row = r;
				p.col = c;
				p.hp = t.hp;
				p.timer = t == P.SUNBLOOM ? 7 : 0.8f;
				plants.add(p);
				sun -= t.cost;
				cooldowns[t.ordinal()] = t.cooldown;
				selected = -1;
				Fx.sound(SoundEvents.CROP_PLANTED, 1f, 0.8f);
				fx.burst(ox + c * cell + cell / 2f, oy + r * cell + cell * 0.85f, 10, 0xFF6A4A2A, 40, 3);
			}
		}
		return true;
	}

	@Override
	public boolean key(int key) {
		if (key == 80 && started && !over && !won) {
			paused = !paused;
			return true;
		}
		if (key >= 49 && key <= 56 && started) {
			int i = key - 49;
			if (i < unlocked().size()) {
				P t = unlocked().get(i);
				if (sun >= t.cost && cooldowns[t.ordinal()] <= 0) selected = i;
			}
			return true;
		}
		return false;
	}

	/** For tests: starts a level with sun to spare and a few plants down. */
	public void demo() {
		level = 8;
		begin(false);
		sun = 2000;
		P[][] layout = {{P.SUNBLOOM, P.PEA, P.TWIN, P.NUT}, {P.SUNBLOOM, P.FROST, P.PEA, P.POTATO}, {P.SUNBLOOM, P.BLAZE, P.TWIN, P.NUT}, {P.SUNBLOOM, P.PEA, P.FROST, P.TNT}, {P.SUNBLOOM, P.TWIN, P.PEA, P.NUT}};
		for (int r = 0; r < ROWS; r++)
			for (int c = 0; c < 4; c++) {
				if (layout[r][c] == P.TNT) continue;
				Plant p = new Plant();
				p.type = layout[r][c];
				p.row = r;
				p.col = c;
				p.hp = p.type.hp;
				p.born = 1;
				p.armed = 1;
				p.timer = Fx.RANDOM.nextFloat();
				plants.add(p);
			}
		Z[] demoMobs = {Z.ZOMBIE, Z.CAP, Z.HUSK, Z.BABY, Z.IRON, Z.DROWNED, Z.BRUTE};
		for (int i = 0; i < 9; i++) {
			Mob m = new Mob();
			m.type = demoMobs[i % demoMobs.length];
			m.row = i % ROWS;
			m.x = 5.5f + (i % 3) * 1.1f;
			m.hp = m.type.hp;
			m.armor = m.type.armor;
			mobs.add(m);
		}
		Sun s = new Sun();
		s.x = 6.5f;
		s.y = 1.2f;
		s.ty = 1.2f;
		s.life = 30;
		s.fromSky = true;
		suns.add(s);
		waveSpawned = 0;
		banner = 0;
	}
}
