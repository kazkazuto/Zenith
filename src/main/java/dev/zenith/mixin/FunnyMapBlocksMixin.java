package dev.zenith.mixin;

import dev.zenith.feature.dungeon.FunnyMap;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Funny Map edits go straight back after the server resends blocks, so they never flicker away. */
@Mixin(ClientPacketListener.class)
abstract class FunnyMapBlocksMixin {
	@Inject(method = "handleBlockUpdate", at = @At("TAIL"))
	private void zenith$funnyBlock(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
		FunnyMap.serverChanged();
	}

	@Inject(method = "handleChunkBlocksUpdate", at = @At("TAIL"))
	private void zenith$funnySection(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
		FunnyMap.serverChanged();
	}

	@Inject(method = "handleLevelChunkWithLight", at = @At("TAIL"))
	private void zenith$funnyChunk(ClientboundLevelChunkWithLightPacket packet, CallbackInfo ci) {
		FunnyMap.serverChanged();
	}
}
