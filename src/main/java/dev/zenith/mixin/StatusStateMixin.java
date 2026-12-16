package dev.zenith.mixin;

import dev.zenith.feature.StatusTags;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Status: carries the line from the player to the drawing of their name. */
@Mixin(AvatarRenderState.class)
abstract class StatusStateMixin implements StatusTags.Holder {
	@Unique
	private Component zenith$status;

	@Override
	public Component zenith$status() {
		return zenith$status;
	}

	@Override
	public void zenith$status(Component status) {
		zenith$status = status;
	}
}
