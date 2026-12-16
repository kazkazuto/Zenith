package dev.zenith.core;

import dev.zenith.Config;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * "Only on DragSim": anywhere else, the switches that turn features on are held off, and put back on returning. Your
 * own choices are what's saved and what the menu shows; the held-off values never reach the config files.
 */
public final class DragSimOnly {
	private static final String[] SWITCHES = {
			"clickerEnabled", "chatCommandsEnabled", "portalWaypoint", "freelook", "scytheEffects", "ownNameTag", "badges",
			"statusOn", "offhandBlock", "emojiEnabled", "customNamesEnabled", "gradientNames", "chatFilterOn", "autoGgEnabled", "autoWEnabled",
			"dropScenes", "storagePreview", "storageOverview", "storageSearch", "invPreview", "rarityMarks", "damageNumbers", "adventTracker",
			"meowMode", "pirateToken", "jumpscares", "firesaleAuto", "autoBoopBack", "highFive", "dropCelebration", 
			"seeOtherCapes", "fxOthers", "fullbright", "arrayList", "mediaPlayer", "dopamine", "meowmere", "hotbarScrollLock",
			"statusHud", "enchantOutlines", "glintTint", "hudPing", "hudTps", "hudCoords", "hudFacing", "hudClock", "hudSession"};

	/** The real values, while they're being held off; empty otherwise. */
	private static final Map<String, Object> held = new HashMap<>();
	private static final List<Feature> heldFeatures = new ArrayList<>();
	private static boolean holding;

	/** An add-on's own on/off settings, held off with Zenith's. */
	private record Extra(Object owner, java.lang.reflect.Field field) {
	}

	private static final List<Extra> extras = new ArrayList<>();
	private static final Map<Extra, Object> heldExtras = new HashMap<>();

	public static void also(Object owner, String... switches) {
		for (String name : switches) {
			try {
				extras.add(new Extra(owner, owner.getClass().getField(name)));
			} catch (NoSuchFieldException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	private DragSimOnly() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> update(mc));
		ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> mc.execute(() -> update(mc)));
	}

	/** Whether a server address is DragSim: dragsim.co itself, its beta server or a regional proxy. */
	public static boolean isDragSim(String address) {
		if (address == null) return false;
		String host = address.trim().toLowerCase(Locale.ROOT);
		int port = host.lastIndexOf(':');
		if (port >= 0) host = host.substring(0, port);
		if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
		return host.equals("dragsim.co") || host.endsWith(".dragsim.co");
	}

	/** Whether Zenith's features are hidden right now. */
	public static boolean hidden() {
		return holding;
	}

	private static void update(Minecraft mc) {
		// With one of Zenith's own screens open everything is back, so the menu shows and changes your real settings.
		boolean ownScreen = mc.screen != null && mc.screen.getClass().getName().startsWith("dev.zenith.");
		var server = mc.getCurrentServer();
		boolean want = Config.get().onlyDragSim && mc.level != null && !ownScreen && !isDragSim(server == null ? null : server.ip);
		if (!want) {
			release();
			return;
		}
		// Held again every tick, so a key that flips a switch can't bring a feature back.
		hold();
		if (dev.zenith.api.Ext.freecam()) dev.zenith.api.Ext.freecamOff();
	}

	private static void hold() {
		boolean first = !holding;
		holding = true;
		Config c = Config.get();
		for (String name : SWITCHES) set(c, name, false, first);
		for (Extra e : extras) {
			try {
				if (first) heldExtras.put(e, e.field().get(e.owner()));
				e.field().set(e.owner(), false);
			} catch (IllegalAccessException x) {
				throw new IllegalStateException(x);
			}
		}
		set(c, "hideArmor", Config.ArmorHide.OFF, first);
		set(c, "playerSize", Config.PlayerSize.OFF, first);
		set(c, "capeId", "", first);
		set(c, "witherSound", 0, first);
		set(c, "growlSound", 0, first);
		set(c, "commandBinds", new ArrayList<>(), first);
		set(c, "aliases", new ArrayList<>(), first);
		set(c, "petBinds", new ArrayList<>(), first);
		set(c, "customCommands", new ArrayList<>(), first);
		var off = new ArrayList<>(c.cosmeticsOff);
		for (var item : dev.zenith.feature.Cosmetics.ITEMS) off.add(item.key());
		set(c, "cosmeticsOff", off, first);
		if (first) {
			held.put("fx", new String[]{c.fxHead.style, c.fxBack.style, c.fxAura.style});
			for (Feature f : Features.all()) if (f.enabled()) heldFeatures.add(f);
		}
		c.fxHead.style = c.fxBack.style = c.fxAura.style = "";
		for (Feature f : heldFeatures) f.setEnabled(false);
	}

	private static void release() {
		if (!holding) return;
		holding = false;
		Config c = Config.get();
		if (held.remove("fx") instanceof String[] fx) {
			c.fxHead.style = fx[0];
			c.fxBack.style = fx[1];
			c.fxAura.style = fx[2];
		}
		held.forEach((name, value) -> write(c, name, value));
		held.clear();
		heldExtras.forEach((e, value) -> {
			try {
				e.field().set(e.owner(), value);
			} catch (IllegalAccessException x) {
				throw new IllegalStateException(x);
			}
		});
		heldExtras.clear();
		for (Feature f : heldFeatures) f.setEnabled(true);
		heldFeatures.clear();
	}

	/** Runs something (saving) with your real settings in place. */
	public static <T> T withReal(Supplier<T> action) {
		if (!holding) return action.get();
		release();
		try {
			return action.get();
		} finally {
			hold();
		}
	}

	private static void set(Config c, String name, Object value, boolean remember) {
		if (remember) held.put(name, read(c, name));
		write(c, name, value);
	}

	private static Object read(Config c, String name) {
		try {
			return field(name).get(c);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void write(Config c, String name, Object value) {
		try {
			field(name).set(c, value);
		} catch (IllegalAccessException e) {
			throw new IllegalStateException(e);
		}
	}

	private static Field field(String name) {
		try {
			return Config.class.getField(name);
		} catch (NoSuchFieldException e) {
			throw new IllegalStateException(e);
		}
	}
}
