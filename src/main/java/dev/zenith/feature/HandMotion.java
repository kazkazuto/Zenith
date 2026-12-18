package dev.zenith.feature;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** First-person swing profiles, applied around the shoulder to the arm and item together. */
public enum HandMotion {
	GENERIC(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
	SLASH(-32f, 21f, -10f, 24f, -42f, 24f, -.11f, .075f, -.20f),
	SHOVEL(-20f, -7f, 9f, 44f, -16f, 8f, -.08f, -.07f, -.22f),
	HOE(-8f, 32f, -22f, 30f, -54f, 31f, -.17f, -.10f, -.10f),
	PICKAXE(-53f, 10f, 0f, 52f, -12f, 4f, -.07f, -.035f, -.17f),
	THRUST(-10f, 8f, 0f, 10f, -19f, 2f, -.08f, .07f, -.34f);

	private final float windPitch, windYaw, windRoll;
	private final float hitPitch, hitYaw, hitRoll;
	private final float hitX, hitY, hitZ;

	HandMotion(float windPitch, float windYaw, float windRoll, float hitPitch, float hitYaw, float hitRoll,
			float hitX, float hitY, float hitZ) {
		this.windPitch = windPitch;
		this.windYaw = windYaw;
		this.windRoll = windRoll;
		this.hitPitch = hitPitch;
		this.hitYaw = hitYaw;
		this.hitRoll = hitRoll;
		this.hitX = hitX;
		this.hitY = hitY;
		this.hitZ = hitZ;
	}

	public static HandMotion of(ItemStack stack) {
		if (stack.is(ItemTags.SHOVELS)) return SHOVEL;
		if (stack.is(ItemTags.HOES)) return HOE;
		if (stack.is(ItemTags.PICKAXES) || stack.is(Items.MACE)) return PICKAXE;
		if (stack.is(Items.TRIDENT)) return THRUST;
		if (stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES)) return SLASH;
		return GENERIC;
	}

	public void apply(PoseStack pose, int sign, float progress) {
		float windup = ease(progress / .24f) * (1f - ease((progress - .24f) / .25f));
		float strike = ease((progress - .23f) / .24f) * (1f - ease((progress - .47f) / .53f));
		pose.translate(sign * (.05f * windup + hitX * strike), .04f * windup + hitY * strike, hitZ * strike);
		pose.mulPose(Axis.YP.rotationDegrees(sign * (windYaw * windup + hitYaw * strike)));
		pose.mulPose(Axis.XP.rotationDegrees(windPitch * windup + hitPitch * strike));
		pose.mulPose(Axis.ZP.rotationDegrees(sign * (windRoll * windup + hitRoll * strike)));
	}

	private static float ease(float progress) {
		float t = Mth.clamp(progress, 0f, 1f);
		return t * t * (3f - 2f * t);
	}
}
