package dev.zenith.feature.dungeon;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.World;
import dev.zenith.feature.Panel;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The blood room: a countdown to the Watcher's first mob, where each thrown skull will stop (so you can aim at the spot
 * before the mob is there), and your best time from the start of a run to the blood door.
 */
public final class BloodRoom extends Panel {
	private static final String DOOR = "The BLOOD DOOR has been opened!";
	private static final Pattern SPAWN = Pattern.compile("^\\[BOSS] The Watcher: Let's see how you handle (.+?)\\.?$");
	private static final Pattern FLOOR = Pattern.compile("\\(([FM][1-7])\\)");

	private final BoolSetting countdown = add(new BoolSetting("countdown", "First spawn countdown", "Counts down from the blood door to the first mob.", true));
	private final BoolSetting predict = add(new BoolSetting("predict", "Show where mobs will be", "Boxes the spot in the air where a thrown skull will turn into its mob, with the time left.", true));
	private final BoolSetting tracer = add(new BoolSetting("tracer", "Line to the spot", "A line from you to the soonest one.", false));
	private final ColorSetting color = add(new ColorSetting("color", "Color", "The box and line.", 0xFFFF5555));
	private final BoolSetting rush = add(new BoolSetting("rush", "Blood rush time", "Says how long the blood door took, and your best for the floor.", true));
	/** Best blood rush per floor, in tenths of a second, kept with the settings. */
	private final Map<String, IntSetting> best = new HashMap<>();

	/** One skull in flight: it rests, then flies in a straight line, 40 steps of 0.4 or 20 of 0.6. */
	private static final class Flight {
		final Vec3 origin;
		Vec3 last, end;
		int seen, moved, left;
		boolean rejected, resting, began, slow = true, fast = true;

		Flight(Vec3 first, int tick) {
			origin = last = first;
			seen = tick;
		}

		void see(Vec3 p, int tick) {
			if (rejected || tick <= seen) return;
			seen = tick;
			if (p.distanceTo(last) < .003) {
				if (!began) resting = true;
				return;
			}
			if (!resting) {
				rejected = true;
				return;
			}
			double d = origin.distanceTo(p);
			began = true;
			if (d < .35) {
				rejected = true;
				return;
			}
			slow &= fits(d, .4, 40);
			fast &= fits(d, .6, 20);
			last = p;
			moved = tick;
			if (slow == fast) {
				end = null;
				if (!slow) rejected = true;
				return;
			}
			double step = slow ? .4 : .6;
			left = (slow ? 40 : 20) - (int) Math.round(d / step);
			if (left <= 0) {
				rejected = true;
				return;
			}
			end = p.add(p.subtract(origin).scale(left * step / d));
		}

		private static boolean fits(double d, double step, int total) {
			long n = Math.round(d / step);
			return n >= 1 && n < total && Math.abs(d - n * step) < .015;
		}
	}

	private final Map<Integer, Flight> flights = new HashMap<>();
	private long openedAt, startedAt, expected = 10_000;
	private boolean watching;
	private int ticks;
	private Object level;

	public BloodRoom() {
		super("bloodRoom", "Blood Room", "First spawn countdown, where mobs will appear, and your blood rush best.", Category.DUNGEONS, true, 0.45f, 0.6f);
		for (String floor : new String[]{"F1", "F2", "F3", "F4", "F5", "F6", "F7", "M1", "M2", "M3", "M4", "M5", "M6", "M7"})
			best.put(floor, add(new IntSetting("pb" + floor, floor + " best", "", 0, 0, 36_000, "")));
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> line(l.text().trim()));
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		World.paint(this::paint);
	}

	private void reset() {
		flights.clear();
		openedAt = 0;
		watching = false;
	}

	private void line(String line) {
		if (!enabled()) return;
		if (line.matches("Dungeon starts in 1 second\\.")) {
			reset();
			startedAt = System.currentTimeMillis() + 1_000;
		} else if (line.equals(DOOR)) {
			openedAt = System.currentTimeMillis();
			watching = true;
			rushed();
		} else if (line.startsWith("[BOSS] The Watcher:")) {
			if (line.contains("proven yourself") || line.contains("I have more important matters")) reset();
			else if (line.contains("That will be enough for now") || line.contains("That will have to do")) watching = false;
			else {
				watching = true;
				Matcher m = SPAWN.matcher(line);
				if (openedAt != 0 && m.matches() && !line.contains("you can handle this")) {
					long took = System.currentTimeMillis() - openedAt;
					// Remembered for the next run's countdown, unless it was a reconnect.
					if (took > 1_000 && took < 60_000) expected = took;
					openedAt = 0;
				}
			}
		}
	}

	private void rushed() {
		if (!rush.on() || startedAt == 0) return;
		long tenths = Math.max(0, (openedAt - startedAt) / 100);
		startedAt = 0;
		String floor = null;
		for (String s : Area.sidebar()) {
			Matcher m = FLOOR.matcher(s);
			if (m.find()) floor = m.group(1);
		}
		IntSetting pb = floor == null ? null : best.get(floor);
		boolean record = pb != null && (pb.get() == 0 || tenths < pb.get());
		if (record) {
			pb.set((int) tenths);
			dev.zenith.core.Features.save();
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§4Blood rush §f" + seconds(tenths * 100)
				+ (pb == null ? "" : record ? " §a(new " + floor + " best)" : " §7(" + floor + " best " + seconds(pb.get() * 100L) + ")")));
	}

	private static String seconds(long ms) {
		return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
	}

	private static boolean head(ItemStack s) {
		return s.is(Items.PLAYER_HEAD) || s.is(Items.SKELETON_SKULL) || s.is(Items.WITHER_SKELETON_SKULL)
				|| s.is(Items.ZOMBIE_HEAD) || s.is(Items.CREEPER_HEAD) || s.is(Items.PIGLIN_HEAD);
	}

	private void tick(Minecraft mc) {
		ticks++;
		if (mc.level != level) {
			level = mc.level;
			reset();
		}
		if (openedAt != 0 && System.currentTimeMillis() - openedAt > expected + 30_000) openedAt = 0;
		if (!enabled() || !predict.on() || !watching || mc.level == null || mc.player == null || !Area.inDungeon()) {
			flights.clear();
			return;
		}
		List<Display.ItemDisplay> skulls = new ArrayList<>();
		mc.level.getEntities(EntityType.ITEM_DISPLAY, mc.player.getBoundingBox().inflate(40),
				e -> e.isAlive() && e.getVehicle() == null && head(e.getItemStack()), skulls, 96);
		for (Display.ItemDisplay s : skulls) {
			var glide = s.getInterpolation();
			Vec3 at = glide == null ? s.position() : glide.position();
			Flight f = flights.get(s.getId());
			if (f == null) flights.put(s.getId(), new Flight(at, ticks));
			else f.see(at, ticks);
		}
		flights.entrySet().removeIf(e -> {
			Entity still = mc.level.getEntity(e.getKey());
			return still == null || !still.isAlive();
		});
	}

	private void paint() {
		if (!enabled() || !predict.on()) return;
		int c = color.argb() | 0xFF000000;
		Flight soonest = null;
		for (Flight f : flights.values()) {
			if (f.rejected || f.end == null || ticks - f.moved > 3) continue;
			AABB box = new AABB(f.end.x - .4, f.end.y - .2, f.end.z - .4, f.end.x + .4, f.end.y + 1.8, f.end.z + .4);
			World.box(box, c, true, true, true);
			World.text(f.end.add(0, 2.2, 0), String.format(Locale.ROOT, "%.1fs", f.left / 20.0), 0xFFFFFFFF);
			if (soonest == null || f.left < soonest.left) soonest = f;
		}
		if (tracer.on() && soonest != null) World.tracer(soonest.end, c);
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("First spawn", "4.2s", 0xFFFFFFFF));
		long left = openedAt + expected - System.currentTimeMillis();
		if (!countdown.on() || openedAt == 0 || left <= 0) return List.of();
		return List.of(new Row("First spawn", seconds(left), left < 3_000 ? 0xFFFF5555 : 0xFFFFFFFF));
	}
}
