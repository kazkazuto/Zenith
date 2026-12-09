package dev.zenith.mixin;

import dev.zenith.feature.PlayerEsp;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Player ESP: picked players are drawn with the glowing outline, which shows through walls. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void zenith$esp(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (PlayerEsp.targets(entity)) {
			cir.setReturnValue(true);
			return;
		}
		// Room Glow: in a dungeon, only the mobs in your room (or just the starred ones) glow.
		Boolean room = dev.zenith.feature.dungeon.RoomGlow.glows(entity);
		if (room != null) cir.setReturnValue(room);
	}

	/** The window title shown as just "Minecraft", the name Discord looks for. */
	@Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
	private void zenith$title(CallbackInfoReturnable<String> cir) {
		if (dev.zenith.Config.get().plainWindowTitle) cir.setReturnValue("Minecraft");
	}
}
