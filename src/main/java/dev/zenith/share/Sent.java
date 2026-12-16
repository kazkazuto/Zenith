package dev.zenith.share;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;

/** What the Zenith Worker was last told, per account and kept between launches, so nothing is sent twice. */
public final class Sent {
	private Sent() {
	}

	private static String key(String kind) {
		return kind + ":" + Minecraft.getInstance().getUser().getProfileId();
	}

	/** The last value sent, "" when nothing ever was. */
	public static String get(String kind) {
		return Config.get().shared.getOrDefault(key(kind), "");
	}

	public static void put(String kind, String value) {
		String key = key(kind);
		Minecraft.getInstance().execute(() -> {
			Config.get().shared.put(key, value);
			Config.save();
		});
	}
}
