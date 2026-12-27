package dev.zenith.share;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import dev.zenith.Zenith;
import dev.zenith.core.DragSimOnly;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Persistent, account-specific opt-out from the shared rainbow name list. */
public final class RainbowNames {
	private static final String KEY = "rainbowName";
	private static final Backoff retry = new Backoff();
	private static Set<String> hidden = Set.of();
	private static boolean busy;
	private static long next, ignoreUntil;

	private RainbowNames() {}

	public static boolean pending() {
		return Sent.get(KEY).startsWith("pending-");
	}

	public static boolean enabled() {
		return !Sent.get(KEY).endsWith("off");
	}

	public static boolean hidden(String lower) {
		return Minecraft.getInstance().getUser().getName().equalsIgnoreCase(lower) ? !enabled() : hidden.contains(lower);
	}

	public static void set(boolean enabled) {
		Sent.put(KEY, enabled ? "pending-on" : "pending-off");
		next = Util.getMillis()+400;
		retry.worked();
	}

	/** A fresh instance adopts the server setting. Never overwrite an unsent change or a recent write. */
	static void apply(JsonArray names) {
		Set<String> off = new HashSet<>();
		for (var name : names) if (name.isJsonPrimitive()) off.add(name.getAsString().toLowerCase(Locale.ROOT));
		hidden = Set.copyOf(off);
		if (pending() || busy || Util.getMillis()<ignoreUntil) return;
		boolean on = !off.contains(Minecraft.getInstance().getUser().getName().toLowerCase(Locale.ROOT));
		if (enabled()!=on) Sent.put(KEY,on ? "on" : "off");
	}

	public static void tick(Minecraft mc) {
		if (busy || mc.player==null || mc.hasSingleplayerServer() || DragSimOnly.hidden()
				|| Util.getMillis()<next || !retry.ready() || !pending()) return;
		boolean want = enabled();
		busy = true;
		Thread worker = new Thread(() -> {
			try {
				var answer = JsonParser.parseString(Looks.post("/rainbow","{\"enabled\":"+want+"}")).getAsJsonObject();
				if (!answer.get("ok").getAsBoolean() || answer.get("enabled").getAsBoolean()!=want)
					throw new java.io.IOException("Rainbow setting was not confirmed");
				mc.execute(() -> {
					ignoreUntil = Util.getMillis()+25_000;
					if (enabled()==want) Sent.put(KEY,want ? "on" : "off");
					retry.worked();
				});
			} catch (Exception e) {
				Zenith.LOG.debug("Could not share rainbow preference",e);
				retry.failed();
			} finally {
				mc.execute(() -> busy=false);
			}
		},"Zenith rainbow name");
		worker.setDaemon(true);
		worker.start();
	}
}
