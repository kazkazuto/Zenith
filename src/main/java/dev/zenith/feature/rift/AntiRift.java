package dev.zenith.feature.rift;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.setting.BoolSetting;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

/** The rift shrinks and blows up its mobs; this draws them at their normal size. */
public final class AntiRift extends Feature {
	private static AntiRift instance;

	public static AntiRift instance() {
		return instance;
	}

	private final BoolSetting normalNames = add(new BoolSetting("normalNames", "Normal nametags", "Restore reversed Rift mob names while preserving their colors, level and health.", true));

	public static boolean normalNames() {
		return instance != null && instance.enabled() && instance.normalNames.on() && Rift.clock() != null;
	}

	private final BoolSetting everywhere = add(new BoolSetting("everywhere", "Outside the rift too", "Normal sizes in every area, not just the rift.", false));

	public AntiRift() {
		super("antiRift", "Anti Rift", "Keeps rift mobs their normal size.", Category.RIFT, true);
		instance = this;
	}

	@Override
	public void init() {
	}

	/** /z mobinfo: how the server has built the mob you're looking at, for working out why one is drawn wrong. */
	public static void report() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		var eye = mc.player.getEyePosition();
		var look = mc.player.getViewVector(1f);
		LivingEntity best = null;
		double closest = 0.95;
		for (var e : mc.level.getEntities(mc.player, mc.player.getBoundingBox().inflate(24))) {
			if (!(e instanceof LivingEntity living) || !mob(living)) continue;
			double facing = living.getBoundingBox().getCenter().subtract(eye).normalize().dot(look);
			if (facing > closest) {
				closest = facing;
				best = living;
			}
		}
		if (best == null) {
			say("Look at a mob first.");
			return;
		}
		double ground = best.getY();
		var at = best.blockPosition().mutable();
		for (int i = 0; i < 16; i++, at.move(0, -1, 0)) {
			var shape = mc.level.getBlockState(at).getCollisionShape(mc.level, at);
			if (!shape.isEmpty()) {
				ground = at.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
				break;
			}
		}
		// The floating text on and around it, for building a HUD that reads it.
		for (var e : mc.level.getEntities(mc.player, best.getBoundingBox().inflate(1, 3, 1))) {
			String text = dev.zenith.core.Entities.name(e);
			if (!text.isEmpty() && e != best && !(e instanceof Player)) say("tag (" + e.getType().toShortString() + (e.getVehicle() == best ? ", riding" : "") + "): " + text.replace("\n", " | "));
		}
		String own = dev.zenith.core.Entities.name(best);
		if (!own.isEmpty()) say("name: " + own);
		String vehicle = best.getVehicle() == null ? "none" : best.getVehicle().getType().toShortString();
		say(String.format(java.util.Locale.ROOT, "%s: scale %.2f, height %.2f, %.2f above ground, on ground %s, riding %s, carrying %s, anti rift %s",
				best.getType().toShortString(), best.getScale(), best.getBbHeight(), best.getY() - ground, best.onGround(), vehicle,
				best.getPassengers().size() + (best.getPassengers().isEmpty() ? "" : " " + best.getPassengers().stream().map(e -> e.getType().toShortString()).toList()), instance.enabled() && instance.where() ? "on" : "off"));
	}

	private static void say(String text) {
		dev.zenith.Zenith.LOG.info("Mob info: {}", text);
		net.minecraft.client.Minecraft.getInstance().gui.getChat().addClientSystemMessage(net.minecraft.network.chat.Component.literal("§d[Zenith] §7" + text));
	}

	/** Whether normal sizes apply where you are. */
	public boolean where() {
		return everywhere.on() || Rift.clock() != null;
	}

	private static boolean mob(LivingEntity e) {
		return !(e instanceof Player) && !(e instanceof ArmorStand);
	}

	/**
	 * How far down something riding a resized mob is drawn: it was placed for the size the server made the mob, so left
	 * alone it hangs in the air above the smaller one.
	 */
	public static double riderDrop(net.minecraft.world.entity.Entity rider) {
		double drop = 0;
		for (var e = rider; e.getVehicle() != null; e = e.getVehicle()) {
			if (e.getVehicle() instanceof LivingEntity mount && resized(mount) && mount.getScale() > 0) {
				drop += (e.getY() - mount.getY()) * (1 - 1 / mount.getScale());
			}
		}
		return drop;
	}

	/** Whether this mob is to be drawn at its normal size. */
	public static boolean resized(LivingEntity e) {
		return instance != null && instance.enabled() && instance.where() && mob(e);
	}
}
