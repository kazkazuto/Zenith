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
	private static final Pattern CLOCK = Pattern.compile("(?i)(?:THE RIFT\\b[^\\d]*?|GET OUT\\s*-\\s*)(\\d+):(\\d\\d)");

	/** Seconds left, how full the bar is, its color, and whether it says to get out. */
	public record Clock(int seconds, float progress, BossEvent.BossBarColor color, boolean getOut) {
	}

	private static Clock clock;

	private Rift() {
	}

	/** The clock, or null outside the rift. */
	public static Clock clock() {
		return clock;
	}

	/** Called once at startup, before the features that read the clock. */
	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> clock = read(mc));
	}

	private static Clock read(Minecraft mc) {
		if (mc.level == null) return null;
		for (LerpingBossEvent e : ((BossBarAccess) mc.gui.getBossOverlay()).zenith$events().values()) {
			String name = Text.plain(e.getName());
			Matcher m = CLOCK.matcher(name);
			if (m.find()) return new Clock(Integer.parseInt(m.group(1)) * 60 + Integer.parseInt(m.group(2)), e.getProgress(), e.getColor(),
					name.toUpperCase(java.util.Locale.ROOT).contains("GET OUT") || name.toUpperCase(java.util.Locale.ROOT).contains("COMING APART"));
		}
		return null;
	}

	/** The bars to draw: all of them, less the rift's while the rift timer stands in for it. */
	public static Collection<?> visibleBars(Collection<?> bars) {
		if (!RiftTimer.replacesBar()) return bars;
		return bars.stream().filter(b -> !(b instanceof LerpingBossEvent e && CLOCK.matcher(Text.plain(e.getName())).find())).toList();
	}
}
