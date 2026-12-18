package dev.zenith.feature.rift;

import dev.zenith.core.Text;
import dev.zenith.mixin.BossBarAccess;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.BossEvent;

import java.util.Collection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The rift's clock, read off its boss bar ("THE RIFT closes in 39:53", "THE RIFT is fraying - 3:14", "THE RIFT is coming apart - 1:15", then "GET OUT - 0:38"). */
public final class Rift {
	private static final Pattern CLOCK = Pattern.compile("(?i)(?:THE\\s+RIFT\\b[^\\d]*?|GET\\s+OUT\\b[^\\d]*?)(\\d+):(\\d\\d)");

	/** Seconds left, how full the bar is, its color, and whether it says to get out. */
	public record Clock(int seconds, float progress, BossEvent.BossBarColor color, boolean getOut) {
	}

	private static Clock clock;
	private static boolean disturbed;

	public static boolean disturbedActive() { return clock != null && disturbed; }
	private static java.util.UUID timerId;
	private static Object level;
	private static final Pattern TIME = Pattern.compile("(?<!\\d)(\\d{1,3})\\s*:\\s*([0-5]\\d)(?!\\d)");

	private Rift() {
	}

	/** The clock, or null outside the rift. */
	public static Clock clock() {
		return clock;
	}

	/** Called once at startup, before the features that read the clock. */
	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			clock = read(mc);
			disturbed = clock != null && ((BossBarAccess) mc.gui.getBossOverlay()).zenith$events().values().stream()
					.anyMatch(e -> Text.plain(e.getName()).matches("(?i)^(?:Rift Slime|The Disturbed)\\b.*\\d.*"));
		});
	}

	private static Clock read(Minecraft mc) {
		if (mc.level != level) {
			level = mc.level;
			timerId = null;
		}
		if (mc.level == null) return null;
		var events = ((BossBarAccess) mc.gui.getBossOverlay()).zenith$events();
		if (timerId != null && !events.containsKey(timerId)) timerId = null;
		for (LerpingBossEvent e : ((BossBarAccess) mc.gui.getBossOverlay()).zenith$events().values()) {
			String name = Text.plain(e.getName());
			Matcher m = TIME.matcher(name);
			if (!(e.getId().equals(timerId) || CLOCK.matcher(name).find()) || !m.find()) continue;
			timerId = e.getId();
			return new Clock(Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2)), e.getProgress(), e.getColor(),
					name.toUpperCase(java.util.Locale.ROOT).contains("GET OUT") || name.toUpperCase(java.util.Locale.ROOT).contains("COMING APART"));
		}
		return null;
	}

	/** The bars to draw: all of them, less the rift's while the rift timer stands in for it. */
	public static Collection<?> visibleBars(Collection<?> bars) {
		if (!RiftTimer.replacesBar()) return bars;
		return bars.stream().filter(b -> !(b instanceof LerpingBossEvent e && (e.getId().equals(timerId) || CLOCK.matcher(Text.plain(e.getName())).find()))).toList();
	}
}
