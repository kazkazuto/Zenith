package dev.zenith.feature.scene;

import dev.zenith.Config;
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
	private static long startedAt, until, soundUpTo;
	private static Supplier<ItemStack> stack = () -> ItemStack.EMPTY;

	private DropScenes() {
	}

	public static void init() {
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
		scene = DropScene.pick(itemName);
		if (scene == null) return;
		heading = DropScene.heading(tier);
		item = itemName;
		stack = landed;
		startedAt = System.currentTimeMillis();
		until = startedAt + DropScene.length(scene);
		soundUpTo = -1;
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
		if (Config.get().dropSceneSounds) DropSceneSound.play(scene.kind(), soundUpTo, since);
		soundUpTo = since;
		ItemStack s = stack.get();
		DropScene.draw(g, mc.font, scene, heading, item, s == null ? ItemStack.EMPTY : s, now, since, width, height);
	}
}
