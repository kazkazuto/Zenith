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
		if (PlayerEsp.targets(entity)) cir.setReturnValue(true);
	}

	/** The window title without " - Multiplayer (3rd-party Server)" and the like, which Discord reads as the game's name. */
	@Inject(method = "createTitle", at = @At("RETURN"), cancellable = true)
	private void zenith$title(CallbackInfoReturnable<String> cir) {
		if (!dev.zenith.Config.get().plainWindowTitle) return;
		String title = cir.getReturnValue();
		int cut = title.indexOf(" - ");
		if (cut > 0) title = title.substring(0, cut);
		// Modded games are named "Minecraft*"; Discord only recognises the plain "Minecraft <version>".
		cir.setReturnValue(title.replace("Minecraft*", "Minecraft"));
	}
}
