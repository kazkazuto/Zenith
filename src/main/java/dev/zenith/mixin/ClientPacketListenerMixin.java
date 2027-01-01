package dev.zenith.mixin;

import dev.zenith.Config;
import dev.zenith.Zenith;
import dev.zenith.core.ServerStats;
import dev.zenith.feature.Advent;
import dev.zenith.feature.Friends;
import dev.zenith.feature.combat.EndNodes;
import dev.zenith.ui.FriendsScreen;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({ClientPacketListener.class})
abstract class ClientPacketListenerMixin {
   @Inject(
      method = {"sendCommand(Ljava/lang/String;)V"},
      at = {@At("HEAD")}
   )
   private void zenith$logCommand(String command, CallbackInfo ci) {
      String from = StackWalker.getInstance()
         .walk(
            frames -> frames.filter(f -> f.getClassName().startsWith("dev.zenith.") && !f.getClassName().startsWith("dev.zenith.mixin."))
               .findFirst()
               .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf(46) + 1) + "." + f.getMethodName() + ":" + f.getLineNumber())
               .orElse(null)
         );
      if (from != null) {
         Zenith.LOG.info("[Zenith] Sent command /{} (from {})", command, from);
      }
   }

   @Inject(
      method = {"handleContainerClose"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread",
         shift = Shift.AFTER
      )},
      cancellable = true,
      require = 0
   )
   private void zenith$hiddenServerClose(ClientboundContainerClosePacket packet, CallbackInfo ci) {
      LocalPlayer player = Minecraft.getInstance().player;
      boolean noMenu = player != null && player.containerMenu == player.inventoryMenu;
      if (noMenu && (Advent.syncMuting() || dev.zenith.ui.GradientScreen.closing(packet.getContainerId()))) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"sendCommand(Ljava/lang/String;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void zenith$friendList(String command, CallbackInfo ci) {
      if (!Friends.asking() && Config.get().friendListOpensMenu) {
         String c = command.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
         if (c.equals("f list") || c.equals("friend list") || c.equals("friends list") || c.equals("f l")) {
            ci.cancel();
            Minecraft mc = Minecraft.getInstance();
            mc.execute(() -> FriendsScreen.open(Config.get().friendsStyle));
         }
      }
   }

   @Inject(
      method = {"handleOpenScreen"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread",
         shift = Shift.AFTER
      )},
      cancellable = true
   )
   private void zenith$adventOpen(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null) {
         int top = Math.max(0, packet.getType().create(packet.getContainerId(), player.getInventory()).slots.size() - 36);
         if (Advent.syncOpen(packet.getContainerId(), packet.getTitle(), top)) {
            ci.cancel();
         }
      }
   }

   @Inject(
      method = {"handleContainerContent"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread",
         shift = Shift.AFTER
      )},
      cancellable = true
   )
   private void zenith$adventContent(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
      if (Advent.syncContent(packet.containerId(), packet.items())) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"handleContainerSetSlot"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread",
         shift = Shift.AFTER
      )},
      cancellable = true
   )
   private void zenith$adventSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
      if (Advent.syncSlot(packet.getContainerId(), packet.getSlot(), packet.getItem())) {
         ci.cancel();
      }
   }

   private static boolean zenith$announces(String sound) {
      return sound.startsWith("minecraft:entity.ender_dragon")
         || sound.startsWith("minecraft:entity.wither")
         || sound.equals("minecraft:entity.player.levelup");
   }

   @Inject(
      method = {"handleSoundEvent"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread",
         shift = Shift.AFTER
      )},
      cancellable = true
   )
   private void zenith$adventSound(ClientboundSoundPacket packet, CallbackInfo ci) {
      if (Advent.syncMuting() && !zenith$announces(((SoundEvent)packet.getSound().value()).location().toString())) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"handleParticleEvent"},
      at = {@At("HEAD")},
      require = 0
   )
   private void zenith$endNodes(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
      if (Minecraft.getInstance().isSameThread()) {
         EndNodes.particle(packet);
      }
   }

   @Inject(
      method = {"handleParticleEvent"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void zenith$bowRune(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
      if (Minecraft.getInstance().isSameThread()
         && dev.zenith.feature.rune.Runes.replaces(packet.getParticle(), new net.minecraft.world.phys.Vec3(packet.getX(), packet.getY(), packet.getZ()))) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"handleSetTime"},
      at = {@At("TAIL")}
   )
   private void zenith$onSetTime(ClientboundSetTimePacket packet, CallbackInfo ci) {
      ServerStats.onTimePacket();
   }
}
