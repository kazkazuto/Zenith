package dev.zenith.hoard;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.HashMap;
import java.util.Map;

enum Noise
{
	LEVER("block.piston.contract", .8f, .5f),
	SPIN("block.wooden_button.click_on", 1.6f, .18f),
	STOP("block.copper_bulb.turn_on", .7f, .7f),
	TEASE("block.note_block.bass", 1, .5f),
	LINE("block.note_block.xylophone", 1, .55f),
	MULT("block.amethyst_block.chime", 1, .9f),
	TIMES("block.note_block.pling", 1, .5f),
	COIN("block.chain.hit", 1.6f, .5f),
	WIN("entity.player.levelup", 1.4f, .35f),
	BIG("ui.toast.challenge_complete", 1.1f, .6f),
	GROWL("entity.ender_dragon.growl", 1.1f, .35f),
	FLAP("entity.ender_dragon.flap", .8f, .7f),
	NIHIL("entity.warden.sonic_boom", .7f, .5f),
	HEART("entity.warden.heartbeat", 1.2f, 1),
	SCRATCH("item.brush.brushing.gravel", 1.5f, .35f),
	REVEAL("block.amethyst_cluster.hit", 1.3f, .7f),
	GOOD("block.note_block.bell", 1.2f, .5f),
	BAD("block.note_block.didgeridoo", .7f, .6f),
	BUST("entity.generic.explode", 1.3f, .35f),
	SQUISH("entity.slime.squish", 1, .6f),
	LIGHT("item.flintandsteel.use", 1, .6f),
	PUFF("block.candle.extinguish", .8f, 1),
	CLICK("ui.button.click", 1.2f, .35f),
	NO("block.note_block.bass", .6f, .5f),
	BUY("entity.item.pickup", 1.2f, .5f),
	CARD("item.book.page_turn", 1.2f, .6f),
	GAVEL("block.anvil.land", 1.6f, .25f),
	TICK("block.note_block.hat", 1.4f, .5f),
	FALL("entity.phantom.swoop", .6f, .8f),
	LAND("entity.player.big_fall", .8f, .8f),
	BELL("block.bell.use", .8f, .8f),
	EYE("block.end_portal_frame.fill", 1, .9f),
	OPEN("block.end_portal.spawn", 1.2f, .3f),
	SWING("entity.player.attack.sweep", 1, .6f),
	BLINK("entity.enderman.teleport", 1.2f, .5f),
	ARROW("entity.arrow.shoot", 1, .6f),
	BLAST("entity.generic.explode", 1, .4f),
	TOKEN("block.vault.insert_item", 1.1f, .8f),
	PEN("block.wood.place", 1.3f, .4f);

	private static final Map<Noise, Long> LAST = new HashMap<>();
	private final SoundEvent sound;
	private final float pitch;
	private final float volume;

	Noise(String id, float pitch, float volume)
	{
		sound = BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace(id));
		this.pitch = pitch;
		this.volume = volume;
	}

	boolean exists()
	{
		return sound != null;
	}

	void play()
	{
		play(1);
	}

	void play(float higher)
	{
		if (sound == null) return;
		Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, Math.clamp(pitch * higher, .5f, 2f), volume));
	}

	void loop(long now, long apart, float higher)
	{
		if (now - LAST.getOrDefault(this, 0L) < apart) return;
		LAST.put(this, now);
		play(higher);
	}

	static float note(int step)
	{
		int[] scale = {0, 2, 4, 7, 9};
		int at = scale[step % 5] + 12 * (step / 5);
		return (float) Math.pow(2, (Math.min(at, 24) - 12) / 12.0);
	}
}
