package dev.zenith.feature;

import dev.zenith.Zenith;
import java.util.function.BooleanSupplier;
import net.fabricmc.loader.api.FabricLoader;

/** Keeps the separately installed Punchy! from drawing the hands too while Zenith customizes them. */
public final class PunchyHands {
	private static final boolean INSTALLED = FabricLoader.getInstance().isModLoaded("punchy");
	private static boolean publicApiRegistered;

	private PunchyHands() {}

	public static boolean installed() {
		return INSTALLED;
	}

	public static void init() {
		if (!INSTALLED) return;
		try {
			Class<?> api = Class.forName("punchy.api.PunchyApi");
			api.getMethod("disable", String.class, BooleanSupplier.class)
					.invoke(null, "zenith", (BooleanSupplier) HandCustomizer::on);
			publicApiRegistered = true;
		} catch (ClassNotFoundException | NoSuchMethodException e) {
			// Punchy 2.8 provides the enable flag but predates the public API.
		} catch (ReflectiveOperationException | LinkageError e) {
			Zenith.LOG.warn("Could not register Zenith with Punchy's hand API", e);
		}
	}

	public static boolean suppressLegacyPunchy() {
		return INSTALLED && !publicApiRegistered && HandCustomizer.on();
	}
}
