package dev.zenith.mixin;

import dev.zenith.feature.PlayerSize;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Big heads: other players' heads (and hats) are drawn bigger, on your screen only. Posing resets them each frame. */
@Mixin(HumanoidModel.class)
abstract class BigHeadMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void zenith$bigHead(HumanoidRenderState state, CallbackInfo ci) {
		if (state instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState avatar)
			dev.zenith.feature.emote.Move.apply(avatar,(HumanoidModel<?>)(Object)this);
		// A worn head covers the whole head, but the hat layer hangs out half a pixel under it and the two undersides flicker.
		if ((Object) this instanceof net.minecraft.client.model.player.PlayerModel own)
			own.head.visible = state.wornHeadType == null || dev.zenith.Config.get().hideHelmet && dev.zenith.feature.HideArmor.applies(state);
		float f = PlayerSize.headScale(state);
		if (f == 1f) return;
		HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
		model.head.xScale = model.head.yScale = model.head.zScale = f;
		// The hat layer is a child of the head, so it grows with it; scaling it again made it poke through helmets.
	}
}
