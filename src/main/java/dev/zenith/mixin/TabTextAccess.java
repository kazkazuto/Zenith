package dev.zenith.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The tab list's header and footer, where the server lists the running boosters. */
@Mixin(PlayerTabOverlay.class)
public interface TabTextAccess {
	@Accessor("header")
	Component zenith$header();

	@Accessor("footer")
	Component zenith$footer();
}
