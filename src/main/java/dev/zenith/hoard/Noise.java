package dev.zenith.hoard;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

enum Noise {
   LEVER("block.piston.contract", 0.8F, 0.5F),
   SPIN("block.wooden_button.click_on", 1.6F, 0.18F),
   STOP("block.copper_bulb.turn_on", 0.7F, 0.7F),
   TEASE("block.note_block.bass", 1.0F, 0.5F),
   LINE("block.note_block.xylophone", 1.0F, 0.55F),
   MULT("block.amethyst_block.chime", 1.0F, 0.9F),
   TIMES("block.note_block.pling", 1.0F, 0.5F),
   COIN("block.chain.hit", 1.6F, 0.5F),
   WIN("entity.player.levelup", 1.4F, 0.35F),
   BIG("ui.toast.challenge_complete", 1.1F, 0.6F),
   GROWL("entity.ender_dragon.growl", 1.1F, 0.35F),
   FLAP("entity.ender_dragon.flap", 0.8F, 0.7F),
   NIHIL("entity.warden.sonic_boom", 0.7F, 0.5F),
   HEART("entity.warden.heartbeat", 1.2F, 1.0F),
   SCRATCH("item.brush.brushing.gravel", 1.5F, 0.35F),
   REVEAL("block.amethyst_cluster.hit", 1.3F, 0.7F),
   GOOD("block.note_block.bell", 1.2F, 0.5F),
   BAD("block.note_block.didgeridoo", 0.7F, 0.6F),
   BUST("entity.generic.explode", 1.3F, 0.35F),
   SQUISH("entity.slime.squish", 1.0F, 0.6F),
   LIGHT("item.flintandsteel.use", 1.0F, 0.6F),
   PUFF("block.candle.extinguish", 0.8F, 1.0F),
   CLICK("ui.button.click", 1.2F, 0.35F),
   NO("block.note_block.bass", 0.6F, 0.5F),
   BUY("entity.item.pickup", 1.2F, 0.5F),
   CARD("item.book.page_turn", 1.2F, 0.6F),
   GAVEL("block.anvil.land", 1.6F, 0.25F),
   TICK("block.note_block.hat", 1.4F, 0.5F),
   FALL("entity.phantom.swoop", 0.6F, 0.8F),
   LAND("entity.player.big_fall", 0.8F, 0.8F),
   BELL("block.bell.use", 0.8F, 0.8F),
   EYE("block.end_portal_frame.fill", 1.0F, 0.9F),
   OPEN("block.end_portal.spawn", 1.2F, 0.3F),
   SWING("entity.player.attack.sweep", 1.0F, 0.6F),
   BLINK("entity.enderman.teleport", 1.2F, 0.5F),
   ARROW("entity.arrow.shoot", 1.0F, 0.6F),
   BLAST("entity.generic.explode", 1.0F, 0.4F),
   PEN("block.wood.place", 1.3F, 0.4F);

   private static final Map<Noise, Long> LAST = new HashMap<>();
   private final SoundEvent sound;
   private final float pitch;
   private final float volume;

   private Noise(String id, float pitch, float volume) {
      this.sound = (SoundEvent)BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace(id));
      this.pitch = pitch;
      this.volume = volume;
   }

   boolean exists() {
      return this.sound != null;
   }

   void play() {
      this.play(1.0F);
   }

   void play(float higher) {
      if (this.sound != null) {
         Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(this.sound, Math.clamp(this.pitch * higher, 0.5F, 2.0F), this.volume));
      }
   }

   void loop(long now, long apart, float higher) {
      if (now - LAST.getOrDefault(this, 0L) >= apart) {
         LAST.put(this, now);
         this.play(higher);
      }
   }

   static float note(int step) {
      int[] scale = new int[]{0, 2, 4, 7, 9};
      int at = scale[step % 5] + 12 * (step / 5);
      return (float)Math.pow(2.0, (Math.min(at, 24) - 12) / 12.0);
   }
}
