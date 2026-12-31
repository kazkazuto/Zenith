package dev.zenith.feature;

import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.core.Items;
import dev.zenith.core.Text;
import dev.zenith.setting.BoolSetting;
import dev.zenith.setting.IntSetting;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A timer for every ability you use. The cooldown comes from the item's own description, and the start from your click
 * or the mana line, so it works even with the server's cooldown messages hidden.
 */
public final class AbilityCooldowns extends Panel {
	private static final Pattern COOLDOWN = Pattern.compile("^Cooldown: ([\\d.]+)\\s*(?:s\\b|sec)");
	private static final Pattern ABILITY = Pattern.compile("^(?:Item )?Ability: (.+?)(?:\\s+(?:RIGHT|SNEAK|LEFT)[ A-Z]*)?$");
	private static final Pattern MANA = Pattern.compile("-[\\d,]+ Mana \\((.+?)\\)");
	private static final Pattern WAIT = Pattern.compile("on cooldown for ([\\d.]+)s");

	private static final class Timer {
		long until, length;
		boolean told = true;
	}

	/** An item's ability and its cooldown, as its description gives them. */
	private record Known(String item, long length) {
	}

	private final BoolSetting ready = add(new BoolSetting("showReady", "Keep ready ones listed", "Shows an ability as ready for a few seconds after it comes back.", true));
	private final BoolSetting ping = add(new BoolSetting("ping", "Ready sound", "A soft ping when a long cooldown (10s or more) ends.", false));
	private final IntSetting shortest = add(new IntSetting("shortest", "Ignore shorter than", "Cooldowns under this aren't listed.", 1, 0, 30, "s"));

	private final Map<String, Timer> timers = new LinkedHashMap<>();
	private final Map<String, Known> abilities = new java.util.HashMap<>();
	private String last;
	private long lastAt;

	public AbilityCooldowns() {
		super("abilityCooldowns", "Ability Cooldowns", "Timers for your abilities, even with cooldown messages hidden.", Category.WORLD, true, 0.02f, 0.45f);
	}

	@Override
	public void init() {
		super.init();
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level.isClientSide() && hand == InteractionHand.MAIN_HAND) used(player.getItemInHand(hand));
			return InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() && hand == InteractionHand.MAIN_HAND) used(player.getItemInHand(hand));
			return InteractionResult.PASS;
		});
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (overlay && enabled()) {
				Matcher m = MANA.matcher(Text.plain(message));
				if (m.find()) {
					Known k = abilities.get(m.group(1));
					if (k != null) start(k.item(), k.length(), false);
				}
			}
			return true;
		});
		Chat.listen(l -> {
			if (!enabled() || last == null || System.currentTimeMillis() - lastAt > 1_500) return;
			if (Chat.said(l.text())) return;
			Matcher m = WAIT.matcher(l.text());
			Timer t = timers.get(last);
			if (t == null) return;
			if (m.find()) t.until = System.currentTimeMillis() + Math.round(Double.parseDouble(m.group(1)) * 1000);
			// The use never happened.
			else if (l.text().contains("don't have enough mana")) timers.remove(last);
		});
	}

	private void used(ItemStack stack) {
		if (!enabled() || stack.isEmpty()) return;
		var lore = stack.get(DataComponents.LORE);
		if (lore == null) return;
		String ability = null;
		long length = 0;
		boolean right = false;
		for (var c : lore.lines()) {
			String line = Text.plain(c).trim();
			Matcher m = ABILITY.matcher(line);
			if (m.find()) {
				ability = m.group(1).trim();
				right = line.contains("RIGHT");
			}
			Matcher cd = COOLDOWN.matcher(line);
			// Ghost Whistle and items like it name their ability without an "Ability: ... RIGHT CLICK" line.
			if (cd.find() && (right || ability == null)) length = Math.round(Double.parseDouble(cd.group(1)) * 1000);
		}
		if (length <= 0) return;
		String name = Items.name(stack);
		if (ability != null) abilities.put(ability, new Known(name, length));
		start(name, length, true);
	}

	private void start(String name, long length, boolean click) {
		if (length < shortest.get() * 1000L) return;
		long now = System.currentTimeMillis();
		Timer t = timers.computeIfAbsent(name, k -> new Timer());
		if (click) {
			last = name;
			lastAt = now;
		}
		// A click while it's still cooling does nothing on the server.
		if (now < t.until) return;
		t.length = length;
		t.until = now + length;
		t.told = false;
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("Aspect of the Void", "3s", 0xFFFFAA55), new Row("Giant's Sword", "ready", 0xFF55FF55));
		List<Row> out = new ArrayList<>();
		long now = System.currentTimeMillis();
		timers.values().removeIf(t -> now > t.until + 3_000);
		for (var e : timers.entrySet()) {
			Timer t = e.getValue();
			long left = t.until - now;
			if (left > 0) out.add(new Row(e.getKey(), left < 10_000 ? String.format(java.util.Locale.ROOT, "%.1fs", left / 1000.0) : time(left), 0xFFFFAA55));
			else {
				if (!t.told) {
					t.told = true;
					var player = Minecraft.getInstance().player;
					if (ping.on() && t.length >= 10_000 && player != null) player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), .6f, 1.4f);
				}
				if (ready.on()) out.add(new Row(e.getKey(), "ready", 0xFF55FF55));
			}
		}
		return out;
	}
}
