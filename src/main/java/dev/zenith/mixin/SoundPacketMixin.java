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

/** Lets features mute or turn down sounds the server plays (the Frozen and Glacial Scythe's), after the hop to the game thread. */
@Mixin(ClientPacketListener.class)
abstract class SoundPacketMixin {
	@Inject(method = "handleSoundEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$onSound(ClientboundSoundPacket packet, CallbackInfo ci) {
		String id = packet.getSound().value().location().toString();
		if (Sounds.blocked(id, packet.getX(), packet.getY(), packet.getZ())) {
			ci.cancel();
			return;
		}
		float loudness = Sounds.loudness(id);
		if (loudness >= 1) return;
		ci.cancel();
		var mc = Minecraft.getInstance();
		if (loudness > 0 && mc.level != null) mc.level.playSeededSound(mc.player, packet.getX(), packet.getY(), packet.getZ(), packet.getSound(), packet.getSource(),
				Sounds.scaled(packet.getVolume(), loudness), packet.getPitch(), packet.getSeed());
	}

	@Inject(method = "handleSoundEntityEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/network/PacketProcessor;)V", shift = At.Shift.AFTER), cancellable = true)
	private void zenith$onEntitySound(ClientboundSoundEntityPacket packet, CallbackInfo ci) {
		var level = Minecraft.getInstance().level;
		var entity = level == null ? null : level.getEntity(packet.getId());
		if (entity == null) return;
		String id = packet.getSound().value().location().toString();
		if (Sounds.blocked(id, entity.getX(), entity.getY(), entity.getZ())) {
			ci.cancel();
			return;
		}
		float loudness = Sounds.loudness(id);
		if (loudness >= 1) return;
		ci.cancel();
		if (loudness > 0) level.playSeededSound(Minecraft.getInstance().player, entity, packet.getSound(), packet.getSource(),
				Sounds.scaled(packet.getVolume(), loudness), packet.getPitch(), packet.getSeed());
	}
}
