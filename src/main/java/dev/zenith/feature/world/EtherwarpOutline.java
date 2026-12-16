package dev.zenith.feature.world;

import dev.zenith.core.Category;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.core.World;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ChoiceSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** While you sneak with an Etherwarp item, boxes the block you'd warp onto. */
public final class EtherwarpOutline extends Feature {
	public enum Style { OUTLINE, FILLED, BOTH }

	private static final Pattern RANGE = Pattern.compile("up to (\\d+) blocks");
	private static final int[][] EDGES = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};

	private final ChoiceSetting<Style> style = add(new ChoiceSetting<>("style", "Style", "Edges, a filled box, or both.", Style.BOTH));
	private final ColorSetting color = add(new ColorSetting("color", "Color", "Where you can warp.", 0xFF8C7BFF));
	private final BoolSetting rgb = add(new BoolSetting("rgb", "RGB", "A flowing rainbow instead of that color.", false));
	private final BoolSetting blocked = add(new BoolSetting("showBlocked", "Show when blocked", "Boxes a block you can't warp onto too, in its own color.", true));
	private final ColorSetting blockedColor = add(new ColorSetting("blockedColor", "Blocked color", "Where the warp would fail.", 0xFFFF5555));
	private final IntSetting width = add(new IntSetting("width", "Line width", "How thick the edges are.", 2, 1, 6, ""));

	private ItemStack lastStack;
	private int lastRange;

	public EtherwarpOutline() {
		super("etherwarpOutline", "Etherwarp Outline", "Boxes the block Etherwarp will take you to.", Category.WORLD, true);
	}

	@Override
	public void init() {
		World.paint(this::paint);
	}

	/** How far the item in hand can warp, from its description, 0 when it can't. */
	private int range(ItemStack s) {
		if (s == lastStack) return lastRange;
		lastStack = s;
		lastRange = 0;
		var lore = s.get(DataComponents.LORE);
		if (lore == null) return 0;
		boolean ether = false;
		for (var c : lore.lines()) {
			String line = Text.plain(c);
			ether |= line.contains("Etherwarp");
			if (!ether) continue;
			Matcher m = RANGE.matcher(line);
			if (m.find()) return lastRange = Integer.parseInt(m.group(1));
		}
		return 0;
	}

	private static boolean open(Level level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	private void paint() {
		Minecraft mc = Minecraft.getInstance();
		if (!enabled() || mc.screen != null || !mc.player.isShiftKeyDown()) return;
		int reach = range(mc.player.getMainHandItem());
		if (reach <= 0) return;
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		Vec3 eye = mc.player.getEyePosition(pt), dir = mc.player.getViewVector(pt);
		BlockPos last = null;
		for (double d = 0; d <= reach; d += 0.1) {
			BlockPos pos = BlockPos.containing(eye.add(dir.scale(d)));
			if (pos.equals(last)) continue;
			last = pos;
			if (open(mc.level, pos)) continue;
			boolean fits = open(mc.level, pos.above()) && open(mc.level, pos.above(2));
			if (!fits && !blocked.on()) return;
			var shape = mc.level.getBlockState(pos).getShape(mc.level, pos);
			draw((shape.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : shape.bounds()).move(pos), fits);
			return;
		}
	}

	private void draw(AABB box, boolean fits) {
		boolean rainbow = fits && rgb.on();
		double phase = System.currentTimeMillis() % 3000 / 3000.0;
		int c = rainbow ? 0xFF000000 | Mth.hsvToRgb((float) phase, 0.85f, 1f) : (fits ? color.argb() : blockedColor.argb()) | 0xFF000000;
		if (style.get() != Style.OUTLINE) World.box(box, c, false, true, true);
		if (style.get() == Style.FILLED) return;
		for (int[] e : EDGES) {
			Vec3 a = corner(box, e[0]), b = corner(box, e[1]);
			if (!rainbow) {
				World.line(a, b, c, width.get(), true);
				continue;
			}
			for (int k = 0; k < 4; k++) {
				Vec3 from = a.lerp(b, k / 4.0), to = a.lerp(b, (k + 1) / 4.0);
				double along = (from.x - box.minX + from.y - box.minY + from.z - box.minZ) / 3;
				World.line(from, to, 0xFF000000 | Mth.hsvToRgb((float) ((phase + along * .75) % 1), 0.85f, 1f), width.get(), true);
			}
		}
	}

	private static Vec3 corner(AABB b, int i) {
		return new Vec3((i & 1) == 0 ? b.minX : b.maxX, (i & 2) == 0 ? b.minY : b.maxY, (i & 4) == 0 ? b.minZ : b.maxZ);
	}
}
