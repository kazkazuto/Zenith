package dev.zenith.feature.combat;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.World;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.HashMap;
import java.util.Map;

/** Outlines shiny End nodes, found by the portal and witch particles the server puts on their faces. */
public final class EndNodes extends Feature {
	private static EndNodes instance;
	private static final double RANGE = 24 * 24;

	private final ColorSetting color = add(new ColorSetting("color", "Color", "The outline's color.", 0xFFFF5A1F));
	private final BoolSetting rgb = add(new BoolSetting("rgb", "RGB", "A moving rainbow instead of that color.", false));
	private final BoolSetting fill = add(new BoolSetting("fill", "Fill", "Tints the block as well as outlining it.", true));
	private final BoolSetting walls = add(new BoolSetting("walls", "Through walls", "Shows nodes even behind blocks.", false));

	private static final class Node {
		long last, confirmed, burstAt;
		int portal, witch, bursts;
	}

	private final Map<BlockPos, Node> nodes = new HashMap<>();
	private Object level;

	public EndNodes() {
		super("endNodes", "Shiny End Nodes", "Highlights shiny nodes in the End.", Category.COMBAT, true);
		instance = this;
	}

	@Override
	public void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || mc.level != level || !enabled()) {
				level = mc.level;
				nodes.clear();
				return;
			}
			long now = System.currentTimeMillis();
			nodes.entrySet().removeIf(entry -> now - entry.getValue().last > 5_000
					|| mc.level.getBlockState(entry.getKey()).is(Blocks.BEDROCK));
		});
		World.paintFrame(() -> {
			if (!enabled() || !Area.inEnd()) return;
			Minecraft mc = Minecraft.getInstance();
			long now = System.currentTimeMillis();
			int c = rgb.on() ? java.awt.Color.HSBtoRGB(now % 3000 / 3000f, 0.8f, 1f) : color.argb() | 0xFF000000;
			nodes.forEach((pos, n) -> {
				if (now - n.confirmed > 5_000 || mc.player.distanceToSqr(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5) > RANGE) return;
				var state = mc.level.getBlockState(pos);
				if (!state.isAir() && !state.is(Blocks.BEDROCK)) World.box(new AABB(pos).inflate(.02), c, true, fill.on(), walls.on());
			});
		});
	}

	/** From the particle packet: a burst of 8 over a mined-out node, or single motes just off a node's face. */
	public static void particle(ClientboundLevelParticlesPacket p) {
		if (instance != null) instance.seen(p);
	}

	private void seen(ClientboundLevelParticlesPacket p) {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || mc.level == null || mc.player == null || !Area.inEnd()) return;
		boolean portal = p.getParticle().getType() == ParticleTypes.PORTAL;
		if (!portal && p.getParticle().getType() != ParticleTypes.WITCH) return;
		double x = p.getX(), y = p.getY(), z = p.getZ();
		if (mc.player.distanceToSqr(x, y, z) > RANGE) return;
		double fx = x - Math.floor(x), fy = y - Math.floor(y), fz = z - Math.floor(z);
		boolean burst = portal && p.getCount() == 8 && near(fx, .5) && near(fy, .1) && near(fz, .5) && near(p.getXDist(), .35)
				&& near(p.getYDist(), .25) && near(p.getZDist(), .35) && near(p.getMaxSpeed(), 0);
		BlockPos pos = burst || near(fy, .25) ? BlockPos.containing(x, y - 1, z)
				: near(fy, .75) ? BlockPos.containing(x, y + 1, z)
				: near(fx, .25) ? BlockPos.containing(x - 1, y, z)
				: near(fx, .75) ? BlockPos.containing(x + 1, y, z)
				: near(fz, .25) ? BlockPos.containing(x, y, z - 1)
				: near(fz, .75) ? BlockPos.containing(x, y, z + 1) : null;
		if (pos == null) return;
		var state = mc.level.getBlockState(pos);
		if (burst ? !state.is(Blocks.SANDSTONE) && !state.is(Blocks.BLACK_CONCRETE) : !state.is(Blocks.END_STONE) && !state.is(Blocks.OBSIDIAN)) return;
		if (nodes.size() >= 128 && !nodes.containsKey(pos)) return;
		Node n = nodes.computeIfAbsent(pos, k -> new Node());
		long now = System.currentTimeMillis();
		if (now - n.last > 8_000) n.portal = n.witch = 0;
		n.last = now;
		if (burst) {
			if (now - n.burstAt > 3_000) n.bursts = 0;
			n.burstAt = now;
			if (++n.bursts >= 2) n.confirmed = now;
		} else {
			if (portal) n.portal++;
			else n.witch++;
			if (n.portal >= 5 && n.witch >= 5) {
				n.confirmed = now;
				n.portal = n.witch = 0;
			}
		}
	}

	private static boolean near(double a, double b) {
		return Math.abs(a - b) < .001;
	}
}
