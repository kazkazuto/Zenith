package dev.zenith.mixin;

import dev.zenith.feature.CustomNames;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Custom names on the name tags over players' heads. */
@Mixin(LivingEntityRenderer.class)
abstract class NameTagMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void zenith$customNames(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		boolean own = entity == net.minecraft.client.Minecraft.getInstance().player;
		// A head cosmetic pushes the name, and the status over it, up out of its way.
		if (entity instanceof Player wearer && state.nameTag != null && state.nameTagAttachment != null) {
			double lift = dev.zenith.feature.fx.ParticleCosmetics.lift(wearer);
			if (lift > 0) state.nameTagAttachment = state.nameTagAttachment.add(0, lift, 0);
		}
		if (state instanceof dev.zenith.feature.StatusTags.Holder holder) {
			net.minecraft.network.chat.Component status = entity instanceof Player p && state.nameTag != null ? dev.zenith.feature.StatusTags.of(p) : null;
			// With your own name tag off, your status stands where it would be.
			if (own && status != null && !dev.zenith.Config.get().ownNameTag) {
				state.nameTag = status;
				holder.zenith$status(null);
				return;
			}
			holder.zenith$status(status);
		}
		// Your own tag in third person goes by your nick while you have one, never your real name.
		if (own && state.nameTag != null) {
			var nick = dev.zenith.api.Ext.nickTag();
			if (nick != null) {
				state.nameTag = nick;
				return;
			}
		}
		if (entity instanceof Player && state.nameTag != null) state.nameTag = dev.zenith.feature.Badges.badged(entity.getUUID(), dev.zenith.api.Ext.decorate(CustomNames.apply(state.nameTag, true)));
	}
}
