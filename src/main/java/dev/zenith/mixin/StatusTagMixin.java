package dev.zenith.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.zenith.feature.StatusTags;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Status: the line over a player's name tag. */
@Mixin(AvatarRenderer.class)
abstract class StatusTagMixin {
	@Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At("TAIL"), require = 0)
	private void zenith$status(AvatarRenderState state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera, CallbackInfo ci) {
		Component status = ((StatusTags.Holder) state).zenith$status();
		if (status == null || state.nameTag == null || state.nameTagAttachment == null) return;
		pose.pushPose();
		// One line above the name, two when the server puts a score line under it.
		pose.translate(0f, (state.scoreText == null ? 1 : 2) * 9f * 1.15f * 0.025f, 0f);
		nodes.submitNameTag(pose, state.nameTagAttachment, state.showExtraEars ? -10 : 0, status, !state.isDiscrete, state.lightCoords, state.distanceToCameraSq, camera);
		pose.popPose();
	}
}
