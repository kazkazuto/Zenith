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
	private static int lostTicks, stuckTicks, tpCooldown;
	private static double lastGap;
	private static Vec3 smPos = Vec3.ZERO, lastMove = Vec3.ZERO;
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
		// Always teleport to them first (they're usually moving fast), then follow once they're in sight.
		if (mc.player != null && mc.player.connection != null) {
			mc.player.connection.sendCommand("tp " + (p != null ? p.getGameProfile().name() : name));
		}
		if (p == null) {
			target = name;
			last = mc.player == null ? Vec3.ZERO : mc.player.position();
			smPos = last;
			lastMove = Vec3.ZERO;
			velocity = Vec3.ZERO;
			lostTicks = 0;
			stuckTicks = 0;
			tpCooldown = 40;
			lastGap = 0;
			pausedNoted = false;
			PlayerEsp.say("§7Teleporting to §b" + name + "§7, then following. §f/follow off§7 to stop.");
			return;
		}
		target = p.getGameProfile().name();
		last = p.position();
		smPos = p.position();
		lastMove = Vec3.ZERO;
		velocity = Vec3.ZERO;
		Vec3 look = p.getLookAngle();
		heading = new Vec3(look.x, 0, look.z).lengthSqr() > 1e-4 ? new Vec3(look.x, 0, look.z).normalize() : new Vec3(0, 0, 1);
		lostTicks = 0;
		stuckTicks = 0;
		tpCooldown = 0;
		lastGap = 0;
		pausedNoted = false;
		PlayerEsp.say("§7Following §b" + target + "§7, §f" + Config.get().followDistance + "§7 blocks behind. §f/follow off§7 to stop."
				+ (mc.player != null && !mc.player.getAbilities().flying ? " §8Fly (double tap space) to start moving." : ""));
	}

	/** The game mode you were in before following with noclip, to go back to; null when noclip isn't in use. */
	private static String before;

	/** Whether noclip is on now: staff, following someone, flying, with the setting on. */
	public static boolean noclipping() {
		Minecraft mc = Minecraft.getInstance();
		return !target.isEmpty() && Config.get().followNoclip && Staff.is() && mc.player != null && mc.player.getAbilities().flying;
	}

	/**
	 * (Unused now: kept off.) Noclip while following: spectator mode for the follow (the server's own noclip, so nothing catches you and the
	 * server agrees), and back to the mode you were in when you stop.
	 */
	private static void noclip(Minecraft mc, boolean on) {
		if (mc.player == null || mc.player.connection == null || mc.gameMode == null) return;
		if (on && false && before == null) {
			var mode = mc.gameMode.getPlayerMode();
			if (mode == net.minecraft.world.level.GameType.SPECTATOR) return;
			before = mode.getName();
			mc.player.connection.sendCommand("gamemode spectator");
		} else if (!on && before != null) {
			mc.player.connection.sendCommand("gamemode " + before);
			before = null;
		}
	}

	public static void stop(boolean say) {
		boolean was = !target.isEmpty();
		target = "";
		noclip(Minecraft.getInstance(), false);
		if (say) PlayerEsp.say(was ? "§7Stopped following." : "§7You weren't following anyone.");
	}

	public static void tick(Minecraft mc) {
		if (target.isEmpty() || Afk.active()) return;
		if (!Staff.is() || mc.player == null || mc.level == null) {
			target = "";
			return;
		}
		Player p = find(mc, target);
		if (p == null) {
			if (++lostTicks > 100) {
				PlayerEsp.say("§7Lost §b" + target + "§7, so I stopped following.");
				stop(false);
			}
			return;
		}
		if (lostTicks > 0 && last.distanceTo(p.position()) > 8) {
			last = p.position();
			smPos = last;
		}
		lostTicks = 0;
		// Their speed from how far they moved this tick, smoothed so a jittery update doesn't jerk you.
		double smooth = Config.get().followSmooth / 100.0;
		double alpha = 1.0 - 0.94 * smooth;
		Vec3 raw = p.position();
		Vec3 step = raw.subtract(last);
		last = raw;
		// The spot they're at, eased so a tiny shuffle doesn't move the target.
		smPos = smPos.add(raw.subtract(smPos).scale(alpha));
		Vec3 pos = smPos;
		double keep = 0.6 + 0.35 * smooth;
		velocity = velocity.scale(keep).add(step.scale(1 - keep));
		Vec3 flat = new Vec3(velocity.x, 0, velocity.z);
		if (flat.length() > 0.04 + 0.06 * smooth) {
			Vec3 h = heading.add(flat.normalize().subtract(heading).scale(Math.max(0.08, alpha)));
			if (h.lengthSqr() > 1e-4) heading = h.normalize();
		}
		// Landed (a /tp onto the ground, or brushing the floor): straight back to flying, as a double tap of space would.
		if (!mc.player.getAbilities().flying && mc.player.getAbilities().mayfly) {
			mc.player.getAbilities().flying = true;
			mc.player.onUpdateAbilities();
			mc.player.setDeltaMovement(mc.player.getDeltaMovement().x, 0.42, mc.player.getDeltaMovement().z);
		}
		if (!mc.player.getAbilities().flying) {
			if (!pausedNoted) {
				pausedNoted = true;
				PlayerEsp.say("§7Fly to follow §b" + target + "§7; I only move you while you're flying.");
			}
			return;
		}
		pausedNoted = false;
		double dist = Config.get().followDistance;
		double wantX = pos.x - heading.x * dist, wantZ = pos.z - heading.z * dist;
		double wantY = pos.y + Config.get().followHeight;
		// Stay clear of the floor: touching it drops you out of flight, so lift the spot above whatever is below it.
		double floor = floorBelow(mc, wantX, wantY, wantZ);
		wantY = Math.max(wantY, floor + CLEARANCE);
		Vec3 want = new Vec3(wantX, wantY, wantZ);
		Vec3 error = want.subtract(mc.player.position());
		double speed = velocity.length();
		// Their pace plus a pull toward the spot behind them, never faster than a little over their speed.
		Vec3 move = velocity.add(error.scale(0.22));
		double cap = Math.min(3.0, Math.max(0.25, speed * 1.35 + 0.12));
		if (move.length() > cap) move = move.normalize().scale(cap);
		if (error.length() < 0.2 && speed < 0.03) move = Vec3.ZERO;
		// And the same for where you are right now, in case the path dips toward the ground on the way.
		double below = floorBelow(mc, mc.player.getX(), mc.player.getY(), mc.player.getZ());
		if (mc.player.getY() - below < CLEARANCE - 0.5 && move.y < 0.25) move = new Vec3(move.x, 0.25, move.z);
		// Ease from last tick's movement so the speed never jumps.
		move = lastMove.add(move.subtract(lastMove).scale(Math.max(0.15, alpha)));
		lastMove = move;
		mc.player.setDeltaMovement(move);
		// Stuck: far from the spot, trying to move, and not getting any closer for a while, so teleport to them.
		if (tpCooldown > 0) tpCooldown--;
		double gap = error.length();
		boolean trying = gap > 2.5 && move.length() > 0.1;
		// Stuck: bumping into a wall counts triple, and way behind (they're off and away) is stuck at once.
		if (trying && gap > lastGap - 0.03) stuckTicks += mc.player.horizontalCollision || mc.player.verticalCollision ? 3 : 1;
		else stuckTicks = 0;
		lastGap = gap;
		int limit = Math.max(6, Config.get().followStuck * 10);
		if (gap > 40) stuckTicks = limit;
		if (Config.get().followStuck > 0 && stuckTicks >= limit && tpCooldown == 0 && mc.player.connection != null) {
			mc.player.connection.sendCommand("tp " + target);
			stuckTicks = 0;
			tpCooldown = 30;
			PlayerEsp.say("§7Stuck, so I teleported you to §b" + target + "§7.");
		}
	}

	/** Blocks of space to keep between you and the ground. */
	private static final double CLEARANCE = 2.5;

	/** The top of the highest solid block at or below a spot, looking down up to 8 blocks; far below if there is none. */
	private static double floorBelow(Minecraft mc, double x, double y, double z) {
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z), top = (int) Math.floor(y);
		for (int by = top; by > top - 8; by--) {
			if (mc.level.getBlockState(new net.minecraft.core.BlockPos(bx, by, bz)).blocksMotion()) return by + 1;
		}
		return y - 100;
	}
}
