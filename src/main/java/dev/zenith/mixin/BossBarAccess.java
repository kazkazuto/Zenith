package dev.zenith.mixin;

import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;
import java.util.UUID;

/** The boss bars on screen, for reading the rift's clock. */
@Mixin(BossHealthOverlay.class)
public interface BossBarAccess {
	@Accessor("events")
	Map<UUID, LerpingBossEvent> zenith$events();
}
