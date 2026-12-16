package dev.zenith.feature.combat;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.setting.IntSetting;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

import java.util.HashMap;
import java.util.Map;

/**
 * Ignores clicks on the altar for a moment after you place an eye, so a second click can't take it back. Right clicks and
 * left clicks, on the block or on whatever sits on it.
 */
public final class EyeProtection extends Feature {
	private static EyeProtection instance;

	private final IntSetting guard = add(new IntSetting("guard", "Guard time", "How long after your last click on a placed eye it stays guarded.", 900, 200, 3000, "ms"));

	/** What was last clicked (a block or an entity). */
	private Object clicked;
	private Vec3 clickedSpot;
	private long clickedAt;

	/** An eye being kept: where, and until when. */
	private record Kept(Vec3 spot, long until) {
	}

	private final Map<Object, Kept> kept = new HashMap<>();

	public EyeProtection() {
		super("eyeProtection", "Placed Eye Protection", "Stops you taking back an eye you just placed, however fast you click.", Category.COMBAT, true);
		instance = this;
	}

	/** The server confirmed your eye: what you last clicked is guarded from now. */
	static void placed() {
		if (instance == null || instance.clicked == null || System.currentTimeMillis() - instance.clickedAt > 5_000) return;
		instance.keep(instance.clicked, instance.clickedSpot);
	}

	private void keep(Object target, Vec3 spot) {
		kept.put(target, new Kept(spot, System.currentTimeMillis() + guard.get()));
	}

	/** One click of yours on a block or entity: stopped if it is on an eye being kept. */
	private InteractionResult click(Player player, InteractionHand hand, Object target, Vec3 spot, boolean placing) {
		long now = System.currentTimeMillis();
		kept.values().removeIf(k -> now >= k.until());
		for (var e : kept.entrySet()) {
			// The block and what sits on it count as the same eye.
			if (!e.getKey().equals(target) && (e.getKey().getClass() == target.getClass() || e.getValue().spot().distanceToSqr(spot) >= 1)) continue;
			// Spam clicking keeps it guarded: the time only runs out once you stop.
			e.setValue(new Kept(e.getValue().spot(), now + guard.get()));
			return InteractionResult.FAIL;
		}
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
		clicked = target;
		clickedSpot = spot;
		clickedAt = now;
		if (placing && Items.name(player.getItemInHand(hand)).contains(" Eye")) keep(target, spot);
		return InteractionResult.PASS;
	}

	@Override
	public void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> !level.isClientSide() || !enabled() ? InteractionResult.PASS
				: click(player, hand, hit.getBlockPos().immutable(), Vec3.atCenterOf(hit.getBlockPos()), true));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> !level.isClientSide() || !enabled() ? InteractionResult.PASS
				: click(player, hand, entity.getId(), entity.position(), true));
		AttackBlockCallback.EVENT.register((player, level, hand, pos, side) -> !level.isClientSide() || !enabled() ? InteractionResult.PASS
				: click(player, hand, pos.immutable(), Vec3.atCenterOf(pos), false));
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> !level.isClientSide() || !enabled() ? InteractionResult.PASS
				: click(player, hand, entity.getId(), entity.position(), false));
	}
}
