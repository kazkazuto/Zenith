package dev.zenith.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.zenith.feature.NametagPopout;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A name tag is drawn twice, solid and faint-through-things: for one that pops out, the second is solid too. */
@Mixin(targets = "net.minecraft.client.renderer.feature.NameTagFeatureRenderer$Storage")
abstract class NametagPopMixin {
	@Unique
	private boolean zenith$pop;

	@Inject(method = "add", at = @At("HEAD"), require = 0)
	private void zenith$check(PoseStack poses, Vec3 attachment, int offset, Component name, boolean seeThrough, int light, double distance,
			CameraRenderState camera, CallbackInfo ci) {
		zenith$pop = false;
		if (name == null || attachment == null || !seeThrough) return;
		Matrix4f at = poses.last().pose();
		zenith$pop = NametagPopout.pops(camera.pos, camera.pos.add(at.m30() + attachment.x, at.m31() + attachment.y + 0.5, at.m32() + attachment.z));
	}

	@ModifyConstant(method = "add", constant = @Constant(intValue = -2130706433, ordinal = 0), require = 0)
	private int zenith$solid(int faint) {
		return zenith$pop ? -1 : faint;
	}
}
