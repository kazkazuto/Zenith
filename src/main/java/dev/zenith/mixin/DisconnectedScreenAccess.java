package dev.zenith.mixin;

import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.network.DisconnectionDetails;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Why you were disconnected, for auto reconnect. */
@Mixin(DisconnectedScreen.class)
public interface DisconnectedScreenAccess {
	@Accessor("details")
	DisconnectionDetails zenith$details();
}
