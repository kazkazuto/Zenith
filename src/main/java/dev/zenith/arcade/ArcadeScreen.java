package dev.zenith.arcade;

import dev.zenith.ui.Anim;
import dev.zenith.ui.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.Supplier;

/** The Zenith Arcade: a hub of games, all in RGB. Esc in a game goes back to the hub; Esc in the hub closes it. */
public final class ArcadeScreen extends Screen {
	private record Entry(String id, String name, String blurb, ItemStack icon, Supplier<Game> make) {
	}

	private static final List<Entry> GAMES = List.of(
			new Entry("garden", "Garden Defense", "Plant blocky defenders, stop the mobs", new ItemStack(Items.SUNFLOWER), GardenGame::new),
			new Entry("clicker", "Block Clicker", "Mine blocks, buy miners, hit the slots", new ItemStack(Items.DIAMOND_ORE), ClickerGame::new),
			new Entry("snake", "Snake", "Eat apples, don't bite yourself", new ItemStack(Items.APPLE), SnakeGame::new),
			new Entry("2048", "2048: Ores", "Merge ores up to netherite", new ItemStack(Items.NETHERITE_INGOT), Game2048::new),
			new Entry("flappy", "Flappy Phantom", "Flap through the gaps", new ItemStack(Items.PHANTOM_MEMBRANE), FlappyGame::new),
			new Entry("wordle", "Wordle", "Guess the word in six tries", new ItemStack(Items.WRITABLE_BOOK), WordleGame::new));

	private final Screen parent;
	private Game game;
	private long last;
	private final Fx.Particles stars = new Fx.Particles();
	private float starTimer;

	public ArcadeScreen(Screen parent) {
		super(Component.literal("Zenith Arcade"));
		this.parent = parent;
	}

	public static void open() {
		Minecraft mc = Minecraft.getInstance();
		mc.setScreen(new ArcadeScreen(mc.screen));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
		long now = Util.getMillis();
		float dt = last == 0 ? 0 : Math.min(0.05f, (now - last) / 1000f);
		last = now;
		background(g, dt);
		if (game != null) {
			int top = 22;
			Fx.text(g, game.title(), width / 2f, 7, 1.2f, 0xFFFFFFFF, 0, true);
			Fx.text(g, "Esc: arcade", 8, 8, 1f, 0xAAFFFFFF, -1, true);
			for (int i = 0; i < width; i += 4) Draw.rect(g, i, top - 3, 4, 1, Fx.rgb(i / (float) width));
			game.render(g, 0, top, width, height - top, mx, my, dt);
			return;
		}
		hub(g, mx, my, dt);
	}

	/** Dark with a slow rainbow grid and drifting sparkles. */
	private void background(GuiGraphicsExtractor g, float dt) {
		Draw.rect(g, 0, 0, width, height, 0xF00A0A12);
		float t = Fx.time();
		int step = 24;
		int off = (int) (t * 12) % step;
		for (int x = -step + off; x < width; x += step) Draw.rect(g, x, 0, 1, height, Anim.withAlpha(Fx.rgb(x / (float) width), 0.07f));
		for (int y = -step + off; y < height; y += step) Draw.rect(g, 0, y, width, 1, Anim.withAlpha(Fx.rgb(y / (float) height + 0.5f), 0.07f));
		starTimer += dt;
		while (starTimer > 0.08f) {
			starTimer -= 0.08f;
			Fx.Particle p = new Fx.Particle();
			stars.burst(Fx.RANDOM.nextFloat() * width, height + 4, 1, 0, 30, 2);
		}
		stars.draw(g, dt);
	}

	/** Card width, height, gap, left and top, fitted to the window. */
	private int[] layout() {
		int titleH = height < 300 ? 44 : 66;
		int gap = height < 300 ? 6 : 12;
		int ch = Math.min(92, (height - titleH - 24 - gap) / 2);
		int cw = Math.min(160, (width - 40 - gap * 2) / 3);
		int total = 3 * cw + 2 * gap;
		return new int[]{cw, ch, gap, (width - total) / 2, titleH};
	}

	private void hub(GuiGraphicsExtractor g, int mx, int my, float dt) {
		boolean small = height < 300;
		Fx.rainbowText(g, "ZENITH ARCADE", width / 2f, small ? 8 : 16, small ? 2.2f : 3f, true);
		Fx.text(g, "Pick a game", width / 2f, small ? 30 : 48, small ? 0.8f : 1f, 0xFFB8B8C8, 0, true);
		int[] L = layout();
		int cols = 3, cw = L[0], ch = L[1], gap = L[2], x0 = L[3], y0 = L[4];
		for (int i = 0; i < GAMES.size(); i++) {
			Entry e = GAMES.get(i);
			int cx = x0 + (i % cols) * (cw + gap), cy = y0 + (i / cols) * (ch + gap);
			boolean over = mx >= cx && mx < cx + cw && my >= cy && my < cy + ch;
			int lift = over ? -3 : 0;
			Fx.rgbBox(g, cx, cy + lift, cw, ch, over ? 0xE0202036 : 0xD016161F, i * 0.13f, over ? 2 : 1);
			float bob = (float) Math.sin(Fx.time() * 3 + i) * 2;
			float k = Math.min(1f, ch / 92f);
			Fx.item(g, e.icon, cx + cw / 2f - 16 * k, cy + lift + 8 * k + bob, 2f * k);
			Fx.text(g, e.name, cx + cw / 2f, cy + lift + ch * 0.53f, k, over ? Fx.rgb(i * 0.1f) : 0xFFFFFFFF, 0, true);
			float bs = Math.min(0.75f * k, (cw - 8) / (float) Math.max(1, Fx.font().width(e.blurb)));
			Fx.text(g, e.blurb, cx + cw / 2f, cy + lift + ch * 0.67f, bs, 0xFFA0A0B4, 0, false);
			long best = ArcadeData.best(e.id);
			String b = e.id.equals("clicker") ? "Blocks: " + Fx.num(ArcadeData.get().clicker.blocks) : e.id.equals("wordle") ? "Streak: " + ArcadeData.get().wordle.streak
					: e.id.equals("garden") ? "Level " + ArcadeData.get().gardenLevel : best > 0 ? "Best: " + best : "";
			if (!b.isEmpty()) Fx.text(g, b, cx + cw / 2f, cy + lift + ch * 0.82f, 0.75f * k, 0xFFFFD34D, 0, false);
		}
		Fx.text(g, "Esc to close", width / 2f, height - 9, 0.7f, 0x88FFFFFF, 0, false);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		if (game != null) return game.click(mx, my, event.button()) || true;
		int[] L = layout();
		int cols = 3, cw = L[0], ch = L[1], gap = L[2], x0 = L[3], y0 = L[4];
		for (int i = 0; i < GAMES.size(); i++) {
			int cx = x0 + (i % cols) * (cw + gap), cy = y0 + (i / cols) * (ch + gap);
			if (mx >= cx && mx < cx + cw && my >= cy && my < cy + ch) {
				Fx.sound(SoundEvents.UI_BUTTON_CLICK.value(), 1.2f, 0.6f);
				game = GAMES.get(i).make.get();
				return true;
			}
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (game != null) game.release(event.x(), event.y(), event.button());
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double h, double v) {
		if (game != null) return game.scroll(mx, my, v);
		return false;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == 256) {
			if (game != null) {
				game.close();
				game = null;
				return true;
			}
			onClose();
			return true;
		}
		if (game != null && game.key(event.key())) return true;
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (game != null && game.chr(event.codepoint())) return true;
		return super.charTyped(event);
	}

	@Override
	public void onClose() {
		if (game != null) game.close();
		ArcadeData.save();
		minecraft.setScreen(parent);
	}

	/** For tests: opens a game straight away. */
	public void start(String id) {
		for (Entry e : GAMES) if (e.id.equals(id)) game = e.make.get();
	}

	public Game game() {
		return game;
	}
}
