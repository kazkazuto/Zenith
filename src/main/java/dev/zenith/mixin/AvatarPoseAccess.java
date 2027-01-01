package dev.zenith.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Runes: how a player's model is turned and sized before it's drawn, to know where its head and feet are. */
@Mixin(AvatarRenderer.class)
public interface AvatarPoseAccess {
	@Invoker("setupRotations")
	void zenith$turn(AvatarRenderState state, PoseStack pose, float bodyRot, float scale);

	@Invoker("scale")
	void zenith$scale(AvatarRenderState state, PoseStack pose);
}
