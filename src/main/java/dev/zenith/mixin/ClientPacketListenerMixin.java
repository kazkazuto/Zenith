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
	/**
	 * Every command Zenith sends by itself is written to the game log (Prism's log window, and latest.log) with the
	 * feature that sent it, so an "Unknown command" in chat can be traced. Commands you type aren't logged.
	 */
	@Inject(method = "sendCommand(Ljava/lang/String;)V", at = @At("HEAD"))
	private void zenith$logCommand(String command, CallbackInfo ci) {
		String from = StackWalker.getInstance().walk(frames -> frames
				.filter(f -> f.getClassName().startsWith("dev.zenith.") && !f.getClassName().startsWith("dev.zenith.mixin."))
				.findFirst()
				.map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName() + ":" + f.getLineNumber())
				.orElse(null));
		if (from != null) dev.zenith.Zenith.LOG.info("[Zenith] Sent command /{} (from {})", command, from);
	}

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

	/** Staff: a teleport (or the server moving you) doesn't turn your head. */
	@Inject(method = "handleMovePlayer", at = @At("HEAD"))
	private void zenith$lookBefore(net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		dev.zenith.feature.StaffTeleport.rememberLook(net.minecraft.client.Minecraft.getInstance());
	}

	@Inject(method = "handleMovePlayer", at = @At("TAIL"))
	private void zenith$lookAfter(net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
		dev.zenith.feature.StaffTeleport.restoreLook(net.minecraft.client.Minecraft.getInstance());
	}

	/** Damage events: who hurt whom, for counting advent calendar kills. */
	@Inject(method = "handleDamageEvent", at = @At("TAIL"))
	private void zenith$onDamage(net.minecraft.network.protocol.game.ClientboundDamageEventPacket packet, CallbackInfo ci) {
		dev.zenith.feature.Advent.onDamage(packet.entityId(), packet.sourceCauseId(), packet.sourceDirectId());
	}

	/** The advent calendar asked for in the background: kept off screen, read, and closed. */
	@Inject(method = "handleOpenScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventOpen(net.minecraft.network.protocol.game.ClientboundOpenScreenPacket packet, CallbackInfo ci) {
		if (dev.zenith.feature.Advent.syncOpen(packet.getContainerId(), packet.getTitle())) ci.cancel();
	}

	@Inject(method = "handleContainerContent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventContent(net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
		if (dev.zenith.feature.Advent.syncContent(packet.containerId(), packet.items())) ci.cancel();
	}

	@Inject(method = "handleContainerSetSlot", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventSlot(net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
		if (dev.zenith.feature.Advent.syncSlot(packet.getContainerId())) ci.cancel();
	}

	/** Sounds the server plays while the hidden /advent check opens (the menu's opening sound) stay silent. */
	@Inject(method = "handleSoundEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventSound(net.minecraft.network.protocol.game.ClientboundSoundPacket packet, CallbackInfo ci) {
		if (dev.zenith.feature.Advent.syncMuting()) ci.cancel();
	}

	@Inject(method = "handleSoundEntityEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventEntitySound(net.minecraft.network.protocol.game.ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		if (dev.zenith.feature.Advent.syncMuting()) ci.cancel();
	}

	@Inject(method = "handleSetTime", at = @At("TAIL"))
	private void zenith$onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
		ServerStats.onTimePacket();
	}
}
