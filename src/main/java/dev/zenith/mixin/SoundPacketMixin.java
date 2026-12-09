package dev.zenith.mixin;

import dev.zenith.core.Sounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets features mute sounds the server plays (the Frozen and Glacial Scythe's), after the hop to the game thread. */
@Mixin(ClientPacketListener.class)
abstract class SoundPacketMixin {
	@Inject(method = "handleSoundEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$onSound(ClientboundSoundPacket packet, CallbackInfo ci) {
		if (Sounds.blocked(packet.getSound().value().location().toString(), packet.getX(), packet.getY(), packet.getZ())) ci.cancel();
	}

	@Inject(method = "handleSoundEntityEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$onEntitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		var level = Minecraft.getInstance().level;
		var entity = level == null ? null : level.getEntity(packet.getId());
		if (entity != null && Sounds.blocked(packet.getSound().value().location().toString(), entity.getX(), entity.getY(), entity.getZ())) ci.cancel();
	}
}
