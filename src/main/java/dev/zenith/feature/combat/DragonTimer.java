package dev.zenith.feature.combat;

import dev.zenith.core.Area;
import dev.zenith.core.Category;
import dev.zenith.core.Chat;
import dev.zenith.feature.Panel;
import dev.zenith.setting.BoolSetting;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The dragon fight's state, read from chat: eyes placed, the egg's respawn and how long the dragon has been up. */
public final class DragonTimer extends Panel {
	private static final Pattern EYE = Pattern.compile("» (.+?) placed an? (\\w+ Eye)! \\((\\d+)/(\\d+)\\)");
	private static final Pattern SPAWNED = Pattern.compile("The (\\w+ Dragon) has spawned!");
	private static final Pattern DESPAWNED = Pattern.compile("The (\\w+ Dragon) has de-spawned\\.");
	private static final Pattern WAIT = Pattern.compile("(?:The )?Dragon Egg is respawning in (\\d+) (seconds?|minutes?)\\.", Pattern.CASE_INSENSITIVE);
	private static final Pattern PLAYER_SAID = Pattern.compile("^(?:[\\w ]+> )?(?:\\[[^\\]]+] )?\\w{1,16}: ");

	private final BoolSetting who = add(new BoolSetting("who", "Who placed eyes", "Lists everyone who placed an eye this time, and how many.", true));

	private final BoolSetting oneLine = add(new BoolSetting("oneLine", "One line while a dragon is up", "Drops the \"Dragon Timer\" title while a dragon is alive, leaving its name and time.", false));

	private final Map<String, Integer> placers = new LinkedHashMap<>();
	private final Set<Integer> counted = new HashSet<>();
	private int eyes, needed = 8;
	private String dragon;
	private long dragonSince, eggAt;
	private boolean ready;
	private Object level;

	public DragonTimer() {
		super("dragonTimer", "Dragon Timer", "Eyes placed, who placed them, the egg's respawn and the dragon's time alive.", Category.COMBAT, true, 0.59f, 0.05f);
	}

	@Override
	public void init() {
		super.init();
		Chat.listen(l -> line(l.text().trim()));
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == level) return;
			level = mc.level;
			cycle();
			dragon = null;
			eggAt = 0;
			ready = false;
		});
	}

	private void cycle() {
		eyes = 0;
		placers.clear();
		counted.clear();
	}

	private void line(String line) {
		// A player saying these words isn't the server saying them.
		if (PLAYER_SAID.matcher(line).find()) return;
		Matcher m;
		if ((m = EYE.matcher(line)).find()) {
			int index = Integer.parseInt(m.group(3));
			eyes = Math.max(eyes, index);
			needed = Integer.parseInt(m.group(4));
			if (!counted.add(index)) return;
			String name = m.group(1).replaceAll("^\\[[^\\]]*]\\s*", "").trim();
			var player = Minecraft.getInstance().player;
			if (name.equalsIgnoreCase("You") && player != null) name = player.getName().getString();
			placers.merge(name, 1, Integer::sum);
			if (player != null && name.equalsIgnoreCase(player.getName().getString())) EyeProtection.placed();
		} else if ((m = SPAWNED.matcher(line)).find()) {
			dragon = m.group(1);
			dragonSince = System.currentTimeMillis();
			eggAt = 0;
			ready = false;
		} else if (DESPAWNED.matcher(line).find()) {
			dragon = null;
			eggAt = System.currentTimeMillis() + 10_000;
			cycle();
		} else if ((m = WAIT.matcher(line)).find()) {
			eggAt = System.currentTimeMillis() + Long.parseLong(m.group(1)) * (m.group(2).startsWith("m") ? 60_000 : 1_000);
			ready = false;
			cycle();
		} else if (line.contains("The Egg has Spawned") || line.contains("Dragon Egg has respawned")) {
			eggAt = 0;
			ready = true;
			cycle();
		} else if (line.contains("Sleeping Eyes have been awoken")) {
			eyes = needed;
		}
	}

	@Override
	protected boolean titled(boolean sample) {
		return !(oneLine.on() && dragon != null && Area.inEnd());
	}

	@Override
	protected List<Row> rows(boolean sample) {
		if (sample) return List.of(new Row("Eyes", "5/8", 0xFFFFFFFF), new Row("Steve", "3", 0xFF9A9AA6), new Row("Alex", "2", 0xFF9A9AA6));
		if (!Area.inEnd()) return List.of();
		long now = System.currentTimeMillis();
		List<Row> out = new ArrayList<>();
		if (dragon != null) out.add(new Row(dragon, time(now - dragonSince), 0xFFFF5555));
		else if (eggAt > now) out.add(new Row("Egg respawn", time(eggAt - now), eggAt - now < 5000 ? 0xFFFF5555 : 0xFFFFFFFF));
		else if (eyes > 0) out.add(new Row("Eyes", eyes + "/" + needed, eyes >= needed ? 0xFF55FF55 : 0xFFFFFFFF));
		else if (ready) out.add(new Row("Egg", "ready", 0xFF55FF55));
		if (who.on() && dragon == null) placers.forEach((n, c) -> out.add(new Row(n, String.valueOf(c), 0xFF9A9AA6)));
		return out;
	}
}
