package dev.zenith.feature;

import dev.zenith.Keys;
import dev.zenith.Zenith;
import dev.zenith.mixin.KeyMappingAccess;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/**
 * A second key for attack/destroy and for use/place, next to your mouse buttons. It works exactly like holding the
 * mouse button: one press is one click, and holding it breaks or places at the game's normal pace, not as fast as
 * the key repeats.
 */
public final class ExtraKeys {
	private ExtraKeys() {
	}

	/** Runs before the game reads its keys each tick: a press of an extra key becomes a press of attack or use. */
	public static void tick(Minecraft mc) {
		pass(Zenith.ATTACK_KEY, mc.options.keyAttack);
		pass(Zenith.USE_KEY, mc.options.keyUse);
	}

	private static void pass(KeyMapping extra, KeyMapping real) {
		int presses = 0;
		while (extra.consumeClick()) presses++;
		if (presses == 0) return;
		KeyMappingAccess access = (KeyMappingAccess) real;
		access.zenith$setClickCount(access.zenith$getClickCount() + presses);
	}

	/** Whether attack or use counts as held because its extra key is. */
	public static boolean holds(KeyMapping real) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.options == null || mc.screen != null) return false;
		if (real == mc.options.keyAttack) return Keys.held(Zenith.ATTACK_KEY);
		if (real == mc.options.keyUse) return Keys.held(Zenith.USE_KEY);
		return false;
	}
}
