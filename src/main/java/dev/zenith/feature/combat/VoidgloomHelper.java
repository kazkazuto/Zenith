package dev.zenith.feature.combat;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Text;
import dev.zenith.core.World;
import dev.zenith.feature.Panel;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.ColorSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * For your Voidgloom Seraph (and the Riftborn one): shield hits and health, a box and line to it, the Yang Glyph,
 * Nukekubi heads and the radiation beams. The server names the boss in a text above it, which is what's read.
 */
public final class VoidgloomHelper extends Panel {
	private static final Pattern NAME = Pattern.compile("(Voidgloom Seraph|Riftborn Seraph)(?: (IV|III|II|I|V))?\\s+(\\d[\\d.,]*[kKmMbB]?)/(\\d[\\d.,]*[kKmMbB]?)\\u2764(?:\\s+(\\d+) Hits?)?");
	private static final long RADIATION_MS = 8_200;

	private final BoolSetting highlight = add(new BoolSetting("highlight", "Highlight the boss", "A box around your boss.", true));
	private final BoolSetting tracer = add(new BoolSetting("tracer", "Line to the boss", "A line from you to your boss.", true));
	private final BoolSetting glyph = add(new BoolSetting("glyph", "Yang Glyph", "Box and line to the glyph (the beacon).", true));
	private final BoolSetting heads = add(new BoolSetting("heads", "Nukekubi heads", "Box and line to each head.", true));
	private final BoolSetting beams = add(new BoolSetting("beams", "Highlight beams", "Colors the radiation beams and rings the range you have to stay in.", true));
	private final BoolSetting alert = add(new BoolSetting("alert", "Beams warning", "Big BEAMS text and a ping when they start.", true));
	private final ColorSetting color = add(new ColorSetting("color", "Color", "Boxes and lines.", 0xFFB15CFF));
	private final ColorSetting beamColor = add(new ColorSetting("beamColor", "Beam color", "The radiation beams.", 0xFFFF26CB));

	private boolean fighting, radiating;
	private Entity boss;
	private String label = "", health = "";
	private int hits = -1, ticks;
	private long seen, claimUntil, radiationAt;
	private final List<BlockPos> beacons = new ArrayList<>();
	private Object level;

	public VoidgloomHelper() {
		super("voidgloomHelper", "Voidgloom Helper", "Shield hits, health, glyph, heads and beams for your Voidgloom.", Category.COMBAT, true, 0.5f, 0.2f);
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> {
			String line = l.text();
			if (Chat.said(line)) return;
			if (line.contains("SLAYER BOSS SPAWNING")) {
				fighting = true;
				boss = null;
				claimUntil = System.currentTimeMillis() + 15_000;
			} else if (line.contains("SLAYER BOSS SLAIN") || line.contains("SLAYER QUEST FAILED") || line.contains("Slayer quest cancelled")) over();
			else if (line.contains("BROKEN HEART RADIATION") && enabled() && boss != null) {
				radiationAt = System.currentTimeMillis();
				Minecraft mc = Minecraft.getInstance();
				if (alert.on() && mc.player != null) {
					mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 1f, 1.6f);
					mc.gui.setTimes(2, 30, 8);
					mc.gui.setSubtitle(Component.literal("§7stay within 15 blocks"));
					mc.gui.setTitle(Component.literal("§dBEAMS"));
				}
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		World.paintFrame(this::paint);
	}

	private void over() {
		fighting = false;
		boss = null;
		radiationAt = 0;
		beacons.clear();
	}

	private static String read(Entity e) {
		if (e instanceof Display.TextDisplay d) return Text.plain(d.getText());
		return e.getCustomName() == null ? "" : Text.plain(e.getCustomName());
	}

	/** The boss's name line, on the entity itself or on a text riding it. */
	private static Matcher tag(Entity e) {
		Matcher m = NAME.matcher(read(e));
		if (m.find()) return m;
		for (Entity rider : e.getPassengers()) {
			if (!(rider instanceof Display.TextDisplay)) continue;
			m = NAME.matcher(read(rider));
			if (m.find()) return m;
		}
		return null;
	}

	private void tick(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			over();
			return;
		}
		if (!enabled() || !fighting || mc.level == null || mc.player == null) return;
		long now = System.currentTimeMillis();
		if (boss != null && boss.isRemoved()) boss = null;
		// Yours is the one that appears by you right after your quest says so.
		if (boss == null && now < claimUntil) {
			double best = 100;
			for (Entity e : mc.level.entitiesForRendering()) {
				double d = e.distanceToSqr(mc.player);
				if (d < best && tag(e) != null) {
					best = d;
					boss = e;
				}
			}
		}
		if (boss == null) return;
		Matcher m = tag(boss);
		if (m == null) return;
		label = m.group(1).startsWith("Rift") ? "Riftborn Seraph" : "Seraph " + (m.group(2) == null ? "" : m.group(2));
		health = m.group(3) + "/" + m.group(4);
		hits = m.group(5) == null ? -1 : Integer.parseInt(m.group(5));
		radiating = read(boss).contains("Radiation") || boss.getPassengers().stream().anyMatch(p -> read(p).contains("Radiation")) || now - radiationAt < RADIATION_MS;
		seen = now;
		if (++ticks % 5 != 0) return;
		beacons.clear();
		if (!glyph.on()) return;
		BlockPos at = mc.player.blockPosition();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-12, -6, -12), at.offset(12, 6, 12)))
			if (mc.level.getBlockState(p).is(Blocks.BEACON)) beacons.add(p.immutable());
	}

	private boolean up() {
		return enabled() && fighting && boss != null && !boss.isRemoved() && System.currentTimeMillis() - seen < 2_000;
	}

	private static boolean isHead(Entity e) {
		String name = read(e).toLowerCase(Locale.ROOT);
		if (name.contains("nukekubi") || name.contains("nukubi")) return true;
		if (!(e instanceof ArmorStand stand)) return false;
		ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
		return head.is(Items.PLAYER_HEAD) && (e.getCustomName() == null || dev.zenith.core.Items.name(head).toLowerCase(Locale.ROOT).contains("kubi"));
	}

	private static void mark(AABB box, int c) {
		World.box(box, c, true, true, true);
		World.tracer(new Vec3((box.minX + box.maxX) / 2, box.minY, (box.minZ + box.maxZ) / 2), c);
	}

	private void paint() {
		if (!up()) return;
		Minecraft mc = Minecraft.getInstance();
		int c = color.argb() | 0xFF000000;
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		// Where the boss is drawn this frame, not where it was at the last tick.
		Vec3 now = boss.getPosition(partial);
		if (highlight.on()) World.box(boss.getBoundingBox().move(now.subtract(boss.position())), c, true, true, true);
		if (tracer.on()) World.tracer(now.add(0, boss.getBbHeight() * .5, 0), c);
		for (BlockPos p : beacons) mark(new AABB(p), c);
		boolean ringed = false;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (heads.on() && e != mc.player && e.distanceToSqr(mc.player) < 1600 && isHead(e)) {
				AABB b = e.getBoundingBox().move(e.getPosition(partial).subtract(e.position()));
				double cx = (b.minX + b.maxX) / 2, cz = (b.minZ + b.maxZ) / 2;
				mark(new AABB(cx - .35, b.maxY - .7, cz - .35, cx + .35, b.maxY, cz + .35), c);
			}
			// A radiation beam: an unseen guardian just over the boss, aiming level at an unseen stand 16 blocks off.
			if (!beams.on() || !radiating || !(e instanceof Guardian g) || !g.isInvisible()) continue;
			var target = g.getActiveAttackTarget();
			if (!(target instanceof ArmorStand) || !target.isInvisible()) continue;
			Vec3 from = g.getEyePosition(partial), to = target.getPosition(partial).add(0, target.getBbHeight() * .5, 0), at = boss.getPosition(partial);
			double length = from.distanceTo(to), dx = from.x - at.x, dz = from.z - at.z;
			if (dx * dx + dz * dz > .6 || from.y < at.y || from.y - at.y > 4.25 || length < 15 || length > 17 || Math.abs(to.y - from.y) > .25) continue;
			int b = beamColor.argb() | 0xFF000000;
			Gizmos.line(from, to, b & 0x44FFFFFF, 9f);
			Gizmos.line(from, to, b, 4.5f);
			if (!ringed) Gizmos.circle(at.add(0, .03, 0), 15f, GizmoStyle.stroke(b & 0x88FFFFFF, 1.5f));
			ringed = true;
		}
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("Shield", "57 hits", 0xFF55FFFF), new Row("Seraph IV", "9m/300m", 0xFFFF5555));
		if (!up()) return List.of();
		Minecraft mc = Minecraft.getInstance();
		List<Row> out = new ArrayList<>();
		if (hits >= 0) out.add(new Row("Shield", hits + " hits", 0xFF55FFFF));
		out.add(new Row(label.trim(), health, 0xFFFF5555));
		double away = boss.distanceTo(mc.player);
		out.add(new Row("Distance", Math.round(away) + "m", away > 15 ? 0xFFFF5555 : 0xFF9A9AA6));
		long left = radiationAt + RADIATION_MS - System.currentTimeMillis();
		if (radiationAt != 0 && left > 0) out.add(new Row("Beams", String.format(Locale.ROOT, "%.1fs", left / 1000.0), 0xFFFF26CB));
		return out;
	}
}
