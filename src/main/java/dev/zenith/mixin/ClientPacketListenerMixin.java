package dev.zenith.mixin;

import dev.zenith.core.ServerStats;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server's time packets arrive every 20 of its ticks; their spacing gives the TPS. */
@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
	@Inject(method = "handleSetTime", at = @At("TAIL"))
	private void zenith$onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
		ServerStats.onTimePacket();
	}
}
