package dev.zenith.feature.scene;

import dev.zenith.Config;
import dev.zenith.feature.DropAlerts;
import dev.zenith.feature.price.Market;
import dev.zenith.feature.price.PriceMath;
import dev.zenith.profile.Catalog;
import dev.zenith.profile.ItemData;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

import java.util.function.Supplier;

/**
 * Full-screen scenes for a few special drops (Necron's Handle, Phoenix, Golden Egg, the cores), ported from Endsight:
 * the world dims, light and runes gather behind the item, and it lands on the beat with its own sounds. While one
 * plays, the HUD and your hand are hidden so the scene is the whole screen.
 */
public final class DropScenes {
	private static DropScene.Theme scene;
	private static String heading = "", item = "";
	private static long startedAt, until, soundUpTo, nextPriceCheck;
	private static String medianLabel = "";
	/** How long the screen takes to darken in from its corners before a scene plays, and how long that dark takes to clear once it does. */
	private static final int LEAD = 700, CLEAR = 400;
	private static Supplier<ItemStack> stack = () -> ItemStack.EMPTY;

	private DropScenes() {
	}

	public static void init() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (scene != null && !showing()) stop();
			else if (scene != null && scene.kind() == DropScene.Kind.PHOENIX)
				PhoenixDropEffect.tick(mc, (System.currentTimeMillis() - startedAt) / 1000f);
		});
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> stop());
		PictureInPictureRendererRegistry.register(ctx -> new SceneItem.Renderer(ctx.minecraft().renderBuffers().bufferSource()));
	}

	/** Whether this drop has a scene (and scenes are on). */
	public static boolean has(String itemName) {
		Config c = Config.get();
		DropScene.Theme th = DropScene.pick(itemName);
		if (!c.dropScenes || th == null) return false;
		return switch (th.kind()) {
			case NECRON -> c.sceneNecron;
			case PHOENIX -> c.scenePhoenix;
			case EGG -> c.sceneEgg;
			case VOID -> c.sceneVoid;
			case HEART -> c.sceneHeart;
			case JUDGEMENT -> c.sceneJudgement;
			case FROZEN -> c.sceneFrozen;
			case WARDEN -> c.sceneWarden;
		};
	}

	/** Starts the scene for a drop; {@code landed} gives the item once it's in your inventory. */
	public static void start(String tier, String itemName, Supplier<ItemStack> landed) {
		stop();
		scene = DropScene.pick(itemName);
		if (scene == null) return;
		if (scene.kind() == DropScene.Kind.PHOENIX) PhoenixDropEffect.startInFrontOfPlayer();
		heading = DropScene.heading(tier);
		item = itemName;
		stack = landed;
		// The screen darkens in from all four corners first; the scene itself starts when that is done.
		startedAt = System.currentTimeMillis() + LEAD;
		until = startedAt + DropScene.length(scene);
		soundUpTo = -1;
		nextPriceCheck = 0;
		medianLabel = "";
	}

	/** The drop's tier, once the chat line names it (a scene started from the server's pop-up doesn't know it yet). */
	public static void retitle(String tier) {
		if (!tier.isBlank()) heading = DropScene.heading(tier);
	}

	/** Plays a scene for the menu's preview button, whether or not scenes are switched on. */
	public static void preview(String tier, String itemName, Supplier<ItemStack> landed) {
		start(tier, itemName, landed);
	}

	/** Ends the scene now (leaving a preview). */
	public static void stop() {
		DropSceneSound.stopTrack();
		PhoenixDropEffect.stop();
		scene = null;
		until = 0;
	}

	public static boolean showing() {
		return scene != null && System.currentTimeMillis() < until;
	}

	public static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (!showing() || mc.player == null) return;
		long now = System.currentTimeMillis(), since = now - startedAt;
		int width = mc.getWindow().getGuiScaledWidth(), height = mc.getWindow().getGuiScaledHeight();
		boolean showReward = DropAlerts.priceShown();
		ItemStack s = stack.get();
		if (s == null) s = ItemStack.EMPTY;
		if (showReward && now >= nextPriceCheck) {
			nextPriceCheck = now + 250;
			String id = ItemData.stampedId(s);
			if (id.isEmpty()) id = Catalog.id(item);
			double median = Market.auctionMedian(id);
			medianLabel = median > 0 ? "[+" + PriceMath.coins(median) + " Coins]" : "";
		}
		if (since < 0) {
			closing(g, width, height, SceneFx.outCubic(1f + since / (float) LEAD), 1f);
			return;
		}
		if (Config.get().dropSceneSounds) DropSceneSound.play(scene.kind(), soundUpTo, since);
		soundUpTo = since;
		DropScene.draw(g, mc.font, scene, heading, item, s, now, since, width, height);
		boolean necron = scene.kind() == DropScene.Kind.NECRON;
		boolean egg = scene.kind() == DropScene.Kind.EGG;
		boolean ownTitle = necron || egg || scene.kind() == DropScene.Kind.PHOENIX;
		if (!necron && !egg && since < CLEAR) closing(g, width, height, 1f, 1f - since / (float) CLEAR);
		boolean hasMedian = !medianLabel.isEmpty();
		if (showReward && (hasMedian || !ownTitle)) {
			String text = hasMedian ? medianLabel : item;
			float fade = egg ? GoldenEggScene.opacity(since) : necron ? NecronScene.opacity(since) : Math.min(1f, Math.max(0f, (until - now) / 400f));
			drawReward(g, scene, text, hasMedian, since - DropScene.shownAt(scene), fade);
		}
	}

	/** Return the space needed above the alert title, even on small GUI heights. */
	public static int drawAlertPrice(GuiGraphicsExtractor g, String itemName, String text, long elapsed, long remaining) {
		return drawReward(g, DropScene.pick(itemName), text, true, elapsed, Math.min(1f, remaining / 400f));
	}

	private static int drawReward(GuiGraphicsExtractor g, DropScene.Theme theme, String text, boolean price, long elapsed, float fade) {
		boolean high = theme != null && (theme.kind() == DropScene.Kind.NECRON || theme.kind() == DropScene.Kind.EGG);
		float k = Math.clamp(elapsed / 300f, 0f, 1f);
		float a = k * fade;
		float y = g.guiHeight() * (high ? 32f / 360f : .2f);
		float scale = g.guiHeight() / 360f * (high ? 2.3f : 3.4f);
		if (a >= 4f / 255f) {
			var font = Minecraft.getInstance().font;
			float sc = scale * (1.25f - .25f * SceneFx.outCubic(k));
			g.nextStratum();
			var pose = g.pose();
			pose.pushMatrix();
			pose.translate(g.guiWidth() / 2f, y);
			pose.scale(sc, sc);
			if (price) DropRewardText.PRICE.draw(g, font, text, a);
			else {
				var comp = net.minecraft.network.chat.Component.literal(text).withStyle(net.minecraft.ChatFormatting.BOLD);
				g.text(font, comp, -font.width(comp) / 2, 0, SceneFx.alpha(theme.light(), a), true);
			}
			pose.popMatrix();
		}
		return (int) Math.ceil(y + 13 * scale);
	}

	/**
	 * The dark closing in from the four corners: black bands round a shrinking window, its edge softened, the middle
	 * going dim last. {@code p} is how far in it is, {@code a} how strong.
	 */
	private static void closing(GuiGraphicsExtractor g, int w, int h, float p, float a) {
		g.nextStratum();
		float sw = w * (2.8f - 2.35f * p), sh = h * (2.8f - 2.35f * p);
		float x0 = (w - sw) / 2f, y0 = (h - sh) / 2f, x1 = x0 + sw, y1 = y0 + sh;
		int black = SceneFx.alpha(0x000000, .97f * a);
		if (y0 > 0) g.fill(0, 0, w, Math.round(y0), black);
		if (y1 < h) g.fill(0, Math.round(y1), w, h, black);
		if (x0 > 0) g.fill(0, Math.max(0, Math.round(y0)), Math.round(x0), Math.min(h, Math.round(y1)), black);
		if (x1 < w) g.fill(Math.round(x1), Math.max(0, Math.round(y0)), w, Math.min(h, Math.round(y1)), black);
		CoreScene.sprite(g, CoreScene.VIGNETTE, 256, 160, w / 2f, h / 2f, sw, sh, 0, SceneFx.alpha(0x000000, .97f * a));
		g.fill(0, 0, w, h, SceneFx.alpha(0x000000, .8f * p * p * a));
	}
}
