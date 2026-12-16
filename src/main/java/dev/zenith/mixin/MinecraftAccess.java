package dev.zenith.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The game's own left and right click, for the auto clicker to fire at its own rate. */
@Mixin(Minecraft.class)
public interface MinecraftAccess {
	@Invoker("startAttack")
	boolean zenith$startAttack();

	@Invoker("startUseItem")
	void zenith$startUseItem();

	@Accessor("missTime")
	void zenith$setMissTime(int ticks);
}
