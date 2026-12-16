package dev.zenith.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How many presses a key has waiting, so an extra key can add a press to attack or use. */
@Mixin(KeyMapping.class)
public interface KeyMappingAccess {
	@Accessor("clickCount")
	int zenith$getClickCount();

	@Accessor("clickCount")
	void zenith$setClickCount(int count);
}
