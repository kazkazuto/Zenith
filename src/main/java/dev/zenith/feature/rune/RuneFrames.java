package dev.zenith.feature.rune;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.zenith.mixin.AvatarPoseAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Where the parts of your body are and which way they face, so a rune follows them as you move, sneak and swim. */
record RuneFrames(Frame head, Frame chest, Frame legs, Frame feet, Frame leftShoe, Frame rightShoe, Frame ground) {
	/** A place with its own sides, up and front. */
	record Frame(Vec3 origin, Matrix4f axes) {
		Vec3 point(double side, double up, double front) {
			return origin.add(direction(side, up, front));
		}

		Vec3 direction(double side, double up, double front) {
			Vector3f v = axes.transformDirection((float) side, (float) -up, (float) -front, new Vector3f());
			return new Vec3(v.x, v.y, v.z);
		}
	}

	private static final AvatarRenderState STATE = new AvatarRenderState();
	private static EntityModelSet models;
	private static PlayerModel model;

	Frame shoe(boolean left) {
		return left ? leftShoe : rightShoe;
	}

	/** The same, with the ground facing the way you go, for what is left behind you. */
	RuneFrames along(Vec3 travel) {
		float yaw = (float) Math.atan2(-travel.x, travel.z), scale = (float) ground.direction(1, 0, 0).length();
		Matrix4f axes = new Matrix4f().rotateY((float) Math.PI - yaw).scale(-scale, -scale, scale);
		return new RuneFrames(head, chest, legs, feet, leftShoe, rightShoe, new Frame(ground.origin(), axes));
	}

	static RuneFrames of(Minecraft mc, LocalPlayer player) {
		AvatarRenderer<AbstractClientPlayer> renderer = mc.getEntityRenderDispatcher().getPlayerRenderer(player);
		renderer.extractRenderState(player, STATE, 1);
		if (models != mc.getEntityModels()) {
			models = mc.getEntityModels();
			model = new PlayerModel(models.bakeLayer(ModelLayers.PLAYER), false);
		}
		model.setupAnim(STATE);
		// The same steps the game takes to put the model in the world.
		AvatarPoseAccess pose = (AvatarPoseAccess) renderer;
		PoseStack stack = new PoseStack();
		stack.scale(STATE.scale, STATE.scale, STATE.scale);
		pose.zenith$turn(STATE, stack, STATE.bodyRot, STATE.scale);
		stack.scale(-1, -1, 1);
		pose.zenith$scale(STATE, stack);
		stack.translate(0, -1.501f, 0);
		model.root().translateAndRotate(stack);
		Vec3 at = new Vec3(STATE.x, STATE.y, STATE.z).add(renderer.getRenderOffset(STATE));
		Frame leftShoe = part(stack, at, model.leftLeg, 11), rightShoe = part(stack, at, model.rightLeg, 11);
		Frame leftLeg = part(stack, at, model.leftLeg, 5), rightLeg = part(stack, at, model.rightLeg, 5);
		Matrix4f body = new Matrix4f(stack.last().pose());
		Matrix4f ground = new Matrix4f().rotateY((float) Math.toRadians(180 - STATE.bodyRot)).scale(-STATE.scale, -STATE.scale, STATE.scale);
		return new RuneFrames(part(stack, at, model.head, -4), part(stack, at, model.body, 6), new Frame(between(leftLeg, rightLeg), body), new Frame(between(leftShoe, rightShoe), body),
				new Frame(leftShoe.origin(), body), new Frame(rightShoe.origin(), body), new Frame(new Vec3(STATE.x, STATE.y, STATE.z), ground));
	}

	private static Frame part(PoseStack stack, Vec3 at, ModelPart part, int down) {
		stack.pushPose();
		part.translateAndRotate(stack);
		Matrix4f axes = new Matrix4f(stack.last().pose());
		stack.popPose();
		Vector3f p = axes.transformPosition(0, down / 16f, 0, new Vector3f());
		return new Frame(at.add(p.x, p.y, p.z), axes);
	}

	private static Vec3 between(Frame a, Frame b) {
		return a.origin().lerp(b.origin(), 0.5);
	}
}
