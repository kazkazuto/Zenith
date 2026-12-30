package dev.zenith.feature.starfall;

import dev.zenith.channel.ZenithChannel;
import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Entities;
import dev.zenith.core.Feature;
import dev.zenith.core.Text;
import dev.zenith.feature.price.OrionProfit;
import dev.zenith.mixin.BossBarAccess;
import dev.zenith.ui.Hud;
import dev.zenith.ui.StarfallArt;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.Display.TextDisplay;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;

/** Follow a single Orion encounter. Never keep the last health reading on a timer. */
public final class OrionHealth extends Feature implements Hud.Element {
	private static final Pattern HP = Pattern.compile("(?i)([\\d,.]+[KMBT]?)\\s*(?:/\\s*([\\d,.]+[KMBT]?)|[❤♥])");
	private static final Reading SAMPLE = new Reading("Talos, the Bronze Sentinel", "7.5B / 12B", .625);
	private record Reading(String creatureName, String hp, double fraction, String left) {
		Reading(String creatureName, String hp, double fraction) { this(creatureName, hp, fraction, ""); }
	}
	/** The world boss shows whenever its bar is up and nothing else is being fought. */
	private Reading world;

	private String creatureName, shortName;
	private Entity tag, body, aimed;
	private Reading reading;
	private double highest;
	private static final String OPHION = "Ophion, the World Serpent";
	/** "Ophion, the World Serpent - The Coiling Sky 402.6B/600B - 8:50" */
	private static final Pattern OPHION_BAR = Pattern.compile("Ophion, the World Serpent\\s*-\\s*(.+?)\\s+([\\d,.]+[KMBT]?)\\s*/\\s*([\\d,.]+[KMBT]?)(?:\\s*-\\s*([\\d:]+))?");
	private int searching;

	public OrionHealth() {
		super("orionHealth", "Orion Mob Health", "A health bar for the creature from your star or the Orion mob you aim at.", Category.MINING, true);
	}

	@Override
	public void init() {
		Hud.register(this);
		Chat.listen(line -> {
			if (!enabled() || !line.text().startsWith("✦ ")) return;
			var m = OrionSpam.ENCOUNTER.matcher(line.text().strip());
			if (!m.matches()) return;
			if ("You defeated ".equals(m.group(2))) defeated(m.group(3));
			else start(m.group(1) != null ? m.group(1) : m.group(3));
		});
		ZenithChannel.listen("kill", kill -> defeated(kill.text("name")));
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> { clear(); world = null; aimed = null; });
	}

	private void defeated(String killed) {
		dev.zenith.feature.PopupEditor.slain(killed);
		if (creatureName != null && (creatureName.equals(killed) || shortName.equals(killed))) clear();
	}

	private void clear() {
		creatureName = shortName = null;
		tag = body = null;
		reading = null;
		highest = 0;
		searching = 0;
	}

	private void fell() {
		dev.zenith.feature.PopupEditor.slain(creatureName);
		Starfall.fallen(creatureName);
		clear();
	}

	/** The world boss's bar, read into the same card: its stage and time left go beside its name. */
	public static String[] worldBar(String bar) {
		var m = OPHION_BAR.matcher(bar);
		if (!m.find()) return null;
		return new String[]{m.group(1), m.group(2) + " / " + m.group(3), m.group(2), m.group(3), m.group(4) == null ? "" : m.group(4)};
	}

	private Reading worldBoss(Minecraft mc) {
		for (var bar : ((BossBarAccess) mc.gui.getBossOverlay()).zenith$events().values()) {
			String[] read = worldBar(Text.plain(bar.getName()));
			if (read == null) continue;
			double max = Text.number(read[3]), hp = Text.number(read[2]);
			if (max <= 0 || hp <= 0) return null;
			return new Reading("Ophion · " + read[0], read[1], Math.min(1, hp / max), read[4]);
		}
		return null;
	}

	private void start(String creature) {
		clear();
		creatureName = creature;
		int comma = creature.indexOf(',');
		shortName = comma < 0 ? creature : creature.substring(0, comma);
	}

	private static boolean mob(Entity e) {
		return e instanceof LivingEntity && !(e instanceof ArmorStand || e instanceof Player);
	}

	private static boolean dead(Entity e) {
		return e != null && (!e.isAlive() || e instanceof LivingEntity living && (living.isDeadOrDying() || living.deathTime > 0));
	}

	private static boolean label(Entity e) {
		return !(e instanceof Player) && (e instanceof TextDisplay || e.hasCustomName());
	}

	private static Entity owner(Entity label) {
		for (Entity e = label; e != null; e = e.getVehicle()) if (mob(e)) return e;
		return Entities.owner(label, OrionHealth::mob);
	}

	private void aim(Minecraft mc, Entity target) {
		// Ordinary mobs need not send a boss announcement. Only look up nearby tags when the target changes.
		for (Entity e : mc.level.getEntities((Entity) null, target.getBoundingBox().inflate(1, 4, 1), OrionHealth::label)) {
			String text = Entities.name(e);
			for (String creature : OrionProfit.MOBS) {
				if (!text.contains(creature)) continue;
				if (e != target && owner(e) != target) continue;
				start(creature);
				tag = e;
				body = target;
				return;
			}
		}
	}

	private void tick(Minecraft mc) {
		if (!enabled() || mc.player == null || mc.level == null || !Area.inEnd() || mc.player.isDeadOrDying()) {
			if (creatureName != null) clear();
			world = null;
			aimed = null;
			return;
		}
		Entity target = mc.hitResult instanceof EntityHitResult hit && mob(hit.getEntity()) ? hit.getEntity() : null;
		if (target != aimed && target != null && creatureName == null && !dead(target)) aim(mc, target);
		aimed = target;
		world = worldBoss(mc);
		if (creatureName != null && creatureName.equals(OPHION)) clear();
		if (creatureName == null) return;
		if (body instanceof LivingEntity living && (living.isDeadOrDying() || living.deathTime > 0)) {
			fell();
			return;
		}
		if (dead(tag) || dead(body) || tag != null && tag.distanceToSqr(mc.player) > 64 * 64) {
			clear();
			return;
		}
		searching++;
		boolean lookup = searching <= 80 && (searching < 6 || searching % 4 == 0);
		if (tag == null && lookup) {
			double nearest = 48 * 48;
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!label(e) || e.distanceToSqr(mc.player) >= nearest || !Entities.name(e).contains(shortName)) continue;
				tag = e;
				nearest = e.distanceToSqr(mc.player);
			}
		}
		if (tag != null && body == null && lookup) body = owner(tag);
		if (dead(body)) { clear(); return; }
		if (tag != null) {
			String text = Entities.name(tag);
			if (!text.contains(shortName)) { clear(); return; }
			if (read(text)) return;
			for (Entity part : mc.level.getEntities(tag, tag.getBoundingBox().inflate(.55, 1.7, .55), OrionHealth::label)) {
				if (read(Entities.name(part))) return;
			}
		}
		for (var bar : ((BossBarAccess) mc.gui.getBossOverlay()).zenith$events().values()) {
			String text = Text.plain(bar.getName());
			if (!text.contains(shortName)) continue;
			double share = bar.getProgress();
			if (share <= 0) fell();
			else if (!read(text)) reading = new Reading(creatureName, Math.round(share * 100) + "%", share);
			return;
		}
		if (reading != null || searching > 80) clear();
	}

	private boolean read(String text) {
		var match = HP.matcher(text);
		if (!match.find()) return false;
		double hp = Text.number(match.group(1));
		if (hp == 0) { fell(); return true; }
		if (hp < 0) return false;
		highest = Math.max(highest, hp);
		double max = match.group(2) == null ? highest : Text.number(match.group(2));
		if (max <= 0) return false;
		String value = match.group(1) + (match.group(2) == null ? "" : " / " + match.group(2));
		reading = new Reading(creatureName, value, Math.min(1, hp / max));
		return true;
	}

	private Reading current(boolean sample) {
		if (sample && reading == null) return SAMPLE;
		if (!enabled()) return null;
		return creatureName != null && reading != null && !dead(body) && !dead(tag) ? reading : world;
	}

	@Override public String id() { return id; }
	@Override public String name() { return name; }
	@Override public float defaultX() {
		// Leave space for the Orion profit tracker on narrow screens.
		int width = Minecraft.getInstance().getWindow().getGuiScaledWidth();
		return Math.clamp(340f / Math.max(1, width), .5f, .765f);
	}
	@Override public float defaultY() { return .18f; }
	@Override public boolean centered() { return true; }

	@Override public int[] size(boolean sample) {
		return current(sample) == null ? null : new int[]{StarfallArt.WIDTH, 46};
	}

	@Override public void draw(GuiGraphicsExtractor g, int x, int y, boolean sample) {
		Reading r = current(sample);
		if (r != null) StarfallArt.health(g, Minecraft.getInstance().font, x, y, r.creatureName, r.hp, r.fraction, r.left);
	}
}
