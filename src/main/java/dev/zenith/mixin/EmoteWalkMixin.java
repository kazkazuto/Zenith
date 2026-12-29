package dev.zenith.mixin;

import dev.zenith.feature.emote.Emotes;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
abstract class EmoteWalkMixin extends ClientInput {
    // Scale the player's forward input only. Releasing the key always returns movement to vanilla.
    @Inject(method="tick",at=@At("TAIL"),require=0)
    private void zenith$walk(CallbackInfo ci) {
        if(moveVector.y>0 && moveVector.x==0 && Emotes.traversing()) moveVector=moveVector.scale(.28f);
    }
}
