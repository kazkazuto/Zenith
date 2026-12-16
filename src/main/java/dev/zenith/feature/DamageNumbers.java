package dev.zenith.feature;

import dev.zenith.Config;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The floating damage numbers, on this client only (ported from Lazarus and extended): shortened (8.49M), full, crits
 * only, or hidden, and recolored in one color, a rainbow or a flowing theme gradient, which can move.
 */
public final class DamageNumbers {
	public enum Mode {COMPACT, FULL, HIDE}

	public enum Colors {SERVER, SOLID, RAINBOW, THEME}

	/** Digits with non-letter decoration (crits get a sparkle each side), never a slash (health bars). */
	static final Pattern DAMAGE = Pattern.compile("^[^\\p{L}/]*\\d[\\d,.]*[^\\p{L}/]*$");
	private static final Pattern NUMBER = Pattern.compile("\\d[\\d,]*(?:\\.\\d+)?");
	/** A popup is caught as it spawns; anything older that reads as a number is a hologram. */
	private static final int NEW_TICKS = 5;

	/** Each damage popup we took over: its text (shortened or not) and its original style, by entity id. */
	private record Popup(String text, Style style, boolean crit) {
	}

	private static Map<Integer, Popup> decided = new HashMap<>();

	private DamageNumbers() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> scan(false));
		// Also per frame: entities arrive between ticks and would flash full-length first; and moving colors update.
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(dev.zenith.Zenith.ID, "damage_numbers"), (g, d) -> scan(true));
	}

	private static void scan(boolean frame) {
		Minecraft mc = Minecraft.getInstance();
		Config c = Config.get();
		if (!c.damageNumbers || mc.level == null) {
			decided.clear();
			return;
		}
		Map<Integer, Popup> still = new HashMap<>();
		boolean moving = c.damageColors != Colors.SERVER && c.damageColors != Colors.SOLID && c.damageAnimated;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof Display.TextDisplay) && !(e instanceof ArmorStand && e.isCustomNameVisible())) continue;
			Popup known = decided.get(e.getId());
			if (known != null) {
				still.put(e.getId(), known);
				if (frame && moving) apply(e, known);
				continue;
			}
			if (e.tickCount > NEW_TICKS) continue;
			Component text = text(e);
			if (text == null) continue;
			String plain = text.getString().replaceAll("§.", "").trim();
			if (plain.isEmpty() || !DAMAGE.matcher(plain).matches()) continue;
			boolean crit = isCrit(plain);
			if (c.damageMode == Mode.HIDE || c.damageCritsOnly && !crit) {
				hide(e);
				still.put(e.getId(), new Popup(plain, text.getStyle(), crit));
				continue;
			}
			String shown = c.damageMode == Mode.COMPACT ? compact(plain) : plain;
			Popup p = new Popup(shown == null ? plain : shown, text.getStyle(), crit);
			still.put(e.getId(), p);
			if (c.damageColors != Colors.SERVER || shown != null) apply(e, p);
		}
		decided = still;
	}

	static boolean isCrit(String plain) {
		return !plain.replaceAll("[\\d,.\\s]", "").isEmpty();
	}

	private static Component text(Entity e) {
		return e instanceof Display.TextDisplay td ? td.getEntityData().get(Display.TextDisplay.DATA_TEXT_ID) : e.getCustomName();
	}

	/** View range zero skips the whole display, background included; blank text would leave a pill. */
	private static void hide(Entity e) {
		if (e instanceof Display.TextDisplay td) td.getEntityData().set(Display.DATA_VIEW_RANGE_ID, 0f);
		else e.setCustomNameVisible(false);
	}

	private static void apply(Entity e, Popup p) {
		Component out = colored(p, e.getId());
		if (e instanceof Display.TextDisplay td) td.getEntityData().set(Display.TextDisplay.DATA_TEXT_ID, out);
		else e.setCustomName(out);
	}

	/** The popup's text in the chosen colors, letter by letter. */
	private static Component colored(Popup p, int id) {
		Config c = Config.get();
		if (c.damageColors == Colors.SERVER) return Component.literal(p.text()).setStyle(p.style());
		MutableComponent out = Component.empty();
		float time = c.damageAnimated ? (System.currentTimeMillis() % 100_000L) / 1000f * c.damageSpeed * 0.15f : 0f;
		String t = p.text();
		for (int i = 0; i < t.length(); i++) {
			float place = i * 0.09f + id * 0.37f;
			int rgb = switch (c.damageColors) {
				case SOLID -> c.damageColor;
				case RAINBOW -> dev.zenith.ui.Theme.hsv(place - time, 0.7f, 1f);
				case THEME -> dev.zenith.ui.ArrayListHud.color(c.damageTheme, place - time, i * 6, 0);
				default -> 0xFFFFFF;
			};
			out.append(Component.literal(String.valueOf(t.charAt(i))).setStyle(p.style().withColor(TextColor.fromRgb(rgb & 0xFFFFFF))));
		}
		return out;
	}

	/** "12,345,678" → "12.3M", keeping anything around the number (a crit's sparkles). Null when it's under 1,000. */
	static String compact(String plain) {
		Matcher m = NUMBER.matcher(plain);
		if (!m.find()) return null;
		double value;
		try {
			value = Double.parseDouble(m.group().replace(",", ""));
		} catch (NumberFormatException ex) {
			return null;
		}
		if (value < 1000) return null;
		return plain.substring(0, m.start()) + dev.zenith.core.Text.compact(value) + plain.substring(m.end());
	}
}
