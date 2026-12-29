package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.core.Area;
import dev.zenith.core.Text;
import dev.zenith.feature.rift.Rift;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A line of your own choosing over your head, seen by every Zenith user. It can be plain words or hold live values
 * ({purse}, {held}, ...) read off your own screen; each preset keeps its own colors.
 */
public final class Status {
	/** One preset in the list. */
	public static final class Preset {
		public String name = "Custom", text = "";
		public int color = 0x67E8F9, color2 = 0x67E8F9;
		public boolean rainbow, bold, solid;
		public int frame;

		public Preset copy() {
			Preset p = new Preset(name, text, color, color2);
			p.rainbow = rainbow;
			p.bold = bold;
			p.solid = solid;
			p.frame = frame;
			return p;
		}

		/** Resolve the decoration here so every client sees the same text, including older versions. */
		public Shown render(String value) {
			if (value.isBlank()) return null;
			value = dev.zenith.core.Slurs.clean(value.strip());
			if (value.isBlank()) return null;
			String[] ends = FRAMES[Math.clamp(frame, 0, FRAMES.length - 1)];
			int room = 64 - ends[0].length() - ends[1].length();
			String line = ends[0] + limit(value.strip(), room) + ends[1];
			return new Shown(line, color, solid ? color : color2, rainbow, bold).clean();
		}

		public Preset() {
		}

		public Preset(String name, String text, int color, int color2) {
			this.name = name;
			this.text = text;
			this.color = color;
			this.color2 = color2;
		}
	}

	public static final String[][] FRAMES = {
			{"", ""}, {"✦ ", " ✦"}, {"♥ ", " ♥"}, {"[ ", " ]"}, {"» ", " «"}, {"• ", " •"}
	};

	public static String limit(String text, int end) {
		if (text.length() <= end) return text;
		if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
		return text.substring(0, end);
	}

	/** What is actually over a head: the values already filled in. */
	public record Shown(String text, int color, int color2, boolean rainbow, boolean bold) {
		public Shown clean() {
			if (text == null) return null;
			String t = text.replaceAll("[§\\p{Cntrl}]", ""), kept = dev.zenith.core.Slurs.clean(t);
			// A frame with nothing left in it goes too.
			if (kept != t && kept.codePoints().noneMatch(Character::isLetterOrDigit)) return null;
			t = kept;
			return t.isBlank() ? null : new Shown(limit(t, 64), color & 0xFFFFFF, color2 & 0xFFFFFF, rainbow, bold);
		}

		/** Colored: a blend from the first color to the second, or a moving rainbow. */
		public Component component() {
			MutableComponent out = Component.empty();
			int n = text.codePointCount(0, text.length()), i = 0;
			for (int at = 0; at < text.length(); i++) {
				int cp = text.codePointAt(at);
				at += Character.charCount(cp);
				float hue = i * 0.045f - Util.getMillis() % 4000 / 4000f;
				int rgb = rainbow ? java.awt.Color.HSBtoRGB(hue - (float) Math.floor(hue), 0.65f, 1f) & 0xFFFFFF
						: dev.zenith.ui.Anim.lerpColor(0xFF000000 | color, 0xFF000000 | color2, n < 2 ? 0 : (float) i / (n - 1)) & 0xFFFFFF;
				out.append(Component.literal(new String(Character.toChars(cp))).withStyle(s -> s.withColor(rgb).withBold(bold)));
			}
			return out;
		}
	}

	/** The values a status can hold, with what each shows. */
	public static final String[][] TOKENS = {{"{purse}", "Purse"}, {"{gems}", "Gems"}, {"{held}", "Held"}, {"{area}", "Area"},
			{"{rift}", "Rift time"}, {"{time}", "Playtime"}, {"{ping}", "Ping"}, {"{health}", "Health"}};

	private static final Pattern PURSE = Pattern.compile("(?i)\\b(?:purse|coins)\\b\\s*[:»]?\\s*([\\d,.]+\\s?[kmbt]?)\\b");
	private static final Pattern GEMS = Pattern.compile("(?i)\\bgems\\b\\s*[:»]?\\s*([\\d,.]+\\s?[kmbt]?)\\b");

	private static final long STARTED = System.currentTimeMillis();
	private static String purse = "?", gems = "?";
	private static Shown current;
	private static int ticks;

	private Status() {
	}

	public static List<Preset> defaults() {
		return new ArrayList<>(List.of(
				new Preset("Purse", "Purse: {purse}", 0xFFC53D, 0xFFF1A8),
				new Preset("Gems", "{gems} Gems", 0x55FFAA, 0x55E6FF),
				new Preset("Holding", "Holding {held}", 0xC77DFF, 0x66E0FF),
				new Preset("Area", "In {area}", 0x7CFF8A, 0x39C8FF),
				new Preset("Rift time", "Rift closes in {rift}", 0xFF66C4, 0xB266FF),
				new Preset("Time online", "Grinding for {time}", 0xFF9F43, 0xFF4D6D),
				new Preset("LFG", "Looking for party!", 0x55FF55, 0xB3FFB3),
				new Preset("AFK", "AFK", 0xAAAAAA, 0xDDDDDD),
				new Preset("Busy", "Do not disturb", 0xFF5555, 0xFF9999),
				new Preset("Selling", "Selling, ask me!", 0xFFAA00, 0xFFD27A),
				new Preset("Custom", "Hello!", 0x67E8F9, 0xA78BFA)));
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null || ++ticks % 20 != 0) return;
			current = null;
			if (!Config.get().statusOn) return;
			Preset p = picked();
			if (p != null) current = p.render(fill(mc, p.text));
		});
	}

	public static Preset picked() {
		List<Preset> all = Config.get().statuses;
		return all.isEmpty() ? null : all.get(Math.clamp(Config.get().statusPicked, 0, all.size() - 1));
	}

	/** Yours as it shows now, or null when off. */
	public static Shown mine() {
		return Config.get().statusOn ? current : null;
	}

	/** Recomputed straight away, after a change in the menu. */
	public static void refresh() {
		ticks = 19;
	}

	private static void read(Minecraft mc) {
		List<String> lines = new ArrayList<>(Area.sidebar());
		if (mc.getConnection() != null) for (var info : mc.getConnection().getListedOnlinePlayers())
			if (info.getTabListDisplayName() != null) lines.add(Text.plain(info.getTabListDisplayName()));
		for (String line : lines) {
			Matcher m = PURSE.matcher(line);
			if (m.find()) purse = m.group(1).trim();
			m = GEMS.matcher(line);
			if (m.find()) gems = m.group(1).trim();
		}
	}

	/** The text with its values filled in. */
	public static String fill(Minecraft mc, String text) {
		if (mc.player == null || text.indexOf('{') < 0) return text;
		read(mc);
		var clock = Rift.clock();
		var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
		long minutes = (System.currentTimeMillis() - STARTED) / 60_000;
		String area = Area.server();
		var held = mc.player.getMainHandItem();
		return text.replace("{purse}", purse).replace("{gems}", gems)
				.replace("{held}", held.isEmpty() ? "nothing" : Text.plain(held.getHoverName()))
				.replace("{area}", area == null || area.isEmpty() ? "DragSim" : area.substring(0, 1).toUpperCase(Locale.ROOT) + area.substring(1))
				.replace("{rift}", clock == null ? "--:--" : String.format("%d:%02d", clock.seconds() / 60, clock.seconds() % 60))
				.replace("{time}", minutes < 60 ? minutes + "m" : minutes / 60 + "h " + minutes % 60 + "m")
				.replace("{ping}", info == null ? "?" : info.getLatency() + "ms")
				.replace("{health}", String.valueOf(Math.round(mc.player.getHealth())));
	}
}
