package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.ui.Toasts;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Stops the off hand placing things: blocks, paintings, item frames and armour stands (or, with Everything on,
 * any right click on a block with the off hand). The main hand is never touched. FAIL stops the request before
 * it's sent to the server, so nothing is placed even for a moment.
 */
public final class OffhandGuard {
	private OffhandGuard() {
	}

	public static void init() {
		// The off hand does nothing at all while this is on: no placing, no using items (books, food, bows), no clicking
		// blocks or entities with it. The main hand is never touched.
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> blocks(level.isClientSide(), hand) ? InteractionResult.FAIL : InteractionResult.PASS);
		UseItemCallback.EVENT.register((player, level, hand) -> blocks(level.isClientSide(), hand) ? InteractionResult.FAIL : InteractionResult.PASS);
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				blocks(level.isClientSide(), hand) ? InteractionResult.FAIL : InteractionResult.PASS);
	}

	private static boolean blocks(boolean client, InteractionHand hand) {
		return client && Config.get().offhandBlock && hand == InteractionHand.OFF_HAND;
	}

	/** The toggle key: flips the guard on or off in game. */
	public static void toggle() {
		Config c = Config.get();
		c.offhandBlock = !c.offhandBlock;
		Config.save();
		Toasts.show("Off hand " + (c.offhandBlock ? "disabled" : "enabled"), c.offhandBlock);
	}
}
