package dev.zenith.feature.mining;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Items;
import dev.zenith.core.World;
import dev.zenith.setting.ActionSetting;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Learns which extra blocks your Mining Spread usually breaks: for each block you mine, what turns to bedrock at the
 * same moment is counted, per face. Only neighbors that go at least half the time are shown.
 */
public final class MiningSpread extends Feature {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("zenith").resolve("spread2.json");
	private static final int REACH = 3;
	/** Breaks on a face before anything is shown, and the share of them a block must have gone in. */
	private static final int ENOUGH = 8;
	private static final double OFTEN = 0.5;

	private final BoolSetting show = add(new BoolSetting("show", "Show spread blocks", "Highlights the blocks learned to break along with the one you're mining.", true));
	private final BoolSetting learn = add(new BoolSetting("learn", "Learn from mining", "Watches nearby blocks turn into bedrock and remembers where.", true));
	private final ColorSetting color = add(new ColorSetting("color", "Color", "The highlight.", 0xFF55FF88));

	/** What one face has shown: how many blocks were mined on it, and how often each neighbor went with them. */
	private static final class Face {
		int breaks;
		Map<String, int[]> seen = new HashMap<>();
	}

	private Map<String, Face> learned = new HashMap<>();
	private BlockPos origin;
	private String key;
	/** When the aimed block was seen broken: what goes with it goes at once. */
	private long brokeAt;
	private final Map<BlockPos, Block> before = new HashMap<>();
	private long started;
	private boolean dirty;

	public MiningSpread() {
		super("miningSpread", "Mining Spread", "Shows the extra blocks your Mining Spread will break.", Category.MINING, true);
		add(new ActionSetting("forget", "Forget what was learned", "Start over, after changing gear.", "Clear", () -> {
			learned.clear();
			dirty = true;
		}));
	}

	@Override
	public void init() {
		load();
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		World.paint(this::paint);
	}

	private static boolean mining(Minecraft mc) {
		if (mc.screen != null || mc.player == null || !mc.options.keyAttack.isDown()) return false;
		var held = mc.player.getMainHandItem();
		String name = Items.name(held).toLowerCase(Locale.ROOT);
		return held.is(ItemTags.PICKAXES) || name.contains("drill") || name.contains("pickaxe");
	}

	private static boolean holding(Minecraft mc) {
		if (mc.screen != null || mc.player == null) return false;
		var held = mc.player.getMainHandItem();
		String name = Items.name(held).toLowerCase(Locale.ROOT);
		return held.is(ItemTags.PICKAXES) || name.contains("drill") || name.contains("pickaxe");
	}

	private void tick(Minecraft mc) {
		if (!enabled() || mc.level == null || mc.player == null) {
			origin = null;
			return;
		}
		long now = System.currentTimeMillis();
		if (origin != null && gone(mc, origin) && brokeAt == 0) brokeAt = now;
		// A fifth of a second after it broke, whatever went with it has.
		if (origin != null && brokeAt != 0 && now - brokeAt >= 200) {
			record(mc);
			origin = null;
		}
		if (origin != null && brokeAt == 0 && now - started > 4_000) origin = null;
		if (!mc.options.keyAttack.isDown() || !holding(mc)) {
			if (dirty) save();
			return;
		}
		if (!learn.on() || origin != null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
		BlockPos at = hit.getBlockPos();
		if (gone(mc, at)) return;
		before.clear();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-REACH, -REACH, -REACH), at.offset(REACH, REACH, REACH))) {
			var state = mc.level.getBlockState(p);
			if (!state.isAir() && !state.is(Blocks.BEDROCK)) before.put(p.immutable(), state.getBlock());
		}
		origin = at.immutable();
		key = hit.getDirection().getName();
		started = now;
		brokeAt = 0;
	}

	private static boolean gone(Minecraft mc, BlockPos at) {
		var state = mc.level.getBlockState(at);
		return state.isAir() || state.is(Blocks.BEDROCK);
	}

	/** One mined block: every neighbor that was there counts as seen, and as taken if it went too. */
	private void record(Minecraft mc) {
		if (!learn.on()) return;
		Face face = learned.computeIfAbsent(key, k -> new Face());
		face.breaks++;
		for (BlockPos p : before.keySet()) {
			if (p.equals(origin)) continue;
			BlockPos off = p.subtract(origin);
			int[] n = face.seen.computeIfAbsent(off.getX() + "," + off.getY() + "," + off.getZ(), k -> new int[2]);
			n[0]++;
			if (mc.level.getBlockState(p).is(Blocks.BEDROCK)) n[1]++;
		}
		dirty = true;
	}

	private void paint() {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || !show.on() || !holding(mc) || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
		Face face = learned.get(hit.getDirection().getName());
		if (face == null || face.breaks < ENOUGH) return;
		int c = color.argb() | 0xFF000000;
		for (var e : face.seen.entrySet()) {
			int[] n = e.getValue();
			if (n[0] < ENOUGH / 2 || n[1] < n[0] * OFTEN) continue;
			String[] p = e.getKey().split(",");
			BlockPos at = hit.getBlockPos().offset(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
			var state = mc.level.getBlockState(at);
			if (!state.isAir() && !state.is(Blocks.BEDROCK) && mineable(state) && visible(mc, at)) World.block(at, c, false, false);
		}
	}

	/** Out of a wormhole only these can be mined. */
	private static boolean mineable(net.minecraft.world.level.block.state.BlockState state) {
		if (WormholeExplorer.inside()) return true;
		return state.is(Blocks.END_STONE) || state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN) || state.is(Blocks.AMETHYST_BLOCK)
				|| state.is(Blocks.BUDDING_AMETHYST) || state.is(Blocks.AMETHYST_CLUSTER);
	}

	/** Whether one of the block's faces that look your way has nothing between it and your eyes. */
	private static boolean visible(Minecraft mc, BlockPos at) {
		var eye = mc.player.getEyePosition();
		var centre = net.minecraft.world.phys.Vec3.atCenterOf(at);
		for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
			var face = centre.add(side.getStepX() * .48, side.getStepY() * .48, side.getStepZ() * .48);
			// A face pointing away from you can't be seen.
			if ((eye.x - face.x) * side.getStepX() + (eye.y - face.y) * side.getStepY() + (eye.z - face.z) * side.getStepZ() <= 0) continue;
			var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, face, net.minecraft.world.level.ClipContext.Block.OUTLINE,
					net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
			if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(at)) return true;
		}
		return false;
	}

	private void load() {
		if (!Files.exists(FILE)) return;
		try {
			Map<String, Face> saved = new Gson().fromJson(Files.readString(FILE), new TypeToken<Map<String, Face>>() {
			}.getType());
			if (saved != null) learned = saved;
		} catch (IOException | RuntimeException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't read {}", FILE, e);
		}
	}

	private void save() {
		dirty = false;
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, new Gson().toJson(learned));
		} catch (IOException e) {
			dev.zenith.Zenith.LOG.warn("Couldn't save {}", FILE, e);
		}
	}
}
