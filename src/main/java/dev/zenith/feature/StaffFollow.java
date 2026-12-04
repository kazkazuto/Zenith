package dev.zenith.feature;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.zenith.Config;
import dev.zenith.core.Staff;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Staff only: "/follow <player>" flies you after a player, a little behind them at their speed, for as long as you're
 * flying. "/follow off" stops. How far behind is the Follow distance setting.
 */
public final class StaffFollow {
	private static String target = "";
	private static Vec3 last = Vec3.ZERO, velocity = Vec3.ZERO, heading = new Vec3(0, 0, 1);
	private static int lostTicks;
	private static boolean pausedNoted;

	private StaffFollow() {
	}

	public static void registerCommand(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(ClientCommands.literal("follow").requires(s -> Staff.is())
				.then(ClientCommands.literal("off").executes(c -> {
					stop(true);
					return 1;
				}))
				.then(ClientCommands.literal("distance").then(ClientCommands.argument("blocks", IntegerArgumentType.integer(1, 10)).executes(c -> {
					Config.get().followDistance = IntegerArgumentType.getInteger(c, "blocks");
					Config.save();
					PlayerEsp.say("§7Following §f" + Config.get().followDistance + "§7 blocks behind.");
					return 1;
				})))
				.then(ClientCommands.argument("player", StringArgumentType.word())
						.suggests((c, b) -> SharedSuggestionProvider.suggest(online(), b))
						.executes(c -> {
							start(StringArgumentType.getString(c, "player"));
							return 1;
						})));
	}

	private static List<String> online() {
		List<String> out = new ArrayList<>();
		var mc = Minecraft.getInstance();
		if (mc.getConnection() != null) for (PlayerInfo i : mc.getConnection().getOnlinePlayers()) out.add(i.getProfile().name());
		return out;
	}

	private static Player find(Minecraft mc, String name) {
		if (mc.level == null) return null;
		for (Player p : mc.level.players()) {
			if (p != mc.player && p.getGameProfile().name().equalsIgnoreCase(name)) return p;
		}
		return null;
	}

	private static void start(String name) {
		Minecraft mc = Minecraft.getInstance();
		Player p = find(mc, name);
		if (p == null) {
			PlayerEsp.say("§7Can't see §f" + name + "§7 here. You need to be close enough to see them.");
			return;
		}
		target = p.getGameProfile().name();
		last = p.position();
		velocity = Vec3.ZERO;
		Vec3 look = p.getLookAngle();
		heading = new Vec3(look.x, 0, look.z).lengthSqr() > 1e-4 ? new Vec3(look.x, 0, look.z).normalize() : new Vec3(0, 0, 1);
		lostTicks = 0;
		pausedNoted = false;
		PlayerEsp.say("§7Following §b" + target + "§7, §f" + Config.get().followDistance + "§7 blocks behind. §f/follow off§7 to stop."
				+ (mc.player != null && !mc.player.getAbilities().flying ? " §8Fly (double tap space) to start moving." : ""));
	}

	public static void stop(boolean say) {
		boolean was = !target.isEmpty();
		target = "";
		if (say) PlayerEsp.say(was ? "§7Stopped following." : "§7You weren't following anyone.");
	}

	public static void tick(Minecraft mc) {
		if (target.isEmpty()) return;
		if (!Staff.is() || mc.player == null || mc.level == null) {
			target = "";
			return;
		}
		Player p = find(mc, target);
		if (p == null) {
			if (++lostTicks > 100) {
				PlayerEsp.say("§7Lost §b" + target + "§7, so I stopped following.");
				target = "";
			}
			return;
		}
		lostTicks = 0;
		// Their speed from how far they moved this tick, smoothed so a jittery update doesn't jerk you.
		Vec3 pos = p.position();
		Vec3 step = pos.subtract(last);
		last = pos;
		velocity = velocity.scale(0.6).add(step.scale(0.4));
		Vec3 flat = new Vec3(velocity.x, 0, velocity.z);
		if (flat.length() > 0.04) heading = flat.normalize();
		if (!mc.player.getAbilities().flying) {
			if (!pausedNoted) {
				pausedNoted = true;
				PlayerEsp.say("§7Fly to follow §b" + target + "§7; I only move you while you're flying.");
			}
			return;
		}
		pausedNoted = false;
		double dist = Config.get().followDistance;
		Vec3 want = new Vec3(pos.x - heading.x * dist, pos.y, pos.z - heading.z * dist);
		Vec3 error = want.subtract(mc.player.position());
		double speed = velocity.length();
		// Their pace plus a pull toward the spot behind them, never faster than a little over their speed.
		Vec3 move = velocity.add(error.scale(0.22));
		double cap = Math.min(3.0, Math.max(0.25, speed * 1.35 + 0.12));
		if (move.length() > cap) move = move.normalize().scale(cap);
		if (error.length() < 0.2 && speed < 0.03) move = Vec3.ZERO;
		mc.player.setDeltaMovement(move);
	}
}
