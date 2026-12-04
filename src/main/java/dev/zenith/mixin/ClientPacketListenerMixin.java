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
	/** "/f list" typed by you opens the Zenith friends menu instead, when that's switched on. */
	@Inject(method = "sendCommand(Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true)
	private void zenith$friendList(String command, CallbackInfo ci) {
		if (dev.zenith.feature.Friends.asking() || !dev.zenith.Config.get().friendListOpensMenu) return;
		String c = command.trim().toLowerCase(java.util.Locale.ROOT).replaceAll("\\s+", " ");
		if (!c.equals("f list") && !c.equals("friend list") && !c.equals("friends list") && !c.equals("f l")) return;
		ci.cancel();
		var mc = net.minecraft.client.Minecraft.getInstance();
		mc.execute(() -> dev.zenith.ui.FriendsScreen.open(dev.zenith.Config.get().friendsStyle));
	}

	@Inject(method = "handleSetTime", at = @At("TAIL"))
	private void zenith$onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
		ServerStats.onTimePacket();
	}
}
