package dev.zenith.feature;

import dev.zenith.Config;
import dev.zenith.Keys;
import dev.zenith.core.Chat;
import dev.zenith.core.Outbox;
import dev.zenith.core.Players;
import dev.zenith.ui.Draw;
import dev.zenith.ui.Toasts;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Boops and high fives.
 * <ul>
 * <li>/boop &lt;name&gt; sends "Boop!" by /msg. With Auto Boop Back on, a boop you receive gets one back, unless you
 * booped that player in the last minute: so two Zenith users never boop each other forever.</li>
 * <li>High five: look at a player and press the key. It goes to them as "/msg name o/ High five!". If they have Zenith
 * and press their key within 10 seconds, it comes back the same way and you both get confetti.</li>
 * </ul>
 */
public final class Social {
	public static final String BOOP = "Boop!";
	public static final String HIGH_FIVE = "o/ High five!";

	/** /hug, /poke and /slap: what's sent by /msg, and how it shows when someone does it to you. */
	public enum Action {
		HUG("hug", "(>^_^)> Hug! <(^_^<)", "hugged you!", 0xFFFF8FB1),
		POKE("poke", "*poke*", "poked you!", 0xFF5BD3FF),
		SLAP("slap", "*slaps you with a fish* ><>", "slapped you with a fish!", 0xFF4ADE80);

		public final String command, message, received;
		final int color;

		Action(String command, String message, String received, int color) {
			this.command = command;
			this.message = message;
			this.received = received;
			this.color = color;
		}
	}
	private static final long BOOP_COOLDOWN_MS = 60_000, HIGH_FIVE_MS = 10_000, CONFETTI_MS = 2800;

	/** "From [MVP+] Steve: Boop!" */
	private static final Pattern FROM = Pattern.compile("^From (?:\\[[^\\]]{1,20}] )?(\\w{1,16}): (.+)$");

	private static final Map<String, Long> boopedAt = new HashMap<>();
	private static String highFiveTo, highFiveFrom;
	private static long highFiveToAt, highFiveFromAt, lastPress = -10_000;

	private record Piece(float x, float speed, float drift, float spin, int color, int size) {
	}

	private static final List<Piece> confetti = new ArrayList<>();
	private static long confettiAt = -1;
	private static final Random RANDOM = new Random();

	private Social() {
	}

	public static void init() {
		Chat.listen(line -> {
			Matcher m = FROM.matcher(line.text().trim());
			if (!m.matches()) return;
			String who = m.group(1), said = m.group(2).trim();
			// Only Zenith sends these exact lines, so whoever does is a Zenith user (for the friends list's icon).
			if (said.equals(HIGH_FIVE)) Friends.sawZenithUser(who);
			for (Action a : Action.values()) if (said.equals(a.message)) Friends.sawZenithUser(who);
			if (said.equals(BOOP)) boopedBy(who);
			else if (said.equals(HIGH_FIVE)) highFivedBy(who);
			else for (Action a : Action.values()) if (said.equals(a.message)) actedOn(a, who);
		});
	}

	// ------------------------------------------------------------------ boops

	/** Sends a boop and remembers it, so their auto reply isn't booped back. */
	public static void boop(String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null) return;
		mc.getConnection().sendCommand("msg " + name + " " + BOOP);
		boopedAt.put(name.toLowerCase(Locale.ROOT), Util.getMillis());
	}

	private static void boopedBy(String who) {
		Toasts.show("§d" + who + " §7booped you!", 0xFFFF5C8A);
		if (!Config.get().autoBoopBack) return;
		Long last = boopedAt.get(who.toLowerCase(Locale.ROOT));
		if (last != null && Util.getMillis() - last < BOOP_COOLDOWN_MS) return;
		boopedAt.put(who.toLowerCase(Locale.ROOT), Util.getMillis());
		Outbox.sendAuto("/msg " + who + " " + BOOP);
	}

	// ------------------------------------------------------------------ hugs, pokes and slaps

	private static final Map<String, Long> actedAt = new HashMap<>();

	/** Sends a hug, poke or slap by /msg; at most one to the same player every 3 seconds. */
	public static void act(Action a, String name) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null) return;
		String key = a.command + ":" + name.toLowerCase(Locale.ROOT);
		long now = Util.getMillis();
		Long last = actedAt.get(key);
		if (last != null && now - last < 3000) {
			Toasts.show("§7Wait a moment before another " + a.command, false);
			return;
		}
		actedAt.put(key, now);
		mc.getConnection().sendCommand("msg " + name + " " + a.message);
	}

	private static void actedOn(Action a, String who) {
		Toasts.show("§f" + who + " §7" + a.received, a.color);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		if (dev.zenith.core.Meow.mode()) {
			dev.zenith.core.Meow.play(1f);
			return;
		}
		switch (a) {
			case HUG -> mc.player.playSound(SoundEvents.CAT_PURR_BABY.value(), 1f, 1f);
			case POKE -> mc.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f, 1.8f);
			case SLAP -> mc.player.playSound(SoundEvents.COD_FLOP, 1f, 1f);
		}
	}

	// ------------------------------------------------------------------ high fives

	/** The high five key: answers one waiting for you, or offers one to the player you're looking at. */
	public static void highFiveKey(Minecraft mc) {
		if (!Config.get().highFive || mc.getConnection() == null) return;
		long now = Util.getMillis();
		// However long you set (none by default) between presses.
		if (now - lastPress < Config.get().highFiveDelay * 500L) {
			Toasts.show("§7High five cooling down…", false);
			return;
		}
		lastPress = now;
		if (highFiveFrom != null && now - highFiveFromAt < HIGH_FIVE_MS) {
			String who = highFiveFrom;
			highFiveFrom = null;
			mc.getConnection().sendCommand("msg " + who + " " + HIGH_FIVE);
			celebrate(who);
			return;
		}
		String target = Players.lookedAt(mc);
		if (target == null) {
			Toasts.show("§7Look at a player to high five them", false);
			return;
		}
		if (target.equalsIgnoreCase(highFiveTo) && now - highFiveToAt < HIGH_FIVE_MS) return; // already waiting on them
		highFiveTo = target;
		highFiveToAt = now;
		mc.getConnection().sendCommand("msg " + target + " " + HIGH_FIVE);
		Toasts.show("§eo/ §7High five sent to §f" + target + "§7…", 0xFFFFC53D);
	}

	private static void highFivedBy(String who) {
		if (!Config.get().highFive) return;
		long now = Util.getMillis();
		if (who.equalsIgnoreCase(highFiveTo) && now - highFiveToAt < HIGH_FIVE_MS) {
			highFiveTo = null;
			celebrate(who);
			return;
		}
		highFiveFrom = who;
		highFiveFromAt = now;
		KeyMapping key = dev.zenith.Zenith.HIGH_FIVE_KEY;
		Toasts.show("§f" + who + " §7wants a high five! Press §f" + Keys.name(key), 0xFFFFC53D);
	}

	private static void celebrate(String who) {
		Toasts.show("§eo/\\o §7High five with §f" + who + "§7!", 0xFFFFC53D);
		Minecraft mc = Minecraft.getInstance();
		dev.zenith.core.Meow.orPlay(SoundEvents.PLAYER_LEVELUP, 0.8f, 1.4f);
		confetti();
	}

	/** Confetti falls over the whole screen. */
	public static void confetti() {
		confetti.clear();
		int[] colours = {0xFFFF5C8A, 0xFFFFC53D, 0xFF4ADE80, 0xFF5BD3FF, 0xFF8B6CFF, 0xFFFF6B4A};
		for (int i = 0; i < 140; i++) {
			confetti.add(new Piece(RANDOM.nextFloat(), 0.35f + RANDOM.nextFloat() * 0.5f, (RANDOM.nextFloat() - 0.5f) * 60,
					RANDOM.nextFloat() * 6, colours[RANDOM.nextInt(colours.length)], 2 + RANDOM.nextInt(3)));
		}
		confettiAt = Util.getMillis();
	}

	/** Confetti falling over the screen after a high five. */
	public static void drawConfetti(GuiGraphicsExtractor g) {
		if (confettiAt < 0) return;
		float t = (Util.getMillis() - confettiAt) / (float) CONFETTI_MS;
		if (t >= 1f) {
			confettiAt = -1;
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight();
		float fade = t > 0.75f ? (1f - t) * 4f : 1f;
		for (Piece p : confetti) {
			float y = -10 + t * (h + 20) * (p.speed + 0.6f);
			if (y > h) continue;
			float x = p.x * w + (float) Math.sin(t * 6 + p.spin) * p.drift * 0.3f;
			int wobble = Math.round((float) Math.abs(Math.sin(t * 12 + p.spin)) * p.size);
			Draw.rect(g, Math.round(x), Math.round(y), Math.max(1, wobble + 1), p.size, dev.zenith.ui.Anim.withAlpha(p.color, fade));
		}
	}
}
