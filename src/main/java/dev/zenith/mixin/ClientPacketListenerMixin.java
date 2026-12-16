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

	/** A background sack check steps aside when you ask for your sacks yourself. */
	@Inject(method = "sendCommand(Ljava/lang/String;)V", at = @At("HEAD"))
	private void zenith$sackCommand(String command, CallbackInfo ci) {
		dev.zenith.feature.price.SackCheck.commandSent(command);
	}

	/** The server closing a window that was never shown must not close what you have open. */
	@Inject(method = "handleContainerClose", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true, require = 0)
	private void zenith$sackServerClose(net.minecraft.network.protocol.game.ClientboundContainerClosePacket packet, CallbackInfo ci) {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		// With no real menu of your own open, a close during a background check can only be about its hidden one, whatever
		// number it carries; obeying it would shut your chat or inventory.
		boolean noMenu = player != null && player.containerMenu == player.inventoryMenu;
		if (dev.zenith.feature.price.SackCheck.ours(packet.getContainerId())
				|| noMenu && (dev.zenith.feature.price.SackCheck.closing() || dev.zenith.feature.Advent.syncMuting())) ci.cancel();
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

	/** Damage events: who hurt whom, for counting advent calendar kills. */
	@Inject(method = "handleDamageEvent", at = @At("TAIL"))
	private void zenith$onDamage(net.minecraft.network.protocol.game.ClientboundDamageEventPacket packet, CallbackInfo ci) {
		dev.zenith.feature.Advent.onDamage(packet.entityId(), packet.sourceCauseId(), packet.sourceDirectId());
	}

	/** The advent calendar asked for in the background: kept off screen, read, and closed. */
	@Inject(method = "handleOpenScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventOpen(net.minecraft.network.protocol.game.ClientboundOpenScreenPacket packet, CallbackInfo ci) {
		var player = net.minecraft.client.Minecraft.getInstance().player;
		if (player == null) return;
		// How many slots the menu itself has, from its type: a server may send the items with or without yours after them.
		int top = Math.max(0, packet.getType().create(packet.getContainerId(), player.getInventory()).slots.size() - 36);
		if (dev.zenith.feature.price.SackCheck.open(packet.getContainerId(), packet.getTitle(), top) || dev.zenith.feature.Advent.syncOpen(packet.getContainerId(), packet.getTitle(), top)) ci.cancel();
	}

	@Inject(method = "handleContainerContent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventContent(net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
		if (dev.zenith.feature.price.SackCheck.content(packet.containerId(), packet.stateId(), packet.items()) || dev.zenith.feature.Advent.syncContent(packet.containerId(), packet.items())) ci.cancel();
	}

	@Inject(method = "handleContainerSetSlot", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventSlot(net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
		if (dev.zenith.feature.price.SackCheck.slotUpdate(packet.getContainerId(), packet.getSlot(), packet.getItem(), packet.getStateId()) || dev.zenith.feature.Advent.syncSlot(packet.getContainerId(), packet.getSlot(), packet.getItem())) ci.cancel();
	}

	/** Sounds that tell you something happened; a background check never hides them. */
	private static boolean zenith$announces(String sound) {
		return sound.startsWith("minecraft:entity.ender_dragon") || sound.startsWith("minecraft:entity.wither") || sound.equals("minecraft:entity.player.levelup");
	}

	/** Sounds the server plays while the hidden /advent check opens (the menu's opening sound) stay silent. */
	@Inject(method = "handleSoundEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventSound(net.minecraft.network.protocol.game.ClientboundSoundPacket packet, CallbackInfo ci) {
		if ((dev.zenith.feature.Advent.syncMuting() || dev.zenith.feature.price.SackCheck.muting()) && !zenith$announces(packet.getSound().value().location().toString())) ci.cancel();
	}

	@Inject(method = "handleSoundEntityEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$adventEntitySound(net.minecraft.network.protocol.game.ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		if ((dev.zenith.feature.Advent.syncMuting() || dev.zenith.feature.price.SackCheck.muting()) && !zenith$announces(packet.getSound().value().location().toString())) ci.cancel();
	}

	/** Shiny End nodes show themselves by their particles; the count and spread are only in the packet. */
	@Inject(method = "handleParticleEvent", at = @At("HEAD"), require = 0)
	private void zenith$endNodes(net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
		// Read as it arrives, so nothing that hides particles can hide a node. The first call is on the network thread.
		if (net.minecraft.client.Minecraft.getInstance().isSameThread()) dev.zenith.feature.combat.EndNodes.particle(packet);
	}

	@Inject(method = "handleSetTime", at = @At("TAIL"))
	private void zenith$onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
		ServerStats.onTimePacket();
	}
}
