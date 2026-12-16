package dev.zenith.mixin;

import dev.zenith.feature.rift.Rift;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Collection;
import java.util.Map;

/** Leaves the rift's own boss bar undrawn while the rift timer shows it instead. */
@Mixin(BossHealthOverlay.class)
abstract class BossBarHideMixin {
	@Redirect(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/Map;values()Ljava/util/Collection;"), require = 0)
	private Collection<?> zenith$hideRiftBar(Map<?, ?> events) {
		return Rift.visibleBars(events.values());
	}
}
