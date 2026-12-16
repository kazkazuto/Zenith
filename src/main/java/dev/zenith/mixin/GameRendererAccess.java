package dev.zenith.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The game renderer's screen effects, so a drop scene can stop the server's totem pop-up already playing. */
@Mixin(GameRenderer.class)
public interface GameRendererAccess {
	@Accessor("screenEffectRenderer")
	ScreenEffectRenderer zenith$screenEffects();
}
