package dev.zenith.feature;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Feature;
import dev.zenith.feature.clip.ClipThat;
import dev.zenith.feature.price.SessionRecap;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How long a boss took, said in chat when it dies. Each fight runs from the server's own spawn line to its death line.
 * The Warden has no spawn line, so its fight starts when you first see it or get hit by one of its attacks.
 */
public final class KillTimes extends Feature {
	/** The server's lines begin with symbols at most; a player's begin with their name, so they can't match. */
	private static final Pattern SLAYER_UP = Pattern.compile("^\\W*SLAYER BOSS SPAWNING");
	private static final Pattern SLAYER_DOWN = Pattern.compile("^\\W*NICE! SLAYER BOSS SLAIN");
	private static final Pattern SLAYER_LOST = Pattern.compile("^\\W*(?:SLAYER QUEST FAILED|Slayer quest cancelled)");
	private static final Pattern DRAGON_UP = Pattern.compile("^(?:[A-Z][A-Z' ]+·)?\\W*The (\\w+) Dragon has spawned!");
	private static final Pattern DRAGON_DOWN = Pattern.compile("^\\W*(\\w+) DRAGON DOWN!");
	private static final Pattern DRAGON_LOST = Pattern.compile("^\\W*The \\w+ Dragon has de-spawned");
	private static final Pattern PROTECTOR_UP = Pattern.compile("(?i)^\\W*the endstone protector has emerged from the ground");
	private static final Pattern PROTECTOR_DOWN = Pattern.compile("(?i)^\\W*(?:the )?endstone protector (?:has been defeated|down!)");
	private static final Pattern PROTECTOR_LOST = Pattern.compile("(?i)^\\W*the endstone protector has despawned");
	private static final Pattern WARDEN_HIT = Pattern.compile("^\\W*(?:DARKNESS )?The Warden(?: unleashes| summons|'s aura)");
	private static final Pattern WARDEN_DOWN = Pattern.compile("^\\W*(?:The Warden has been defeated|THE WARDEN DOWN!)");
	private static final Pattern SLAYER_NAME = Pattern.compile("(Revenant Horror|Atoned Horror|Voidgloom Seraph|Riftborn Seraph|Voidbound Dragon|Endermauler|Nihil the Eclipsed One|Sven Packmaster|Fenrir)");

	private final BoolSetting slayers = add(new BoolSetting("slayers", "Slayer bosses", "Your slayer bosses.", true));
	private final BoolSetting dragons = add(new BoolSetting("dragons", "Dragons", "Ender dragons.", true));
	private final BoolSetting protector = add(new BoolSetting("protector", "Endstone Protector", "The Protector.", true));
	private final BoolSetting warden = add(new BoolSetting("warden", "Warden", "Timed from when you first see it.", true));

	/** When each fight going on began, by boss. */
	private final Map<String, Long> since = new HashMap<>();
	private String slayer = "Slayer boss";
	private final List<String> say = new ArrayList<>();
	private Object level;
	/** A Warden that just died can still be standing in view. */
	private long wardenDiedAt;

	public KillTimes() {
		super("killTimes", "Boss Kill Times", "Says in chat how long each boss took to kill.", Category.TRACKERS, true);
	}

	@Override
	public void init() {
		Chat.listen(l -> {
			if (!enabled() && !SessionRecap.timing() && !ClipThat.timing()) return;
			for (String line : l.text().split("\\R")) {
				String took = read(line.trim(), System.currentTimeMillis());
				if (took != null && enabled()) say.add(took);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(this::tick);
	}

	private void tick(Minecraft mc) {
		// Said a tick later, so it lands under the server's own line.
		for (String line : say) mc.gui.getChat().addClientSystemMessage(Component.literal("§d[Zenith] §7" + line));
		say.clear();
		if (mc.level != level) {
			level = mc.level;
			dragonLeft = 0;
			since.clear();
		}
		if (!enabled() && !SessionRecap.timing() && !ClipThat.timing() || mc.level == null || mc.player == null || mc.player.tickCount % 10 != 0 || since.containsKey("Warden")
				|| System.currentTimeMillis() - wardenDiedAt < 10_000) return;
		for (var e : mc.level.entitiesForRendering()) {
			if (e.getType() == EntityType.WARDEN && e.isAlive()) since.put("Warden", System.currentTimeMillis());
		}
	}

	private long dragonSince, dragonLeft;

	/** Follows one server line; what to say when it ends a fight that was being timed, else null. */
	public String read(String line, long now) {
		Matcher m;
		if (SLAYER_UP.matcher(line).find()) {
			since.put("slayer", now);
			slayer = "Slayer boss";
			for (String side : Area.sidebar()) if ((m = SLAYER_NAME.matcher(side)).find()) slayer = m.group(1);
		} else if (SLAYER_DOWN.matcher(line).find()) {
			return done("slayer", slayer, slayers, now);
		} else if (SLAYER_LOST.matcher(line).find()) {
			since.remove("slayer");
		} else if ((m = DRAGON_UP.matcher(line)).find()) {
			since.put("dragon", now);
			dragonLeft = 0;
		} else if ((m = DRAGON_DOWN.matcher(line)).find()) {
			String kind = m.group(1);
			// The server often says it de-spawned right before it says who killed it.
			if (dragonLeft > 0 && now - dragonLeft < 3000) {
				since.put("dragon", dragonSince);
				now = dragonLeft;
			}
			dragonLeft = 0;
			return done("dragon", kind.charAt(0) + kind.substring(1).toLowerCase(Locale.ROOT) + " Dragon", dragons, now);
		} else if (DRAGON_LOST.matcher(line).find()) {
			Long up = since.remove("dragon");
			if (up != null) {
				dragonSince = up;
				dragonLeft = now;
			}
		} else if (PROTECTOR_UP.matcher(line).find()) {
			since.put("protector", now);
		} else if (PROTECTOR_DOWN.matcher(line).find()) {
			return done("protector", "Endstone Protector", protector, now);
		} else if (PROTECTOR_LOST.matcher(line).find()) {
			since.remove("protector");
		} else if (WARDEN_HIT.matcher(line).find()) {
			since.putIfAbsent("Warden", now);
		} else if (WARDEN_DOWN.matcher(line).find()) {
			wardenDiedAt = now;
			return done("Warden", "Warden", warden, now);
		}
		return null;
	}

	/** Ends a fight; only the first of a boss's death lines finds it still going. */
	private String done(String fight, String boss, BoolSetting wanted, long now) {
		Long start = since.remove(fight);
		if (start == null) return null;
		SessionRecap.timed(boss, now - start);
		ClipThat.timed(boss, now - start);
		if (!wanted.on()) return null;
		return boss + " killed in §f" + took(now - start);
	}

	private static String took(long ms) {
		double seconds = ms / 1000.0;
		return seconds < 60 ? String.format(Locale.ROOT, "%.1fs", seconds)
				: String.format(Locale.ROOT, "%dm %.1fs", (long) seconds / 60, seconds % 60);
	}
}
