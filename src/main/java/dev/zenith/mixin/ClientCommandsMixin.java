package dev.zenith.mixin;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.impl.command.client.ClientCommandInternals;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Fabric's client commands: see {@link dev.zenith.core.CommandFix}. */
@Mixin(value = ClientCommandInternals.class, remap = false)
abstract class ClientCommandsMixin {
	/** A client command that can't take what was typed, when the server has one of that name: the server gets it. */
	@Inject(method = "executeCommand", at = @At("HEAD"), cancellable = true)
	private static void zenith$toServer(String command, CallbackInfoReturnable<Boolean> cir) {
		var mc = Minecraft.getInstance();
		if (mc.getConnection() == null) return;
		if (dev.zenith.core.CommandFix.toServer(command, ClientCommandInternals.getActiveDispatcher(), mc.getConnection().getSuggestionsProvider()))
			cir.setReturnValue(false);
	}

	/** The server's command list, before the client's commands are added to it. */
	@Inject(method = "addCommands", at = @At("HEAD"))
	private static void zenith$serverList(CommandDispatcher<FabricClientCommandSource> target, FabricClientCommandSource source, CallbackInfo ci) {
		dev.zenith.core.CommandFix.serverList(target);
	}

	@Inject(method = "addCommands", at = @At("TAIL"))
	private static void zenith$learned(CommandDispatcher<FabricClientCommandSource> target, FabricClientCommandSource source, CallbackInfo ci) {
		dev.zenith.core.CommandFix.addLearned(target);
	}
}
