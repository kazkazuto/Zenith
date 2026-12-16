package dev.zenith.feature;

import dev.zenith.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;

/** Fullbright: see in the dark. Raises the brightness the lighting uses, as high as the slider says. */
public final class Fullbright {
	private static final StackWalker WALKER = StackWalker.getInstance();

	private Fullbright() {
	}

	/** The brightness to use instead, when it's the lighting asking for the brightness setting; else null. */
	public static Double gamma(OptionInstance<?> option) {
		if (!Config.get().fullbright) return null;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.options == null || option != mc.options.gamma()) return null;
		boolean lighting = WALKER.walk(frames -> frames.limit(6).anyMatch(f -> f.getClassName().endsWith("LightmapRenderStateExtractor")));
		return lighting ? Config.get().fullbrightLevel / 100.0 : null;
	}
}
