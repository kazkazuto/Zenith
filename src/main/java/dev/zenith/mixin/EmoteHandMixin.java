package dev.zenith.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.zenith.feature.emote.Move;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class EmoteHandMixin {
    @Inject(method="translateToHand(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V",at=@At("TAIL"),require=0)
    private void zenith$hand(AvatarRenderState state,HumanoidArm arm,PoseStack stack,CallbackInfo ci) {
        Move.hand(state,arm==HumanoidArm.RIGHT,stack);
    }
}
