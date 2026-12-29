package dev.zenith.mixin;

import dev.zenith.feature.emote.Move;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
abstract class EmoteStateMixin implements Move.Snapshot {
    @Unique private Move.Frame zenith$sample;
    @Override public Move.Frame zenith$frame() { return zenith$sample; }
    @Override public void zenith$frame(Move.Frame frame) { zenith$sample=frame; }
}
